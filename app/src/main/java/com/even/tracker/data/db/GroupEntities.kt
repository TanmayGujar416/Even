package com.even.tracker.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

enum class ParticipantType {
    SELF,
    APP_USER,
    EXTERNAL, // Friends without Even installed (e.g. iPhone users)
}

enum class NotifyChannel {
    SHARE_SHEET,
    WHATSAPP,
    SMS_LINK, // Outbound ACTION_SENDTO smsto: intent only — zero SMS permissions!
    WEB_PUSH, // Reserved for optional future Tier 2 relay backend
}

enum class SplitMode {
    EQUAL,
    PERCENT,
    EXACT,
    SHARES,
}

enum class SplitStatus {
    OWED,
    SETTLED,
    EXCLUDED,
    DISPUTED,
}

@Entity(
    tableName = "groups",
    indices = [Index(value = ["groupToken"], unique = true)],
)
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val groupToken: String, // Stable token for offline snapshot / optional future relay
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "group_members",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["groupId"])],
)
data class GroupMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val groupId: Long,
    val displayName: String,
    val participantType: ParticipantType = ParticipantType.EXTERNAL,
    val phone: String? = null,
    val upiId: String? = null,
    val email: String? = null,
    val notifyChannel: NotifyChannel = NotifyChannel.SHARE_SHEET,
    val externalToken: String? = null, // Stable token for optional future relay
    val lastRemindedAt: Long? = null,
)

@Entity(
    tableName = "splits",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = GroupMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = GroupMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["paidByMemberId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["memberId"]),
        Index(value = ["paidByMemberId"]),
        Index(value = ["transactionId"]),
    ],
)
data class SplitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val transactionId: Long? = null, // Nullable so expenses paid by EXTERNAL friends are supported
    val paidByMemberId: Long,
    val groupId: Long,
    val memberId: Long,
    val mode: SplitMode,
    val sharePaise: Long,
    val status: SplitStatus = SplitStatus.OWED,
    val label: String = "",
    val occurredAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "settlements",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = GroupMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromMemberId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = GroupMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["toMemberId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["fromMemberId"]),
        Index(value = ["toMemberId"]),
    ],
)
data class SettlementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val groupId: Long,
    val fromMemberId: Long,
    val toMemberId: Long,
    val amountPaise: Long,
    val settledAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "recurring_templates",
    foreignKeys = [
        ForeignKey(
            entity = GroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["groupId"])],
)
data class RecurringTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val groupId: Long? = null,
    val name: String,
    val amountPaise: Long,
    val dayOfMonth: Int,
)

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups ORDER BY createdAt DESC")
    fun observeGroups(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groups ORDER BY createdAt DESC")
    suspend fun getAllGroups(): List<GroupEntity>

    @Query("SELECT * FROM groups WHERE id = :id LIMIT 1")
    suspend fun getGroupById(id: Long): GroupEntity?

    @Update
    suspend fun updateGroup(group: GroupEntity)

    @Query("DELETE FROM groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Query("SELECT * FROM group_members WHERE groupId = :groupId ORDER BY id ASC")
    fun observeMembers(groupId: Long): Flow<List<GroupMemberEntity>>

    @Query("SELECT * FROM group_members WHERE groupId = :groupId ORDER BY id ASC")
    suspend fun getMembers(groupId: Long): List<GroupMemberEntity>

    @Query("DELETE FROM group_members WHERE id = :memberId")
    suspend fun deleteMember(memberId: Long)

    @Query("SELECT COUNT(*) FROM splits WHERE memberId = :memberId OR paidByMemberId = :memberId")
    suspend fun countSplitsForMember(memberId: Long): Int

    @Query("SELECT COUNT(*) FROM settlements WHERE fromMemberId = :memberId OR toMemberId = :memberId")
    suspend fun countSettlementsForMember(memberId: Long): Int

    @Query("SELECT * FROM splits WHERE groupId = :groupId ORDER BY occurredAt DESC")
    fun observeSplits(groupId: Long): Flow<List<SplitEntity>>

    @Query("SELECT * FROM splits WHERE groupId = :groupId")
    suspend fun getSplits(groupId: Long): List<SplitEntity>

    @Query("SELECT COUNT(*) FROM splits")
    fun observeAllSplitsCount(): Flow<Int>

    @Query("SELECT * FROM settlements WHERE groupId = :groupId ORDER BY settledAt DESC")
    suspend fun getSettlements(groupId: Long): List<SettlementEntity>

    @Query("SELECT COUNT(*) FROM settlements")
    fun observeAllSettlementsCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGroup(group: GroupEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMember(member: GroupMemberEntity): Long

    @Update
    suspend fun updateMember(member: GroupMemberEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSplits(splits: List<SplitEntity>)

    @Query("DELETE FROM splits WHERE id IN (:splitIds)")
    suspend fun deleteSplitsByIds(splitIds: List<Long>)

    @Query("UPDATE splits SET status = :status WHERE id = :splitId")
    suspend fun updateSplitStatus(splitId: Long, status: SplitStatus)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSettlement(settlement: SettlementEntity): Long

    @Query("DELETE FROM settlements WHERE id = :settlementId")
    suspend fun deleteSettlement(settlementId: Long)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertRecurringTemplate(template: RecurringTemplateEntity): Long

    @Query("SELECT * FROM recurring_templates WHERE groupId = :groupId")
    suspend fun getRecurringTemplates(groupId: Long): List<RecurringTemplateEntity>

    @Query("DELETE FROM recurring_templates WHERE id = :id")
    suspend fun deleteRecurringTemplate(id: Long)
}
