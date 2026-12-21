package com.even.tracker.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY isDefault DESC, id ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY isDefault DESC, id ASC")
    suspend fun getAll(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefault(): AccountEntity?

    @Query("SELECT * FROM accounts WHERE type = :type LIMIT 1")
    suspend fun getFirstByType(type: AccountType): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(account: AccountEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(accounts: List<AccountEntity>): List<Long>

    @Update
    suspend fun update(account: AccountEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>): List<Long>
}

@Dao
interface RawEventDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(event: RawEventEntity): Long

    @Query("SELECT * FROM raw_events WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): RawEventEntity?

    @Query("SELECT * FROM raw_events WHERE notificationKey = :key AND sourcePkg = :pkg ORDER BY postedAt DESC LIMIT 1")
    suspend fun findLatestByKey(pkg: String, key: String): RawEventEntity?

    @Query("SELECT * FROM raw_events WHERE status = :status ORDER BY postedAt ASC")
    suspend fun getByStatus(status: RawEventStatus): List<RawEventEntity>

    @Query("UPDATE raw_events SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: RawEventStatus)
}

data class TransactionSourceSummary(
    val transactionId: Long,
    val sourcePkg: String?,
    val notificationKey: String?,
    val direction: TransactionDirection,
    val amountPaise: Long,
    val merchantNorm: String,
    val refId: String?,
    val occurredAt: Long,
)

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions WHERE status != 'DELETED' ORDER BY occurredAt DESC, id DESC")
    fun observeActive(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status != 'DELETED' AND accountId = :accountId ORDER BY occurredAt DESC, id DESC")
    fun observeByAccount(accountId: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE status = 'NEEDS_REVIEW' ORDER BY occurredAt DESC")
    fun observeNeedsReview(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE refId = :refId AND status != 'DELETED' LIMIT 1")
    suspend fun findByRefId(refId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE accountId = :accountId AND status NOT IN ('IGNORED', 'DELETED') AND occurredAt >= :sinceMillis ORDER BY occurredAt ASC")
    suspend fun getForBalanceSince(accountId: Long, sinceMillis: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE occurredAt BETWEEN :fromMillis AND :toMillis AND status != 'DELETED' ORDER BY occurredAt DESC")
    suspend fun getBetween(fromMillis: Long, toMillis: Long): List<TransactionEntity>

    @Query(
        """
        SELECT t.id AS transactionId,
               r.sourcePkg AS sourcePkg,
               r.notificationKey AS notificationKey,
               t.direction AS direction,
               t.amountPaise AS amountPaise,
               t.merchantNorm AS merchantNorm,
               t.refId AS refId,
               t.occurredAt AS occurredAt
        FROM transactions t
        LEFT JOIN transaction_sources ts ON ts.transactionId = t.id
        LEFT JOIN raw_events r ON r.id = ts.rawEventId
        WHERE t.occurredAt BETWEEN :fromMillis AND :toMillis
          AND t.status != 'DELETED'
        ORDER BY t.occurredAt DESC
        """
    )
    suspend fun getSourceSummariesBetween(fromMillis: Long, toMillis: Long): List<TransactionSourceSummary>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkSource(crossRef: TransactionSourceCrossRef)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: TransactionStatus)

    @Query("UPDATE transactions SET categoryId = :categoryId WHERE id = :id")
    suspend fun updateCategory(id: Long, categoryId: Long?)
}

@Dao
interface BalanceSnapshotDao {
    @Query("SELECT * FROM balance_snapshots WHERE accountId = :accountId ORDER BY capturedAt DESC, id DESC LIMIT 1")
    suspend fun getLatestForAccount(accountId: Long): BalanceSnapshotEntity?

    @Query("SELECT * FROM balance_snapshots WHERE accountId = :accountId ORDER BY capturedAt DESC, id DESC")
    fun observeForAccount(accountId: Long): Flow<List<BalanceSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(snapshot: BalanceSnapshotEntity): Long
}
