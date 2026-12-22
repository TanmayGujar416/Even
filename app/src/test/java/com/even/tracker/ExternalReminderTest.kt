package com.even.tracker

import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.NotifyChannel
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.domain.group.DispatchResult
import com.even.tracker.domain.group.ExternalNotifierPort
import com.even.tracker.service.OfflineShareNotifier
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalReminderTest {

    private val notifier = OfflineShareNotifier()
    private val rahul = GroupMemberEntity(
        id = 2L,
        groupId = 1L,
        displayName = "Rahul",
        participantType = ParticipantType.EXTERNAL,
        phone = "+919876543210",
        notifyChannel = NotifyChannel.WHATSAPP,
    )

    @Test
    fun politeReminder_readsStandaloneWithoutPrivateData() {
        val payload = notifier.buildReminder(
            participant = rahul,
            amountPaise = 40_000L,
            groupName = "Goa trip",
            upiPayUri = "upi://pay?pa=me@okicici&am=400.00&cu=INR",
        )
        assertTrue(payload.messageText.contains("Hey Rahul, ₹400 pending for Goa trip."))
        assertTrue(payload.messageText.contains("upi://pay?pa=me@okicici"))
    }

    @Test
    fun cooldown_blocksSpamWithin24Hours() = runTest {
        val now = 1_766_300_000_000L
        val payload = notifier.buildReminder(rahul, 40_000L, "Goa trip")

        assertTrue(notifier.dispatch(payload, null, now) is DispatchResult.ReadyForUserSend)
        assertFalse(notifier.canRemindNow(now - 60_000L, now))
        assertTrue(notifier.dispatch(payload, now - 60_000L, now) is DispatchResult.CooldownActive)
        assertTrue(
            notifier.dispatch(
                payload,
                now - ExternalNotifierPort.DEFAULT_COOLDOWN_MS - 1L,
                now,
            ) is DispatchResult.ReadyForUserSend
        )
    }
}
