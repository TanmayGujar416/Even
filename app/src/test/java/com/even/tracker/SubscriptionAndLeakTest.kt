package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.smart.LeakDetector
import com.even.tracker.domain.smart.SubscriptionDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SubscriptionAndLeakTest {

    private val subDetector = SubscriptionDetector()
    private val leakDetector = LeakDetector()
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun debit(
        merchant: String,
        amountPaise: Long,
        month: Int,
        day: Int,
    ) = TransactionEntity(
        accountId = 1L,
        direction = TransactionDirection.DEBIT,
        amountPaise = amountPaise,
        merchantRaw = merchant,
        merchantNorm = merchant.lowercase(),
        occurredAt = ZonedDateTime.of(2026, month, day, 10, 0, 0, 0, zone).toInstant().toEpochMilli(),
        confidence = 1.0f,
        sourceKind = TransactionSourceKind.AUTO,
        status = TransactionStatus.AUTO_FILED,
    )

    @Test
    fun subscriptionDetector_catchesNetflixPriceChange() {
        val txs = listOf(
            debit("Netflix", 19_900L, 10, 5), // ₹199
            debit("Netflix", 29_900L, 11, 5), // ₹299 price hike
        )
        val found = subDetector.detect(txs)
        assertEquals(1, found.size)
        assertEquals("Netflix", found.first().displayName)
        assertEquals(29_900L, found.first().latestAmountPaise)
        assertEquals(19_900L, found.first().previousAmountPaise)
        assertTrue(found.first().priceChanged)
    }

    @Test
    fun subscriptionDetector_allowsFifteenPercentDriftOnGenericMerchant() {
        val txs = listOf(
            debit("Local Gym", 100_000L, 10, 1), // ₹1,000
            debit("Local Gym", 110_000L, 11, 1), // ₹1,100 (+10%)
        )
        val found = subDetector.detect(txs)
        assertEquals(1, found.size)
        assertTrue(found.first().priceChanged)
    }

    @Test
    fun leakDetector_sumsSmallSpendsUnderHundredRupees() {
        val txs = listOf(
            debit("Chai", 2_000L, 12, 1),
            debit("Snacks", 3_000L, 12, 2),
            debit("Auto", 5_000L, 12, 3),
            debit("Rent", 800_000L, 12, 4), // Excluded (> ₹100)
        )
        val summary = leakDetector.analyze(txs)
        assertEquals(10_000L, summary.totalPaise) // ₹100
        assertEquals(3, summary.transactionCount)
        assertEquals("Auto", summary.topMerchants.first().first)
    }
}
