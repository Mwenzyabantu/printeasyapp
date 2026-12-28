package com.example.domain

import androidx.compose.runtime.Immutable
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToLong

enum class UrgencyTier(val key: String, val label: String, val etaHint: String) {
    STANDARD("standard", "Standard", "Ready in 1–2 days"),
    EXPRESS("express", "Same Day", "Ready today before close"),
    URGENT("urgent", "Urgent", "Ready in 1–3 hours");

    companion object {
        fun fromKey(raw: String?): UrgencyTier =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: STANDARD
    }
}

enum class DeliveryMethod(val key: String, val label: String) {
    IN_SHOP("in_shop", "In-Shop"),
    PICKUP("pickup", "Pickup"),
    DELIVERY("delivery", "Delivery");

    companion object {
        fun fromKey(raw: String?): DeliveryMethod =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: PICKUP
    }
}

enum class ShopStatus(val key: String, val label: String) {
    ACTIVE("active", "Open"),
    PAUSED("paused", "Paused"),
    CLOSED("closed", "Closed");

    companion object {
        fun fromKey(raw: String?): ShopStatus =
            entries.firstOrNull {
                it.key.equals(raw, ignoreCase = true) ||
                    (raw.equals("busy", ignoreCase = true) && it == PAUSED)
            } ?: ACTIVE
    }
}

enum class SubscriptionPlan(
    val key: String,
    val label: String,
    val monthlyFeeZmw: Double,
    val defaultCommissionPct: Double,
) {
    FREE("free", "Starter", 0.0, 12.0),
    PRO("pro", "Pro Shop", 150.0, 8.0),
    ENTERPRISE("enterprise", "Enterprise", 400.0, 5.0);

    companion object {
        fun fromKey(raw: String?): SubscriptionPlan =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: PRO
    }
}

enum class OrderStatus(val key: String, val label: String) {
    REQUESTED("requested", "Requested"),
    QUOTED("quoted", "Quoted"),
    PRINTING("printing", "Printing"),
    READY_FOR_PICKUP("ready_for_pickup", "Ready"),
    OUT_FOR_DELIVERY("out_for_delivery", "Delivering"),
    COMPLETED("completed", "Completed"),
    DISPUTED("disputed", "Disputed"),
    CANCELLED("cancelled", "Cancelled");

    companion object {
        fun fromKey(raw: String?): OrderStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: REQUESTED
    }
}

@Immutable
data class FinishingSelection(
    val staple: Boolean = false,
    val binding: Boolean = false,
    val lamination: Boolean = false,
    val holePunch: Boolean = false,
) {
    fun summary(): String {
        val list = buildList {
            if (staple) add("Staple")
            if (binding) add("Binding")
            if (lamination) add("Lamination")
            if (holePunch) add("Hole punch")
        }
        return if (list.isEmpty()) "None" else list.joinToString(", ")
    }
}

@Immutable
data class ShopPricing(
    val priceBw: Double,
    val priceColor: Double,
    val staplePrice: Double,
    val bindingPrice: Double,
    val laminationPrice: Double,
    val holePunchPrice: Double,
    val deliveryBaseRate: Double,
    val deliveryGradient: Double,
    val deliveryMinCharge: Double,
    val rushStandard: Double,
    val rushExpress: Double,
    val rushUrgent: Double,
    val commissionPercent: Double,
    val platformFlatFee: Double,
)

@Immutable
data class PriceBreakdown(
    val printingCost: Double,
    val finishingCost: Double,
    val deliveryFee: Double,
    val rushMultiplier: Double,
    val rushSurcharge: Double,
    val subtotal: Double,
    val platformFee: Double,
    val customerTotal: Double,
    val shopPayout: Double,
    val bwSavingsIfAllBw: Double,
)

object PricingEngine {

    /**
     * Exact pricing formula from the PrintEasy spec:
     * - Printing: (bw * bwRate + color * colorRate) * copies
     * - Finishing: sum of selected options * copies (lamination per page? configurable; per document matches business settings)
     * - Delivery: max(minCharge, baseKmRate * distance * exp(-gradient * quantity / 100.0))
     * - Rush: multiplier applied to printing + finishing + delivery
     * - Platform Fee: (subtotal * commissionPct / 100) + flatFee
     */
    fun calculate(
        pricing: ShopPricing,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        distanceKm: Double,
        urgency: UrgencyTier,
    ): PriceBreakdown {
        val safeBw = bwPages.coerceAtLeast(0)
        val safeColor = colorPages.coerceAtLeast(0)
        val safeCopies = copies.coerceAtLeast(1)
        val totalPages = (safeBw + safeColor).coerceAtLeast(1)
        val totalSheets = totalPages * safeCopies

        val printingCost = round2((safeBw * pricing.priceBw + safeColor * pricing.priceColor) * safeCopies)

        var finishingCost = 0.0
        if (finishing.staple) finishingCost += pricing.staplePrice * safeCopies
        if (finishing.binding) finishingCost += pricing.bindingPrice * safeCopies
        if (finishing.lamination) finishingCost += pricing.laminationPrice * safeCopies
        if (finishing.holePunch) finishingCost += pricing.holePunchPrice * safeCopies
        finishingCost = round2(finishingCost)

        val effectiveUrgency = if (deliveryMethod == DeliveryMethod.IN_SHOP) UrgencyTier.STANDARD else urgency
        val deliveryFee = if (deliveryMethod == DeliveryMethod.DELIVERY) {
            calculateDeliveryFee(
                baseRatePerKm = pricing.deliveryBaseRate,
                distanceKm = distanceKm.coerceAtLeast(0.5),
                quantityPages = totalSheets,
                gradient = pricing.deliveryGradient,
                minCharge = pricing.deliveryMinCharge,
            )
        } else {
            0.0
        }

        val rushMultiplier = when (effectiveUrgency) {
            UrgencyTier.STANDARD -> pricing.rushStandard.coerceAtLeast(1.0)
            UrgencyTier.EXPRESS -> pricing.rushExpress.coerceAtLeast(1.0)
            UrgencyTier.URGENT -> pricing.rushUrgent.coerceAtLeast(1.0)
        }

        val baseSubtotal = printingCost + finishingCost + deliveryFee
        val subtotal = round2(baseSubtotal * rushMultiplier)
        val rushSurcharge = round2(subtotal - baseSubtotal)

        val commission = subtotal * (pricing.commissionPercent.coerceIn(0.0, 40.0) / 100.0)
        val platformFee = round2(minOf(subtotal, commission + pricing.platformFlatFee.coerceAtLeast(0.0)))
        val shopPayout = round2(max(0.0, subtotal - platformFee))

        val allBwCost = (totalPages * pricing.priceBw) * safeCopies
        val bwSavings = round2(max(0.0, printingCost - allBwCost))

        return PriceBreakdown(
            printingCost = printingCost,
            finishingCost = finishingCost,
            deliveryFee = deliveryFee,
            rushMultiplier = rushMultiplier,
            rushSurcharge = rushSurcharge,
            subtotal = subtotal,
            platformFee = platformFee,
            customerTotal = subtotal,
            shopPayout = shopPayout,
            bwSavingsIfAllBw = bwSavings,
        )
    }

    fun calculateDeliveryFee(
        baseRatePerKm: Double,
        distanceKm: Double,
        quantityPages: Int,
        gradient: Double,
        minCharge: Double,
    ): Double {
        val raw = baseRatePerKm.coerceAtLeast(0.0) *
            distanceKm.coerceAtLeast(0.5) *
            exp(-gradient.coerceIn(0.0, 1.5) * (quantityPages.coerceAtLeast(1) / 100.0))
        return round2(max(minCharge.coerceAtLeast(0.0), raw))
    }

    /**
     * Generates (pages, feePerPage) curve points for the shop delivery chart.
     */
    fun buildDeliveryPerPageCurve(
        baseRatePerKm: Double,
        distanceKm: Double,
        gradient: Double,
        minCharge: Double,
    ): List<Pair<Int, Double>> {
        val quantities = listOf(1, 5, 10, 20, 40, 60, 80, 100, 150, 200)
        return quantities.map { q ->
            val total = calculateDeliveryFee(baseRatePerKm, distanceKm, q, gradient, minCharge)
            q to round2(total / q.toDouble())
        }
    }

    /**
     * Plain-English delivery tier calculation for shop owners:
     * - If flatRateEnabled: flat fee for every delivery
     * - Otherwise: baseFee covers up to baseKm, plus extraPerKm beyond baseKm
     * - If freeAbove > 0 and orderSubtotal >= freeAbove: free delivery (K0.00)
     */
    fun calculateSimpleDeliveryFee(
        distanceKm: Double,
        flatRateEnabled: Boolean,
        flatFee: Double,
        baseFee: Double,
        baseKm: Double,
        extraPerKm: Double,
        orderSubtotal: Double = 0.0,
        freeAbove: Double = 0.0,
    ): Double {
        if (freeAbove > 0.0 && orderSubtotal >= freeAbove) return 0.0
        if (flatRateEnabled) return round2(flatFee.coerceAtLeast(0.0))
        val safeDist = distanceKm.coerceAtLeast(0.0)
        val safeBaseKm = baseKm.coerceAtLeast(0.0)
        val extraDist = max(0.0, safeDist - safeBaseKm)
        return round2(baseFee.coerceAtLeast(0.0) + extraDist * extraPerKm.coerceAtLeast(0.0))
    }

    fun formatDeliveryExamples(
        flatRateEnabled: Boolean,
        flatFee: Double,
        baseFee: Double,
        baseKm: Double,
        extraPerKm: Double,
    ): String {
        val f2 = calculateSimpleDeliveryFee(2.0, flatRateEnabled, flatFee, baseFee, baseKm, extraPerKm)
        val f5 = calculateSimpleDeliveryFee(5.0, flatRateEnabled, flatFee, baseFee, baseKm, extraPerKm)
        val f10 = calculateSimpleDeliveryFee(10.0, flatRateEnabled, flatFee, baseFee, baseKm, extraPerKm)
        return "2 km → ${formatKwacha(f2)} · 5 km → ${formatKwacha(f5)} · 10 km → ${formatKwacha(f10)}"
    }

    fun formatKwacha(amount: Double): String = "K%.2f".format(amount)

    fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0
}
