package com.even.tracker

import com.even.tracker.data.db.LearnedRuleEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.smart.Categorizer
import com.even.tracker.domain.smart.MatchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MerchantLearningTest {

    private val categorizer = Categorizer()
    private val catIdByName = mapOf(
        "Food" to 1L,
        "Travel" to 2L,
        "Kirana" to 3L,
        "Recharge" to 4L,
        "Entertainment" to 6L,
        "Income" to 8L,
        "Transfer" to 9L,
    )
    private val catNameById = catIdByName.entries.associate { it.value to it.key }

    @Test
    fun defaultIndianKeywords_categorizeOfflineFromDayOne() {
        val zomato = categorizer.suggest("zomato", TransactionDirection.DEBIT, emptyList(), catIdByName, catNameById)
        assertEquals("Food", zomato.categoryName)
        assertEquals(MatchSource.DEFAULT_KEYWORD, zomato.source)

        val uber = categorizer.suggest("uber india", TransactionDirection.DEBIT, emptyList(), catIdByName, catNameById)
        assertEquals("Travel", uber.categoryName)

        val jio = categorizer.suggest("jio recharge", TransactionDirection.DEBIT, emptyList(), catIdByName, catNameById)
        assertEquals("Recharge", jio.categoryName)

        val blinkit = categorizer.suggest("blinkit", TransactionDirection.DEBIT, emptyList(), catIdByName, catNameById)
        assertEquals("Kirana", blinkit.categoryName)
    }

    @Test
    fun learnedRule_overridesDefaultAndBoostsConfidence() {
        val rule = categorizer.buildLearnedRule(null, "sharma kirana", 3L, 1_000L)
        val first = categorizer.suggest("sharma kirana", TransactionDirection.DEBIT, listOf(rule), catIdByName, catNameById)
        assertEquals("Kirana", first.categoryName)
        assertEquals(MatchSource.LEARNED_RULE, first.source)
        assertEquals(0.90f, first.confidence, 0.001f)

        val reinforced = categorizer.buildLearnedRule(rule, "sharma kirana", 3L, 2_000L)
        assertEquals(2, reinforced.hitCount)
        val second = categorizer.suggest("sharma kirana", TransactionDirection.DEBIT, listOf(reinforced), catIdByName, catNameById)
        assertEquals(0.92f, second.confidence, 0.001f)
    }

    @Test
    fun userOverride_replacesExistingLearnedCategory() {
        val oldRule = LearnedRuleEntity(id = 1L, merchantNorm = "zomato", categoryId = 1L, hitCount = 3)
        val overridden = categorizer.buildLearnedRule(oldRule, "zomato", 3L, 5_000L)
        assertEquals(3L, overridden.categoryId)
        assertEquals(1, overridden.hitCount)
    }

    @Test
    fun unknownMerchant_returnsNoneWithLowConfidence() {
        val result = categorizer.suggest("ramesh enterprise", TransactionDirection.DEBIT, emptyList(), catIdByName, catNameById)
        assertNull(result.categoryName)
        assertEquals(MatchSource.NONE, result.source)
    }

    @Test
    fun keywordMatching_respectsWordBoundaries_noFalsePositives() {
        listOf("team lunch", "chocolate shop", "solar panel", "parent transfer", "lasagna house", "steam games").forEach { name ->
            val result = categorizer.suggest(name, TransactionDirection.DEBIT, emptyList(), catIdByName, catNameById)
            assertNull("Expected no keyword collision for '$name'", result.categoryName)
            assertEquals(MatchSource.NONE, result.source)
        }
    }
}
