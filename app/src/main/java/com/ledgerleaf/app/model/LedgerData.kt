package com.ledgerleaf.app.model

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.Locale

enum class Category(
    val label: String,
    val subCategories: List<String> = emptyList(),
) {
    Food("餐饮", listOf("早餐", "午餐", "晚餐", "饮品咖啡", "甜点零食", "宵夜聚餐")),
    Shopping("购物", listOf("日用百货", "生鲜水果", "服饰鞋包", "数码电器")),
    Transport("交通", listOf("公共交通", "打车", "油费停车", "长途出行")),
    Home("居家", listOf("房租物业", "快递寄件", "家居日用", "维修保洁")),
    Leisure("休闲", listOf("影音会员", "游戏娱乐", "运动健身", "旅行住宿")),
    Health("医疗", listOf("买药", "门诊就医", "体检保健")),
    Study("学习", listOf("图书资料", "课程培训", "文具工具")),
    Bills("缴费", listOf("话费流量", "水电燃气", "宽带保险")),
    Salary("工资", listOf("月薪", "奖金补贴", "报销", "副业收入")),
    Other("其他"),
}

enum class EntryKind(val label: String) {
    Expense("支出"),
    Income("收入"),
    Refund("退款"),
}

enum class EntrySource(val label: String) {
    Notification("支付通知"),
    Assisted("辅助入账"),
    Manual("手动记账"),
    Import("账单导入"),
}

data class LedgerEntry(
    val id: Long,
    val merchant: String,
    val amountFen: Long,
    val category: Category,
    val occurredAt: LocalDateTime,
    val note: String = "",
    val kind: EntryKind = EntryKind.Expense,
    val source: EntrySource = EntrySource.Manual,
    val provider: String = "",
    val tradeRef: String = "",
    val excludeFromIncome: Boolean = false,
    val amortizationMonths: Int = 0,
    val subCategory: String = "",
    val refundTargetEntryId: Long? = null,
) {
    val displayCategoryLabel: String
        get() = if (subCategory.isNotBlank()) "${category.label} · $subCategory" else category.label

    val isLongTermExpense: Boolean
        get() = kind == EntryKind.Expense && amortizationMonths > 1

    val startMonth: YearMonth
        get() = YearMonth.from(occurredAt)

    val endMonth: YearMonth
        get() = if (isLongTermExpense) startMonth.plusMonths((amortizationMonths - 1).toLong()) else startMonth

    /**
     * Exact penny-accurate amortized monthly share for [targetMonth],
     * optionally reduced by [linkedRefundFen] targeting this expense.
     */
    fun monthlyShareFen(targetMonth: YearMonth, linkedRefundFen: Long = 0L): Long {
        if (kind != EntryKind.Expense) return 0L
        val effectiveAmount = (amountFen - linkedRefundFen.coerceAtLeast(0L)).coerceAtLeast(0L)
        val offset = ChronoUnit.MONTHS.between(startMonth, targetMonth)
        if (!isLongTermExpense) {
            return if (offset == 0L) effectiveAmount else 0L
        }
        if (offset < 0L || offset >= amortizationMonths.toLong()) return 0L
        val base = effectiveAmount / amortizationMonths
        val remainder = effectiveAmount % amortizationMonths
        return base + if (offset < remainder) 1L else 0L
    }

    /** Exact amortized daily cost across the effective date range of a long-term expense. */
    fun dailyAmortizedFen(linkedRefundFen: Long = 0L): Long {
        val effectiveAmount = (amountFen - linkedRefundFen.coerceAtLeast(0L)).coerceAtLeast(0L)
        if (!isLongTermExpense) return effectiveAmount
        val startDate = occurredAt.toLocalDate()
        val endDate = startDate.plusMonths(amortizationMonths.toLong())
        val days = ChronoUnit.DAYS.between(startDate, endDate).coerceAtLeast(1L)
        return (effectiveAmount + days / 2L) / days
    }

    /** Remaining active months from [referenceMonth] inclusive (0 if already ended). */
    fun remainingMonthsFrom(referenceMonth: YearMonth): Int {
        if (!isLongTermExpense) return 0
        val offset = ChronoUnit.MONTHS.between(startMonth, referenceMonth).toInt()
        if (offset < 0) return amortizationMonths
        if (offset >= amortizationMonths) return 0
        return amortizationMonths - offset
    }

    /** Whether a long-term expense covers [date]. */
    fun coversDate(date: LocalDate): Boolean {
        if (!isLongTermExpense) return date == occurredAt.toLocalDate()
        val start = occurredAt.toLocalDate()
        val endExclusive = start.plusMonths(amortizationMonths.toLong())
        return !date.isBefore(start) && date.isBefore(endExclusive)
    }
}

data class EntryDraft(
    val merchant: String,
    val amountFen: Long,
    val category: Category,
    val occurredAt: LocalDateTime,
    val note: String = "",
    val kind: EntryKind = EntryKind.Expense,
    val source: EntrySource = EntrySource.Manual,
    val provider: String = "",
    val tradeRef: String = "",
    val excludeFromIncome: Boolean = false,
    val amortizationMonths: Int = 0,
    val subCategory: String = "",
    val refundTargetEntryId: Long? = null,
    val pairedWithSkippedFullRefund: Boolean = false,
) {
    val displayCategoryLabel: String
        get() = if (subCategory.isNotBlank()) "${category.label} · $subCategory" else category.label

    fun toEntry(id: Long) = LedgerEntry(
        id = id,
        merchant = merchant,
        amountFen = amountFen,
        category = category,
        occurredAt = occurredAt,
        note = note,
        kind = kind,
        source = source,
        provider = provider,
        tradeRef = tradeRef,
        excludeFromIncome = excludeFromIncome,
        amortizationMonths = amortizationMonths,
        subCategory = subCategory,
        refundTargetEntryId = refundTargetEntryId,
    )
}

/** Sums linked refund amounts targeting each existing [EntryKind.Expense] entry id. */
fun linkedRefundsByTarget(entries: List<LedgerEntry>): Map<Long, Long> {
    val expenseIds = entries.asSequence()
        .filter { it.kind == EntryKind.Expense }
        .map { it.id }
        .toHashSet()
    if (expenseIds.isEmpty()) return emptyMap()
    val result = mutableMapOf<Long, Long>()
    for (entry in entries) {
        val targetId = entry.refundTargetEntryId
        if (entry.kind == EntryKind.Refund && targetId != null && targetId in expenseIds) {
            result[targetId] = (result[targetId] ?: 0L) + entry.amountFen
        }
    }
    return result
}

data class MonthlyTotals(
    val month: YearMonth,
    val incomeFen: Long,
    val expenseFen: Long,
    val grossExpenseFen: Long = expenseFen,
    val refundFen: Long = 0L,
    val longTermShareFen: Long = 0L,
    val longTermActiveCount: Int = 0,
    val excludedIncomeCount: Int = 0,
) {
    fun budgetBalanceFen(monthlyBudgetFen: Long?): Long? = monthlyBudgetFen?.minus(expenseFen)
}

/**
 * Computes calendar-month-scoped income and net expense totals:
 * - Income entries marked [LedgerEntry.excludeFromIncome] are omitted from [MonthlyTotals.incomeFen].
 * - Regular expenses apply strictly to their occurrence month (reduced by any refunds linked to them).
 * - Long-term expenses ([LedgerEntry.amortizationMonths] > 1) amortize their net cost (after linked refunds)
 *   evenly across their effective months.
 * - Unlinked refund entries offset expenses in their occurrence month (clamped at 0) without inflating income.
 */
fun monthlyTotals(entries: List<LedgerEntry>, targetMonth: YearMonth): MonthlyTotals {
    val linkedRefunds = linkedRefundsByTarget(entries)
    val expenseIds = entries.asSequence()
        .filter { it.kind == EntryKind.Expense }
        .map { it.id }
        .toHashSet()

    var income = 0L
    var grossExpense = 0L
    var netBeforeUnlinked = 0L
    var linkedReductionThisMonth = 0L
    var unlinkedRefund = 0L
    var longTermShare = 0L
    var longTermCount = 0
    var excludedIncomeCount = 0

    for (entry in entries) {
        val entryMonth = YearMonth.from(entry.occurredAt)
        when (entry.kind) {
            EntryKind.Income -> {
                if (entryMonth == targetMonth) {
                    if (entry.excludeFromIncome) excludedIncomeCount++
                    else income += entry.amountFen
                }
            }
            EntryKind.Expense -> {
                val rawShare = entry.monthlyShareFen(targetMonth, linkedRefundFen = 0L)
                if (rawShare > 0L) {
                    val linked = linkedRefunds[entry.id] ?: 0L
                    val netShare = entry.monthlyShareFen(targetMonth, linkedRefundFen = linked)
                    grossExpense += rawShare
                    netBeforeUnlinked += netShare
                    linkedReductionThisMonth += (rawShare - netShare).coerceAtLeast(0L)
                    if (entry.isLongTermExpense) {
                        longTermShare += netShare
                        if (netShare > 0L) longTermCount++
                    }
                }
            }
            EntryKind.Refund -> {
                val targetId = entry.refundTargetEntryId
                val isLinkedToExistingExpense = targetId != null && targetId in expenseIds
                if (!isLinkedToExistingExpense && entryMonth == targetMonth) {
                    unlinkedRefund += entry.amountFen
                }
            }
        }
    }
    val netExpense = (netBeforeUnlinked - unlinkedRefund).coerceAtLeast(0L)
    return MonthlyTotals(
        month = targetMonth,
        incomeFen = income,
        expenseFen = netExpense,
        grossExpenseFen = grossExpense,
        refundFen = linkedReductionThisMonth + unlinkedRefund,
        longTermShareFen = longTermShare,
        longTermActiveCount = longTermCount,
        excludedIncomeCount = excludedIncomeCount,
    )
}

fun formatYuan(fen: Long): String {
    val amount = NumberFormat.getNumberInstance(Locale.CHINA).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(BigDecimal.valueOf(fen, 2))
    return "¥$amount"
}

internal object DemoLedgerData {
    fun entries(now: LocalDateTime): List<LedgerEntry> = listOf(
        LedgerEntry(1, "楼下咖啡", 2800, Category.Food, now.withHour(9).withMinute(42),
            source = EntrySource.Notification, provider = "微信支付", subCategory = "饮品咖啡"),
        LedgerEntry(2, "城市地铁", 680, Category.Transport, now.withHour(8).withMinute(24),
            source = EntrySource.Notification, provider = "支付宝", subCategory = "公共交通"),
        LedgerEntry(3, "百果小店", 4620, Category.Food, now.minusDays(1).withHour(18).withMinute(29), subCategory = "晚餐"),
        LedgerEntry(4, "城市书房", 12800, Category.Study, now.minusDays(1).withHour(15).withMinute(16), subCategory = "图书资料"),
        LedgerEntry(5, "周末车票", 28900, Category.Transport, now.minusDays(3).withHour(7).withMinute(10), subCategory = "长途出行"),
        LedgerEntry(6, "日用杂货", 13750, Category.Shopping, now.minusDays(4).withHour(16).withMinute(19), subCategory = "日用百货"),
        LedgerEntry(7, "月度工资", 920000, Category.Salary, now.minusDays(5).withHour(10).withMinute(0),
            kind = EntryKind.Income, subCategory = "月薪"),
        LedgerEntry(8, "生活缴费", 11800, Category.Bills, now.minusDays(7).withHour(13).withMinute(20), subCategory = "水电燃气"),
    )

    fun notification(now: LocalDateTime) = EntryDraft(
        merchant = "便利蜂",
        amountFen = 3960,
        category = Category.Food,
        occurredAt = now,
        source = EntrySource.Notification,
        provider = "微信支付",
    )
}
