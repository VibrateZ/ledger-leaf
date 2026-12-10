package com.ledgerleaf.app.intake

import com.ledgerleaf.app.data.LedgerStore
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntrySource
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

internal class PaymentIntake(private val ledger: LedgerStore) {
    suspend fun submit(json: String): Boolean {
        val payment = PaymentIntakePayload.fromJson(json)
        return ledger.offer(payment.ledgerKey(), payment.toDraft(), payment.revisionKey, payment.occurredAtMs)
    }
}

internal fun PaymentIntakePayload.toDraft() = EntryDraft(
    merchant = merchant.orEmpty(),
    amountFen = amountFen,
    category = category,
    subCategory = subCategory,
    occurredAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(occurredAtMs), ZoneId.systemDefault()),
    note = note,
    kind = kind,
    source = when (source) {
        IntakeSource.Notification -> EntrySource.Notification
        IntakeSource.Accessibility -> EntrySource.Assisted
    },
    provider = sourceLabel,
    tradeRef = tradeRef,
)

private fun PaymentIntakePayload.ledgerKey(): String = when (source) {
    IntakeSource.Notification -> eventId
    IntakeSource.Accessibility -> MessageDigest.getInstance("SHA-256")
        .digest("accessibility\u0000$sourcePackage\u0000$eventId".toByteArray(Charsets.UTF_8))
        .toHexString()
}
