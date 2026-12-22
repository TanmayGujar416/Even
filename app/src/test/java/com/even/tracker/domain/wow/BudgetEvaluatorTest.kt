package com.even.tracker.domain.wow

import com.even.tracker.data.db.BudgetEntity
import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BudgetEvaluatorTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val evaluator = BudgetEvaluator(zone)
    private val today = LocalDate.of(2026, 12, 22)

    private fun debit(date: LocalDate, catId: Long, paise: Long) = TransactionEntity(
        id = date.toEpochDay() * 100 + paise,
        accountId = 1L,
        categoryId = catId,
        merchantRaw = "Shop",
        merchantNorm = "shop",
        amountPaise = paise,
        direction = TransactionDirection.DEBIT,
        sourceKind = TransactionSourceKind.MANUAL,
        status = TransactionStatus.AUTO_FILED,
        confidence = 0.9f,
        occurredAt = date.atStartOfDay(zone).plusHours(10).toInstant().toEpochMilli(),
    )

    @Test
    fun triggersWarningAt80PercentAndExceededOver100() {
        val cats = listOf(
            CategoryEntity(id = 1L, name = "Food", iconKey = "restaurant"),
            CategoryEntity(id = 2L, name = "Travel", iconKey = "directions_bus"),
        )
        val budgets = listOf(
            BudgetEntity(id = 1L, categoryId = 1L, monthlyLimitPaise = 400_000L), // ₹4,000
            BudgetEntity(id = 2L, categoryId = 2L, monthlyLimitPaise = 100_000L), // ₹1,000
        )
        val txs = listOf(
            debit(LocalDate.of(2026, 12, 5), 1L, 320_000L),  // ₹3,200 = 80%
            debit(LocalDate.of(2026, 11, 25), 1L, 200_000L), // previous month ignored
            debit(LocalDate.of(2026, 12, 10), 2L, 115_000L), // ₹1,150 = 115%
        )
        val results = evaluator.evaluate(today, budgets, cats, txs)
        // Sorted by highest percentUsed first
        assertEquals("Travel", results[0].categoryName)
        assertTrue(results[0].isExceeded)
        assertFalse(results[0].isWarning)
        assertEquals("Over by ₹150", results[0].statusText)

        assertEquals("Food", results[1].categoryName)
        assertTrue(results[1].isWarning)
        assertFalse(results[1].isExceeded)
        assertEquals("₹800 left (80% used)", results[1].statusText)
    }
}
