package com.even.tracker.domain.group

import com.even.tracker.data.db.SplitEntity
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

/**
 * Learns who the user usually splits with at similar times of day.
 * Example: 8pm dinner -> suggests Rahul & Aman with 1 tap.
 */
class PeopleLearner {

    fun suggestMembersForTime(
        hourOfDay: Int,
        historicalSplits: List<SplitEntity>,
        excludeMemberIds: Set<Long> = emptySet(),
        maxSuggestions: Int = 4,
        hourWindow: Int = 2,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<Long> {
        val nearby = historicalSplits.filter { split ->
            if (split.memberId in excludeMemberIds) return@filter false
            val splitHour = Instant.ofEpochMilli(split.occurredAt).atZone(zoneId).hour
            val diff = abs(splitHour - hourOfDay)
            val circularDiff = minOf(diff, 24 - diff)
            circularDiff <= hourWindow
        }

        val pool = nearby.ifEmpty {
            historicalSplits.filterNot { it.memberId in excludeMemberIds }
        }

        return pool
            .groupingBy { it.memberId }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(maxSuggestions)
            .map { it.key }
    }
}
