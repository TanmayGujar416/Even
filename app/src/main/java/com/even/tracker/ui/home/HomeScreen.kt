package com.even.tracker.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.Money
import com.even.tracker.ui.components.SyncBalanceDialog
import com.even.tracker.ui.components.TransactionRow
import com.even.tracker.ui.review.CategoryBarUi
import com.even.tracker.ui.review.DailyReviewSheet
import com.even.tracker.ui.theme.LocalEvenColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenSettings: () -> Unit = {},
    openDailyReviewInitially: Boolean = false,
    onDailyReviewConsumed: () -> Unit = {},
    onConfirmBalanceRight: (Long, Long) -> Unit = { _, _ -> },
    onFixBalance: (Long, Long, Long) -> Unit = { _, _, _ -> },
    onVerifyAllPending: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val evenColors = LocalEvenColors.current

    var editingItem by remember { mutableStateOf<LedgerItemUi?>(null) }
    var categoryOnlyItem by remember { mutableStateOf<LedgerItemUi?>(null) }
    var showAddCashDialog by remember { mutableStateOf(false) }
    var showDailyReview by remember { mutableStateOf(false) }
    var showSyncDialog by remember { mutableStateOf(false) }
    var reviewAccountId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(openDailyReviewInitially) {
        if (openDailyReviewInitially) {
            showDailyReview = true
            onDailyReviewConsumed()
        }
    }

    fun triggerDelete(item: LedgerItemUi) {
        val deletedId = item.transaction.id
        viewModel.deleteTransaction(deletedId)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Deleted ${item.transaction.merchantRaw} ${Money(item.transaction.amountPaise).formatInr()}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastRemoval()
            } else {
                viewModel.clearUndoState(forTransactionId = deletedId)
            }
        }
    }

    fun triggerNotMine(item: LedgerItemUi) {
        val ignoredId = item.transaction.id
        viewModel.markNotMine(ignoredId)
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = "Ignored ${item.transaction.merchantRaw}",
                actionLabel = "Undo",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoLastRemoval()
            } else {
                viewModel.clearUndoState(forTransactionId = ignoredId)
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddCashDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape,
                modifier = Modifier.semantics { contentDescription = "Add entry" },
            ) {
                Text(
                    text = "+",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "hero") {
                val activeAccount = state.selectedAccountId?.let { id ->
                    state.summary.accounts.firstOrNull { it.accountId == id }
                }
                val displayedBalance = activeAccount?.balancePaise ?: state.summary.unifiedNetPaise
                val displayedText = Money(displayedBalance).formatInr()
                val heroFontSize = when {
                    displayedText.length >= 13 -> 26.sp
                    displayedText.length >= 10 -> 30.sp
                    else -> 36.sp
                }
                val statusLabel = when {
                    activeAccount?.isUnset == true -> "Unset balance"
                    activeAccount?.isEstimated == false -> "Verified"
                    state.summary.accounts.all { it.isUnset } -> "Opening balance unset"
                    else -> "Estimated · Sync"
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (activeAccount == null) "Net balance" else activeAccount.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(
                                onClick = { showSyncDialog = true },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Sync")
                            }
                            TextButton(
                                onClick = { showDailyReview = true },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Review")
                            }
                            TextButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Settings")
                            }
                        }
                    }
                    Text(
                        text = displayedText,
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = heroFontSize),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "· Today ${Money(state.todaySpendPaise).formatInr()}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (activeAccount == null && state.summary.toReceivePaise > 0L) {
                            Text(
                                text = "· To get ${Money(state.summary.toReceivePaise).formatInr()}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = evenColors.credit,
                            )
                        } else if (activeAccount == null && state.summary.toPayPaise > 0L) {
                            Text(
                                text = "· To pay ${Money(state.summary.toPayPaise).formatInr()}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = evenColors.warning,
                            )
                        }
                    }
                }
            }

            item(key = "account_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterPill(
                        label = "All",
                        selected = state.selectedAccountId == null,
                        onClick = { viewModel.selectAccount(null) },
                    )
                    state.accounts.forEach { account ->
                        FilterPill(
                            label = account.name,
                            selected = state.selectedAccountId == account.id,
                            onClick = { viewModel.selectAccount(account.id) },
                        )
                    }
                }
            }

            if (state.needsReviewCount > 0) {
                item(key = "review_banner") {
                    Surface(
                        color = evenColors.warningContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { showDailyReview = true },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val reviewText = if (state.needsReviewCount == 1) {
                                "1 entry needs a quick tap"
                            } else {
                                "${state.needsReviewCount} entries need a quick tap"
                            }
                            Text(
                                text = reviewText,
                                style = MaterialTheme.typography.labelLarge,
                                color = evenColors.warning,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Review",
                                style = MaterialTheme.typography.labelLarge,
                                color = evenColors.warning,
                            )
                        }
                    }
                }
            }

            if (state.isLoading) {
                item(key = "loading_skeleton") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                )
                            }
                        }
                    }
                }
            } else if (state.dayGroups.isEmpty()) {
                item(key = "empty") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.Start,
                        ) {
                            val emptyAccountName = state.selectedAccountId?.let { id ->
                                state.accounts.firstOrNull { it.id == id }?.name
                            }
                            val emptyBody = when (emptyAccountName) {
                                "Primary" -> "UPI payment notifications (GPay, PhonePe, Paytm, BHIM) appear here automatically."
                                "Wallet" -> "Add UPI Lite or wallet spends here to track them separately from your bank."
                                else -> "Payment notifications appear here automatically, or add cash in a tap."
                            }
                            val emptyCta = when (emptyAccountName) {
                                "Primary" -> "Add entry"
                                "Wallet" -> "Add wallet spend"
                                else -> "Add cash"
                            }
                            Text(
                                text = "No spends yet",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = emptyBody,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(
                                onClick = { showAddCashDialog = true },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(emptyCta)
                            }
                        }
                    }
                }
            } else {
                state.dayGroups.forEach { group ->
                    item(key = "group_header_${group.label}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = Money(group.totalSpendPaise).formatInr(),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    item(key = "group_card_${group.label}") {
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = RoundedCornerShape(20.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp)),
                        ) {
                            Column {
                                group.items.forEachIndexed { index, item ->
                                    key(item.transaction.id) {
                                        TransactionRow(
                                            item = item,
                                            onTap = { editingItem = item },
                                            onSwipeCategory = { categoryOnlyItem = item },
                                            onSwipeDelete = { triggerDelete(item) },
                                        )
                                    }
                                    if (index < group.items.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(start = 68.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            thickness = 1.dp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    categoryOnlyItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { categoryOnlyItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            CategoryPickerContent(
                title = "Category for ${item.transaction.merchantRaw}",
                categories = state.categories,
                selectedCategoryId = item.transaction.categoryId,
                onSelect = { catId ->
                    viewModel.updateCategory(item.transaction.id, catId)
                    categoryOnlyItem = null
                },
            )
        }
    }

    editingItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { editingItem = null },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.transaction.merchantRaw,
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${Money(item.transaction.amountPaise).formatInr()} · ${item.timeLabel} · ${item.accountName}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                CategoryPickerContent(
                    title = "Change category",
                    categories = state.categories,
                    selectedCategoryId = item.transaction.categoryId,
                    onSelect = { catId ->
                        viewModel.updateCategory(item.transaction.id, catId)
                        editingItem = null
                    },
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TextButton(
                        onClick = {
                            triggerNotMine(item)
                            editingItem = null
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Not mine")
                    }
                    TextButton(
                        onClick = {
                            triggerDelete(item)
                            editingItem = null
                        },
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Text("Delete entry")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    if (showAddCashDialog) {
        val defaultAccountId = state.selectedAccountId
            ?: state.accounts.firstOrNull { it.name == "Cash" }?.id
            ?: state.accounts.firstOrNull()?.id
        AddCashDialog(
            accounts = state.accounts,
            initialAccountId = defaultAccountId,
            onDismiss = { showAddCashDialog = false },
            onSave = { label, amount, accountId ->
                viewModel.addQuickEntry(label, amount, accountId)
                showAddCashDialog = false
            },
        )
    }

    val reviewTargetAccount = reviewAccountId?.let { id ->
        state.summary.accounts.firstOrNull { it.accountId == id }
    } ?: state.selectedAccountId?.let { id ->
        state.summary.accounts.firstOrNull { it.accountId == id }
    } ?: state.summary.accounts.firstOrNull()

    if (showDailyReview && reviewTargetAccount != null) {
        // Scope today's review summary strictly to the selected target account so totals match.
        val todayItems = state.dayGroups
            .firstOrNull { it.label == "Today" }
            ?.items
            .orEmpty()
            .filter { it.transaction.accountId == reviewTargetAccount.accountId }
        val scopedTodaySpend = todayItems
            .filter {
                it.transaction.direction == TransactionDirection.DEBIT &&
                    it.transaction.status != com.even.tracker.data.db.TransactionStatus.IGNORED &&
                    it.transaction.status != com.even.tracker.data.db.TransactionStatus.DELETED
            }
            .sumOf { it.transaction.amountPaise }
        val totalsByCat = todayItems
            .filter {
                it.transaction.direction == TransactionDirection.DEBIT &&
                    it.transaction.status != com.even.tracker.data.db.TransactionStatus.IGNORED
            }
            .groupBy { it.categoryName }
            .mapValues { (_, list) -> list.sumOf { it.transaction.amountPaise } }
        val maxCat = totalsByCat.values.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        val bars = totalsByCat.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { (name, amt) -> CategoryBarUi(name, amt, amt.toFloat() / maxCat.toFloat()) }

        DailyReviewSheet(
            accounts = state.summary.accounts,
            selectedAccountId = reviewTargetAccount.accountId,
            onSelectAccount = { reviewAccountId = it },
            accountName = reviewTargetAccount.name,
            balancePaise = reviewTargetAccount.balancePaise,
            todaySpendPaise = scopedTodaySpend,
            needsReviewCount = state.needsReviewCount,
            categoryBars = bars,
            onConfirmBalanceRight = {
                onConfirmBalanceRight(reviewTargetAccount.accountId, reviewTargetAccount.balancePaise)
                showDailyReview = false
            },
            onFixBalance = {
                showDailyReview = false
                showSyncDialog = true
            },
            onMarkAllCorrect = {
                onVerifyAllPending()
            },
            onAddCash = {
                showDailyReview = false
                showAddCashDialog = true
            },
            onDismiss = {
                showDailyReview = false
                reviewAccountId = null
            },
        )
    }

    if (showSyncDialog && reviewTargetAccount != null) {
        SyncBalanceDialog(
            accountName = reviewTargetAccount.name,
            calculatedBalancePaise = reviewTargetAccount.balancePaise,
            onDismiss = {
                showSyncDialog = false
                reviewAccountId = null
            },
            onConfirmActualBalance = { actualPaise ->
                onFixBalance(reviewTargetAccount.accountId, reviewTargetAccount.balancePaise, actualPaise)
                showSyncDialog = false
                reviewAccountId = null
            },
        )
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
    val fg = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
        )
    }
}

@Composable
private fun CategoryPickerContent(
    title: String,
    categories: List<com.even.tracker.data.db.CategoryEntity>,
    selectedCategoryId: Long?,
    onSelect: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        categories.chunked(3).forEach { rowCats ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowCats.forEach { cat ->
                    val isSelected = cat.id == selectedCategoryId
                    val bg = if (isSelected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant
                    val fg = if (isSelected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(bg)
                            .clickable { onSelect(cat.id) }
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = cat.name,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            color = fg,
                            maxLines = 1,
                        )
                    }
                }
                repeat(3 - rowCats.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun AddCashDialog(
    accounts: List<com.even.tracker.data.db.AccountEntity>,
    initialAccountId: Long?,
    onDismiss: () -> Unit,
    onSave: (String, String, Long?) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(initialAccountId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Add entry") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("What for (e.g. Chai)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (accounts.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        accounts.forEach { acc ->
                            FilterPill(
                                label = acc.name,
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = acc.id },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, amount, selectedAccountId) },
                enabled = Money.parseOrNull(amount)?.isPositive == true,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Save entry")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}
