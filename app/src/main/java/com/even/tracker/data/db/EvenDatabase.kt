package com.even.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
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
}

@Database(
    entities = [
        AccountEntity::class,
        CategoryEntity::class,
        RawEventEntity::class,
        TransactionEntity::class,
        TransactionSourceCrossRef::class,
        BalanceSnapshotEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(EvenTypeConverters::class)
abstract class EvenDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun categoryDao(): CategoryDao
    abstract fun rawEventDao(): RawEventDao
    abstract fun transactionDao(): TransactionDao
    abstract fun balanceSnapshotDao(): BalanceSnapshotDao

    companion object {
        private const val DB_NAME = "even.db"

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
