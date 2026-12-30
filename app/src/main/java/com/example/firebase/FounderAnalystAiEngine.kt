package com.example.firebase

import org.json.JSONArray
import org.json.JSONObject

/**
 * Isolated AI context for the Print Easy Founder.
 * Physically contains ONLY aggregated/anonymized platform metrics, shop health counts,
 * subscription tier breakdown, and escalated dispute summaries (zero private customer files or phone numbers).
 */
data class FounderAiContext(
    val publicShops: List<PublicShopDirectoryItem>,
    val subscriptionRequests: List<SubscriptionRequestDto>,
    val disputes: List<DisputeDto>,
    val wallets: List<FounderWalletDto> = emptyList(),
    val config: PlatformCloudConfigDto,
    val activeAnnouncementsCount: Int,
)

class FounderAnalystAiEngine {
    suspend fun ask(context: FounderAiContext, question: String): Result<RoleAiReply> {
        val now = System.currentTimeMillis()
        val sevenDaysMs = 7L * 24L * 60L * 60L * 1000L
        val byPlan = context.publicShops.groupingBy { it.planKey.ifBlank { "trial" } }.eachCount()
        val byMod = context.publicShops.groupingBy { it.moderationStatus.ifBlank { "active" } }.eachCount()
        val expiringSoon = context.publicShops.count {
            it.subscriptionExpiresAtMillis in (now + 1)..(now + sevenDaysMs)
        }
        val approvedRevenue = context.subscriptionRequests.filter { it.status == "approved" }.sumOf { it.amountZmw }
        val pendingRevenue = context.subscriptionRequests.filter { it.status == "pending" }.sumOf { it.amountZmw }

        val payload = JSONObject().apply {
            put("platformSummary", JSONObject().apply {
                put("totalShops", context.publicShops.size)
                put("verifiedShops", context.publicShops.count { it.isVerified })
                put("unverifiedShops", context.publicShops.count { !it.isVerified })
                put("wifiEnabledShops", context.publicShops.count { it.lanServerUrl.isNotBlank() })
                put("activeShops", context.publicShops.count { it.status == "active" })
                put("expiringWithin7Days", expiringSoon)
                put("activeAnnouncements", context.activeAnnouncementsCount)
                put("partnerWalletCount", context.wallets.size)
                put("partnerWalletTotalZmw", context.wallets.sumOf { it.balanceZmw })
            })
            put("partnerWallets", JSONArray().apply {
                context.wallets.take(25).forEach { w ->
                    put(JSONObject().apply {
                        put("org", w.orgName)
                        put("contact", w.contactName)
                        put("openingAmountZmw", w.openingAmountZmw)
                        put("balanceZmw", w.balanceZmw)
                    })
                }
            })
            put("plansConfigZmw", JSONObject().apply {
                put("starterMonthly", context.config.starterMonthlyZmw)
                put("growthMonthly", context.config.growthMonthlyZmw)
                put("proMonthly", context.config.proMonthlyZmw)
                put("trialDays", context.config.trialDays)
            })
            put("planBreakdown", JSONObject(byPlan))
            put("moderationBreakdown", JSONObject(byMod))
            put("subscriptionMetrics", JSONObject().apply {
                put("approvedRevenueZmw", approvedRevenue)
                put("pendingApprovalsCount", context.subscriptionRequests.count { it.status == "pending" })
                put("pendingRevenueZmw", pendingRevenue)
                put("rejectedCount", context.subscriptionRequests.count { it.status == "rejected" })
            })
            put("shopDirectoryOverview", JSONArray().apply {
                context.publicShops.take(30).forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("area", s.location.ifBlank { s.landmarkDirections })
                        put("status", s.status)
                        put("mod", s.moderationStatus)
                        put("verified", s.isVerified)
                        put("plan", s.planKey)
                        put("hasWifi", s.lanServerUrl.isNotBlank())
                        put("bwPrice", s.priceBw)
                    })
                }
            })
            put("openDisputes", JSONArray().apply {
                context.disputes.filter { it.status in listOf("open", "reviewing") }.take(15).forEach { d ->
                    put(JSONObject().apply {
                        put("shop", d.shopName)
                        put("role", d.raisedByRole)
                        put("status", d.status)
                        put("totalZmw", d.orderTotal)
                        put("reasonBrief", d.reason.take(120))
                    })
                }
            })
        }

        return RoleAiGuard.runScopedQuery(
            role = AiRoleScope.FOUNDER,
            roleRules = "You are PrintEasy Copilot for the FOUNDER. Act like a sharp executive assistant analyzing platform growth, shop health, monthly subscriptions, partner/B2B wallets, dispute triage, and drafting owner/customer broadcasts. Use markdownTable when summarizing comparisons or shop lists. Only decline completely unrelated trivia or raw private customer files.",
            scopedContextJson = payload.toString(),
            question = question,
            preferRichModel = true,
        )
    }
}
