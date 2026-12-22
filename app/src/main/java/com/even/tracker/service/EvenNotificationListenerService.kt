package com.even.tracker.service

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.domain.parser.ParserRegistry
import com.even.tracker.domain.parser.RawNotificationInput
import com.even.tracker.domain.pipeline.TransactionPipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Strictly payment-app NotificationListenerService for V1 (zero SMS apps, zero chat apps).
 * Drops non-allowlisted packages, group summaries, and redacted content in memory.
 */
class EvenNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val parserRegistry = ParserRegistry()

    private val pipeline by lazy {
        val db = EvenDatabase.getInstance(applicationContext)
        TransactionPipeline(
            rawEventDao = db.rawEventDao(),
            transactionDao = db.transactionDao(),
            accountDao = db.accountDao(),
            categoryDao = db.categoryDao(),
            learnedRuleDao = db.learnedRuleDao(),
            parserRegistry = parserRegistry,
        )
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        recordHeartbeat(applicationContext)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, EvenNotificationListenerService::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        recordHeartbeat(applicationContext)

        val sourcePkg = sbn.packageName ?: return
        if (!parserRegistry.isAllowlisted(sourcePkg)) return

        val notification = sbn.notification ?: return
        // Skip grouped bundle summaries ("2 new messages").
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val body = if (bigText.length > text.length) bigText else text

        // Skip empty or redacted lock-screen notifications.
        if (title.isBlank() && body.isBlank()) return
        if (isRedactedPlaceholder(title, body)) return

        val input = RawNotificationInput(
            sourcePkg = sourcePkg,
            notificationKey = sbn.key ?: "$sourcePkg:${sbn.id}",
            title = title,
            body = body,
            postedAt = sbn.postTime,
        )

        serviceScope.launch {
            pipeline.ingest(input)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun isRedactedPlaceholder(title: String, body: String): Boolean {
        val combined = "$title $body".lowercase()
        return combined.contains("content hidden") || combined.contains("sensitive notification content")
    }

    companion object {
        private const val PREFS_NAME = "even_listener_health"
        private const val KEY_LAST_HEARTBEAT_MS = "last_heartbeat_ms"

        fun recordHeartbeat(context: Context, timestampMs: Long = System.currentTimeMillis()) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putLong(KEY_LAST_HEARTBEAT_MS, timestampMs)
                .apply()
        }

        fun getLastHeartbeat(context: Context): Long =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_HEARTBEAT_MS, 0L)
    }
}
