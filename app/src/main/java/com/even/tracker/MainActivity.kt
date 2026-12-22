package com.even.tracker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.SnapshotOrigin
import com.even.tracker.data.prefs.AppPrefs
import com.even.tracker.ui.group.GroupDetailScreen
import com.even.tracker.ui.group.GroupsScreen
import com.even.tracker.ui.group.GroupsViewModel
import com.even.tracker.ui.home.HomeScreen
import com.even.tracker.ui.home.HomeViewModel
import com.even.tracker.ui.insights.InsightsScreen
import com.even.tracker.ui.insights.InsightsViewModel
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
    private val groupsViewModel: GroupsViewModel by viewModels()
    private val insightsViewModel: InsightsViewModel by viewModels()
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
                    val current = prefs ?: return@Surface

                    var selectedTab by remember { mutableIntStateOf(0) }
                    var selectedGroupId by rememberSaveable { mutableStateOf<Long?>(null) }
                    var showSettings by remember { mutableStateOf(false) }
                    var showBatteryWizard by remember { mutableStateOf(false) }
                    val allGroups by groupsViewModel.groups.collectAsState()
                    val activeGroupCard = selectedGroupId?.let { id -> allGroups.firstOrNull { it.group.id == id } }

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

                        selectedTab == 1 && activeGroupCard != null -> {
                            BackHandler { selectedGroupId = null }
                            GroupDetailScreen(
                                card = activeGroupCard,
                                viewModel = groupsViewModel,
                                onBack = { selectedGroupId = null },
                            )
                        }

                        else -> {
                            BackHandler(enabled = selectedTab != 0) { selectedTab = 0 }
                            Scaffold(
                                containerColor = MaterialTheme.colorScheme.background,
                                bottomBar = {
                                    NavigationBar(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                    ) {
                                        val tabs = listOf(
                                            "Home" to R.drawable.ic_nav_home,
                                            "Groups" to R.drawable.ic_nav_groups,
                                            "Insights" to R.drawable.ic_nav_insights,
                                        )
                                        tabs.forEachIndexed { index, (label, iconRes) ->
                                            NavigationBarItem(
                                                selected = selectedTab == index,
                                                onClick = { selectedTab = index },
                                                icon = {
                                                    Icon(
                                                        painter = painterResource(id = iconRes),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                },
                                                label = { Text(label) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = MaterialTheme.colorScheme.onSecondary,
                                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                                    indicatorColor = MaterialTheme.colorScheme.secondary,
                                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                ),
                                            )
                                        }
                                    }
                                },
                            ) { innerPadding ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(bottom = innerPadding.calculateBottomPadding()),
                                ) {
                                    when (selectedTab) {
                                        0 -> HomeScreen(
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
                                        1 -> GroupsScreen(
                                            viewModel = groupsViewModel,
                                            onOpenGroup = { groupId -> selectedGroupId = groupId },
                                        )
                                        else -> InsightsScreen(viewModel = insightsViewModel)
                                    }
                                }
                            }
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
