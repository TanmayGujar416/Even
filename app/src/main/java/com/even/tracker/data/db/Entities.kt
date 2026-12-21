package com.even.tracker.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AccountType {
    BANK,
    CASH,
    WALLET,
    CREDIT_CARD, // Tracked as positive owed liability, excluded from spendable cash.
}

enum class RawEventStatus {
    PARSED,
    IGNORED,
    FAILED,
    DUPLICATE,
}

enum class TransactionDirection {
    DEBIT,
    CREDIT,
    TRANSFER, // Internal self-transfer (e.g. Primary -> Cash); excluded from spend totals.
    ADJUSTMENT, // Explicit user balance correction from Daily Review / Sync Balance.
}

enum class TransactionSourceKind {
    AUTO,
    VOICE,
    MANUAL,
    RECURRING,
}

enum class TransactionStatus {
    AUTO_FILED,
    NEEDS_REVIEW,
    VERIFIED,
    IGNORED,
    DELETED,
}

enum class SnapshotOrigin {
    OPENING,
    USER_VERIFIED,
}

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val type: AccountType,
    val openingBalancePaise: Long? = null,
    val cachedBalancePaise: Long = 0L,
    val lastVerifiedAt: Long? = null,
    val isDefault: Boolean = false,
)

@Entity(
    tableName = "categories",
    indices = [Index(value = ["name"], unique = true)],
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val iconKey: String,
    val isSystem: Boolean = true,
)

@Entity(
    tableName = "raw_events",
    indices = [Index(value = ["sourcePkg", "notificationKey", "postedAt"])],
)
data class RawEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourcePkg: String,
    val notificationKey: String,
    val title: String,
    val body: String,
    val postedAt: Long,
    val status: RawEventStatus = RawEventStatus.PARSED,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["accountId"]),
        Index(value = ["categoryId"]),
        Index(value = ["occurredAt"]),
        Index(value = ["refId"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val categoryId: Long? = null,
    val direction: TransactionDirection,
    val amountPaise: Long,
    val merchantRaw: String,
    val merchantNorm: String,
    val refId: String? = null,
    val occurredAt: Long,
    val confidence: Float,
    val sourceKind: TransactionSourceKind,
    val status: TransactionStatus,
    val note: String? = null,
)

@Entity(
    tableName = "transaction_sources",
    primaryKeys = ["transactionId", "rawEventId"],
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = RawEventEntity::class,
            parentColumns = ["id"],
            childColumns = ["rawEventId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["rawEventId"])],
)
data class TransactionSourceCrossRef(
    val transactionId: Long,
    val rawEventId: Long,
)

@Entity(
    tableName = "balance_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["accountId", "capturedAt"])],
)
data class BalanceSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val accountId: Long,
    val balancePaise: Long,
    val origin: SnapshotOrigin,
    val driftPaise: Long = 0L,
    val capturedAt: Long,
)
