package com.even.tracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.data.prefs.AppPrefs
import com.even.tracker.ui.home.HomeScreen
import com.even.tracker.ui.home.HomeViewModel
import com.even.tracker.ui.notifications.DailyCardNotifier
import com.even.tracker.ui.onboarding.BatteryWizardScreen
import com.even.tracker.ui.onboarding.OnboardingScreen
import com.even.tracker.ui.review.DailyReviewViewModel
import com.even.tracker.ui.settings.SettingsScreen
import com.even.tracker.ui.theme.EvenTheme
import com.even.tracker.worker.DailyCardScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val homeViewModel: HomeViewModel by viewModels()
    private val dailyReviewViewModel: DailyReviewViewModel by viewModels()
    private lateinit var appPrefs: AppPrefs
    private var openReviewRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        appPrefs = AppPrefs(applicationContext)
        if (intent?.getBooleanExtra(DailyCardNotifier.EXTRA_OPEN_DAILY_REVIEW, false) == true) {
            openReviewRequested = true
            intent.removeExtra(DailyCardNotifier.EXTRA_OPEN_DAILY_REVIEW)
        }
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

                    var showSettings by remember { mutableStateOf(false) }
                    var showBatteryWizard by remember { mutableStateOf(false) }

                    when {
                        !current.onboardingCompleted -> {
                            OnboardingScreen(
                                onComplete = { hour, minute, primaryPaise, cashPaise ->
                                    DailyCardScheduler.scheduleDaily(applicationContext, hour, minute)
                                    scope.launch(Dispatchers.IO) {
                                        saveOpeningBalances(primaryPaise, cashPaise)
                                        appPrefs.completeOnboarding(hour, minute)
                                    }
                                },
                            )
                        }

                        showBatteryWizard -> {
                            BackHandler { showBatteryWizard = false }
                            BatteryWizardScreen(
                                onContinue = { showBatteryWizard = false },
                            )
                        }

                        showSettings -> {
                            BackHandler { showSettings = false }
                            SettingsScreen(
                                dailyCardHour = current.dailyCardHour,
                                dailyCardMinute = current.dailyCardMinute,
                                onDailyCardTimeChange = { hour, minute ->
                                    DailyCardScheduler.scheduleDaily(applicationContext, hour, minute)
                                    scope.launch(Dispatchers.IO) {
                                        appPrefs.setDailyCardTime(hour, minute)
                                    }
                                },
                                onOpenBatteryWizard = { showBatteryWizard = true },
                                onBack = { showSettings = false },
                            )
                        }

                        else -> {
                            HomeScreen(
                                viewModel = homeViewModel,
                                onOpenSettings = { showSettings = true },
                                openDailyReviewInitially = openReviewRequested,
                                onDailyReviewConsumed = { openReviewRequested = false },
                                onConfirmBalanceRight = { accountId, paise ->
                                    dailyReviewViewModel.confirmBalanceRight(accountId, paise)
                                },
                                onFixBalance = { accountId, calcPaise, actualPaise ->
                                    dailyReviewViewModel.fixBalance(accountId, calcPaise, actualPaise)
                                },
                                onVerifyAllPending = {
                                    dailyReviewViewModel.verifyAllPending()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(DailyCardNotifier.EXTRA_OPEN_DAILY_REVIEW, false)) {
            openReviewRequested = true
            intent.removeExtra(DailyCardNotifier.EXTRA_OPEN_DAILY_REVIEW)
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
