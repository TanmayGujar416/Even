package com.even.tracker

import com.even.tracker.domain.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyTest {

    @Test
    fun additionAndSubtraction_exactIntegerPaise() {
        val dinner = Money.parseOrNull("1,200.50")!!
        val chai = Money.fromRupees(20)
        assertEquals(122_050L, (dinner + chai).paise)
        assertEquals(118_050L, (dinner - chai).paise)
        assertEquals(Money.ZERO, chai - chai)
    }

    @Test
    fun formatInr_omitsZeroDecimalsAndUsesIndianGrouping() {
        assertEquals("₹0", Money.ZERO.formatInr())
        assertEquals("₹40", Money.fromRupees(40).formatInr())
        assertEquals("₹5,432.50", Money(543_250L).formatInr())
        assertEquals("₹12,34,567", Money(123_456_700L).formatInr())
        assertEquals("₹12,34,567.05", Money(123_456_705L).formatInr())
        assertEquals("+₹500", Money.fromRupees(500).formatInr(showPlusSign = true))
        assertEquals("-₹120", Money.fromRupees(-120).formatInr())
        assertEquals("₹40.00", Money.fromRupees(40).formatInr(forceDecimals = true))
    }

    @Test
    fun parseOrNull_handlesCommonIndianFormats() {
        assertEquals(543_200L, Money.parseOrNull("₹5,432")?.paise)
        assertEquals(543_250L, Money.parseOrNull("Rs. 5,432.50")?.paise)
        assertEquals(2_000_00L, Money.parseOrNull("INR 2,000")?.paise)
        assertEquals(10_000_000L, Money.parseOrNull("1,00,000.00")?.paise)
        assertEquals(1_299_50L, Money.parseOrNull("1299.5")?.paise)
        assertNull(Money.parseOrNull(""))
        assertNull(Money.parseOrNull("abc"))
    }

    @Test
    fun comparison_worksCorrectly() {
        assertTrue(Money(500L) > Money(200L))
        assertTrue(Money(-100L).isNegative)
        assertTrue(Money(100L).isPositive)
        assertTrue(Money.ZERO.isZero)
    }
}
