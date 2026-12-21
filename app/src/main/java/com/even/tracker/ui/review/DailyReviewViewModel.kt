package com.even.tracker.ui.review

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.balance.BalanceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Pure-Kotlin helper for verifying or fixing an account balance cleanly.
 * Tested directly in BalanceVerificationTest.
 */
object BalanceVerificationHelper {

    fun buildVerifiedSnapshot(
        accountId: Long,
        confirmedBalancePaise: Long,
        nowMillis: Long,
    ): BalanceSnapshotEntity = BalanceSnapshotEntity(
        accountId = accountId,
        balancePaise = confirmedBalancePaise,
        origin = SnapshotOrigin.USER_VERIFIED,
        driftPaise = 0L,
        capturedAt = nowMillis,
    )

    fun calculateDriftPaise(
        calculatedBalancePaise: Long,
        actualBalancePaise: Long,
    ): Long = actualBalancePaise - calculatedBalancePaise
}

data class CategoryBarUi(
    val categoryName: String,
    val amountPaise: Long,
    val fraction: Float,
)

class DailyReviewViewModel(application: Application) : AndroidViewModel(application) {

    private val db = EvenDatabase.getInstance(application)
    private val transactionDao = db.transactionDao()
    private val snapshotDao = db.balanceSnapshotDao()
    private val accountDao = db.accountDao()
    private val balanceEngine = BalanceEngine()

    fun confirmBalanceRight(accountId: Long, confirmedBalancePaise: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            snapshotDao.insert(
                BalanceVerificationHelper.buildVerifiedSnapshot(
                    accountId = accountId,
                    confirmedBalancePaise = confirmedBalancePaise,
                    nowMillis = now,
                )
            )
            val account = accountDao.getById(accountId) ?: return@launch
            accountDao.update(
                account.copy(
                    cachedBalancePaise = confirmedBalancePaise,
                    lastVerifiedAt = now,
                )
            )
        }
    }

    fun fixBalance(
        accountId: Long,
        calculatedBalancePaise: Long,
        actualBalancePaise: Long,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val plan = balanceEngine.planUserBalanceCorrection(
                accountId = accountId,
                calculatedBalancePaise = calculatedBalancePaise,
                actualBalancePaise = actualBalancePaise,
                nowMillis = now,
            )
            if (plan.driftPaise != 0L) {
                transactionDao.insert(plan.adjustmentTransaction)
            }
            snapshotDao.insert(plan.snapshot)
            val account = accountDao.getById(accountId) ?: return@launch
            accountDao.update(
                account.copy(
                    cachedBalancePaise = actualBalancePaise,
                    lastVerifiedAt = now,
                )
            )
        }
    }

    fun verifyAllPending() {
        viewModelScope.launch(Dispatchers.IO) {
            val pending = transactionDao.getBetween(
                fromMillis = 0L,
                toMillis = System.currentTimeMillis() + 60_000L,
            ).filter { it.status == TransactionStatus.NEEDS_REVIEW }
            pending.forEach { tx ->
                transactionDao.updateStatus(tx.id, TransactionStatus.VERIFIED)
            }
        }
    }
}
