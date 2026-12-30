package com.example.firebase

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.data.CashSaleEntity
import com.example.data.ExpenseEntity
import com.example.data.OFFICIAL_PRINT_EASY_WEB_URL
import com.example.data.OrderEntity
import com.example.data.OrderMessageEntity
import com.example.data.ShopEntity
import com.example.data.resolveOnlineWebBaseUrl
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class ShopCloudDto(
    @DocumentId val id: String = "",
    val name: String = "",
    val ownerName: String = "",
    val description: String = "",
    val location: String = "",
    val landmarkDirections: String = "",
    val logoBase64: String = "",
    val shopCode: String = "",
    val status: String = "active",
    val email: String = "",
    val phone: String = "",
    val whatsapp: String = "",
    val mtnNumber: String = "",
    val airtelNumber: String = "",
    val zamtelNumber: String = "",
    val acceptsCash: Boolean = true,
    val acceptsMtn: Boolean = true,
    val acceptsAirtel: Boolean = true,
    val acceptsZamtel: Boolean = false,
    val openingHours: String = "",
    val operatingHoursJson: String = "",
    val capabilitiesJson: String = "",
    val customCapabilitiesJson: String = "",
    val latitude: Double = -12.8024,
    val longitude: Double = 28.2132,
    val onboardingCompleted: Boolean = false,
    val priceBw: Double = 1.5,
    val priceColor: Double = 5.0,
    val staplePrice: Double = 2.0,
    val bindingPrice: Double = 15.0,
    val laminationPrice: Double = 10.0,
    val holePunchPrice: Double = 1.0,
    val deliveryAvailable: Boolean = true,
    val deliveryFlatRateEnabled: Boolean = false,
    val deliveryFlatFee: Double = 20.0,
    val deliveryBaseFee: Double = 15.0,
    val deliveryBaseKm: Double = 2.0,
    val deliveryExtraPerKm: Double = 5.0,
    val deliveryFreeAbove: Double = 0.0,
    val rushStandard: Double = 1.0,
    val rushExpress: Double = 1.5,
    val rushUrgent: Double = 2.0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PublicShopDirectoryItem(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val description: String = "",
    val location: String = "",
    val landmarkDirections: String = "",
    val logoBase64: String = "",
    val shopCode: String = "",
    val status: String = "active",
    val phone: String = "",
    val whatsapp: String = "",
    val openingHours: String = "",
    val operatingHoursJson: String = "",
    val capabilitiesJson: String = "",
    val customCapabilitiesJson: String = "",
    val lanServerUrl: String = "",
    val onlineWebBaseUrl: String = OFFICIAL_PRINT_EASY_WEB_URL,
    val acceptsCash: Boolean = true,
    val acceptsMtn: Boolean = true,
    val acceptsAirtel: Boolean = true,
    val acceptsZamtel: Boolean = false,
    val latitude: Double = -12.8024,
    val longitude: Double = 28.2132,
    val deliveryAvailable: Boolean = true,
    val priceBw: Double = 1.5,
    val priceColor: Double = 5.0,
    val staplePrice: Double = 2.0,
    val bindingPrice: Double = 15.0,
    val laminationPrice: Double = 10.0,
    val holePunchPrice: Double = 1.0,
    val isVerified: Boolean = false,
    val planKey: String = "trial",
    val subscriptionStatus: String = "trial",
    val subscriptionExpiresAtMillis: Long = 0L,
    val moderationStatus: String = "active",
) {
    fun onlineUrl(): String {
        val base = resolveOnlineWebBaseUrl(onlineWebBaseUrl)
        return if (shopCode.isNotBlank()) {
            "$base/?shop=${java.net.URLEncoder.encode(shopCode, "UTF-8")}"
        } else {
            base
        }
    }

    /**
     * Returns days remaining until subscription/trial ends (0 = due today, negative = overdue).
     * Returns null when no expiration timestamp is set.
     */
    fun daysUntilExpiry(nowMillis: Long = System.currentTimeMillis()): Int? {
        if (subscriptionExpiresAtMillis <= 0L) return null
        val diff = subscriptionExpiresAtMillis - nowMillis
        return if (diff >= 0L) {
            (diff / 86_400_000L).toInt()
        } else {
            -(((-diff) + 86_399_999L) / 86_400_000L).toInt()
        }
    }

    /**
     * Strict customer visibility rule:
     * Only verified, non-suspended shops with an active/trial subscription still within
     * their expiry day appear to customers. Hidden the day after expiry.
     */
    fun isVisibleToCustomers(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!isVerified) return false
        if (moderationStatus == "suspended") return false
        if (subscriptionStatus == "expired") return false
        if (subscriptionExpiresAtMillis > 0L) {
            // Generous grace: visible through the entire end day, hidden the next day
            val endOfDayMs = subscriptionExpiresAtMillis + 86_399_999L
            if (nowMillis > endOfDayMs) return false
        }
        return true
    }

    companion object {
        fun fromEntity(shop: ShopEntity, ownerUid: String = "local", lanServerUrl: String = ""): PublicShopDirectoryItem =
            PublicShopDirectoryItem(
                id = shop.id,
                ownerUid = ownerUid,
                name = shop.name,
                description = shop.description,
                location = shop.location,
                landmarkDirections = shop.landmarkDirections,
                logoBase64 = shop.logoBase64,
                shopCode = shop.shopCode,
                status = shop.status,
                phone = shop.phone,
                whatsapp = shop.whatsapp,
                openingHours = shop.openingHours,
                operatingHoursJson = shop.operatingHoursJson,
                capabilitiesJson = shop.capabilitiesJson,
                customCapabilitiesJson = shop.customCapabilitiesJson,
                lanServerUrl = lanServerUrl,
                onlineWebBaseUrl = resolveOnlineWebBaseUrl(shop.onlineWebBaseUrl),
                acceptsCash = shop.acceptsCash,
                acceptsMtn = shop.acceptsMtn,
                acceptsAirtel = shop.acceptsAirtel,
                acceptsZamtel = shop.acceptsZamtel,
                latitude = shop.latitude,
                longitude = shop.longitude,
                deliveryAvailable = shop.deliveryAvailable,
                priceBw = shop.priceBw,
                priceColor = shop.priceColor,
                staplePrice = shop.staplePrice,
                bindingPrice = shop.bindingPrice,
                laminationPrice = shop.laminationPrice,
                holePunchPrice = shop.holePunchPrice,
                isVerified = shop.isVerified,
                planKey = shop.planKey,
                subscriptionStatus = shop.subscriptionStatus,
                subscriptionExpiresAtMillis = shop.subscriptionExpiresAtMillis,
                moderationStatus = shop.moderationStatus,
            )
    }
}

@Keep
@IgnoreExtraProperties
data class ShopReviewItem(
    @DocumentId val id: String = "",
    val reviewerUid: String = "",
    val reviewerName: String = "",
    val rating: Int = 0, // 0 = vote only, 1..5 = star rating
    val vote: String = "", // "", "like", "dislike"
    val comment: String = "",
    val updatedAt: Timestamp? = null,
)

data class ShopRatingSummary(
    val averageStars: Double = 0.0,
    val starCount: Int = 0,
    val likes: Int = 0,
    val dislikes: Int = 0,
    val reviews: List<ShopReviewItem> = emptyList(),
) {
    companion object {
        fun fromReviews(items: List<ShopReviewItem>): ShopRatingSummary {
            val rated = items.filter { it.rating in 1..5 }
            val avg = if (rated.isEmpty()) 0.0 else rated.sumOf { it.rating }.toDouble() / rated.size.toDouble()
            return ShopRatingSummary(
                averageStars = avg,
                starCount = rated.size,
                likes = items.count { it.vote == "like" },
                dislikes = items.count { it.vote == "dislike" },
                reviews = items.sortedByDescending { it.updatedAt?.seconds ?: 0L },
            )
        }
    }
}

/**
 * Syncs shop owner profile, orders metadata, expenses, and walk-in sales to the
 * provisioned named Firestore database under /users/{uid}/...
 */
class FirestoreSyncRepository(
    context: Context,
) {
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(R.string.firestore_database_id),
    )

    private fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    suspend fun syncShop(shop: ShopEntity): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Not signed in."))
        val safeShopId = shop.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "shop_owner_primary" }
        val ref = userRoot(uid).collection("shops").document(safeShopId)
        val path = "users/$uid/shops/$safeShopId"
        return try {
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "name" to shop.name.take(120).ifBlank { "My Print Shop" },
                "ownerName" to shop.ownerName.take(120),
                "description" to shop.description.take(600),
                "location" to shop.location.take(240),
                "landmarkDirections" to shop.landmarkDirections.take(240),
                "logoBase64" to shop.logoBase64.take(45000),
                "shopCode" to shop.shopCode.take(20).ifBlank { "PE1000" },
                "status" to if (shop.status in listOf("active", "paused", "closed")) shop.status else "active",
                "email" to shop.email.take(160),
                "phone" to shop.phone.take(40),
                "whatsapp" to shop.whatsapp.take(40),
                "mtnNumber" to shop.mtnNumber.take(40),
                "airtelNumber" to shop.airtelNumber.take(40),
                "zamtelNumber" to shop.zamtelNumber.take(40),
                "acceptsCash" to shop.acceptsCash,
                "acceptsMtn" to shop.acceptsMtn,
                "acceptsAirtel" to shop.acceptsAirtel,
                "acceptsZamtel" to shop.acceptsZamtel,
                "openingHours" to shop.openingHours.take(240),
                "operatingHoursJson" to shop.operatingHoursJson.take(4000),
                "capabilitiesJson" to shop.capabilitiesJson.take(6000),
                "customCapabilitiesJson" to shop.customCapabilitiesJson.take(8000),
                "latitude" to shop.latitude.coerceIn(-90.0, 90.0),
                "longitude" to shop.longitude.coerceIn(-180.0, 180.0),
                "onboardingCompleted" to shop.onboardingCompleted,
                "priceBw" to shop.priceBw.coerceIn(0.0, 10000.0),
                "priceColor" to shop.priceColor.coerceIn(0.0, 10000.0),
                "staplePrice" to shop.staplePrice.coerceIn(0.0, 10000.0),
                "bindingPrice" to shop.bindingPrice.coerceIn(0.0, 10000.0),
                "laminationPrice" to shop.laminationPrice.coerceIn(0.0, 10000.0),
                "holePunchPrice" to shop.holePunchPrice.coerceIn(0.0, 10000.0),
                "deliveryAvailable" to shop.deliveryAvailable,
                "deliveryFlatRateEnabled" to shop.deliveryFlatRateEnabled,
                "deliveryFlatFee" to shop.deliveryFlatFee.coerceIn(0.0, 10000.0),
                "deliveryBaseFee" to shop.deliveryBaseRate.coerceIn(0.0, 10000.0),
                "deliveryBaseKm" to shop.deliveryBaseKm.coerceIn(0.0, 500.0),
                "deliveryExtraPerKm" to shop.deliveryExtraPerKm.coerceIn(0.0, 10000.0),
                "deliveryFreeAbove" to shop.deliveryFreeAbove.coerceIn(0.0, 100000.0),
                "rushStandard" to shop.rushStandard.coerceIn(0.5, 20.0),
                "rushExpress" to shop.rushExpress.coerceIn(0.5, 20.0),
                "rushUrgent" to shop.rushUrgent.coerceIn(0.5, 20.0),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            ref.set(payload, SetOptions.merge()).await()
            if (shop.onboardingCompleted) {
                publishPublicShop(uid, safeShopId, shop)
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "write", path)
            Result.failure(e)
        }
    }

    fun publicShopIdForOwner(shopId: String): String? {
        val uid = currentUid() ?: return null
        return buildPublicShopId(uid, shopId)
    }

    private fun buildPublicShopId(uid: String, rawShopId: String): String {
        val safeShopId = rawShopId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "shop_owner_primary" }
        return "${uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)}_${safeShopId.take(64)}"
    }

    private suspend fun publishPublicShop(uid: String, safeShopId: String, shop: ShopEntity) {
        val publicId = buildPublicShopId(uid, safeShopId)
        val pubRef = db.collection("public_shops").document(publicId)
        val path = "public_shops/$publicId"
        try {
            val snap = pubRef.get().await()
            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "name" to shop.name.take(120).ifBlank { "My Print Shop" },
                "description" to shop.description.take(600),
                "location" to shop.location.take(240),
                "landmarkDirections" to shop.landmarkDirections.take(240),
                "logoBase64" to shop.logoBase64.take(45000),
                "shopCode" to shop.shopCode.take(20).ifBlank { "PE1000" },
                "status" to if (shop.status in listOf("active", "paused", "closed")) shop.status else "active",
                "phone" to shop.phone.take(40),
                "whatsapp" to shop.whatsapp.take(40),
                "openingHours" to shop.openingHours.take(240),
                "operatingHoursJson" to shop.operatingHoursJson.take(4000),
                "capabilitiesJson" to shop.capabilitiesJson.take(6000),
                "customCapabilitiesJson" to shop.customCapabilitiesJson.take(8000),
                "onlineWebBaseUrl" to resolveOnlineWebBaseUrl(shop.onlineWebBaseUrl).take(240),
                "acceptsCash" to shop.acceptsCash,
                "acceptsMtn" to shop.acceptsMtn,
                "acceptsAirtel" to shop.acceptsAirtel,
                "acceptsZamtel" to shop.acceptsZamtel,
                "latitude" to shop.latitude.coerceIn(-90.0, 90.0),
                "longitude" to shop.longitude.coerceIn(-180.0, 180.0),
                "deliveryAvailable" to shop.deliveryAvailable,
                "priceBw" to shop.priceBw.coerceIn(0.0, 10000.0),
                "priceColor" to shop.priceColor.coerceIn(0.0, 10000.0),
                "staplePrice" to shop.staplePrice.coerceIn(0.0, 10000.0),
                "bindingPrice" to shop.bindingPrice.coerceIn(0.0, 10000.0),
                "laminationPrice" to shop.laminationPrice.coerceIn(0.0, 10000.0),
                "holePunchPrice" to shop.holePunchPrice.coerceIn(0.0, 10000.0),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            pubRef.set(payload, SetOptions.merge()).await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "write", path)
        }
    }

    suspend fun updatePublicShopLanUrl(shopId: String, lanUrl: String) {
        val uid = currentUid() ?: return
        val publicId = buildPublicShopId(uid, shopId)
        val pubRef = db.collection("public_shops").document(publicId)
        try {
            val snap = pubRef.get().await()
            if (!snap.exists()) return
            pubRef.update(
                mapOf(
                    "lanServerUrl" to lanUrl.take(240),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "update", "public_shops/$publicId")
        }
    }

    suspend fun fetchPublicShops(): Result<List<PublicShopDirectoryItem>> {
        if (currentUid() == null) return Result.success(emptyList())
        return try {
            val snap = db.collection("public_shops")
                .limit(100)
                .get()
                .await()
            val list = snap.documents.mapNotNull { doc ->
                runCatching { doc.toObject(PublicShopDirectoryItem::class.java) }.getOrNull()
            }
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "list", "public_shops")
            Result.failure(e)
        }
    }

    suspend fun fetchShopReviews(shopId: String): Result<ShopRatingSummary> {
        if (currentUid() == null || shopId.isBlank()) return Result.success(ShopRatingSummary())
        val safeShopId = shopId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return try {
            val snap = db.collection("public_shops")
                .document(safeShopId)
                .collection("reviews")
                .limit(100)
                .get()
                .await()
            val items = snap.documents.mapNotNull { doc ->
                runCatching { doc.toObject(ShopReviewItem::class.java) }.getOrNull()
            }
            Result.success(ShopRatingSummary.fromReviews(items))
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "list", "public_shops/$safeShopId/reviews")
            Result.failure(e)
        }
    }

    suspend fun submitShopReview(
        shopId: String,
        rating: Int,
        vote: String,
        comment: String,
    ): Result<Unit> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("Sign in to review a shop."))
        val safeShopId = shopId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val ref = db.collection("public_shops")
            .document(safeShopId)
            .collection("reviews")
            .document(user.uid)
        val path = "public_shops/$safeShopId/reviews/${user.uid}"
        return try {
            val snap = ref.get().await()
            val displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                ?: "Customer"
            val normalizedVote = if (vote in listOf("like", "dislike")) vote else ""
            val payload = hashMapOf<String, Any>(
                "reviewerUid" to user.uid,
                "reviewerName" to displayName.take(100),
                "rating" to rating.coerceIn(0, 5),
                "vote" to normalizedVote,
                "comment" to comment.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            ref.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun syncOrder(order: OrderEntity): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Not signed in."))
        val safeOrderId = order.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val ref = userRoot(uid).collection("orders").document(safeOrderId)
        val path = "users/$uid/orders/$safeOrderId"
        return try {
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "shopId" to order.shopId.take(128),
                "customerName" to order.customerName.take(120),
                "source" to if (order.source in listOf("lan", "online", "manual")) order.source else "lan",
                "status" to order.status,
                "fileName" to order.fileName.take(240),
                "totalPages" to order.totalPages.coerceIn(0, 100000),
                "colorPages" to order.colorPages.coerceIn(0, 100000),
                "bwPages" to order.bwPages.coerceIn(0, 100000),
                "copies" to order.copies.coerceIn(1, 10000),
                "finishingSummary" to order.finishingSummary.take(240),
                "deliveryMethod" to if (order.deliveryMethod in listOf("in_shop", "pickup", "delivery")) order.deliveryMethod else "in_shop",
                "deliveryAddress" to order.deliveryAddress.take(240),
                "total" to order.total.coerceIn(0.0, 1000000.0),
                "shopPayout" to order.shopPayout.coerceIn(0.0, 1000000.0),
                "pickupCode" to order.pickupCode.take(16).ifBlank { "0000" },
                "folderTag" to order.folderTag.take(40),
                "paymentMethod" to order.paymentMethod.take(40),
                "paymentStatus" to if (order.paymentStatus in listOf("unpaid", "paid", "escrow")) order.paymentStatus else "unpaid",
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun syncExpense(expense: ExpenseEntity): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Not signed in."))
        val docId = "exp_${expense.id}"
        val ref = userRoot(uid).collection("expenses").document(docId)
        val path = "users/$uid/expenses/$docId"
        return try {
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "localId" to expense.id,
                "title" to expense.title.take(160).ifBlank { "Expense" },
                "category" to expense.category.take(40).ifBlank { "other" },
                "amount" to expense.amount.coerceAtLeast(0.01),
                "paymentMethod" to expense.paymentMethod.take(40).ifBlank { "cash" },
                "note" to expense.note.take(400),
                "recordedAtMillis" to expense.createdAtMillis,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun syncCashSale(sale: CashSaleEntity): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Not signed in."))
        val docId = "sale_${sale.id}"
        val ref = userRoot(uid).collection("cashSales").document(docId)
        val path = "users/$uid/cashSales/$docId"
        return try {
            val snap = ref.get().await()
            val payload = hashMapOf<String, Any>(
                "localId" to sale.id,
                "description" to sale.description.take(200).ifBlank { "Walk-in sale" },
                "pages" to sale.pages.coerceAtLeast(1),
                "amount" to sale.amount.coerceAtLeast(0.01),
                "paymentMethod" to sale.paymentMethod.take(40).ifBlank { "cash" },
                "recordedAtMillis" to sale.createdAtMillis,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (!snap.exists()) payload["createdAt"] = FieldValue.serverTimestamp()
            ref.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "write", path)
            Result.failure(e)
        }
    }

    suspend fun syncAll(
        shop: ShopEntity,
        orders: List<OrderEntity>,
        expenses: List<ExpenseEntity>,
        sales: List<CashSaleEntity>,
    ): Result<Int> = runCatching {
        var count = 0
        syncShop(shop).getOrThrow()
        count++
        orders.forEach { if (syncOrder(it).isSuccess) count++ }
        expenses.forEach { if (syncExpense(it).isSuccess) count++ }
        sales.forEach { if (syncCashSale(it).isSuccess) count++ }
        count
    }.also { res ->
        val ex = res.exceptionOrNull()
        if (ex is CancellationException) throw ex
    }

    suspend fun clearAllUserData(includeShop: Boolean): Result<Unit> {
        val uid = currentUid() ?: return Result.success(Unit)
        return try {
            val cols = buildList {
                add("orders")
                add("expenses")
                add("cashSales")
                if (includeShop) add("shops")
            }
            for (col in cols) {
                val snap = userRoot(uid).collection(col).get().await()
                if (!snap.isEmpty) {
                    val batch = db.batch()
                    snap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            if (includeShop) {
                val pubSnap = db.collection("public_shops")
                    .whereEqualTo("ownerUid", uid)
                    .get()
                    .await()
                if (!pubSnap.isEmpty) {
                    val batch = db.batch()
                    pubSnap.documents.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
            }
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "delete", "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun hasShopOwnerAccount(uid: String): Boolean {
        return try {
            val snap = userRoot(uid).collection("shops").limit(1).get().await()
            if (!snap.isEmpty) {
                val doc = snap.documents.first()
                if (doc.getBoolean("onboardingCompleted") == true || !doc.getString("name").isNullOrBlank()) {
                    return true
                }
            }
            val pubSnap = db.collection("public_shops")
                .whereEqualTo("ownerUid", uid)
                .limit(1)
                .get()
                .await()
            !pubSnap.isEmpty
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "read", "users/$uid/shops")
            false
        }
    }

    suspend fun submitRemoteOrder(
        targetShop: PublicShopDirectoryItem,
        order: OrderEntity,
        customerNote: String = "",
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Not signed in."))
        val shopId = targetShop.id.ifBlank { targetShop.shopCode }
        val safeOrderId = order.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        val path = "public_shops/$shopId/remote_orders/$safeOrderId"
        return try {
            val payload = hashMapOf<String, Any>(
                "shopId" to shopId,
                "shopCode" to targetShop.shopCode.take(20),
                "shopName" to targetShop.name.take(120),
                "customerUid" to uid,
                "customerName" to order.customerName.take(120).ifBlank { "Customer" },
                "customerPhone" to "",
                "fileName" to order.fileName.take(240).ifBlank { "Document.pdf" },
                "bwPages" to order.bwPages.coerceAtLeast(0),
                "colorPages" to order.colorPages.coerceAtLeast(0),
                "copies" to order.copies.coerceAtLeast(1),
                "finishingSummary" to order.finishingSummary.take(240),
                "deliveryMethod" to order.deliveryMethod.ifBlank { "pickup" },
                "deliveryAddress" to order.deliveryAddress.take(240),
                "paymentMethod" to order.paymentMethod.take(40).ifBlank { "cash" },
                "paymentStatus" to order.paymentStatus.ifBlank { "unpaid" },
                "note" to customerNote.ifBlank { order.quoteNote }.take(500),
                "folderTag" to order.folderTag.take(40),
                "total" to order.total.coerceAtLeast(0.0),
                "pickupCode" to order.pickupCode.take(16).ifBlank { "0000" },
                "status" to order.status.ifBlank { "requested" },
                "source" to "online",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("public_shops")
                .document(shopId)
                .collection("remote_orders")
                .document(safeOrderId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "create", path)
            Result.failure(e)
        }
    }

    suspend fun updateRemoteOrderStatus(
        hostShopLocalId: String,
        orderId: String,
        status: String? = null,
        folderTag: String? = null,
        paymentStatus: String? = null,
        paymentMethod: String? = null,
        total: Double? = null,
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.success(Unit)
        val publicShopId = if (hostShopLocalId.startsWith("${uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)}_")) {
            hostShopLocalId
        } else {
            buildPublicShopId(uid, hostShopLocalId)
        }
        val safeOrderId = orderId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        val ref = db.collection("public_shops")
            .document(publicShopId)
            .collection("remote_orders")
            .document(safeOrderId)
        return try {
            val snap = ref.get().await()
            if (!snap.exists()) return Result.success(Unit)
            val updates = hashMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (status != null) updates["status"] = status
            if (folderTag != null) updates["folderTag"] = folderTag.take(40)
            if (paymentStatus != null && paymentStatus in listOf("unpaid", "paid", "escrow")) {
                updates["paymentStatus"] = paymentStatus
            }
            if (paymentMethod != null) updates["paymentMethod"] = paymentMethod.take(40)
            if (total != null && total >= 0.0) updates["total"] = total.coerceAtMost(1000000.0)
            ref.update(updates).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "update", "public_shops/$publicShopId/remote_orders/$safeOrderId")
            Result.failure(e)
        }
    }

    suspend fun findCustomerRemoteOrderByCode(
        shopIds: List<String>,
        pickupCode: String,
    ): OrderEntity? {
        val uid = currentUid() ?: return null
        val targetCode = pickupCode.trim()
        if (targetCode.isBlank()) return null
        for (rawShopId in shopIds.distinct().take(25)) {
            if (rawShopId.isBlank()) continue
            try {
                val snap = db.collection("public_shops")
                    .document(rawShopId)
                    .collection("remote_orders")
                    .whereEqualTo("customerUid", uid)
                    .whereEqualTo("pickupCode", targetCode)
                    .limit(1)
                    .get()
                    .await()
                val doc = snap.documents.firstOrNull() ?: continue
                parseRemoteOrderDoc(rawShopId, doc)?.let { return it }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleFirestoreError(e, "list", "public_shops/$rawShopId/remote_orders")
            }
        }
        return null
    }

    fun listenRemoteOrders(
        hostShopLocalId: String,
        onOrders: (List<OrderEntity>) -> Unit,
    ): com.google.firebase.firestore.ListenerRegistration? {
        val uid = currentUid() ?: return null
        if (hostShopLocalId.isBlank()) return null
        val publicShopId = if (hostShopLocalId.startsWith("${uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)}_")) {
            hostShopLocalId
        } else {
            buildPublicShopId(uid, hostShopLocalId)
        }
        return db.collection("public_shops")
            .document(publicShopId)
            .collection("remote_orders")
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    if (err != null) handleFirestoreError(err, "list", "public_shops/$publicShopId/remote_orders")
                    return@addSnapshotListener
                }
                val parsed = snap.documents.mapNotNull { d -> parseRemoteOrderDoc(publicShopId, d) }
                onOrders(parsed)
            }
    }

    private fun resolvePublicShopId(rawOrLocalShopId: String): String {
        val uid = currentUid().orEmpty()
        val safeUidPrefix = "${uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(36)}_"
        return if (uid.isNotBlank() && !rawOrLocalShopId.startsWith(safeUidPrefix) && !rawOrLocalShopId.contains("_shop_")) {
            buildPublicShopId(uid, rawOrLocalShopId)
        } else {
            rawOrLocalShopId
        }
    }

    suspend fun fetchAllCustomerRemoteOrders(shopIds: List<String>): List<OrderEntity> {
        val uid = currentUid() ?: return emptyList()
        val results = mutableListOf<OrderEntity>()
        for (rawShopId in shopIds.distinct().take(25)) {
            if (rawShopId.isBlank()) continue
            try {
                val snap = db.collection("public_shops")
                    .document(rawShopId)
                    .collection("remote_orders")
                    .whereEqualTo("customerUid", uid)
                    .limit(50)
                    .get()
                    .await()
                snap.documents.mapNotNullTo(results) { d -> parseRemoteOrderDoc(rawShopId, d) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                handleFirestoreError(e, "list", "public_shops/$rawShopId/remote_orders")
            }
        }
        return results.sortedByDescending { it.createdAtMillis }
    }

    suspend fun cancelCustomerRemoteOrder(
        shopPublicId: String,
        orderId: String,
    ): Result<Unit> {
        if (currentUid() == null) return Result.failure(IllegalStateException("Not signed in."))
        val safeOrderId = orderId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        val path = "public_shops/$shopPublicId/remote_orders/$safeOrderId"
        return try {
            db.collection("public_shops")
                .document(shopPublicId)
                .collection("remote_orders")
                .document(safeOrderId)
                .update(
                    mapOf(
                        "status" to "cancelled",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                .await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "update", path)
            Result.failure(e)
        }
    }

    suspend fun sendOrderMessage(
        shopIdOrLocalId: String,
        orderId: String,
        senderRole: String,
        senderName: String,
        message: String,
        source: String = "android",
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Not signed in."))
        val cleanMsg = message.trim().take(1000)
        if (cleanMsg.isEmpty()) return Result.success(Unit)
        val publicShopId = if (senderRole == "shop") resolvePublicShopId(shopIdOrLocalId) else shopIdOrLocalId
        val safeOrderId = orderId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        val safeRole = if (senderRole == "shop") "shop" else "customer"
        val safeSource = if (source in listOf("android", "web", "lan")) source else "android"
        val msgId = "msg_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}"
        val path = "public_shops/$publicShopId/remote_orders/$safeOrderId/messages/$msgId"
        return try {
            val payload = hashMapOf<String, Any>(
                "senderUid" to uid,
                "senderRole" to safeRole,
                "senderName" to senderName.trim().ifBlank { if (safeRole == "shop") "Print Shop" else "Customer" }.take(100),
                "message" to cleanMsg,
                "source" to safeSource,
                "createdAt" to FieldValue.serverTimestamp(),
            )
            db.collection("public_shops")
                .document(publicShopId)
                .collection("remote_orders")
                .document(safeOrderId)
                .collection("messages")
                .document(msgId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            handleFirestoreError(e, "create", path)
            Result.failure(e)
        }
    }

    fun listenOrderMessages(
        shopIdOrLocalId: String,
        orderId: String,
        isOwnerRole: Boolean,
        onMessages: (List<OrderMessageEntity>) -> Unit,
    ): com.google.firebase.firestore.ListenerRegistration? {
        if (currentUid() == null || shopIdOrLocalId.isBlank() || orderId.isBlank()) return null
        val publicShopId = if (isOwnerRole) resolvePublicShopId(shopIdOrLocalId) else shopIdOrLocalId
        val safeOrderId = orderId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
        return db.collection("public_shops")
            .document(publicShopId)
            .collection("remote_orders")
            .document(safeOrderId)
            .collection("messages")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .limit(200)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    if (err != null) {
                        handleFirestoreError(err, "list", "public_shops/$publicShopId/remote_orders/$safeOrderId/messages")
                    }
                    return@addSnapshotListener
                }
                val parsed = snap.documents.mapNotNull { d ->
                    val text = d.getString("message")?.trim().orEmpty()
                    if (text.isEmpty()) return@mapNotNull null
                    val ts = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                    OrderMessageEntity(
                        orderId = safeOrderId,
                        senderRole = if (d.getString("senderRole") == "shop") "shop" else "customer",
                        senderName = d.getString("senderName").orEmpty().ifBlank { "User" },
                        message = text,
                        createdAtMillis = ts,
                    )
                }
                onMessages(parsed)
            }
    }

    private fun parseRemoteOrderDoc(
        shopId: String,
        d: com.google.firebase.firestore.DocumentSnapshot,
    ): OrderEntity? = runCatching {
                        val bw = (d.getLong("bwPages") ?: 0L).toInt()
                        val color = (d.getLong("colorPages") ?: 0L).toInt()
                        val copies = (d.getLong("copies") ?: 1L).toInt().coerceAtLeast(1)
                        val total = d.getDouble("total") ?: 0.0
                        val ts = d.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis()
                        OrderEntity(
                            id = d.id,
                            shopId = d.getString("shopId") ?: shopId,
                            shopName = d.getString("shopName") ?: "Print Shop",
                            customerName = d.getString("customerName") ?: "Web Customer",
                            source = d.getString("source") ?: "online",
                            status = d.getString("status") ?: "requested",
                            fileName = d.getString("fileName") ?: "Document.pdf",
                            filePath = null,
                            mimeType = "application/pdf",
                            fileSizeBytes = 0L,
                            totalPages = (bw + color) * copies,
                            colorPages = color,
                            bwPages = bw,
                            copies = copies,
                            finishingSummary = d.getString("finishingSummary").orEmpty(),
                            deliveryMethod = d.getString("deliveryMethod") ?: "pickup",
                            deliveryAddress = d.getString("deliveryAddress").orEmpty(),
                            distanceKm = 0.0,
                            urgency = "standard",
                            costPrinting = total,
                            costFinishing = 0.0,
                            costDelivery = 0.0,
                            rushMultiplier = 1.0,
                            platformFee = 0.0,
                            total = total,
                            shopPayout = total,
                            pickupCode = d.getString("pickupCode") ?: "0000",
                            folderTag = d.getString("folderTag").orEmpty(),
                            paymentMethod = d.getString("paymentMethod") ?: "cash",
                            paymentStatus = d.getString("paymentStatus") ?: "unpaid",
                            quoteEta = "",
                            quoteNote = d.getString("note").orEmpty(),
                            proofImagePath = null,
                            createdAtMillis = ts,
                            updatedAtMillis = System.currentTimeMillis(),
                        )
                    }.getOrNull()

    private fun handleFirestoreError(error: Exception, operationType: String, path: String) {
        val user = FirebaseAuth.getInstance().currentUser
        val msg = "{\"error\":\"${error.message?.replace("\"", "'")}\",\"operationType\":\"$operationType\",\"path\":\"$path\",\"authUid\":\"${user?.uid.orEmpty()}\"}"
        Log.e("PrintEasyFirestore", msg, error)
    }
}
