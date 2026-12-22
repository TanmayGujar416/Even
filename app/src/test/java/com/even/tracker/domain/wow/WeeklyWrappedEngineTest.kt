package com.even.tracker.domain.wow

import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class WeeklyWrappedEngineTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val engine = WeeklyWrappedEngine(zone)
    private val today = LocalDate.of(2026, 12, 22)

    private fun tx(daysAgo: Long, paise: Long, catId: Long? = 1L, dir: TransactionDirection = TransactionDirection.DEBIT) =
        TransactionEntity(
            id = daysAgo * 100 + paise,
            accountId = 1L,
            categoryId = catId,
            merchantRaw = "Test",
            merchantNorm = "test",
            amountPaise = paise,
            direction = dir,
            sourceKind = TransactionSourceKind.MANUAL,
            status = TransactionStatus.AUTO_FILED,
            confidence = 0.95f,
            occurredAt = today.minusDays(daysAgo).atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli(),
        )

    @Test
    fun computesDeltaAndTopCategoryIgnoringCredits() {
        val cats = listOf(
            CategoryEntity(id = 1L, name = "Food", iconKey = "restaurant"),
            CategoryEntity(id = 2L, name = "Travel", iconKey = "directions_bus"),
        )
        val txs = listOf(
            tx(daysAgo = 0, paise = 40_000L, catId = 1L),   // ₹400 Food this week
            tx(daysAgo = 2, paise = 20_000L, catId = 2L),   // ₹200 Travel this week
            tx(daysAgo = 1, paise = 500_000L, catId = 1L, dir = TransactionDirection.CREDIT), // ignored
            tx(daysAgo = 8, paise = 100_000L, catId = 1L),  // ₹1,000 last week
        )
        val wrapped = engine.compute(today, txs, cats)
        assertEquals(60_000L, wrapped.thisWeekSpendPaise)
        assertEquals(100_000L, wrapped.lastWeekSpendPaise)
        assertEquals(-40_000L, wrapped.deltaPaise)
        assertEquals("Food", wrapped.topCategoryName)
        assertEquals(40_000L, wrapped.topCategoryPaise)
        assertEquals("This week ₹600", wrapped.headline)
        assertEquals("Saved ₹400 vs last week · Top: Food", wrapped.detail)
    }
}
