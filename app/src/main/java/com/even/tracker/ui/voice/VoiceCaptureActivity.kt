package com.even.tracker.ui.voice

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.even.tracker.data.db.AccountEntity
import com.even.tracker.data.db.AccountType
import com.even.tracker.data.db.EvenDatabase
import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionEntity
import com.even.tracker.data.db.TransactionSourceKind
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.Money
import com.even.tracker.domain.parser.ParsedVoiceEntry
import com.even.tracker.domain.parser.ParserRegistry
import com.even.tracker.domain.parser.VoiceEntryParser
import com.even.tracker.ui.theme.EvenTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lightweight quick-add dialog activity launched by the Glance home screen widget.
 * Uses Android's system RecognizerIntent (zero RECORD_AUDIO runtime permission friction),
 * with an instant keypad + quick-chip fallback if voice fails or is cancelled.
 */
class VoiceCaptureActivity : ComponentActivity() {

    private var hintMessage by mutableStateOf("Say \"chai 20\"")
    private var labelText by mutableStateOf("")
    private var amountText by mutableStateOf("")
    private var showKeypadFallback by mutableStateOf(false)

    private val speechLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            val parsed = VoiceEntryParser.parse(spoken)
            if (parsed != null) {
                saveEntry(parsed, TransactionSourceKind.VOICE)
                return@registerForActivityResult
            }
            hintMessage = "Didn't catch that — type amount"
            labelText = spoken.trim()
        } else {
            hintMessage = "Didn't catch that — type amount"
        }
        showKeypadFallback = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startVoice = intent.getBooleanExtra(EXTRA_START_VOICE, true)

        setContent {
            EvenTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    QuickCashCard(
                        title = if (showKeypadFallback) "Add cash" else "Listening…",
                        subtitle = hintMessage,
                        label = labelText,
                        onLabelChange = { labelText = it },
                        amount = amountText,
                        onAmountChange = { amountText = it },
                        onSave = {
                            val money = Money.parseOrNull(amountText) ?: return@QuickCashCard
                            if (!money.isPositive) return@QuickCashCard
                            val cleanLabel = labelText.trim().ifEmpty { "Cash spend" }
                            saveEntry(
                                ParsedVoiceEntry(
                                    direction = TransactionDirection.DEBIT,
                                    amountPaise = money.paise,
                                    label = cleanLabel,
                                    merchantNorm = ParserRegistry.normalizeMerchant(cleanLabel),
                                    suggestedCategoryName = VoiceEntryParser.parse("$cleanLabel 1")?.suggestedCategoryName,
                                ),
                                TransactionSourceKind.MANUAL,
                            )
                        },
                        onRetryVoice = { launchSpeechRecognizer() },
                        onDismiss = { finish() },
                    )
                }
            }
        }

        if (startVoice) {
            launchSpeechRecognizer()
        } else {
            hintMessage = "Add cash in 2 seconds"
            showKeypadFallback = true
        }
    }

    private fun launchSpeechRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say \"chai 20\" or \"auto 40\"")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            hintMessage = "Voice not available — type amount"
            showKeypadFallback = true
        }
    }

    private fun saveEntry(entry: ParsedVoiceEntry, sourceKind: TransactionSourceKind) {
        lifecycleScope.launch(Dispatchers.IO) {
            val db = EvenDatabase.getInstance(applicationContext)
            val accountDao = db.accountDao()
            val categoryDao = db.categoryDao()
            val txDao = db.transactionDao()

            val cashAccount = accountDao.getFirstByType(AccountType.CASH)
                ?: accountDao.getDefault()
                ?: AccountEntity(name = "Cash", type = AccountType.CASH).let {
                    val id = accountDao.insert(it)
                    it.copy(id = id)
                }

            val categoryId = entry.suggestedCategoryName?.let { categoryDao.getByName(it)?.id }

            txDao.insert(
                TransactionEntity(
                    accountId = cashAccount.id,
                    categoryId = categoryId,
                    direction = entry.direction,
                    amountPaise = entry.amountPaise,
                    merchantRaw = entry.label,
                    merchantNorm = entry.merchantNorm,
                    refId = null,
                    occurredAt = System.currentTimeMillis(),
                    confidence = 1.0f,
                    sourceKind = sourceKind,
                    status = TransactionStatus.VERIFIED,
                )
            )

            withContext(Dispatchers.Main) {
                Toast.makeText(
                    this@VoiceCaptureActivity,
                    "Saved ${entry.label} ${Money(entry.amountPaise).formatInr()}",
                    Toast.LENGTH_SHORT,
                ).show()
                finish()
            }
        }
    }

    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice"
    }
}

@Composable
private fun QuickCashCard(
    title: String,
    subtitle: String,
    label: String,
    onLabelChange: (String) -> Unit,
    amount: String,
    onAmountChange: (String) -> Unit,
    onSave: () -> Unit,
    onRetryVoice: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Chai", "Auto", "Food").forEach { chip ->
                    Box(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable { onLabelChange(chip) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = chip,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            OutlinedTextField(
                value = label,
                onValueChange = onLabelChange,
                label = { Text("Item (e.g. Chai)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = amount,
                onValueChange = onAmountChange,
                label = { Text("Amount (₹)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onRetryVoice,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Speak") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Cancel") }
                    Button(
                        onClick = onSave,
                        enabled = Money.parseOrNull(amount)?.isPositive == true,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text("Save cash")
                    }
                }
            }
        }
    }
}
