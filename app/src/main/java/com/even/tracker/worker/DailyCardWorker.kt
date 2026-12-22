package com.even.tracker.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import com.even.tracker.domain.balance.BalanceEngine
import com.even.tracker.service.EvenNotificationListenerService
import com.even.tracker.service.ListenerHealthState
import com.even.tracker.service.NotificationActionReceiver
import com.even.tracker.service.OemBatteryIntents
import com.even.tracker.ui.notifications.DailyCardNotifier
import com.even.tracker.ui.notifications.DailyCardPayload
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

object DailyCardScheduler {

    private const val ALARM_REQUEST_CODE = 2200

    /**
     * Schedules the Daily Card using AlarmManager.setAndAllowWhileIdle (no SCHEDULE_EXACT_ALARM
     * permission required) so the user's chosen time (default 10:00 PM) fires reliably through Doze.
     */
    fun scheduleDaily(context: Context, hour: Int, minute: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAtMillis = nextTriggerMillis(hour, minute)

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = NotificationActionReceiver.ACTION_DAILY_CARD_ALARM
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent,
        )
    }

    internal fun nextTriggerMillis(hour: Int, minute: Int, now: ZonedDateTime = ZonedDateTime.now()): Long {
        var next = now
            .withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }
        return next.toInstant().toEpochMilli()
    }
}

class DailyCardWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val db = EvenDatabase.getInstance(context)
        val balanceEngine = BalanceEngine()

        val nowMs = System.currentTimeMillis()
        val hasAccess = OemBatteryIntents.isNotificationAccessGranted(context)
        val lastHeartbeat = EvenNotificationListenerService.getLastHeartbeat(context)
        val health = OemBatteryIntents.evaluateListenerHealth(hasAccess, lastHeartbeat, nowMs)
        val listenerPaused = health == ListenerHealthState.STALE || health == ListenerHealthState.NOT_GRANTED

        val zone = ZoneId.systemDefault()
        val startOfDay = LocalDate.now(zone).atStartOfDay(zone).toInstant().toEpochMilli()
        val endOfDay = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L

        val todayTxs = db.transactionDao().getBetween(startOfDay, endOfDay)
        val todaySpend = balanceEngine.computeTotalSpendPaise(todayTxs)

        val accounts = db.accountDao().getAll()
        val categories = db.categoryDao().getAll().associateBy { it.id }
        val allRecent = db.transactionDao().getBetween(0L, endOfDay)
        val balances = accounts.map { account ->
            val snapshot = db.balanceSnapshotDao().getLatestForAccount(account.id)
            balanceEngine.computeAccountBalance(account, snapshot, allRecent)
        }
        val summary = balanceEngine.computeUnifiedSummary(balances)

        val topBreakdown = todayTxs
            .filter {
                it.direction == TransactionDirection.DEBIT &&
                    it.status != TransactionStatus.IGNORED &&
                    it.status != TransactionStatus.DELETED
            }
            .groupBy { it.categoryId?.let { id -> categories[id]?.name } ?: "Other" }
            .mapValues { (_, items) -> items.sumOf { it.amountPaise } }
            .entries
            .sortedByDescending { it.value }
            .take(2)
            .joinToString(" · ") { (cat, sum) -> "$cat ${Money(sum).formatInr()}" }

        val pending = allRecent
            .filter { it.status == TransactionStatus.NEEDS_REVIEW }
            .maxByOrNull { it.occurredAt }

        DailyCardNotifier.showDailyCard(
            context = context,
            payload = DailyCardPayload(
                todaySpendPaise = todaySpend,
                netBalancePaise = summary.unifiedNetPaise,
                categoryBreakdown = topBreakdown,
                listenerPaused = listenerPaused,
                pendingTransactionId = pending?.id,
                pendingMerchant = pending?.merchantRaw,
                pendingAmountPaise = pending?.amountPaise,
            ),
        )

        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "daily_card_now"

        fun enqueueNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<DailyCardWorker>()
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }
    }
}
