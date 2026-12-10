package com.ledgerleaf.app.importbill

import com.ledgerleaf.app.data.PendingReceipt
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.EntrySource
import com.ledgerleaf.app.model.LedgerEntry
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

internal enum class DuplicateReason(val label: String) {
    ExactTradeRef("交易单号一致"),
    MatchedNotification("与通知入账重复"),
    MatchedPendingNotification("与待确认通知重复"),
    MatchedManualEntry("与手动记账重复"),
    MatchedExistingEntry("与已有账单重复"),
    DuplicateInFile("文件内重复记录"),
    PairedFullRefund("原消费已全额退款抵消"),
}

internal data class EntryBackfill(
    val entryId: Long? = null,
    val pendingKey: String? = null,
    val provider: String = "",
    val newMerchant: String? = null,
    val newTradeRef: String? = null,
    val newCategory: Category? = null,
    val newSubCategory: String? = null,
    val newNote: String? = null,
    val newProvider: String? = null,
) {
    val hasChanges: Boolean
        get() = newMerchant != null || newTradeRef != null || newCategory != null ||
            newSubCategory != null || newNote != null || newProvider != null

    val summaryLabel: String
        get() = buildList {
            if (newMerchant != null) add("商户名")
            if (newCategory != null || newSubCategory != null) add("分类")
            if (newTradeRef != null) add("交易单号")
            if (newNote != null) add("备注")
        }.joinToString("、").ifEmpty { "来源信息" }
}

internal data class SkippedDuplicate(
    val draft: EntryDraft,
    val reason: DuplicateReason,
    val matchedMerchant: String,
    val backfill: EntryBackfill? = null,
)

internal data class ImportDeduplicationPlan(
    val toImport: List<EntryDraft>,
    val duplicates: List<SkippedDuplicate>,
) {
    val backfills: List<EntryBackfill>
        get() = duplicates.mapNotNull { it.backfill }
}

data class ImportCommitResult(
    val importedCount: Int,
    val duplicateCount: Int,
    val enrichedCount: Int = 0,
)

internal object BillDeduplicator {
    private const val MERCHANT_MATCH_WINDOW_SECONDS = 600L       // ±10 min when merchants match
    private const val BLANK_MERCHANT_WINDOW_SECONDS = 180L       // ±3 min when notification omitted merchant
    private const val SAME_PROVIDER_NOTIFY_WINDOW_SECONDS = 90L  // ±90 sec for corporate vs brand name variance

    private data class ExistingRecord(
        val id: String,
        val entryId: Long?,
        val pendingKey: String?,
        val merchant: String,
        val normalizedMerchant: String,
        val amountFen: Long,
        val category: Category,
        val subCategory: String,
        val note: String,
        val occurredAt: LocalDateTime,
        val kind: EntryKind,
        val source: EntrySource,
        val provider: String,
        val tradeRef: String,
        val isPending: Boolean,
    )

    fun plan(
        incoming: List<EntryDraft>,
        existingEntries: List<LedgerEntry>,
        pendingReceipts: List<PendingReceipt> = emptyList(),
    ): ImportDeduplicationPlan {
        val pool = buildList {
            for (entry in existingEntries) {
                add(
                    ExistingRecord(
                        id = "entry-${entry.id}",
                        entryId = entry.id,
                        pendingKey = null,
                        merchant = entry.merchant,
                        normalizedMerchant = normalizeMerchant(entry.merchant),
                        amountFen = entry.amountFen,
                        category = entry.category,
                        subCategory = entry.subCategory,
                        note = entry.note,
                        occurredAt = entry.occurredAt,
                        kind = entry.kind,
                        source = entry.source,
                        provider = normalizeProvider(entry.provider),
                        tradeRef = entry.tradeRef.trim(),
                        isPending = false,
                    ),
                )
            }
            for (pending in pendingReceipts) {
                val d = pending.draft
                add(
                    ExistingRecord(
                        id = "pending-${pending.key}",
                        entryId = null,
                        pendingKey = pending.key,
                        merchant = d.merchant,
                        normalizedMerchant = normalizeMerchant(d.merchant),
                        amountFen = d.amountFen,
                        category = d.category,
                        subCategory = d.subCategory,
                        note = d.note,
                        occurredAt = d.occurredAt,
                        kind = d.kind,
                        source = d.source,
                        provider = normalizeProvider(d.provider),
                        tradeRef = d.tradeRef.trim(),
                        isPending = true,
                    ),
                )
            }
        }

        val consumedIds = mutableSetOf<String>()
        val seenBatchRefs = mutableSetOf<String>()
        val seenBatchFingerprints = mutableSetOf<String>()
        val toImport = mutableListOf<EntryDraft>()
        val duplicates = mutableListOf<SkippedDuplicate>()

        for (draft in incoming) {
            val ref = draft.tradeRef.trim()
            val normMerchant = normalizeMerchant(draft.merchant)
            val normProvider = normalizeProvider(draft.provider)

            // 1. In-file duplicate check
            if (ref.isNotEmpty() && !seenBatchRefs.add("$normProvider|$ref")) {
                duplicates += SkippedDuplicate(draft, DuplicateReason.DuplicateInFile, draft.merchant)
                continue
            }
            val exactFingerprint =
                "$normProvider|${draft.kind.name}|${draft.amountFen}|${draft.occurredAt.truncatedTo(ChronoUnit.SECONDS)}|$normMerchant"
            if (ref.isEmpty() && !seenBatchFingerprints.add(exactFingerprint)) {
                duplicates += SkippedDuplicate(draft, DuplicateReason.DuplicateInFile, draft.merchant)
                continue
            }

            // 1.5 If this refund row was paired with a skipped "已全额退款" row in the same file,
            // only import it if the ledger ALREADY contains the matching original Expense (e.g., from a notification).
            if (draft.kind == EntryKind.Refund && draft.pairedWithSkippedFullRefund) {
                val hasExistingOriginalExpense = pool.any { rec ->
                    rec.kind == EntryKind.Expense &&
                        rec.amountFen == draft.amountFen &&
                        providersCompatible(rec.provider, normProvider) &&
                        !rec.occurredAt.isAfter(draft.occurredAt.plusMinutes(10)) &&
                        ChronoUnit.DAYS.between(rec.occurredAt, draft.occurredAt) <= 30L &&
                        (
                            rec.normalizedMerchant.isEmpty() ||
                                normMerchant.isEmpty() ||
                                merchantsMatch(rec.normalizedMerchant, normMerchant)
                            )
                }
                if (!hasExistingOriginalExpense) {
                    duplicates += SkippedDuplicate(draft, DuplicateReason.PairedFullRefund, draft.merchant)
                    continue
                }
            }

            // 2. Exact tradeRef match against existing entries or pending notifications
            if (ref.isNotEmpty()) {
                val refMatch = pool.firstOrNull { rec ->
                    rec.tradeRef.isNotEmpty() && rec.tradeRef == ref &&
                        providersCompatible(rec.provider, normProvider)
                }
                if (refMatch != null) {
                    consumedIds += refMatch.id
                    val reason = when {
                        refMatch.isPending -> DuplicateReason.MatchedPendingNotification
                        refMatch.source == EntrySource.Notification || refMatch.source == EntrySource.Assisted ->
                            DuplicateReason.MatchedNotification
                        else -> DuplicateReason.ExactTradeRef
                    }
                    val backfill = computeBackfill(refMatch, draft)
                    duplicates += SkippedDuplicate(draft, reason, refMatch.merchant.ifBlank { draft.merchant }, backfill)
                    continue
                }
            }

            // 3. Cross-source fuzzy match against unconsumed existing records (especially notifications without tradeRef)
            val bestMatch = pool
                .asSequence()
                .filter { rec -> rec.id !in consumedIds }
                .filter { rec -> rec.kind == draft.kind && rec.amountFen == draft.amountFen }
                .filter { rec -> providersCompatible(rec.provider, normProvider) }
                .mapNotNull { rec ->
                    val diff = abs(ChronoUnit.SECONDS.between(rec.occurredAt, draft.occurredAt))
                    val matched = isFuzzyMatch(
                        existing = rec,
                        incomingProvider = normProvider,
                        incomingMerchant = normMerchant,
                        incomingTradeRef = ref,
                        secondsDiff = diff,
                    )
                    if (matched) rec to diff else null
                }
                .minByOrNull { (_, diff) -> diff }
                ?.first

            if (bestMatch != null) {
                consumedIds += bestMatch.id
                val reason = when {
                    bestMatch.isPending -> DuplicateReason.MatchedPendingNotification
                    bestMatch.source == EntrySource.Notification || bestMatch.source == EntrySource.Assisted ->
                        DuplicateReason.MatchedNotification
                    bestMatch.source == EntrySource.Manual -> DuplicateReason.MatchedManualEntry
                    else -> DuplicateReason.MatchedExistingEntry
                }
                val backfill = computeBackfill(bestMatch, draft)
                duplicates += SkippedDuplicate(draft, reason, bestMatch.merchant.ifBlank { draft.merchant }, backfill)
                continue
            }

            toImport += draft
        }

        return ImportDeduplicationPlan(toImport = toImport, duplicates = duplicates)
    }

    /** Computes missing/authoritative fields to backfill onto a matched record. */
    private fun computeBackfill(existing: ExistingRecord, incoming: EntryDraft): EntryBackfill? {
        val isManual = !existing.isPending && existing.source == EntrySource.Manual
        val incomingMerchant = incoming.merchant.trim()
        val existingMerchant = existing.merchant.trim()
        val newMerchant = when {
            incomingMerchant.isEmpty() -> null
            // For manual entries matched within ±10 min, prefer the authoritative official bill merchant name.
            isManual && incomingMerchant != existingMerchant -> incomingMerchant
            existingMerchant.isEmpty() -> incomingMerchant
            else -> null
        }
        val newTradeRef = incoming.tradeRef.trim()
            .takeIf { it.isNotEmpty() && existing.tradeRef.isBlank() }
        val newCategory = incoming.category
            .takeIf { existing.category == Category.Other && it != Category.Other }
        val effectiveCategory = newCategory ?: existing.category
        val newSubCategory = incoming.subCategory.trim()
            .takeIf {
                it.isNotEmpty() && existing.subCategory.isBlank() &&
                    incoming.category == effectiveCategory
            }
        val newNote = when {
            isManual && newMerchant != null && existingMerchant.isNotEmpty() -> {
                val aliasTag = "别称：$existingMerchant"
                val existingNote = existing.note.trim()
                when {
                    existingNote.contains(existingMerchant) -> null
                    existingNote.isNotEmpty() -> "$existingNote · $aliasTag".take(120)
                    else -> aliasTag.take(120)
                }
            }
            incoming.note.trim().isNotEmpty() && existing.note.isBlank() -> incoming.note.trim()
            else -> null
        }
        val newProvider = incoming.provider.trim()
            .takeIf { it.isNotEmpty() && existing.provider.isBlank() }

        val candidate = EntryBackfill(
            entryId = existing.entryId,
            pendingKey = existing.pendingKey,
            provider = incoming.provider,
            newMerchant = newMerchant,
            newTradeRef = newTradeRef,
            newCategory = newCategory,
            newSubCategory = newSubCategory,
            newNote = newNote,
            newProvider = newProvider,
        )
        return candidate.takeIf { it.hasChanges }
    }

    /** Used by LedgerStore.offer() so a delayed notification won't duplicate an already-imported entry. */
    fun matchesExistingImport(notificationDraft: EntryDraft, existingEntries: List<LedgerEntry>): Boolean {
        val ref = notificationDraft.tradeRef.trim()
        val normProvider = normalizeProvider(notificationDraft.provider)
        val normMerchant = normalizeMerchant(notificationDraft.merchant)

        for (entry in existingEntries) {
            if (entry.source != EntrySource.Import) continue
            if (ref.isNotEmpty() && entry.tradeRef == ref) return true
            if (entry.kind != notificationDraft.kind || entry.amountFen != notificationDraft.amountFen) continue
            val entryProvider = normalizeProvider(entry.provider)
            if (!providersCompatible(entryProvider, normProvider)) continue
            val diff = abs(ChronoUnit.SECONDS.between(entry.occurredAt, notificationDraft.occurredAt))
            val entryMerchant = normalizeMerchant(entry.merchant)
            if (merchantsMatch(entryMerchant, normMerchant) && diff <= MERCHANT_MATCH_WINDOW_SECONDS) return true
            if ((normMerchant.isEmpty() || entryMerchant.isEmpty()) && diff <= BLANK_MERCHANT_WINDOW_SECONDS) return true
            if (normProvider.isNotEmpty() && normProvider == entryProvider && diff <= SAME_PROVIDER_NOTIFY_WINDOW_SECONDS) return true
        }
        return false
    }

    private fun isFuzzyMatch(
        existing: ExistingRecord,
        incomingProvider: String,
        incomingMerchant: String,
        incomingTradeRef: String,
        secondsDiff: Long,
    ): Boolean {
        if (existing.tradeRef.isNotEmpty() && incomingTradeRef.isNotEmpty() && existing.tradeRef != incomingTradeRef) {
            return false
        }

        val isNotificationLike = existing.isPending ||
            existing.source == EntrySource.Notification ||
            existing.source == EntrySource.Assisted
        val isManual = !existing.isPending && existing.source == EntrySource.Manual

        if (merchantsMatch(existing.normalizedMerchant, incomingMerchant) && secondsDiff <= MERCHANT_MATCH_WINDOW_SECONDS) {
            return true
        }
        // Manual entries match strictly within ±10 min by amount & direction even if user used a custom merchant alias.
        if (isManual && secondsDiff <= MERCHANT_MATCH_WINDOW_SECONDS) {
            return true
        }
        if (isNotificationLike && (existing.normalizedMerchant.isEmpty() || incomingMerchant.isEmpty()) &&
            secondsDiff <= BLANK_MERCHANT_WINDOW_SECONDS
        ) {
            return true
        }
        if (isNotificationLike && existing.provider.isNotEmpty() && existing.provider == incomingProvider &&
            secondsDiff <= SAME_PROVIDER_NOTIFY_WINDOW_SECONDS
        ) {
            return true
        }
        if (secondsDiff <= 2L && existing.normalizedMerchant == incomingMerchant) {
            return true
        }
        return false
    }

    private fun providersCompatible(a: String, b: String): Boolean =
        a.isEmpty() || b.isEmpty() || a == b

    private fun normalizeProvider(raw: String): String {
        val text = raw.trim().lowercase(Locale.ROOT)
        return when {
            text.contains("微信") || text.contains("wechat") -> "wechat"
            text.contains("支付宝") || text.contains("alipay") -> "alipay"
            else -> ""
        }
    }

    private fun normalizeMerchant(raw: String): String =
        Normalizer.normalize(raw, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("[\\s\\p{Punct}·（）()【】「」《》“”\"'—–-]+"), "")

    private fun merchantsMatch(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val shorter = if (a.length <= b.length) a else b
        val longer = if (a.length <= b.length) b else a
        return shorter.length >= 2 && longer.contains(shorter)
    }
}
