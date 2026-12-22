package com.even.tracker.domain.group

import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.NotifyChannel

data class ReminderPayload(
    val participantId: Long,
    val recipientName: String,
    val channel: NotifyChannel,
    val messageText: String,
    val phone: String? = null,
    val upiPayUri: String? = null,
    val snapshotUrl: String? = null,
)

sealed class DispatchResult {
    data class ReadyForUserSend(val payload: ReminderPayload) : DispatchResult()
    data class CooldownActive(val retryAfterMs: Long) : DispatchResult()
    data class SentAutomatically(val channel: NotifyChannel) : DispatchResult()
}

/**
 * Clean port for notifying External Participants (friends without Even installed).
 *
 * - Tier 1 (Phase 4 default — offline-first): [OfflineShareNotifier] opens WhatsApp / SMS
 *   (`ACTION_SENDTO smsto:`) / Share Sheet with a polite prefilled message (ZERO SMS permissions).
 * - Tier 2 (optional future relay adapter): plugs in Web Push (PWA) / Email / WhatsApp API
 *   without changing group domain or UI code.
 */
interface ExternalNotifierPort {
    fun buildReminder(
        participant: GroupMemberEntity,
        amountPaise: Long,
        groupName: String,
        upiPayUri: String? = null,
        snapshotUrl: String? = null,
    ): ReminderPayload

    fun canRemindNow(
        lastRemindedAt: Long?,
        nowMs: Long,
        cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    ): Boolean = lastRemindedAt == null || (nowMs - lastRemindedAt) >= cooldownMs

    suspend fun dispatch(payload: ReminderPayload, lastRemindedAt: Long?, nowMs: Long): DispatchResult

    companion object {
        const val DEFAULT_COOLDOWN_MS = 24 * 60 * 60_000L // Max 1 gentle reminder per day
    }
}
