package com.even.tracker

import com.even.tracker.domain.group.DebtSimplifier
import com.even.tracker.domain.group.SimplifiedTransfer
import com.even.tracker.domain.group.UpiIntentBuilder
import com.even.tracker.domain.group.UpiLinkResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DebtSimplifierTest {

    @Test
    fun threePersonChain_simplifiesToSingleTransfer() {
        // A owes B ₹400, B owes C ₹400 => net: A=-400, B=0, C=+400
        val nets = mapOf(
            1L to -40_000L, // A
            2L to 0L,       // B
            3L to 40_000L,  // C
        )
        val result = DebtSimplifier.simplify(nets)
        assertEquals(
            listOf(SimplifiedTransfer(fromMemberId = 1L, toMemberId = 3L, amountPaise = 40_000L)),
            result,
        )
    }

    @Test
    fun multiDebtorCreditor_preservesZeroNetSum() {
        val nets = mapOf(
            1L to -50_000L,
            2L to -30_000L,
            3L to 60_000L,
            4L to 20_000L,
        )
        val transfers = DebtSimplifier.simplify(nets)
        assertTrue(transfers.size <= 3)
        assertEquals(80_000L, transfers.sumOf { it.amountPaise })
    }

    @Test
    fun upiIntentBuilder_buildsValidDeepLinkAndHandlesMissingUpi() {
        val ready = UpiIntentBuilder.buildPayUri("rahul@okaxis", "Rahul Sharma", 40_000L, "Goa dinner")
        assertTrue(ready is UpiLinkResult.Ready)
        val uri = (ready as UpiLinkResult.Ready).uriString
        assertTrue(uri.startsWith("upi://pay?pa=rahul@okaxis"))
        assertTrue(uri.contains("am=400.00"))
        assertTrue(uri.contains("cu=INR"))

        val missing = UpiIntentBuilder.buildPayUri(null, "Rahul", 40_000L, "Dinner")
        assertTrue(missing is UpiLinkResult.MissingUpiId)
    }
}
