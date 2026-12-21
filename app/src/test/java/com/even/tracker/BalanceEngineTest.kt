package com.even.tracker

import com.even.tracker.data.db.AccountEntity
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.balance.BalanceEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceEngineTest {

    private val engine = BalanceEngine()
    private val t0 = 1_766_300_000_000L

    private fun tx(
        accountId: Long = 1L,
        direction: TransactionDirection,
        amountPaise: Long,
        occurredAt: Long = t0 + 1_000L,
        status: TransactionStatus = TransactionStatus.AUTO_FILED,
    ) = TransactionEntity(
        accountId = accountId,
        direction = direction,
        amountPaise = amountPaise,
        merchantRaw = "Test",
        merchantNorm = "test",
        occurredAt = occurredAt,
        confidence = 1.0f,
        sourceKind = TransactionSourceKind.AUTO,
        status = status,
    )

    @Test
    fun openingPlusCreditsMinusDebits_excludesIgnoredAndDeleted() {
        val account = AccountEntity(
            id = 1L,
            name = "Primary",
            type = AccountType.BANK,
            openingBalancePaise = 500_000L, // ₹5,000
        )
        val txs = listOf(
            tx(direction = TransactionDirection.DEBIT, amountPaise = 12_000L),  // -₹120
            tx(direction = TransactionDirection.CREDIT, amountPaise = 50_000L), // +₹500
            tx(direction = TransactionDirection.DEBIT, amountPaise = 99_900L, status = TransactionStatus.IGNORED),
            tx(direction = TransactionDirection.DEBIT, amountPaise = 44_400L, status = TransactionStatus.DELETED),
        )

        val result = engine.computeAccountBalance(account, null, txs)
        assertEquals(538_000L, result.balancePaise) // ₹5,380
        assertFalse(result.isUnset)
        assertTrue(result.isEstimated)
    }

    @Test
    fun unsetAccount_withNoTransactions_isFlaggedUnset() {
        val account = AccountEntity(id = 1L, name = "Primary", type = AccountType.BANK, openingBalancePaise = null)
        val result = engine.computeAccountBalance(account, null, emptyList())
        assertEquals(0L, result.balancePaise)
        assertTrue(result.isUnset)
    }

    @Test
    fun userVerifiedSnapshot_withNoNewTransactions_isNotEstimated() {
        val account = AccountEntity(id = 1L, name = "Primary", type = AccountType.BANK)
        val snapshot = BalanceSnapshotEntity(
            accountId = 1L,
            balancePaise = 543_200L,
            origin = SnapshotOrigin.USER_VERIFIED,
            driftPaise = -2_000L,
            capturedAt = t0 + 10_000L,
        )
        val olderTx = tx(direction = TransactionDirection.DEBIT, amountPaise = 5_000L, occurredAt = t0)
        val result = engine.computeAccountBalance(account, snapshot, listOf(olderTx))
        assertEquals(543_200L, result.balancePaise)
        assertFalse(result.isEstimated)
    }

    @Test
    fun transfer_doesNotInflateSpendTotals() {
        val txs = listOf(
            tx(direction = TransactionDirection.DEBIT, amountPaise = 2_000L),    // ₹20 chai
            tx(direction = TransactionDirection.TRANSFER, amountPaise = -100_000L), // ₹1,000 ATM withdrawal
            tx(direction = TransactionDirection.ADJUSTMENT, amountPaise = -5_000L),
            tx(direction = TransactionDirection.CREDIT, amountPaise = 50_000L),
        )
        assertEquals(2_000L, engine.computeTotalSpendPaise(txs))
    }

    @Test
    fun unifiedNet_excludesCreditCardLiabilityFromSpendableCash() {
        val bank = engine.computeAccountBalance(
            AccountEntity(id = 1L, name = "Primary", type = AccountType.BANK, openingBalancePaise = 500_000L),
            null,
            emptyList(),
        )
        val cash = engine.computeAccountBalance(
            AccountEntity(id = 2L, name = "Cash", type = AccountType.CASH, openingBalancePaise = 50_000L),
            null,
            emptyList(),
        )
        val card = engine.computeAccountBalance(
            AccountEntity(id = 3L, name = "Card", type = AccountType.CREDIT_CARD, openingBalancePaise = 120_000L),
            null,
            emptyList(),
        )

        val summary = engine.computeUnifiedSummary(
            accountBalances = listOf(bank, cash, card),
            toReceivePaise = 40_000L, // ₹400 owed by Rahul
            toPayPaise = 15_000L,     // ₹150 owed to Aman
        )
        assertEquals(550_000L, summary.spendableTotalPaise)
        assertEquals(120_000L, summary.creditCardLiabilityPaise)
        assertEquals(575_000L, summary.unifiedNetPaise) // 5500 + 400 - 150 = 5750
    }

    @Test
    fun planUserBalanceCorrection_createsTransparentAdjustmentAndSnapshot() {
        val plan = engine.planUserBalanceCorrection(
            accountId = 1L,
            calculatedBalancePaise = 555_200L,
            actualBalancePaise = 543_200L,
            nowMillis = t0,
        )
        assertEquals(-12_000L, plan.driftPaise)
        assertEquals(TransactionDirection.ADJUSTMENT, plan.adjustmentTransaction.direction)
        assertEquals(-12_000L, plan.adjustmentTransaction.amountPaise)
        assertEquals(SnapshotOrigin.USER_VERIFIED, plan.snapshot.origin)
        assertEquals(543_200L, plan.snapshot.balancePaise)

        // Regression test for GSD Bug #1: adjustment at snapshot timestamp must NOT double-count.
        val account = AccountEntity(id = 1L, name = "Primary", type = AccountType.BANK)
        val afterSync = engine.computeAccountBalance(
            account = account,
            latestSnapshot = plan.snapshot,
            transactionsSinceAnchor = listOf(plan.adjustmentTransaction),
        )
        assertEquals(543_200L, afterSync.balancePaise)
        assertFalse(afterSync.isEstimated)
    }
}
