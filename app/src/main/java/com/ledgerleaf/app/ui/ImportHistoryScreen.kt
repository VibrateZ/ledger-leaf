package com.ledgerleaf.app.ui

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.data.PendingReceipt
import com.ledgerleaf.app.importbill.BillDeduplicator
import com.ledgerleaf.app.importbill.BillImportException
import com.ledgerleaf.app.importbill.DuplicateReason
import com.ledgerleaf.app.importbill.HistoricalBillParser
import com.ledgerleaf.app.importbill.ImportCommitResult
import com.ledgerleaf.app.importbill.ImportDeduplicationPlan
import com.ledgerleaf.app.importbill.ParsedBillResult
import com.ledgerleaf.app.importbill.SkippedDuplicate
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.LedgerEntry
import com.ledgerleaf.app.model.formatYuan
import com.ledgerleaf.app.ui.theme.LocalVoxelPalette
import com.ledgerleaf.app.ui.theme.VoxelBadge
import com.ledgerleaf.app.ui.theme.VoxelIconButton
import com.ledgerleaf.app.ui.theme.VoxelPillButton
import com.ledgerleaf.app.ui.theme.VoxelPrimaryButton
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import com.ledgerleaf.app.ui.theme.amount
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val importRowDateTime = DateTimeFormatter.ofPattern("yyyy/M/d HH:mm", Locale.SIMPLIFIED_CHINESE)
private val importMonthLabel = DateTimeFormatter.ofPattern("yyyy年M月", Locale.SIMPLIFIED_CHINESE)

private data class ImportPreviewState(
    val parsed: ParsedBillResult,
    val plan: ImportDeduplicationPlan,
)

@Composable
internal fun ImportHistoryScreen(
    existingEntries: List<LedgerEntry>,
    pendingReceipts: List<PendingReceipt>,
    onCommitImport: (List<EntryDraft>, (ImportCommitResult) -> Unit) -> Unit,
    onBack: () -> Unit,
    saving: Boolean,
    saveError: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    var parsing by remember { mutableStateOf(false) }
    var parseError by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<ImportPreviewState?>(null) }
    var committed by remember { mutableStateOf<ImportCommitResult?>(null) }
    var showDuplicates by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        parsing = true
        parseError = null
        committed = null
        showDuplicates = false
        scope.launch {
            try {
                val (fileName, bytes) = withContext(Dispatchers.IO) { readUriBytes(context, uri) }
                val parsed = withContext(Dispatchers.Default) {
                    HistoricalBillParser.parseBytes(fileName, bytes)
                }
                val plan = withContext(Dispatchers.Default) {
                    BillDeduplicator.plan(parsed.drafts, existingEntries, pendingReceipts)
                }
                preview = ImportPreviewState(parsed, plan)
            } catch (e: BillImportException) {
                preview = null
                parseError = e.message ?: "账单文件解析失败。"
            } catch (_: Exception) {
                preview = null
                parseError = "无法读取所选文件，请确认它是微信或支付宝导出的 CSV / XLSX / ZIP 账单。"
            } finally {
                parsing = false
            }
        }
    }

    fun launchPicker() {
        filePicker.launch(
            arrayOf(
                "text/csv",
                "text/comma-separated-values",
                "text/plain",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "application/zip",
                "*/*",
            ),
        )
    }

    val currentMonth = YearMonth.now()

    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = topInset + 76.dp,
                    bottom = bottomInset + 116.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "import-guide") {
                    VoxelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VoxelShapes.Hero,
                        tier = VoxelTier.Hero,
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                VoxelBadge(
                                    size = 42.dp,
                                    tint = colors.primary,
                                    contentColor = colors.primary,
                                ) {
                                    Icon(VoxelIcons.Import, contentDescription = null, modifier = Modifier.size(21.dp))
                                }
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("支持微信 & 支付宝账单", style = type.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text(
                                        "自动识别 CSV / XLSX / ZIP 与 UTF-8 / GBK 编码",
                                        style = type.bodySmall,
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                            HorizontalDivider(color = voxel.outline.copy(alpha = 0.22f))
                            Text(
                                "• 自动识别交易时间、商户、金额、支出/收入/退款方向与消费分类。\n" +
                                    "• 退款记录将自动冲减当月支出与预算占用，不会虚增收入。\n" +
                                    "• 自动与已有通知、手动记账（±10分钟内以账单商户名为主）查重并回填缺失单号/分类。\n" +
                                    "• 历史月份账单仅归档至原始月份，不会计入本月（${currentMonth.format(importMonthLabel)}）预算扣减。",
                                style = type.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            VoxelPillButton(
                                onClick = ::launchPicker,
                                enabled = !parsing && !saving,
                                selected = preview == null,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            ) {
                                Icon(VoxelIcons.Import, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text(
                                    text = when {
                                        parsing -> "正在解析账单..."
                                        preview == null -> "选择账单文件"
                                        else -> "重新选择文件"
                                    },
                                    style = type.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                    }
                }

                if (parseError != null) {
                    item(key = "parse-error") {
                        VoxelSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = VoxelShapes.Card,
                            tier = VoxelTier.Card,
                            containerColor = colors.errorContainer,
                            contentColor = colors.onErrorContainer,
                        ) {
                            Text(
                                text = parseError.orEmpty(),
                                modifier = Modifier.padding(16.dp),
                                style = type.bodyMedium,
                            )
                        }
                    }
                }

                committed?.let { done ->
                    item(key = "commit-done") {
                        VoxelSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = VoxelShapes.Card,
                            tier = VoxelTier.Hero,
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    "导入完成",
                                    style = type.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = voxel.positiveAccent,
                                )
                                Text(
                                    buildString {
                                        append("成功入账 ${done.importedCount} 笔，自动查重跳过 ${done.duplicateCount} 笔")
                                        if (done.enrichedCount > 0) {
                                            append("，并自动回填补全了 ${done.enrichedCount} 笔已有通知的缺失商户名/单号")
                                        }
                                        append("。历史月份账单已归档至对应月份，本月预算不受上月账单影响。")
                                    },
                                    style = type.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    VoxelPrimaryButton(
                                        onClick = onBack,
                                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                                    ) {
                                        Text("返回账本", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    }
                                    VoxelPillButton(
                                        onClick = ::launchPicker,
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        Text("继续导入", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        }
                    }
                }

                val state = preview
                if (state != null && committed == null) {
                    val toImport = state.plan.toImport
                    val duplicates = state.plan.duplicates
                    val backfills = state.plan.backfills
                    val notificationDups = duplicates.count {
                        it.reason == DuplicateReason.MatchedNotification ||
                            it.reason == DuplicateReason.MatchedPendingNotification
                    }
                    val monthBreakdown = toImport
                        .groupingBy { YearMonth.from(it.occurredAt) }
                        .eachCount()
                        .entries
                        .sortedByDescending { it.key }
                    val historicalCount = toImport.count { YearMonth.from(it.occurredAt) != currentMonth }

                    item(key = "preview-summary") {
                        VoxelSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = VoxelShapes.Card,
                            tier = VoxelTier.Card,
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            state.parsed.fileName,
                                            style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "识别来源：${state.parsed.detectedProvider} · 共读取 ${state.parsed.totalDataRows} 条记录",
                                            style = type.bodySmall,
                                            color = colors.onSurfaceVariant,
                                        )
                                    }
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ImportStatTile(
                                        label = "可入账",
                                        value = "${toImport.size} 笔",
                                        accent = voxel.positiveAccent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    ImportStatTile(
                                        label = "查重跳过",
                                        value = "${duplicates.size} 笔",
                                        accent = voxel.warmAccent,
                                        modifier = Modifier.weight(1f),
                                    )
                                    ImportStatTile(
                                        label = "已忽略",
                                        value = "${state.parsed.skippedNonLedger + state.parsed.skippedMalformed} 笔",
                                        accent = colors.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                if (notificationDups > 0 || backfills.isNotEmpty()) {
                                    Text(
                                        buildString {
                                            if (notificationDups > 0) {
                                                append("其中 $notificationDups 笔已与支付通知入账/待确认记录匹配，将自动跳过避免重复。")
                                            }
                                            if (backfills.isNotEmpty()) {
                                                if (isNotEmpty()) append("\n")
                                                append("同时将自动为 ${backfills.size} 笔已有账单回填补全缺失的商户名、分类或交易单号。")
                                            }
                                        },
                                        style = type.bodySmall,
                                        color = voxel.warmAccent,
                                    )
                                }

                                if (monthBreakdown.isNotEmpty()) {
                                    HorizontalDivider(color = voxel.outline.copy(alpha = 0.22f))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "归属月份分布",
                                            style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = colors.onSurfaceVariant,
                                        )
                                        monthBreakdown.forEach { (ym, count) ->
                                            val note = if (ym == currentMonth) {
                                                "计入本月收支与预算"
                                            } else {
                                                "仅归档历史月份，不扣减本月预算"
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    "${ym.format(importMonthLabel)} · $count 笔",
                                                    style = type.bodySmall.copy(fontWeight = FontWeight.Bold),
                                                )
                                                Text(
                                                    note,
                                                    style = type.labelSmall,
                                                    color = if (ym == currentMonth) colors.primary else voxel.positiveAccent,
                                                )
                                            }
                                        }
                                        if (historicalCount > 0) {
                                            Text(
                                                "已确认：$historicalCount 笔历史月份账单均保留原始交易时间，绝不会扣减本月预算。",
                                                style = type.labelSmall,
                                                color = colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (duplicates.isNotEmpty()) {
                        item(key = "dup-toggle") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "查重跳过明细（${duplicates.size} 笔）",
                                    style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                TextButton(onClick = { showDuplicates = !showDuplicates }) {
                                    Text(if (showDuplicates) "收起" else "展开查看")
                                }
                            }
                        }
                        if (showDuplicates) {
                            items(duplicates.take(30)) { skipped ->
                                DuplicatePreviewRow(skipped)
                            }
                        }
                    }

                    if (toImport.isNotEmpty()) {
                        item(key = "import-list-header") {
                            Text(
                                if (toImport.size > 40) "待入账预览（显示前 40 / ${toImport.size} 笔）"
                                else "待入账预览（${toImport.size} 笔）",
                                style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        items(toImport.take(40)) { draft ->
                            ImportDraftRow(draft)
                        }
                    } else if (backfills.isNotEmpty()) {
                        item(key = "import-backfill-only") {
                            VoxelSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = VoxelShapes.Card,
                                tier = VoxelTier.Row,
                            ) {
                                Text(
                                    "所有收支均已入账，无需新增记录；点击下方按钮即可为 ${backfills.size} 笔已有通知账单回填补全缺失的商户名/单号。",
                                    modifier = Modifier.padding(18.dp),
                                    style = type.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        item(key = "import-nothing-new") {
                            VoxelSurface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = VoxelShapes.Card,
                                tier = VoxelTier.Row,
                            ) {
                                Text(
                                    "该账单中的所有有效收支均已存在于账本中，无需重复导入。",
                                    modifier = Modifier.padding(18.dp),
                                    style = type.bodyMedium,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Translucent top bar
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to voxel.fadeEnd,
                        0.76f to voxel.fadeMid,
                        1f to Color.Transparent,
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                VoxelIconButton(onClick = onBack, size = 44.dp) {
                    Icon(
                        imageVector = VoxelIcons.Back,
                        contentDescription = "返回",
                        modifier = Modifier.size(21.dp),
                    )
                }
                Text("历史账目导入", style = type.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
        }

        // Bottom confirm bar
        val activeState = preview
        val canCommit = activeState != null && committed == null &&
            (activeState.plan.toImport.isNotEmpty() || activeState.plan.backfills.isNotEmpty())
        if (canCommit) {
            val newCount = activeState.plan.toImport.size
            val enrichCount = activeState.plan.backfills.size
            val actionLabel = when {
                saving -> "正在写入账本..."
                newCount > 0 && enrichCount > 0 -> "确认导入 $newCount 笔并补全 $enrichCount 笔"
                newCount > 0 -> "确认导入 $newCount 笔账单"
                else -> "回填补全 $enrichCount 笔已有账单"
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.38f to voxel.fadeMid,
                            1f to voxel.fadeEnd,
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (saveError != null) {
                        Text(saveError, style = type.bodySmall, color = colors.error)
                    }
                    VoxelPrimaryButton(
                        onClick = {
                            onCommitImport(activeState.parsed.drafts) { result ->
                                committed = result
                            }
                        },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            actionLabel,
                            style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    VoxelSurface(
        modifier = modifier,
        shape = VoxelShapes.Control,
        tier = VoxelTier.Subtle,
        extrusion = 2.dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                value,
                style = MaterialTheme.typography.titleSmall.amount.copy(fontWeight = FontWeight.Bold),
                color = accent,
            )
        }
    }
}

@Composable
private fun ImportDraftRow(draft: EntryDraft) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val tint = draft.category.glassTint()
    val isPositive = draft.kind == EntryKind.Income || draft.kind == EntryKind.Refund

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Row,
        tier = VoxelTier.Row,
        extrusion = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoxelBadge(size = 38.dp, tint = tint, contentColor = tint) {
                Icon(draft.category.icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    buildString {
                        if (draft.kind == EntryKind.Refund) append("退款 · ")
                        append("${draft.displayCategoryLabel} · ${draft.merchant}")
                    },
                    style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append(draft.occurredAt.format(importRowDateTime))
                        if (draft.kind == EntryKind.Refund) append(" · 冲减支出")
                    },
                    style = type.bodySmall,
                    color = if (draft.kind == EntryKind.Refund) voxel.positiveAccent else colors.onSurfaceVariant,
                )
            }
            Text(
                (if (isPositive) "+" else "−") + formatYuan(draft.amountFen),
                style = type.titleSmall.amount.copy(fontWeight = FontWeight.Bold),
                color = if (isPositive) voxel.positiveAccent else colors.onSurface,
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun DuplicatePreviewRow(skipped: SkippedDuplicate) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val draft = skipped.draft

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Control,
        tier = VoxelTier.Subtle,
        extrusion = 2.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    draft.merchant,
                    style = type.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    buildString {
                        append("${draft.occurredAt.format(importRowDateTime)} · ${skipped.reason.label}")
                        skipped.backfill?.let { bf ->
                            append(" · 自动补全${bf.summaryLabel}")
                        }
                    },
                    style = type.labelSmall,
                    color = if (skipped.backfill != null) voxel.positiveAccent else voxel.warmAccent,
                )
            }
            Text(
                formatYuan(draft.amountFen),
                style = type.bodyMedium.amount,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

private fun readUriBytes(context: Context, uri: Uri): Pair<String, ByteArray> {
    var displayName = "账单文件"
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
            }
        }
    }
    val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw BillImportException("无法打开所选账单文件。")
    return displayName to bytes
}
