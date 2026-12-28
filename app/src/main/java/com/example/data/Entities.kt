package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.ShopPricing

@Entity(tableName = "shops")
data class ShopEntity(
    @PrimaryKey val id: String,
    val name: String,
    val location: String,
    val shopCode: String,
    val distanceKm: Double,
    val status: String, // active | paused | closed
    val isVerified: Boolean,
    val isHostShop: Boolean,
    val planKey: String, // free | pro | enterprise
    val rating: Double,
    val reviewCount: Int,
    val priceBw: Double,
    val priceColor: Double,
    val staplePrice: Double,
    val bindingPrice: Double,
    val laminationPrice: Double,
    val holePunchPrice: Double,
    val deliveryAvailable: Boolean,
    val deliveryBaseRate: Double,
    val deliveryGradient: Double,
    val deliveryMinCharge: Double,
    val rushStandard: Double,
    val rushExpress: Double,
    val rushUrgent: Double,
    // Shop owner onboarding, contact, map pin, capabilities
    val ownerName: String = "",
    val email: String = "",
    val phone: String = "",
    val whatsapp: String = "",
    val mobileMoneyNumber: String = "",
    val mtnNumber: String = "",
    val airtelNumber: String = "",
    val zamtelNumber: String = "",
    val acceptsCash: Boolean = true,
    val acceptsMtn: Boolean = true,
    val acceptsAirtel: Boolean = true,
    val acceptsZamtel: Boolean = false,
    val openingHours: String = "Mon–Fri 08:00–17:00 · Sat 09:00–14:00",
    val operatingHoursJson: String = "",
    val capabilitiesJson: String = "",
    val customCapabilitiesJson: String = "",
    val description: String = "Fast local printing, binding, and lamination.",
    val landmarkDirections: String = "",
    val logoBase64: String = "",
    val latitude: Double = -12.8024,
    val longitude: Double = 28.2132,
    val onboardingCompleted: Boolean = false,
    // Legacy unused fields retained strictly for binary compatibility
    val paperReams: Int = 0,
    val tonerPercent: Int = 100,
    val supportsColor: Boolean = true,
    val supportsDuplex: Boolean = true,
    val supportsA3: Boolean = false,
    // Simple delivery fee tiers
    val deliveryFlatRateEnabled: Boolean = false,
    val deliveryFlatFee: Double = 20.0,
    val deliveryBaseKm: Double = 2.0,
    val deliveryExtraPerKm: Double = 5.0,
    val deliveryFreeAbove: Double = 0.0,
    val onlineWebBaseUrl: String = "https://gen-lang-client-0139158060.web.app",
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun onlineShopUrl(): String = "${onlineWebBaseUrl.trimEnd('/')}/shop/$shopCode"

    fun toPricing(commissionPercent: Double = 0.0, flatFee: Double = 0.0): ShopPricing = ShopPricing(
        priceBw = priceBw,
        priceColor = priceColor,
        staplePrice = staplePrice,
        bindingPrice = bindingPrice,
        laminationPrice = laminationPrice,
        holePunchPrice = holePunchPrice,
        deliveryBaseRate = deliveryBaseRate,
        deliveryGradient = deliveryGradient,
        deliveryMinCharge = deliveryMinCharge,
        rushStandard = rushStandard,
        rushExpress = rushExpress,
        rushUrgent = rushUrgent,
        commissionPercent = commissionPercent,
        platformFlatFee = flatFee,
    )
}

@Entity(tableName = "print_orders")
data class OrderEntity(
    @PrimaryKey val id: String,
    val shopId: String,
    val shopName: String,
    val customerName: String,
    val source: String, // lan | online | manual
    val status: String, // requested | quoted | printing | ready_for_pickup | out_for_delivery | completed | disputed | cancelled
    val fileName: String,
    val filePath: String?,
    val mimeType: String,
    val fileSizeBytes: Long,
    val totalPages: Int,
    val colorPages: Int,
    val bwPages: Int,
    val copies: Int,
    val finishingSummary: String,
    val deliveryMethod: String, // in_shop | pickup | delivery
    val deliveryAddress: String,
    val distanceKm: Double,
    val urgency: String, // standard | express | urgent
    val costPrinting: Double,
    val costFinishing: Double,
    val costDelivery: Double,
    val rushMultiplier: Double,
    val platformFee: Double,
    val total: Double,
    val shopPayout: Double,
    val pickupCode: String,
    val folderTag: String = "", // Physical shelf/folder label (e.g., Folder A, Rack 2)
    val paymentMethod: String, // cash | airtel_money | mtn_momo | card | mobile_money | escrow
    val paymentStatus: String = "unpaid", // unpaid | paid | escrow
    val quoteEta: String,
    val quoteNote: String,
    val proofImagePath: String?,
    val commissionSettled: Boolean = false,
    val ratingGiven: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: String, // paper | toner | electricity | rent | delivery | maintenance | salary | other
    val amount: Double,
    val paymentMethod: String, // cash | airtel_money | mtn_momo | card
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cash_sales")
data class CashSaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val description: String,
    val pages: Int = 1,
    val amount: Double,
    val paymentMethod: String, // cash | airtel_money | mtn_momo | card
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "order_messages")
data class OrderMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: String,
    val senderRole: String, // customer | shop
    val senderName: String,
    val message: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "order_reviews")
data class OrderReviewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: String,
    val shopId: String,
    val rating: Int,
    val comment: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "platform_config")
data class PlatformConfigEntity(
    @PrimaryKey val id: Int = 1,
    val defaultCommissionPercent: Double = 10.0,
    val flatServiceFeeZmw: Double = 0.0,
    val fileRetentionHours: Int = 72,
    val disputeWindowHours: Int = 24,
    val autoAcceptInShop: Boolean = true,
)

@Entity(tableName = "commission_ledger")
data class LedgerEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orderId: String,
    val shopId: String,
    val shopName: String,
    val grossAmount: Double,
    val platformFee: Double,
    val shopPayout: Double,
    val settled: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)
