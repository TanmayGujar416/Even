package com.even.tracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.data.prefs.AppPrefs
import com.even.tracker.ui.notifications.DailyCardNotifier
import com.even.tracker.worker.DailyCardScheduler
import com.even.tracker.worker.DailyCardWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Handles inline Daily Card notification buttons (Food | Split | Ignore | All correct)
 * with zero app opening, plus the daily AlarmManager trigger.
 */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val txId = intent.getLongExtra(EXTRA_TRANSACTION_ID, -1L)
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_DAILY_CARD_ALARM -> {
                        DailyCardWorker.enqueueNow(context)
                        val prefs = AppPrefs(context).preferencesFlow.first()
                        DailyCardScheduler.scheduleDaily(
                            context = context,
                            hour = prefs.dailyCardHour,
                            minute = prefs.dailyCardMinute,
                        )
                    }

                    ACTION_ALL_CORRECT -> {
                        val db = EvenDatabase.getInstance(context)
                        val pending = db.transactionDao().getBetween(
                            fromMillis = 0L,
                            toMillis = System.currentTimeMillis() + 60_000L,
                        ).filter { it.status == TransactionStatus.NEEDS_REVIEW }
                        pending.forEach { tx ->
                            db.transactionDao().updateStatus(tx.id, TransactionStatus.VERIFIED)
                        }
                        DailyCardNotifier.dismiss(context)
                    }

                    ACTION_MARK_FOOD -> {
                        if (txId > 0L) {
                            val db = EvenDatabase.getInstance(context)
                            val foodCat = db.categoryDao().getByName("Food")
                            if (foodCat != null) {
                                db.transactionDao().updateCategory(txId, foodCat.id)
                            }
                            db.transactionDao().updateStatus(txId, TransactionStatus.VERIFIED)
                        }
                        DailyCardNotifier.dismiss(context)
                    }

                    ACTION_MARK_SPLIT -> {
                        if (txId > 0L) {
                            val db = EvenDatabase.getInstance(context)
                            val tx = db.transactionDao().getById(txId)
                            if (tx != null) {
                                db.transactionDao().update(
                                    tx.copy(
                                        note = "Marked to split",
                                        status = TransactionStatus.VERIFIED,
                                    )
                                )
                            }
                        }
                        DailyCardNotifier.dismiss(context)
                    }

                    ACTION_IGNORE -> {
                        if (txId > 0L) {
                            EvenDatabase.getInstance(context)
                                .transactionDao()
                                .updateStatus(txId, TransactionStatus.IGNORED)
                        }
                        DailyCardNotifier.dismiss(context)
                    }
                }
            } catch (t: Throwable) {
                Log.e("NotificationActionRx", "Failed handling action $action", t)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_DAILY_CARD_ALARM = "com.even.tracker.ACTION_DAILY_CARD_ALARM"
        const val ACTION_ALL_CORRECT = "com.even.tracker.ACTION_ALL_CORRECT"
        const val ACTION_MARK_FOOD = "com.even.tracker.ACTION_MARK_FOOD"
        const val ACTION_MARK_SPLIT = "com.even.tracker.ACTION_MARK_SPLIT"
        const val ACTION_IGNORE = "com.even.tracker.ACTION_IGNORE"
        const val EXTRA_TRANSACTION_ID = "extra_transaction_id"
    }
}
