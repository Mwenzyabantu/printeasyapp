package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingValidatorTest {

    @Test
    fun `incomplete phone number is flagged immediately`() {
        val issue = OnboardingValidator.validatePhoneField("phone", "Phone Call", "097123")
        assertNotNull(issue)
        assertTrue(issue!!.message.contains("incomplete"))
    }

    @Test
    fun `mtn number in airtel field is caught with detected carrier`() {
        val issue = OnboardingValidator.validatePhoneField(
            fieldKey = "airtel",
            fieldLabel = "Airtel Money",
            raw = "0966 123 456",
            expectedCarrier = OnboardingValidator.ZambianCarrier.AIRTEL,
        )
        assertNotNull(issue)
        assertEquals(OnboardingValidator.ZambianCarrier.MTN, issue!!.detectedCarrier)
        assertEquals("0966123456", issue.normalizedNumber)
    }

    @Test
    fun `airtel number in mtn field is caught with detected carrier`() {
        val issue = OnboardingValidator.validatePhoneField(
            fieldKey = "mtn",
            fieldLabel = "MTN MoMo",
            raw = "+260 977 111 222",
            expectedCarrier = OnboardingValidator.ZambianCarrier.MTN,
        )
        assertNotNull(issue)
        assertEquals(OnboardingValidator.ZambianCarrier.AIRTEL, issue!!.detectedCarrier)
        assertEquals("0977111222", issue.normalizedNumber)
    }

    @Test
    fun `valid normalized mtn number passes mtn check`() {
        val issue = OnboardingValidator.validatePhoneField(
            fieldKey = "mtn",
            fieldLabel = "MTN MoMo",
            raw = "+260966123456",
            expectedCarrier = OnboardingValidator.ZambianCarrier.MTN,
        )
        assertNull(issue)
    }

    @Test
    fun `empty fields are skipped and only edited fields are returned`() {
        val previous = mapOf(
            "Shop Name" to "Campus Print Hub",
            "MTN MoMo" to "0966123456",
        )
        val currentSame = mapOf(
            "Shop Name" to "Campus Print Hub",
            "MTN MoMo" to "0966123456",
            "Email" to "",
            "Zamtel Money" to "   ",
        )
        assertTrue(OnboardingValidator.changedNonEmptyFields(currentSame, previous).isEmpty())

        val currentEdited = currentSame + ("Description" to "Fast student printing & binding")
        val delta = OnboardingValidator.changedNonEmptyFields(currentEdited, previous)
        assertEquals(1, delta.size)
        assertEquals("Fast student printing & binding", delta["Description"])
    }

    @Test
    fun `gibberish detector catches keyboard mash without false positives`() {
        assertTrue(OnboardingValidator.looksLikeGibberish("asdfghjk qwertz"))
        assertFalse(OnboardingValidator.looksLikeGibberish("CBU Print Hub"))
        assertFalse(OnboardingValidator.looksLikeGibberish("Opposite Restaurant Shop, Block A"))
    }
}
