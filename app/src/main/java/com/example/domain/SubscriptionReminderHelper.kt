package com.example.domain

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeout

data class SubscriptionBannerState(
    val daysLeft: Int,
    val title: String,
    val message: String,
    val isSticky: Boolean, // true once deadline has passed — cannot be dismissed
    val severity: String, // "info" | "warning" | "expired"
)

/**
 * Escalating subscription renewal reminders:
 * - Before expiry: dismissible, message evolves & reappears more frequently as deadline nears.
 * - Past expiry: sticky & non-dismissible until paid; shop hidden from customers the next day.
 */
object SubscriptionReminderHelper {
    private const val PREFS = "print_easy_sub_reminders"

    fun computeBannerState(
        context: Context,
        shopId: String,
        shopName: String,
        planKey: String,
        expiresAtMillis: Long,
        status: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): SubscriptionBannerState? {
        if (expiresAtMillis <= 0L && status != "expired") return null
        val diffMs = expiresAtMillis - nowMillis
        val daysLeft = if (status == "expired" && expiresAtMillis <= 0L) {
            -1
        } else if (diffMs >= 0L) {
            (diffMs / 86_400_000L).toInt()
        } else {
            -(((-diffMs) + 86_399_999L) / 86_400_000L).toInt()
        }

        // Only remind within 7 days of expiry or after expiry
        if (daysLeft > 7) return null

        val isSticky = daysLeft < 0
        if (!isSticky) {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val lastDismissed = prefs.getLong("dismissed_${shopId}", 0L)
            val cooldownMs = when {
                daysLeft == 0 -> 60 * 60_000L          // Due today: reappears every 1 hour
                daysLeft == 1 -> 4 * 60 * 60_000L      // 1 day left: every 4 hours
                daysLeft <= 3 -> 12 * 60 * 60_000L     // 2-3 days left: every 12 hours
                else -> 24 * 60 * 60_000L              // 4-7 days left: daily
            }
            if (nowMillis - lastDismissed < cooldownMs) return null
        }

        val planLabel = planKey.replaceFirstChar { it.uppercase() }.ifBlank { "Pro Studio" }
        return when {
            daysLeft < 0 -> SubscriptionBannerState(
                daysLeft = daysLeft,
                title = "Subscription Expired — Action Required",
                message = "$shopName's $planLabel plan has expired and your shop is hidden from customers. Renew now to go live again.",
                isSticky = true,
                severity = "expired",
            )
            daysLeft == 0 -> SubscriptionBannerState(
                daysLeft = 0,
                title = "Final Day: Plan Ends Today",
                message = "Today is the last day of your $planLabel plan. Renew before midnight so customers can keep finding $shopName tomorrow.",
                isSticky = false,
                severity = "warning",
            )
            daysLeft == 1 -> SubscriptionBannerState(
                daysLeft = 1,
                title = "Tomorrow Is Renewal Day",
                message = "Just 1 day left on $shopName's $planLabel plan. Renew now to avoid losing customer visibility.",
                isSticky = false,
                severity = "warning",
            )
            daysLeft <= 3 -> SubscriptionBannerState(
                daysLeft = daysLeft,
                title = "$daysLeft Days Left on Your Plan",
                message = "Friendly reminder: $shopName's $planLabel plan renews in $daysLeft days. Tap Renew to submit your MoMo reference.",
                isSticky = false,
                severity = "warning",
            )
            else -> SubscriptionBannerState(
                daysLeft = daysLeft,
                title = "Upcoming Renewal in $daysLeft Days",
                message = "Heads up! Your $planLabel plan for $shopName runs until ${daysLeft} days from now. Renew early anytime to stay uninterrupted.",
                isSticky = false,
                severity = "info",
            )
        }
    }

    fun dismissUntilNextCooldown(context: Context, shopId: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong("dismissed_$shopId", System.currentTimeMillis())
            .apply()
    }

    suspend fun draftAiReminderMessage(
        shopName: String,
        planKey: String,
        daysLeft: Int,
    ): String {
        val urgency = when {
            daysLeft < 0 -> "expired ${-daysLeft} day(s) ago and the shop listing is paused until renewed"
            daysLeft == 0 -> "expires today at midnight; tomorrow customers won't see the shop"
            daysLeft == 1 -> "expires tomorrow"
            else -> "expires in $daysLeft days"
        }
        return try {
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = "gemini-3.5-flash-lite",
                generationConfig = generationConfig {
                    temperature = 0.45f
                    maxOutputTokens = 220
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                },
            )
            val prompt = content {
                text(
                    "Write one warm, concise, professional 2-sentence subscription renewal reminder banner for a Zambian print shop called \"$shopName\" " +
                        "whose \"$planKey\" plan $urgency. Mention renewing in PrintEasy Operations Hub. No markdown or quotes."
                )
            }
            withTimeout(12_000L) {
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { sb.append(it.text.orEmpty()) }
                sb.toString().trim().ifBlank { fallbackDraft(shopName, planKey, daysLeft) }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            fallbackDraft(shopName, planKey, daysLeft)
        }
    }

    private fun fallbackDraft(shopName: String, planKey: String, daysLeft: Int): String = when {
        daysLeft < 0 -> "Hi $shopName, your $planKey plan has expired and your shop is currently hidden from customers. Renew in Operations Hub → Subscriptions to restore your listing immediately."
        daysLeft == 0 -> "Final reminder for $shopName: your $planKey plan ends today. Renew before midnight so customers keep seeing your shop tomorrow."
        else -> "Friendly reminder for $shopName: your $planKey plan renews in $daysLeft day${if (daysLeft == 1) "" else "s"}. Submit your renewal anytime in Operations Hub to stay live."
    }
}
