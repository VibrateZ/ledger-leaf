package com.ledgerleaf.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.LedgerEntry
import com.ledgerleaf.app.model.MonthlyTotals
import com.ledgerleaf.app.model.formatYuan
import com.ledgerleaf.app.model.monthlyTotals
import com.ledgerleaf.app.ui.theme.LedgerMotion
import com.ledgerleaf.app.ui.theme.LocalVoxelPalette
import com.ledgerleaf.app.ui.theme.SquircleShape
import com.ledgerleaf.app.ui.theme.VoxelBadge
import com.ledgerleaf.app.ui.theme.VoxelBottomBarClearance
import com.ledgerleaf.app.ui.theme.VoxelIconButton
import com.ledgerleaf.app.ui.theme.VoxelIsometricCube
import com.ledgerleaf.app.ui.theme.VoxelPillButton
import com.ledgerleaf.app.ui.theme.VoxelPrimaryButton
import com.ledgerleaf.app.ui.theme.VoxelShapes
import com.ledgerleaf.app.ui.theme.VoxelSurface
import com.ledgerleaf.app.ui.theme.VoxelTier
import com.ledgerleaf.app.ui.theme.amount
import com.ledgerleaf.app.ui.theme.emphasized
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val ledgerClock = DateTimeFormatter.ofPattern("HH:mm", Locale.SIMPLIFIED_CHINESE)
private val ledgerDateTime = DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.SIMPLIFIED_CHINESE)
private val ledgerMonth = DateTimeFormatter.ofPattern("yyyy 年 M 月", Locale.SIMPLIFIED_CHINESE)
private val compactMonth = DateTimeFormatter.ofPattern("yyyy年M月", Locale.SIMPLIFIED_CHINESE)
private val shortWeekday = DateTimeFormatter.ofPattern("E", Locale.SIMPLIFIED_CHINESE)
private val monthDayOnly = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)
private val longTermPresets = listOf(2, 3, 6, 12, 24, 36)

@Composable
internal fun LedgerScreen(
    entries: List<LedgerEntry>,
    pending: EntryDraft?,
    appliedCategories: Set<Category>,
    period: LedgerPeriod,
    onPeriodChange: (LedgerPeriod) -> Unit,
    onFilter: () -> Unit,
    onConfirm: () -> Unit,
    onManual: () -> Unit,
    onSimulate: (() -> Unit)?,
    onAssist: (() -> Unit)?,
    monthlyBudgetFen: Long?,
    onSetBudget: () -> Unit,
    modifier: Modifier = Modifier,
    pendingCount: Int = 0,
    onEnableNotifications: (() -> Unit)? = null,
    onSetLongTermAmortization: (Long, Int) -> Unit = { _, _ -> },
    onSetExcludeFromIncome: (Long, Boolean) -> Unit = { _, _ -> },
) {
    val today = LocalDate.now()
    val month = YearMonth.from(today)
    val scope = rememberCoroutineScope()
    val currentMonthTotals = remember(entries, month) {
        monthlyTotals(entries, month)
    }
    val filteredEntries = remember(entries, appliedCategories) {
        if (appliedCategories.isEmpty()) entries else entries.filter { it.category in appliedCategories }
    }
    val entriesByDate = remember(filteredEntries) {
        filteredEntries.sortedByDescending { it.occurredAt }
            .groupBy { it.occurredAt.toLocalDate() }
    }
    val entriesByMonth = remember(filteredEntries) {
        filteredEntries.sortedByDescending { it.occurredAt }
            .groupBy { YearMonth.from(it.occurredAt) }
    }
    val periodStarts = remember(filteredEntries, period, today) {
        allPeriodStarts(filteredEntries, period, today)
    }
    val defaultStart = remember(period, today, periodStarts) {
        period.startOf(today).takeIf { it in periodStarts } ?: periodStarts.last()
    }
    var selectedEpochDay by rememberSaveable(period) {
        mutableLongStateOf(defaultStart.toEpochDay())
    }
    val selectedStart = remember(selectedEpochDay, periodStarts, defaultStart) {
        val candidate = LocalDate.ofEpochDay(selectedEpochDay)
        if (candidate in periodStarts) candidate else defaultStart
    }
    val initialPage = remember(periodStarts, selectedStart) {
        periodStarts.indexOf(selectedStart).coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(initialPage = initialPage) { periodStarts.size }

    LaunchedEffect(period) {
        val idx = periodStarts.indexOf(defaultStart).coerceAtLeast(0)
        selectedEpochDay = periodStarts[idx].toEpochDay()
        pagerState.scrollToPage(idx)
    }
    LaunchedEffect(periodStarts) {
        val target = LocalDate.ofEpochDay(selectedEpochDay)
        val idx = periodStarts.indexOf(target).takeIf { it >= 0 }
            ?: periodStarts.indexOf(defaultStart).coerceAtLeast(0)
        selectedEpochDay = periodStarts[idx].toEpochDay()
        if (pagerState.currentPage != idx) {
            pagerState.scrollToPage(idx)
        }
    }
    LaunchedEffect(pagerState, periodStarts) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            periodStarts.getOrNull(page)?.let { start ->
                selectedEpochDay = start.toEpochDay()
            }
        }
    }

    val chartWindowStarts = remember(period, selectedStart, today) {
        period.windowStarts(selectedStart, today)
    }
    val trend = remember(filteredEntries, period, today, chartWindowStarts) {
        spendingTrend(filteredEntries, period, today, chartWindowStarts)
    }
    var inspectedEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    val inspectedEntry = remember(entries, inspectedEntryId) {
        inspectedEntryId?.let { id -> entries.firstOrNull { it.id == id } }
    }
    val haptics = LocalHapticFeedback.current

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = topInset + 72.dp,
            bottom = bottomInset + VoxelBottomBarClearance,
        ),
    ) {
        item(key = "ledger-overview") {
            LedgerOverview(
                month = month,
                totals = currentMonthTotals,
                monthlyBudgetFen = monthlyBudgetFen,
                onSetBudget = onSetBudget,
            )
        }
        item(key = "ledger-intake") {
            LedgerIntake(
                pending = pending,
                onConfirm = onConfirm,
                onManual = onManual,
                onSimulate = onSimulate,
                onAssist = onAssist,
                pendingCount = pendingCount,
                onEnableNotifications = onEnableNotifications,
            )
        }
        item(key = "ledger-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("账单明细", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "点击柱状图或左右滑动切换，长按条目可调整分摊/排除收入",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                }
                if (appliedCategories.isNotEmpty()) {
                    VoxelPillButton(
                        onClick = onFilter,
                        selected = true,
                        contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                    ) {
                        Icon(VoxelIcons.Filter, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text("已选 ${appliedCategories.size} 类", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
        item(key = "ledger-period") {
            LedgerPeriodSelector(period, onPeriodChange)
        }
        item(key = "spending-trend") {
            SpendingTrendChart(
                period = period,
                today = today,
                buckets = trend,
                selectedStart = selectedStart,
                onSelectStart = { target ->
                    selectedEpochDay = target.toEpochDay()
                    val idx = periodStarts.indexOf(target)
                    if (idx >= 0) {
                        scope.launch { pagerState.animateScrollToPage(idx) }
                    }
                },
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        item(key = "period-pager-header") {
            val activeIdx = pagerState.currentPage.coerceIn(0, periodStarts.lastIndex)
            val activeStart = periodStarts[activeIdx]
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    period.detailLabel(activeStart, today),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    VoxelPillButton(
                        onClick = {
                            if (activeIdx > 0) {
                                val prev = activeIdx - 1
                                selectedEpochDay = periodStarts[prev].toEpochDay()
                                scope.launch { pagerState.animateScrollToPage(prev) }
                            }
                        },
                        enabled = activeIdx > 0,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("‹", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                    VoxelPillButton(
                        onClick = {
                            if (activeIdx < periodStarts.lastIndex) {
                                val next = activeIdx + 1
                                selectedEpochDay = periodStarts[next].toEpochDay()
                                scope.launch { pagerState.animateScrollToPage(next) }
                            }
                        },
                        enabled = activeIdx < periodStarts.lastIndex,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text("›", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
        item(key = "period-pager") {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                pageSpacing = 12.dp,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val pageStart = periodStarts[page]
                when (period) {
                    LedgerPeriod.Day -> DayLedgerPage(
                        date = pageStart,
                        entries = entriesByDate[pageStart].orEmpty(),
                        currentMonth = month,
                        appliedCategoriesEmpty = appliedCategories.isEmpty(),
                        onLongPressEntry = { entry ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            inspectedEntryId = entry.id
                        },
                    )
                    LedgerPeriod.Week -> WeekLedgerPage(
                        weekStart = pageStart,
                        today = today,
                        entriesByDate = entriesByDate,
                        currentMonth = month,
                        onLongPressEntry = { entry ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            inspectedEntryId = entry.id
                        },
                    )
                    LedgerPeriod.Month -> MonthLedgerPage(
                        targetMonth = YearMonth.from(pageStart),
                        allEntries = filteredEntries,
                        monthEntries = entriesByMonth[YearMonth.from(pageStart)].orEmpty(),
                        currentMonth = month,
                        onLongPressEntry = { entry ->
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            inspectedEntryId = entry.id
                        },
                    )
                }
            }
        }
    }

    inspectedEntry?.let { entry ->
        EntryLongPressSheet(
            entry = entry,
            currentMonth = month,
            onApplyLongTerm = { months ->
                onSetLongTermAmortization(entry.id, months)
                inspectedEntryId = null
            },
            onToggleExcludeIncome = { exclude ->
                onSetExcludeFromIncome(entry.id, exclude)
                inspectedEntryId = null
            },
            onDismiss = { inspectedEntryId = null },
        )
    }
}

@Composable
private fun LedgerPeriodSelector(period: LedgerPeriod, onSelect: (LedgerPeriod) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val tabShape = SquircleShape(13.dp, 0.72f)

    VoxelSurface(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp),
        shape = VoxelShapes.Control,
        tier = VoxelTier.Card,
        extrusion = 3.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().selectableGroup().padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            LedgerPeriod.entries.forEach { option ->
                val isSelected = period == option
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) voxel.activeChipContent else colors.onSurfaceVariant,
                    animationSpec = LedgerMotion.fastEffectsSpec(),
                    label = "period-text",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(tabShape)
                        .then(
                            if (isSelected) {
                                Modifier
                                    .background(voxel.activeChipFill)
                                    .drawWithContent {
                                        drawContent()
                                        drawOutline(
                                            outline = tabShape.createOutline(size, layoutDirection, this),
                                            color = voxel.outline,
                                            style = Stroke(1.5.dp.toPx()),
                                        )
                                    }
                            } else {
                                Modifier
                            },
                        )
                        .selectable(
                            selected = isSelected,
                            role = Role.Tab,
                            onClick = { onSelect(option) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = option.label,
                        style = if (isSelected) {
                            MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerOverview(
    month: YearMonth,
    totals: MonthlyTotals,
    monthlyBudgetFen: Long?,
    onSetBudget: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val expenses = totals.expenseFen
    val budgetBalance = monthlyBudgetFen?.minus(expenses)
    val spendRatio = if (monthlyBudgetFen != null && monthlyBudgetFen > 0L) {
        (expenses.toDouble() / monthlyBudgetFen).toFloat()
    } else null

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Hero,
        tier = VoxelTier.Hero,
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        month.format(ledgerMonth),
                        style = type.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = buildString {
                            append("收入 ${formatYuan(totals.incomeFen)}")
                            if (totals.excludedIncomeCount > 0) {
                                append(" · 已排除 ${totals.excludedIncomeCount} 笔")
                            }
                        },
                        style = type.labelSmall.amount,
                        color = if (totals.incomeFen > 0L) voxel.positiveAccent else colors.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                VoxelPillButton(
                    onClick = onSetBudget,
                    selected = monthlyBudgetFen != null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = VoxelIcons.Wallet,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        if (monthlyBudgetFen == null) "设置预算" else "调整预算",
                        style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("本月预算结余", style = type.bodyMedium, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            if (budgetBalance == null) {
                Text("未设置预算", style = type.headlineMedium.copy(fontWeight = FontWeight.Bold))
            } else {
                Text(
                    formatYuan(budgetBalance),
                    style = type.displaySmall.amount.copy(fontWeight = FontWeight.ExtraBold),
                    color = if (budgetBalance < 0L) colors.error else colors.onSurface,
                )
            }

            if (monthlyBudgetFen != null && spendRatio != null) {
                val pct = (spendRatio * 100).roundToInt()
                val over = spendRatio > 1f
                val activeCubes = (spendRatio.coerceIn(0f, 1f) * 12f).roundToInt()
                    .let { if (expenses > 0L && it == 0) 1 else it }
                val cubeShape = VoxelShapes.Brick

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "月度预算 ${formatYuan(monthlyBudgetFen)}",
                        style = type.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(
                        text = if (over) "已超支 $pct%" else "已用 $pct%",
                        style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (over) colors.error else voxel.positiveAccent,
                    )
                }
                Spacer(Modifier.height(8.dp))
                // 12-segment Continuous-Squircle Voxel Cube Progress Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    for (i in 0 until 12) {
                        val lit = i < activeCubes
                        val cubeFill = when {
                            !lit -> voxel.cardAltSurface
                            over -> colors.error
                            else -> voxel.positiveAccent
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(13.dp)
                                .clip(cubeShape)
                                .background(cubeFill)
                                .drawWithContent {
                                    drawContent()
                                    drawOutline(
                                        outline = cubeShape.createOutline(size, layoutDirection, this),
                                        color = voxel.outline,
                                        style = Stroke(1.3.dp.toPx()),
                                    )
                                },
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Control,
                tier = VoxelTier.Subtle,
                extrusion = 3.dp,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    VoxelIsometricCube(baseColor = voxel.warmAccent, size = 26.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(1.dp),
                    ) {
                        Text(
                            "本月支出",
                            style = type.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                        )
                        Text(
                            formatYuan(expenses),
                            style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (totals.refundFen > 0L || totals.longTermShareFen > 0L) {
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (totals.refundFen > 0L) {
                                Text(
                                    "已冲减退款 ${formatYuan(totals.refundFen)}",
                                    style = type.labelSmall.amount,
                                    color = voxel.positiveAccent,
                                    maxLines = 1,
                                )
                            }
                            if (totals.longTermShareFen > 0L) {
                                Text(
                                    "含长期分摊 ${formatYuan(totals.longTermShareFen)}",
                                    style = type.labelSmall.amount,
                                    color = colors.primary,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerIntake(
    pending: EntryDraft?,
    onConfirm: () -> Unit,
    onManual: () -> Unit,
    onSimulate: (() -> Unit)?,
    onAssist: (() -> Unit)?,
    pendingCount: Int,
    onEnableNotifications: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current

    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        if (pending != null) {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Card,
                tier = VoxelTier.Card,
                containerColor = voxel.cardAltSurface,
            ) {
                Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 15.dp, bottom = 13.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VoxelBadge(
                            size = 28.dp,
                            tint = voxel.warmAccent,
                            contentColor = voxel.warmAccent,
                        ) {
                            Icon(
                                imageVector = VoxelIcons.BellActive,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                        Text(
                            if (pendingCount > 1) "待确认 · $pendingCount 笔" else "待确认 · ${pending.source.label}",
                            style = type.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = voxel.warmAccent,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            pending.merchant.ifBlank { "商户未提供" },
                            modifier = Modifier.weight(1f),
                            style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            formatYuan(pending.amountFen),
                            style = type.titleLarge.amount.copy(fontWeight = FontWeight.ExtraBold),
                            textAlign = TextAlign.End,
                        )
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        VoxelPillButton(
                            onClick = onManual,
                            contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp),
                        ) {
                            Text("手动记账", style = type.labelLarge.emphasized)
                        }
                        VoxelPrimaryButton(
                            onClick = onConfirm,
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 11.dp),
                        ) {
                            Text("确认入账", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
        if (onSimulate != null && onAssist != null) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                VoxelPillButton(
                    onClick = onSimulate,
                    enabled = pending == null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text("模拟支付通知", style = type.labelMedium)
                }
                VoxelPillButton(
                    onClick = onAssist,
                    enabled = pending == null,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text("手动辅助入账", style = type.labelMedium)
                }
            }
        } else if (onEnableNotifications != null && pending == null) {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Row,
                tier = VoxelTier.Row,
                onClick = onEnableNotifications,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    VoxelBadge(
                        size = 36.dp,
                        tint = colors.primary,
                        contentColor = colors.primary,
                    ) {
                        Icon(
                            imageVector = VoxelIcons.Bell,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text("开启支付通知自动预填", style = type.titleSmall.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "识别微信、支付宝系统通知，确认后再入账",
                            style = type.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Text("前往设置", style = type.labelMedium.copy(fontWeight = FontWeight.Bold), color = colors.primary)
                }
            }
        }
    }
}

@Composable
private fun LedgerRow(
    entry: LedgerEntry,
    period: LedgerPeriod,
    currentMonth: YearMonth,
    onLongPress: () -> Unit,
) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val voxel = LocalVoxelPalette.current
    val merchant = entry.merchant.ifBlank { "未填写商户" }
    val timestamp = entry.occurredAt.format(if (period == LedgerPeriod.Day) ledgerClock else ledgerDateTime)
    val categoryTint = entry.category.glassTint()
    val isIncome = entry.kind == EntryKind.Income
    val isRefund = entry.kind == EntryKind.Refund
    val isLongTerm = entry.isLongTermExpense
    val isExcludedIncome = isIncome && entry.excludeFromIncome

    VoxelSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = VoxelShapes.Row,
        tier = VoxelTier.Row,
        onLongClick = onLongPress,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VoxelBadge(
                size = 42.dp,
                tint = if (isExcludedIncome) colors.onSurfaceVariant else categoryTint,
                contentColor = if (isExcludedIncome) colors.onSurfaceVariant else categoryTint,
            ) {
                Icon(
                    imageVector = entry.category.icon,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        entry.category.label,
                        style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isExcludedIncome) colors.onSurfaceVariant else colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    when {
                        isLongTerm -> EntryTagPill(
                            text = "长期·${entry.amortizationMonths}月",
                            background = colors.primaryContainer,
                            contentColor = colors.onPrimaryContainer,
                        )
                        isRefund -> EntryTagPill(
                            text = "退款冲减",
                            background = voxel.positiveSoft,
                            contentColor = voxel.positiveAccent,
                        )
                        isExcludedIncome -> EntryTagPill(
                            text = "不计入收入",
                            background = voxel.cardAltSurface,
                            contentColor = colors.onSurfaceVariant,
                        )
                    }
                }
                Text(
                    buildString {
                        append("$merchant · $timestamp")
                        if (entry.note.isNotBlank()) append(" · ${entry.note}")
                    },
                    style = type.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                when {
                    isLongTerm -> {
                        val monthlyShare = entry.monthlyShareFen(currentMonth)
                            .takeIf { it > 0L } ?: entry.monthlyShareFen(entry.startMonth)
                        Text(
                            "−${formatYuan(monthlyShare)}/月",
                            style = type.titleSmall.amount.copy(fontWeight = FontWeight.Bold),
                            color = colors.primary,
                            textAlign = TextAlign.End,
                        )
                        Text(
                            "原价 ${formatYuan(entry.amountFen)}",
                            style = type.labelSmall.amount,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.End,
                        )
                    }
                    isRefund -> {
                        Text(
                            "+${formatYuan(entry.amountFen)}",
                            style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                            color = voxel.positiveAccent,
                            textAlign = TextAlign.End,
                        )
                        Text(
                            "冲减支出",
                            style = type.labelSmall,
                            color = voxel.positiveAccent.copy(alpha = 0.85f),
                            textAlign = TextAlign.End,
                        )
                    }
                    isIncome -> {
                        Text(
                            "+${formatYuan(entry.amountFen)}",
                            style = type.titleMedium.amount.copy(
                                fontWeight = FontWeight.Bold,
                                textDecoration = if (isExcludedIncome) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = if (isExcludedIncome) colors.onSurfaceVariant else voxel.positiveAccent,
                            textAlign = TextAlign.End,
                        )
                    }
                    else -> {
                        Text(
                            "−${formatYuan(entry.amountFen)}",
                            style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                            color = colors.onSurface,
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryTagPill(
    text: String,
    background: Color,
    contentColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(SquircleShape(8.dp, 0.70f))
            .background(background)
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = contentColor,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun EntryLongPressSheet(
    entry: LedgerEntry,
    currentMonth: YearMonth,
    onApplyLongTerm: (Int) -> Unit,
    onToggleExcludeIncome: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = voxel.cardSurface,
        contentColor = colors.onSurface,
        tonalElevation = 0.dp,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 40.dp, height = 5.dp)
                    .clip(VoxelShapes.Brick)
                    .background(voxel.outline.copy(alpha = 0.35f)),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 22.dp, end = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (entry.kind) {
                EntryKind.Expense -> {
                    var monthsInput by rememberSaveable(entry.id) {
                        mutableStateOf(if (entry.isLongTermExpense) entry.amortizationMonths.toString() else "12")
                    }
                    val parsedMonths = monthsInput.trim().toIntOrNull()?.takeIf { it in 2..120 }
                    val previewEntry = remember(entry, parsedMonths) {
                        entry.copy(amortizationMonths = parsedMonths ?: 0)
                    }

                    Text(
                        if (entry.isLongTermExpense) "调整长期支出分摊" else "添加到「长期支出」",
                        style = type.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        "设定预计生效时长后，将按月均摊计入有效期内每月的「本月支出」与预算，避免单笔大额消费一次性挤占当月预算。",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    VoxelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VoxelShapes.Control,
                        tier = VoxelTier.Subtle,
                        extrusion = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    entry.merchant.ifBlank { entry.category.label },
                                    style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${entry.category.label} · ${entry.occurredAt.format(ledgerDateTime)}",
                                    style = type.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Text(
                                formatYuan(entry.amountFen),
                                style = type.titleMedium.amount.copy(fontWeight = FontWeight.ExtraBold),
                            )
                        }
                    }

                    Text("选择预计生效时长（月）", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        for (preset in longTermPresets) {
                            val selected = parsedMonths == preset
                            VoxelPillButton(
                                selected = selected,
                                onClick = { monthsInput = preset.toString() },
                                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = when (preset) {
                                        12 -> "12 个月 (1年)"
                                        24 -> "24 个月 (2年)"
                                        36 -> "36 个月 (3年)"
                                        else -> "$preset 个月"
                                    },
                                    style = type.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = monthsInput,
                        onValueChange = { raw -> monthsInput = raw.filter(Char::isDigit).take(3) },
                        label = { Text("自定义生效月数（2–120 个月）") },
                        suffix = { Text("个月") },
                        singleLine = true,
                        isError = monthsInput.isNotBlank() && parsedMonths == null,
                        supportingText = if (monthsInput.isNotBlank() && parsedMonths == null) {
                            { Text("请输入 2 到 120 之间的整数月数") }
                        } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = SquircleShape(16.dp, 0.72f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.primary,
                            unfocusedBorderColor = voxel.outline.copy(alpha = 0.55f),
                            focusedContainerColor = voxel.cardAltSurface,
                            unfocusedContainerColor = voxel.cardAltSurface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (parsedMonths != null) {
                        val monthlyShare = previewEntry.monthlyShareFen(previewEntry.startMonth)
                        val dailyCost = previewEntry.dailyAmortizedFen()
                        VoxelSurface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = VoxelShapes.Control,
                            tier = VoxelTier.Subtle,
                            extrusion = 2.dp,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("生效周期", style = type.bodySmall, color = colors.onSurfaceVariant)
                                    Text(
                                        "${previewEntry.startMonth.format(compactMonth)} ～ ${previewEntry.endMonth.format(compactMonth)}",
                                        style = type.bodySmall.copy(fontWeight = FontWeight.Bold),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("每月分摊成本", style = type.bodySmall, color = colors.onSurfaceVariant)
                                    Text(
                                        "${formatYuan(monthlyShare)} / 月",
                                        style = type.titleSmall.amount.copy(fontWeight = FontWeight.Bold),
                                        color = colors.primary,
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text("折合日均成本", style = type.bodySmall, color = colors.onSurfaceVariant)
                                    Text(
                                        "${formatYuan(dailyCost)} / 天",
                                        style = type.bodySmall.amount.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    VoxelPrimaryButton(
                        onClick = { parsedMonths?.let(onApplyLongTerm) },
                        enabled = parsedMonths != null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (entry.isLongTermExpense) "保存长期分摊时长" else "添加到长期支出",
                            style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    if (entry.isLongTermExpense) {
                        TextButton(
                            onClick = { onApplyLongTerm(0) },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            colors = ButtonDefaults.textButtonColors(contentColor = colors.error),
                        ) {
                            Text("移出长期支出（恢复单月全额记账）")
                        }
                    }
                }

                EntryKind.Income -> {
                    val excluded = entry.excludeFromIncome
                    Text(
                        "收入统计设置",
                        style = type.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    VoxelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VoxelShapes.Control,
                        tier = VoxelTier.Subtle,
                        extrusion = 2.dp,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    entry.merchant.ifBlank { entry.category.label },
                                    style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${entry.category.label} · ${entry.occurredAt.format(ledgerDateTime)}",
                                    style = type.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                                Text(
                                    if (excluded) "当前状态：已设为「不计入收入」" else "当前状态：计入本月收入统计",
                                    style = type.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (excluded) voxel.warmAccent else voxel.positiveAccent,
                                )
                            }
                            Text(
                                "+${formatYuan(entry.amountFen)}",
                                style = type.titleMedium.amount.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (excluded) colors.onSurfaceVariant else voxel.positiveAccent,
                            )
                        }
                    }
                    Text(
                        "设为「不计入收入」后，该笔记录仍会完整保留在账单明细中，但不会计入首页「本月收入」汇总，避免用于预算的工资或垫付回款干扰收入统计。",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    VoxelPrimaryButton(
                        onClick = { onToggleExcludeIncome(!excluded) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (excluded) "恢复计入收入" else "不计入收入",
                            style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }

                EntryKind.Refund -> {
                    Text(
                        "退款冲减详情",
                        style = type.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                    VoxelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VoxelShapes.Control,
                        tier = VoxelTier.Subtle,
                        extrusion = 2.dp,
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    entry.merchant.ifBlank { "退款记录" },
                                    style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "+${formatYuan(entry.amountFen)}",
                                    style = type.titleMedium.amount.copy(fontWeight = FontWeight.ExtraBold),
                                    color = voxel.positiveAccent,
                                )
                            }
                            HorizontalDivider(color = voxel.outline.copy(alpha = 0.22f))
                            Text(
                                "${entry.category.label} · ${entry.occurredAt.format(ledgerDateTime)}",
                                style = type.bodySmall,
                                color = colors.onSurfaceVariant,
                            )
                            if (entry.note.isNotBlank()) {
                                Text("备注：${entry.note}", style = type.bodySmall, color = colors.onSurfaceVariant)
                            }
                            if (entry.tradeRef.isNotBlank()) {
                                Text("单号：${entry.tradeRef}", style = type.labelSmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        "该笔退款已自动冲减 ${entry.startMonth.format(compactMonth)} 的支出与预算占用，不会计入本月收入。",
                        style = type.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                    VoxelPillButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("知道了", style = type.labelLarge.copy(fontWeight = FontWeight.Bold))
                    }
                }
            }
        }
    }
}

@Composable
private fun DayLedgerPage(
    date: LocalDate,
    entries: List<LedgerEntry>,
    currentMonth: YearMonth,
    appliedCategoriesEmpty: Boolean,
    onLongPressEntry: (LedgerEntry) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        if (entries.isEmpty()) {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Row,
                tier = VoxelTier.Row,
            ) {
                Text(
                    text = if (appliedCategoriesEmpty) "${date.format(monthDayOnly)} 暂无账单" else "${date.format(monthDayOnly)} 所选分类暂无账单",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
                    style = type.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            entries.forEach { entry ->
                LedgerRow(
                    entry = entry,
                    period = LedgerPeriod.Day,
                    currentMonth = currentMonth,
                    onLongPress = { onLongPressEntry(entry) },
                )
            }
        }
    }
}

@Composable
private fun WeekLedgerPage(
    weekStart: LocalDate,
    today: LocalDate,
    entriesByDate: Map<LocalDate, List<LedgerEntry>>,
    currentMonth: YearMonth,
    onLongPressEntry: (LedgerEntry) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    var expandedDayEpoch by rememberSaveable(weekStart) { mutableStateOf<Long?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        for (offset in 0L..6L) {
            val day = weekStart.plusDays(offset)
            val dayEntries = entriesByDate[day].orEmpty()
            val dayExpense = dayEntries.filter { it.kind == EntryKind.Expense }.sumOf { it.amountFen }
            val dayRefund = dayEntries.filter { it.kind == EntryKind.Refund }.sumOf { it.amountFen }
            val dayIncome = dayEntries.filter { it.kind == EntryKind.Income && !it.excludeFromIncome }.sumOf { it.amountFen }
            val netSpend = (dayExpense - dayRefund).coerceAtLeast(0L)
            val isToday = day == today
            val isExpanded = expandedDayEpoch == day.toEpochDay()
            val topCategories = dayEntries.map { it.category.label }.distinct().take(3).joinToString("、")

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                VoxelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VoxelShapes.Row,
                    tier = VoxelTier.Row,
                    onClick = if (dayEntries.isNotEmpty()) {
                        {
                            expandedDayEpoch = if (isExpanded) null else day.toEpochDay()
                        }
                    } else null,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        VoxelBadge(
                            size = 42.dp,
                            tint = when {
                                isToday -> colors.primary
                                dayEntries.isNotEmpty() -> voxel.positiveAccent
                                else -> colors.onSurfaceVariant
                            },
                            contentColor = when {
                                isToday -> colors.primary
                                dayEntries.isNotEmpty() -> voxel.positiveAccent
                                else -> colors.onSurfaceVariant
                            },
                        ) {
                            Text(
                                text = day.format(shortWeekday).replace("星期", "周"),
                                style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    day.format(monthDayOnly),
                                    style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (dayEntries.isNotEmpty() || isToday) colors.onSurface else colors.onSurfaceVariant,
                                )
                                if (isToday) {
                                    EntryTagPill(
                                        text = "今天",
                                        background = colors.primaryContainer,
                                        contentColor = colors.onPrimaryContainer,
                                    )
                                }
                            }
                            Text(
                                text = if (dayEntries.isEmpty()) {
                                    "暂无账单"
                                } else {
                                    "${dayEntries.size} 笔 · $topCategories" + if (isExpanded) " · 点击收起" else " · 点击展开"
                                },
                                style = type.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (netSpend > 0L) "−${formatYuan(netSpend)}" else formatYuan(0L),
                                style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                                color = if (netSpend > 0L) colors.onSurface else colors.onSurfaceVariant.copy(alpha = 0.65f),
                                textAlign = TextAlign.End,
                            )
                            if (dayIncome > 0L) {
                                Text(
                                    "+${formatYuan(dayIncome)}",
                                    style = type.labelSmall.amount,
                                    color = voxel.positiveAccent,
                                )
                            } else if (dayRefund > 0L) {
                                Text(
                                    "含退款 ${formatYuan(dayRefund)}",
                                    style = type.labelSmall.amount,
                                    color = voxel.positiveAccent,
                                )
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = isExpanded && dayEntries.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        dayEntries.forEach { entry ->
                            LedgerRow(
                                entry = entry,
                                period = LedgerPeriod.Day,
                                currentMonth = currentMonth,
                                onLongPress = { onLongPressEntry(entry) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthLedgerPage(
    targetMonth: YearMonth,
    allEntries: List<LedgerEntry>,
    monthEntries: List<LedgerEntry>,
    currentMonth: YearMonth,
    onLongPressEntry: (LedgerEntry) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val totals = remember(allEntries, targetMonth) { monthlyTotals(allEntries, targetMonth) }
    val categoryGroups = remember(monthEntries) {
        monthEntries.groupBy { it.category }
            .entries
            .map { (cat, list) ->
                val spend = list.filter { it.kind == EntryKind.Expense }.sumOf { it.monthlyShareFen(targetMonth) }
                val refund = list.filter { it.kind == EntryKind.Refund }.sumOf { it.amountFen }
                val income = list.filter { it.kind == EntryKind.Income && !it.excludeFromIncome }.sumOf { it.amountFen }
                Triple(cat, list, Triple((spend - refund).coerceAtLeast(0L), income, refund))
            }
            .sortedByDescending { (_, _, amounts) -> maxOf(amounts.first, amounts.second) }
    }
    var expandedCategoryName by rememberSaveable(targetMonth.toString()) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        VoxelSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = VoxelShapes.Row,
            tier = VoxelTier.Card,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        "${targetMonth.format(compactMonth)} 月度汇总",
                        style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                    )
                    Text(
                        buildString {
                            append("共 ${monthEntries.size} 笔记录")
                            if (totals.incomeFen > 0L) append(" · 收入 ${formatYuan(totals.incomeFen)}")
                            if (totals.refundFen > 0L) append(" · 退款冲减 ${formatYuan(totals.refundFen)}")
                            if (totals.longTermShareFen > 0L) append(" · 长期分摊 ${formatYuan(totals.longTermShareFen)}")
                        },
                        style = type.labelSmall,
                        color = colors.onSurfaceVariant,
                    )
                }
                Text(
                    "−${formatYuan(totals.expenseFen)}",
                    style = type.titleMedium.amount.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.onSurface,
                    textAlign = TextAlign.End,
                )
            }
        }

        if (categoryGroups.isEmpty()) {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Row,
                tier = VoxelTier.Row,
            ) {
                Text(
                    text = "${targetMonth.format(compactMonth)} 暂无账单",
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 22.dp),
                    style = type.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        } else {
            categoryGroups.forEach { (category, list, amounts) ->
                val (netSpend, income, refund) = amounts
                val isExpanded = expandedCategoryName == category.name
                val tint = category.glassTint()

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VoxelSurface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = VoxelShapes.Row,
                        tier = VoxelTier.Row,
                        onClick = {
                            expandedCategoryName = if (isExpanded) null else category.name
                        },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            VoxelBadge(size = 42.dp, tint = tint, contentColor = tint) {
                                Icon(
                                    imageVector = category.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    category.label,
                                    style = type.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${list.size} 笔" + if (isExpanded) " · 点击收起明细" else " · 点击展开明细",
                                    style = type.bodySmall,
                                    color = colors.onSurfaceVariant,
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                if (netSpend > 0L) {
                                    Text(
                                        "−${formatYuan(netSpend)}",
                                        style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onSurface,
                                    )
                                }
                                if (income > 0L) {
                                    Text(
                                        "+${formatYuan(income)}",
                                        style = (if (netSpend > 0L) type.labelSmall else type.titleMedium).amount.copy(fontWeight = FontWeight.Bold),
                                        color = voxel.positiveAccent,
                                    )
                                } else if (netSpend == 0L && refund > 0L) {
                                    Text(
                                        "+${formatYuan(refund)}",
                                        style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                                        color = voxel.positiveAccent,
                                    )
                                } else if (netSpend == 0L) {
                                    Text(
                                        formatYuan(0L),
                                        style = type.titleMedium.amount.copy(fontWeight = FontWeight.Bold),
                                        color = colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(start = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            list.forEach { entry ->
                                LedgerRow(
                                    entry = entry,
                                    period = LedgerPeriod.Month,
                                    currentMonth = currentMonth,
                                    onLongPress = { onLongPressEntry(entry) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReviewScreen(entries: List<LedgerEntry>, modifier: Modifier = Modifier) {
    val currentMonth = YearMonth.now()
    val availableMonths = remember(entries, currentMonth) {
        (entries.map { YearMonth.from(it.occurredAt) } + currentMonth)
            .distinct()
            .sortedDescending()
    }
    var selectedMonthKey by rememberSaveable { mutableStateOf(currentMonth.toString()) }
    val month = remember(selectedMonthKey, availableMonths) {
        runCatching { YearMonth.parse(selectedMonthKey) }.getOrNull()
            ?.takeIf { it in availableMonths }
            ?: currentMonth
    }
    val totals = remember(entries, month) { monthlyTotals(entries, month) }
    val activeExpenseEntries = remember(entries, month) {
        entries.filter { it.kind == EntryKind.Expense && it.monthlyShareFen(month) > 0L }
    }
    val total = totals.expenseFen
    val average = if (activeExpenseEntries.isNotEmpty()) total / activeExpenseEntries.size else 0L
    val byCategory = remember(entries, month) {
        val map = mutableMapOf<Category, Long>()
        for (entry in entries) {
            when (entry.kind) {
                EntryKind.Expense -> {
                    val share = entry.monthlyShareFen(month)
                    if (share > 0L) map[entry.category] = (map[entry.category] ?: 0L) + share
                }
                EntryKind.Refund -> {
                    if (YearMonth.from(entry.occurredAt) == month) {
                        map[entry.category] = (map[entry.category] ?: 0L) - entry.amountFen
                    }
                }
                EntryKind.Income -> Unit
            }
        }
        map.mapValues { (_, v) -> v.coerceAtLeast(0L) }
            .filterValues { it > 0L }
            .entries
            .sortedByDescending { it.value }
    }
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = topInset + 72.dp,
            bottom = bottomInset + VoxelBottomBarClearance,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (availableMonths.size > 1) {
            item(key = "review-month-selector") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(availableMonths, key = { it.toString() }) { option ->
                        VoxelPillButton(
                            onClick = { selectedMonthKey = option.toString() },
                            selected = option == month,
                            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = if (option == currentMonth) "本月" else option.format(ledgerMonth),
                                style = type.labelMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
        item(key = "review-hero") {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Hero,
                tier = VoxelTier.Hero,
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(month.format(ledgerMonth), style = type.labelLarge.copy(fontWeight = FontWeight.Bold), color = colors.onSurfaceVariant)
                    Text(
                        if (month == currentMonth) "本月支出" else "当月历史支出",
                        style = type.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                    Text(formatYuan(total), style = type.displaySmall.amount.copy(fontWeight = FontWeight.ExtraBold))
                    if (totals.refundFen > 0L || totals.longTermShareFen > 0L) {
                        Text(
                            buildList {
                                if (totals.refundFen > 0L) add("已冲减退款 ${formatYuan(totals.refundFen)}")
                                if (totals.longTermShareFen > 0L) add("含长期分摊 ${formatYuan(totals.longTermShareFen)}")
                            }.joinToString(" · "),
                            style = type.labelSmall.amount,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        VoxelSurface(
                            modifier = Modifier.weight(1f),
                            shape = VoxelShapes.Control,
                            tier = VoxelTier.Subtle,
                            extrusion = 3.dp,
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text("支出项数", style = type.labelSmall.copy(fontWeight = FontWeight.Bold), color = colors.onSurfaceVariant)
                                Text("${activeExpenseEntries.size} 笔", style = type.titleSmall.amount.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                        VoxelSurface(
                            modifier = Modifier.weight(1f),
                            shape = VoxelShapes.Control,
                            tier = VoxelTier.Subtle,
                            extrusion = 3.dp,
                        ) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text("笔均支出", style = type.labelSmall.copy(fontWeight = FontWeight.Bold), color = colors.onSurfaceVariant)
                                Text(formatYuan(average), style = type.titleSmall.amount.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
        item(key = "review-breakdown") {
            VoxelSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = VoxelShapes.Card,
                tier = VoxelTier.Card,
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    Text("分类占比", style = type.titleLarge.copy(fontWeight = FontWeight.Bold))
                    if (byCategory.isEmpty() || total <= 0L) {
                        Text("本月还没有支出", style = type.bodyMedium, color = colors.onSurfaceVariant)
                    } else {
                        val categoryTotal = byCategory.sumOf { it.value }.coerceAtLeast(1L)
                        byCategory.forEach { (category, amount) ->
                            CategoryShare(category, amount, categoryTotal)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryShare(category: Category, amount: Long, total: Long) {
    val share = (amount.toDouble() / total).toFloat().coerceIn(0f, 1f)
    val percentage = (share * 100).roundToInt()
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val tint = category.glassTint()
    val litCubes = (share * 10f).roundToInt().coerceIn(1, 10)
    val cubeShape = VoxelShapes.Brick

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VoxelBadge(
                size = 36.dp,
                tint = tint,
                contentColor = tint,
            ) {
                Icon(category.icon, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Text(category.label, modifier = Modifier.weight(1f), style = type.titleMedium.copy(fontWeight = FontWeight.Bold))
            Text(
                "$percentage% · ${formatYuan(amount)}",
                style = type.bodyMedium.amount,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
            )
        }
        // 10-segment Voxel Squircle Cube Share Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            for (i in 0 until 10) {
                val lit = i < litCubes
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(11.dp)
                        .clip(cubeShape)
                        .background(if (lit) tint else voxel.cardAltSurface)
                        .drawWithContent {
                            drawContent()
                            drawOutline(
                                outline = cubeShape.createOutline(size, layoutDirection, this),
                                color = voxel.outline,
                                style = Stroke(1.3.dp.toPx()),
                            )
                        },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategoryFilterScreen(
    selected: Set<Category>,
    onApply: (Set<Category>) -> Unit,
    onBack: () -> Unit,
) {
    var checkedNames by rememberSaveable(selected) {
        mutableStateOf(ArrayList(selected.map { it.name }))
    }
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val voxel = LocalVoxelPalette.current
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = 18.dp,
                        end = 18.dp,
                        top = topInset + 76.dp,
                        bottom = bottomInset + 108.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                VoxelSurface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = VoxelShapes.Card,
                    tier = VoxelTier.Card,
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("账单分类", style = type.titleLarge.copy(fontWeight = FontWeight.Bold))
                        Text(
                            "可多选分类组合筛选，未选择时显示全部账单。",
                            style = type.bodyMedium,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            for (category in Category.entries) {
                                val isSelected = category.name in checkedNames
                                VoxelPillButton(
                                    selected = isSelected,
                                    onClick = {
                                        checkedNames = ArrayList(
                                            if (isSelected) checkedNames - category.name else checkedNames + category.name,
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) VoxelIcons.Check else category.icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Text(
                                        category.label,
                                        style = if (isSelected) type.labelLarge.copy(fontWeight = FontWeight.Bold) else type.labelLarge,
                                    )
                                }
                            }
                        }
                        if (checkedNames.isNotEmpty()) {
                            TextButton(
                                onClick = { checkedNames = arrayListOf() },
                                colors = understatedButtonColors(),
                            ) {
                                Text("清除已选（${checkedNames.size}）", style = type.labelLarge)
                            }
                        }
                    }
                }
            }
        }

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
                        contentDescription = "返回账本",
                        modifier = Modifier.size(21.dp),
                    )
                }
                Text("分类与筛选", style = type.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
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
            VoxelPrimaryButton(
                onClick = { onApply(Category.entries.filter { it.name in checkedNames }.toSet()) },
                modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            ) {
                Text(
                    if (checkedNames.isEmpty()) "显示全部账单" else "应用筛选（${checkedNames.size}）",
                    style = type.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun understatedButtonColors() =
    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.secondary)
