package com.even.tracker.domain.parser

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.Money

data class ParsedVoiceEntry(
    val direction: TransactionDirection,
    val amountPaise: Long,
    val label: String,
    val merchantNorm: String,
    val suggestedCategoryName: String? = null,
)

/**
 * Pure-Kotlin parser for 2-second spoken cash entries from the home screen widget.
 * Supports:
 * - "<item> <amount>"       e.g. "chai 20", "khana 120"
 * - "<amount> <item>"       e.g. "40 auto", "200 lunch"
 * - credit English/Hinglish e.g. "got 500 from rahul", "rahul se 500 mila"
 */
object VoiceEntryParser {

    private val CREDIT_KEYWORDS = listOf("got", "received", "mila", "mile", "aaya", "credited", "मिला", "मिले", "आया")

    private val CATEGORY_HINTS = mapOf(
        "chai" to "Food",
        "tea" to "Food",
        "coffee" to "Food",
        "samosa" to "Food",
        "snack" to "Food",
        "snacks" to "Food",
        "lunch" to "Food",
        "dinner" to "Food",
        "breakfast" to "Food",
        "khana" to "Food",
        "mess" to "Food",
        "food" to "Food",
        "auto" to "Travel",
        "bus" to "Travel",
        "metro" to "Travel",
        "cab" to "Travel",
        "uber" to "Travel",
        "ola" to "Travel",
        "petrol" to "Travel",
        "fuel" to "Travel",
        "ticket" to "Travel",
        "kirana" to "Kirana",
        "milk" to "Kirana",
        "doodh" to "Kirana",
        "ration" to "Kirana",
        "sabzi" to "Kirana",
        "recharge" to "Recharge",
        "bill" to "Bills",
        "bijli" to "Bills",
        "wifi" to "Bills",
        "rent" to "Rent",
        "movie" to "Entertainment",
    )

    private val CURRENCY_AMOUNT_REGEX = Regex(
        """(?:₹|rs\.?|inr)\s*([0-9]+(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val AMOUNT_REGEX = Regex("""([0-9]+(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?)""")
    private val NOISE_WORDS = setOf(
        "rupees", "rupee", "rs", "inr", "bucks", "spent", "paid", "for", "on", "to",
        "from", "got", "received", "mila", "mile", "aaya", "credited", "se", "ka", "ki", "ke",
        "से", "का", "की", "के", "रुपये", "रुपए", "मिला", "मिले", "आया",
    )

    fun parse(rawTranscript: String): ParsedVoiceEntry? {
        val cleaned = rawTranscript.trim()
        if (cleaned.isEmpty()) return null

        // Prefer an explicitly currency-tagged amount; otherwise pick the last number
        // so phrases like "2 coffees for 200" parse as ₹200 instead of ₹2.
        val amountMatch = CURRENCY_AMOUNT_REGEX.findAll(cleaned).lastOrNull()
            ?: AMOUNT_REGEX.findAll(cleaned).lastOrNull()
            ?: return null
        val money = Money.parseOrNull(amountMatch.groupValues[1]) ?: return null
        if (!money.isPositive) return null

        val tokens = cleaned
            .replaceRange(amountMatch.range, " ")
            .lowercase()
            .replace(Regex("""[^\p{L}\p{M}\p{N}\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }

        val lowerFull = cleaned.lowercase()
        val isCredit = CREDIT_KEYWORDS.any { kw ->
            val escaped = Regex.escape(kw)
            Regex("""(?<![\p{L}\p{M}])$escaped(?![\p{L}\p{M}])""").containsMatchIn(lowerFull)
        }
        val direction = if (isCredit) TransactionDirection.CREDIT else TransactionDirection.DEBIT

        val meaningfulWords = tokens.filterNot { it in NOISE_WORDS }
        val labelRaw = meaningfulWords.joinToString(" ").trim()
        val label = if (labelRaw.isEmpty()) {
            if (isCredit) "Cash received" else "Cash spend"
        } else {
            labelRaw.replaceFirstChar { it.uppercase() }
        }

        val suggestedCategory = if (isCredit) {
            "Income"
        } else {
            meaningfulWords.firstNotNullOfOrNull { CATEGORY_HINTS[it] }
        }

        return ParsedVoiceEntry(
            direction = direction,
            amountPaise = money.paise,
            label = label,
            merchantNorm = ParserRegistry.normalizeMerchant(label),
            suggestedCategoryName = suggestedCategory,
        )
    }
}
