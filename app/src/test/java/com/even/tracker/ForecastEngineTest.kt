package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.smart.BalanceForecast
import com.even.tracker.domain.smart.DetectedSubscription
import com.even.tracker.domain.smart.ForecastEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ForecastEngineTest {

    private val engine = ForecastEngine()
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 16)

    private fun dailySpend(day: Int, amountPaise: Long, direction: TransactionDirection = TransactionDirection.DEBIT) =
        TransactionEntity(
            accountId = 1L,
            direction = direction,
            amountPaise = amountPaise,
            merchantRaw = "Daily",
            merchantNorm = "daily",
            occurredAt = ZonedDateTime.of(2026, 12, day, 13, 0, 0, 0, zone).toInstant().toEpochMilli(),
            confidence = 1.0f,
            sourceKind = TransactionSourceKind.AUTO,
            status = TransactionStatus.AUTO_FILED,
        )

    @Test
    fun sparseHistory_returnsLearningPace() {
        val txs = listOf(dailySpend(14, 20_000L), dailySpend(15, 20_000L))
        val forecast = engine.forecastBalance(today, 200_000L, txs, zone)
        assertTrue(forecast is BalanceForecast.LearningPace)
    }

    @Test
    fun balanceForecast_excludesTransfersAndOutliers() {
        val txs = (9..15).map { dailySpend(it, 20_000L) } + listOf(
            dailySpend(12, 1_000_000L, TransactionDirection.TRANSFER), // Excluded transfer
            dailySpend(13, 800_000L),                                 // Excluded one-off outlier >= ₹5,000
        )
        // ₹200/day burn, ₹2,000 balance -> 10 days -> Dec 26th
        val forecast = engine.forecastBalance(today, 200_000L, txs, zone)
        assertTrue(forecast is BalanceForecast.RunsOutOn)
        val runsOut = forecast as BalanceForecast.RunsOutOn
        assertEquals(10, runsOut.daysRemaining)
        assertEquals(LocalDate.of(2026, 12, 26), runsOut.date)
        assertEquals("At this speed balance finishes by 26th", runsOut.message)
    }

    @Test
    fun predictTomorrow_combinesDueSubscriptionAndDailyBurn() {
        val txs = (9..15).map { dailySpend(it, 20_000L) } // ₹200/day
        val tomorrowMillis = ZonedDateTime.of(2026, 12, 17, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        val subs = listOf(
            DetectedSubscription(
                merchantNorm = "netflix",
                displayName = "Netflix",
                latestAmountPaise = 29_900L,
                previousAmountPaise = 29_900L,
                cadenceDays = 30,
                nextExpectedAt = tomorrowMillis,
                priceChanged = false,
                occurrences = 2,
            )
        )
        val prediction = engine.predictTomorrow(today, txs, subs, zone)
        assertEquals(49_900L, prediction.expectedTotalPaise)
        assertTrue(prediction.summaryMessage.contains("Netflix ₹299"))
    }
}
