package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.dedup.DedupDecision
import com.even.tracker.domain.dedup.Deduplicator
import com.even.tracker.domain.dedup.ExistingTransactionSnapshot
import com.even.tracker.domain.dedup.MergeReason
import com.even.tracker.domain.parser.ParsedEvent
import com.even.tracker.domain.parser.ParserRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeduplicatorTest {

    private val deduplicator = Deduplicator()
    private val baseTime = 1_766_300_000_000L

    @Test
    fun sameNotificationKeyRepost_mergesIntoExisting() {
        val existing = ExistingTransactionSnapshot(
            transactionId = 10L,
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|123",
            direction = TransactionDirection.DEBIT,
            amountPaise = 12_000L,
            merchantNorm = "zomato",
            refId = null,
            occurredAt = baseTime,
        )
        val repost = ParsedEvent(
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|123",
            direction = TransactionDirection.DEBIT,
            amountPaise = 12_000L,
            merchantRaw = "Zomato",
            merchantNorm = "zomato",
            refId = null,
            occurredAt = baseTime + 45_000L,
            ruleId = "gpay_debit_paid_to",
        )

        val decision = deduplicator.decide(repost, listOf(existing))
        assertEquals(DedupDecision.MergeInto(10L, MergeReason.SAME_NOTIFICATION_KEY), decision)
    }

    @Test
    fun twoRealChaiPaymentsTwoMinutesApart_remainSeparate() {
        val firstChai = ExistingTransactionSnapshot(
            transactionId = 11L,
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|chai-1",
            direction = TransactionDirection.DEBIT,
            amountPaise = 2_000L,
            merchantNorm = "sharma chai wala",
            refId = null,
            occurredAt = baseTime,
        )
        val secondChai = ParsedEvent(
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|chai-2",
            direction = TransactionDirection.DEBIT,
            amountPaise = 2_000L,
            merchantRaw = "Sharma Chai Wala",
            merchantNorm = "sharma chai wala",
            refId = null,
            occurredAt = baseTime + 120_000L, // 2 minutes later
            ruleId = "gpay_debit_paid_to",
        )

        val decision = deduplicator.decide(secondChai, listOf(firstChai))
        assertTrue(decision is DedupDecision.InsertNew)
    }

    @Test
    fun delayedUpdateWithMatchingRefId_mergesAcrossAnyWindow() {
        val existing = ExistingTransactionSnapshot(
            transactionId = 12L,
            sourcePkg = ParserRegistry.PKG_PHONEPE,
            notificationKey = "0|pp|1",
            direction = TransactionDirection.DEBIT,
            amountPaise = 50_000L,
            merchantNorm = "rahul sharma",
            refId = "412345678901",
            occurredAt = baseTime,
        )
        val delayed = ParsedEvent(
            sourcePkg = ParserRegistry.PKG_PHONEPE,
            notificationKey = "0|pp|2",
            direction = TransactionDirection.DEBIT,
            amountPaise = 50_000L,
            merchantRaw = "Rahul Sharma",
            merchantNorm = "rahul sharma",
            refId = "412345678901",
            occurredAt = baseTime + 40 * 60_000L, // 40 minutes later
            ruleId = "phonepe_debit_paid",
        )

        val decision = deduplicator.decide(delayed, listOf(existing))
        assertEquals(DedupDecision.MergeInto(12L, MergeReason.SAME_REF_ID), decision)
    }

    @Test
    fun crossSourceMatchWithinFiveMinutes_mergesForFutureAdapters() {
        val existing = ExistingTransactionSnapshot(
            transactionId = 13L,
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|99",
            direction = TransactionDirection.DEBIT,
            amountPaise = 12_000L,
            merchantNorm = "unknown",
            refId = null,
            occurredAt = baseTime,
        )
        val otherSource = ParsedEvent(
            sourcePkg = "future.adapter.source",
            notificationKey = "0|future|1",
            direction = TransactionDirection.DEBIT,
            amountPaise = 12_000L,
            merchantRaw = "Swiggy",
            merchantNorm = "swiggy",
            refId = null,
            occurredAt = baseTime + 90_000L,
            ruleId = "future_rule",
        )

        val decision = deduplicator.decide(otherSource, listOf(existing))
        assertEquals(DedupDecision.MergeInto(13L, MergeReason.CROSS_SOURCE_MATCH), decision)
    }

    @Test
    fun sameAmountDifferentRefIds_remainSeparate() {
        val existing = ExistingTransactionSnapshot(
            transactionId = 14L,
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|a",
            direction = TransactionDirection.DEBIT,
            amountPaise = 2_000L,
            merchantNorm = "chai point",
            refId = "REF11111111",
            occurredAt = baseTime,
        )
        val second = ParsedEvent(
            sourcePkg = ParserRegistry.PKG_GPAY,
            notificationKey = "0|gpay|b",
            direction = TransactionDirection.DEBIT,
            amountPaise = 2_000L,
            merchantRaw = "Chai Point",
            merchantNorm = "chai point",
            refId = "REF22222222",
            occurredAt = baseTime + 30_000L,
            ruleId = "gpay_debit_paid_to",
        )

        val decision = deduplicator.decide(second, listOf(existing))
        assertTrue(decision is DedupDecision.InsertNew)
    }
}
