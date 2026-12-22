package com.even.tracker

import com.even.tracker.data.db.SplitEntity
import com.even.tracker.data.db.SplitMode
import com.even.tracker.domain.group.PeopleLearner
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class PeopleLearnerTest {

    private val learner = PeopleLearner()
    private val zone = ZoneId.of("Asia/Kolkata")

    private fun splitAt(hour: Int, memberId: Long, day: Int) = SplitEntity(
        paidByMemberId = 1L,
        groupId = 1L,
        memberId = memberId,
        mode = SplitMode.EQUAL,
        sharePaise = 20_000L,
        occurredAt = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli(),
    )

    @Test
    fun suggestsDinnerBuddiesAround8pm() {
        val history = listOf(
            splitAt(20, 2L, 10), // Rahul at 8pm
            splitAt(20, 3L, 10), // Aman at 8pm
            splitAt(21, 2L, 11), // Rahul at 9pm
            splitAt(20, 3L, 12), // Aman at 8pm
            splitAt(9, 4L, 10),  // Bus friend at 9am (outside 8pm window)
        )
        val suggested = learner.suggestMembersForTime(
            hourOfDay = 20,
            historicalSplits = history,
            excludeMemberIds = setOf(1L),
            zoneId = zone,
        )
        assertEquals(listOf(2L, 3L), suggested)
    }
}
