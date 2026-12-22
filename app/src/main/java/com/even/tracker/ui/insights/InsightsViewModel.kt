package com.even.tracker.ui.insights

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.even.tracker.data.db.BudgetEntity
import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.GoalEntity
import com.even.tracker.domain.Money
import com.even.tracker.domain.balance.BalanceEngine
import com.even.tracker.domain.smart.BalanceForecast
import com.even.tracker.domain.smart.DetectedSubscription
import com.even.tracker.domain.smart.ForecastEngine
import com.even.tracker.domain.smart.LeakDetector
import com.even.tracker.domain.smart.LeakSummary
import com.even.tracker.domain.smart.SubscriptionDetector
import com.even.tracker.domain.wow.BudgetEvaluator
import com.even.tracker.domain.wow.BudgetStatusUi
import com.even.tracker.domain.wow.TalkingSearchAnswer
import com.even.tracker.domain.wow.TalkingSearchEngine
import com.even.tracker.domain.wow.WeeklyWrappedEngine
import com.even.tracker.domain.wow.WeeklyWrappedSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class InsightsUiState(
    val searchQuery: String = "",
    val searchAnswer: TalkingSearchAnswer? = null,
    val wrapped: WeeklyWrappedSummary = WeeklyWrappedSummary(
        thisWeekSpendPaise = 0L,
        lastWeekSpendPaise = 0L,
        deltaPaise = 0L,
        topCategoryName = null,
        topCategoryPaise = 0L,
        transactionCount = 0,
        headline = "No spends this week yet",
        detail = "Track a few days to unlock your weekly summary.",
    ),
    val budgets: List<BudgetStatusUi> = emptyList(),
    val goals: List<GoalEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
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
    private val wrappedEngine = WeeklyWrappedEngine()
    private val budgetEvaluator = BudgetEvaluator()
    private val searchEngine = TalkingSearchEngine()

    private val _searchQuery = MutableStateFlow("")

    private val coreFlow = combine(
        db.accountDao().observeAll(),
        db.transactionDao().observeActive(),
        db.learnedRuleDao().observeAll(),
    ) { accounts, txs, rules -> Triple(accounts, txs, rules) }

    private val wowFlow = combine(
        db.categoryDao().observeAll(),
        db.wowDao().observeBudgets(),
        db.wowDao().observeGoals(),
    ) { categories, budgets, goals -> Triple(categories, budgets, goals) }

    val uiState: StateFlow<InsightsUiState> = combine(
        coreFlow,
        wowFlow,
        _searchQuery,
    ) { (accounts, txs, rules), (categories, budgets, goals), query ->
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
        val wrapped = wrappedEngine.compute(today, txs, categories)
        val budgetStatuses = budgetEvaluator.evaluate(today, budgets, categories, txs)
        val answer = searchEngine.answer(query, today, txs, categories)

        InsightsUiState(
            searchQuery = query,
            searchAnswer = answer,
            wrapped = wrapped,
            budgets = budgetStatuses,
            goals = goals,
            categories = categories.filter { !it.name.equals("Income", ignoreCase = true) && !it.name.equals("Transfer", ignoreCase = true) },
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

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun saveBudget(categoryId: Long, limitText: String) {
        val money = Money.parseOrNull(limitText) ?: return
        if (!money.isPositive) return
        viewModelScope.launch(Dispatchers.IO) {
            db.wowDao().upsertBudget(
                BudgetEntity(
                    categoryId = categoryId,
                    monthlyLimitPaise = money.paise,
                    warnAtPercent = 80,
                )
            )
        }
    }

    fun deleteBudget(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.wowDao().deleteBudget(id)
        }
    }

    fun addGoal(name: String, targetText: String) {
        val cleanName = name.trim().ifEmpty { return }
        val money = Money.parseOrNull(targetText) ?: return
        if (!money.isPositive) return
        viewModelScope.launch(Dispatchers.IO) {
            db.wowDao().insertGoal(
                GoalEntity(name = cleanName, targetPaise = money.paise)
            )
        }
    }

    fun contributeToGoal(goal: GoalEntity, amountText: String) {
        val money = Money.parseOrNull(amountText) ?: return
        if (!money.isPositive) return
        viewModelScope.launch(Dispatchers.IO) {
            db.wowDao().updateGoal(goal.copy(savedPaise = goal.savedPaise + money.paise))
        }
    }

    fun deleteGoal(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.wowDao().deleteGoal(id)
        }
    }
}
