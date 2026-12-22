package com.even.tracker

import com.even.tracker.data.db.SettlementEntity
import com.even.tracker.data.db.SplitEntity
import com.even.tracker.data.db.SplitMode
import com.even.tracker.data.db.SplitStatus
import com.even.tracker.domain.group.SplitCalculator
import org.junit.Assert.assertEquals
import org.junit.Test

class SplitCalculatorTest {

    @Test
    fun equalSplit_distributesRemainderPaiseExactly() {
        val result = SplitCalculator.splitEqual(10_000L, listOf(1L, 2L, 3L)) // ₹100 / 3
        assertEquals(3_334L, result[1L])
        assertEquals(3_333L, result[2L])
        assertEquals(3_333L, result[3L])
        assertEquals(10_000L, result.values.sum())
    }

    @Test
    fun equalSplit_respectsExcludedMember() {
        val result = SplitCalculator.splitEqual(
            totalPaise = 120_000L,
            memberIds = listOf(1L, 2L, 3L, 4L),
            excludedMemberIds = setOf(4L),
        )
        assertEquals(3, result.size)
        assertEquals(40_000L, result[1L])
        assertEquals(120_000L, result.values.sum())
    }

    @Test
    fun percentExactAndShares_sumExactlyToTotal() {
        val pct = SplitCalculator.splitPercent(100_000L, mapOf(1L to 50.0, 2L to 30.0, 3L to 20.0))
        assertEquals(100_000L, pct.values.sum())

        val exact = SplitCalculator.splitExact(50_000L, mapOf(1L to 30_000L, 2L to 20_000L))
        assertEquals(50_000L, exact.values.sum())

        val shares = SplitCalculator.splitByShares(10_000L, mapOf(1L to 2, 2L to 1))
        assertEquals(6_666L, shares[1L])
        assertEquals(3_334L, shares[2L])
        assertEquals(10_000L, shares.values.sum())
    }

    @Test
    fun disputeAndExternalPayer_recalculateNetBalancesCleanly() {
        val splits = listOf(
            // External friend (id=2) paid ₹1,200 dinner; SELF (id=1), Rahul (id=2), Aman (id=3)
            SplitEntity(transactionId = null, paidByMemberId = 2L, groupId = 1L, memberId = 1L, mode = SplitMode.EQUAL, sharePaise = 40_000L, status = SplitStatus.OWED),
            SplitEntity(transactionId = null, paidByMemberId = 2L, groupId = 1L, memberId = 2L, mode = SplitMode.EQUAL, sharePaise = 40_000L, status = SplitStatus.OWED),
            SplitEntity(transactionId = null, paidByMemberId = 2L, groupId = 1L, memberId = 3L, mode = SplitMode.EQUAL, sharePaise = 40_000L, status = SplitStatus.DISPUTED),
        )
        val nets = SplitCalculator.computeMemberNetBalances(splits)
        // Aman's ₹400 is DISPUTED so excluded -> only SELF owes Rahul ₹400
        assertEquals(-40_000L, nets[1L])
        assertEquals(40_000L, nets[2L])
        assertEquals(null, nets[3L])

        val afterSettle = SplitCalculator.computeMemberNetBalances(
            splits = splits,
            settlements = listOf(SettlementEntity(groupId = 1L, fromMemberId = 1L, toMemberId = 2L, amountPaise = 40_000L)),
        )
        assertEquals(0L, afterSettle[1L])
        assertEquals(0L, afterSettle[2L])
    }
}
