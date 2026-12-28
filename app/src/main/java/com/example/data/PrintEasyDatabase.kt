package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ShopEntity::class,
        OrderEntity::class,
        ExpenseEntity::class,
        CashSaleEntity::class,
        OrderMessageEntity::class,
        OrderReviewEntity::class,
        PlatformConfigEntity::class,
        LedgerEntryEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class PrintEasyDatabase : RoomDatabase() {

    abstract fun shopDao(): ShopDao
    abstract fun orderDao(): OrderDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun cashSaleDao(): CashSaleDao
    abstract fun messageDao(): MessageDao
    abstract fun reviewDao(): ReviewDao
    abstract fun platformConfigDao(): PlatformConfigDao
    abstract fun ledgerDao(): LedgerDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN landmarkDirections TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN logoBase64 TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var instance: PrintEasyDatabase? = null

        fun getInstance(context: Context): PrintEasyDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PrintEasyDatabase::class.java,
                    "print_easy.db",
                )
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
