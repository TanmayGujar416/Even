package com.even.tracker.domain.smart

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionStatus

data class LeakSummary(
    val totalPaise: Long,
    val transactionCount: Int,
    val thresholdPaise: Long,
    val topMerchants: List<Pair<String, Long>>,
)

/**
 * Aggregates small frequent debits (e.g. ₹20 + ₹30 + ₹50 <= ₹100)
 * so the user sees quiet "leak" spending adding up over a month.
 */
class LeakDetector(
    private val defaultThresholdPaise: Long = 10_000L, // ₹100
) {

    fun analyze(
        transactions: List<TransactionEntity>,
        thresholdPaise: Long = defaultThresholdPaise,
    ): LeakSummary {
        val smallDebits = transactions.filter {
            it.direction == TransactionDirection.DEBIT &&
                it.status != TransactionStatus.IGNORED &&
                it.status != TransactionStatus.DELETED &&
                it.amountPaise in 1L..thresholdPaise
        }

        val total = smallDebits.sumOf { it.amountPaise }
        val top = smallDebits
            .groupBy { it.merchantRaw }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }
            .entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }

        return LeakSummary(
            totalPaise = total,
            transactionCount = smallDebits.size,
            thresholdPaise = thresholdPaise,
            topMerchants = top,
        )
    }
}
