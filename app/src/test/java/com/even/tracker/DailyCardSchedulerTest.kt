package com.even.tracker

import com.even.tracker.worker.DailyCardScheduler
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyCardSchedulerTest {

    private val zone = ZoneId.of("Asia/Kolkata")

    @Test
    fun beforeTargetTime_schedulesToday() {
        val now = ZonedDateTime.of(2026, 12, 22, 18, 30, 0, 0, zone)
        val triggerMs = DailyCardScheduler.nextTriggerMillis(22, 0, now)
        val trigger = ZonedDateTime.ofInstant(Instant.ofEpochMilli(triggerMs), zone)
        assertEquals(22, trigger.dayOfMonth)
        assertEquals(22, trigger.hour)
        assertEquals(0, trigger.minute)
    }

    @Test
    fun atOrAfterTargetTime_schedulesTomorrow() {
        val now = ZonedDateTime.of(2026, 12, 22, 22, 0, 0, 0, zone)
        val triggerMs = DailyCardScheduler.nextTriggerMillis(22, 0, now)
        val trigger = ZonedDateTime.ofInstant(Instant.ofEpochMilli(triggerMs), zone)
        assertEquals(23, trigger.dayOfMonth)
        assertEquals(22, trigger.hour)
        assertEquals(0, trigger.minute)
    }

    @Test
    fun outOfRangeValues_areClampedSafely() {
        val now = ZonedDateTime.of(2026, 12, 22, 10, 0, 0, 0, zone)
        val triggerMs = DailyCardScheduler.nextTriggerMillis(25, 75, now)
        val trigger = ZonedDateTime.ofInstant(Instant.ofEpochMilli(triggerMs), zone)
        assertEquals(23, trigger.hour)
        assertEquals(59, trigger.minute)
    }
}
