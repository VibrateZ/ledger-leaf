package com.ledgerleaf.app.data

import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.EntrySource
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmDraftResolutionTest {

    private fun baseOriginal(
        kind: EntryKind = EntryKind.Expense,
        source: EntrySource = EntrySource.Notification,
    ) = EntryDraft(
        merchant = "便利蜂",
        amountFen = 3960L,
        category = Category.Food,
        subCategory = "午餐",
        occurredAt = LocalDateTime.of(2026, 12, 14, 12, 15, 30),
        note = "原始备注",
        kind = kind,
        source = source,
        provider = "微信支付",
        tradeRef = "4200001234567890",
    )

    @Test
    fun appliesEditedAmountDateKindProviderAndTradeRefWhilePreservingSource() {
        val original = baseOriginal(source = EntrySource.Assisted)
        val editedTime = LocalDateTime.of(2026, 12, 13, 8, 30, 0)
        val edited = original.copy(
            merchant = "  瑞幸咖啡（中关村店） ",
            amountFen = 1850L,
            category = Category.Food,
            subCategory = " 饮品咖啡 ",
            occurredAt = editedTime,
            note = " 生椰拿铁 ",
            kind = EntryKind.Expense,
            source = EntrySource.Manual, // Must not override original provenance
            provider = " 支付宝 ",
            tradeRef = " 202612130001 ",
            amortizationMonths = 6,
            excludeFromIncome = true, // Ignored for Expense
            refundTargetEntryId = 42L, // Ignored for Expense
        )

        val resolved = resolveConfirmedDraft(original, edited)

        assertEquals("瑞幸咖啡（中关村店）", resolved.merchant)
        assertEquals(1850L, resolved.amountFen)
        assertEquals(Category.Food, resolved.category)
        assertEquals("饮品咖啡", resolved.subCategory)
        assertEquals(editedTime, resolved.occurredAt)
        assertEquals("生椰拿铁", resolved.note)
        assertEquals(EntryKind.Expense, resolved.kind)
        assertEquals(EntrySource.Assisted, resolved.source)
        assertEquals("支付宝", resolved.provider)
        assertEquals("202612130001", resolved.tradeRef)
        assertEquals(6, resolved.amortizationMonths)
        assertFalse(resolved.excludeFromIncome)
        assertNull(resolved.refundTargetEntryId)
    }

    @Test
    fun allowsClearingBadTradeRefAndProviderAndNormalizesInvalidSubCategoryAndAmortization() {
        val original = baseOriginal()
        val edited = original.copy(
            category = Category.Transport,
            subCategory = "饮品咖啡", // Not a valid Transport subcategory
            provider = "   ",
            tradeRef = "   ",
            amortizationMonths = 1, // Must normalize to 0 (only 2..120 allowed)
        )

        val resolved = resolveConfirmedDraft(original, edited)

        assertEquals("", resolved.subCategory)
        assertEquals("", resolved.provider)
        assertEquals("", resolved.tradeRef)
        assertEquals(0, resolved.amortizationMonths)

        val clampedLongTerm = resolveConfirmedDraft(original, original.copy(amortizationMonths = 240))
        assertEquals(120, clampedLongTerm.amortizationMonths)
    }

    @Test
    fun preservesKindSpecificOptionsForIncomeAndRefundOnly() {
        val original = baseOriginal(kind = EntryKind.Income)

        val confirmedIncome = resolveConfirmedDraft(
            original = original,
            edited = original.copy(
                kind = EntryKind.Income,
                excludeFromIncome = true,
                amortizationMonths = 12,
                refundTargetEntryId = 99L,
            ),
        )
        assertTrue(confirmedIncome.excludeFromIncome)
        assertEquals(0, confirmedIncome.amortizationMonths)
        assertNull(confirmedIncome.refundTargetEntryId)

        val confirmedRefund = resolveConfirmedDraft(
            original = original,
            edited = original.copy(
                kind = EntryKind.Refund,
                excludeFromIncome = true,
                amortizationMonths = 12,
                refundTargetEntryId = 99L,
            ),
        )
        assertFalse(confirmedRefund.excludeFromIncome)
        assertEquals(0, confirmedRefund.amortizationMonths)
        assertEquals(99L, confirmedRefund.refundTargetEntryId)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsNonPositiveAmountFen() {
        val original = baseOriginal()
        resolveConfirmedDraft(original, original.copy(amountFen = 0L))
    }
}
