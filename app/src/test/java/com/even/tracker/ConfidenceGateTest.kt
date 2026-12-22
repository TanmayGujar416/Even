package com.even.tracker

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.data.db.TransactionStatus
import com.even.tracker.domain.smart.CategorySuggestion
import com.even.tracker.domain.smart.ConfidenceGate
import com.even.tracker.domain.smart.GateAction
import com.even.tracker.domain.smart.MatchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ConfidenceGateTest {

    private val gate = ConfidenceGate()

    @Test
    fun highConfidenceLearnedMerchant_filesSilently() {
        val decision = gate.evaluate(
            direction = TransactionDirection.DEBIT,
            amountPaise = 4_000L,
            merchantRaw = "Sharma Kirana",
            suggestion = CategorySuggestion("Kirana", 3L, 0.94f, MatchSource.LEARNED_RULE),
        )
        assertEquals(GateAction.SILENT_AUTO_FILE, decision.action)
        assertEquals(TransactionStatus.AUTO_FILED, decision.status)
        assertNull(decision.promptMessage)
    }

    @Test
    fun largeUnknownDebit_triggersSplitOrPersonalPrompt() {
        val decision = gate.evaluate(
            direction = TransactionDirection.DEBIT,
            amountPaise = 200_000L, // ₹2,000
            merchantRaw = "Ramesh",
            suggestion = CategorySuggestion(confidence = 0.30f, source = MatchSource.NONE),
        )
        assertEquals(GateAction.PROMPT_SPLIT_OR_PERSONAL, decision.action)
        assertEquals(TransactionStatus.NEEDS_REVIEW, decision.status)
        assertNotNull(decision.promptMessage)
    }

    @Test
    fun moderateKeywordConfidence_queuesForDailyCard() {
        val decision = gate.evaluate(
            direction = TransactionDirection.DEBIT,
            amountPaise = 22_000L,
            merchantRaw = "Zomato",
            suggestion = CategorySuggestion("Food", 1L, 0.88f, MatchSource.DEFAULT_KEYWORD),
        )
        assertEquals(GateAction.QUEUE_DAILY_CARD, decision.action)
        assertEquals(TransactionStatus.NEEDS_REVIEW, decision.status)
    }
}
