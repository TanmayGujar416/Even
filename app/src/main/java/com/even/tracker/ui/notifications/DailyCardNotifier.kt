package com.even.tracker.ui.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.even.tracker.MainActivity
import com.even.tracker.domain.Money
import com.even.tracker.service.NotificationActionReceiver

data class DailyCardPayload(
    val todaySpendPaise: Long,
    val netBalancePaise: Long,
    val categoryBreakdown: String,
    val listenerPaused: Boolean,
    val pendingTransactionId: Long? = null,
    val pendingMerchant: String? = null,
    val pendingAmountPaise: Long? = null,
)

object DailyCardNotifier {

    const val CHANNEL_ID = "daily_card"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Daily Card",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "One calm daily spend summary and quick 1-tap review."
        }
        manager.createNotificationChannel(channel)
    }

    fun showDailyCard(context: Context, payload: DailyCardPayload) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel(context)

        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_DAILY_REVIEW, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentIntent(openAppIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        when {
            payload.listenerPaused -> {
                builder
                    .setContentTitle("Auto-capture paused")
                    .setContentText("Tap to check battery settings so spends stay tracked.")
            }

            payload.pendingTransactionId != null && payload.pendingAmountPaise != null -> {
                val txId = payload.pendingTransactionId
                val merchant = payload.pendingMerchant ?: "Unknown"
                val amount = Money(payload.pendingAmountPaise).formatInr()
                builder
                    .setContentTitle("$amount to $merchant")
                    .setContentText("Today ${Money(payload.todaySpendPaise).formatInr()} · Balance ${Money(payload.netBalancePaise).formatInr()}")
                    .addAction(0, "Food", actionPendingIntent(context, NotificationActionReceiver.ACTION_MARK_FOOD, txId, 11))
                    .addAction(0, "Split", actionPendingIntent(context, NotificationActionReceiver.ACTION_MARK_SPLIT, txId, 12))
                    .addAction(0, "Ignore", actionPendingIntent(context, NotificationActionReceiver.ACTION_IGNORE, txId, 13))
            }

            else -> {
                val title = if (payload.todaySpendPaise == 0L) {
                    "No spends today"
                } else {
                    "Today: ${Money(payload.todaySpendPaise).formatInr()} spent"
                }
                val bodyParts = buildList {
                    if (payload.categoryBreakdown.isNotBlank()) add(payload.categoryBreakdown)
                    add("Balance ${Money(payload.netBalancePaise).formatInr()}")
                }
                builder
                    .setContentTitle(title)
                    .setContentText(bodyParts.joinToString(" · "))
                    .addAction(0, "All correct", actionPendingIntent(context, NotificationActionReceiver.ACTION_ALL_CORRECT, -1L, 14))
                    .addAction(0, "Review", openAppIntent)
            }
        }

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
    }

    fun dismiss(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    private fun actionPendingIntent(
        context: Context,
        action: String,
        transactionId: Long,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).apply {
            this.action = action
            putExtra(NotificationActionReceiver.EXTRA_TRANSACTION_ID, transactionId)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    const val EXTRA_OPEN_DAILY_REVIEW = "extra_open_daily_review"
}
