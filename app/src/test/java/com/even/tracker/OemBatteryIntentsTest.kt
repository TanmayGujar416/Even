package com.even.tracker

import com.even.tracker.service.ListenerHealthState
import com.even.tracker.service.OemBatteryIntents
import com.even.tracker.service.OemBrand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OemBatteryIntentsTest {

    @Test
    fun detectBrand_mapsKnownIndianPhoneManufacturers() {
        assertEquals(OemBrand.XIAOMI, OemBatteryIntents.detectBrand("Xiaomi"))
        assertEquals(OemBrand.XIAOMI, OemBatteryIntents.detectBrand("POCO"))
        assertEquals(OemBrand.OPPO_REALME, OemBatteryIntents.detectBrand("realme"))
        assertEquals(OemBrand.VIVO, OemBatteryIntents.detectBrand("iQOO"))
        assertEquals(OemBrand.ONEPLUS, OemBatteryIntents.detectBrand("OnePlus"))
        assertEquals(OemBrand.SAMSUNG, OemBatteryIntents.detectBrand("samsung"))
        assertEquals(OemBrand.PIXEL_STOCK, OemBatteryIntents.detectBrand("Google"))
    }

    @Test
    fun guideFor_alwaysProvidesNonEmptySteps() {
        OemBrand.entries.forEach { brand ->
            val guide = OemBatteryIntents.guideFor(brand)
            assertTrue("Expected steps for $brand", guide.steps.isNotEmpty())
        }
    }

    @Test
    fun evaluateListenerHealth_detectsAllStatesAccurately() {
        val now = 1_766_300_000_000L
        assertEquals(
            ListenerHealthState.NOT_GRANTED,
            OemBatteryIntents.evaluateListenerHealth(false, now, now),
        )
        assertEquals(
            ListenerHealthState.NEVER_CONNECTED,
            OemBatteryIntents.evaluateListenerHealth(true, 0L, now),
        )
        assertEquals(
            ListenerHealthState.HEALTHY,
            OemBatteryIntents.evaluateListenerHealth(true, now - 60_000L, now),
        )
        assertEquals(
            ListenerHealthState.STALE,
            OemBatteryIntents.evaluateListenerHealth(
                true,
                now - OemBatteryIntents.STALE_HEARTBEAT_THRESHOLD_MS - 1L,
                now,
            ),
        )
    }
}
