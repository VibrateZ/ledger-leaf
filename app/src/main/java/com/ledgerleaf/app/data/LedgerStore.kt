package com.ledgerleaf.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.ledgerleaf.app.importbill.BillDeduplicator
import com.ledgerleaf.app.importbill.ImportCommitResult
import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.EntryDraft
import com.ledgerleaf.app.model.EntryKind
import com.ledgerleaf.app.model.EntrySource
import com.ledgerleaf.app.model.LedgerEntry
import java.security.MessageDigest
import java.time.LocalDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val NOTIFICATION_UPDATE_WINDOW_MS = 10_000L

data class PendingReceipt(val key: String, val draft: EntryDraft)

data class LedgerSnapshot(
    val entries: List<LedgerEntry> = emptyList(),
    val pending: List<PendingReceipt> = emptyList(),
    val monthlyBudgetFen: Long? = null,
)

class LedgerStore private constructor(context: Context) {
    private val database = LedgerDatabase(context)
    private val mutex = Mutex()
    private val snapshot = MutableStateFlow(LedgerSnapshot())
    val state: StateFlow<LedgerSnapshot> = snapshot.asStateFlow()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            mutex.withLock { refresh(database.readableDatabase) }
        }
    }

    suspend fun offer(key: String, draft: EntryDraft, revisionKey: String?, postedAt: Long): Boolean {
        require(key.isNotBlank())
        require(draft.source == EntrySource.Notification || draft.source == EntrySource.Assisted)
        require(draft.amountFen > 0)
        return write(refreshIf = { it }) { db ->
            db.transaction {
                val identity = ContentValues().apply { put("receipt_key", key) }
                val inserted = db.insertWithOnConflict(
                    "receipt_keys", null, identity, SQLiteDatabase.CONFLICT_IGNORE,
                )
                if (inserted == -1L) return@transaction false
                if (revisionKey != null && !db.recordNotificationRevision(revisionKey, postedAt)) {
                    return@transaction false
                }
                val existingEntries = db.readEntries()
                if (BillDeduplicator.matchesExistingImport(draft, existingEntries)) {
                    return@transaction false
                }
                val values = draft.values().apply { put("receipt_key", key) }
                db.insertOrThrow("pending_receipts", null, values)
                true
            }
        }
    }

    suspend fun confirm(key: String, draft: EntryDraft): Boolean {
        require(draft.amountFen > 0) { "amountFen must be positive" }
        return write(refreshIf = { it }) { db ->
            db.transaction {
                val original = db.query(
                    "pending_receipts", null, "receipt_key = ?", arrayOf(key), null, null, null,
                ).use { cursor ->
                    if (cursor.moveToFirst()) cursor.readDraft() else null
                } ?: return@transaction false

                val confirmedDraft = resolveConfirmedDraft(original = original, edited = draft)
                db.insertOrThrow("ledger_entries", null, confirmedDraft.values())
                val tradeKey = notificationTradeKeyFor(confirmedDraft.provider, confirmedDraft.tradeRef)
                if (tradeKey != null) {
                    val identity = ContentValues().apply { put("receipt_key", tradeKey) }
                    db.insertWithOnConflict(
                        "receipt_keys", null, identity, SQLiteDatabase.CONFLICT_IGNORE,
                    )
                }
                db.delete("pending_receipts", "receipt_key = ?", arrayOf(key))
                true
            }
        }
    }

    suspend fun discard(key: String): Boolean = write(refreshIf = { it }) { db ->
        db.delete("pending_receipts", "receipt_key = ?", arrayOf(key)) == 1
    }

    suspend fun saveManual(draft: EntryDraft): Long {
        require(draft.source == EntrySource.Manual)
        require(draft.amountFen > 0)
        require(draft.merchant.isNotBlank())
        return write { db -> db.insertOrThrow("ledger_entries", null, draft.values()) }
    }

    suspend fun importHistorical(drafts: List<EntryDraft>): ImportCommitResult {
        if (drafts.isEmpty()) return ImportCommitResult(0, 0, 0)
        return write(refreshIf = { it.importedCount > 0 || it.enrichedCount > 0 }) { db ->
            db.transaction {
                val existingEntries = db.readEntries()
                val pendingReceipts = db.readPending()
                val plan = BillDeduplicator.plan(drafts, existingEntries, pendingReceipts)
                for (draft in plan.toImport) {
                    db.insertOrThrow("ledger_entries", null, draft.values())
                    val tradeKey = notificationTradeKeyFor(draft.provider, draft.tradeRef)
                    if (tradeKey != null) {
                        val identity = ContentValues().apply { put("receipt_key", tradeKey) }
                        db.insertWithOnConflict(
                            "receipt_keys", null, identity, SQLiteDatabase.CONFLICT_IGNORE,
                        )
                    }
                }
                var enriched = 0
                for (backfill in plan.backfills) {
                    val values = ContentValues().apply {
                        backfill.newMerchant?.let { put("merchant", it) }
                        backfill.newTradeRef?.let { put("trade_ref", it) }
                        backfill.newCategory?.let { put("category", it.name) }
                        backfill.newSubCategory?.let { put("sub_category", it) }
                        backfill.newNote?.let { put("note", it) }
                        backfill.newProvider?.let { put("provider", it) }
                    }
                    if (values.size() == 0) continue
                    val updated = when {
                        backfill.entryId != null -> db.update(
                            "ledger_entries", values, "id = ?", arrayOf(backfill.entryId.toString()),
                        )
                        backfill.pendingKey != null -> db.update(
                            "pending_receipts", values, "receipt_key = ?", arrayOf(backfill.pendingKey),
                        )
                        else -> 0
                    }
                    if (updated > 0) {
                        enriched++
                        val ref = backfill.newTradeRef.orEmpty()
                        val tradeKey = notificationTradeKeyFor(backfill.provider, ref)
                        if (tradeKey != null) {
                            val identity = ContentValues().apply { put("receipt_key", tradeKey) }
                            db.insertWithOnConflict(
                                "receipt_keys", null, identity, SQLiteDatabase.CONFLICT_IGNORE,
                            )
                        }
                    }
                }
                ImportCommitResult(
                    importedCount = plan.toImport.size,
                    duplicateCount = plan.duplicates.size,
                    enrichedCount = enriched,
                )
            }
        }
    }

    suspend fun setMonthlyBudget(amountFen: Long) {
        require(amountFen > 0)
        write { db ->
            db.execSQL("INSERT OR REPLACE INTO monthly_budget (id, amount_fen) VALUES (1, ?)", arrayOf(amountFen))
        }
    }

    suspend fun updateEntry(entry: LedgerEntry): Boolean {
        require(entry.amountFen > 0)
        val normalizedMonths = if (entry.kind == EntryKind.Expense && entry.amortizationMonths > 1) {
            entry.amortizationMonths.coerceIn(2, 120)
        } else 0
        val normalizedExclude = entry.kind == EntryKind.Income && entry.excludeFromIncome
        val normalizedSub = entry.subCategory.trim().takeIf { it in entry.category.subCategories }.orEmpty()
        val normalizedTargetId = if (entry.kind == EntryKind.Refund && entry.refundTargetEntryId != entry.id) {
            entry.refundTargetEntryId
        } else null
        return write(refreshIf = { it }) { db ->
            val values = ContentValues().apply {
                put("merchant", entry.merchant.trim())
                put("amount_fen", entry.amountFen)
                put("category", entry.category.name)
                put("sub_category", normalizedSub)
                put("occurred_at", entry.occurredAt.toString())
                put("note", entry.note.trim())
                put("kind", entry.kind.name)
                put("exclude_from_income", if (normalizedExclude) 1 else 0)
                put("amortization_months", normalizedMonths)
                if (normalizedTargetId != null) put("refund_target_entry_id", normalizedTargetId)
                else putNull("refund_target_entry_id")
            }
            db.update("ledger_entries", values, "id = ?", arrayOf(entry.id.toString())) > 0
        }
    }

    suspend fun deleteEntry(entryId: Long): Boolean = write(refreshIf = { it }) { db ->
        db.transaction {
            val clearLink = ContentValues().apply { putNull("refund_target_entry_id") }
            db.update("ledger_entries", clearLink, "refund_target_entry_id = ?", arrayOf(entryId.toString()))
            db.delete("ledger_entries", "id = ?", arrayOf(entryId.toString())) > 0
        }
    }

    private suspend fun <T> write(
        refreshIf: (T) -> Boolean = { true },
        action: (SQLiteDatabase) -> T,
    ): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            val db = database.writableDatabase
            val result = action(db)
            if (refreshIf(result)) refresh(db)
            result
        }
    }

    private fun refresh(db: SQLiteDatabase) {
        val entries = db.readEntries()
        val pending = db.readPending()
        val monthlyBudgetFen = db.query(
            "monthly_budget", arrayOf("amount_fen"), null, null, null, null, null,
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else null
        }
        snapshot.value = LedgerSnapshot(entries, pending, monthlyBudgetFen)
    }

    companion object {
        @Volatile
        private var instance: LedgerStore? = null

        fun get(context: Context): LedgerStore = instance ?: synchronized(this) {
            instance ?: LedgerStore(context.applicationContext).also { instance = it }
        }
    }
}

/**
 * Merges user edits from the confirmation sheet onto the original captured [EntryDraft],
 * preserving intake [EntryDraft.source] provenance while validating and normalizing all editable fields.
 */
internal fun resolveConfirmedDraft(original: EntryDraft, edited: EntryDraft): EntryDraft {
    require(edited.amountFen > 0) { "amountFen must be positive" }
    val normalizedMonths = if (edited.kind == EntryKind.Expense && edited.amortizationMonths > 1) {
        edited.amortizationMonths.coerceIn(2, 120)
    } else 0
    val normalizedSubCategory = edited.subCategory.trim()
        .takeIf { it in edited.category.subCategories }
        .orEmpty()
    return original.copy(
        merchant = edited.merchant.trim(),
        amountFen = edited.amountFen,
        category = edited.category,
        subCategory = normalizedSubCategory,
        occurredAt = edited.occurredAt,
        note = edited.note.trim(),
        kind = edited.kind,
        provider = edited.provider.trim(),
        tradeRef = edited.tradeRef.trim(),
        amortizationMonths = normalizedMonths,
        excludeFromIncome = edited.kind == EntryKind.Income && edited.excludeFromIncome,
        refundTargetEntryId = if (edited.kind == EntryKind.Refund) edited.refundTargetEntryId else null,
    )
}

private class LedgerDatabase(context: Context) : SQLiteOpenHelper(context, "ledgerleaf.db", null, 7) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE receipt_keys (receipt_key TEXT PRIMARY KEY NOT NULL)")
        db.execSQL("CREATE TABLE pending_receipts (receipt_key TEXT PRIMARY KEY NOT NULL, $ENTRY_COLUMNS)")
        db.execSQL("CREATE TABLE ledger_entries (id INTEGER PRIMARY KEY, $ENTRY_COLUMNS)")
        createTradeRefIndex(db)
        createNotificationRevisions(db)
        createMonthlyBudget(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion in 1..6 && newVersion == 7) {
            "Missing ledger database migration from $oldVersion to $newVersion"
        }
        if (oldVersion == 1) createNotificationRevisions(db)
        if (oldVersion <= 2) createMonthlyBudget(db)
        if (oldVersion <= 3) {
            db.execSQL("ALTER TABLE pending_receipts ADD COLUMN trade_ref TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ledger_entries ADD COLUMN trade_ref TEXT NOT NULL DEFAULT ''")
            createTradeRefIndex(db)
        }
        if (oldVersion <= 4) {
            db.execSQL("ALTER TABLE pending_receipts ADD COLUMN exclude_from_income INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE pending_receipts ADD COLUMN amortization_months INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ledger_entries ADD COLUMN exclude_from_income INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE ledger_entries ADD COLUMN amortization_months INTEGER NOT NULL DEFAULT 0")
        }
        if (oldVersion <= 5) {
            db.execSQL("ALTER TABLE pending_receipts ADD COLUMN sub_category TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE ledger_entries ADD COLUMN sub_category TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion <= 6) {
            db.execSQL("ALTER TABLE pending_receipts ADD COLUMN refund_target_entry_id INTEGER")
            db.execSQL("ALTER TABLE ledger_entries ADD COLUMN refund_target_entry_id INTEGER")
        }
    }

    private fun createTradeRefIndex(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_entries_trade_ref ON ledger_entries(trade_ref)")
    }

    private fun createMonthlyBudget(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE monthly_budget (id INTEGER PRIMARY KEY CHECK (id = 1), " +
                "amount_fen INTEGER NOT NULL CHECK (amount_fen > 0))",
        )
    }

    private fun createNotificationRevisions(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notification_revisions (
                fingerprint TEXT NOT NULL,
                posted_at INTEGER NOT NULL,
                PRIMARY KEY (fingerprint, posted_at)
            )
            """.trimIndent(),
        )
    }

    private companion object {
        const val ENTRY_COLUMNS = """
            merchant TEXT NOT NULL,
            amount_fen INTEGER NOT NULL CHECK (amount_fen > 0),
            category TEXT NOT NULL,
            occurred_at TEXT NOT NULL,
            note TEXT NOT NULL,
            kind TEXT NOT NULL,
            source TEXT NOT NULL,
            provider TEXT NOT NULL,
            trade_ref TEXT NOT NULL DEFAULT '',
            exclude_from_income INTEGER NOT NULL DEFAULT 0,
            amortization_months INTEGER NOT NULL DEFAULT 0,
            sub_category TEXT NOT NULL DEFAULT '',
            refund_target_entry_id INTEGER
        """
    }
}

private fun SQLiteDatabase.recordNotificationRevision(fingerprint: String, postedAt: Long): Boolean {
    val earliest = (postedAt - NOTIFICATION_UPDATE_WINDOW_MS).toString()
    val latest = (postedAt + NOTIFICATION_UPDATE_WINDOW_MS).toString()
    delete("notification_revisions", "posted_at < ?", arrayOf(earliest))
    val seen = query(
        "notification_revisions",
        arrayOf("posted_at"),
        "fingerprint = ? AND posted_at BETWEEN ? AND ?",
        arrayOf(fingerprint, earliest, latest), null, null, null, "1",
    ).use { it.moveToFirst() }
    if (seen) return false
    insertOrThrow("notification_revisions", null, ContentValues().apply {
        put("fingerprint", fingerprint)
        put("posted_at", postedAt)
    })
    return true
}

private fun EntryDraft.values() = ContentValues().apply {
    put("merchant", merchant.trim())
    put("amount_fen", amountFen)
    put("category", category.name)
    put("occurred_at", occurredAt.toString())
    put("note", note.trim())
    put("kind", kind.name)
    put("source", source.name)
    put("provider", provider)
    put("trade_ref", tradeRef.trim())
    put("exclude_from_income", if (excludeFromIncome) 1 else 0)
    put("amortization_months", amortizationMonths)
    put("sub_category", subCategory.trim().takeIf { it in category.subCategories }.orEmpty())
    val targetId = if (kind == EntryKind.Refund) refundTargetEntryId else null
    if (targetId != null) put("refund_target_entry_id", targetId) else putNull("refund_target_entry_id")
}

private fun Cursor.readDraft() = EntryDraft(
    merchant = string("merchant"),
    amountFen = getLong(getColumnIndexOrThrow("amount_fen")),
    category = Category.valueOf(string("category")),
    occurredAt = LocalDateTime.parse(string("occurred_at")),
    note = string("note"),
    kind = EntryKind.valueOf(string("kind")),
    source = EntrySource.valueOf(string("source")),
    provider = string("provider"),
    tradeRef = string("trade_ref"),
    excludeFromIncome = getInt(getColumnIndexOrThrow("exclude_from_income")) != 0,
    amortizationMonths = getInt(getColumnIndexOrThrow("amortization_months")),
    subCategory = string("sub_category"),
    refundTargetEntryId = getColumnIndexOrThrow("refund_target_entry_id").let { idx ->
        if (isNull(idx)) null else getLong(idx)
    },
)

private fun SQLiteDatabase.readEntries(): List<LedgerEntry> = query(
    "ledger_entries", null, null, null, null, null, "occurred_at DESC, id DESC",
).use { cursor ->
    val id = cursor.getColumnIndexOrThrow("id")
    buildList {
        while (cursor.moveToNext()) add(cursor.readDraft().toEntry(cursor.getLong(id)))
    }
}

private fun SQLiteDatabase.readPending(): List<PendingReceipt> = query(
    "pending_receipts", null, null, null, null, null, "occurred_at ASC, rowid ASC",
).use { cursor ->
    buildList {
        while (cursor.moveToNext()) add(PendingReceipt(cursor.string("receipt_key"), cursor.readDraft()))
    }
}

private fun notificationTradeKeyFor(provider: String, tradeRef: String): String? {
    val ref = tradeRef.trim()
    if (ref.isEmpty()) return null
    val pkg = when {
        provider.contains("微信") -> "com.tencent.mm"
        provider.contains("支付宝") -> "com.eg.android.AlipayGphone"
        else -> return null
    }
    val raw = "$pkg\u0000trade\u0000$ref"
    return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8)).toHexString()
}

private fun Cursor.string(column: String): String = getString(getColumnIndexOrThrow(column))

private inline fun <T> SQLiteDatabase.transaction(action: () -> T): T {
    beginTransaction()
    try {
        val result = action()
        setTransactionSuccessful()
        return result
    } finally {
        endTransaction()
    }
}
