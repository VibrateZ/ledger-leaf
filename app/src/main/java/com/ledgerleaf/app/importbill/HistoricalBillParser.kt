package com.ledgerleaf.app.importbill

import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.CategoryInference
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.EntrySource
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.Normalizer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong
import org.w3c.dom.Element

internal class BillImportException(message: String) : IllegalArgumentException(message)

internal data class ParsedBillResult(
    val fileName: String,
    val detectedProvider: String,
    val drafts: List<EntryDraft>,
    val skippedNonLedger: Int,
    val skippedMalformed: Int,
    val totalDataRows: Int,
)

internal object HistoricalBillParser {
    private val excelEpoch = LocalDate.of(1899, 12, 30)
    private val dateTimeFormatters = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
        DateTimeFormatter.ofPattern("yyyy-M-d H:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy-M-d H:mm"),
        DateTimeFormatter.ofPattern("yyyy/M/d H:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy/M/d H:mm"),
        DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm:ss"),
        DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm"),
    )
    private val dateOnlyFormatters = listOf(
        DateTimeFormatter.ofPattern("yyyy-MM-dd"),
        DateTimeFormatter.ofPattern("yyyy/MM/dd"),
        DateTimeFormatter.ofPattern("yyyy-M-d"),
        DateTimeFormatter.ofPattern("yyyy/M/d"),
    )

    private val closedStatuses = listOf(
        "交易关闭",
        "已关闭",
        "已撤销",
        "失败",
        "等待付款",
        "待支付",
        "未支付",
    )

    private val neutralDirections = setOf(
        "/",
        "-",
        "不计收支",
        "中性交易",
        "其他",
        "无",
    )

    fun parseBytes(fileName: String, bytes: ByteArray): ParsedBillResult {
        if (bytes.isEmpty()) throw BillImportException("所选文件为空，请选择微信或支付宝导出的账单文件。")

        val lowerName = fileName.lowercase(Locale.ROOT)
        val isZipHeader = bytes.size >= 4 &&
            bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
            (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())

        if (isZipHeader) {
            if (isEncryptedZip(bytes)) {
                throw BillImportException("检测到加密压缩包，请先使用账单解压密码解压出 CSV 或 XLSX 文件后再导入。")
            }
            val entries = readZipEntries(bytes)
            val isXlsx = entries.keys.any { it.startsWith("xl/worksheets/", ignoreCase = true) }
            if (isXlsx || lowerName.endsWith(".xlsx")) {
                val rows = parseXlsxRows(entries)
                return parseTable(fileName, rows)
            }
            val innerBill = entries.entries.firstOrNull { (name, data) ->
                data.isNotEmpty() && !name.startsWith("__MACOSX") && (
                    name.endsWith(".csv", ignoreCase = true) ||
                        name.endsWith(".xlsx", ignoreCase = true) ||
                        name.endsWith(".txt", ignoreCase = true) ||
                        name.endsWith(".tsv", ignoreCase = true)
                    )
            } ?: throw BillImportException("压缩包内未找到可识别的 CSV 或 XLSX 账单文件。")
            return parseBytes(innerBill.key.substringAfterLast('/'), innerBill.value)
        }

        val text = decodeText(bytes)
        val rows = parseDelimitedText(text)
        return parseTable(fileName, rows)
    }

    internal fun parseTable(fileName: String, rows: List<List<String>>): ParsedBillResult {
        if (rows.isEmpty()) throw BillImportException("账单文件内容为空。")

        var headerIndex = -1
        var columns: ColumnMap? = null
        for (index in rows.indices) {
            val candidate = detectColumns(rows[index])
            if (candidate != null) {
                headerIndex = index
                columns = candidate
                break
            }
        }
        val col = columns ?: throw BillImportException(
            "未识别到微信或支付宝账单表头（需包含「交易时间」与「金额」等字段）。",
        )

        val preambleText = rows.take(headerIndex + 1).flatten().joinToString(" ")
        val provider = detectProvider(fileName, preambleText, rows[headerIndex])

        val drafts = mutableListOf<EntryDraft>()
        val skippedFullRefunds = mutableListOf<Pair<Long, String>>()
        var skippedNonLedger = 0
        var skippedMalformed = 0
        var totalDataRows = 0

        for (i in (headerIndex + 1) until rows.size) {
            val rawRow = rows[i]
            if (rawRow.all { cleanCell(it).isEmpty() }) continue

            val firstCell = cleanCell(rawRow.firstOrNull().orEmpty())
            if (isFooterLine(firstCell)) break

            totalDataRows++

            val timeRaw = col.cell(rawRow, col.time)
            val amountRaw = col.cell(rawRow, col.amount)
            val directionRaw = col.cell(rawRow, col.direction)
            val statusRaw = col.cell(rawRow, col.status)
            val tradeTypeRaw = col.cell(rawRow, col.tradeType)
            val categoryRaw = col.cell(rawRow, col.category)
            val merchantRaw = col.cell(rawRow, col.merchant)
            val itemRaw = col.cell(rawRow, col.item)
            val tradeRefRaw = col.cell(rawRow, col.tradeRef)
            val noteRaw = col.cell(rawRow, col.note)

            // Skip closed / failed / unpaid rows
            if (statusRaw.isNotEmpty() && closedStatuses.any { statusRaw.contains(it) }) {
                skippedNonLedger++
                continue
            }

            val isExpenseDirection = directionRaw.contains("支出") || directionRaw == "付" || directionRaw == "付款"
            // Skip original Expense rows already marked "已全额退款", remembering them so a paired refund row
            // in the same file won't double-deduct unless the original expense already exists in the ledger.
            if (statusRaw.contains("已全额退款") && (isExpenseDirection || !tradeTypeRaw.contains("退款"))) {
                val amt = parseAmountFen(amountRaw)
                val mer = cleanPlaceholder(merchantRaw)
                    .ifEmpty { cleanPlaceholder(itemRaw) }
                    .ifEmpty { cleanPlaceholder(tradeTypeRaw) }
                if (amt != null && amt > 0L) {
                    skippedFullRefunds += amt to mer
                }
                skippedNonLedger++
                continue
            }

            val isRefundRow = !isExpenseDirection && (
                statusRaw.contains("退款成功") ||
                    statusRaw.contains("已退还") ||
                    statusRaw.contains("已退回") ||
                    tradeTypeRaw.contains("退款") ||
                    itemRaw.startsWith("退款") ||
                    itemRaw.contains("退款-") ||
                    itemRaw.contains("全额退款") ||
                    itemRaw.contains("部分退款")
                )

            // Determine Expense vs Income vs Refund strictly
            val kind = if (isRefundRow) {
                EntryKind.Refund
            } else {
                parseDirection(directionRaw, tradeTypeRaw, amountRaw)
            }
            if (kind == null) {
                if (directionRaw.isEmpty() && timeRaw.isEmpty() && amountRaw.isEmpty()) {
                    totalDataRows--
                } else {
                    skippedNonLedger++
                }
                continue
            }

            // Strictly parse historical timestamp — NEVER default to LocalDateTime.now()
            val occurredAt = parseDateTime(timeRaw)
            val amountFen = parseAmountFen(amountRaw)
            if (occurredAt == null || amountFen == null || amountFen <= 0L) {
                skippedMalformed++
                continue
            }

            val merchant = cleanPlaceholder(merchantRaw)
                .ifEmpty { cleanPlaceholder(itemRaw) }
                .ifEmpty { cleanPlaceholder(tradeTypeRaw) }
                .ifEmpty { "$provider 账单" }

            val noteParts = buildList {
                val cleanedItem = cleanPlaceholder(itemRaw)
                val cleanedNote = cleanPlaceholder(noteRaw)
                if (cleanedItem.isNotEmpty() && cleanedItem != merchant) add(cleanedItem)
                if (cleanedNote.isNotEmpty() && cleanedNote != cleanedItem && cleanedNote != merchant) {
                    add(cleanedNote)
                }
            }

            val category = CategoryInference.infer(
                kind = kind,
                categoryText = cleanPlaceholder(categoryRaw),
                merchant = merchant,
                item = cleanPlaceholder(itemRaw),
                tradeType = cleanPlaceholder(tradeTypeRaw),
            )
            val subCategory = CategoryInference.inferSubCategory(
                category = category,
                occurredAt = occurredAt,
                categoryText = cleanPlaceholder(categoryRaw),
                merchant = merchant,
                item = cleanPlaceholder(itemRaw),
                tradeType = cleanPlaceholder(tradeTypeRaw),
            )

            drafts += EntryDraft(
                merchant = merchant,
                amountFen = amountFen,
                category = category,
                occurredAt = occurredAt,
                note = noteParts.joinToString(" · ").take(120),
                kind = kind,
                source = EntrySource.Import,
                provider = provider,
                tradeRef = cleanTradeRef(tradeRefRaw),
                subCategory = subCategory,
            )
        }

        // Pair refund drafts with skipped "已全额退款" rows from the same file (1-to-1)
        val remainingFullRefunds = skippedFullRefunds.toMutableList()
        val finalDrafts = drafts.map { draft ->
            if (draft.kind != EntryKind.Refund || remainingFullRefunds.isEmpty()) return@map draft
            val matchIdx = remainingFullRefunds.indexOfFirst { (amt, mer) ->
                amt == draft.amountFen && merchantsRoughlyMatch(mer, draft.merchant)
            }
            if (matchIdx >= 0) {
                remainingFullRefunds.removeAt(matchIdx)
                draft.copy(pairedWithSkippedFullRefund = true)
            } else {
                draft
            }
        }

        return ParsedBillResult(
            fileName = fileName,
            detectedProvider = provider,
            drafts = finalDrafts,
            skippedNonLedger = skippedNonLedger,
            skippedMalformed = skippedMalformed,
            totalDataRows = totalDataRows,
        )
    }

    private data class ColumnMap(
        val time: Int,
        val amount: Int,
        val direction: Int?,
        val merchant: Int?,
        val item: Int?,
        val tradeType: Int?,
        val category: Int?,
        val status: Int?,
        val tradeRef: Int?,
        val note: Int?,
    ) {
        fun cell(row: List<String>, index: Int?): String =
            if (index == null || index !in row.indices) "" else cleanCell(row[index])
    }

    private fun detectColumns(row: List<String>): ColumnMap? {
        if (row.size < 3) return null
        val headers = row.map { normalizeHeader(it) }

        fun find(vararg candidates: String): Int? {
            for (candidate in candidates) {
                val exact = headers.indexOfFirst { it == candidate }
                if (exact >= 0) return exact
            }
            for (candidate in candidates) {
                val partial = headers.indexOfFirst { it.contains(candidate) }
                if (partial >= 0) return partial
            }
            return null
        }

        val timeIdx = find("交易时间", "付款时间", "交易创建时间", "创建时间", "账单时间") ?: return null
        val amountIdx = find("金额(元)", "金额", "交易金额", "实付金额") ?: return null

        return ColumnMap(
            time = timeIdx,
            amount = amountIdx,
            direction = find("收/支", "收支", "资金流向"),
            merchant = find("交易对方", "商户名称", "商户", "商家", "收款方"),
            item = find("商品说明", "商品名称", "商品", "消费名称"),
            tradeType = find("交易类型"),
            category = find("交易分类", "分类", "类别"),
            status = find("当前状态", "交易状态", "状态"),
            tradeRef = find("交易单号", "交易订单号", "交易号", "微信支付单号", "支付宝交易号"),
            note = find("备注"),
        )
    }

    private fun detectProvider(fileName: String, preamble: String, headers: List<String>): String {
        val combined = "$fileName $preamble ${headers.joinToString(" ")}".lowercase(Locale.ROOT)
        val hasWeChat = combined.contains("微信") || combined.contains("wechat") ||
            headers.any { normalizeHeader(it) == "交易单号" }
        val hasAlipay = combined.contains("支付宝") || combined.contains("alipay") ||
            headers.any { normalizeHeader(it) in setOf("交易订单号", "交易分类", "商品说明") }
        return when {
            hasWeChat && !hasAlipay -> "微信支付"
            hasAlipay && !hasWeChat -> "支付宝"
            fileName.contains("微信") || fileName.lowercase(Locale.ROOT).contains("wechat") -> "微信支付"
            fileName.contains("支付宝") || fileName.lowercase(Locale.ROOT).contains("alipay") -> "支付宝"
            else -> "历史账单"
        }
    }

    private fun parseDirection(direction: String, tradeType: String, amountRaw: String): EntryKind? {
        val dir = direction.trim()
        if (dir in neutralDirections) return null
        if (dir.contains("支出") || dir == "付" || dir == "付款") return EntryKind.Expense
        if (dir.contains("收入") || dir == "收" || dir == "收款") return EntryKind.Income
        if (dir.isEmpty()) {
            val trimmedAmt = amountRaw.trim()
            if (trimmedAmt.startsWith("-") || trimmedAmt.startsWith("−")) return EntryKind.Expense
            if (trimmedAmt.startsWith("+")) return EntryKind.Income
            if (tradeType.contains("消费") || tradeType.contains("付款")) return EntryKind.Expense
            if (tradeType.contains("收款") || tradeType.contains("收入")) return EntryKind.Income
        }
        return null
    }

    private fun parseAmountFen(raw: String): Long? {
        val cleaned = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .replace("¥", "")
            .replace("￥", "")
            .replace("元", "")
            .replace(",", "")
            .replace("+", "")
            .replace("-", "")
            .replace("−", "")
            .trim()
        if (cleaned.isEmpty()) return null
        val bd = cleaned.toBigDecimalOrNull() ?: return null
        return runCatching {
            bd.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
        }.getOrNull()?.takeIf { it > 0L }
    }

    private fun parseDateTime(raw: String): LocalDateTime? {
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .replace("\t", "")
            .trim()
            .replace(Regex("\\s+"), " ")
        if (normalized.isEmpty()) return null

        // Handle ISO-8601 directly if present
        runCatching { LocalDateTime.parse(normalized) }.getOrNull()?.let { return it }

        for (fmt in dateTimeFormatters) {
            try {
                return LocalDateTime.parse(normalized, fmt)
            } catch (_: DateTimeParseException) {
            }
        }
        for (fmt in dateOnlyFormatters) {
            try {
                return LocalDate.parse(normalized, fmt).atTime(12, 0)
            } catch (_: DateTimeParseException) {
            }
        }

        // Excel serial date number (e.g. 46341.7512 from XLSX numeric date cells)
        val serial = normalized.toDoubleOrNull()
        if (serial != null && serial in 36526.0..73050.0) { // Year 2000 .. 2099
            val wholeDays = serial.toLong()
            val fraction = serial - wholeDays
            val seconds = (fraction * 86_400.0).roundToLong().coerceIn(0L, 86_399L)
            return excelEpoch.plusDays(wholeDays).atStartOfDay().plusSeconds(seconds)
        }
        return null
    }

    private fun isFooterLine(firstCell: String): Boolean =
        firstCell.startsWith("-----") ||
            firstCell.startsWith("共") && firstCell.contains("笔") ||
            firstCell.startsWith("特别提示") ||
            firstCell.startsWith("导出时间")

    private fun normalizeHeader(raw: String): String =
        Normalizer.normalize(cleanCell(raw), Normalizer.Form.NFKC)
            .replace(" ", "")
            .replace("（", "(")
            .replace("）", ")")

    private fun cleanCell(raw: String): String =
        raw.trim().removePrefix("\uFEFF").trim('"', '\'', '\t', ' ')

    private fun cleanPlaceholder(raw: String): String {
        val cleaned = cleanCell(raw)
        return if (cleaned == "/" || cleaned == "-" || cleaned == "--" || cleaned == "无") "" else cleaned
    }

    private fun cleanTradeRef(raw: String): String =
        cleanPlaceholder(raw).replace(Regex("\\s+"), "")

    private fun merchantsRoughlyMatch(a: String, b: String): Boolean {
        val na = Normalizer.normalize(a, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            .replace(Regex("[\\s\\p{Punct}·（）()【】]+"), "")
        val nb = Normalizer.normalize(b, Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            .replace(Regex("[\\s\\p{Punct}·（）()【】]+"), "")
        if (na.isEmpty() || nb.isEmpty()) return true
        if (na == nb) return true
        val shorter = if (na.length <= nb.length) na else nb
        val longer = if (na.length <= nb.length) nb else na
        return shorter.length >= 2 && longer.contains(shorter)
    }

    private fun decodeText(bytes: ByteArray): String {
        // UTF-8 BOM
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        // UTF-16 BOM
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        // Try strict UTF-8 first; if invalid bytes appear, fall back to GB18030 (Alipay/WeChat Windows exports)
        val utf8Decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            utf8Decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            val gb = runCatching { Charset.forName("GB18030") }.getOrElse { Charset.forName("GBK") }
            String(bytes, gb)
        }
    }

    /** RFC-4180 aware CSV/TSV parser supporting quoted commas & embedded newlines. */
    private fun parseDelimitedText(text: String): List<List<String>> {
        val sampleLines = text.lineSequence().take(40).toList()
        val commaCount = sampleLines.sumOf { line -> line.count { it == ',' } }
        val tabCount = sampleLines.sumOf { line -> line.count { it == '\t' } }
        val delimiter = if (tabCount > commaCount && commaCount < 4) '\t' else ','

        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < len && text[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(ch)
                    }
                }
                ch == '"' && field.isEmpty() -> {
                    inQuotes = true
                }
                ch == delimiter -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                }
                ch == '\r' -> {
                    if (i + 1 < len && text[i + 1] == '\n') i++
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                ch == '\n' -> {
                    currentRow.add(field.toString())
                    field.setLength(0)
                    rows.add(currentRow.toList())
                    currentRow.clear()
                }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }

    private fun isEncryptedZip(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val flags = (bytes[6].toInt() and 0xFF) or ((bytes[7].toInt() and 0xFF) shl 8)
        return (flags and 0x0001) != 0
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        result[entry.name] = zis.readBytes()
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } catch (e: Exception) {
            throw BillImportException("压缩包无法读取，若设置了密码请先解压出 CSV 或 XLSX 文件后再导入。")
        }
        return result
    }

    /** Zero-dependency XLSX worksheet reader for WeChat/Alipay Excel bill exports. */
    private fun parseXlsxRows(entries: Map<String, ByteArray>): List<List<String>> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }

        val sharedStrings = mutableListOf<String>()
        val sharedKey = entries.keys.firstOrNull { it.equals("xl/sharedStrings.xml", ignoreCase = true) }
        if (sharedKey != null) {
            val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(entries.getValue(sharedKey)))
            val siNodes = doc.getElementsByTagName("si")
            for (i in 0 until siNodes.length) {
                val si = siNodes.item(i) as? Element ?: continue
                val tNodes = si.getElementsByTagName("t")
                val sb = StringBuilder()
                for (j in 0 until tNodes.length) {
                    sb.append(tNodes.item(j).textContent.orEmpty())
                }
                sharedStrings.add(sb.toString())
            }
        }

        val sheetKey = entries.keys
            .filter { it.startsWith("xl/worksheets/sheet", ignoreCase = true) && it.endsWith(".xml", ignoreCase = true) }
            .sorted()
            .firstOrNull()
            ?: throw BillImportException("XLSX 文件中未找到工作表数据。")

        val sheetDoc = factory.newDocumentBuilder().parse(ByteArrayInputStream(entries.getValue(sheetKey)))
        val rowNodes = sheetDoc.getElementsByTagName("row")
        val table = mutableListOf<List<String>>()

        for (r in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(r) as? Element ?: continue
            val cellNodes = rowEl.getElementsByTagName("c")
            val rowValues = mutableListOf<String>()
            var nextCol = 0

            for (c in 0 until cellNodes.length) {
                val cellEl = cellNodes.item(c) as? Element ?: continue
                val ref = cellEl.getAttribute("r")
                val colIndex = excelColumnIndex(ref) ?: nextCol
                while (rowValues.size < colIndex) rowValues.add("")

                val cellType = cellEl.getAttribute("t")
                val value = when (cellType) {
                    "s" -> {
                        val idx = firstChildText(cellEl, "v").trim().toIntOrNull()
                        if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else ""
                    }
                    "inlineStr" -> {
                        val tNodes = cellEl.getElementsByTagName("t")
                        val sb = StringBuilder()
                        for (k in 0 until tNodes.length) sb.append(tNodes.item(k).textContent.orEmpty())
                        sb.toString()
                    }
                    else -> firstChildText(cellEl, "v")
                }
                rowValues.add(value)
                nextCol = colIndex + 1
            }
            table.add(rowValues)
        }
        return table
    }

    private fun firstChildText(parent: Element, tagName: String): String {
        val list = parent.getElementsByTagName(tagName)
        return if (list.length > 0) list.item(0).textContent.orEmpty() else ""
    }

    private fun excelColumnIndex(cellRef: String): Int? {
        if (cellRef.isEmpty()) return null
        var col = 0
        var seenLetter = false
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
                seenLetter = true
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
                seenLetter = true
            } else {
                break
            }
        }
        return if (seenLetter) col - 1 else null
    }
}
