package com.even.tracker.domain.group

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

sealed class UpiLinkResult {
    data class Ready(val uriString: String) : UpiLinkResult()
    data class MissingUpiId(val fallbackMessage: String) : UpiLinkResult()
}

/**
 * Pure-Kotlin builder for standard Indian `upi://pay` deep links (prefilled amount & note).
 * If a payee lacks a UPI ID or a P2P UPI app rejects prefilled `am=`, UI falls back to copy-UPI-ID.
 */
object UpiIntentBuilder {

    fun buildPayUri(
        payeeUpiId: String?,
        payeeName: String,
        amountPaise: Long,
        note: String,
    ): UpiLinkResult {
        val cleanUpi = payeeUpiId?.trim().orEmpty()
        if (cleanUpi.isEmpty() || !cleanUpi.contains("@")) {
            return UpiLinkResult.MissingUpiId(
                fallbackMessage = "Add ${payeeName}'s UPI ID to pay in 1 tap, or mark settled manually.",
            )
        }
        require(amountPaise > 0L) { "Payment amount must be positive." }

        val amountFormatted = String.format(Locale.US, "%.2f", amountPaise / 100.0)
        val encodedName = encode(payeeName.trim().ifEmpty { "Friend" })
        val encodedNote = encode(note.trim().ifEmpty { "Even settle" })

        val uri = "upi://pay?pa=$cleanUpi&pn=$encodedName&am=$amountFormatted&cu=INR&tn=$encodedNote"
        return UpiLinkResult.Ready(uri)
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, StandardCharsets.UTF_8.toString()).replace("+", "%20")
}
