package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.smart.PatternLearner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PatternLearnerTest {

    private val learner = PatternLearner()
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun busAt9am(day: Int) = TransactionEntity(
        accountId = 1L,
        categoryId = 2L, // Travel
        direction = TransactionDirection.DEBIT,
        amountPaise = 4_000L,
        merchantRaw = "Bus",
        merchantNorm = "bus",
        occurredAt = ZonedDateTime.of(2026, 12, day, 9, 10, 0, 0, zone).toInstant().toEpochMilli(),
        confidence = 1.0f,
        sourceKind = TransactionSourceKind.MANUAL,
        status = TransactionStatus.VERIFIED,
    )

    @Test
    fun buildsRoutineHabit_andSuggestsCategoryForHour() {
        val txs = listOf(busAt9am(10), busAt9am(11), busAt9am(12), busAt9am(13))
        val habits = learner.buildHabits(txs, zone)
        assertEquals(1, habits.size)
        assertEquals(9, habits.first().hourOfDay)
        assertEquals(4_000L, habits.first().typicalAmountPaise)

        val suggestion = learner.suggestCategoryIdForHour(9, habits)
        assertNotNull(suggestion)
        assertEquals(2L, suggestion!!.first)
    }

    @Test
    fun cashGuess_respectsSnoozeOptOutAndAlreadyLogged() {
        val habits = learner.buildHabits(listOf(busAt9am(10), busAt9am(11), busAt9am(12)), zone)
        val now = 1_766_300_000_000L

        val prompt = learner.suggestCashGuess(
            currentHour = 9,
            habits = habits,
            alreadyLoggedTodayMerchantNorms = emptySet(),
            cashGuessEnabled = true,
            snoozedUntilMs = 0L,
            nowMs = now,
        )
        assertNotNull(prompt)
        assertEquals("Add Bus ₹40?", prompt!!.message)

        assertNull(
            learner.suggestCashGuess(9, habits, setOf("bus"), true, 0L, now)
        )
        assertNull(
            learner.suggestCashGuess(9, habits, emptySet(), false, 0L, now)
        )
        assertNull(
            learner.suggestCashGuess(9, habits, emptySet(), true, now + 60_000L, now)
        )
    }
}
