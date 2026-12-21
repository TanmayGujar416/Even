package com.even.tracker

import org.junit.Assert.assertEquals
import org.junit.Test

class SanityTest {
    @Test
    fun integerPaiseMath_hasZeroDrift() {
        val chai = 2000L // ₹20.00
        val auto = 4000L // ₹40.00
        assertEquals(6000L, chai + auto)
    }
}
