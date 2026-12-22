package com.even.tracker.domain.smart

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionStatus

enum class GateAction {
    /** High confidence (>= 0.90) — file silently with zero popup. */
    SILENT_AUTO_FILE,
    /** Moderate confidence (0.50–0.89) — wait for 1-tap Daily Card confirm. */
    QUEUE_DAILY_CARD,
    /** Large unknown debit or low confidence — ask "Split or personal?" right away. */
    PROMPT_SPLIT_OR_PERSONAL,
}

data class GateDecision(
    val action: GateAction,
    val status: TransactionStatus,
    val confidence: Float,
    val promptMessage: String? = null,
)

/**
 * Confidence gating ("Silent when sure"):
 * Never bothers the user on repeat known merchants; only speaks up when confused
 * or when a large unknown debit looks like a group expense.
 */
class ConfidenceGate(
    private val silentThreshold: Float = 0.90f,
    private val reviewThreshold: Float = 0.50f,
    private val anomalyAmountThresholdPaise: Long = 200_000L, // ₹2,000
) {

    fun evaluate(
        direction: TransactionDirection,
        amountPaise: Long,
        merchantRaw: String,
        suggestion: CategorySuggestion,
        timePatternConfidence: Float? = null,
    ): GateDecision {
        val combinedConfidence = maxOf(
            suggestion.confidence,
            timePatternConfidence ?: 0f,
        ).coerceIn(0f, 1f)

        val isUnknownMerchant = suggestion.source == MatchSource.NONE
        val isLargeUnknownDebit = direction == TransactionDirection.DEBIT &&
            isUnknownMerchant &&
            amountPaise >= anomalyAmountThresholdPaise

        return when {
            isLargeUnknownDebit -> GateDecision(
                action = GateAction.PROMPT_SPLIT_OR_PERSONAL,
                status = TransactionStatus.NEEDS_REVIEW,
                confidence = combinedConfidence,
                promptMessage = "$merchantRaw — split or personal?",
            )

            combinedConfidence >= silentThreshold -> GateDecision(
                action = GateAction.SILENT_AUTO_FILE,
                status = TransactionStatus.AUTO_FILED,
                confidence = combinedConfidence,
            )

            combinedConfidence >= reviewThreshold -> GateDecision(
                action = GateAction.QUEUE_DAILY_CARD,
                status = TransactionStatus.NEEDS_REVIEW,
                confidence = combinedConfidence,
            )

            else -> GateDecision(
                action = GateAction.QUEUE_DAILY_CARD,
                status = TransactionStatus.NEEDS_REVIEW,
                confidence = combinedConfidence,
                promptMessage = "$merchantRaw — pick a category?",
            )
        }
    }
}
