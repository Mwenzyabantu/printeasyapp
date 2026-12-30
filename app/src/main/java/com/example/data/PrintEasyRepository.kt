package com.example.data

import android.content.Context
import com.example.domain.DeliveryMethod
import com.example.domain.DocumentAnalysisResult
import com.example.domain.DocumentAnalyzer
import com.example.domain.FinishingSelection
import com.example.domain.OrderStatus
import com.example.domain.PricingEngine
import com.example.domain.SubscriptionPlan
import com.example.domain.UrgencyTier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import java.util.UUID
import kotlin.random.Random

/**
 * Single source of truth for the Print Easy Shop Owner app.
 * Manages shop profile/map pin, orders & physical folder tags, expenses,
 * walk-in cash sales, uploaded print files, and chat messages.
 */
class PrintEasyRepository(
    private val context: Context,
    private val database: PrintEasyDatabase = PrintEasyDatabase.getInstance(context),
) {
    private val shopDao = database.shopDao()
    private val orderDao = database.orderDao()
    private val expenseDao = database.expenseDao()
    private val cashSaleDao = database.cashSaleDao()
    private val messageDao = database.messageDao()
    private val configDao = database.platformConfigDao()
    private val ledgerDao = database.ledgerDao()
    private val supplyDao = database.supplyDao()
    private val b2bWalletDao = database.b2bWalletDao()
    private val printPresetDao = database.printPresetDao()

    val shops: Flow<List<ShopEntity>> = shopDao.observeAllShops()
    val orders: Flow<List<OrderEntity>> = orderDao.observeAllOrders()
    val expenses: Flow<List<ExpenseEntity>> = expenseDao.observeAllExpenses()
    val cashSales: Flow<List<CashSaleEntity>> = cashSaleDao.observeAllCashSales()
    val supplies: Flow<List<SupplyItemEntity>> = supplyDao.observeAll()
    val b2bWallets: Flow<List<B2bWalletEntity>> = b2bWalletDao.observeAll()
    val printPresets: Flow<List<PrintPresetEntity>> = printPresetDao.observeAll()
    val platformConfig: Flow<PlatformConfigEntity> = configDao.observeConfig().map {
        it ?: PlatformConfigEntity()
    }

    fun observeMessages(orderId: String): Flow<List<OrderMessageEntity>> =
        messageDao.observeMessagesForOrder(orderId)

    val messageCounts: Flow<Map<String, Int>> = messageDao.observeMessageCounts().map { rows ->
        rows.associate { it.orderId to it.cnt }
    }

    suspend fun ensureSeeded() {
        if (configDao.getConfig() == null) {
            configDao.upsertConfig(PlatformConfigEntity())
        }
        if (shopDao.countShops() == 0) {
            shopDao.upsertShop(defaultHostShop())
        } else {
            val host = shopDao.getHostShop()
            if (host != null) {
                val resolved = resolveOnlineWebBaseUrl(host.onlineWebBaseUrl)
                if (resolved != host.onlineWebBaseUrl) {
                    shopDao.upsertShop(host.copy(onlineWebBaseUrl = resolved, updatedAtMillis = System.currentTimeMillis()))
                }
            }
        }
    }

    suspend fun getHostShop(): ShopEntity {
        ensureSeeded()
        val host = shopDao.getHostShop() ?: defaultHostShop()
        val resolved = resolveOnlineWebBaseUrl(host.onlineWebBaseUrl)
        return if (resolved != host.onlineWebBaseUrl) host.copy(onlineWebBaseUrl = resolved) else host
    }

    suspend fun getPlatformConfig(): PlatformConfigEntity {
        ensureSeeded()
        return configDao.getConfig() ?: PlatformConfigEntity()
    }

    suspend fun saveShop(shop: ShopEntity) {
        shopDao.upsertShop(
            shop.copy(
                onlineWebBaseUrl = resolveOnlineWebBaseUrl(shop.onlineWebBaseUrl),
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun savePlatformConfig(config: PlatformConfigEntity) {
        configDao.upsertConfig(config)
    }

    suspend fun createOrder(
        shop: ShopEntity,
        customerName: String,
        source: String,
        analysis: DocumentAnalysisResult?,
        fallbackFileName: String,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        deliveryAddress: String,
        distanceKm: Double,
        urgency: UrgencyTier,
        paymentMethod: String,
        note: String = "",
        folderTag: String = "",
    ): OrderEntity {
        val cfg = getPlatformConfig()
        val breakdown = PricingEngine.calculate(
            pricing = shop.toPricing(cfg.defaultCommissionPercent, cfg.flatServiceFeeZmw),
            bwPages = bwPages,
            colorPages = colorPages,
            copies = copies,
            finishing = finishing,
            deliveryMethod = deliveryMethod,
            distanceKm = distanceKm,
            urgency = urgency,
        )

        val pickupCode = generateUniquePickupCode()
        val orderId = "PE-$pickupCode-${UUID.randomUUID().toString().take(3).uppercase()}"
        val safeTotalPages = (bwPages + colorPages).coerceAtLeast(1)

        val order = OrderEntity(
            id = orderId,
            shopId = shop.id,
            shopName = shop.name,
            customerName = customerName.trim().ifEmpty { "Walk-in Customer" },
            source = source,
            status = OrderStatus.REQUESTED.key,
            fileName = analysis?.displayFileName ?: fallbackFileName.ifBlank { "Document.pdf" },
            filePath = analysis?.absolutePath,
            mimeType = analysis?.mimeType ?: "application/pdf",
            fileSizeBytes = analysis?.fileSizeBytes ?: 0L,
            totalPages = safeTotalPages,
            colorPages = colorPages.coerceAtLeast(0),
            bwPages = bwPages.coerceAtLeast(0),
            copies = copies.coerceAtLeast(1),
            finishingSummary = finishing.summary(),
            deliveryMethod = deliveryMethod.key,
            deliveryAddress = deliveryAddress.trim(),
            distanceKm = distanceKm,
            urgency = if (deliveryMethod == DeliveryMethod.IN_SHOP) UrgencyTier.STANDARD.key else urgency.key,
            costPrinting = breakdown.printingCost,
            costFinishing = breakdown.finishingCost,
            costDelivery = breakdown.deliveryFee,
            rushMultiplier = breakdown.rushMultiplier,
            platformFee = breakdown.platformFee,
            total = breakdown.customerTotal,
            shopPayout = breakdown.shopPayout,
            pickupCode = pickupCode,
            folderTag = folderTag.trim(),
            paymentMethod = paymentMethod,
            paymentStatus = if (paymentMethod == "escrow") "escrow" else "unpaid",
            quoteEta = if (deliveryMethod == DeliveryMethod.IN_SHOP) "Ready in ~5 mins" else urgency.etaHint,
            quoteNote = note.trim(),
            proofImagePath = null,
        )

        orderDao.upsertOrder(order)
        if (note.isNotBlank()) {
            messageDao.insertMessage(
                OrderMessageEntity(
                    orderId = order.id,
                    senderRole = "customer",
                    senderName = order.customerName,
                    message = note.trim(),
                ),
            )
        }
        return order
    }

    suspend fun getOrdersSnapshot(): List<OrderEntity> = orderDao.getAllOrdersSnapshot()

    suspend fun getOrderById(id: String): OrderEntity? = orderDao.getOrderById(id)

    suspend fun getOrderByPickupCode(code: String): OrderEntity? =
        orderDao.getOrderByPickupCode(code.trim())

    suspend fun updateOrderStatus(orderId: String, newStatus: OrderStatus) {
        orderDao.updateStatus(orderId, newStatus.key)
        if (newStatus == OrderStatus.COMPLETED) {
            recordLedgerIfMissing(orderId)
        }
    }

    suspend fun updateFolderTag(orderId: String, folderTag: String) {
        orderDao.updateFolderTag(orderId, folderTag.trim().take(24))
    }

    suspend fun verifyPickupAndPay(orderId: String, paymentMethod: String) {
        orderDao.markPaidAndComplete(
            id = orderId,
            paymentMethod = paymentMethod,
            paymentStatus = "paid",
            status = OrderStatus.COMPLETED.key,
        )
        recordLedgerIfMissing(orderId)
    }

    suspend fun sendQuote(orderId: String, quotedTotal: Double, eta: String, note: String) {
        val order = orderDao.getOrderById(orderId) ?: return
        val shop = getHostShop()
        val cfg = getPlatformConfig()
        val cleanTotal = PricingEngine.round2(quotedTotal.coerceAtLeast(0.0))
        val fee = PricingEngine.round2(minOf(cleanTotal, cleanTotal * (cfg.defaultCommissionPercent / 100.0) + cfg.flatServiceFeeZmw))
        val payout = PricingEngine.round2(maxOf(0.0, cleanTotal - fee))
        orderDao.applyQuote(
            id = orderId,
            total = cleanTotal,
            payout = payout,
            fee = fee,
            eta = eta.trim().ifEmpty { "30 mins" },
            note = note.trim(),
            status = OrderStatus.QUOTED.key,
        )
        if (note.isNotBlank()) {
            messageDao.insertMessage(
                OrderMessageEntity(
                    orderId = orderId,
                    senderRole = "shop",
                    senderName = shop.name,
                    message = "Quote ${PricingEngine.formatKwacha(cleanTotal)} • ETA $eta — ${note.trim()}",
                ),
            )
        }
    }

    suspend fun attachProofImage(orderId: String, proofPath: String) {
        orderDao.updateProofImage(orderId, proofPath)
    }

    suspend fun importRemoteOrderIfNew(order: OrderEntity) {
        val existing = orderDao.getOrderById(order.id)
        if (existing == null) {
            orderDao.upsertOrder(order)
        } else if (existing.status != order.status ||
            existing.folderTag != order.folderTag ||
            existing.paymentStatus != order.paymentStatus ||
            existing.total != order.total
        ) {
            // Preserve local filePath & proofImagePath while refreshing cloud status/quote/payment
            orderDao.upsertOrder(
                existing.copy(
                    status = order.status,
                    folderTag = order.folderTag.ifBlank { existing.folderTag },
                    paymentStatus = order.paymentStatus,
                    paymentMethod = order.paymentMethod.ifBlank { existing.paymentMethod },
                    total = if (order.total > 0.0) order.total else existing.total,
                    updatedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun getMessagesForOrder(orderId: String): List<OrderMessageEntity> =
        messageDao.getMessagesForOrder(orderId)

    suspend fun importOrderMessagesIfNew(orderId: String, incoming: List<OrderMessageEntity>): List<OrderMessageEntity> {
        if (incoming.isEmpty()) return emptyList()
        val existing = messageDao.getMessagesForOrder(orderId)
        val inserted = mutableListOf<OrderMessageEntity>()
        for (msg in incoming) {
            val dup = existing.any {
                it.senderRole == msg.senderRole &&
                    it.message.trim() == msg.message.trim() &&
                    kotlin.math.abs(it.createdAtMillis - msg.createdAtMillis) < 15_000L
            }
            if (!dup) {
                messageDao.insertMessage(msg)
                inserted.add(msg)
            }
        }
        return inserted
    }

    suspend fun sendMessage(orderId: String, senderRole: String, senderName: String, text: String) {
        if (text.isBlank()) return
        messageDao.insertMessage(
            OrderMessageEntity(
                orderId = orderId,
                senderRole = senderRole,
                senderName = senderName,
                message = text.trim(),
            ),
        )
    }

    // --- Finance (Money Out & Walk-In Cash Sales) ---
    suspend fun addExpense(
        title: String,
        category: String,
        amount: Double,
        paymentMethod: String,
        note: String,
    ) {
        if (title.isBlank() || amount <= 0.0) return
        expenseDao.insertExpense(
            ExpenseEntity(
                title = title.trim(),
                category = category,
                amount = PricingEngine.round2(amount),
                paymentMethod = paymentMethod,
                note = note.trim(),
            ),
        )
    }

    suspend fun deleteExpense(id: Long) = expenseDao.deleteExpenseById(id)

    suspend fun addCashSale(
        description: String,
        pages: Int,
        amount: Double,
        paymentMethod: String,
    ) {
        if (amount <= 0.0) return
        cashSaleDao.insertCashSale(
            CashSaleEntity(
                description = description.trim().ifEmpty { "Walk-in print job" },
                pages = pages.coerceAtLeast(1),
                amount = PricingEngine.round2(amount),
                paymentMethod = paymentMethod,
            ),
        )
    }

    suspend fun deleteCashSale(id: Long) = cashSaleDao.deleteCashSaleById(id)

    suspend fun clearOperationalData() {
        orderDao.clearAll()
        expenseDao.clearAll()
        cashSaleDao.clearAll()
        messageDao.clearAll()
        ledgerDao.clearAll()
    }

    suspend fun resetAllData() {
        clearOperationalData()
        shopDao.clearAll()
        shopDao.upsertShop(defaultHostShop())
    }

    suspend fun purgeExpiredFiles(): Int {
        val cfg = getPlatformConfig()
        return DocumentAnalyzer.purgeExpiredFiles(context.filesDir, cfg.fileRetentionHours)
    }

    private suspend fun recordLedgerIfMissing(orderId: String) {
        if (ledgerDao.countForOrder(orderId) > 0) return
        val order = orderDao.getOrderById(orderId) ?: return
        ledgerDao.insertEntry(
            LedgerEntryEntity(
                orderId = order.id,
                shopId = order.shopId,
                shopName = order.shopName,
                grossAmount = order.total,
                platformFee = order.platformFee,
                shopPayout = order.shopPayout,
                settled = false,
            ),
        )
    }

    private suspend fun generateUniquePickupCode(): String {
        repeat(10) {
            val candidate = (1000 + Random.nextInt(9000)).toString()
            if (orderDao.getOrderByPickupCode(candidate) == null) return candidate
        }
        return (1000 + Random.nextInt(9000)).toString()
    }

    fun generateShopCode(shopName: String): String {
        val letters = shopName.filter { it.isLetter() }.uppercase().take(2).padEnd(2, 'P')
        return "$letters${1000 + Random.nextInt(8999)}"
    }

    private fun defaultHostShop(): ShopEntity {
        val defaultHours = com.example.domain.OperatingHours()
        val defaultCaps = com.example.domain.CapabilityCatalog.defaultSettings()
        return ShopEntity(
            id = "shop_owner_primary",
            name = "My Print Shop",
            location = "",
            shopCode = generateShopCode("Print Easy"),
            distanceKm = 0.0,
            status = "active",
            isVerified = true,
            isHostShop = true,
            planKey = SubscriptionPlan.PRO.key,
            rating = 5.0,
            reviewCount = 0,
            priceBw = 1.50,
            priceColor = 5.00,
            staplePrice = 2.00,
            bindingPrice = 15.00,
            laminationPrice = 10.00,
            holePunchPrice = 1.00,
            deliveryAvailable = true,
            deliveryBaseRate = 15.00,
            deliveryGradient = 0.0,
            deliveryMinCharge = 15.00,
            deliveryFlatRateEnabled = false,
            deliveryFlatFee = 20.00,
            deliveryBaseKm = 2.0,
            deliveryExtraPerKm = 5.00,
            deliveryFreeAbove = 0.0,
            rushStandard = 1.0,
            rushExpress = 1.5,
            rushUrgent = 2.0,
            openingHours = defaultHours.toSummaryString(),
            operatingHoursJson = defaultHours.toJson(),
            capabilitiesJson = com.example.domain.CapabilityCatalog.settingsToJson(defaultCaps),
            customCapabilitiesJson = "[]",
            onboardingCompleted = false,
        )
    }

    suspend fun upsertSupply(item: SupplyItemEntity): Long = supplyDao.upsert(item.copy(updatedAtMillis = System.currentTimeMillis()))

    suspend fun adjustSupply(item: SupplyItemEntity, delta: Double, logAsExpense: Boolean) {
        val nextQty = (item.quantity + delta).coerceAtLeast(0.0)
        supplyDao.updateQuantity(item.id, nextQty)
        if (logAsExpense && delta > 0 && item.unitCostZmw > 0) {
            expenseDao.insertExpense(
                ExpenseEntity(
                    title = "Restocked ${item.name} (+${if (delta % 1.0 == 0.0) delta.toInt() else delta} ${item.unit})",
                    category = when (item.category) {
                        "paper" -> "paper"
                        "toner" -> "toner"
                        else -> "other"
                    },
                    amount = delta * item.unitCostZmw,
                    paymentMethod = "cash",
                ),
            )
        }
    }

    suspend fun deleteSupply(id: Long) = supplyDao.deleteById(id)

    suspend fun upsertB2bWallet(wallet: B2bWalletEntity): Long = b2bWalletDao.upsert(wallet.copy(updatedAtMillis = System.currentTimeMillis()))

    suspend fun adjustB2bWallet(wallet: B2bWalletEntity, deltaZmw: Double, deltaPages: Int) {
        val nextZmw = (wallet.balanceZmw + deltaZmw).coerceAtLeast(0.0)
        val nextPages = (wallet.pageCredits + deltaPages).coerceAtLeast(0)
        b2bWalletDao.updateBalance(wallet.id, nextZmw, nextPages)
    }

    suspend fun deleteB2bWallet(id: Long) = b2bWalletDao.deleteById(id)

    suspend fun upsertPreset(preset: PrintPresetEntity): Long = printPresetDao.upsert(preset.copy(updatedAtMillis = System.currentTimeMillis()))

    suspend fun deletePreset(id: Long) = printPresetDao.deleteById(id)

    suspend fun updateOrderPaymentProof(orderId: String, ref: String, status: String) {
        orderDao.updatePaymentProof(orderId, ref.trim(), status)
        if (status == "verified") {
            val order = orderDao.getOrderById(orderId) ?: return
            orderDao.upsertOrder(order.copy(paymentStatus = "paid", updatedAtMillis = System.currentTimeMillis()))
        }
    }

    suspend fun incrementOrderReprint(orderId: String) {
        orderDao.incrementReprintCount(orderId)
    }

    companion object {
        @Volatile
        private var instance: PrintEasyRepository? = null

        fun getInstance(context: Context): PrintEasyRepository {
            return instance ?: synchronized(this) {
                instance ?: PrintEasyRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
