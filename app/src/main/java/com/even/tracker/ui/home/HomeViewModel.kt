package com.even.tracker.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.even.tracker.data.db.AccountEntity
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.BalanceSnapshotEntity
import com.even.tracker.data.db.CategoryEntity
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import com.even.tracker.domain.balance.AccountBalanceResult
import com.even.tracker.domain.balance.BalanceEngine
import com.even.tracker.domain.balance.UnifiedBalanceSummary
import com.even.tracker.domain.group.SplitCalculator
import com.even.tracker.domain.parser.ParserRegistry
import com.even.tracker.domain.smart.Categorizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class LedgerItemUi(
    val transaction: TransactionEntity,
    val accountName: String,
    val categoryName: String,
    val timeLabel: String,
    val dateGroupLabel: String,
)

data class DayGroupUi(
    val label: String,
    val totalSpendPaise: Long,
    val items: List<LedgerItemUi>,
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val selectedAccountId: Long? = null, // null = All
    val summary: UnifiedBalanceSummary = UnifiedBalanceSummary(
        accounts = emptyList(),
        spendableTotalPaise = 0L,
        creditCardLiabilityPaise = 0L,
        toReceivePaise = 0L,
        toPayPaise = 0L,
    ),
    val todaySpendPaise: Long = 0L,
    val needsReviewCount: Int = 0,
    val dayGroups: List<DayGroupUi> = emptyList(),
    val lastDeletedTx: Pair<Long, TransactionStatus>? = null,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val db = EvenDatabase.getInstance(application)
    private val accountDao = db.accountDao()
    private val categoryDao = db.categoryDao()
    private val transactionDao = db.transactionDao()
    private val snapshotDao = db.balanceSnapshotDao()
    private val learnedRuleDao = db.learnedRuleDao()
    private val groupDao = db.groupDao()
    private val balanceEngine = BalanceEngine()
    private val categorizer = Categorizer()

    private val selectedAccountId = MutableStateFlow<Long?>(null)
    private val lastDeletedTx = MutableStateFlow<Pair<Long, TransactionStatus>?>(null)

    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM")

    private val groupSignalFlow = combine(
        groupDao.observeGroups(),
        groupDao.observeAllSplitsCount(),
        groupDao.observeAllSettlementsCount(),
    ) { groups, _, _ -> groups }

    val uiState: StateFlow<HomeUiState> = combine(
        accountDao.observeAll(),
        categoryDao.observeAll(),
        transactionDao.observeActive(),
        groupSignalFlow,
        selectedAccountId,
        lastDeletedTx,
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val accounts = values[0] as List<AccountEntity>
        @Suppress("UNCHECKED_CAST")
        val categories = values[1] as List<CategoryEntity>
        @Suppress("UNCHECKED_CAST")
        val transactions = values[2] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val groups = values[3] as List<com.even.tracker.data.db.GroupEntity>
        val selectedId = values[4] as Long?
        @Suppress("UNCHECKED_CAST")
        val lastDeleted = values[5] as Pair<Long, TransactionStatus>?

        val categoryMap = categories.associateBy { it.id }
        val accountMap = accounts.associateBy { it.id }

        val accountBalances = accounts.map { account ->
            val snapshot: BalanceSnapshotEntity? = snapshotDao.getLatestForAccount(account.id)
            balanceEngine.computeAccountBalance(account, snapshot, transactions)
        }

        // Compute live group receivables/payables for SELF across all groups.
        var toReceivePaise = 0L
        var toPayPaise = 0L
        for (group in groups) {
            val members = groupDao.getMembers(group.id)
            val selfMember = members.firstOrNull { it.participantType == ParticipantType.SELF } ?: continue
            val splits = groupDao.getSplits(group.id)
            val settlements = groupDao.getSettlements(group.id)
            val nets = SplitCalculator.computeMemberNetBalances(splits, settlements)
            val selfNet = nets[selfMember.id] ?: 0L
            if (selfNet > 0L) toReceivePaise += selfNet
            if (selfNet < 0L) toPayPaise += -selfNet
        }

        val summary = balanceEngine.computeUnifiedSummary(
            accountBalances = accountBalances,
            toReceivePaise = toReceivePaise,
            toPayPaise = toPayPaise,
        )

        val visibleTxs = transactions.filter { tx ->
            selectedId == null || tx.accountId == selectedId
        }

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val yesterday = today.minusDays(1)

        val todayTxs = visibleTxs.filter { tx ->
            Instant.ofEpochMilli(tx.occurredAt).atZone(zone).toLocalDate() == today
        }
        val todaySpend = balanceEngine.computeTotalSpendPaise(todayTxs)
        val needsReviewCount = transactions.count { it.status == TransactionStatus.NEEDS_REVIEW }

        val dayGroups = visibleTxs
            .groupBy { tx -> Instant.ofEpochMilli(tx.occurredAt).atZone(zone).toLocalDate() }
            .entries
            .sortedByDescending { it.key }
            .map { (date, dayTxs) ->
                val label = when (date) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    else -> date.format(dateFormatter)
                }
                val uiItems = dayTxs.map { tx ->
                    val zoned = Instant.ofEpochMilli(tx.occurredAt).atZone(zone)
                    LedgerItemUi(
                        transaction = tx,
                        accountName = accountMap[tx.accountId]?.name ?: "Primary",
                        categoryName = tx.categoryId?.let { categoryMap[it]?.name }
                            ?: if (tx.direction == TransactionDirection.ADJUSTMENT) "Adjustment" else "Uncategorized",
                        timeLabel = zoned.format(timeFormatter),
                        dateGroupLabel = label,
                    )
                }
                DayGroupUi(
                    label = label,
                    totalSpendPaise = balanceEngine.computeTotalSpendPaise(dayTxs),
                    items = uiItems,
                )
            }

        HomeUiState(
            isLoading = false,
            accounts = accounts,
            categories = categories,
            selectedAccountId = selectedId,
            summary = summary,
            todaySpendPaise = todaySpend,
            needsReviewCount = needsReviewCount,
            dayGroups = dayGroups,
            lastDeletedTx = lastDeleted,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = HomeUiState(),
    )

    fun selectAccount(accountId: Long?) {
        selectedAccountId.value = accountId
    }

    fun updateCategory(transactionId: Long, categoryId: Long) {
        viewModelScope.launch {
            transactionDao.updateCategory(transactionId, categoryId)
            val tx = transactionDao.getById(transactionId) ?: return@launch
            if (tx.status == TransactionStatus.NEEDS_REVIEW) {
                transactionDao.updateStatus(transactionId, TransactionStatus.VERIFIED)
            }
            // Merchant Learning: remember this correction for future captures.
            if (tx.merchantNorm.isNotBlank() && tx.merchantNorm != "unknown") {
                val existing = learnedRuleDao.findByMerchant(tx.merchantNorm)
                val updated = categorizer.buildLearnedRule(
                    existing = existing,
                    merchantNorm = tx.merchantNorm,
                    newCategoryId = categoryId,
                    nowMillis = System.currentTimeMillis(),
                )
                learnedRuleDao.upsert(updated)
            }
        }
    }

    fun markNotMine(transactionId: Long) {
        viewModelScope.launch {
            val tx = transactionDao.getById(transactionId) ?: return@launch
            lastDeletedTx.value = tx.id to tx.status
            transactionDao.updateStatus(transactionId, TransactionStatus.IGNORED)
        }
    }

    fun deleteTransaction(transactionId: Long) {
        viewModelScope.launch {
            val tx = transactionDao.getById(transactionId) ?: return@launch
            lastDeletedTx.value = tx.id to tx.status
            transactionDao.updateStatus(transactionId, TransactionStatus.DELETED)
        }
    }

    fun undoLastRemoval() {
        val (txId, previousStatus) = lastDeletedTx.value ?: return
        viewModelScope.launch {
            transactionDao.updateStatus(txId, previousStatus)
            lastDeletedTx.value = null
        }
    }

    fun clearUndoState(forTransactionId: Long? = null) {
        if (forTransactionId == null || lastDeletedTx.value?.first == forTransactionId) {
            lastDeletedTx.value = null
        }
    }

    fun addQuickEntry(label: String, amountText: String, targetAccountId: Long? = null) {
        val money = Money.parseOrNull(amountText) ?: return
        if (!money.isPositive) return
        val cleanLabel = label.trim().ifEmpty { "Cash spend" }

        viewModelScope.launch {
            val account = targetAccountId?.let { accountDao.getById(it) }
                ?: accountDao.getFirstByType(AccountType.CASH)
                ?: accountDao.getDefault()
                ?: AccountEntity(name = "Cash", type = AccountType.CASH).let {
                    val id = accountDao.insert(it)
                    it.copy(id = id)
                }

            val normalized = ParserRegistry.normalizeMerchant(cleanLabel)
            val categories = categoryDao.getAll()
            val suggestion = categorizer.suggest(
                merchantNorm = normalized,
                direction = TransactionDirection.DEBIT,
                learnedRules = learnedRuleDao.getAll(),
                categoryIdByName = categories.associate { it.name to it.id },
                categoryNameById = categories.associate { it.id to it.name },
            )

            transactionDao.insert(
                TransactionEntity(
                    accountId = account.id,
                    categoryId = suggestion.categoryId,
                    direction = TransactionDirection.DEBIT,
                    amountPaise = money.paise,
                    merchantRaw = cleanLabel,
                    merchantNorm = normalized,
                    refId = null,
                    occurredAt = System.currentTimeMillis(),
                    confidence = suggestion.confidence,
                    sourceKind = TransactionSourceKind.MANUAL,
                    status = TransactionStatus.VERIFIED,
                )
            )
        }
    }

    fun selectedBalance(): AccountBalanceResult? {
        val id = selectedAccountId.value ?: return null
        return uiState.value.summary.accounts.firstOrNull { it.accountId == id }
    }
}
