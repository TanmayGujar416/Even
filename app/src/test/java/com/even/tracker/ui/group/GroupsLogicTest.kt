package com.even.tracker.ui.group

import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.data.db.SplitEntity
import com.even.tracker.data.db.SplitMode
import com.even.tracker.data.db.SplitStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupsLogicTest {

    @Test
    fun parseFriendNamesHandlesCommasNewlinesDuplicatesAndYou() {
        val raw = " Rahul , Aman, rahul\nPriya,, you ,  "
        val parsed = GroupsLogic.parseFriendNames(raw)
        assertEquals(listOf("Rahul", "Aman", "Priya"), parsed)
    }

    @Test
    fun groupExpensesSeparatesSameTimestampDifferentLabelsAndExcludesRemovedShares() {
        val members = mapOf(
            1L to GroupMemberEntity(id = 1L, groupId = 1L, displayName = "You", participantType = ParticipantType.SELF),
            2L to GroupMemberEntity(id = 2L, groupId = 1L, displayName = "Rahul"),
            3L to GroupMemberEntity(id = 3L, groupId = 1L, displayName = "Aman"),
        )
        val splits = listOf(
            SplitEntity(id = 1, paidByMemberId = 1L, groupId = 1L, memberId = 1L, mode = SplitMode.EQUAL, sharePaise = 10_000L, status = SplitStatus.OWED, label = "Dinner", occurredAt = 1000L),
            SplitEntity(id = 2, paidByMemberId = 1L, groupId = 1L, memberId = 2L, mode = SplitMode.EQUAL, sharePaise = 10_000L, status = SplitStatus.OWED, label = "Dinner", occurredAt = 1000L),
            SplitEntity(id = 3, paidByMemberId = 1L, groupId = 1L, memberId = 3L, mode = SplitMode.EQUAL, sharePaise = 10_000L, status = SplitStatus.EXCLUDED, label = "Dinner", occurredAt = 1000L),
            SplitEntity(id = 4, paidByMemberId = 1L, groupId = 1L, memberId = 2L, mode = SplitMode.EQUAL, sharePaise = 5_000L, status = SplitStatus.OWED, label = "Auto", occurredAt = 1000L),
        )

        val expenses = GroupsLogic.groupExpenses(splits, members)
        assertEquals(2, expenses.size)
        val dinner = expenses.first { it.label == "Dinner" }
        assertEquals(20_000L, dinner.totalPaise) // EXCLUDED share omitted
        assertEquals(3, dinner.splits.size)
        val auto = expenses.first { it.label == "Auto" }
        assertEquals(5_000L, auto.totalPaise)
    }
}
