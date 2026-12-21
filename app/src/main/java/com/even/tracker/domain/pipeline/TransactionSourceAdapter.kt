package com.even.tracker.domain.pipeline

import com.even.tracker.domain.parser.RawNotificationInput

/**
 * Seam for any future transaction source adapter.
 * V1 ships strictly with [EvenNotificationListenerService] (payment apps only, zero SMS).
 */
interface TransactionSourceAdapter {
    val adapterId: String
    suspend fun ingest(input: RawNotificationInput): PipelineResult
}

sealed class PipelineResult {
    data object DroppedNotAllowlisted : PipelineResult()
    data class IgnoredUnparsed(val rawEventId: Long) : PipelineResult()
    data class Merged(val transactionId: Long, val rawEventId: Long) : PipelineResult()
    data class Created(val transactionId: Long, val rawEventId: Long) : PipelineResult()
}
