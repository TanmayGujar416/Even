package com.even.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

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
            lateinit var db: EvenDatabase
            db = Room.databaseBuilder(context, EvenDatabase::class.java, DB_NAME)
                .addCallback(object : Callback() {
                    override fun onCreate(sqliteDb: SupportSQLiteDatabase) {
                        super.onCreate(sqliteDb)
                        CoroutineScope(Dispatchers.IO).launch {
                            db.categoryDao().insertAll(DEFAULT_CATEGORIES)
                            db.accountDao().insertAll(DEFAULT_ACCOUNTS)
                        }
                    }
                })
                .build()
            return db
        }
    }
}
