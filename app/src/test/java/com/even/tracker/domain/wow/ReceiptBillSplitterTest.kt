package com.even.tracker.domain.wow

import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiptBillSplitterTest {

    @Test
    fun parsesReceiptLinesAndDistributesTaxExactly() {
        val raw = """
            Paneer Tikka 300
            Garlic Naan 100
            GST 5% 20
            Total 420
        """.trimIndent()

        val parsed = ReceiptBillSplitter.parseReceiptText(raw)
        assertEquals(2, parsed.items.size)
        assertEquals(40_000L, parsed.subtotalPaise)
        assertEquals(2_000L, parsed.taxPaise)
        assertEquals(42_000L, parsed.totalPaise)

        // Rahul had Paneer (300), Aman had Naan (100)
        // Tax ₹20 splits proportionally: Rahul gets ₹15 (315 total), Aman gets ₹5 (105 total)
        val assignments = mapOf(
            parsed.items[0].id to setOf("Rahul"),
            parsed.items[1].id to setOf("Aman"),
        )
        val shares = ReceiptBillSplitter.computeShares(parsed.items, assignments, parsed.taxPaise)
        assertEquals(31_500L, shares["Rahul"])
        assertEquals(10_500L, shares["Aman"])
        assertEquals(42_000L, shares.values.sum())
    }

    @Test
    fun oddPaiseTaxDistributionSumsExactly() {
        val items = listOf(
            ReceiptLineItem(1, "Item A", 10_000L),
            ReceiptLineItem(2, "Item B", 10_000L),
            ReceiptLineItem(3, "Item C", 10_000L),
        )
        val assignments = mapOf(
            1 to setOf("A"),
            2 to setOf("B"),
            3 to setOf("C"),
        )
        val shares = ReceiptBillSplitter.computeShares(items, assignments, taxPaise = 100L)
        assertEquals(30_100L, shares.values.sum())
    }
}
