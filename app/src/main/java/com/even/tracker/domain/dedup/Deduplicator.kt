package com.even.tracker.domain.dedup

import com.even.tracker.data.db.TransactionDirection
import com.even.tracker.domain.parser.ParsedEvent
import kotlin.math.abs

/**
 * Lightweight projection of an existing transaction needed by [Deduplicator].
 * Keeps deduplication pure Kotlin with zero Room dependency.
 */
data class ExistingTransactionSnapshot(
    val transactionId: Long,
    val sourcePkg: String?,
    val notificationKey: String?,
    val direction: TransactionDirection,
    val amountPaise: Long,
    val merchantNorm: String,
    val refId: String?,
    val occurredAt: Long,
)

sealed class DedupDecision {
    /** Distinct real transaction — insert a new row. */
    data object InsertNew : DedupDecision()

    /** Re-post, delayed update, or cross-source match — link raw event to existing transaction. */
    data class MergeInto(
        val targetTransactionId: Long,
        val reason: MergeReason,
    ) : DedupDecision()
}

enum class MergeReason {
    SAME_REF_ID,
    SAME_NOTIFICATION_KEY,
    IDENTICAL_REPOST_TIGHT_WINDOW,
    CROSS_SOURCE_MATCH,
}

/**
 * Pure-Kotlin deduplication and re-post merge engine.
 *
 * Key guarantee:
 * - Same notificationKey re-post or matching UPI refId merges into 1 transaction.
 * - Two distinct same-source ₹20 chai payments 2 minutes apart (different notificationKeys,
 *   no shared refId) are preserved as 2 separate real transactions.
 * - Cross-source merge hook stays ready for any future [TransactionSourceAdapter].
 */
class Deduplicator(
    private val tightRepostWindowMillis: Long = 10_000L,      // 10s duplicate re-broadcast guard
    private val crossSourceWindowMillis: Long = 5 * 60_000L,  // 5m future cross-source match window
) {

    fun decide(
        incoming: ParsedEvent,
        candidates: List<ExistingTransactionSnapshot>,
    ): DedupDecision {
        // 1. Exact UPI refId/UTR match wins regardless of time window (handles delayed updates).
        if (!incoming.refId.isNullOrBlank()) {
            val refMatch = candidates.firstOrNull {
                !it.refId.isNullOrBlank() &&
                    it.refId.equals(incoming.refId, ignoreCase = true) &&
                    it.direction == incoming.direction &&
                    it.amountPaise == incoming.amountPaise
            }
            if (refMatch != null) {
                return DedupDecision.MergeInto(refMatch.transactionId, MergeReason.SAME_REF_ID)
            }
        }

        // 2. Android notification re-post/update for the exact same (sourcePkg, notificationKey).
        val keyMatch = candidates.firstOrNull {
            it.sourcePkg == incoming.sourcePkg &&
                it.notificationKey == incoming.notificationKey &&
                it.direction == incoming.direction &&
                it.amountPaise == incoming.amountPaise
        }
        if (keyMatch != null) {
            return DedupDecision.MergeInto(keyMatch.transactionId, MergeReason.SAME_NOTIFICATION_KEY)
        }

        // 3. Cross-source merge hook (e.g. future adapter + payment app within 5 min window).
        val crossSourceMatch = candidates.firstOrNull {
            it.sourcePkg != null &&
                it.sourcePkg != incoming.sourcePkg &&
                it.direction == incoming.direction &&
                it.amountPaise == incoming.amountPaise &&
                abs(it.occurredAt - incoming.occurredAt) <= crossSourceWindowMillis &&
                merchantsCompatible(it.merchantNorm, incoming.merchantNorm)
        }
        if (crossSourceMatch != null) {
            return DedupDecision.MergeInto(crossSourceMatch.transactionId, MergeReason.CROSS_SOURCE_MATCH)
        }

        // 4. Same-source near-instantaneous duplicate broadcast guard (<= 10s, identical merchant).
        //    Does NOT collapse two real ₹20 chai payments made minutes apart.
        val instantRepost = candidates.firstOrNull {
            it.sourcePkg == incoming.sourcePkg &&
                it.direction == incoming.direction &&
                it.amountPaise == incoming.amountPaise &&
                it.merchantNorm == incoming.merchantNorm &&
                it.refId == null && incoming.refId == null &&
                abs(it.occurredAt - incoming.occurredAt) <= tightRepostWindowMillis
        }
        if (instantRepost != null) {
            return DedupDecision.MergeInto(
                instantRepost.transactionId,
                MergeReason.IDENTICAL_REPOST_TIGHT_WINDOW,
            )
        }

        return DedupDecision.InsertNew
    }

    private fun merchantsCompatible(a: String, b: String): Boolean {
        if (a == "unknown" || b == "unknown") return true
        return a == b || a.contains(b) || b.contains(a)
    }
}
