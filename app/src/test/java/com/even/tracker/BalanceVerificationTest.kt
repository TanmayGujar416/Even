package com.even.tracker

import com.even.tracker.data.db.AccountEntity
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.domain.balance.BalanceEngine
import com.even.tracker.ui.review.BalanceVerificationHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class BalanceVerificationTest {

    private val engine = BalanceEngine()
    private val now = 1_766_300_000_000L

    @Test
    fun confirmBalanceRight_createsZeroDriftVerifiedSnapshot() {
        val snapshot = BalanceVerificationHelper.buildVerifiedSnapshot(
            accountId = 1L,
            confirmedBalancePaise = 543_200L,
            nowMillis = now,
        )
        assertEquals(SnapshotOrigin.USER_VERIFIED, snapshot.origin)
        assertEquals(0L, snapshot.driftPaise)
        assertEquals(543_200L, snapshot.balancePaise)

        val account = AccountEntity(id = 1L, name = "Primary", type = AccountType.BANK)
        val result = engine.computeAccountBalance(account, snapshot, emptyList())
        assertEquals(543_200L, result.balancePaise)
        assertFalse(result.isEstimated)
    }

    @Test
    fun fixBalance_positiveAndNegativeDrift_reconcilesWithoutDoubleCounting() {
        assertEquals(-12_000L, BalanceVerificationHelper.calculateDriftPaise(555_200L, 543_200L))
        assertEquals(8_000L, BalanceVerificationHelper.calculateDriftPaise(500_000L, 508_000L))

        val plan = engine.planUserBalanceCorrection(
            accountId = 1L,
            calculatedBalancePaise = 500_000L,
            actualBalancePaise = 508_000L,
            nowMillis = now,
        )
        val account = AccountEntity(id = 1L, name = "Primary", type = AccountType.BANK)
        val reconciled = engine.computeAccountBalance(
            account = account,
            latestSnapshot = plan.snapshot,
            transactionsSinceAnchor = listOf(plan.adjustmentTransaction),
        )
        assertEquals(508_000L, reconciled.balancePaise)
        assertFalse(reconciled.isEstimated)
    }
}
