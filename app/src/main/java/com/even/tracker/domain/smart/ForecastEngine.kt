package com.even.tracker.domain.smart

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil

data class TomorrowPrediction(
    val expectedTotalPaise: Long,
    val dueSubscriptions: List<DetectedSubscription>,
    val typicalDailySpendPaise: Long,
    val summaryMessage: String,
)

sealed class BalanceForecast {
    data object LearningPace : BalanceForecast()
    data class RunsOutOn(val date: LocalDate, val daysRemaining: Int, val message: String) : BalanceForecast()
    data class HealthyRunway(val daysRemaining: Int, val message: String) : BalanceForecast()
}

/**
 * Pure-Kotlin forecast engine:
 * - Predicts tomorrow's expected outflows (due recurring subscriptions + typical daily spend)
 * - Estimates when current spendable balance hits zero based on daily burn rate
 * - Excludes internal TRANSFER entries and one-off large outliers from burn rate
 */
class ForecastEngine(
    private val minHistoryDays: Int = 7,
    private val outlierCutoffPaise: Long = 500_000L, // Exclude one-off >= ₹5,000 from daily burn
) {

    fun predictTomorrow(
        currentDate: LocalDate,
        recentTransactions: List<TransactionEntity>,
        subscriptions: List<DetectedSubscription>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): TomorrowPrediction {
        val tomorrow = currentDate.plusDays(1)
        val dueTomorrow = subscriptions.filter { sub ->
            Instant.ofEpochMilli(sub.nextExpectedAt).atZone(zoneId).toLocalDate() == tomorrow
        }
        val subTotal = dueTomorrow.sumOf { it.latestAmountPaise }
        val dailyBurn = computeDailyBurnPaise(recentTransactions, zoneId) ?: 0L
        val total = subTotal + dailyBurn

        val msg = buildString {
            if (dueTomorrow.isNotEmpty()) {
                append(dueTomorrow.joinToString(" + ") { "${it.displayName} ${Money(it.latestAmountPaise).formatInr()}" })
                if (dailyBurn > 0L) append(" + daily ~${Money(dailyBurn).formatInr()}")
                append(", keep ${Money(total).formatInr()} ready")
            } else if (dailyBurn > 0L) {
                append("Usually ~${Money(dailyBurn).formatInr()} a day")
            } else {
                append("Learning your daily pace")
            }
        }

        return TomorrowPrediction(
            expectedTotalPaise = total,
            dueSubscriptions = dueTomorrow,
            typicalDailySpendPaise = dailyBurn,
            summaryMessage = msg,
        )
    }

    fun forecastBalance(
        currentDate: LocalDate,
        spendableBalancePaise: Long,
        recentTransactions: List<TransactionEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): BalanceForecast {
        val distinctDays = recentTransactions
            .filter { isNormalDebit(it) }
            .map { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            .toSet()

        if (distinctDays.size < minHistoryDays) {
            return BalanceForecast.LearningPace
        }

        val dailyBurn = computeDailyBurnPaise(recentTransactions, zoneId)
            ?: return BalanceForecast.LearningPace
        if (dailyBurn <= 0L) return BalanceForecast.LearningPace

        val daysLeft = if (spendableBalancePaise <= 0L) {
            0
        } else {
            ceil(spendableBalancePaise.toDouble() / dailyBurn.toDouble()).toInt()
        }

        return if (daysLeft <= 45) {
            val date = currentDate.plusDays(daysLeft.toLong())
            val dayLabel = "${date.dayOfMonth}${ordinalSuffix(date.dayOfMonth)}"
            BalanceForecast.RunsOutOn(
                date = date,
                daysRemaining = daysLeft,
                message = "At this speed balance finishes by $dayLabel",
            )
        } else {
            BalanceForecast.HealthyRunway(
                daysRemaining = daysLeft,
                message = "Over 45 days of runway at this pace",
            )
        }
    }

    private fun computeDailyBurnPaise(
        transactions: List<TransactionEntity>,
        zoneId: ZoneId,
    ): Long? {
        val normalDebits = transactions.filter { isNormalDebit(it) && it.amountPaise < outlierCutoffPaise }
        if (normalDebits.isEmpty()) return null
        val days = normalDebits
            .map { Instant.ofEpochMilli(it.occurredAt).atZone(zoneId).toLocalDate() }
            .toSet()
            .size
            .coerceAtLeast(1)
        return normalDebits.sumOf { it.amountPaise } / days
    }

    private fun isNormalDebit(tx: TransactionEntity): Boolean =
        tx.direction == TransactionDirection.DEBIT &&
            tx.status != TransactionStatus.IGNORED &&
            tx.status != TransactionStatus.DELETED &&
            tx.sourceKind != TransactionSourceKind.RECURRING

    private fun ordinalSuffix(day: Int): String = when {
        day in 11..13 -> "th"
        day % 10 == 1 -> "st"
        day % 10 == 2 -> "nd"
        day % 10 == 3 -> "rd"
        else -> "th"
    }
}
