package com.even.tracker.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val Context.evenDataStore: DataStore<Preferences> by preferencesDataStore(name = "even_prefs")

data class EvenPreferences(
    val onboardingCompleted: Boolean = false,
    val dailyCardHour: Int = AppPrefs.DEFAULT_DAILY_CARD_HOUR,
    val dailyCardMinute: Int = AppPrefs.DEFAULT_DAILY_CARD_MINUTE,
)

class AppPrefs(private val context: Context) {

    val preferencesFlow: Flow<EvenPreferences> = context.evenDataStore.data.map { prefs ->
        EvenPreferences(
            onboardingCompleted = prefs[KEY_ONBOARDING_DONE] ?: false,
            dailyCardHour = prefs[KEY_DAILY_CARD_HOUR] ?: DEFAULT_DAILY_CARD_HOUR,
            dailyCardMinute = prefs[KEY_DAILY_CARD_MINUTE] ?: DEFAULT_DAILY_CARD_MINUTE,
        )
    }

    suspend fun setDailyCardTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        context.evenDataStore.edit { prefs ->
            prefs[KEY_DAILY_CARD_HOUR] = safeHour
            prefs[KEY_DAILY_CARD_MINUTE] = safeMinute
        }
    }

    suspend fun completeOnboarding(dailyCardHour: Int, dailyCardMinute: Int) {
        context.evenDataStore.edit { prefs ->
            prefs[KEY_DAILY_CARD_HOUR] = dailyCardHour.coerceIn(0, 23)
            prefs[KEY_DAILY_CARD_MINUTE] = dailyCardMinute.coerceIn(0, 59)
            prefs[KEY_ONBOARDING_DONE] = true
        }
    }

    companion object {
        const val DEFAULT_DAILY_CARD_HOUR = 22 // 10:00 PM
        const val DEFAULT_DAILY_CARD_MINUTE = 0

        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        private val KEY_DAILY_CARD_HOUR = intPreferencesKey("daily_card_hour")
        private val KEY_DAILY_CARD_MINUTE = intPreferencesKey("daily_card_minute")

        private val timeFormat = DateTimeFormatter.ofPattern("h:mm a")

        fun formatTime(hour: Int, minute: Int): String =
            LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)).format(timeFormat)
    }
}
