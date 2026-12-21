package com.even.tracker.domain.parser

import com.even.tracker.data.db.TransactionDirection

/**
 * Raw notification snapshot passed into the parser registry.
 * Pure Kotlin so it runs identically in live NotificationListenerService and JUnit tests.
 */
data class RawNotificationInput(
    val sourcePkg: String,
    val notificationKey: String,
    val title: String,
    val body: String,
    val postedAt: Long,
)

/**
 * Structured transaction extracted from a payment-app notification.
 * Strictly payment apps only in V1 (no SMS fields).
 */
data class ParsedEvent(
    val sourcePkg: String,
    val notificationKey: String,
    val direction: TransactionDirection,
    val amountPaise: Long,
    val merchantRaw: String,
    val merchantNorm: String,
    val refId: String? = null,
    val occurredAt: Long,
    val ruleId: String,
)

data class ParserRule(
    val id: String,
    val sourcePkg: String,
    val direction: TransactionDirection,
    val pattern: String,
    val amountGroup: Int = 1,
    val merchantGroup: Int? = null,
    val refIdGroup: Int? = null,
)
