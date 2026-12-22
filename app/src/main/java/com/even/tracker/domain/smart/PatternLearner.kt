package com.even.tracker.domain.smart

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionStatus
import java.time.Instant
import java.time.ZoneId

data class TimeSlotHabit(
    val hourOfDay: Int,
    val categoryId: Long?,
    val label: String,
    val typicalAmountPaise: Long,
    val occurrences: Int,
    val confidence: Float,
)

data class CashGuessPrompt(
    val label: String,
    val categoryId: Long?,
    val amountPaise: Long,
    val hourOfDay: Int,
    val message: String,
)

/**
 * Pure-Kotlin time-of-day pattern learner.
 * Learns routines like "9am = bus ₹40", "1pm = lunch", "6pm = chai ₹20",
 * and suggests gentle Cash Guess prompts when a strong routine is missed.
 */
class PatternLearner(
    private val minOccurrences: Int = 3,
    private val minShareRatio: Float = 0.60f,
) {

    fun buildHabits(
        transactions: List<TransactionEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<TimeSlotHabit> {
        val debits = transactions.filter {
            it.direction == TransactionDirection.DEBIT &&
                it.status != TransactionStatus.IGNORED &&
                it.status != TransactionStatus.DELETED
        }

        return debits
            .groupBy { tx -> Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).hour }
            .mapNotNull { (hour, slotTxs) ->
                if (slotTxs.size < minOccurrences) return@mapNotNull null

                val byMerchant = slotTxs.groupBy { it.merchantNorm }
                val topGroup = byMerchant.maxByOrNull { it.value.size } ?: return@mapNotNull null
                val share = topGroup.value.size.toFloat() / slotTxs.size.toFloat()
                if (share < minShareRatio) return@mapNotNull null

                val typicalAmount = topGroup.value.map { it.amountPaise }.sorted().let { sorted ->
                    sorted[sorted.size / 2] // Median resists one-off outliers
                }
                val topCategoryId = topGroup.value
                    .mapNotNull { it.categoryId }
                    .groupingBy { it }
                    .eachCount()
                    .maxByOrNull { it.value }
                    ?.key

                TimeSlotHabit(
                    hourOfDay = hour,
                    categoryId = topCategoryId,
                    label = topGroup.value.first().merchantRaw,
                    typicalAmountPaise = typicalAmount,
                    occurrences = topGroup.value.size,
                    confidence = share.coerceIn(0f, 0.95f),
                )
            }
            .sortedBy { it.hourOfDay }
    }

    fun suggestCategoryIdForHour(
        hourOfDay: Int,
        habits: List<TimeSlotHabit>,
    ): Pair<Long, Float>? {
        val habit = habits.firstOrNull { it.hourOfDay == hourOfDay && it.categoryId != null }
            ?: return null
        return habit.categoryId!! to habit.confidence
    }

    /**
     * Suggests a single gentle "Add bus ₹40? Yes / No" prompt when a strong routine
     * hasn't been logged today — respecting user opt-out and snooze window.
     */
    fun suggestCashGuess(
        currentHour: Int,
        habits: List<TimeSlotHabit>,
        alreadyLoggedTodayMerchantNorms: Set<String>,
        cashGuessEnabled: Boolean,
        snoozedUntilMs: Long,
        nowMs: Long,
    ): CashGuessPrompt? {
        if (!cashGuessEnabled || nowMs < snoozedUntilMs) return null

        val match = habits.firstOrNull { habit ->
            habit.hourOfDay == currentHour &&
                habit.confidence >= 0.70f &&
                habit.occurrences >= minOccurrences &&
                habit.label.lowercase() !in alreadyLoggedTodayMerchantNorms
        } ?: return null

        val rupees = match.typicalAmountPaise / 100L
        return CashGuessPrompt(
            label = match.label,
            categoryId = match.categoryId,
            amountPaise = match.typicalAmountPaise,
            hourOfDay = match.hourOfDay,
            message = "Add ${match.label} ₹$rupees?",
        )
    }
}
