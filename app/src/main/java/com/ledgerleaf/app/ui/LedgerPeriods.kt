package com.ledgerleaf.app.ui

import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.LedgerEntry
import com.ledgerleaf.app.model.linkedRefundsByTarget
import com.ledgerleaf.app.model.monthlyTotals
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val dayLabel = DateTimeFormatter.ofPattern("M月d日 E", Locale.SIMPLIFIED_CHINESE)
private val dayLabelWithYear = DateTimeFormatter.ofPattern("yyyy年M月d日 E", Locale.SIMPLIFIED_CHINESE)
private val dateLabel = DateTimeFormatter.ofPattern("M月d日", Locale.SIMPLIFIED_CHINESE)
private val dateLabelWithYear = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.SIMPLIFIED_CHINESE)
private val monthLabel = DateTimeFormatter.ofPattern("yyyy年M月", Locale.SIMPLIFIED_CHINESE)

internal enum class LedgerPeriod(
    val label: String,
    val trendTitle: String,
    private val bucketCount: Int,
    private val unit: ChronoUnit,
) {
    Day("日", "日消费趋势", 7, ChronoUnit.DAYS),
    Week("周", "周消费趋势", 6, ChronoUnit.WEEKS),
    Month("月", "月消费趋势", 6, ChronoUnit.MONTHS);

    fun startOf(date: LocalDate): LocalDate = when (this) {
        Day -> date
        Week -> date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        Month -> date.withDayOfMonth(1)
    }

    fun detailLabel(start: LocalDate, today: LocalDate): String = when (this) {
        Day -> start.format(if (start.year == today.year) dayLabel else dayLabelWithYear)
        Week -> {
            val end = start.plusDays(6)
            val crossesYear = start.year != end.year
            val startFormat = if (crossesYear || start.year != today.year) dateLabelWithYear else dateLabel
            val endFormat = if (crossesYear) dateLabelWithYear else dateLabel
            "${start.format(startFormat)}–${end.format(endFormat)}"
        }
        Month -> start.format(monthLabel)
    }

    fun axisLabel(start: LocalDate): String = when (this) {
        Day, Week -> "${start.monthValue}/${start.dayOfMonth}"
        Month -> "${start.monthValue}月"
    }

    fun recentStarts(today: LocalDate): List<LocalDate> {
        val current = startOf(today)
        return (bucketCount - 1 downTo 0).map { current.minus(it.toLong(), unit) }
    }

    /**
     * Returns the chart window of [bucketCount] periods containing [selectedStart].
     * Defaults to [recentStarts] whenever [selectedStart] is within the latest window.
     */
    fun windowStarts(selectedStart: LocalDate, today: LocalDate): List<LocalDate> {
        val latest = recentStarts(today)
        if (selectedStart in latest) return latest
        val normalized = startOf(selectedStart)
        val anchorEnd = if (normalized.isAfter(latest.last())) normalized else {
            // Keep selectedStart inside the window (prefer showing a little context on the right up to today)
            val shiftedEnd = normalized.plus((bucketCount / 2).toLong(), unit)
            if (shiftedEnd.isAfter(latest.last())) latest.last() else shiftedEnd
        }
        return (bucketCount - 1 downTo 0).map { anchorEnd.minus(it.toLong(), unit) }
    }
}

internal data class SpendingBucket(val start: LocalDate, val amountFen: Long)

internal fun allPeriodStarts(
    entries: List<LedgerEntry>,
    period: LedgerPeriod,
    today: LocalDate,
): List<LocalDate> {
    val latestWindow = period.recentStarts(today)
    val maxCapSteps = when (period) {
        LedgerPeriod.Day -> 365L
        LedgerPeriod.Week -> 104L
        LedgerPeriod.Month -> 60L
    }
    var minStart = latestWindow.first()
    var maxStart = latestWindow.last()
    for (entry in entries) {
        val s = period.startOf(entry.occurredAt.toLocalDate())
        if (s.isBefore(minStart)) minStart = s
        if (s.isAfter(maxStart)) maxStart = s
    }
    val unit = when (period) {
        LedgerPeriod.Day -> ChronoUnit.DAYS
        LedgerPeriod.Week -> ChronoUnit.WEEKS
        LedgerPeriod.Month -> ChronoUnit.MONTHS
    }
    val earliestAllowed = maxStart.minus(maxCapSteps, unit)
    if (minStart.isBefore(earliestAllowed)) minStart = earliestAllowed

    val result = mutableListOf<LocalDate>()
    var cursor = minStart
    while (!cursor.isAfter(maxStart)) {
        result += cursor
        cursor = cursor.plus(1L, unit)
    }
    return result
}

internal fun spendingTrend(
    entries: List<LedgerEntry>,
    period: LedgerPeriod,
    today: LocalDate,
    starts: List<LocalDate> = period.recentStarts(today),
): List<SpendingBucket> {
    if (period == LedgerPeriod.Month) {
        return starts.map { start ->
            SpendingBucket(start, monthlyTotals(entries, YearMonth.from(start)).expenseFen)
        }
    }

    val linkedRefunds = linkedRefundsByTarget(entries)
    val expenseIds = entries.asSequence()
        .filter { it.kind == EntryKind.Expense }
        .map { it.id }
        .toHashSet()
    val totals = starts.associateWith { 0L }.toMutableMap()
    for (entry in entries) {
        when (entry.kind) {
            EntryKind.Income -> Unit
            EntryKind.Refund -> {
                val targetId = entry.refundTargetEntryId
                if (targetId != null && targetId in expenseIds) continue
                val start = period.startOf(entry.occurredAt.toLocalDate())
                val current = totals[start] ?: continue
                totals[start] = current - entry.amountFen
            }
            EntryKind.Expense -> {
                val linked = linkedRefunds[entry.id] ?: 0L
                val netAmount = (entry.amountFen - linked).coerceAtLeast(0L)
                if (!entry.isLongTermExpense) {
                    val start = period.startOf(entry.occurredAt.toLocalDate())
                    val current = totals[start] ?: continue
                    totals[start] = current + netAmount
                } else {
                    val daily = entry.dailyAmortizedFen(linked)
                    for (bucketStart in starts) {
                        val activeDays = when (period) {
                            LedgerPeriod.Day -> if (entry.coversDate(bucketStart)) 1L else 0L
                            LedgerPeriod.Week -> (0L..6L).count { d ->
                                val day = bucketStart.plusDays(d)
                                !day.isAfter(today) && entry.coversDate(day)
                            }.toLong()
                            LedgerPeriod.Month -> 0L
                        }
                        if (activeDays > 0L) {
                            totals[bucketStart] = (totals[bucketStart] ?: 0L) + daily * activeDays
                        }
                    }
                }
            }
        }
    }
    return starts.map { start -> SpendingBucket(start, (totals[start] ?: 0L).coerceAtLeast(0L)) }
}
