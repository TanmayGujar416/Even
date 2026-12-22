package com.even.tracker.ui.group

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.data.db.SplitStatus
import com.even.tracker.domain.Money
import com.even.tracker.ui.theme.LocalEvenColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun GroupDetailScreen(
    card: GroupCardUi,
    viewModel: GroupsViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val evenColors = LocalEvenColors.current
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM") }

    var showEditGroup by remember { mutableStateOf(false) }
    var showDeleteGroupConfirm by remember { mutableStateOf(false) }
    var showAddMember by remember { mutableStateOf(false) }
    var showAddSplit by remember { mutableStateOf(false) }
    var showBillSplit by remember { mutableStateOf(false) }
    var showShareQr by remember { mutableStateOf(false) }
    var showAddRecurring by remember { mutableStateOf(false) }
    var editMemberTarget by remember { mutableStateOf<GroupMemberEntity?>(null) }
    var settleTarget by remember { mutableStateOf<SimplifiedTransferUi?>(null) }
    var deleteExpenseTarget by remember { mutableStateOf<GroupExpenseUi?>(null) }
    var expandedExpenseKey by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top Bar
        item(key = "topbar") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = onBack,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("← Back")
                    }
                    Text(
                        text = card.group.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TextButton(
                        onClick = { showEditGroup = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Edit")
                    }
                    TextButton(
                        onClick = { showShareQr = true },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("QR")
                    }
                }
            }
        }

        // Balance Hero Card
        item(key = "hero") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val heroLabel = when {
                        card.selfNetPaise > 0L -> "You get"
                        card.selfNetPaise < 0L -> "You owe"
                        else -> "Status"
                    }
                    val heroAmount = when {
                        card.selfNetPaise > 0L -> Money(card.selfNetPaise).formatInr()
                        card.selfNetPaise < 0L -> Money(-card.selfNetPaise).formatInr()
                        else -> "All settled"
                    }
                    val heroColor = when {
                        card.selfNetPaise > 0L -> evenColors.credit
                        card.selfNetPaise < 0L -> evenColors.warning
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = heroLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = heroAmount,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = heroColor,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { showAddSplit = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text("Add split")
                        }
                        OutlinedButton(
                            onClick = { showBillSplit = true },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text("Bill split")
                        }
                    }
                }
            }
        }

        // Who owes whom (Simplified Transfers)
        if (card.transfers.isNotEmpty()) {
            item(key = "transfers") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Who owes whom",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        card.transfers.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${item.fromName} → ${item.toName} · ${Money(item.transfer.amountPaise).formatInr()}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(
                                        onClick = { viewModel.launchReminder(context, card.group.name, item) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Remind")
                                    }
                                    TextButton(
                                        onClick = { settleTarget = item },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Settle")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Members
        item(key = "members") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Members (${card.members.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            onClick = { showAddMember = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("+ Add")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        card.members.forEach { member ->
                            val hasUpi = !member.upiId.isNullOrBlank()
                            val chipLabel = if (hasUpi) "${member.displayName} · UPI" else member.displayName
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { editMemberTarget = member }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = chipLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (hasUpi) evenColors.credit else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Monthly Recurring Templates
        item(key = "monthly") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Monthly recurring",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            onClick = { showAddRecurring = true },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("+ Monthly")
                        }
                    }
                    if (card.recurringTemplates.isEmpty()) {
                        Text(
                            text = "Save rent, WiFi, maid, or auto pass to split in 1 tap each month.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        card.recurringTemplates.forEach { tpl ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${tpl.name} · ${Money(tpl.amountPaise).formatInr()} · Day ${tpl.dayOfMonth}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val payerId = card.selfMemberId ?: card.members.firstOrNull()?.id ?: 0L
                                    TextButton(
                                        onClick = {
                                            if (payerId > 0L) viewModel.postRecurringNow(card.group.id, tpl, payerId)
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Split")
                                    }
                                    TextButton(
                                        onClick = { viewModel.deleteRecurringTemplate(tpl.id) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text("Remove", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Expense History header
        item(key = "expenses_header") {
            Text(
                text = "Expenses (${card.expenses.size})",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 4.dp),
            )
        }

        if (card.expenses.isEmpty()) {
            item(key = "expenses_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No expenses yet. Tap Add split or Bill split above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        } else {
            items(card.expenses, key = { it.key }) { expense ->
                val isExpanded = expandedExpenseKey == expense.key
                val dateLabel = Instant.ofEpochMilli(expense.occurredAt)
                    .atZone(ZoneId.systemDefault())
                    .toLocalDate()
                    .format(dateFmt)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            expandedExpenseKey = if (isExpanded) null else expense.key
                        },
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = expense.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Paid by ${expense.paidByName} · $dateLabel · ${expense.mode.name.lowercase().replaceFirstChar { it.uppercase() }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = Money(expense.totalPaise).formatInr(),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        if (isExpanded) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            expense.splits.forEach { row ->
                                val isExcluded = row.status == SplitStatus.EXCLUDED
                                val isDisputed = row.status == SplitStatus.DISPUTED
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = buildString {
                                            append("${row.memberName} · ${Money(row.sharePaise).formatInr()}")
                                            if (isExcluded) append(" · Excluded")
                                            if (isDisputed) append(" · Disputed")
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                        color = when {
                                            isExcluded -> MaterialTheme.colorScheme.onSurfaceVariant
                                            isDisputed -> evenColors.warning
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    Row {
                                        TextButton(
                                            onClick = {
                                                val next = if (isDisputed) SplitStatus.OWED else SplitStatus.DISPUTED
                                                viewModel.toggleSplitStatus(row.splitId, next)
                                            },
                                            modifier = Modifier.heightIn(min = 40.dp),
                                        ) {
                                            Text(if (isDisputed) "Clear" else "Dispute")
                                        }
                                        TextButton(
                                            onClick = {
                                                val next = if (isExcluded) SplitStatus.OWED else SplitStatus.EXCLUDED
                                                viewModel.toggleSplitStatus(row.splitId, next)
                                            },
                                            modifier = Modifier.heightIn(min = 40.dp),
                                        ) {
                                            Text(if (isExcluded) "Include" else "Exclude")
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = { deleteExpenseTarget = expense },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Delete expense", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Settlement History
        if (card.settlements.isNotEmpty()) {
            item(key = "settlements") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Past settlements",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        card.settlements.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${row.fromName} → ${row.toName} · ${Money(row.settlement.amountPaise).formatInr()}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { viewModel.deleteSettlement(row.settlement.id) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text("Undo")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Danger Zone
        item(key = "danger") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                TextButton(
                    onClick = { showDeleteGroupConfirm = true },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Delete group", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    // Dialogs
    if (showEditGroup) {
        EditGroupDialog(
            card = card,
            onDismiss = { showEditGroup = false },
            onRename = { newName ->
                viewModel.renameGroup(card.group.id, newName)
                showEditGroup = false
            },
            onRemoveMember = { member ->
                viewModel.removeMember(member) { errorMsg ->
                    if (errorMsg != null) {
                        Toast.makeText(context, errorMsg, Toast.LENGTH_LONG).show()
                    }
                }
            },
        )
    }

    if (showDeleteGroupConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteGroupConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete ${card.group.name}?") },
            text = {
                Text(
                    text = "Deletes ${card.group.name} and all its expenses, members, recurring templates, and settlements.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteGroupConfirm = false
                        viewModel.deleteGroup(card.group.id, onDeleted = onBack)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGroupConfirm = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAddMember) {
        AddMemberDialog(
            groupName = card.group.name,
            onDismiss = { showAddMember = false },
            onAdd = { name, upi, phone ->
                viewModel.addMember(card.group.id, name, upi, phone)
                showAddMember = false
            },
        )
    }

    if (showAddSplit) {
        AddSplitDialog(
            groupCard = card,
            onDismiss = { showAddSplit = false },
            onSave = { label, amount, paidById, includedIds ->
                viewModel.addEqualExpense(card.group.id, label, amount, paidById, includedIds)
                showAddSplit = false
            },
        )
    }

    if (showBillSplit) {
        BillSplitDialog(
            groupCard = card,
            onDismiss = { showBillSplit = false },
            onSaveToGroup = { label, paidById, sharesByMemberId ->
                viewModel.saveItemizedBillSplit(card.group.id, label, paidById, sharesByMemberId)
                showBillSplit = false
            },
        )
    }

    if (showShareQr) {
        GroupShareDialog(
            groupCard = card,
            onDismiss = { showShareQr = false },
            onShareText = { viewModel.shareGroupSummary(context, card.shareText) },
        )
    }

    if (showAddRecurring) {
        AddRecurringDialog(
            groupName = card.group.name,
            onDismiss = { showAddRecurring = false },
            onSave = { name, amount, day ->
                viewModel.addRecurringTemplate(card.group.id, name, amount, day)
                showAddRecurring = false
            },
        )
    }

    editMemberTarget?.let { member ->
        EditMemberDialog(
            member = member,
            onDismiss = { editMemberTarget = null },
            onSave = { upiId, phone ->
                viewModel.updateMemberContact(member, upiId, phone)
                editMemberTarget = null
            },
        )
    }

    settleTarget?.let { item ->
        SettleActionDialog(
            groupCard = card,
            item = item,
            onDismiss = { settleTarget = null },
            onPayViaUpi = {
                val launched = viewModel.launchUpiOrFallback(context, card.group.name, item)
                if (!launched) {
                    Toast.makeText(
                        context,
                        "No UPI app found. Add a UPI ID or mark settled.",
                        Toast.LENGTH_SHORT,
                    ).show()
                }
                settleTarget = null
            },
            onMarkSettled = {
                viewModel.markSettled(card.group.id, item.transfer)
                settleTarget = null
            },
        )
    }

    deleteExpenseTarget?.let { expense ->
        AlertDialog(
            onDismissRequest = { deleteExpenseTarget = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Delete ${expense.label}?") },
            text = {
                val note = if (card.settlements.isNotEmpty()) {
                    " Note: previously recorded settlements remain separate."
                } else ""
                Text(
                    text = "Removes ${Money(expense.totalPaise).formatInr()} and recalculates balances.$note",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExpense(expense.splits.map { it.splitId })
                        deleteExpenseTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteExpenseTarget = null }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun EditGroupDialog(
    card: GroupCardUi,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onRemoveMember: (GroupMemberEntity) -> Unit,
) {
    var name by remember(card.group.id) { mutableStateOf(card.group.name) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Edit group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    text = "Members",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                card.members.forEach { member ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (member.participantType == ParticipantType.SELF) "${member.displayName} (Owner)" else member.displayName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (member.participantType != ParticipantType.SELF) {
                            TextButton(
                                onClick = { onRemoveMember(member) },
                                modifier = Modifier.heightIn(min = 40.dp),
                            ) {
                                Text("Remove", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRename(name) },
                enabled = name.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun AddMemberDialog(
    groupName: String,
    onDismiss: () -> Unit,
    onAdd: (String, String?, String?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var upi by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Add member · $groupName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = upi,
                    onValueChange = { upi = it },
                    label = { Text("UPI ID (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name, upi, phone) },
                enabled = name.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        },
    )
}
