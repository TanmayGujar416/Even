package com.even.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class EvenTypeConverters {
    @TypeConverter fun fromAccountType(value: AccountType): String = value.name
    @TypeConverter fun toAccountType(value: String): AccountType = AccountType.valueOf(value)

    @TypeConverter fun fromRawEventStatus(value: RawEventStatus): String = value.name
    @TypeConverter fun toRawEventStatus(value: String): RawEventStatus = RawEventStatus.valueOf(value)

    @TypeConverter fun fromDirection(value: TransactionDirection): String = value.name
    @TypeConverter fun toDirection(value: String): TransactionDirection = TransactionDirection.valueOf(value)

    @TypeConverter fun fromSourceKind(value: TransactionSourceKind): String = value.name
    @TypeConverter fun toSourceKind(value: String): TransactionSourceKind = TransactionSourceKind.valueOf(value)

    @TypeConverter fun fromTxStatus(value: TransactionStatus): String = value.name
    @TypeConverter fun toTxStatus(value: String): TransactionStatus = TransactionStatus.valueOf(value)

    @TypeConverter fun fromSnapshotOrigin(value: SnapshotOrigin): String = value.name
    @TypeConverter fun toSnapshotOrigin(value: String): SnapshotOrigin = SnapshotOrigin.valueOf(value)

    @TypeConverter fun fromParticipantType(value: ParticipantType): String = value.name
    @TypeConverter fun toParticipantType(value: String): ParticipantType = ParticipantType.valueOf(value)

    @TypeConverter fun fromNotifyChannel(value: NotifyChannel): String = value.name
    @TypeConverter fun toNotifyChannel(value: String): NotifyChannel = NotifyChannel.valueOf(value)

    @TypeConverter fun fromSplitMode(value: SplitMode): String = value.name
    @TypeConverter fun toSplitMode(value: String): SplitMode = SplitMode.valueOf(value)

    @TypeConverter fun fromSplitStatus(value: SplitStatus): String = value.name
    @TypeConverter fun toSplitStatus(value: String): SplitStatus = SplitStatus.valueOf(value)
}

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        RawEventEntity::class,
        TransactionEntity::class,
        TransactionSourceCrossRef::class,
        BalanceSnapshotEntity::class,
        LearnedRuleEntity::class,
        GroupEntity::class,
        GroupMemberEntity::class,
        SplitEntity::class,
        SettlementEntity::class,
        RecurringTemplateEntity::class,
        BudgetEntity::class,
        GoalEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
@TypeConverters(EvenTypeConverters::class)
abstract class EvenDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun rawEventDao(): RawEventDao
    abstract fun transactionDao(): TransactionDao
    abstract fun balanceSnapshotDao(): BalanceSnapshotDao
    abstract fun learnedRuleDao(): LearnedRuleDao
    abstract fun groupDao(): GroupDao
    abstract fun wowDao(): WowDao

    companion object {
        private const val DB_NAME = "even.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `learned_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `merchantNorm` TEXT NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `hitCount` INTEGER NOT NULL,
                        `priority` REAL NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_learned_rules_merchantNorm` ON `learned_rules` (`merchantNorm`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_learned_rules_categoryId` ON `learned_rules` (`categoryId`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `groups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `groupToken` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_groups_groupToken` ON `groups` (`groupToken`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `group_members` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `groupId` INTEGER NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `participantType` TEXT NOT NULL,
                        `phone` TEXT,
                        `upiId` TEXT,
                        `email` TEXT,
                        `notifyChannel` TEXT NOT NULL,
                        `externalToken` TEXT,
                        `lastRemindedAt` INTEGER,
                        FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_group_members_groupId` ON `group_members` (`groupId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `splits` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `transactionId` INTEGER,
                        `paidByMemberId` INTEGER NOT NULL,
                        `groupId` INTEGER NOT NULL,
                        `memberId` INTEGER NOT NULL,
                        `mode` TEXT NOT NULL,
                        `sharePaise` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `label` TEXT NOT NULL,
                        `occurredAt` INTEGER NOT NULL,
                        FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`memberId`) REFERENCES `group_members`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`paidByMemberId`) REFERENCES `group_members`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_groupId` ON `splits` (`groupId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_memberId` ON `splits` (`memberId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_paidByMemberId` ON `splits` (`paidByMemberId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_splits_transactionId` ON `splits` (`transactionId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `settlements` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `groupId` INTEGER NOT NULL,
                        `fromMemberId` INTEGER NOT NULL,
                        `toMemberId` INTEGER NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `settledAt` INTEGER NOT NULL,
                        FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`fromMemberId`) REFERENCES `group_members`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`toMemberId`) REFERENCES `group_members`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_groupId` ON `settlements` (`groupId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_fromMemberId` ON `settlements` (`fromMemberId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_settlements_toMemberId` ON `settlements` (`toMemberId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_templates` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `groupId` INTEGER,
                        `name` TEXT NOT NULL,
                        `amountPaise` INTEGER NOT NULL,
                        `dayOfMonth` INTEGER NOT NULL,
                        FOREIGN KEY(`groupId`) REFERENCES `groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_templates_groupId` ON `recurring_templates` (`groupId`)")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `budgets` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `categoryId` INTEGER NOT NULL,
                        `monthlyLimitPaise` INTEGER NOT NULL,
                        `warnAtPercent` INTEGER NOT NULL,
                        FOREIGN KEY(`categoryId`) REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budgets_categoryId` ON `budgets` (`categoryId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `goals` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `targetPaise` INTEGER NOT NULL,
                        `savedPaise` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val DEFAULT_CATEGORIES = listOf(
            CategoryEntity(name = "Food", iconKey = "restaurant"),
            CategoryEntity(name = "Travel", iconKey = "directions_bus"),
            CategoryEntity(name = "Kirana", iconKey = "shopping_basket"),
            CategoryEntity(name = "Recharge", iconKey = "smartphone"),
            CategoryEntity(name = "Bills", iconKey = "receipt_long"),
            CategoryEntity(name = "Entertainment", iconKey = "movie"),
            CategoryEntity(name = "Rent", iconKey = "home"),
            CategoryEntity(name = "Income", iconKey = "arrow_downward"),
            CategoryEntity(name = "Transfer", iconKey = "swap_horiz"),
            CategoryEntity(name = "Other", iconKey = "label"),
        )

        val DEFAULT_ACCOUNTS = listOf(
            AccountEntity(name = "Primary", type = AccountType.BANK, isDefault = true),
            AccountEntity(name = "Cash", type = AccountType.CASH),
            AccountEntity(name = "Wallet", type = AccountType.WALLET),
        )

        @Volatile
        private var instance: EvenDatabase? = null

        fun getInstance(context: Context): EvenDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext).also { instance = it }
            }
        }

        private fun buildDatabase(context: Context): EvenDatabase {
            return Room.databaseBuilder(context, EvenDatabase::class.java, DB_NAME)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        // Seed synchronously inside onCreate to prevent first-launch duplicate rows.
                        DEFAULT_CATEGORIES.forEach { cat ->
                            db.execSQL(
                                "INSERT OR IGNORE INTO categories (name, iconKey, isSystem) VALUES (?, ?, ?)",
                                arrayOf<Any>(cat.name, cat.iconKey, if (cat.isSystem) 1 else 0),
                            )
                        }
                        DEFAULT_ACCOUNTS.forEach { acc ->
                            db.execSQL(
                                "INSERT OR IGNORE INTO accounts (name, type, openingBalancePaise, cachedBalancePaise, lastVerifiedAt, isDefault) VALUES (?, ?, ?, ?, ?, ?)",
                                arrayOf<Any?>(acc.name, acc.type.name, acc.openingBalancePaise, acc.cachedBalancePaise, acc.lastVerifiedAt, if (acc.isDefault) 1 else 0),
                            )
                        }
                    }
                })
                .build()
        }
    }
}
