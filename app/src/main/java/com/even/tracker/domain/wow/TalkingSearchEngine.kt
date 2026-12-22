package com.even.tracker.domain.wow

import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class TalkingSearchAnswer(
    val query: String,
    val totalPaise: Long,
    val matchCount: Int,
    val scopeLabel: String,
    val summary: String,
)

class TalkingSearchEngine(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {

    fun answer(
        rawQuery: String,
        today: LocalDate,
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
    ): TalkingSearchAnswer? {
        val cleaned = rawQuery.trim().lowercase()
        if (cleaned.isEmpty()) return null

        val rangeFilter: (LocalDate) -> Boolean
        val timeLabel: String
        when {
            "today" in cleaned -> {
                rangeFilter = { it == today }
                timeLabel = "today"
            }
            "yesterday" in cleaned -> {
                val y = today.minusDays(1)
                rangeFilter = { it == y }
                timeLabel = "yesterday"
            }
            "last week" in cleaned -> {
                val start = today.minusDays(13)
                val end = today.minusDays(7)
                rangeFilter = { !it.isBefore(start) && !it.isAfter(end) }
                timeLabel = "last week"
            }
            "this week" in cleaned || "week" in cleaned -> {
                val start = today.minusDays(6)
                rangeFilter = { !it.isBefore(start) && !it.isAfter(today) }
                timeLabel = "this week"
            }
            "last month" in cleaned -> {
                val lm = YearMonth.from(today).minusMonths(1)
                rangeFilter = { YearMonth.from(it) == lm }
                timeLabel = "last month"
            }
            "this month" in cleaned || "month" in cleaned -> {
                val cm = YearMonth.from(today)
                rangeFilter = { YearMonth.from(it) == cm }
                timeLabel = "this month"
            }
            else -> {
                rangeFilter = { true }
                timeLabel = "all time"
            }
        }

        // Check category match first
        val matchedCategory = categories.firstOrNull { cat ->
            val name = cat.name.lowercase()
            Regex("""\b${Regex.escape(name)}\b""").containsMatchIn(cleaned)
        }

        // Strip common question/stop words to isolate merchant keyword if no category matched
        val keywords = if (matchedCategory == null) {
            cleaned
                .replace(Regex("""[^\p{L}\p{M}\p{N}\s]"""), " ")
                .split(Regex("""\s+"""))
                .filter { it.length >= 2 && it !in STOP_WORDS }
        } else {
            emptyList()
        }

        val matches = transactions.filter { tx ->
            if (tx.status == TransactionStatus.IGNORED) return@filter false
            if (tx.direction != TransactionDirection.DEBIT) return@filter false
            val date = Instant.ofEpochMilli(tx.occurredAt).atZone(zoneId).toLocalDate()
            if (!rangeFilter(date)) return@filter false

            when {
                matchedCategory != null -> tx.categoryId == matchedCategory.id
                keywords.isNotEmpty() -> {
                    val hay = "${tx.merchantRaw} ${tx.merchantNorm} ${tx.note.orEmpty()}".lowercase()
                    keywords.all { kw -> kw in hay }
                }
                else -> true
            }
        }

        val total = matches.sumOf { it.amountPaise }
        val subjectLabel = when {
            matchedCategory != null -> matchedCategory.name
            keywords.isNotEmpty() -> keywords.joinToString(" ")
            else -> "all spends"
        }

        val summary = when {
            matches.isEmpty() -> "No spends found for \"$subjectLabel\" ($timeLabel)."
            matches.size == 1 -> "${Money(total).formatInr()} on $subjectLabel ($timeLabel · 1 entry)"
            else -> "${Money(total).formatInr()} on $subjectLabel ($timeLabel · ${matches.size} entries)"
        }

        return TalkingSearchAnswer(
            query = rawQuery.trim(),
            totalPaise = total,
            matchCount = matches.size,
            scopeLabel = "$subjectLabel · $timeLabel",
            summary = summary,
        )
    }

    companion object {
        private val STOP_WORDS = setOf(
            "how", "much", "did", "spend", "spent", "on", "in", "for", "my",
            "the", "total", "this", "last", "week", "month", "today", "yesterday",
            "is", "was", "have", "what", "show", "me", "rupees", "rs", "inr",
        )
    }
}
