package com.ledgerleaf.app.importbill

import com.ledgerleaf.app.capture.PaymentNotificationParser
import com.ledgerleaf.app.capture.PaymentProvider
import com.ledgerleaf.app.data.PendingReceipt
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.CategoryInference
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.EntrySource
import com.ledgerleaf.app.model.LedgerEntry
import com.ledgerleaf.app.model.monthlyTotals
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoricalImportTest {

    @Test
    fun parsesWeChatUtf8BomCsvAndSkipsNeutralAndRefundRows() {
        val csv = """
            微信支付账单明细,,,,,,,,
            昵称：[测试用户],,,,,,,,
            起始时间：[2026-11-01 00:00:00] 终止时间：[2026-11-30 23:59:59],,,,,,,,
            ----------------------微信支付账单明细列表--------------------,,,,,,,,
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-11-28 09:42:15,商户消费,瑞幸咖啡(中关村店),"生椰拿铁",支出,¥28.00,零钱,支付成功,42000024012026112801	,M001	,"/"
            2026-11-27 18:10:00,商户消费,零钱通,转入零钱通,/,¥500.00,零钱,支付成功,42000024012026112802	,M002	,"/"
            2026-11-26 12:30:00,商户消费,美团外卖,午餐,支出,¥35.50,零钱,已全额退款,42000024012026112803	,M003	,"/"
            2026-11-25 10:00:00,转账,公司财务,报销,收入,¥120.00,零钱,已存入零钱,42000024012026112804	,M004	,"差旅"
        """.trimIndent()
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + csv.toByteArray(Charsets.UTF_8)

        val result = HistoricalBillParser.parseBytes("微信支付账单(20261101-20261130).csv", bytes)

        assertEquals("微信支付", result.detectedProvider)
        assertEquals(2, result.drafts.size)
        assertEquals(2, result.skippedNonLedger)
        assertEquals(0, result.skippedMalformed)

        val coffee = result.drafts[0]
        assertEquals("瑞幸咖啡(中关村店)", coffee.merchant)
        assertEquals(2800L, coffee.amountFen)
        assertEquals(EntryKind.Expense, coffee.kind)
        assertEquals(Category.Food, coffee.category)
        assertEquals("42000024012026112801", coffee.tradeRef)
        assertEquals(LocalDateTime.of(2026, 11, 28, 9, 42, 15), coffee.occurredAt)

        val income = result.drafts[1]
        assertEquals(EntryKind.Income, income.kind)
        assertEquals(12000L, income.amountFen)
        assertEquals(Category.Salary, income.category)
    }

    @Test
    fun parsesAlipayGb18030CsvWithCategoriesAndSkipsClosed() {
        val csv = """
            支付宝交易记录明细查询
            账号:[test@example.com]
            ------------------------------------------------------------------------------------
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-11-20 08:24:10,交通出行,城市地铁,metro@ali,地铁乘车,支出,6.80,花呗,交易成功,202611202200140001,S001,
            2026-11-19 20:05:00,日用百货,盒马鲜生,hema@ali,生鲜采购,支出,128.50,余额宝,交易关闭,202611192200140002,S002,
            2026-11-18 14:15:30,投资理财,余额宝,yeb@ali,转入,不计收支,1000.00,银行卡,交易成功,202611182200140003,S003,
            2026-12-09 11:20:00,餐饮美食,星巴克,sbux@ali,美式咖啡,支出,32.00,余额,交易成功,202612092200140004,S004,
        """.trimIndent()
        val gbBytes = csv.toByteArray(Charset.forName("GB18030"))

        val result = HistoricalBillParser.parseBytes("alipay_record_20261209.csv", gbBytes)

        assertEquals("支付宝", result.detectedProvider)
        assertEquals(2, result.drafts.size)
        assertEquals(2, result.skippedNonLedger)
        assertEquals(Category.Transport, result.drafts[0].category)
        assertEquals(680L, result.drafts[0].amountFen)
        assertEquals(Category.Food, result.drafts[1].category)
        assertEquals(3200L, result.drafts[1].amountFen)
    }

    @Test
    fun parsesWeChatXlsxWorkbookWithExcelSerialDate() {
        // 2026-11-15 12:00:00 -> days since 1899-12-30 = 46341, 12:00 = .5 -> 46341.5
        val sharedStringsXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                <si><t>微信支付账单明细</t></si>
                <si><t>交易时间</t></si>
                <si><t>交易对方</t></si>
                <si><t>商品</t></si>
                <si><t>收/支</t></si>
                <si><t>金额(元)</t></si>
                <si><t>当前状态</t></si>
                <si><t>交易单号</t></si>
                <si><t>便利蜂</t></si>
                <si><t>早餐</t></si>
                <si><t>支出</t></si>
                <si><t>¥19.80</t></si>
                <si><t>支付成功</t></si>
                <si><t>4200009999</t></si>
            </sst>
        """.trimIndent()

        val sheetXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                <sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c></row>
                    <row r="2">
                        <c r="A2" t="s"><v>1</v></c>
                        <c r="B2" t="s"><v>2</v></c>
                        <c r="C2" t="s"><v>3</v></c>
                        <c r="D2" t="s"><v>4</v></c>
                        <c r="E2" t="s"><v>5</v></c>
                        <c r="F2" t="s"><v>6</v></c>
                        <c r="G2" t="s"><v>7</v></c>
                    </row>
                    <row r="3">
                        <c r="A3"><v>46341.5</v></c>
                        <c r="B3" t="s"><v>8</v></c>
                        <c r="C3" t="s"><v>9</v></c>
                        <c r="D3" t="s"><v>10</v></c>
                        <c r="E3" t="s"><v>11</v></c>
                        <c r="F3" t="s"><v>12</v></c>
                        <c r="G3" t="s"><v>13</v></c>
                    </row>
                </sheetData>
            </worksheet>
        """.trimIndent()

        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("xl/sharedStrings.xml"))
            zos.write(sharedStringsXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            zos.write(sheetXml.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }

        val parsed = HistoricalBillParser.parseBytes("微信支付账单.xlsx", baos.toByteArray())
        assertEquals("微信支付", parsed.detectedProvider)
        assertEquals(1, parsed.drafts.size)
        val entry = parsed.drafts.single()
        assertEquals("便利蜂", entry.merchant)
        assertEquals(1980L, entry.amountFen)
        assertEquals(LocalDateTime.of(2026, 11, 15, 12, 0, 0), entry.occurredAt)
    }

    @Test
    fun deduplicatesAgainstConfirmedAndPendingNotifications() {
        val existing = listOf(
            // Confirmed notification with exact tradeRef
            LedgerEntry(
                id = 1L,
                merchant = "瑞幸咖啡",
                amountFen = 2800L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 9, 42, 30),
                kind = EntryKind.Expense,
                source = EntrySource.Notification,
                provider = "微信支付",
                tradeRef = "WX-REF-001",
            ),
            // Confirmed notification WITHOUT tradeRef and blank merchant
            LedgerEntry(
                id = 2L,
                merchant = "",
                amountFen = 3960L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 12, 10, 45),
                kind = EntryKind.Expense,
                source = EntrySource.Notification,
                provider = "微信支付",
            ),
        )
        val pending = listOf(
            PendingReceipt(
                key = "p1",
                draft = EntryDraft(
                    merchant = "城市地铁",
                    amountFen = 680L,
                    category = Category.Transport,
                    occurredAt = LocalDateTime.of(2026, 12, 9, 8, 25, 0),
                    kind = EntryKind.Expense,
                    source = EntrySource.Notification,
                    provider = "支付宝",
                ),
            ),
        )

        val incoming = listOf(
            // Dup 1: matches tradeRef
            EntryDraft(
                merchant = "瑞幸咖啡(朝阳店)",
                amountFen = 2800L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 9, 42, 10),
                kind = EntryKind.Expense,
                source = EntrySource.Import,
                provider = "微信支付",
                tradeRef = "WX-REF-001",
            ),
            // Dup 2: matches blank-merchant notification within 3 min
            EntryDraft(
                merchant = "便利蜂(建国门店)",
                amountFen = 3960L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 12, 10, 10),
                kind = EntryKind.Expense,
                source = EntrySource.Import,
                provider = "微信支付",
                tradeRef = "WX-REF-002",
            ),
            // Dup 3: matches pending notification within 10 min
            EntryDraft(
                merchant = "城市地铁",
                amountFen = 680L,
                category = Category.Transport,
                occurredAt = LocalDateTime.of(2026, 12, 9, 8, 24, 20),
                kind = EntryKind.Expense,
                source = EntrySource.Import,
                provider = "支付宝",
                tradeRef = "ALI-REF-003",
            ),
            // Unique new historical entry from last month
            EntryDraft(
                merchant = "京东自营",
                amountFen = 19900L,
                category = Category.Shopping,
                occurredAt = LocalDateTime.of(2026, 11, 11, 20, 0, 0),
                kind = EntryKind.Expense,
                source = EntrySource.Import,
                provider = "支付宝",
                tradeRef = "ALI-REF-004",
            ),
        )

        val plan = BillDeduplicator.plan(incoming, existing, pending)
        assertEquals(1, plan.toImport.size)
        assertEquals("京东自营", plan.toImport.single().merchant)
        assertEquals(3, plan.duplicates.size)
        assertTrue(plan.duplicates.any { it.reason == DuplicateReason.MatchedNotification })
        assertTrue(plan.duplicates.any { it.reason == DuplicateReason.MatchedPendingNotification })
    }

    @Test
    fun previousMonthImportsNeverDeductFromCurrentMonthBudget() {
        val currentMonth = YearMonth.of(2026, 12)
        val monthlyBudgetFen = 300_000L // ¥3,000.00

        val currentEntries = listOf(
            LedgerEntry(
                id = 1L,
                merchant = "楼下咖啡",
                amountFen = 12_770L, // ¥127.70 in Dec 2026
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 9, 30),
                kind = EntryKind.Expense,
                source = EntrySource.Notification,
                provider = "微信支付",
            ),
        )
        val before = monthlyTotals(currentEntries, currentMonth)
        assertEquals(287_230L, before.budgetBalanceFen(monthlyBudgetFen))

        // Import 3 large historical expenses from November 2026
        val importedLastMonth = listOf(
            LedgerEntry(2L, "上月房租", 250_000L, Category.Home, LocalDateTime.of(2026, 11, 5, 10, 0), source = EntrySource.Import, provider = "支付宝"),
            LedgerEntry(3L, "双十一购物", 180_000L, Category.Shopping, LocalDateTime.of(2026, 11, 11, 0, 5), source = EntrySource.Import, provider = "支付宝"),
            LedgerEntry(4L, "上月月末聚餐", 45_000L, Category.Food, LocalDateTime.of(2026, 11, 30, 23, 59), source = EntrySource.Import, provider = "微信支付"),
        )

        val after = monthlyTotals(currentEntries + importedLastMonth, currentMonth)
        assertEquals(12_770L, after.expenseFen)
        assertEquals(287_230L, after.budgetBalanceFen(monthlyBudgetFen))

        // Last month's own totals reflect the imported historical bills accurately
        val novTotals = monthlyTotals(currentEntries + importedLastMonth, YearMonth.of(2026, 11))
        assertEquals(475_000L, novTotals.expenseFen)
    }

    @Test
    fun backfillsMissingMerchantCategoryAndTradeRefOnMatchedNotification() {
        val existing = listOf(
            LedgerEntry(
                id = 42L,
                merchant = "",
                amountFen = 3960L,
                category = Category.Other,
                occurredAt = LocalDateTime.of(2026, 12, 9, 12, 10, 45),
                note = "",
                kind = EntryKind.Expense,
                source = EntrySource.Notification,
                provider = "微信支付",
                tradeRef = "",
            ),
        )
        val incoming = listOf(
            EntryDraft(
                merchant = "便利蜂(建国门店)",
                amountFen = 3960L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 12, 10, 12),
                note = "午餐便当",
                kind = EntryKind.Expense,
                source = EntrySource.Import,
                provider = "微信支付",
                tradeRef = "42000024012026120901",
            ),
        )

        val plan = BillDeduplicator.plan(incoming, existing)
        assertEquals(0, plan.toImport.size)
        assertEquals(1, plan.duplicates.size)
        assertEquals(1, plan.backfills.size)

        val bf = plan.backfills.single()
        assertEquals(42L, bf.entryId)
        assertEquals("便利蜂(建国门店)", bf.newMerchant)
        assertEquals("42000024012026120901", bf.newTradeRef)
        assertEquals(Category.Food, bf.newCategory)
        assertEquals("午餐便当", bf.newNote)
    }

    @Test
    fun notificationParserExtractsMerchantTradeRefAndCategoryForRealWorldFormats() {
        // 1. Multi-label notification (previously discarded by singleOrNull!)
        val multiField = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "k1",
            postTime = 1_765_250_000_000L,
            titles = listOf("微信支付"),
            details = listOf(
                "支付成功 ¥28.00\n商户简称：瑞幸咖啡\n商户全称：瑞幸咖啡(北京)有限公司\n微信支付单号：4200002412345678\n商户订单号：M20261209001",
            ),
        )
        assertEquals("瑞幸咖啡", multiField?.merchant)
        assertEquals("4200002412345678", multiField?.tradeRef)
        assertEquals(Category.Food, multiField?.category)

        // 2. Natural phrasing "在<商户>消费"
        val atMerchant = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "k2",
            postTime = 1_765_250_100_000L,
            titles = listOf("支付宝"),
            details = listOf("你在城市地铁消费了6.80元，订单号：2026120900881234"),
        )
        assertEquals("城市地铁", atMerchant?.merchant)
        assertEquals(680L, atMerchant?.amountFen)
        assertEquals("2026120900881234", atMerchant?.tradeRef)
        assertEquals(Category.Transport, atMerchant?.category)

        // 3. Natural phrasing without "你/您" prefix: "已向<商户>付款"
        val shortPhrase = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "k3",
            postTime = 1_765_250_200_000L,
            titles = listOf("微信支付"),
            details = listOf("已向便利蜂付款¥39.60"),
        )
        assertEquals("便利蜂", shortPhrase?.merchant)
        assertEquals(3960L, shortPhrase?.amountFen)
        assertEquals(Category.Food, shortPhrase?.category)
    }

    @Test
    fun refundOffsetsExpenseAndBudgetWithoutInflatingIncome() {
        val month = YearMonth.of(2026, 12)
        val entries = listOf(
            LedgerEntry(1L, "淘宝商城", 10_000L, Category.Shopping, LocalDateTime.of(2026, 12, 3, 14, 0), kind = EntryKind.Expense),
            LedgerEntry(2L, "淘宝商城", 3_000L, Category.Shopping, LocalDateTime.of(2026, 12, 5, 16, 0), kind = EntryKind.Refund),
        )
        val totals = monthlyTotals(entries, month)
        assertEquals(0L, totals.incomeFen)
        assertEquals(7_000L, totals.expenseFen)
        assertEquals(3_000L, totals.refundFen)
        assertEquals(23_000L, totals.budgetBalanceFen(30_000L))
    }

    @Test
    fun parsesWeChatAndAlipayRefundsAndHandlesFullRefundPairing() {
        val weChatCsv = """
            微信支付账单明细,,,,,,,,
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-01 10:00:00,商户消费,优衣库,外套,支出,¥100.00,零钱,已退款(￥30.00),WX1001,M1,"/"
            2026-12-02 11:00:00,商户消费退款,优衣库,外套部分退,收入,¥30.00,零钱,已存入零钱,WX1002,M2,"/"
            2026-12-03 12:00:00,商户消费,美团外卖,午餐,支出,¥35.50,零钱,已全额退款,WX1003,M3,"/"
            2026-12-03 12:05:00,商户消费退款,美团外卖,午餐退款,收入,¥35.50,零钱,已存入零钱,WX1004,M4,"/"
        """.trimIndent()
        val parsedWx = HistoricalBillParser.parseBytes("微信支付账单.csv", weChatCsv.toByteArray(Charsets.UTF_8))
        assertEquals(3, parsedWx.drafts.size) // 1 partial expense + 1 partial refund + 1 paired full refund
        assertEquals(EntryKind.Expense, parsedWx.drafts[0].kind)
        assertEquals(EntryKind.Refund, parsedWx.drafts[1].kind)
        assertEquals(3_000L, parsedWx.drafts[1].amountFen)
        assertEquals(EntryKind.Refund, parsedWx.drafts[2].kind)
        assertTrue(parsedWx.drafts[2].pairedWithSkippedFullRefund)

        // Case A: Clean ledger -> paired full refund skipped so net is 100 - 30 = 70
        val cleanPlan = BillDeduplicator.plan(parsedWx.drafts, emptyList())
        assertEquals(2, cleanPlan.toImport.size)
        assertEquals(1, cleanPlan.duplicates.size)
        assertEquals(DuplicateReason.PairedFullRefund, cleanPlan.duplicates.single().reason)
        val cleanTotals = monthlyTotals(cleanPlan.toImport.mapIndexed { idx, d -> d.toEntry(idx + 1L) }, YearMonth.of(2026, 12))
        assertEquals(7_000L, cleanTotals.expenseFen)
        assertEquals(0L, cleanTotals.incomeFen)

        // Case B: Ledger already has the notification Expense for 美团外卖 ¥35.50 -> paired refund IS imported to offset it!
        val priorNotification = listOf(
            LedgerEntry(
                id = 99L,
                merchant = "美团外卖",
                amountFen = 3_550L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 3, 12, 0, 15),
                kind = EntryKind.Expense,
                source = EntrySource.Notification,
                provider = "微信支付",
            ),
        )
        val offsetPlan = BillDeduplicator.plan(parsedWx.drafts, priorNotification)
        assertEquals(3, offsetPlan.toImport.size)
        val combined = priorNotification + offsetPlan.toImport.mapIndexed { idx, d -> d.toEntry(idx + 1L) }
        val offsetTotals = monthlyTotals(combined, YearMonth.of(2026, 12))
        assertEquals(7_000L, offsetTotals.expenseFen)

        // Alipay partial refund with 不计收支 + 退款成功
        val alipayCsv = """
            交易时间,交易分类,交易对方,对方账号,商品说明,收/支,金额,收/付款方式,交易状态,交易订单号,商家订单号,备注
            2026-12-04 09:00:00,日用百货,盒马鲜生,hm@ali,生鲜,支出,100.00,花呗,交易成功,ALI2001,S1,
            2026-12-04 15:00:00,日用百货,盒马鲜生,hm@ali,退款-生鲜,不计收支,25.00,花呗,退款成功,ALI2002,S2,
        """.trimIndent()
        val parsedAli = HistoricalBillParser.parseBytes("alipay_record.csv", alipayCsv.toByteArray(Charsets.UTF_8))
        assertEquals(2, parsedAli.drafts.size)
        assertEquals(EntryKind.Expense, parsedAli.drafts[0].kind)
        assertEquals(EntryKind.Refund, parsedAli.drafts[1].kind)
        assertEquals(2_500L, parsedAli.drafts[1].amountFen)
    }

    @Test
    fun notificationParserHandlesRefundAndPreservesConditionalRefund() {
        val refundPayload = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "ref-1",
            postTime = 1_765_260_000_000L,
            titles = listOf("微信支付退款通知"),
            details = listOf("退款到账 ¥28.00\n商户名称：瑞幸咖啡\n退款单号：RF202612090001"),
        )
        assertEquals(EntryKind.Refund, refundPayload?.kind)
        assertEquals(2_800L, refundPayload?.amountFen)
        assertEquals("瑞幸咖啡", refundPayload?.merchant)
        assertEquals("RF202612090001", refundPayload?.tradeRef)
        assertEquals(Category.Food, refundPayload?.category)

        val normalExpense = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "exp-1",
            postTime = 1_765_260_100_000L,
            titles = listOf("微信支付"),
            details = listOf("支付成功 ¥28.00，商户名称：瑞幸咖啡，如需退款请联系商户"),
        )
        assertEquals(EntryKind.Expense, normalExpense?.kind)
        assertEquals(2_800L, normalExpense?.amountFen)
    }

    @Test
    fun longTermExpenseAmortizesAcrossMonthsAndProtectsBudget() {
        val laptop = LedgerEntry(
            id = 10L,
            merchant = "Apple Store",
            amountFen = 120_005L, // ¥1,200.05 across 12 months
            category = Category.Shopping,
            occurredAt = LocalDateTime.of(2026, 12, 9, 14, 0),
            kind = EntryKind.Expense,
            amortizationMonths = 12,
        )

        // Exact sum across 12 active months equals original amountFen to the penny
        var sum = 0L
        val start = YearMonth.of(2026, 12)
        for (i in 0 until 12) {
            val m = start.plusMonths(i.toLong())
            val share = laptop.monthlyShareFen(m)
            assertEquals(if (i < 5) 10_001L else 10_000L, share)
            sum += share
        }
        assertEquals(120_005L, sum)
        assertEquals(0L, laptop.monthlyShareFen(YearMonth.of(2026, 11)))
        assertEquals(0L, laptop.monthlyShareFen(YearMonth.of(2027, 12)))

        val decTotals = monthlyTotals(listOf(laptop), YearMonth.of(2026, 12))
        assertEquals(10_001L, decTotals.expenseFen)
        assertEquals(10_001L, decTotals.longTermShareFen)
        assertEquals(1, decTotals.longTermActiveCount)
        assertEquals(289_999L, decTotals.budgetBalanceFen(300_000L))
    }

    @Test
    fun excludedIncomeIsOmittedFromMonthlyIncomeTotal() {
        val month = YearMonth.of(2026, 12)
        val entries = listOf(
            LedgerEntry(
                id = 1L,
                merchant = "月度工资",
                amountFen = 920_000L,
                category = Category.Salary,
                occurredAt = LocalDateTime.of(2026, 12, 5, 10, 0),
                kind = EntryKind.Income,
                excludeFromIncome = true,
            ),
            LedgerEntry(
                id = 2L,
                merchant = "闲鱼出物",
                amountFen = 50_000L,
                category = Category.Other,
                occurredAt = LocalDateTime.of(2026, 12, 8, 15, 0),
                kind = EntryKind.Income,
                excludeFromIncome = false,
            ),
        )
        val totals = monthlyTotals(entries, month)
        assertEquals(50_000L, totals.incomeFen)
        assertEquals(1, totals.excludedIncomeCount)
    }

    @Test
    fun deduplicatesManualEntryWithinTenMinutesUsingBillMerchant() {
        val manual = LedgerEntry(
            id = 55L,
            merchant = "楼下奶茶",
            amountFen = 1_800L,
            category = Category.Food,
            occurredAt = LocalDateTime.of(2026, 12, 9, 12, 5, 0),
            kind = EntryKind.Expense,
            source = EntrySource.Manual,
        )
        val billWithinTenMin = EntryDraft(
            merchant = "霸王茶姬(国贸店)",
            amountFen = 1_800L,
            category = Category.Other,
            occurredAt = LocalDateTime.of(2026, 12, 9, 12, 0, 0),
            kind = EntryKind.Expense,
            source = EntrySource.Import,
            provider = "微信支付",
            tradeRef = "WX-MANUAL-001",
        )
        val billOutsideTenMin = EntryDraft(
            merchant = "霸王茶姬(国贸店)",
            amountFen = 1_800L,
            category = Category.Food,
            occurredAt = LocalDateTime.of(2026, 12, 9, 12, 20, 0),
            kind = EntryKind.Expense,
            source = EntrySource.Import,
            provider = "微信支付",
            tradeRef = "WX-MANUAL-002",
        )

        val plan = BillDeduplicator.plan(listOf(billWithinTenMin, billOutsideTenMin), listOf(manual))
        assertEquals(1, plan.toImport.size)
        assertEquals("WX-MANUAL-002", plan.toImport.single().tradeRef)

        assertEquals(1, plan.duplicates.size)
        assertEquals(DuplicateReason.MatchedManualEntry, plan.duplicates.single().reason)
        val bf = plan.backfills.single()
        assertEquals(55L, bf.entryId)
        assertEquals("霸王茶姬(国贸店)", bf.newMerchant)
        assertEquals("WX-MANUAL-001", bf.newTradeRef)
        assertEquals("微信支付", bf.newProvider)
        assertEquals(null, bf.newCategory) // Preserves user's manually chosen Category.Food
        assertEquals("别称：楼下奶茶", bf.newNote)
    }

    @Test
    fun infersSubCategoriesByKeywordAndTimeOfDayAndBackfills() {
        // Keyword priority beats time-of-day
        assertEquals(
            "饮品咖啡",
            CategoryInference.inferSubCategory(
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 8, 30),
                merchant = "瑞幸咖啡",
            ),
        )
        assertEquals(
            "甜点零食",
            CategoryInference.inferSubCategory(
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 19, 15),
                merchant = "好利来蛋糕店",
            ),
        )
        // Time-of-day fallback for generic restaurants
        assertEquals(
            "早餐",
            CategoryInference.inferSubCategory(
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 8, 10),
                merchant = "沙县小吃",
            ),
        )
        assertEquals(
            "午餐",
            CategoryInference.inferSubCategory(
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 12, 20),
                merchant = "沙县小吃",
            ),
        )
        assertEquals(
            "晚餐",
            CategoryInference.inferSubCategory(
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 18, 45),
                merchant = "沙县小吃",
            ),
        )
        assertEquals(
            "宵夜聚餐",
            CategoryInference.inferSubCategory(
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 22, 30),
                merchant = "沙县小吃",
            ),
        )
        // Transport & Salary keywords
        assertEquals("公共交通", CategoryInference.inferSubCategory(Category.Transport, merchant = "城市地铁"))
        assertEquals("打车", CategoryInference.inferSubCategory(Category.Transport, merchant = "滴滴出行"))
        assertEquals("报销", CategoryInference.inferSubCategory(Category.Salary, merchant = "公司财务", item = "差旅报销"))

        // Historical bill import auto-populates subCategory
        val csv = """
            交易时间,交易类型,交易对方,商品,收/支,金额(元),支付方式,当前状态,交易单号,商户单号,备注
            2026-12-09 18:32:00,商户消费,沙县小吃,拌面,支出,¥16.00,零钱,支付成功,WXSUB001,M1,"/"
            2026-12-09 11:28:00,商户消费,蜜雪冰城,柠檬水,支出,¥5.40,零钱,支付成功,WXSUB002,M2,"/"
        """.trimIndent()
        val parsed = HistoricalBillParser.parseBytes("微信支付账单.csv", csv.toByteArray(Charsets.UTF_8))
        assertEquals("晚餐", parsed.drafts[0].subCategory)
        assertEquals("饮品咖啡", parsed.drafts[1].subCategory)

        // Backfills missing subCategory onto existing entry of the same category
        val existingWithoutSub = listOf(
            LedgerEntry(
                id = 88L,
                merchant = "沙县小吃",
                amountFen = 1_600L,
                category = Category.Food,
                occurredAt = LocalDateTime.of(2026, 12, 9, 18, 32, 10),
                kind = EntryKind.Expense,
                source = EntrySource.Notification,
                provider = "微信支付",
                subCategory = "",
            ),
        )
        val plan = BillDeduplicator.plan(listOf(parsed.drafts[0]), existingWithoutSub)
        assertEquals("晚餐", plan.backfills.single().newSubCategory)
    }

    @Test
    fun linkedRefundOffsetsNormalCrossMonthAndLongTermExpensesAccurately() {
        val novNormal = LedgerEntry(
            id = 101L,
            merchant = "盒马鲜生",
            amountFen = 10_000L, // ¥100 in Nov
            category = Category.Shopping,
            occurredAt = LocalDateTime.of(2026, 11, 28, 19, 0),
            kind = EntryKind.Expense,
        )
        val decLinkedRefundForNormal = LedgerEntry(
            id = 102L,
            merchant = "朋友转账AA",
            amountFen = 3_000L, // ¥30 received in Dec, linked to Nov expense
            category = Category.Shopping,
            occurredAt = LocalDateTime.of(2026, 12, 2, 10, 0),
            kind = EntryKind.Refund,
            refundTargetEntryId = 101L,
        )
        val normalEntries = listOf(novNormal, decLinkedRefundForNormal)
        val novTotals = monthlyTotals(normalEntries, YearMonth.of(2026, 11))
        val decTotals = monthlyTotals(normalEntries, YearMonth.of(2026, 12))
        assertEquals(7_000L, novTotals.expenseFen)
        assertEquals(3_000L, novTotals.refundFen)
        assertEquals(0L, decTotals.expenseFen)
        assertEquals(0L, decTotals.incomeFen)

        // Long-term expense: ¥1,200 over 12 months (¥100/mo) with ¥240 linked refund -> ¥80/mo across all 12 months
        val laptop = LedgerEntry(
            id = 201L,
            merchant = "Apple Store",
            amountFen = 120_000L,
            category = Category.Shopping,
            occurredAt = LocalDateTime.of(2026, 11, 10, 14, 0),
            kind = EntryKind.Expense,
            amortizationMonths = 12,
        )
        val rebate = LedgerEntry(
            id = 202L,
            merchant = "国补退差价",
            amountFen = 24_000L,
            category = Category.Shopping,
            occurredAt = LocalDateTime.of(2026, 12, 5, 11, 0),
            kind = EntryKind.Refund,
            refundTargetEntryId = 201L,
        )
        val longTermEntries = listOf(laptop, rebate)
        val novLt = monthlyTotals(longTermEntries, YearMonth.of(2026, 11))
        val decLt = monthlyTotals(longTermEntries, YearMonth.of(2026, 12))
        assertEquals(8_000L, novLt.expenseFen)
        assertEquals(8_000L, novLt.longTermShareFen)
        assertEquals(2_000L, novLt.refundFen)
        assertEquals(8_000L, decLt.expenseFen)
        assertEquals(8_000L, decLt.longTermShareFen)
        assertEquals(2_000L, decLt.refundFen)
    }

    @Test
    fun notificationParserCapturesPersonalTransferIncomeAndIgnoresPendingRequests() {
        val alipayTransfer = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "tr-1",
            postTime = 1_765_270_000_000L,
            titles = listOf("支付宝"),
            details = listOf("张三向你转账 50.00元"),
        )
        assertEquals(EntryKind.Income, alipayTransfer?.kind)
        assertEquals(5_000L, alipayTransfer?.amountFen)
        assertEquals("张三", alipayTransfer?.merchant)

        val weChatServiceTransfer = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "tr-2",
            postTime = 1_765_270_100_000L,
            titles = listOf("微信支付"),
            details = listOf("转账到账 ¥36.50\n转账方：李四"),
        )
        assertEquals(EntryKind.Income, weChatServiceTransfer?.kind)
        assertEquals(3_650L, weChatServiceTransfer?.amountFen)
        assertEquals("李四", weChatServiceTransfer?.merchant)

        val weChatChatTransfer = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "tr-3",
            postTime = 1_765_270_200_000L,
            titles = listOf("王五"),
            details = listOf("[转账]已收款 ¥25.00"),
        )
        assertEquals(EntryKind.Income, weChatChatTransfer?.kind)
        assertEquals(2_500L, weChatChatTransfer?.amountFen)
        assertEquals("王五", weChatChatTransfer?.merchant)

        val pendingTransfer = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "tr-4",
            postTime = 1_765_270_300_000L,
            titles = listOf("王五"),
            details = listOf("[转账]朋友向你发起了一笔转账，请确认收款 ¥50.00"),
        )
        assertEquals(null, pendingTransfer)
    }

    @Test
    fun notificationParserHandlesAlipayTradeReminderWithPromotionalTail() {
        // Exact real-world Alipay notification with bare "交易提醒" title and promo tail containing two extra amounts
        val alipayReminder = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "ali-rem-1",
            postTime = 1_765_360_860_000L,
            titles = listOf("交易提醒"),
            details = listOf("你有一笔6.88元的支出，领最高2.7元满5元提现。"),
        )
        assertEquals(EntryKind.Expense, alipayReminder?.kind)
        assertEquals(688L, alipayReminder?.amountFen)

        // Promo tail mentioning "现金红包" must NOT reject a genuine payment notification
        val withPromoHongbao = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "ali-rem-2",
            postTime = 1_765_360_900_000L,
            titles = listOf("动账提醒"),
            details = listOf("你有一笔18.50元的消费，领最高8.8元现金红包！"),
        )
        assertEquals(EntryKind.Expense, withPromoHongbao?.kind)
        assertEquals(1_850L, withPromoHongbao?.amountFen)

        // Symmetric income & refund phrasings under bare reminder titles
        val incomeReminder = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "ali-rem-3",
            postTime = 1_765_360_950_000L,
            titles = listOf("交易提醒"),
            details = listOf("你有一笔120.00元的收入，满10元可参与抽奖。"),
        )
        assertEquals(EntryKind.Income, incomeReminder?.kind)
        assertEquals(12_000L, incomeReminder?.amountFen)

        val refundReminder = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "ali-rem-4",
            postTime = 1_765_361_000_000L,
            titles = listOf("退款提醒"),
            details = listOf("你有一笔15.00元的退款已退回原支付方式。"),
        )
        assertEquals(EntryKind.Refund, refundReminder?.kind)
        assertEquals(1_500L, refundReminder?.amountFen)
    }

    @Test
    fun notificationParserCoversRealWorldWeChatAndAlipayTemplatesAndBlocksFalsePositives() {
        // 1. Alipay channel + merchant + trailing account balance noise
        val channelPay = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "rw-1",
            postTime = 1_765_362_000_000L,
            titles = listOf("交易提醒"),
            details = listOf("您于12月10日通过花呗成功向星巴克支付32.00元。当前账户可用余额1280.00元。"),
        )
        assertEquals(EntryKind.Expense, channelPay?.kind)
        assertEquals(3_200L, channelPay?.amountFen)
        assertEquals("星巴克", channelPay?.merchant)
        assertEquals(Category.Food, channelPay?.category)
        assertEquals("饮品咖啡", channelPay?.subCategory)

        // 2. WeChat auto-deduction subscription receipt
        val autoDeduct = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "rw-2",
            postTime = 1_765_362_100_000L,
            titles = listOf("扣费成功通知"),
            details = listOf("您签约的扣费项目已完成自动扣款。\n扣费项目：腾讯视频VIP会员连续包月\n扣费金额：¥19.80"),
        )
        assertEquals(EntryKind.Expense, autoDeduct?.kind)
        assertEquals(1_980L, autoDeduct?.amountFen)
        assertEquals("腾讯视频VIP会员连续包月", autoDeduct?.merchant)
        assertEquals(Category.Leisure, autoDeduct?.category)

        // 3. WeChat folded count prefix "[2条]"
        val folded = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "rw-3",
            postTime = 1_765_362_200_000L,
            titles = listOf("微信"),
            details = listOf("[2条]微信支付：已支付 ¥15.50"),
        )
        assertEquals(EntryKind.Expense, folded?.kind)
        assertEquals(1_550L, folded?.amountFen)

        // 4. WeChat transit code auto-deduct
        val transit = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "rw-4",
            postTime = 1_765_362_300_000L,
            titles = listOf("腾讯乘车码"),
            details = listOf("您本次乘车已由微信免密代扣4.00元"),
        )
        assertEquals(EntryKind.Expense, transit?.kind)
        assertEquals(400L, transit?.amountFen)

        // 5. WeChat family card spend
        val familyCard = PaymentNotificationParser.parse(
            provider = PaymentProvider.WeChat,
            notificationKey = "rw-5",
            postTime = 1_765_362_400_000L,
            titles = listOf("亲属卡交易提醒"),
            details = listOf("妈妈使用亲属卡消费了58.00元"),
        )
        assertEquals(EntryKind.Expense, familyCard?.kind)
        assertEquals(5_800L, familyCard?.amountFen)
        assertEquals("妈妈", familyCard?.merchant)

        // 6. Alipay QR payment received
        val qrIncome = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "rw-6",
            postTime = 1_765_362_500_000L,
            titles = listOf("收款通知"),
            details = listOf("张三通过扫码向你付款10.00元"),
        )
        assertEquals(EntryKind.Income, qrIncome?.kind)
        assertEquals(1_000L, qrIncome?.amountFen)
        assertEquals("张三", qrIncome?.merchant)

        // 7. Alipay Huabei spend with trailing quota noise
        val huabei = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "rw-7",
            postTime = 1_765_362_600_000L,
            titles = listOf("花呗提醒"),
            details = listOf("本笔交易已使用花呗支付42.00元。本月已消费500.00元，还可使用额度4500.00元。"),
        )
        assertEquals(EntryKind.Expense, huabei?.kind)
        assertEquals(4_200L, huabei?.amountFen)

        // 8. Guards: upcoming renewal warning, Huabei bill statement, and Yuebao internal transfer MUST be ignored
        val preRenewal = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "rw-guard-1",
            postTime = 1_765_362_700_000L,
            titles = listOf("扣款预提醒"),
            details = listOf("您订购的会员服务将于24小时后自动续费，预计扣除19.80元。"),
        )
        assertEquals(null, preRenewal)

        val billStatement = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "rw-guard-2",
            postTime = 1_765_362_800_000L,
            titles = listOf("花呗提醒"),
            details = listOf("您的花呗本期账单已出账，本期应还金额1200.00元，请及时还款。"),
        )
        assertEquals(null, billStatement)

        val yuebaoMove = PaymentNotificationParser.parse(
            provider = PaymentProvider.Alipay,
            notificationKey = "rw-guard-3",
            postTime = 1_765_362_900_000L,
            titles = listOf("动账通知"),
            details = listOf("您于12:00成功转入余额宝500.00元。"),
        )
        assertEquals(null, yuebaoMove)
    }
}
