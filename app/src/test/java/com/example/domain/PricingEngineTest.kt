package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PricingEngineTest {

    private val defaultPricing = ShopPricing(
        priceBw = 1.50,
        priceColor = 5.00,
        staplePrice = 2.00,
        bindingPrice = 15.00,
        laminationPrice = 10.00,
        holePunchPrice = 1.00,
        deliveryBaseRate = 20.00,
        deliveryGradient = 0.25,
        deliveryMinCharge = 10.00,
        rushStandard = 1.0,
        rushExpress = 1.5,
        rushUrgent = 2.0,
        commissionPercent = 10.0,
        platformFlatFee = 0.50,
    )

    @Test
    fun `calculates printing, finishing, rush, and B2B commission split accurately`() {
        val result = PricingEngine.calculate(
            pricing = defaultPricing,
            bwPages = 8,
            colorPages = 2,
            copies = 2,
            finishing = FinishingSelection(staple = true, binding = true),
            deliveryMethod = DeliveryMethod.PICKUP,
            distanceKm = 0.0,
            urgency = UrgencyTier.EXPRESS,
        )
        // Printing: (8*1.5 + 2*5.0) * 2 = 22 * 2 = 44.00
        assertEquals(44.00, result.printingCost, 0.001)
        // Finishing: (2 + 15) * 2 = 34.00
        assertEquals(34.00, result.finishingCost, 0.001)
        assertEquals(0.00, result.deliveryFee, 0.001)
        // Subtotal with Express 1.5x: (44 + 34) * 1.5 = 117.00
        assertEquals(117.00, result.customerTotal, 0.001)
        // Platform fee: 117 * 0.10 + 0.50 = 12.20
        assertEquals(12.20, result.platformFee, 0.001)
        assertEquals(104.80, result.shopPayout, 0.001)
        assertTrue(result.bwSavingsIfAllBw > 0.0)
    }

    @Test
    fun `exponential delivery falloff reduces fee per page as quantity grows`() {
        val curve = PricingEngine.buildDeliveryPerPageCurve(
            baseRatePerKm = 20.0,
            distanceKm = 3.0,
            gradient = 0.25,
            minCharge = 10.0,
        )
        val firstPerPage = curve.first().second
        val lastPerPage = curve.last().second
        assertTrue("Expected fee/page to fall with volume ($firstPerPage -> $lastPerPage)", lastPerPage < firstPerPage)
    }

    @Test
    fun `in_shop mode ignores delivery fee and rush multiplier`() {
        val result = PricingEngine.calculate(
            pricing = defaultPricing,
            bwPages = 10,
            colorPages = 0,
            copies = 1,
            finishing = FinishingSelection(),
            deliveryMethod = DeliveryMethod.IN_SHOP,
            distanceKm = 5.0,
            urgency = UrgencyTier.URGENT,
        )
        assertEquals(0.00, result.deliveryFee, 0.001)
        assertEquals(1.0, result.rushMultiplier, 0.001)
        assertEquals(15.00, result.customerTotal, 0.001)
    }
}
