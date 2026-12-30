package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ShopDao {
    @Query("SELECT * FROM shops ORDER BY isHostShop DESC, CASE status WHEN 'active' THEN 0 WHEN 'paused' THEN 1 ELSE 2 END, rating DESC")
    fun observeAllShops(): Flow<List<ShopEntity>>

    @Query("SELECT * FROM shops WHERE id = :id LIMIT 1")
    suspend fun getShopById(id: String): ShopEntity?

    @Query("SELECT * FROM shops WHERE isHostShop = 1 LIMIT 1")
    suspend fun getHostShop(): ShopEntity?

    @Query("SELECT COUNT(*) FROM shops")
    suspend fun countShops(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShop(shop: ShopEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(shops: List<ShopEntity>)

    @Update
    suspend fun updateShop(shop: ShopEntity)

    @Query("UPDATE shops SET rating = :rating, reviewCount = :count WHERE id = :shopId")
    suspend fun updateRating(shopId: String, rating: Double, count: Int)

    @Query("DELETE FROM shops")
    suspend fun clearAll()
}

@Dao
interface OrderDao {
    @Query("SELECT * FROM print_orders ORDER BY createdAtMillis DESC")
    fun observeAllOrders(): Flow<List<OrderEntity>>

    @Query("SELECT * FROM print_orders ORDER BY createdAtMillis DESC")
    suspend fun getAllOrdersSnapshot(): List<OrderEntity>

    @Query("SELECT * FROM print_orders WHERE id = :id LIMIT 1")
    suspend fun getOrderById(id: String): OrderEntity?

    @Query("SELECT * FROM print_orders WHERE pickupCode = :code ORDER BY createdAtMillis DESC LIMIT 1")
    suspend fun getOrderByPickupCode(code: String): OrderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOrder(order: OrderEntity)

    @Query("UPDATE print_orders SET status = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE print_orders SET folderTag = :folderTag, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateFolderTag(id: String, folderTag: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE print_orders SET paymentStatus = :paymentStatus, paymentMethod = :paymentMethod, status = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun markPaidAndComplete(
        id: String,
        paymentMethod: String,
        paymentStatus: String,
        status: String,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE print_orders SET total = :total, shopPayout = :payout, platformFee = :fee, quoteEta = :eta, quoteNote = :note, status = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun applyQuote(
        id: String,
        total: Double,
        payout: Double,
        fee: Double,
        eta: String,
        note: String,
        status: String,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE print_orders SET proofImagePath = :proofPath, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateProofImage(id: String, proofPath: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE print_orders SET ratingGiven = :rating, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun markRated(id: String, rating: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE print_orders SET commissionSettled = 1, updatedAtMillis = :updatedAt WHERE shopId = :shopId AND status = 'completed'")
    suspend fun settleShopOrders(shopId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE print_orders SET paymentProofRef = :ref, paymentProofStatus = :status, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updatePaymentProof(id: String, ref: String, status: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE print_orders SET reprintCount = reprintCount + 1, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun incrementReprintCount(id: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM print_orders WHERE id = :id")
    suspend fun deleteOrder(id: String)

    @Query("DELETE FROM print_orders")
    suspend fun clearAll()
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY createdAtMillis DESC")
    fun observeAllExpenses(): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    @Query("DELETE FROM expenses")
    suspend fun clearAll()
}

@Dao
interface CashSaleDao {
    @Query("SELECT * FROM cash_sales ORDER BY createdAtMillis DESC")
    fun observeAllCashSales(): Flow<List<CashSaleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashSale(sale: CashSaleEntity)

    @Query("DELETE FROM cash_sales WHERE id = :id")
    suspend fun deleteCashSaleById(id: Long)

    @Query("DELETE FROM cash_sales")
    suspend fun clearAll()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM order_messages WHERE orderId = :orderId ORDER BY createdAtMillis ASC")
    fun observeMessagesForOrder(orderId: String): Flow<List<OrderMessageEntity>>

    @Query("SELECT * FROM order_messages WHERE orderId = :orderId ORDER BY createdAtMillis ASC")
    suspend fun getMessagesForOrder(orderId: String): List<OrderMessageEntity>

    @Query("SELECT orderId, COUNT(*) as cnt FROM order_messages GROUP BY orderId")
    suspend fun getMessageCounts(): List<OrderMessageCountRow>

    @Query("SELECT orderId, COUNT(*) as cnt FROM order_messages GROUP BY orderId")
    fun observeMessageCounts(): Flow<List<OrderMessageCountRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(msg: OrderMessageEntity)

    @Query("DELETE FROM order_messages")
    suspend fun clearAll()
}

data class OrderMessageCountRow(
    val orderId: String,
    val cnt: Int,
)

@Dao
interface ReviewDao {
    @Query("SELECT * FROM order_reviews WHERE shopId = :shopId ORDER BY createdAtMillis DESC")
    suspend fun getReviewsForShop(shopId: String): List<OrderReviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReview(review: OrderReviewEntity)
}

@Dao
interface PlatformConfigDao {
    @Query("SELECT * FROM platform_config WHERE id = 1 LIMIT 1")
    fun observeConfig(): Flow<PlatformConfigEntity?>

    @Query("SELECT * FROM platform_config WHERE id = 1 LIMIT 1")
    suspend fun getConfig(): PlatformConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: PlatformConfigEntity)
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM commission_ledger ORDER BY createdAtMillis DESC")
    fun observeAllEntries(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT COUNT(*) FROM commission_ledger WHERE orderId = :orderId")
    suspend fun countForOrder(orderId: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: LedgerEntryEntity)

    @Query("UPDATE commission_ledger SET settled = 1 WHERE shopId = :shopId")
    suspend fun settleByShop(shopId: String)

    @Query("DELETE FROM commission_ledger")
    suspend fun clearAll()
}

@Dao
interface SupplyDao {
    @Query("SELECT * FROM supply_items ORDER BY (quantity <= lowThreshold) DESC, name ASC")
    fun observeAll(): Flow<List<SupplyItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: SupplyItemEntity): Long

    @Query("UPDATE supply_items SET quantity = :quantity, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateQuantity(id: Long, quantity: Double, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM supply_items WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface B2bWalletDao {
    @Query("SELECT * FROM b2b_wallets ORDER BY orgName ASC")
    fun observeAll(): Flow<List<B2bWalletEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(wallet: B2bWalletEntity): Long

    @Query("UPDATE b2b_wallets SET balanceZmw = :balanceZmw, pageCredits = :pageCredits, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun updateBalance(id: Long, balanceZmw: Double, pageCredits: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM b2b_wallets WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface PrintPresetDao {
    @Query("SELECT * FROM print_presets ORDER BY updatedAtMillis DESC")
    fun observeAll(): Flow<List<PrintPresetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: PrintPresetEntity): Long

    @Query("DELETE FROM print_presets WHERE id = :id")
    suspend fun deleteById(id: Long)
}
