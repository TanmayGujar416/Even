package com.even.tracker.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Learned merchant -> category mapping saved whenever the user corrects a category once.
 * Example: "sharma kirana" -> Kirana (priority boosts with each confirmation).
 */
@Entity(
    tableName = "learned_rules",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["merchantNorm"], unique = true),
        Index(value = ["categoryId"]),
    ],
)
data class LearnedRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val merchantNorm: String,
    val categoryId: Long,
    val hitCount: Int = 1,
    val priority: Float = 1.0f,
    val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface LearnedRuleDao {
    @Query("SELECT * FROM learned_rules ORDER BY priority DESC, hitCount DESC")
    fun observeAll(): Flow<List<LearnedRuleEntity>>

    @Query("SELECT * FROM learned_rules")
    suspend fun getAll(): List<LearnedRuleEntity>

    @Query("SELECT * FROM learned_rules WHERE merchantNorm = :merchantNorm LIMIT 1")
    suspend fun findByMerchant(merchantNorm: String): LearnedRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: LearnedRuleEntity): Long
}
