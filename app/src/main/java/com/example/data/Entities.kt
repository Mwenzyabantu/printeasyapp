package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.domain.ShopPricing

/**
 * Single source of truth for the hosted Print Easy customer web app URL.
 * Rejects stale/placeholder domains (e.g. unowned printeasy.app) that may
 * still exist in older Room rows or Firestore documents.
 */
const val OFFICIAL_PRINT_EASY_WEB_URL = "https://gen-lang-client-0139158060.web.app"

fun resolveOnlineWebBaseUrl(raw: String?): String {
    val trimmed = raw?.trim().orEmpty().trimEnd('/')
    if (trimmed.isBlank()) return OFFICIAL_PRINT_EASY_WEB_URL
    val lower = trimmed.lowercase()
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
        return OFFICIAL_PRINT_EASY_WEB_URL
    }
    val blockedStaleHosts = listOf(
        "printeasy.app",
        "print-easy.app",
        "example.com",
        "your-domain",
        "localhost",
        "127.0.0.1",
    )
    if (blockedStaleHosts.any { lower.contains(it) }) {
        return OFFICIAL_PRINT_EASY_WEB_URL
    }
    return trimmed
}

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
    val onlineWebBaseUrl: String = OFFICIAL_PRINT_EASY_WEB_URL,
    val subscriptionStatus: String = "active", // trial | active | expiring | expired (defaults active/Pro Studio for testing)
    val subscriptionExpiresAtMillis: Long = 0L,
    val moderationStatus: String = "active", // active | warned | suspended
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    fun onlineShopUrl(): String {
        val base = resolveOnlineWebBaseUrl(onlineWebBaseUrl)
        return if (shopCode.isNotBlank()) {
            "$base/?shop=${java.net.URLEncoder.encode(shopCode, "UTF-8")}"
        } else {
            base
        }
    }

    fun smartQrUrl(lanUrl: String?): String {
        val base = onlineShopUrl()
        val cleanLan = lanUrl?.trim().orEmpty()
        return if (cleanLan.startsWith("http://") || cleanLan.startsWith("https://")) {
            "$base&lan=${java.net.URLEncoder.encode(cleanLan, "UTF-8")}"
        } else {
            base
        }
    }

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
    val paymentProofRef: String = "",
    val paymentProofStatus: String = "none", // none | submitted | verified | rejected
    val reprintCount: Int = 0,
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
    val starterMonthlyZmw: Double = 75.0,
    val growthMonthlyZmw: Double = 150.0,
    val proMonthlyZmw: Double = 290.0,
    val trialDays: Int = 14,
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

@Entity(tableName = "supply_items")
data class SupplyItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val category: String = "paper", // paper | toner | binding | lamination | other
    val quantity: Double = 0.0,
    val unit: String = "reams",
    val lowThreshold: Double = 2.0,
    val unitCostZmw: Double = 0.0,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "b2b_wallets")
data class B2bWalletEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val orgName: String,
    val contactName: String = "",
    val phone: String = "",
    val balanceZmw: Double = 0.0,
    val pageCredits: Int = 0,
    val note: String = "",
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

@Entity(tableName = "print_presets")
data class PrintPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val bwPages: Int = 1,
    val colorPages: Int = 0,
    val copies: Int = 1,
    val staple: Boolean = false,
    val binding: Boolean = false,
    val lamination: Boolean = false,
    val deliveryMethod: String = "pickup",
    val paymentMethod: String = "cash",
    val urgency: String = "standard",
    val updatedAtMillis: Long = System.currentTimeMillis(),
)
