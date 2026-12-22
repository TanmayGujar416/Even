package com.even.tracker.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.NotifyChannel
import com.even.tracker.domain.Money
import com.even.tracker.domain.group.DispatchResult
import com.even.tracker.domain.group.ExternalNotifierPort
import com.even.tracker.domain.group.ReminderPayload

/**
 * Default offline-first [ExternalNotifierPort].
 * Uses outbound Android intents ONLY (`ACTION_SEND` / `ACTION_SENDTO smsto:`) —
 * zero `SEND_SMS` or `READ_SMS` permissions required.
 */
class OfflineShareNotifier : ExternalNotifierPort {

    override fun buildReminder(
        participant: GroupMemberEntity,
        amountPaise: Long,
        groupName: String,
        upiPayUri: String?,
        snapshotUrl: String?,
    ): ReminderPayload {
        val amountFormatted = Money(amountPaise).formatInr()
        val message = buildString {
            append("Hey ${participant.displayName}, $amountFormatted pending for $groupName.")
            if (!upiPayUri.isNullOrBlank()) {
                append(" You can pay via UPI: $upiPayUri")
            }
            if (!snapshotUrl.isNullOrBlank()) {
                append("\nSummary: $snapshotUrl")
            }
        }
        return ReminderPayload(
            participantId = participant.id,
            recipientName = participant.displayName,
            channel = participant.notifyChannel,
            messageText = message,
            phone = participant.phone,
            upiPayUri = upiPayUri,
            snapshotUrl = snapshotUrl,
        )
    }

    override suspend fun dispatch(
        payload: ReminderPayload,
        lastRemindedAt: Long?,
        nowMs: Long,
    ): DispatchResult {
        if (!canRemindNow(lastRemindedAt, nowMs)) {
            val remaining = (lastRemindedAt!! + ExternalNotifierPort.DEFAULT_COOLDOWN_MS) - nowMs
            return DispatchResult.CooldownActive(remaining.coerceAtLeast(0L))
        }
        return DispatchResult.ReadyForUserSend(payload)
    }

    /**
     * Builds the outbound Android intent; falls back seamlessly to the generic Share Sheet
     * if WhatsApp is not installed.
     */
    fun createLaunchIntent(context: Context, payload: ReminderPayload): Intent {
        if (payload.channel == NotifyChannel.SMS_LINK && !payload.phone.isNullOrBlank()) {
            return Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${payload.phone}")).apply {
                putExtra("sms_body", payload.messageText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        if (payload.channel == NotifyChannel.WHATSAPP) {
            val waIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, payload.messageText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (waIntent.resolveActivity(context.packageManager) != null) {
                return waIntent
            }
        }

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, payload.messageText)
        }
        return Intent.createChooser(shareIntent, "Send reminder").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
