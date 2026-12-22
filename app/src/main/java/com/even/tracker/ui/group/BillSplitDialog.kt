package com.even.tracker.ui.group

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.even.tracker.domain.Money
import com.even.tracker.domain.wow.ReceiptBillSplitter
import com.even.tracker.ui.theme.LocalEvenColors

/**
 * Reusable itemized receipt splitter.
 * - Standalone mode (groupCard == null): editable comma-separated names, quick calculator.
 * - Group mode (groupCard != null): prefills members, keys assignments by member ID
 *   (no duplicate-name collisions), and saves shares directly into the group.
 */
@Composable
fun BillSplitDialog(
    onDismiss: () -> Unit,
    groupCard: GroupCardUi? = null,
    onSaveToGroup: ((label: String, paidByMemberId: Long, sharesByMemberId: Map<Long, Long>) -> Unit)? = null,
) {
    val isGroupMode = groupCard != null && onSaveToGroup != null
    var peopleCsv by remember { mutableStateOf("You, Rahul, Aman") }
    var billLabel by remember { mutableStateOf("") }
    var paidById by remember(groupCard?.group?.id) {
        mutableStateOf(groupCard?.selfMemberId ?: groupCard?.members?.firstOrNull()?.id ?: 0L)
    }
    var rawText by remember {
        mutableStateOf("Paneer Tikka 300\nGarlic Naan 120\nGST 5% 21")
    }
    var assignments by remember { mutableStateOf<Map<Int, Set<String>>>(emptyMap()) }

    // Pair of (stableKey, displayLabel)
    val participants: List<Pair<String, String>> = remember(isGroupMode, groupCard?.members, peopleCsv) {
        if (isGroupMode) {
            groupCard!!.members.map { it.id.toString() to it.displayName }
        } else {
            peopleCsv.split(Regex("[,\\n]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
                .map { it to it }
        }
    }
    val allKeys = remember(participants) { participants.map { it.first }.toSet() }
    val displayByKey = remember(participants) { participants.toMap() }

    val parsed = remember(rawText) {
        ReceiptBillSplitter.parseReceiptText(rawText)
    }

    val effectiveAssignments = remember(parsed.items, assignments, allKeys) {
        parsed.items.associate { item ->
            val current = assignments[item.id]?.filter { it in allKeys }?.toSet()
            item.id to (current ?: allKeys)
        }
    }

    val hasUnassignedItem = parsed.items.any { item ->
        effectiveAssignments[item.id].isNullOrEmpty()
    }

    val sharesByKey = remember(parsed, effectiveAssignments) {
        ReceiptBillSplitter.computeShares(parsed.items, effectiveAssignments, parsed.taxPaise)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(if (isGroupMode) "Bill split · ${groupCard!!.group.name}" else "Itemized bill split")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (isGroupMode) {
                    OutlinedTextField(
                        value = billLabel,
                        onValueChange = { billLabel = it },
                        label = { Text("Bill name (e.g. Dinner)") },
                        singleLine = true,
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
                        groupCard!!.members.forEach { member ->
                            val selected = member.id == paidById
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.secondary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    .clickable { paidById = member.id }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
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
                } else {
                    OutlinedTextField(
                        value = peopleCsv,
                        onValueChange = { peopleCsv = it },
                        label = { Text("People (comma separated)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = rawText,
                    onValueChange = { rawText = it },
                    label = { Text("Receipt lines (item + amount)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )

                if (parsed.items.isNotEmpty() && participants.isNotEmpty()) {
                    Text(
                        text = "Tax/fees split proportionally: ${Money(parsed.taxPaise).formatInr()}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    parsed.items.forEach { item ->
                        val assigned = effectiveAssignments[item.id].orEmpty()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "${item.name} · ${Money(item.amountPaise).formatInr()}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (assigned.isEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                participants.forEach { (key, label) ->
                                    val on = key in assigned
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (on) MaterialTheme.colorScheme.secondary
                                                else MaterialTheme.colorScheme.surfaceVariant,
                                            )
                                            .clickable {
                                                val next = if (on) assigned - key else assigned + key
                                                assignments = assignments + (item.id to next)
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp),
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (on) MaterialTheme.colorScheme.onSecondary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (hasUnassignedItem) {
                        Text(
                            text = "Assign at least one person to each item before saving.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    sharesByKey.forEach { (key, amt) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(displayByKey[key] ?: key, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = Money(amt).formatInr(),
                                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                color = LocalEvenColors.current.credit,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isGroupMode) {
                Button(
                    onClick = {
                        val byMemberId = sharesByKey.mapNotNull { (k, v) ->
                            val id = k.toLongOrNull() ?: return@mapNotNull null
                            id to v
                        }.toMap()
                        onSaveToGroup!!(
                            billLabel.trim().ifEmpty { "Itemized bill" },
                            paidById,
                            byMemberId,
                        )
                    },
                    enabled = sharesByKey.isNotEmpty() && !hasUnassignedItem && paidById > 0L,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Save to group")
                }
            } else {
                Button(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            if (isGroupMode) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel")
                }
            }
        },
    )
}
