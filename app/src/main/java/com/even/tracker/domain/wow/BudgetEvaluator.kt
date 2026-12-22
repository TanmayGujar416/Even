package com.even.tracker.domain.wow

import com.even.tracker.data.db.BudgetEntity
import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class BudgetStatusUi(
    val budget: BudgetEntity,
    val categoryName: String,
    val spentPaise: Long,
    val remainingPaise: Long,
    val percentUsed: Int,
    val isWarning: Boolean,
    val isExceeded: Boolean,
    val statusText: String,
)

class BudgetEvaluator(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {

    fun evaluate(
        today: LocalDate,
        budgets: List<BudgetEntity>,
        categories: List<CategoryEntity>,
        transactions: List<TransactionEntity>,
    ): List<BudgetStatusUi> {
        val currentMonth = YearMonth.from(today)
        val catById = categories.associate { it.id to it.name }

        val spentByCategory = mutableMapOf<Long, Long>()
        for (tx in transactions) {
            if (tx.status == TransactionStatus.IGNORED) continue
            if (tx.direction != TransactionDirection.DEBIT) continue
            val catId = tx.categoryId ?: continue
            val txMonth = YearMonth.from(Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate())
            if (txMonth == currentMonth) {
                spentByCategory[catId] = (spentByCategory[catId] ?: 0L) + tx.amountPaise
            }
        }

        return budgets.map { budget ->
            val spent = spentByCategory[budget.categoryId] ?: 0L
            val limit = budget.monthlyLimitPaise.coerceAtLeast(1L)
            val remaining = budget.monthlyLimitPaise - spent
            val percent = ((spent * 100L) / limit).toInt()
            val isExceeded = spent > budget.monthlyLimitPaise
            val isWarning = !isExceeded && percent >= budget.warnAtPercent
            val statusText = when {
                isExceeded -> "Over by ${Money(-remaining).formatInr()}"
                isWarning -> "${Money(remaining).formatInr()} left (${percent}% used)"
                else -> "${Money(remaining).formatInr()} left"
            }

            BudgetStatusUi(
                budget = budget,
                categoryName = catById[budget.categoryId] ?: "Category",
                spentPaise = spent,
                remainingPaise = remaining,
                percentUsed = percent,
                isWarning = isWarning,
                isExceeded = isExceeded,
                statusText = statusText,
            )
        }.sortedByDescending { it.percentUsed }
    }
}
