package com.even.tracker.domain.wow

import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TalkingSearchEngineTest {

    private val zone = ZoneId.of("Asia/Kolkata")
    private val engine = TalkingSearchEngine(zone)
    private val today = LocalDate.of(2026, 12, 22)
    private val cats = listOf(
        CategoryEntity(id = 1L, name = "Food", iconKey = "restaurant"),
        CategoryEntity(id = 2L, name = "Travel", iconKey = "directions_bus"),
    )

    private fun tx(id: Long, date: LocalDate, merchant: String, catId: Long, paise: Long) = TransactionEntity(
        id = id,
        accountId = 1L,
        categoryId = catId,
        merchantRaw = merchant,
        merchantNorm = merchant.lowercase(),
        amountPaise = paise,
        direction = TransactionDirection.DEBIT,
        sourceKind = TransactionSourceKind.MANUAL,
        status = TransactionStatus.AUTO_FILED,
        confidence = 0.9f,
        occurredAt = date.atStartOfDay(zone).plusHours(12).toInstant().toEpochMilli(),
    )

    @Test
    fun answersCategoryAndMerchantQueries() {
        val txs = listOf(
            tx(1, today, "Zomato", 1L, 22_000L),
            tx(2, today.minusDays(2), "Uber Auto", 2L, 12_000L),
            tx(3, today.minusDays(4), "Metro Card", 2L, 30_000L),
            tx(4, today.minusMonths(1), "Flight", 2L, 500_000L),
        )

        val travel = engine.answer("How much on travel this month?", today, txs, cats)
        assertNotNull(travel)
        assertEquals(42_000L, travel!!.totalPaise)
        assertEquals(2, travel.matchCount)
        assertEquals("₹420 on Travel (this month · 2 entries)", travel.summary)

        val zomato = engine.answer("zomato total", today, txs, cats)
        assertNotNull(zomato)
        assertEquals(22_000L, zomato!!.totalPaise)
        assertEquals(1, zomato.matchCount)

        assertNull(engine.answer("   ", today, txs, cats))
    }
}
