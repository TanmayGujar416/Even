package com.even.tracker.domain.parser

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.Money

/**
 * Pure-Kotlin declarative payment-app notification parser registry.
 * Strictly allowlisted UPI/payment apps for V1 — zero SMS parsing.
 */
class ParserRegistry(
    val allowlist: Set<String> = DEFAULT_ALLOWLIST,
    private val ignoreKeywords: List<String> = DEFAULT_IGNORE_KEYWORDS,
    private val rules: List<CompiledRule> = DEFAULT_RULES.map { it.compile() },
) {

    data class CompiledRule(
        val rule: ParserRule,
        val regex: Regex,
    )

    fun isAllowlisted(sourcePkg: String): Boolean = sourcePkg in allowlist

    /**
     * Parses a raw payment notification into a structured [ParsedEvent],
     * or returns null if the package is not allowlisted, promotional/non-transaction,
     * or does not match a known payment rule.
     */
    fun parse(input: RawNotificationInput): ParsedEvent? {
        if (!isAllowlisted(input.sourcePkg)) return null

        val combined = buildCombinedText(input.title, input.body)
        if (combined.isBlank()) return null

        val lower = combined.lowercase()
        val isRefundOrPaidException = lower.contains("refund of") ||
            lower.contains("refund for") ||
            lower.contains("autopay mandate paid")
        if (!isRefundOrPaidException && ignoreKeywords.any { lower.contains(it) }) return null

        // Check combined text first, then body alone, then title alone for anchored patterns.
        val candidates = listOf(combined, input.body.trim(), input.title.trim())
            .filter { it.isNotEmpty() }
            .distinct()

        for (compiled in rules) {
            if (compiled.rule.sourcePkg != input.sourcePkg) continue
            for (candidate in candidates) {
                val match = compiled.regex.find(candidate) ?: continue
                val amountRaw = match.groupValues.getOrNull(compiled.rule.amountGroup) ?: continue
                val money = Money.parseOrNull(amountRaw) ?: continue
                if (!money.isPositive) continue

                val merchantRaw = compiled.rule.merchantGroup
                    ?.let { match.groupValues.getOrNull(it) }
                    ?.let { cleanMerchant(it) }
                    ?.takeIf { it.isNotBlank() }
                    ?: "Unknown"

                val refId = compiled.rule.refIdGroup
                    ?.let { match.groupValues.getOrNull(it)?.trim() }
                    ?.takeIf { it.isNotBlank() }
                    ?: extractRefId(combined)

                return ParsedEvent(
                    sourcePkg = input.sourcePkg,
                    notificationKey = input.notificationKey,
                    direction = compiled.rule.direction,
                    amountPaise = money.paise,
                    merchantRaw = merchantRaw,
                    merchantNorm = normalizeMerchant(merchantRaw),
                    refId = refId,
                    occurredAt = input.postedAt,
                    ruleId = compiled.rule.id,
                )
            }
        }
        return null
    }

    private fun buildCombinedText(title: String, body: String): String {
        val cleanTitle = stripDecorativeEmoji(title).trim()
        val cleanBody = stripDecorativeEmoji(body).trim()
        return when {
            cleanTitle.isEmpty() -> cleanBody
            cleanBody.isEmpty() -> cleanTitle
            cleanBody.contains(cleanTitle, ignoreCase = true) -> cleanBody
            else -> "$cleanTitle | $cleanBody"
        }
    }

    private fun stripDecorativeEmoji(text: String): String =
        text.replace(DECORATIVE_EMOJI_REGEX, " ").replace(MULTI_SPACE_REGEX, " ")

    private fun cleanMerchant(raw: String): String =
        stripDecorativeEmoji(raw)
            .replace(TRAILING_PUNCT_REGEX, "")
            .trim()

    companion object {
        const val PKG_GPAY = "com.google.android.apps.nbu.paisa.user"
        const val PKG_PHONEPE = "com.phonepe.app"
        const val PKG_PAYTM = "net.one97.paytm"
        const val PKG_BHIM = "in.org.npci.upiapp"
        const val PKG_AMAZON_PAY = "in.amazon.mShop.android.shopping"

        val DEFAULT_ALLOWLIST = setOf(
            PKG_GPAY,
            PKG_PHONEPE,
            PKG_PAYTM,
            PKG_BHIM,
            PKG_AMAZON_PAY,
        )

        val DEFAULT_IGNORE_KEYWORDS = listOf(
            "scratch card",
            "cashback offer",
            "you won a reward",
            "better luck",
            "invite friends",
            "refer and earn",
            "offer ends",
            "loan approved",
            "pre-approved",
            "requested money",
            "payment request",
            "collect request",
            "mandate",
            "autopay reminder",
            "failed",
            "declined",
            "pending approval",
        )

        private val REF_ID_REGEX = Regex(
            pattern = """(?:upi\s*ref(?:\s*no\.?|\s*id)?|utr|ref(?:\s*no\.?|\s*id)?)[\s:#-]*([A-Za-z0-9]{8,22})""",
            option = RegexOption.IGNORE_CASE,
        )
        private val DECORATIVE_EMOJI_REGEX = Regex("""[\uD83C-\uDBFF\uDC00-\uDFFF\u2600-\u27BF]+""")
        private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
        private val TRAILING_PUNCT_REGEX = Regex("""[\s.,:;!|-]+$""")

        val DEFAULT_RULES: List<ParserRule> = listOf(
            ParserRule(
                id = "gpay_debit_paid_to",
                sourcePkg = PKG_GPAY,
                direction = TransactionDirection.DEBIT,
                pattern = """(?:you\s+)?paid\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+to\s+([^.|\n]+?)(?:\s+(?:via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\s+ref\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "gpay_credit_received",
                sourcePkg = PKG_GPAY,
                direction = TransactionDirection.CREDIT,
                pattern = """(?:received|got)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+from\s+([^.|\n]+?)(?:\s+(?:via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\s+ref\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "gpay_credit_paid_you",
                sourcePkg = PKG_GPAY,
                direction = TransactionDirection.CREDIT,
                pattern = """^([^|\n]+?)\s+paid\s+you\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)""",
                amountGroup = 2,
                merchantGroup = 1,
            ),
            ParserRule(
                id = "phonepe_debit_paid",
                sourcePkg = PKG_PHONEPE,
                direction = TransactionDirection.DEBIT,
                pattern = """(?:paid|sent)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+to\s+([^.|\n]+?)(?:\s+(?:successfully\b|via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "phonepe_credit_received",
                sourcePkg = PKG_PHONEPE,
                direction = TransactionDirection.CREDIT,
                pattern = """(?:received|credited)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+from\s+([^.|\n]+?)(?:\s+(?:in\s+your|via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "paytm_debit_paid",
                sourcePkg = PKG_PAYTM,
                direction = TransactionDirection.DEBIT,
                pattern = """(?:paid|sent)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)(?:\s+to\s+([^.|\n]+?))?(?:\s+(?:via\s+(?:upi|gpay|phonepe|paytm|bank)|from\s+your|on\s+\d|ref\b|utr\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "paytm_credit_received",
                sourcePkg = PKG_PAYTM,
                direction = TransactionDirection.CREDIT,
                pattern = """(?:received|got)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)(?:\s+from\s+([^.|\n]+?))?(?:\s+(?:in\s+your|via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "bhim_debit_paid",
                sourcePkg = PKG_BHIM,
                direction = TransactionDirection.DEBIT,
                pattern = """(?:paid|debited|sent)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+to\s+([^.|\n]+?)(?:\s+(?:via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "bhim_credit_received",
                sourcePkg = PKG_BHIM,
                direction = TransactionDirection.CREDIT,
                pattern = """(?:received|credited)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+from\s+([^.|\n]+?)(?:\s+(?:via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "amazonpay_debit_paid",
                sourcePkg = PKG_AMAZON_PAY,
                direction = TransactionDirection.DEBIT,
                pattern = """(?:paid|sent)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)\s+(?:to|at)\s+([^.|\n]+?)(?:\s+(?:via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b|using\b|upi\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
            ParserRule(
                id = "amazonpay_credit_received",
                sourcePkg = PKG_AMAZON_PAY,
                direction = TransactionDirection.CREDIT,
                pattern = """(?:received|refund\s+(?:of|for\s+.+?)|cashback\s+of)\s+(?:₹|rs\.?|inr)\s*([0-9,]+(?:\.[0-9]{1,2})?)(?:\s+from\s+([^.|\n]+?))?(?:\s+(?:in\s+your|to\s+your|via\s+(?:upi|gpay|phonepe|paytm|bank)|on\s+\d|ref\b|utr\b)|\.|\n|$)""",
                amountGroup = 1,
                merchantGroup = 2,
            ),
        )

        private fun ParserRule.compile(): CompiledRule =
            CompiledRule(this, Regex(pattern, setOf(RegexOption.IGNORE_CASE)))

        fun extractRefId(text: String): String? =
            REF_ID_REGEX.find(text)?.groupValues?.getOrNull(1)?.trim()

        /**
         * Normalizes merchant names consistently for deduplication and Merchant Learning.
         * Example: "Sharma Kirana Store!" -> "sharma kirana store"
         */
        fun normalizeMerchant(raw: String): String =
            raw.lowercase()
                .replace(Regex("""[^a-z0-9\s]"""), " ")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
                .ifEmpty { "unknown" }
    }
}
