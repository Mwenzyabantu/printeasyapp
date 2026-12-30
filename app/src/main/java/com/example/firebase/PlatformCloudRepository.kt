package com.example.firebase

import android.content.Context
import com.example.R
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

/**
 * Cloud repository for Print Easy's subscription revenue engine, Founder Command Center,
 * shop moderation/verification, disputes, broadcast announcements, and payment proof verification.
 * Every mutation strictly aligns with firestore.rules.
 */
class PlatformCloudRepository(context: Context) {
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        context.getString(R.string.firestore_database_id),
    )

    private fun currentUid(): String? = FirebaseAuth.getInstance().currentUser?.uid

    suspend fun fetchPlatformConfig(): Result<PlatformCloudConfigDto> = try {
        val snap = db.collection("platform_config").document("global").get().await()
        val cfg = snap.toObject(PlatformCloudConfigDto::class.java) ?: PlatformCloudConfigDto()
        Result.success(cfg)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun savePlatformConfig(config: PlatformCloudConfigDto): Result<Unit> = try {
        if (currentUid() == null) return Result.failure(IllegalStateException("Not signed in."))
        val payload = hashMapOf<String, Any>(
            "starterMonthlyZmw" to config.starterMonthlyZmw.coerceIn(0.0, 100000.0),
            "growthMonthlyZmw" to config.growthMonthlyZmw.coerceIn(0.0, 100000.0),
            "proMonthlyZmw" to config.proMonthlyZmw.coerceIn(0.0, 100000.0),
            "trialDays" to config.trialDays.coerceIn(0, 90),
            "fileRetentionHours" to config.fileRetentionHours.coerceIn(1, 720),
            "disputeWindowHours" to config.disputeWindowHours.coerceIn(1, 720),
            "mtnCollectionNumber" to config.mtnCollectionNumber.take(40),
            "airtelCollectionNumber" to config.airtelCollectionNumber.take(40),
            "zamtelCollectionNumber" to config.zamtelCollectionNumber.take(40),
            "collectionAccountName" to config.collectionAccountName.take(120),
            "maintenanceNotice" to config.maintenanceNotice.take(400),
            "founderEmail" to config.founderEmail.take(160),
            "founderPhone" to config.founderPhone.take(40),
            "founderLocation" to config.founderLocation.take(200),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.collection("platform_config").document("global").set(payload, SetOptions.merge()).await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun submitSubscriptionRequest(
        shopId: String,
        shopName: String,
        planKey: String,
        amountZmw: Double,
        paymentNetwork: String,
        transactionRef: String,
        receiptNote: String,
        monthsCount: Int = 1,
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required."))
        val reqId = "sub_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val safeShopId = shopId.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "shop_owner_primary" }
        return try {
            val payload = hashMapOf<String, Any>(
                "shopId" to safeShopId,
                "shopName" to shopName.take(120).ifBlank { "Print Shop" },
                "ownerUid" to uid,
                "planKey" to if (planKey in listOf("starter", "growth", "pro")) planKey else "starter",
                "amountZmw" to amountZmw.coerceIn(0.0, 100000.0),
                "paymentNetwork" to if (paymentNetwork in listOf("mtn_momo", "airtel_money", "zamtel_money", "bank_transfer")) paymentNetwork else "mtn_momo",
                "transactionRef" to transactionRef.trim().take(120),
                "receiptNote" to receiptNote.trim().take(300),
                "status" to "pending",
                "monthsCount" to monthsCount.coerceIn(1, 12),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("subscription_requests").document(reqId).set(payload).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMySubscriptionRequests(): Result<List<SubscriptionRequestDto>> {
        val uid = currentUid() ?: return Result.success(emptyList())
        return try {
            val snap = db.collection("subscription_requests")
                .whereEqualTo("ownerUid", uid)
                .get()
                .await()
            val list = snap.documents.mapNotNull { it.toObject(SubscriptionRequestDto::class.java) }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAllSubscriptionRequests(): Result<List<SubscriptionRequestDto>> = try {
        val snap = db.collection("subscription_requests").get().await()
        val list = snap.documents.mapNotNull { it.toObject(SubscriptionRequestDto::class.java) }
            .sortedWith(compareBy<SubscriptionRequestDto> { if (it.status == "pending") 0 else 1 }.thenByDescending { it.createdAt?.seconds ?: 0L })
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun reviewSubscriptionRequest(
        request: SubscriptionRequestDto,
        approve: Boolean,
        founderNote: String,
    ): Result<Unit> = try {
        val newStatus = if (approve) "approved" else "rejected"
        val reqRef = db.collection("subscription_requests").document(request.id)
        reqRef.set(
            hashMapOf<String, Any>(
                "status" to newStatus,
                "founderNote" to founderNote.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()

        if (approve && request.shopId.isNotBlank()) {
            val expiresMs = System.currentTimeMillis() + (request.monthsCount.coerceIn(1, 12) * 30L * 24L * 60L * 60L * 1000L)
            db.collection("public_shops").document(request.shopId).set(
                hashMapOf<String, Any>(
                    "planKey" to request.planKey,
                    "subscriptionStatus" to "active",
                    "subscriptionExpiresAtMillis" to expiresMs,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
        }
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateShopFounderStatus(
        shopId: String,
        isVerified: Boolean? = null,
        moderationStatus: String? = null,
        planKey: String? = null,
        subscriptionStatus: String? = null,
        subscriptionExpiresAtMillis: Long? = null,
    ): Result<Unit> = try {
        val updates = hashMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
        if (isVerified != null) updates["isVerified"] = isVerified
        if (moderationStatus != null && moderationStatus in listOf("active", "warned", "suspended")) {
            updates["moderationStatus"] = moderationStatus
        }
        if (planKey != null && planKey in listOf("trial", "starter", "growth", "pro")) {
            updates["planKey"] = planKey
        }
        if (subscriptionStatus != null && subscriptionStatus in listOf("trial", "active", "expiring", "expired")) {
            updates["subscriptionStatus"] = subscriptionStatus
        }
        if (subscriptionExpiresAtMillis != null && subscriptionExpiresAtMillis >= 0L) {
            updates["subscriptionExpiresAtMillis"] = subscriptionExpiresAtMillis
        }
        db.collection("public_shops").document(shopId).set(updates, SetOptions.merge()).await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun createDispute(
        orderId: String,
        shopId: String,
        shopName: String,
        pickupCode: String,
        raisedByRole: String,
        reason: String,
        orderTotal: Double,
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required."))
        val safeId = "dsp_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return try {
            val payload = hashMapOf<String, Any>(
                "orderId" to orderId.take(128),
                "shopId" to shopId.take(128),
                "shopName" to shopName.take(120).ifBlank { "Print Shop" },
                "pickupCode" to pickupCode.take(16),
                "raisedByUid" to uid,
                "raisedByRole" to if (raisedByRole == "shop") "shop" else "customer",
                "reason" to reason.trim().take(600),
                "status" to "open",
                "orderTotal" to orderTotal.coerceIn(0.0, 1000000.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("disputes").document(safeId).set(payload).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAllDisputes(): Result<List<DisputeDto>> = try {
        val snap = db.collection("disputes").get().await()
        val list = snap.documents.mapNotNull { it.toObject(DisputeDto::class.java) }
            .sortedWith(compareBy<DisputeDto> { if (it.status in listOf("open", "reviewing")) 0 else 1 }.thenByDescending { it.createdAt?.seconds ?: 0L })
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun resolveDispute(
        disputeId: String,
        newStatus: String,
        resolutionNote: String,
    ): Result<Unit> = try {
        db.collection("disputes").document(disputeId).set(
            hashMapOf<String, Any>(
                "status" to if (newStatus in listOf("open", "reviewing", "resolved", "refunded")) newStatus else "resolved",
                "resolutionNote" to resolutionNote.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchAnnouncements(
        audienceFilter: String? = null,
        shopPublicId: String? = null,
    ): Result<List<AnnouncementDto>> = try {
        val snap = db.collection("announcements").get().await()
        val list = snap.documents.mapNotNull { it.toObject(AnnouncementDto::class.java) }
            .filter { ann ->
                if (!ann.active) return@filter false
                val audOk = audienceFilter == null || ann.audience == "all" || ann.audience == audienceFilter
                val targetOk = ann.targetShopIds.isEmpty() ||
                    audienceFilter != "shops" ||
                    (shopPublicId != null && shopPublicId in ann.targetShopIds)
                audOk && targetOk
            }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun publishAnnouncement(
        title: String,
        body: String,
        audience: String,
        severity: String,
        targetShopIds: List<String> = emptyList(),
    ): Result<Unit> = try {
        val id = "ann_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val payload = hashMapOf<String, Any>(
            "title" to title.trim().take(120),
            "body" to body.trim().take(600),
            "audience" to if (audience in listOf("all", "shops", "customers")) audience else "all",
            "targetShopIds" to if (audience == "shops") targetShopIds.take(100) else emptyList<String>(),
            "severity" to if (severity in listOf("info", "warning", "promo")) severity else "info",
            "active" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        db.collection("announcements").document(id).set(payload).await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteAnnouncement(id: String): Result<Unit> = try {
        db.collection("announcements").document(id).delete().await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun submitCustomerPaymentProof(
        shopPublicId: String,
        orderId: String,
        transactionRef: String,
    ): Result<Unit> = try {
        db.collection("public_shops")
            .document(shopPublicId)
            .collection("remote_orders")
            .document(orderId)
            .set(
                hashMapOf<String, Any>(
                    "paymentProofRef" to transactionRef.trim().take(120),
                    "paymentProofStatus" to "submitted",
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun verifyOwnerPaymentProof(
        shopPublicId: String,
        orderId: String,
        verified: Boolean,
    ): Result<Unit> = try {
        val updates = hashMapOf<String, Any>(
            "paymentProofStatus" to if (verified) "verified" else "rejected",
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (verified) updates["paymentStatus"] = "paid"
        db.collection("public_shops")
            .document(shopPublicId)
            .collection("remote_orders")
            .document(orderId)
            .set(updates, SetOptions.merge())
            .await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Staff Join Requests & Staff Member RBAC ---
    suspend fun submitStaffJoinRequest(
        shop: PublicShopDirectoryItem,
    ): Result<Unit> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google first."))
        val safeId = "stf_${user.uid.take(20)}_${shop.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40)}"
        val displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Staff Member"
        return try {
            db.collection("staff_join_requests").document(safeId).set(
                hashMapOf<String, Any>(
                    "shopId" to shop.id,
                    "shopName" to shop.name.take(120),
                    "shopCode" to shop.shopCode.take(20),
                    "requesterUid" to user.uid,
                    "requesterName" to displayName.take(120),
                    "requesterEmail" to user.email.orEmpty().take(160),
                    "status" to "pending",
                    "ownerNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMyStaffRequests(): Result<List<StaffJoinRequestDto>> {
        val uid = currentUid() ?: return Result.success(emptyList())
        return try {
            val snap = db.collection("staff_join_requests")
                .whereEqualTo("requesterUid", uid)
                .get()
                .await()
            val list = snap.documents.mapNotNull { it.toObject(StaffJoinRequestDto::class.java) }
                .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchIncomingStaffRequests(shopPublicId: String): Result<List<StaffJoinRequestDto>> {
        if (shopPublicId.isBlank() || currentUid() == null) return Result.success(emptyList())
        return try {
            val snap = db.collection("staff_join_requests")
                .whereEqualTo("shopId", shopPublicId)
                .get()
                .await()
            val list = snap.documents.mapNotNull { it.toObject(StaffJoinRequestDto::class.java) }
                .sortedWith(compareBy<StaffJoinRequestDto> { if (it.status == "pending") 0 else 1 }.thenByDescending { it.createdAt?.seconds ?: 0L })
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reviewStaffJoinRequest(
        request: StaffJoinRequestDto,
        approve: Boolean,
        ownerNote: String = "",
    ): Result<Unit> = try {
        val reqRef = db.collection("staff_join_requests").document(request.id)
        reqRef.set(
            hashMapOf<String, Any>(
                "status" to if (approve) "approved" else "rejected",
                "ownerNote" to ownerNote.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()

        if (approve && request.shopId.isNotBlank() && request.requesterUid.isNotBlank()) {
            db.collection("public_shops")
                .document(request.shopId)
                .collection("staff_members")
                .document(request.requesterUid)
                .set(
                    hashMapOf<String, Any>(
                        "uid" to request.requesterUid,
                        "shopId" to request.shopId,
                        "shopName" to request.shopName.take(120),
                        "shopCode" to request.shopCode.take(20),
                        "displayName" to request.requesterName.take(120),
                        "email" to request.requesterEmail.take(160),
                        "roleLabel" to "Staff Member",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                    SetOptions.merge(),
                ).await()
        }
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchShopStaffMembers(shopPublicId: String): Result<List<StaffMemberDto>> {
        if (shopPublicId.isBlank() || currentUid() == null) return Result.success(emptyList())
        return try {
            val snap = db.collection("public_shops")
                .document(shopPublicId)
                .collection("staff_members")
                .get()
                .await()
            val list = snap.documents.mapNotNull { it.toObject(StaffMemberDto::class.java) }
                .filter { it.active }
            Result.success(list)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun removeStaffMember(shopPublicId: String, memberUid: String): Result<Unit> = try {
        db.collection("public_shops")
            .document(shopPublicId)
            .collection("staff_members")
            .document(memberUid)
            .delete()
            .await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Founder-Managed B2B / Partner Wallets ---
    suspend fun fetchFounderWallets(): Result<List<FounderWalletDto>> = try {
        val snap = db.collection("founder_wallets").get().await()
        val list = snap.documents.mapNotNull { it.toObject(FounderWalletDto::class.java) }
            .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveFounderWallet(wallet: FounderWalletDto): Result<Unit> = try {
        val id = wallet.id.ifBlank { "fw_${UUID.randomUUID().toString().replace("-", "").take(14)}" }
        val payload = hashMapOf<String, Any>(
            "orgName" to wallet.orgName.trim().take(140),
            "contactName" to wallet.contactName.trim().take(120),
            "phone" to wallet.phone.trim().take(40),
            "openingAmountZmw" to wallet.openingAmountZmw.coerceAtLeast(0.0),
            "balanceZmw" to wallet.balanceZmw.coerceAtLeast(0.0),
            "note" to wallet.note.trim().take(400),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        if (wallet.id.isBlank()) payload["createdAt"] = FieldValue.serverTimestamp()
        db.collection("founder_wallets").document(id).set(payload, SetOptions.merge()).await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteFounderWallet(walletId: String): Result<Unit> = try {
        db.collection("founder_wallets").document(walletId).delete().await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Founder Team Join Requests & Platform Admin Approvals ---
    suspend fun isApprovedPlatformAdmin(uid: String): Boolean = try {
        val snap = db.collection("platform_admins").document(uid).get().await()
        snap.exists() && snap.getBoolean("active") == true
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        false
    }

    suspend fun submitFounderJoinRequest(reason: String = ""): Result<FounderJoinRequestDto> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google first."))
        val safeId = "fjr_${user.uid.take(24)}"
        val displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Applicant"
        return try {
            db.collection("founder_join_requests").document(safeId).set(
                hashMapOf<String, Any>(
                    "requesterUid" to user.uid,
                    "requesterName" to displayName.take(120),
                    "requesterEmail" to user.email.orEmpty().take(160),
                    "reason" to reason.trim().take(500),
                    "status" to "pending",
                    "reviewNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(
                FounderJoinRequestDto(
                    id = safeId,
                    requesterUid = user.uid,
                    requesterName = displayName,
                    requesterEmail = user.email.orEmpty(),
                    reason = reason.trim(),
                    status = "pending",
                ),
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchMyFounderRequest(): Result<FounderJoinRequestDto?> {
        val uid = currentUid() ?: return Result.success(null)
        return try {
            val snap = db.collection("founder_join_requests").whereEqualTo("requesterUid", uid).get().await()
            val req = snap.documents.mapNotNull { it.toObject(FounderJoinRequestDto::class.java) }
                .maxByOrNull { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
            Result.success(req)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAllFounderRequests(): Result<List<FounderJoinRequestDto>> = try {
        val snap = db.collection("founder_join_requests").get().await()
        val list = snap.documents.mapNotNull { it.toObject(FounderJoinRequestDto::class.java) }
            .sortedWith(compareBy<FounderJoinRequestDto> { if (it.status == "pending") 0 else 1 }.thenByDescending { it.createdAt?.seconds ?: 0L })
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun reviewFounderJoinRequest(
        req: FounderJoinRequestDto,
        approve: Boolean,
        note: String = "",
    ): Result<Unit> = try {
        db.collection("founder_join_requests").document(req.id).set(
            hashMapOf<String, Any>(
                "status" to if (approve) "approved" else "rejected",
                "reviewNote" to note.trim().take(400),
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
            SetOptions.merge(),
        ).await()
        if (approve && req.requesterUid.isNotBlank()) {
            db.collection("platform_admins").document(req.requesterUid).set(
                hashMapOf<String, Any>(
                    "uid" to req.requesterUid,
                    "email" to req.requesterEmail,
                    "displayName" to req.requesterName,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
        } else if (req.requesterUid.isNotBlank()) {
            runCatching { db.collection("platform_admins").document(req.requesterUid).delete().await() }
        }
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Direct Founder Feedback Chat (text, voice note, transcript, photo) ---
    suspend fun ensureMyFeedbackThread(
        role: String,
        shopName: String = "",
    ): Result<FeedbackThreadDto> {
        val user = FirebaseAuth.getInstance().currentUser
            ?: return Result.failure(IllegalStateException("Sign in required."))
        val threadId = "fb_${user.uid.take(24)}_${role.take(8)}"
        val name = user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "PrintEasy User"
        return try {
            val ref = db.collection("feedback_threads").document(threadId)
            val snap = ref.get().await()
            if (!snap.exists()) {
                ref.set(
                    hashMapOf<String, Any>(
                        "senderUid" to user.uid,
                        "senderName" to name.take(120),
                        "senderEmail" to user.email.orEmpty().take(160),
                        "senderRole" to if (role == "shop") "shop" else "customer",
                        "shopName" to shopName.take(120),
                        "lastMessage" to "",
                        "hasUnreadFounder" to false,
                        "hasUnreadUser" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            val fresh = ref.get().await().toObject(FeedbackThreadDto::class.java)
                ?: FeedbackThreadDto(id = threadId, senderUid = user.uid, senderName = name, senderEmail = user.email.orEmpty(), senderRole = role, shopName = shopName)
            Result.success(fresh)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchAllFeedbackThreads(): Result<List<FeedbackThreadDto>> = try {
        val snap = db.collection("feedback_threads").get().await()
        val list = snap.documents.mapNotNull { it.toObject(FeedbackThreadDto::class.java) }
            .sortedWith(compareBy<FeedbackThreadDto> { if (it.hasUnreadFounder) 0 else 1 }.thenByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L })
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun fetchFeedbackMessages(threadId: String): Result<List<FeedbackMessageDto>> = try {
        val snap = db.collection("feedback_threads").document(threadId).collection("messages").get().await()
        val list = snap.documents.mapNotNull { it.toObject(FeedbackMessageDto::class.java) }
            .sortedBy { it.createdAt?.seconds ?: 0L }
        Result.success(list)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun sendFeedbackMessage(
        threadId: String,
        senderRole: String, // customer | shop | founder
        senderName: String,
        text: String,
        voiceTranscript: String = "",
        audioBase64: String = "",
        photoBase64: String = "",
    ): Result<Unit> {
        val uid = currentUid() ?: return Result.failure(IllegalStateException("Sign in required."))
        val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val preview = when {
            text.isNotBlank() -> text.trim().take(120)
            voiceTranscript.isNotBlank() -> "Voice: ${voiceTranscript.trim().take(100)}"
            audioBase64.isNotBlank() -> "Voice note"
            photoBase64.isNotBlank() -> "Photo attached"
            else -> "Message"
        }
        return try {
            val ref = db.collection("feedback_threads").document(threadId)
            ref.collection("messages").document(msgId).set(
                hashMapOf<String, Any>(
                    "senderUid" to uid,
                    "senderRole" to senderRole,
                    "senderName" to senderName.take(120),
                    "text" to text.trim().take(2000),
                    "voiceTranscript" to voiceTranscript.trim().take(2000),
                    "audioBase64" to audioBase64.take(400_000),
                    "photoBase64" to photoBase64.take(260_000),
                    "createdAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            ref.set(
                hashMapOf<String, Any>(
                    "lastMessage" to preview,
                    "hasUnreadFounder" to (senderRole != "founder"),
                    "hasUnreadUser" to (senderRole == "founder"),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                SetOptions.merge(),
            ).await()
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markFeedbackRead(threadId: String, asFounder: Boolean): Result<Unit> = try {
        val field = if (asFounder) "hasUnreadFounder" else "hasUnreadUser"
        db.collection("feedback_threads").document(threadId)
            .set(hashMapOf<String, Any>(field to false, "updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge())
            .await()
        Result.success(Unit)
    } catch (ce: CancellationException) {
        throw ce
    } catch (e: Exception) {
        Result.failure(e)
    }

    companion object {
        /**
         * Fuzzy-matches shop names even with partial words, extra spaces, or typos (Levenshtein similarity).
         */
        fun findMatchingShops(shops: List<PublicShopDirectoryItem>, rawQuery: String): List<PublicShopDirectoryItem> {
            val q = rawQuery.trim().lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ")
            if (q.length < 2) return emptyList()
            val qTokens = q.split(" ").filter { it.length >= 2 }

            return shops
                .filter { it.moderationStatus != "suspended" }
                .mapNotNull { shop ->
                    val nameClean = shop.name.lowercase().replace(Regex("[^a-z0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()
                    val codeClean = shop.shopCode.lowercase()
                    val score = when {
                        codeClean == q -> 100
                        nameClean == q -> 100
                        nameClean.contains(q) -> 85
                        q.contains(nameClean) && nameClean.length >= 3 -> 78
                        else -> {
                            val nameTokens = nameClean.split(" ").filter { it.length >= 2 }
                            var best = similarityPercent(q, nameClean)
                            for (qt in qTokens) {
                                for (nt in nameTokens) {
                                    if (nt.contains(qt) || qt.contains(nt)) {
                                        best = maxOf(best, 72)
                                    } else {
                                        best = maxOf(best, similarityPercent(qt, nt))
                                    }
                                }
                            }
                            best
                        }
                    }
                    if (score >= 48) shop to score else null
                }
                .sortedByDescending { it.second }
                .map { it.first }
                .take(8)
        }

        private fun similarityPercent(a: String, b: String): Int {
            if (a.isEmpty() || b.isEmpty()) return 0
            val dist = levenshtein(a, b)
            val maxLen = maxOf(a.length, b.length)
            return (((maxLen - dist).toFloat() / maxLen.toFloat()) * 100).toInt().coerceIn(0, 100)
        }

        private fun levenshtein(a: String, b: String): Int {
            val dp = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                var prev = i - 1
                dp[0] = i
                for (j in 1..b.length) {
                    val temp = dp[j]
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    dp[j] = minOf(dp[j] + 1, dp[j - 1] + 1, prev + cost)
                    prev = temp
                }
            }
            return dp[b.length]
        }
    }
}

