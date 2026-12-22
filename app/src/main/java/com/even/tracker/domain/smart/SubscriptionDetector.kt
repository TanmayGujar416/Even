package com.even.tracker.domain.smart

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionStatus
import kotlin.math.abs

data class DetectedSubscription(
    val merchantNorm: String,
    val displayName: String,
    val latestAmountPaise: Long,
    val previousAmountPaise: Long?,
    val cadenceDays: Int,
    val nextExpectedAt: Long,
    val priceChanged: Boolean,
    val occurrences: Int,
)

/**
 * Finds recurring monthly subscriptions (Netflix, Spotify, iCloud, WiFi, etc.)
 * matching normalized merchant + ~28–32 day cadence (25..36 day tolerance)
 * while tolerating price hikes (flags [priceChanged] when outside ±15% or any change).
 */
class SubscriptionDetector(
    private val minCadenceDays: Int = 25,
    private val maxCadenceDays: Int = 36,
    private val priceToleranceFraction: Double = 0.15,
) {

    fun detect(transactions: List<TransactionEntity>): List<DetectedSubscription> {
        val debits = transactions.filter {
            it.direction == TransactionDirection.DEBIT &&
                it.status != TransactionStatus.IGNORED &&
                it.status != TransactionStatus.DELETED &&
                it.merchantNorm != "unknown"
        }

        return debits
            .groupBy { it.merchantNorm }
            .mapNotNull { (merchantNorm, items) ->
                val sorted = items.sortedBy { it.occurredAt }
                if (sorted.size < 2) return@mapNotNull null

                val intervalsDays = sorted.zipWithNext { a, b ->
                    ((b.occurredAt - a.occurredAt) / MILLIS_PER_DAY).toInt()
                }
                val isMonthlyCadence = intervalsDays.all { it in minCadenceDays..maxCadenceDays }
                if (!isMonthlyCadence) return@mapNotNull null

                val latest = sorted.last()
                val previous = sorted[sorted.size - 2]
                val avgCadence = intervalsDays.average().toInt().coerceIn(minCadenceDays, maxCadenceDays)
                val nextExpected = latest.occurredAt + (avgCadence * MILLIS_PER_DAY)

                val relativeDiff = if (previous.amountPaise > 0L) {
                    abs(latest.amountPaise - previous.amountPaise).toDouble() / previous.amountPaise.toDouble()
                } else {
                    0.0
                }
                val withinStandardTolerance = relativeDiff <= priceToleranceFraction
                val isKnownSub = KNOWN_SUBSCRIPTION_KEYWORDS.any { merchantNorm.contains(it) }

                // Accept price hikes within ±15%, or larger changes on known subscription merchants.
                if (!withinStandardTolerance && !isKnownSub) return@mapNotNull null

                DetectedSubscription(
                    merchantNorm = merchantNorm,
                    displayName = latest.merchantRaw,
                    latestAmountPaise = latest.amountPaise,
                    previousAmountPaise = previous.amountPaise,
                    cadenceDays = avgCadence,
                    nextExpectedAt = nextExpected,
                    priceChanged = latest.amountPaise != previous.amountPaise,
                    occurrences = sorted.size,
                )
            }
            .sortedBy { it.nextExpectedAt }
    }

    companion object {
        private const val MILLIS_PER_DAY = 24 * 60 * 60_000L
        private val KNOWN_SUBSCRIPTION_KEYWORDS = setOf(
            "netflix", "spotify", "icloud", "youtube", "hotstar", "prime",
            "wifi", "broadband", "fibernet", "airtel", "jio", "apple", "google one",
        )
    }
}
