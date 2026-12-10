package com.ledgerleaf.app.intake

import com.ledgerleaf.app.model.Category
import com.ledgerleaf.app.model.EntryKind
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

internal enum class IntakeSource(val wireName: String) {
    Notification("notification"),
    Accessibility("accessibility"),
}

internal data class PaymentIntakePayload(
    val source: IntakeSource,
    val sourcePackage: String,
    val sourceLabel: String,
    val kind: EntryKind,
    val amountFen: Long,
    val occurredAtMs: Long,
    val eventId: String,
    val merchant: String? = null,
    val category: Category = Category.Other,
    val subCategory: String = "",
    val note: String = "",
    val revisionKey: String? = null,
    val tradeRef: String = "",
) {
    init {
        require(sourcePackage.isNotBlank()) { "sourcePackage must not be blank" }
        require(sourceLabel.isNotBlank()) { "sourceLabel must not be blank" }
        require(amountFen > 0) { "amountFen must be positive" }
        require(occurredAtMs > 0) { "occurredAtMs must be positive" }
        require(eventId.isNotBlank()) { "eventId must not be blank" }
        require(revisionKey == null || revisionKey.isNotBlank()) { "revisionKey must not be blank" }
        require(revisionKey == null || source == IntakeSource.Notification) {
            "revisionKey is only supported for notifications"
        }
    }

    fun toJson(): String = JSONObject().apply {
        put("schemaVersion", SCHEMA_VERSION)
        put("source", source.wireName)
        put("sourcePackage", sourcePackage)
        put("sourceLabel", sourceLabel)
        put("type", when (kind) {
            EntryKind.Expense -> "expense"
            EntryKind.Income -> "income"
            EntryKind.Refund -> "refund"
        })
        put("amountFen", amountFen)
        put("currency", CURRENCY)
        put("occurredAtMs", occurredAtMs)
        put("eventId", eventId)
        put("merchant", merchant ?: JSONObject.NULL)
        if (category != Category.Other) put("category", category.name)
        if (subCategory.isNotEmpty()) put("subCategory", subCategory)
        if (note.isNotEmpty()) put("note", note)
        revisionKey?.let { put("revisionKey", it) }
        if (tradeRef.isNotEmpty()) put("tradeRef", tradeRef)
    }.toString()

    companion object {
        private const val SCHEMA_VERSION = 1L
        private const val CURRENCY = "CNY"

        fun fromJson(json: String): PaymentIntakePayload {
            val payload = try {
                val tokens = JSONTokener(json)
                val value = tokens.nextValue()
                require(tokens.nextClean() == '\u0000') { "Unexpected content after payment intake JSON" }
                require(value is JSONObject) { "Payment intake JSON must be an object" }
                value
            } catch (error: JSONException) {
                throw IllegalArgumentException("Invalid payment intake JSON", error)
            }

            val version = payload.integer("schemaVersion")
            require(version == SCHEMA_VERSION) { "Unsupported schemaVersion: $version" }
            val currency = payload.string("currency")
            require(currency == CURRENCY) { "Unsupported currency: $currency" }

            val sourceName = payload.string("source")
            val source = IntakeSource.entries.firstOrNull { it.wireName == sourceName }
                ?: throw IllegalArgumentException("Unsupported source: $sourceName")
            val kind = when (val type = payload.string("type")) {
                "expense" -> EntryKind.Expense
                "income" -> EntryKind.Income
                "refund" -> EntryKind.Refund
                else -> throw IllegalArgumentException("Unsupported type: $type")
            }
            val category = payload.optionalString("category")?.let { name ->
                Category.entries.firstOrNull { it.name == name }
                    ?: throw IllegalArgumentException("Unsupported category: $name")
            } ?: Category.Other

            return PaymentIntakePayload(
                source = source,
                sourcePackage = payload.string("sourcePackage"),
                sourceLabel = payload.string("sourceLabel"),
                kind = kind,
                amountFen = payload.integer("amountFen"),
                occurredAtMs = payload.integer("occurredAtMs"),
                eventId = payload.string("eventId"),
                merchant = payload.optionalString("merchant"),
                category = category,
                subCategory = payload.optionalString("subCategory").orEmpty(),
                note = payload.optionalString("note").orEmpty(),
                revisionKey = payload.optionalString("revisionKey"),
                tradeRef = payload.optionalString("tradeRef").orEmpty(),
            )
        }
    }
}

private fun JSONObject.string(name: String): String =
    opt(name) as? String ?: throw IllegalArgumentException("$name must be a string")

private fun JSONObject.optionalString(name: String): String? =
    if (isNull(name)) null else string(name)

private fun JSONObject.integer(name: String): Long = when (val value = opt(name)) {
    is Int -> value.toLong()
    is Long -> value
    else -> throw IllegalArgumentException("$name must be an integer")
}
