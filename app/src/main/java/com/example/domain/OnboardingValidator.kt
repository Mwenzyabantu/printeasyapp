package com.example.domain

/**
 * Fast, zero-latency local validation for Print Easy Zambia shop onboarding,
 * including phone length, carrier prefix checks (MTN 096/076, Airtel 097/077,
 * Zamtel 095/075), basic gibberish detection, and incremental delta diffing so
 * empty or unchanged fields are never re-checked by AI.
 */
object OnboardingValidator {

    enum class ZambianCarrier(val label: String, val prefixes: List<String>) {
        MTN("MTN", listOf("096", "076")),
        AIRTEL("Airtel", listOf("097", "077")),
        ZAMTEL("Zamtel", listOf("095", "075")),
    }

    data class PhoneIssue(
        val fieldKey: String,
        val fieldLabel: String,
        val message: String,
        val detectedCarrier: ZambianCarrier? = null,
        val normalizedNumber: String = "",
    )

    data class LocalStageReport(
        val hardErrors: List<String> = emptyList(),
        val phoneIssues: List<PhoneIssue> = emptyList(),
    ) {
        val hasBlockingErrors: Boolean
            get() = hardErrors.isNotEmpty() || phoneIssues.isNotEmpty()
    }

    /**
     * Normalizes spaces, dashes, brackets, and +260 / 260 prefixes into local 0XXXXXXXXX form
     * when recognizable as a Zambian number. Returns digits-only string if unrecognizable.
     */
    fun normalizeZambianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.startsWith("260") && digits.length == 12 -> "0" + digits.substring(3)
            digits.length == 9 && (digits.startsWith("9") || digits.startsWith("7")) -> "0$digits"
            else -> digits
        }
    }

    fun detectCarrier(raw: String): ZambianCarrier? {
        val norm = normalizeZambianPhone(raw)
        if (norm.length < 3) return null
        val prefix = norm.take(3)
        return ZambianCarrier.entries.firstOrNull { prefix in it.prefixes }
    }

    /**
     * Validates a single phone field. Empty values return null (skipped — no wasted checks).
     */
    fun validatePhoneField(
        fieldKey: String,
        fieldLabel: String,
        raw: String,
        expectedCarrier: ZambianCarrier? = null,
    ): PhoneIssue? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.isLetter() }) {
            return PhoneIssue(fieldKey, fieldLabel, "$fieldLabel cannot contain letters.")
        }
        val norm = normalizeZambianPhone(trimmed)
        if (norm.length != 10 || !norm.startsWith("0")) {
            return PhoneIssue(
                fieldKey = fieldKey,
                fieldLabel = fieldLabel,
                message = "$fieldLabel looks incomplete (${norm.length} digits). Enter 10 digits like 0977123456 or +260977123456.",
                normalizedNumber = norm,
            )
        }
        val carrier = detectCarrier(norm)
        if (expectedCarrier != null) {
            if (carrier == null) {
                return PhoneIssue(
                    fieldKey = fieldKey,
                    fieldLabel = fieldLabel,
                    message = "$fieldLabel doesn't match a valid Zambia mobile prefix (${expectedCarrier.prefixes.joinToString("/")}).",
                    normalizedNumber = norm,
                )
            }
            if (carrier != expectedCarrier) {
                return PhoneIssue(
                    fieldKey = fieldKey,
                    fieldLabel = fieldLabel,
                    message = "That looks like an ${carrier.label} number (${norm.take(3)}…) inside the $fieldLabel field. ${expectedCarrier.label} starts with ${expectedCarrier.prefixes.joinToString(" or ")}.",
                    detectedCarrier = carrier,
                    normalizedNumber = norm,
                )
            }
        }
        return null
    }

    /**
     * Fast heuristic to catch obvious keyboard mash / gibberish (e.g. "asdfghj", "xxxxxx").
     * Only flags clearly invalid text so real business names like "CBU Print" never false-alarm.
     */
    fun looksLikeGibberish(raw: String): Boolean {
        val clean = raw.trim()
        if (clean.isEmpty()) return false
        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return false
        val badWords = words.count { w ->
            val letters = w.lowercase().filter { it.isLetter() }
            if (letters.length < 4) return@count false
            val vowels = letters.count { it in "aeiouy" }
            val maxRepeat = Regex("(.)\\1{3,}").containsMatchIn(letters)
            val mashSeq = letters.contains("asdf") || letters.contains("qwer") || letters.contains("zxcv") || letters.contains("hjkl")
            val noVowelsLong = letters.length >= 6 && vowels == 0
            maxRepeat || mashSeq || noVowelsLong
        }
        return badWords > 0 && badWords.toFloat() / words.size >= 0.5f
    }

    fun isValidEmail(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        return Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$").matches(trimmed)
    }

    /**
     * Runs instant local checks for Stage 1 (Business Info). Skips empty optional fields.
     */
    fun validateStage1Local(
        shopName: String,
        ownerName: String,
        description: String,
        phone: String,
        whatsapp: String,
        mtnNumber: String,
        airtelNumber: String,
        zamtelNumber: String,
        email: String,
        operatingHours: OperatingHours,
        hasAnyCapability: Boolean,
    ): LocalStageReport {
        val hard = mutableListOf<String>()
        val phones = mutableListOf<PhoneIssue>()

        if (shopName.isBlank()) {
            hard += "Please enter your shop name."
        } else if (shopName.trim().length < 2 || looksLikeGibberish(shopName)) {
            hard += "Shop name looks unclear — please enter a real business name."
        }
        if (ownerName.isNotBlank() && looksLikeGibberish(ownerName)) {
            hard += "Owner / Manager name looks like random letters — please fix or leave it empty."
        }
        if (description.isNotBlank() && (description.trim().length < 5 || looksLikeGibberish(description))) {
            hard += "Public description looks unclear or too short — write a simple sentence customers can understand."
        }

        validatePhoneField("phone", "Phone Call", phone)?.let { phones += it }
        validatePhoneField("whatsapp", "WhatsApp", whatsapp)?.let { phones += it }
        validatePhoneField("mtn", "MTN MoMo", mtnNumber, ZambianCarrier.MTN)?.let { phones += it }
        validatePhoneField("airtel", "Airtel Money", airtelNumber, ZambianCarrier.AIRTEL)?.let { phones += it }
        validatePhoneField("zamtel", "Zamtel Money", zamtelNumber, ZambianCarrier.ZAMTEL)?.let { phones += it }

        if (email.isNotBlank() && !isValidEmail(email)) {
            hard += "Email address looks invalid (e.g. shop@gmail.com)."
        }

        if (phone.isBlank() && whatsapp.isBlank() && mtnNumber.isBlank() && airtelNumber.isBlank() && zamtelNumber.isBlank() && email.isBlank()) {
            hard += "Add at least one phone, WhatsApp, MoMo, or email so customers can reach you."
        }

        hard.addAll(operatingHours.validate())

        if (!hasAnyCapability) {
            hard += "Turn on at least one service your shop offers."
        }

        return LocalStageReport(hardErrors = hard, phoneIssues = phones)
    }

    /**
     * Runs instant local checks for Stage 2 (Location). Skips empty optional fields.
     */
    fun validateStage2Local(
        address: String,
        landmark: String,
    ): LocalStageReport {
        val hard = mutableListOf<String>()
        if (address.isNotBlank() && looksLikeGibberish(address)) {
            hard += "Street address looks unclear — fix it or leave it blank."
        }
        if (landmark.isNotBlank() && looksLikeGibberish(landmark)) {
            hard += "Landmark / directions looks unclear — write a helpful note like \"Opposite Restaurant Shop, Block A\"."
        }
        return LocalStageReport(hardErrors = hard)
    }

    /**
     * Runs instant local checks for Stage 3 (Pricing & Delivery).
     */
    fun validateStage3Local(
        capabilities: List<CapabilitySetting>,
    ): LocalStageReport {
        val hard = mutableListOf<String>()
        val invalidCap = capabilities.firstOrNull { it.enabled && !it.askForQuote && !it.isFree && it.price <= 0.0 }
        if (invalidCap != null) {
            val lbl = CapabilityCatalog.defForKey(invalidCap.key)?.label ?: invalidCap.key
            hard += "Set a price above K0 for $lbl, or switch it to Free or Quote."
        }
        return LocalStageReport(hardErrors = hard)
    }

    /**
     * Filters out empty values and returns ONLY fields whose current value differs
     * from the last verified snapshot. Ensures empty fields are NEVER sent to AI and
     * unchanged fields are NEVER re-checked.
     */
    fun changedNonEmptyFields(
        currentFields: Map<String, String>,
        verifiedSnapshot: Map<String, String>,
    ): Map<String, String> = currentFields.filter { (key, value) ->
        val trimmed = value.trim()
        trimmed.isNotEmpty() && verifiedSnapshot[key] != trimmed
    }.mapValues { it.value.trim() }

    /**
     * Merges newly verified non-empty fields into the saved snapshot, and drops
     * keys that were cleared so re-entering them later triggers a fresh check.
     */
    fun updateVerifiedSnapshot(
        previous: Map<String, String>,
        currentFields: Map<String, String>,
    ): Map<String, String> {
        val next = previous.toMutableMap()
        currentFields.forEach { (key, value) ->
            val trimmed = value.trim()
            if (trimmed.isEmpty()) next.remove(key) else next[key] = trimmed
        }
        return next
    }
}
