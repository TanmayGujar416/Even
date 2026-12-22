package com.even.tracker.domain.wow

import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class WeeklyWrappedSummary(
    val thisWeekSpendPaise: Long,
    val lastWeekSpendPaise: Long,
    val deltaPaise: Long, // positive = spent more than last week, negative = saved
    val topCategoryName: String?,
    val topCategoryPaise: Long,
    val transactionCount: Int,
    val headline: String,
    val detail: String,
)

class WeeklyWrappedEngine(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {

    fun compute(
        today: LocalDate,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
    ): WeeklyWrappedSummary {
        val catById = categories.associate { it.id to it.name }
        val thisWeekStart = today.minusDays(6)
        val lastWeekStart = today.minusDays(13)
        val lastWeekEnd = today.minusDays(7)

        var thisWeekTotal = 0L
        var lastWeekTotal = 0L
        var thisWeekCount = 0
        val byCategory = mutableMapOf<String, Long>()

        for (tx in transactions) {
            if (tx.status == TransactionStatus.IGNORED) continue
            if (tx.direction != TransactionDirection.DEBIT) continue
            if (tx.amountPaise <= 0L) continue

            val date = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
            when {
                !date.isBefore(thisWeekStart) && !date.isAfter(today) -> {
                    thisWeekTotal += tx.amountPaise
                    thisWeekCount++
                    val catName = tx.categoryId?.let { catById[it] } ?: "Uncategorized"
                    byCategory[catName] = (byCategory[catName] ?: 0L) + tx.amountPaise
                }
                !date.isBefore(lastWeekStart) && !date.isAfter(lastWeekEnd) -> {
                    lastWeekTotal += tx.amountPaise
                }
            }
        }

        val topEntry = byCategory.maxByOrNull { it.value }
        val delta = thisWeekTotal - lastWeekTotal

        val headline = when {
            thisWeekTotal == 0L -> "No spends this week yet"
            else -> "This week ${Money(thisWeekTotal).formatInr()}"
        }

        val detail = buildString {
            when {
                thisWeekTotal == 0L -> append("Track a few days to unlock your weekly summary.")
                lastWeekTotal == 0L -> {
                    if (topEntry != null) {
                        append("Top: ${topEntry.key} ${Money(topEntry.value).formatInr()}")
                    } else {
                        append("$thisWeekCount entries tracked")
                    }
                }
                delta < 0L -> {
                    append("Saved ${Money(-delta).formatInr()} vs last week")
                    if (topEntry != null) append(" · Top: ${topEntry.key}")
                }
                delta > 0L -> {
                    append("${Money(delta).formatInr()} more than last week")
                    if (topEntry != null) append(" · Top: ${topEntry.key}")
                }
                else -> {
                    append("Same pace as last week")
                    if (topEntry != null) append(" · Top: ${topEntry.key}")
                }
            }
        }

        return WeeklyWrappedSummary(
            thisWeekSpendPaise = thisWeekTotal,
            lastWeekSpendPaise = lastWeekTotal,
            deltaPaise = delta,
            topCategoryName = topEntry?.key,
            topCategoryPaise = topEntry?.value ?: 0L,
            transactionCount = thisWeekCount,
            headline = headline,
            detail = detail,
        )
    }
}
