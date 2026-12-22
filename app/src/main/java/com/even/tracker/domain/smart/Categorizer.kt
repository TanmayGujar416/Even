package com.even.tracker.domain.smart

import com.even.tracker.data.db.LearnedRuleEntity
import com.even.tracker.data.db.TransactionDirection

enum class MatchSource {
    LEARNED_RULE,
    DEFAULT_KEYWORD,
    NONE,
}

data class CategorySuggestion(
    val categoryName: String? = null,
    val categoryId: Long? = null,
    val confidence: Float,
    val source: MatchSource,
)

/**
 * Pure-Kotlin auto-categorizer combining:
 * 1. User-corrected [LearnedRuleEntity] rules (highest priority — correct once, remembered forever)
 * 2. Curated Indian merchant keyword defaults (works offline from day one)
 */
class Categorizer(
    private val defaultKeywords: List<Pair<String, String>> = DEFAULT_INDIAN_KEYWORDS,
) {

    private val compiledDefaultKeywords: List<Pair<Regex, String>> = defaultKeywords.map { (keyword, category) ->
        Regex("""\b${Regex.escape(keyword.trim())}\b""", RegexOption.IGNORE_CASE) to category
    }

    fun suggest(
        merchantNorm: String,
        direction: TransactionDirection,
        learnedRules: List<LearnedRuleEntity>,
        categoryIdByName: Map<String, Long>,
        categoryNameById: Map<Long, String>,
    ): CategorySuggestion {
        if (direction == TransactionDirection.CREDIT) {
            return CategorySuggestion(
                categoryName = "Income",
                categoryId = categoryIdByName["Income"],
                confidence = 0.92f,
                source = MatchSource.DEFAULT_KEYWORD,
            )
        }
        if (direction == TransactionDirection.TRANSFER) {
            return CategorySuggestion(
                categoryName = "Transfer",
                categoryId = categoryIdByName["Transfer"],
                confidence = 0.95f,
                source = MatchSource.DEFAULT_KEYWORD,
            )
        }

        val clean = merchantNorm.trim().lowercase()
        if (clean.isEmpty() || clean == "unknown") {
            return CategorySuggestion(confidence = 0.25f, source = MatchSource.NONE)
        }

        // 1. User-learned exact match wins unconditionally.
        val exactRule = learnedRules.firstOrNull { it.merchantNorm == clean }
        if (exactRule != null) {
            val confidence = (0.90f + (exactRule.hitCount - 1).coerceAtMost(4) * 0.02f).coerceAtMost(0.99f)
            return CategorySuggestion(
                categoryName = categoryNameById[exactRule.categoryId],
                categoryId = exactRule.categoryId,
                confidence = confidence,
                source = MatchSource.LEARNED_RULE,
            )
        }

        // 2. Curated Indian merchant keywords (offline day-one defaults, word-boundary safe).
        val defaultMatch = compiledDefaultKeywords.firstOrNull { (regex, _) ->
            regex.containsMatchIn(clean)
        }
        if (defaultMatch != null) {
            val catName = defaultMatch.second
            return CategorySuggestion(
                categoryName = catName,
                categoryId = categoryIdByName[catName],
                confidence = 0.88f,
                source = MatchSource.DEFAULT_KEYWORD,
            )
        }

        return CategorySuggestion(confidence = 0.30f, source = MatchSource.NONE)
    }

    /**
     * Builds or updates a learned rule when the user corrects a transaction's category.
     */
    fun buildLearnedRule(
        existing: LearnedRuleEntity?,
        merchantNorm: String,
        newCategoryId: Long,
        nowMillis: Long,
    ): LearnedRuleEntity {
        val clean = merchantNorm.trim().lowercase()
        return if (existing != null && existing.categoryId == newCategoryId) {
            existing.copy(
                hitCount = existing.hitCount + 1,
                priority = (existing.priority + 0.1f).coerceAtMost(5.0f),
                updatedAt = nowMillis,
            )
        } else if (existing != null) {
            // User changed mind on this merchant — reset to new category cleanly.
            existing.copy(
                categoryId = newCategoryId,
                hitCount = 1,
                priority = 1.5f,
                updatedAt = nowMillis,
            )
        } else {
            LearnedRuleEntity(
                merchantNorm = clean,
                categoryId = newCategoryId,
                hitCount = 1,
                priority = 1.0f,
                updatedAt = nowMillis,
            )
        }
    }

    companion object {
        val DEFAULT_INDIAN_KEYWORDS: List<Pair<String, String>> = listOf(
            // Food
            "zomato" to "Food",
            "swiggy" to "Food",
            "dominos" to "Food",
            "mcdonald" to "Food",
            "kfc" to "Food",
            "starbucks" to "Food",
            "chai" to "Food",
            "tea" to "Food",
            "cafe" to "Food",
            "bakery" to "Food",
            "restaurant" to "Food",
            "mess" to "Food",
            // Travel
            "uber" to "Travel",
            "ola" to "Travel",
            "rapido" to "Travel",
            "metro" to "Travel",
            "irctc" to "Travel",
            "redbus" to "Travel",
            "indigo" to "Travel",
            "petrol" to "Travel",
            "hpcl" to "Travel",
            "bpcl" to "Travel",
            "iocl" to "Travel",
            // Kirana
            "blinkit" to "Kirana",
            "zepto" to "Kirana",
            "instamart" to "Kirana",
            "bigbasket" to "Kirana",
            "dmart" to "Kirana",
            "kirana" to "Kirana",
            "supermarket" to "Kirana",
            // Recharge
            "jio" to "Recharge",
            "airtel" to "Recharge",
            "vi prepaid" to "Recharge",
            "vodafone" to "Recharge",
            "bsnl" to "Recharge",
            // Entertainment
            "netflix" to "Entertainment",
            "spotify" to "Entertainment",
            "hotstar" to "Entertainment",
            "prime video" to "Entertainment",
            "bookmyshow" to "Entertainment",
            "icloud" to "Entertainment",
            "youtube" to "Entertainment",
            // Bills
            "electricity" to "Bills",
            "bijli" to "Bills",
            "bescom" to "Bills",
            "wifi" to "Bills",
            "broadband" to "Bills",
            "act fibernet" to "Bills",
            "gas" to "Bills",
            // Rent
            "rent" to "Rent",
            "hostel" to "Rent",
            "pg" to "Rent",
        )
    }
}
