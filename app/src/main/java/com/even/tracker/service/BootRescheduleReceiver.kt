package com.even.tracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.even.tracker.data.prefs.AppPrefs
import com.even.tracker.worker.DailyCardScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Reschedules the Daily Card AlarmManager trigger after phone reboot,
 * app update, or timezone change so the evening card never silently stops firing.
 */
class BootRescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = AppPrefs(context.applicationContext).preferencesFlow.first()
                if (prefs.onboardingCompleted) {
                    DailyCardScheduler.scheduleDaily(
                        context = context.applicationContext,
                        hour = prefs.dailyCardHour,
                        minute = prefs.dailyCardMinute,
                    )
                }
            } catch (t: Throwable) {
                Log.e("BootRescheduleReceiver", "Failed to reschedule Daily Card", t)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
