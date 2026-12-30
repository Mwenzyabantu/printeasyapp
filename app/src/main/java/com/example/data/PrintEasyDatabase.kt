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
        SupplyItemEntity::class,
        B2bWalletEntity::class,
        PrintPresetEntity::class,
    ],
    version = 6,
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
    abstract fun supplyDao(): SupplyDao
    abstract fun b2bWalletDao(): B2bWalletDao
    abstract fun printPresetDao(): PrintPresetDao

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

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE shops ADD COLUMN subscriptionStatus TEXT NOT NULL DEFAULT 'trial'")
                db.execSQL("ALTER TABLE shops ADD COLUMN subscriptionExpiresAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE shops ADD COLUMN moderationStatus TEXT NOT NULL DEFAULT 'active'")
                db.execSQL("ALTER TABLE print_orders ADD COLUMN paymentProofRef TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE print_orders ADD COLUMN paymentProofStatus TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE print_orders ADD COLUMN reprintCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE platform_config ADD COLUMN starterMonthlyZmw REAL NOT NULL DEFAULT 75.0")
                db.execSQL("ALTER TABLE platform_config ADD COLUMN growthMonthlyZmw REAL NOT NULL DEFAULT 150.0")
                db.execSQL("ALTER TABLE platform_config ADD COLUMN proMonthlyZmw REAL NOT NULL DEFAULT 290.0")
                db.execSQL("ALTER TABLE platform_config ADD COLUMN trialDays INTEGER NOT NULL DEFAULT 14")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS supply_items (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        category TEXT NOT NULL,
                        quantity REAL NOT NULL,
                        unit TEXT NOT NULL,
                        lowThreshold REAL NOT NULL,
                        unitCostZmw REAL NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS b2b_wallets (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        orgName TEXT NOT NULL,
                        contactName TEXT NOT NULL,
                        phone TEXT NOT NULL,
                        balanceZmw REAL NOT NULL,
                        pageCredits INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS print_presets (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL,
                        bwPages INTEGER NOT NULL,
                        colorPages INTEGER NOT NULL,
                        copies INTEGER NOT NULL,
                        staple INTEGER NOT NULL,
                        binding INTEGER NOT NULL,
                        lamination INTEGER NOT NULL,
                        deliveryMethod TEXT NOT NULL,
                        paymentMethod TEXT NOT NULL,
                        urgency TEXT NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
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
                    .addMigrations(MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
