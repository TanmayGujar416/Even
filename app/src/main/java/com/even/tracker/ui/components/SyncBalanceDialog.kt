package com.even.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.even.tracker.domain.Money
import com.even.tracker.ui.review.BalanceVerificationHelper
import com.even.tracker.ui.theme.LocalEvenColors

@Composable
fun SyncBalanceDialog(
    accountName: String,
    calculatedBalancePaise: Long,
    onDismiss: () -> Unit,
    onConfirmActualBalance: (Long) -> Unit,
) {
    val evenColors = LocalEvenColors.current
    var inputText by remember { mutableStateOf("") }
    val parsedActual = Money.parseOrNull(inputText)
    val drift = parsedActual?.let {
        BalanceVerificationHelper.calculateDriftPaise(calculatedBalancePaise, it.paise)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Sync $accountName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Current calculated balance: ${Money(calculatedBalancePaise).formatInr()}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    label = { Text("Actual balance right now (₹)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (drift != null) {
                    val driftLabel = when {
                        drift == 0L -> "Exact match — no adjustment needed"
                        else -> "${Money(drift).formatInr(showPlusSign = true)} adjustment will be logged"
                    }
                    Text(
                        text = driftLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                        color = if (drift == 0L) evenColors.credit else evenColors.warning,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { parsedActual?.let { onConfirmActualBalance(it.paise) } },
                enabled = parsedActual != null,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Save balance")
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
