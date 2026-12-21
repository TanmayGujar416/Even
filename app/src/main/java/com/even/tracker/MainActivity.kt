package com.even.tracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.data.prefs.AppPrefs
import com.even.tracker.data.prefs.EvenPreferences
import com.even.tracker.ui.home.HomeScreen
import com.even.tracker.ui.home.HomeViewModel
import com.even.tracker.ui.onboarding.OnboardingScreen
import com.even.tracker.ui.theme.EvenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()
    private lateinit var appPrefs: AppPrefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appPrefs = AppPrefs(applicationContext)
        enableEdgeToEdge()

        setContent {
            val prefs by appPrefs.preferencesFlow.collectAsState(initial = null)
            val scope = rememberCoroutineScope()

            EvenTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    val current = prefs
                    if (current == null) {
                        // Wait briefly for local DataStore emission without flashing the wrong screen.
                        return@Surface
                    }

                    if (!current.onboardingCompleted) {
                        OnboardingScreen(
                            onComplete = { hour, minute, primaryPaise, cashPaise ->
                                scope.launch(Dispatchers.IO) {
                                    saveOpeningBalances(primaryPaise, cashPaise)
                                    appPrefs.completeOnboarding(hour, minute)
                                }
                            },
                        )
                    } else {
                        HomeScreen(viewModel = homeViewModel)
                    }
                }
            }
        }
    }

    private suspend fun saveOpeningBalances(primaryPaise: Long?, cashPaise: Long?) {
        if (primaryPaise == null && cashPaise == null) return
        val db = EvenDatabase.getInstance(applicationContext)
        val accountDao = db.accountDao()
        val snapshotDao = db.balanceSnapshotDao()
        val now = System.currentTimeMillis()

        primaryPaise?.let { paise ->
            val primary = accountDao.getDefault() ?: accountDao.getFirstByType(AccountType.BANK)
            if (primary != null) {
                accountDao.update(primary.copy(openingBalancePaise = paise, cachedBalancePaise = paise))
                snapshotDao.insert(
                    BalanceSnapshotEntity(
                        accountId = primary.id,
                        balancePaise = paise,
                        origin = SnapshotOrigin.OPENING,
                        capturedAt = now,
                    )
                )
            }
        }

        cashPaise?.let { paise ->
            val cash = accountDao.getFirstByType(AccountType.CASH)
            if (cash != null) {
                accountDao.update(cash.copy(openingBalancePaise = paise, cachedBalancePaise = paise))
                snapshotDao.insert(
                    BalanceSnapshotEntity(
                        accountId = cash.id,
                        balancePaise = paise,
                        origin = SnapshotOrigin.OPENING,
                        capturedAt = now,
                    )
                )
            }
        }
    }
}
