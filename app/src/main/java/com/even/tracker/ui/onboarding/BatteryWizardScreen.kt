package com.even.tracker.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.even.tracker.service.EvenNotificationListenerService
import com.even.tracker.service.ListenerHealthState
import com.even.tracker.service.OemBatteryIntents
import com.even.tracker.ui.theme.LocalEvenColors

@Composable
fun BatteryWizardScreen(
    onContinue: () -> Unit,
    onSkip: (() -> Unit)? = null,
    applyStatusBarPadding: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val evenColors = LocalEvenColors.current

    val brand = remember { OemBatteryIntents.detectBrand() }
    val guide = remember(brand) { OemBatteryIntents.guideFor(brand) }

    var hasAccess by remember { mutableStateOf(OemBatteryIntents.isNotificationAccessGranted(context)) }
    var lastHeartbeatMs by remember { mutableLongStateOf(EvenNotificationListenerService.getLastHeartbeat(context)) }

    // Refresh live status whenever user returns from Android Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccess = OemBatteryIntents.isNotificationAccessGranted(context)
                lastHeartbeatMs = EvenNotificationListenerService.getLastHeartbeat(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val healthState = OemBatteryIntents.evaluateListenerHealth(
        hasNotificationAccess = hasAccess,
        lastHeartbeatMs = lastHeartbeatMs,
        nowMs = System.currentTimeMillis(),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .then(if (applyStatusBarPadding) Modifier.statusBarsPadding() else Modifier)
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = "Keep auto-capture alive",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = "Detected ${guide.brand.displayName}. Some phones pause apps in the background unless battery is unrestricted.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // Live listener health badge card
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Notification listener",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val statusSubtitle = when (healthState) {
                        ListenerHealthState.NOT_GRANTED -> "Permission needed"
                        ListenerHealthState.NEVER_CONNECTED -> "Granted · waiting to connect"
                        ListenerHealthState.HEALTHY -> "Active and listening"
                        ListenerHealthState.STALE -> "Silent over 24h · check battery"
                    }
                    val statusColor = when (healthState) {
                        ListenerHealthState.HEALTHY -> evenColors.credit
                        ListenerHealthState.NOT_GRANTED,
                        ListenerHealthState.STALE,
                        -> evenColors.warning
                        ListenerHealthState.NEVER_CONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.labelLarge,
                        color = statusColor,
                    )
                }
            }
        }

        // Brand-specific step checklist
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Quick steps",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                guide.steps.forEach { step ->
                    Text(
                        text = "• $step",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (!hasAccess) {
            OutlinedButton(
                onClick = { OemBatteryIntents.openNotificationAccessSettings(context) },
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Open notification access")
            }
        }

        Button(
            onClick = { OemBatteryIntents.openBatterySettings(context, brand) },
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text("Open battery settings")
        }

        Spacer(modifier = Modifier.weight(1f))

        Button(
            onClick = onContinue,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text("Continue")
        }

        if (onSkip != null) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Skip for now")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}
