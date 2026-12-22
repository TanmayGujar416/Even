package com.even.tracker.ui.insights

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.domain.balance.BalanceEngine
import com.even.tracker.domain.smart.BalanceForecast
import com.even.tracker.domain.smart.DetectedSubscription
import com.even.tracker.domain.smart.ForecastEngine
import com.even.tracker.domain.smart.LeakDetector
import com.even.tracker.domain.smart.LeakSummary
import com.even.tracker.domain.smart.SubscriptionDetector
import com.even.tracker.domain.smart.TomorrowPrediction
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

data class InsightsUiState(
    val forecastMessage: String = "Learning your pace",
    val tomorrowMessage: String = "Learning your daily pace",
    val subscriptions: List<DetectedSubscription> = emptyList(),
    val leaks: LeakSummary = LeakSummary(0L, 0, 10_000L, emptyList()),
    val learnedRuleCount: Int = 0,
)

class InsightsViewModel(application: Application) : AndroidViewModel(application) {

    private val db = EvenDatabase.getInstance(application)
    private val balanceEngine = BalanceEngine()
    private val subDetector = SubscriptionDetector()
    private val leakDetector = LeakDetector()
    private val forecastEngine = ForecastEngine()

    val uiState: StateFlow<InsightsUiState> = combine(
        db.accountDao().observeAll(),
        db.transactionDao().observeActive(),
        db.learnedRuleDao().observeAll(),
    ) { accounts, txs, rules ->
        val balances = accounts.map { acc ->
            val snapshot = db.balanceSnapshotDao().getLatestForAccount(acc.id)
            balanceEngine.computeAccountBalance(acc, snapshot, txs)
        }
        val summary = balanceEngine.computeUnifiedSummary(balances)
        val subs = subDetector.detect(txs)
        val leaks = leakDetector.analyze(txs)
        val today = LocalDate.now()

        val forecast = forecastEngine.forecastBalance(today, summary.spendableTotalPaise, txs)
        val forecastMsg = when (forecast) {
            BalanceForecast.LearningPace -> "Learning your pace — check back after 7 days of spends"
            is BalanceForecast.RunsOutOn -> forecast.message
            is BalanceForecast.HealthyRunway -> forecast.message
        }
        val tomorrow = forecastEngine.predictTomorrow(today, txs, subs)

        InsightsUiState(
            forecastMessage = forecastMsg,
            tomorrowMessage = tomorrow.summaryMessage,
            subscriptions = subs,
            leaks = leaks,
            learnedRuleCount = rules.size,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = InsightsUiState(),
    )
}
