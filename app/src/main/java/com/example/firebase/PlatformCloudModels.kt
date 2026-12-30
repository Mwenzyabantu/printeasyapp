package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class PlatformCloudConfigDto(
    @DocumentId val id: String = "global",
    val starterMonthlyZmw: Double = 75.0,
    val growthMonthlyZmw: Double = 150.0,
    val proMonthlyZmw: Double = 290.0,
    val trialDays: Int = 14,
    val fileRetentionHours: Int = 72,
    val disputeWindowHours: Int = 24,
    val mtnCollectionNumber: String = "",
    val airtelCollectionNumber: String = "",
    val zamtelCollectionNumber: String = "",
    val collectionAccountName: String = "Print Easy Zambia",
    val maintenanceNotice: String = "",
    val founderEmail: String = "mwenyabantumwenda@gmail.com",
    val founderPhone: String = "",
    val founderLocation: String = "Lusaka / Kitwe, Zambia",
    val updatedAt: Timestamp? = null,
) {
    fun priceForPlan(planKey: String): Double = when (planKey) {
        "starter" -> starterMonthlyZmw
        "growth" -> growthMonthlyZmw
        "pro" -> proMonthlyZmw
        else -> 0.0
    }
}

data class SubscriptionTierSpec(
    val key: String,
    val label: String,
    val monthlyZmw: Double,
    val highlights: List<String>,
) {
    companion object {
        fun listFrom(config: PlatformCloudConfigDto): List<SubscriptionTierSpec> = listOf(
            SubscriptionTierSpec(
                key = "starter",
                label = "Starter",
                monthlyZmw = config.starterMonthlyZmw,
                highlights = listOf("Shop Wi-Fi counter server", "Unlimited local uploads", "Public QR directory listing"),
            ),
            SubscriptionTierSpec(
                key = "growth",
                label = "Growth",
                monthlyZmw = config.growthMonthlyZmw,
                highlights = listOf("Everything in Starter", "Staff Counter Mode PIN", "Supplies & low-stock alerts", "PrintEasy Copilot AI"),
            ),
            SubscriptionTierSpec(
                key = "pro",
                label = "Pro Studio",
                monthlyZmw = config.proMonthlyZmw,
                highlights = listOf("Everything in Growth", "Finance charts & CSV accounting", "Priority search placement", "Verified Studio fast-track"),
            ),
        )
    }
}

@Keep
@IgnoreExtraProperties
data class SubscriptionRequestDto(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val ownerUid: String = "",
    val planKey: String = "starter",
    val amountZmw: Double = 0.0,
    val paymentNetwork: String = "mtn_momo",
    val transactionRef: String = "",
    val receiptNote: String = "",
    val status: String = "pending", // pending | approved | rejected
    val founderNote: String = "",
    val monthsCount: Int = 1,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DisputeDto(
    @DocumentId val id: String = "",
    val orderId: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val pickupCode: String = "",
    val raisedByUid: String = "",
    val raisedByRole: String = "customer", // customer | shop
    val reason: String = "",
    val status: String = "open", // open | reviewing | resolved | refunded
    val resolutionNote: String = "",
    val orderTotal: Double = 0.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AnnouncementDto(
    @DocumentId val id: String = "",
    val title: String = "",
    val body: String = "",
    val audience: String = "all", // all | shops | customers
    val targetShopIds: List<String> = emptyList(), // non-empty restricts shop alerts to selected shops
    val severity: String = "info", // info | warning | promo
    val active: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StaffJoinRequestDto(
    @DocumentId val id: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val shopCode: String = "",
    val requesterUid: String = "",
    val requesterName: String = "",
    val requesterEmail: String = "",
    val status: String = "pending", // pending | approved | rejected
    val ownerNote: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class StaffMemberDto(
    @DocumentId val id: String = "", // equals staff member uid
    val uid: String = "",
    val shopId: String = "",
    val shopName: String = "",
    val shopCode: String = "",
    val displayName: String = "",
    val email: String = "",
    val roleLabel: String = "Staff Member",
    val active: Boolean = true,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FounderWalletDto(
    @DocumentId val id: String = "",
    val orgName: String = "",
    val contactName: String = "",
    val phone: String = "",
    val openingAmountZmw: Double = 0.0,
    val balanceZmw: Double = 0.0,
    val note: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FounderJoinRequestDto(
    @DocumentId val id: String = "",
    val requesterUid: String = "",
    val requesterName: String = "",
    val requesterEmail: String = "",
    val reason: String = "",
    val status: String = "pending", // pending | approved | rejected
    val reviewNote: String = "",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FeedbackThreadDto(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val senderEmail: String = "",
    val senderRole: String = "customer", // customer | shop
    val shopName: String = "",
    val lastMessage: String = "",
    val hasUnreadFounder: Boolean = false,
    val hasUnreadUser: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FeedbackMessageDto(
    @DocumentId val id: String = "",
    val senderUid: String = "",
    val senderRole: String = "customer", // customer | shop | founder
    val senderName: String = "",
    val text: String = "",
    val voiceTranscript: String = "",
    val audioBase64: String = "",
    val photoBase64: String = "",
    val createdAt: Timestamp? = null,
)


