package com.even.tracker.domain.balance

import com.even.tracker.data.db.AccountEntity
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus

/**
 * Seam for Phase 4 group receivables/payables.
 * Stubbed to zero in V1 until group splits and settlements are added.
 */
interface GroupBalanceProvider {
    suspend fun getToReceivePaise(): Long = 0L
    suspend fun getToPayPaise(): Long = 0L
}

object ZeroGroupBalanceProvider : GroupBalanceProvider

data class AccountBalanceResult(
    val accountId: Long,
    val name: String,
    val type: AccountType,
    val balancePaise: Long,
    val isEstimated: Boolean,
    val isUnset: Boolean,
    val lastVerifiedAt: Long?,
)

data class UnifiedBalanceSummary(
    val accounts: List<AccountBalanceResult>,
    val spendableTotalPaise: Long,      // BANK + CASH + WALLET
    val creditCardLiabilityPaise: Long, // Positive owed liability, excluded from spendable cash
    val toReceivePaise: Long,
    val toPayPaise: Long,
) {
    /** Unified Net = Active Spendable Accounts + To Receive - To Pay */
    val unifiedNetPaise: Long
        get() = spendableTotalPaise + toReceivePaise - toPayPaise
}

data class BalanceCorrectionPlan(
    val adjustmentTransaction: TransactionEntity,
    val snapshot: BalanceSnapshotEntity,
    val driftPaise: Long,
)

/**
 * Pure-Kotlin balance engine for V1 (strictly no SMS Avl Bal).
 *
 * Truth model:
 * - Each account starts from its latest anchor snapshot (OPENING or USER_VERIFIED).
 * - Subsequent non-ignored/non-deleted transactions apply as deltas.
 * - Internal TRANSFER entries are excluded from spend totals via [computeTotalSpendPaise].
 * - User balance fixes produce an explicit ADJUSTMENT transaction + USER_VERIFIED snapshot.
 */
class BalanceEngine {

    fun computeAccountBalance(
        account: AccountEntity,
        latestSnapshot: BalanceSnapshotEntity?,
        transactionsSinceAnchor: List<TransactionEntity>,
    ): AccountBalanceResult {
        val anchorPaise = latestSnapshot?.balancePaise ?: account.openingBalancePaise
        val isUnset = anchorPaise == null
        val anchorTime = latestSnapshot?.capturedAt ?: Long.MIN_VALUE

        val activeDeltas = transactionsSinceAnchor.filter { tx ->
            tx.accountId == account.id &&
                tx.status != TransactionStatus.IGNORED &&
                tx.status != TransactionStatus.DELETED &&
                tx.occurredAt >= anchorTime
        }

        val deltaPaise = activeDeltas.sumOf { tx ->
            when (tx.direction) {
                TransactionDirection.CREDIT -> tx.amountPaise
                TransactionDirection.DEBIT -> -tx.amountPaise
                // Signed delta stored in amountPaise for ADJUSTMENT / TRANSFER rows on this account.
                TransactionDirection.ADJUSTMENT,
                TransactionDirection.TRANSFER,
                -> tx.amountPaise
            }
        }

        val finalPaise = (anchorPaise ?: 0L) + deltaPaise
        val isEstimated = latestSnapshot?.origin != SnapshotOrigin.USER_VERIFIED || activeDeltas.isNotEmpty()

        return AccountBalanceResult(
            accountId = account.id,
            name = account.name,
            type = account.type,
            balancePaise = finalPaise,
            isEstimated = isEstimated,
            isUnset = isUnset && activeDeltas.isEmpty(),
            lastVerifiedAt = latestSnapshot?.capturedAt ?: account.lastVerifiedAt,
        )
    }

    fun computeUnifiedSummary(
        accountBalances: List<AccountBalanceResult>,
        toReceivePaise: Long = 0L,
        toPayPaise: Long = 0L,
    ): UnifiedBalanceSummary {
        val spendable = accountBalances
            .filter { it.type != AccountType.CREDIT_CARD }
            .sumOf { it.balancePaise }
        val cardLiability = accountBalances
            .filter { it.type == AccountType.CREDIT_CARD }
            .sumOf { it.balancePaise }

        return UnifiedBalanceSummary(
            accounts = accountBalances,
            spendableTotalPaise = spendable,
            creditCardLiabilityPaise = cardLiability,
            toReceivePaise = toReceivePaise,
            toPayPaise = toPayPaise,
        )
    }

    /**
     * Computes real spending excluding credits, internal self-transfers,
     * balance adjustments, ignored items, and deleted entries.
     */
    fun computeTotalSpendPaise(transactions: List<TransactionEntity>): Long =
        transactions
            .filter {
                it.direction == TransactionDirection.DEBIT &&
                    it.status != TransactionStatus.IGNORED &&
                    it.status != TransactionStatus.DELETED
            }
            .sumOf { it.amountPaise }

    /**
     * Builds an explicit ADJUSTMENT transaction + USER_VERIFIED snapshot when the user
     * corrects their balance during Daily Review or Sync Balance.
     */
    fun planUserBalanceCorrection(
        accountId: Long,
        calculatedBalancePaise: Long,
        actualBalancePaise: Long,
        nowMillis: Long,
    ): BalanceCorrectionPlan {
        val driftPaise = actualBalancePaise - calculatedBalancePaise
        val adjustment = TransactionEntity(
            accountId = accountId,
            categoryId = null,
            direction = TransactionDirection.ADJUSTMENT,
            amountPaise = driftPaise,
            merchantRaw = "Balance adjustment",
            merchantNorm = "balance adjustment",
            refId = null,
            occurredAt = nowMillis,
            confidence = 1.0f,
            sourceKind = TransactionSourceKind.MANUAL,
            status = TransactionStatus.VERIFIED,
            note = "Manual balance sync",
        )
        val snapshot = BalanceSnapshotEntity(
            accountId = accountId,
            balancePaise = actualBalancePaise,
            origin = SnapshotOrigin.USER_VERIFIED,
            driftPaise = driftPaise,
            capturedAt = nowMillis,
        )
        return BalanceCorrectionPlan(
            adjustmentTransaction = adjustment,
            snapshot = snapshot,
            driftPaise = driftPaise,
        )
    }
}
