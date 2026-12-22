package com.even.tracker.ui.group

import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.even.tracker.data.db.GroupMemberEntity
import com.even.tracker.data.db.ParticipantType
import com.even.tracker.domain.Money
import com.even.tracker.ui.theme.LocalEvenColors

private data class SettlePromptTarget(
    val groupCard: GroupCardUi,
    val item: SimplifiedTransferUi,
)

@Composable
fun GroupsScreen(
    viewModel: GroupsViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val groups by viewModel.groups.collectAsState()
    val evenColors = LocalEvenColors.current

    var showCreateGroup by remember { mutableStateOf(false) }
    var splitTargetGroup by remember { mutableStateOf<GroupCardUi?>(null) }
    var editMemberTarget by remember { mutableStateOf<GroupMemberEntity?>(null) }
    var settleTarget by remember { mutableStateOf<SettlePromptTarget?>(null) }
    var shareTargetGroup by remember { mutableStateOf<GroupCardUi?>(null) }
    var recurringTargetGroup by remember { mutableStateOf<GroupCardUi?>(null) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Groups",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Button(
                    onClick = { showCreateGroup = true },
                    shape = CircleShape,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("New group")
                }
            }
        }

        if (groups.isEmpty()) {
            item(key = "empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "No groups yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Split hostel rent, trips, or dinners — friends don't need Even installed.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = { showCreateGroup = true },
                            shape = CircleShape,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Create group")
                        }
                    }
                }
            }
        } else {
            items(groups, key = { it.group.id }) { card ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = card.group.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                val externalCount = card.members.count { it.participantType == ParticipantType.EXTERNAL }
                                val memberSubtitle = if (externalCount > 0) {
                                    "${card.members.size} people · $externalCount not on Even"
                                } else {
                                    "${card.members.size} people"
                                }
                                Text(
                                    text = memberSubtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            val netLabel = when {
                                card.selfNetPaise > 0L -> "You get ${Money(card.selfNetPaise).formatInr()}"
                                card.selfNetPaise < 0L -> "You owe ${Money(-card.selfNetPaise).formatInr()}"
                                else -> "All settled"
                            }
                            val netColor = when {
                                card.selfNetPaise > 0L -> evenColors.credit
                                card.selfNetPaise < 0L -> evenColors.warning
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                text = netLabel,
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = netColor,
                            )
                        }

                        // Tappable member chips for editing UPI ID & phone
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
                                        .heightIn(min = 36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { editMemberTarget = member }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = chipLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (hasUpi) evenColors.credit else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        if (card.transfers.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { viewModel.launchReminder(context, card.group.name, item) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text("Remind")
                                        }
                                        TextButton(
                                            onClick = { settleTarget = SettlePromptTarget(card, item) },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) {
                                            Text("Settle")
                                        }
                                    }
                                }
                            }
                        }

                        // Recurring monthly group expenses
                        if (card.recurringTemplates.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Text(
                                text = "Monthly",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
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
                                                if (payerId > 0L) {
                                                    viewModel.postRecurringNow(card.group.id, tpl, payerId)
                                                }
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

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { splitTargetGroup = card },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                            ) {
                                Text("Add split")
                            }
                            OutlinedButton(
                                onClick = { recurringTargetGroup = card },
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Monthly")
                            }
                            OutlinedButton(
                                onClick = { shareTargetGroup = card },
                                shape = CircleShape,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("QR")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateGroup) {
        CreateGroupDialog(
            onDismiss = { showCreateGroup = false },
            onCreate = { name, friends ->
                viewModel.createGroup(name, friends)
                showCreateGroup = false
            },
        )
    }

    splitTargetGroup?.let { groupCard ->
        AddSplitDialog(
            groupCard = groupCard,
            onDismiss = { splitTargetGroup = null },
            onSave = { label, amount, paidById ->
                viewModel.addEqualExpense(groupCard.group.id, label, amount, paidById)
                splitTargetGroup = null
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

    settleTarget?.let { target ->
        SettleActionDialog(
            target = target,
            onDismiss = { settleTarget = null },
            onPayViaUpi = {
                val launched = viewModel.launchUpiOrFallback(context, target.groupCard.group.name, target.item)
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
                viewModel.markSettled(target.groupCard.group.id, target.item.transfer)
                settleTarget = null
            },
        )
    }

    shareTargetGroup?.let { groupCard ->
        GroupShareDialog(
            groupCard = groupCard,
            onDismiss = { shareTargetGroup = null },
            onShareText = {
                viewModel.shareGroupSummary(context, groupCard.shareText)
            },
        )
    }

    recurringTargetGroup?.let { groupCard ->
        AddRecurringDialog(
            groupName = groupCard.group.name,
            onDismiss = { recurringTargetGroup = null },
            onSave = { name, amount, day ->
                viewModel.addRecurringTemplate(groupCard.group.id, name, amount, day)
                recurringTargetGroup = null
            },
        )
    }
}

@Composable
private fun CreateGroupDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var friends by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("New group") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Group name (e.g. Goa trip)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = friends,
                    onValueChange = { friends = it },
                    label = { Text("Friends (comma separated)") },
                    supportingText = { Text("e.g. Rahul, Aman (marked Not on Even)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, friends) },
                enabled = name.isNotBlank(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Create")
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

@Composable
private fun EditMemberDialog(
    member: GroupMemberEntity,
    onDismiss: () -> Unit,
    onSave: (String?, String?) -> Unit,
) {
    var upiId by remember(member.id) { mutableStateOf(member.upiId.orEmpty()) }
    var phone by remember(member.id) { mutableStateOf(member.phone.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Edit ${member.displayName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("UPI ID (optional)") },
                    supportingText = { Text("Used for 1-tap Pay via UPI") },
                    placeholder = { Text("name@okaxis") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone (optional)") },
                    supportingText = { Text("Used for SMS reminder link") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(upiId, phone) },
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Save")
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

@Composable
private fun SettleActionDialog(
    target: SettlePromptTarget,
    onDismiss: () -> Unit,
    onPayViaUpi: () -> Unit,
    onMarkSettled: () -> Unit,
) {
    val item = target.item
    val hasPayeeUpi = !item.toMember?.upiId.isNullOrBlank()
    val amountText = Money(item.transfer.amountPaise).formatInr()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Settle $amountText") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${item.fromName} → ${item.toName} in ${target.groupCard.group.name}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (hasPayeeUpi) {
                    Text(
                        text = "UPI: ${item.toMember?.upiId}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LocalEvenColors.current.credit,
                    )
                } else {
                    Text(
                        text = "Tip: Tap ${item.toName} on the card to save their UPI ID for 1-tap pay.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onPayViaUpi,
                    enabled = hasPayeeUpi,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                ) {
                    Text("Pay via UPI")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onMarkSettled,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Mark settled")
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

@Composable
private fun GroupShareDialog(
    groupCard: GroupCardUi,
    onDismiss: () -> Unit,
    onShareText: () -> Unit,
) {
    val qrBitmap = remember(groupCard.shareJson) {
        QrBitmapGenerator.generate(groupCard.shareJson, sizePx = 560)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Share ${groupCard.group.name}") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (qrBitmap != null) {
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "Group settle QR code",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(220.dp)
                                .padding(12.dp),
                        )
                    }
                }
                Text(
                    text = "Only this group's settle summary is included — no personal spends or balances.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onShareText,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Share text")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Close")
            }
        },
    )
}

@Composable
private fun AddRecurringDialog(
    groupName: String,
    onDismiss: () -> Unit,
    onSave: (String, String, Int) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var dayText by remember { mutableStateOf("1") }
    val dayNumber = dayText.toIntOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Monthly expense · $groupName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name (e.g. WiFi, Rent, Maid)") },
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
                OutlinedTextField(
                    value = dayText,
                    onValueChange = { dayText = it.filter { ch -> ch.isDigit() }.take(2) },
                    label = { Text("Day of month (1–28)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, amount, (dayNumber ?: 1).coerceIn(1, 28)) },
                enabled = name.isNotBlank() && Money.parseOrNull(amount)?.isPositive == true,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Save")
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

@Composable
private fun AddSplitDialog(
    groupCard: GroupCardUi,
    onDismiss: () -> Unit,
    onSave: (String, String, Long) -> Unit,
) {
    var label by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var paidById by remember {
        mutableStateOf(groupCard.selfMemberId ?: groupCard.members.firstOrNull()?.id ?: 0L)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Split in ${groupCard.group.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("What for (e.g. Dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Total amount (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = "Paid by",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    groupCard.members.forEach { member ->
                        val selected = member.id == paidById
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (selected) MaterialTheme.colorScheme.secondary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .clickable { paidById = member.id }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = member.displayName,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onSecondary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label, amount, paidById) },
                enabled = Money.parseOrNull(amount)?.isPositive == true && paidById > 0L,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Split equally")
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
