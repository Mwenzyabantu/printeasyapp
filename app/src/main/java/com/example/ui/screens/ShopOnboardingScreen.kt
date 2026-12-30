package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.OnboardingDraft
import com.example.data.OnboardingDraftStore
import com.example.data.ShopEntity
import com.example.domain.CapabilityCatalog
import com.example.domain.CustomCapability
import com.example.domain.OnboardingValidator
import com.example.domain.OperatingHours
import com.example.domain.PricingEngine
import com.example.firebase.AiReviewResult
import com.example.firebase.ShopAiAssistant
import com.example.ui.components.AiStageCheckBanner
import com.example.ui.components.CapabilitiesSelector
import com.example.ui.components.DeliveryTierEditor
import com.example.ui.components.OperatingHoursEditor
import com.example.ui.components.OsmLocationPicker
import com.example.ui.components.ShopLogoPickerRow
import com.example.ui.components.SmartSetupAssistantCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@Composable
fun ShopOnboardingScreen(
    existingShop: ShopEntity,
    aiAssistant: ShopAiAssistant,
    onComplete: (ShopEntity) -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    // Restore persisted draft so theme switches, rotation, or backgrounding NEVER clear inputs.
    val initialDraft = remember(existingShop.id) { OnboardingDraftStore.load(context, existingShop) }

    var step by remember { mutableIntStateOf(initialDraft.step) } // 0 = Business, 1 = Location, 2 = Pricing
    var smartPromptText by remember { mutableStateOf(initialDraft.smartPromptText) }

    // Stage 1: Public Business Info
    var shopName by remember { mutableStateOf(initialDraft.shopName) }
    var ownerName by remember { mutableStateOf(initialDraft.ownerName) }
    var description by remember { mutableStateOf(initialDraft.description) }
    var logoBase64 by remember { mutableStateOf(existingShop.logoBase64) }
    var email by remember { mutableStateOf(initialDraft.email) }
    var phone by remember { mutableStateOf(initialDraft.phone) }
    var whatsapp by remember { mutableStateOf(initialDraft.whatsapp) }
    var mtnNumber by remember { mutableStateOf(initialDraft.mtnNumber) }
    var airtelNumber by remember { mutableStateOf(initialDraft.airtelNumber) }
    var zamtelNumber by remember { mutableStateOf(initialDraft.zamtelNumber) }
    var acceptsCash by remember { mutableStateOf(initialDraft.acceptsCash) }
    var acceptsMtn by remember { mutableStateOf(initialDraft.acceptsMtn) }
    var acceptsAirtel by remember { mutableStateOf(initialDraft.acceptsAirtel) }
    var acceptsZamtel by remember { mutableStateOf(initialDraft.acceptsZamtel) }
    var operatingHours by remember { mutableStateOf(OperatingHours.fromJson(initialDraft.operatingHoursJson)) }
    var capabilities by remember { mutableStateOf(CapabilityCatalog.settingsFromJson(initialDraft.capabilitiesJson)) }
    var customCapabilities by remember { mutableStateOf(CapabilityCatalog.customFromJson(initialDraft.customCapabilitiesJson)) }

    // Stage 2: Location (map pin + optional street address + local landmark/directions)
    var address by remember { mutableStateOf(initialDraft.address) }
    var landmarkDirections by remember { mutableStateOf(initialDraft.landmarkDirections) }
    var lat by remember { mutableDoubleStateOf(initialDraft.lat) }
    var lng by remember { mutableDoubleStateOf(initialDraft.lng) }

    // Stage 3: Pricing & Simple Delivery Tiers
    var deliveryAvailable by remember { mutableStateOf(initialDraft.deliveryAvailable) }
    var flatRateEnabled by remember { mutableStateOf(initialDraft.flatRateEnabled) }
    var flatFeeText by remember { mutableStateOf(initialDraft.flatFeeText) }
    var baseFeeText by remember { mutableStateOf(initialDraft.baseFeeText) }
    var baseKmText by remember { mutableStateOf(initialDraft.baseKmText) }
    var extraPerKmText by remember { mutableStateOf(initialDraft.extraPerKmText) }
    var freeAboveText by remember { mutableStateOf(initialDraft.freeAboveText) }
    var rushExpressText by remember { mutableStateOf(initialDraft.rushExpressText) }
    var rushUrgentText by remember { mutableStateOf(initialDraft.rushUrgentText) }

    // Per-field verified snapshots (persisted with draft — skips empty & unchanged fields!)
    var verifiedSnapshots by remember { mutableStateOf(initialDraft.verifiedSnapshots) }
    var stageReviews by remember { mutableStateOf<Map<Int, AiReviewResult>>(emptyMap()) }
    var stageErrors by remember { mutableStateOf<Map<Int, String>>(emptyMap()) }
    var allowContinueAnyway by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var gateChecking by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val operatingHoursJson = remember(operatingHours) { operatingHours.toJson() }
    val capabilitiesJson = remember(capabilities) { CapabilityCatalog.settingsToJson(capabilities) }
    val customCapabilitiesJson = remember(customCapabilities) { CapabilityCatalog.customToJson(customCapabilities) }

    // Auto-persist every single change immediately.
    LaunchedEffect(
        step, smartPromptText, shopName, ownerName, description, email, phone, whatsapp,
        mtnNumber, airtelNumber, zamtelNumber, acceptsCash, acceptsMtn, acceptsAirtel, acceptsZamtel,
        operatingHoursJson, capabilitiesJson, customCapabilitiesJson, address, landmarkDirections, lat, lng,
        deliveryAvailable, flatRateEnabled, flatFeeText, baseFeeText, baseKmText, extraPerKmText,
        freeAboveText, rushExpressText, rushUrgentText, verifiedSnapshots,
    ) {
        OnboardingDraftStore.save(
            context,
            OnboardingDraft(
                step = step,
                smartPromptText = smartPromptText,
                shopName = shopName,
                ownerName = ownerName,
                description = description,
                email = email,
                phone = phone,
                whatsapp = whatsapp,
                mtnNumber = mtnNumber,
                airtelNumber = airtelNumber,
                zamtelNumber = zamtelNumber,
                acceptsCash = acceptsCash,
                acceptsMtn = acceptsMtn,
                acceptsAirtel = acceptsAirtel,
                acceptsZamtel = acceptsZamtel,
                operatingHoursJson = operatingHoursJson,
                capabilitiesJson = capabilitiesJson,
                customCapabilitiesJson = customCapabilitiesJson,
                address = address,
                landmarkDirections = landmarkDirections,
                lat = lat,
                lng = lng,
                deliveryAvailable = deliveryAvailable,
                flatRateEnabled = flatRateEnabled,
                flatFeeText = flatFeeText,
                baseFeeText = baseFeeText,
                baseKmText = baseKmText,
                extraPerKmText = extraPerKmText,
                freeAboveText = freeAboveText,
                rushExpressText = rushExpressText,
                rushUrgentText = rushUrgentText,
                verifiedSnapshots = verifiedSnapshots,
            ),
        )
    }

    val cs = MaterialTheme.colorScheme
    val stepTitles = listOf("Business Info", "Location", "Pricing & Delivery")
    val stepIcons = listOf(Icons.Rounded.Storefront, Icons.Rounded.LocationOn, Icons.Rounded.Payments)

    // Instant live Zambian phone/carrier checks for inline feedback & one-tap carrier fix
    val phoneIssue = remember(phone) { OnboardingValidator.validatePhoneField("phone", "Phone Call", phone) }
    val whatsappIssue = remember(whatsapp) { OnboardingValidator.validatePhoneField("whatsapp", "WhatsApp", whatsapp) }
    val mtnIssue = remember(mtnNumber) { OnboardingValidator.validatePhoneField("mtn", "MTN MoMo", mtnNumber, OnboardingValidator.ZambianCarrier.MTN) }
    val airtelIssue = remember(airtelNumber) { OnboardingValidator.validatePhoneField("airtel", "Airtel Money", airtelNumber, OnboardingValidator.ZambianCarrier.AIRTEL) }
    val zamtelIssue = remember(zamtelNumber) { OnboardingValidator.validatePhoneField("zamtel", "Zamtel Money", zamtelNumber, OnboardingValidator.ZambianCarrier.ZAMTEL) }

    fun stageFieldsMap(targetStep: Int): Map<String, String> = when (targetStep) {
        0 -> mapOf(
            "Shop Name" to shopName,
            "Owner / Manager" to ownerName,
            "Public Description" to description,
            "Phone Call" to phone,
            "WhatsApp" to whatsapp,
            "MTN MoMo" to mtnNumber,
            "Airtel Money" to airtelNumber,
            "Zamtel Money" to zamtelNumber,
            "Email" to email,
            "Operating Hours" to operatingHours.toSummaryString(),
            "Enabled Services" to capabilities.filter { it.enabled }.joinToString { it.key },
            "Custom Services" to customCapabilities.joinToString { it.name },
        )
        1 -> mapOf(
            "Coordinates" to "%.5f, %.5f".format(lat, lng),
            "Street Address" to address,
            "Landmark / Directions" to landmarkDirections,
        )
        else -> {
            val rates = capabilities.filter { it.enabled }.joinToString("; ") { c ->
                "${c.key}=${if (c.askForQuote) "Quote" else "K${c.price}"}"
            }
            mapOf(
                "Service Rates" to rates,
                "Delivery" to if (!deliveryAvailable) "Pickup only" else "flat=$flatRateEnabled fee=K$flatFeeText base=K$baseFeeText/${baseKmText}km extra=K$extraPerKmText freeAbove=K$freeAboveText",
                "Rush Multipliers" to "SameDay=${rushExpressText}x Urgent=${rushUrgentText}x",
            )
        }
    }

    fun formatFieldsForPrompt(fields: Map<String, String>): String =
        fields.entries.joinToString("\n") { (k, v) -> "$k: $v" }

    fun runLocalStageCheck(targetStep: Int): OnboardingValidator.LocalStageReport = when (targetStep) {
        0 -> OnboardingValidator.validateStage1Local(
            shopName = shopName,
            ownerName = ownerName,
            description = description,
            phone = phone,
            whatsapp = whatsapp,
            mtnNumber = mtnNumber,
            airtelNumber = airtelNumber,
            zamtelNumber = zamtelNumber,
            email = email,
            operatingHours = operatingHours,
            hasAnyCapability = capabilities.any { it.enabled } || customCapabilities.isNotEmpty(),
        )
        1 -> OnboardingValidator.validateStage2Local(address, landmarkDirections)
        else -> OnboardingValidator.validateStage3Local(capabilities)
    }

    fun moveCarrierNumber(from: String, number: String, to: OnboardingValidator.ZambianCarrier) {
        when (from) {
            "mtn" -> mtnNumber = ""
            "airtel" -> airtelNumber = ""
            "zamtel" -> zamtelNumber = ""
        }
        when (to) {
            OnboardingValidator.ZambianCarrier.MTN -> { mtnNumber = number; acceptsMtn = true }
            OnboardingValidator.ZambianCarrier.AIRTEL -> { airtelNumber = number; acceptsAirtel = true }
            OnboardingValidator.ZambianCarrier.ZAMTEL -> { zamtelNumber = number; acceptsZamtel = true }
        }
        validationError = null
        onMessage("Moved $number to ${to.label}.")
    }

    fun saveAndFinish() {
        val bwPrice = capabilities.firstOrNull { it.key == "bw_a4" }?.price ?: existingShop.priceBw
        val colorPrice = capabilities.firstOrNull { it.key == "color_a4" }?.price ?: existingShop.priceColor
        val staplePrice = capabilities.firstOrNull { it.key == "stapling" }?.price ?: existingShop.staplePrice
        val bindPrice = capabilities.firstOrNull { it.key == "spiral_binding" }?.price ?: existingShop.bindingPrice
        val lamPrice = capabilities.firstOrNull { it.key == "lamination" }?.price ?: existingShop.laminationPrice
        val punchPrice = capabilities.firstOrNull { it.key == "hole_punching" }?.price ?: existingShop.holePunchPrice

        val updated = existingShop.copy(
            name = shopName.trim().ifBlank { "My Print Shop" },
            ownerName = ownerName.trim(),
            description = description.trim(),
            email = email.trim(),
            phone = phone.trim(),
            whatsapp = whatsapp.trim(),
            mtnNumber = mtnNumber.trim(),
            airtelNumber = airtelNumber.trim(),
            zamtelNumber = zamtelNumber.trim(),
            mobileMoneyNumber = mtnNumber.trim().ifBlank { airtelNumber.trim() },
            acceptsCash = acceptsCash,
            acceptsMtn = acceptsMtn,
            acceptsAirtel = acceptsAirtel,
            acceptsZamtel = acceptsZamtel,
            openingHours = operatingHours.toSummaryString(),
            operatingHoursJson = operatingHours.toJson(),
            capabilitiesJson = CapabilityCatalog.settingsToJson(capabilities),
            customCapabilitiesJson = CapabilityCatalog.customToJson(customCapabilities),
            supportsColor = capabilities.any { it.key == "color_a4" && it.enabled },
            supportsDuplex = capabilities.any { it.key == "duplex" && it.enabled },
            supportsA3 = capabilities.any { it.key == "a3" && it.enabled },
            location = address.trim(),
            landmarkDirections = landmarkDirections.trim(),
            logoBase64 = logoBase64,
            latitude = lat,
            longitude = lng,
            priceBw = bwPrice,
            priceColor = colorPrice,
            staplePrice = staplePrice,
            bindingPrice = bindPrice,
            laminationPrice = lamPrice,
            holePunchPrice = punchPrice,
            deliveryAvailable = deliveryAvailable,
            deliveryFlatRateEnabled = flatRateEnabled,
            deliveryFlatFee = flatFeeText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 20.0,
            deliveryBaseRate = baseFeeText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 15.0,
            deliveryBaseKm = baseKmText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 2.0,
            deliveryExtraPerKm = extraPerKmText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 5.0,
            deliveryMinCharge = baseFeeText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 15.0,
            deliveryFreeAbove = freeAboveText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
            rushStandard = 1.0,
            rushExpress = rushExpressText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.5,
            rushUrgent = rushUrgentText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 2.0,
            onboardingCompleted = true,
        )
        OnboardingDraftStore.clear(context)
        onComplete(updated)
    }

    fun advanceOrFinish(fromStep: Int) {
        validationError = null
        allowContinueAnyway = allowContinueAnyway - fromStep
        if (fromStep < 2) step = fromStep + 1 else saveAndFinish()
    }

    /**
     * Fast check flow:
     * 1. Instant local checks (blocks real mistakes like incomplete phone / MTN in Airtel / bad hours).
     * 2. Computes ONLY changed non-empty fields vs last verified snapshot (skips empty & unchanged!).
     * 3. If nothing changed -> advances immediately (or shows "Already verified!") with ZERO AI call.
     * 4. Otherwise calls fast AI check ONLY on the edited fields. Never traps the user if AI times out.
     */
    fun runStageCheck(activeStep: Int, advanceWhenPassed: Boolean) {
        if (gateChecking) return
        val local = runLocalStageCheck(activeStep)
        if (local.hasBlockingErrors) {
            val msgs = local.hardErrors + local.phoneIssues.map { it.message }
            validationError = msgs.first()
            stageReviews = stageReviews + (
                activeStep to AiReviewResult(
                    isValid = false,
                    summary = "Please fix these items first (instant check):",
                    warnings = msgs,
                    suggestions = emptyList(),
                )
            )
            return
        }

        val currentFields = stageFieldsMap(activeStep)
        val previousSnapshot = verifiedSnapshots[activeStep].orEmpty()
        val deltaFields = OnboardingValidator.changedNonEmptyFields(currentFields, previousSnapshot)

        if (deltaFields.isEmpty()) {
            validationError = null
            stageErrors = stageErrors - activeStep
            stageReviews = stageReviews + (
                activeStep to AiReviewResult(
                    isValid = true,
                    summary = "Already verified — no new edits to check.",
                    warnings = emptyList(),
                    suggestions = emptyList(),
                )
            )
            if (advanceWhenPassed) advanceOrFinish(activeStep) else onMessage("Everything is already checked — no edits found.")
            return
        }

        validationError = null
        stageErrors = stageErrors - activeStep
        gateChecking = true
        scope.launch {
            aiAssistant.reviewShopSetup(stepTitles[activeStep], formatFieldsForPrompt(deltaFields)).fold(
                onSuccess = { res ->
                    stageReviews = stageReviews + (activeStep to res)
                    if (res.isValid && res.warnings.isEmpty()) {
                        val updatedSnap = OnboardingValidator.updateVerifiedSnapshot(previousSnapshot, currentFields)
                        verifiedSnapshots = verifiedSnapshots + (activeStep to updatedSnap)
                        allowContinueAnyway = allowContinueAnyway - activeStep
                        if (advanceWhenPassed) {
                            onMessage("${stepTitles[activeStep]} verified!")
                            advanceOrFinish(activeStep)
                        } else {
                            onMessage("Checked ${deltaFields.size} edited field(s) — looks good!")
                        }
                    } else {
                        allowContinueAnyway = allowContinueAnyway + activeStep
                        validationError = "AI spotted a few items below — fix them, or tap Continue Anyway if accurate."
                    }
                },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "AI check timed out."
                    stageErrors = stageErrors + (activeStep to "AI check unavailable ($msg). Your phone numbers & required fields passed instant checks — you can continue now.")
                    allowContinueAnyway = allowContinueAnyway + activeStep
                    validationError = null
                },
            )
            gateChecking = false
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = cs.background,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 620.dp)
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Text(
                    text = "Set Up Your Print Shop",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(stepIcons[step], contentDescription = null, tint = cs.primary)
                    Text(
                        text = "Step ${step + 1} of 3 · ${stepTitles[step]}",
                        style = MaterialTheme.typography.titleSmall,
                        color = cs.primary,
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
                Spacer(Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    AnimatedContent(targetState = step, label = "onboarding_step") { activeStep ->
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            when (activeStep) {
                                0 -> {
                                    SmartSetupAssistantCard(
                                        aiAssistant = aiAssistant,
                                        draftText = smartPromptText,
                                        onDraftTextChanged = { smartPromptText = it },
                                        onApplyProfile = { res ->
                                            // Full auto-fill across Stage 1/2/3 — stays on Stage 1 so owner reviews!
                                            if (res.shopName.isNotBlank()) shopName = res.shopName
                                            if (res.ownerName.isNotBlank()) ownerName = res.ownerName
                                            if (res.suggestedDescription.isNotBlank()) description = res.suggestedDescription
                                            if (res.phone.isNotBlank()) phone = res.phone
                                            if (res.whatsapp.isNotBlank()) whatsapp = res.whatsapp
                                            if (res.mtnNumber.isNotBlank()) { mtnNumber = res.mtnNumber; acceptsMtn = true }
                                            if (res.airtelNumber.isNotBlank()) { airtelNumber = res.airtelNumber; acceptsAirtel = true }
                                            if (res.zamtelNumber.isNotBlank()) { zamtelNumber = res.zamtelNumber; acceptsZamtel = true }
                                            if (res.email.isNotBlank()) email = res.email
                                            res.acceptsCash?.let { acceptsCash = it }
                                            res.acceptsMtn?.let { acceptsMtn = it }
                                            res.acceptsAirtel?.let { acceptsAirtel = it }
                                            res.acceptsZamtel?.let { acceptsZamtel = it }
                                            if (res.locationAddress.isNotBlank()) address = res.locationAddress
                                            if (res.landmarkDirections.isNotBlank()) landmarkDirections = res.landmarkDirections
                                            res.deliveryAvailable?.let { deliveryAvailable = it }

                                            if (res.daySchedules.isNotEmpty()) {
                                                val byKey = res.daySchedules.associateBy { it.dayKey }
                                                operatingHours = operatingHours.copy(
                                                    days = operatingHours.days.map { cur ->
                                                        val s = byKey[cur.dayKey] ?: return@map cur
                                                        cur.copy(
                                                            open = s.open,
                                                            openTime = s.openTime,
                                                            closeTime = s.closeTime,
                                                            hasLunchBreak = s.hasLunchBreak,
                                                            breakStart = s.breakStart,
                                                            breakEnd = s.breakEnd,
                                                        )
                                                    },
                                                )
                                            } else if (res.hoursPreset in listOf("everyday", "sun_fri", "mon_sat_lunch", "mon_fri")) {
                                                operatingHours = operatingHours.applyPreset(res.hoursPreset)
                                            }

                                            val priceMap = res.suggestedPrices.associate { it.key to it.priceZmw }
                                            val enableSet = res.enableKeys.toSet()
                                            val disableSet = res.disableKeys.toSet()
                                            capabilities = capabilities.map { cap ->
                                                val nextEnabled = when {
                                                    cap.key in disableSet -> false
                                                    cap.key in enableSet -> true
                                                    else -> cap.enabled
                                                }
                                                val nextPrice = priceMap[cap.key]?.takeIf { it > 0.0 } ?: cap.price
                                                cap.copy(enabled = nextEnabled, price = nextPrice)
                                            }

                                            if (res.suggestedCustomServices.isNotEmpty()) {
                                                val newCustom = res.suggestedCustomServices.map { s ->
                                                    CustomCapability(
                                                        name = s.name,
                                                        category = s.category,
                                                        unit = s.unit,
                                                        price = s.suggestedPriceZmw,
                                                        askForQuote = s.askForQuote,
                                                        aiVerified = true,
                                                    )
                                                }
                                                customCapabilities = (customCapabilities + newCustom).distinctBy { it.name.lowercase() }
                                            }
                                            validationError = null
                                            onMessage("Form filled by AI — review everything before continuing.")
                                        },
                                        onMessage = onMessage,
                                    )

                                    ShopLogoPickerRow(
                                        shopName = shopName,
                                        logoBase64 = logoBase64,
                                        onLogoChanged = { logoBase64 = it },
                                        onMessage = onMessage,
                                    )
                                    OutlinedTextField(
                                        value = shopName,
                                        onValueChange = { shopName = it; validationError = null },
                                        label = { Text("Shop Name *") },
                                        placeholder = { Text("e.g. Copperbelt Print Hub") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("onboarding_shop_name"),
                                    )
                                    OutlinedTextField(
                                        value = ownerName,
                                        onValueChange = { ownerName = it },
                                        label = { Text("Owner / Manager Name") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    OutlinedTextField(
                                        value = description,
                                        onValueChange = { description = it },
                                        label = { Text("Public Description / Tagline") },
                                        placeholder = { Text("Shown to customers browsing your shop") },
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth(),
                                    )

                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                                    Text("Public Contact Numbers", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                    Text("Zambia prefixes checked automatically: MTN 096/076 · Airtel 097/077 · Zamtel 095/075", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = phone,
                                            onValueChange = { phone = it; validationError = null },
                                            label = { Text("Phone Call") },
                                            placeholder = { Text("0977...") },
                                            isError = phoneIssue != null,
                                            supportingText = phoneIssue?.let { { Text(it.message) } },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = whatsapp,
                                            onValueChange = { whatsapp = it; validationError = null },
                                            label = { Text("WhatsApp") },
                                            placeholder = { Text("0977...") },
                                            isError = whatsappIssue != null,
                                            supportingText = whatsappIssue?.let { { Text(it.message) } },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = mtnNumber,
                                            onValueChange = { mtnNumber = it; validationError = null },
                                            label = { Text("MTN MoMo") },
                                            placeholder = { Text("0966...") },
                                            isError = mtnIssue != null,
                                            supportingText = mtnIssue?.let { { Text(it.message) } },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = airtelNumber,
                                            onValueChange = { airtelNumber = it; validationError = null },
                                            label = { Text("Airtel Money") },
                                            placeholder = { Text("0977...") },
                                            isError = airtelIssue != null,
                                            supportingText = airtelIssue?.let { { Text(it.message) } },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    // One-tap fix chips when a carrier number is pasted in the wrong box
                                    val misrouted = listOfNotNull(
                                        mtnIssue?.takeIf { it.detectedCarrier != null }?.let { Triple("mtn", it.normalizedNumber, it.detectedCarrier!!) },
                                        airtelIssue?.takeIf { it.detectedCarrier != null }?.let { Triple("airtel", it.normalizedNumber, it.detectedCarrier!!) },
                                        zamtelIssue?.takeIf { it.detectedCarrier != null }?.let { Triple("zamtel", it.normalizedNumber, it.detectedCarrier!!) },
                                    )
                                    if (misrouted.isNotEmpty()) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            misrouted.forEach { (from, num, carrier) ->
                                                AssistChip(
                                                    onClick = { moveCarrierNumber(from, num, carrier) },
                                                    label = { Text("Move $num → ${carrier.label}") },
                                                )
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = zamtelNumber,
                                            onValueChange = { zamtelNumber = it; validationError = null },
                                            label = { Text("Zamtel (opt)") },
                                            isError = zamtelIssue != null,
                                            supportingText = zamtelIssue?.let { { Text(it.message) } },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = email,
                                            onValueChange = { email = it; validationError = null },
                                            label = { Text("Email (opt)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    Text("Payment Methods Accepted", style = MaterialTheme.typography.labelLarge)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                        FilterChip(selected = acceptsCash, onClick = { acceptsCash = !acceptsCash }, label = { Text("Cash") })
                                        FilterChip(selected = acceptsMtn, onClick = { acceptsMtn = !acceptsMtn }, label = { Text("MTN") })
                                        FilterChip(selected = acceptsAirtel, onClick = { acceptsAirtel = !acceptsAirtel }, label = { Text("Airtel") })
                                        FilterChip(selected = acceptsZamtel, onClick = { acceptsZamtel = !acceptsZamtel }, label = { Text("Zamtel") })
                                    }

                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                                    OperatingHoursEditor(
                                        hours = operatingHours,
                                        onHoursChanged = { operatingHours = it },
                                    )

                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                                    CapabilitiesSelector(
                                        capabilities = capabilities,
                                        customCapabilities = customCapabilities,
                                        onCapabilitiesChanged = { capabilities = it },
                                        onCustomChanged = { customCapabilities = it },
                                        aiAssistant = aiAssistant,
                                        onMessage = onMessage,
                                    )

                                    val s0Delta = OnboardingValidator.changedNonEmptyFields(stageFieldsMap(0), verifiedSnapshots[0].orEmpty())
                                    AiStageCheckBanner(
                                        stageLabel = "Business Info",
                                        aiAssistant = aiAssistant,
                                        onApplyDescription = { description = it },
                                        detailsBuilder = { formatFieldsForPrompt(s0Delta) },
                                        externalReview = stageReviews[0],
                                        externalChecking = gateChecking && step == 0,
                                        externalError = stageErrors[0],
                                        onManualCheckOverride = { runStageCheck(0, advanceWhenPassed = false) },
                                        alreadyVerifiedLabel = if (s0Delta.isEmpty() && !verifiedSnapshots[0].isNullOrEmpty()) "Checked — no new edits" else null,
                                    )
                                }

                                1 -> {
                                    Text(
                                        "Pin your physical shop location on the map so nearby customers can find you and calculate delivery.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                    )
                                    OsmLocationPicker(
                                        latitude = lat,
                                        longitude = lng,
                                        shopTitle = shopName.ifBlank { "My Print Shop" },
                                        onLocationChanged = { newLat, newLng ->
                                            lat = newLat
                                            lng = newLng
                                        },
                                        onStatusMessage = onMessage,
                                    )
                                    OutlinedTextField(
                                        value = address,
                                        onValueChange = { address = it },
                                        label = { Text("Street Address (Optional)") },
                                        placeholder = { Text("e.g. Jumbo Drive, Copper Street, Kitwe, Zambia") },
                                        supportingText = { Text("Optional formal address for customers.") },
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth().testTag("onboarding_address_input"),
                                    )
                                    OutlinedTextField(
                                        value = landmarkDirections,
                                        onValueChange = { landmarkDirections = it },
                                        label = { Text("Landmark / Campus Directions (Optional)") },
                                        placeholder = { Text("e.g. Just opposite Restaurant Shop, Block A") },
                                        supportingText = { Text("Ideal for universities, malls, markets, or big buildings.") },
                                        maxLines = 2,
                                        modifier = Modifier.fillMaxWidth().testTag("onboarding_landmark_input"),
                                    )

                                    val s1Delta = OnboardingValidator.changedNonEmptyFields(stageFieldsMap(1), verifiedSnapshots[1].orEmpty())
                                    AiStageCheckBanner(
                                        stageLabel = "Location",
                                        aiAssistant = aiAssistant,
                                        detailsBuilder = { formatFieldsForPrompt(s1Delta) },
                                        externalReview = stageReviews[1],
                                        externalChecking = gateChecking && step == 1,
                                        externalError = stageErrors[1],
                                        onManualCheckOverride = { runStageCheck(1, advanceWhenPassed = false) },
                                        alreadyVerifiedLabel = if (s1Delta.isEmpty() && !verifiedSnapshots[1].isNullOrEmpty()) "Checked — no new edits" else null,
                                    )
                                }

                                2 -> {
                                    Text(
                                        "Set clear rates for every service you turned on, or mark variable jobs as \"Ask for Quote\".",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = cs.onSurfaceVariant,
                                    )

                                    val enabledCaps = capabilities.filter { it.enabled }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = cs.surface,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                            val priceDrafts = remember(existingShop.id) { mutableStateMapOf<String, String>() }
                                            enabledCaps.forEach { cap ->
                                                val def = CapabilityCatalog.defForKey(cap.key) ?: return@forEach
                                                val draftText = priceDrafts[cap.key] ?: if (cap.price == 0.0) "" else {
                                                    if (cap.price % 1.0 == 0.0) cap.price.toInt().toString() else cap.price.toString()
                                                }
                                                val priceMode = when {
                                                    cap.askForQuote -> "quote"
                                                    cap.isFree -> "free"
                                                    else -> "fixed"
                                                }
                                                Column(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(def.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                                            Text(def.defaultUnit, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                                        }
                                                        if (priceMode == "fixed") {
                                                            OutlinedTextField(
                                                                value = draftText,
                                                                onValueChange = { raw ->
                                                                    val cleaned = raw.filter { it.isDigit() || it == '.' }
                                                                    if (cleaned.count { it == '.' } <= 1) {
                                                                        priceDrafts[cap.key] = cleaned
                                                                        val p = cleaned.toDoubleOrNull() ?: 0.0
                                                                        capabilities = capabilities.map {
                                                                            if (it.key == cap.key) it.copy(price = p.coerceAtLeast(0.0), isFree = false, askForQuote = false) else it
                                                                        }
                                                                    }
                                                                },
                                                                prefix = { Text("K") },
                                                                placeholder = { Text("0.00") },
                                                                singleLine = true,
                                                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                                modifier = Modifier.width(110.dp),
                                                            )
                                                        } else {
                                                            Text(
                                                                text = if (priceMode == "free") "Free" else "Quote",
                                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                                color = cs.primary,
                                                            )
                                                        }
                                                    }
                                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        FilterChip(
                                                            selected = priceMode == "fixed",
                                                            onClick = {
                                                                capabilities = capabilities.map {
                                                                    if (it.key == cap.key) it.copy(askForQuote = false, isFree = false) else it
                                                                }
                                                            },
                                                            label = { Text("Fixed") },
                                                        )
                                                        FilterChip(
                                                            selected = priceMode == "free",
                                                            onClick = {
                                                                priceDrafts[cap.key] = "0"
                                                                capabilities = capabilities.map {
                                                                    if (it.key == cap.key) it.copy(price = 0.0, isFree = true, askForQuote = false) else it
                                                                }
                                                            },
                                                            label = { Text("Free") },
                                                        )
                                                        FilterChip(
                                                            selected = priceMode == "quote",
                                                            onClick = {
                                                                capabilities = capabilities.map {
                                                                    if (it.key == cap.key) it.copy(askForQuote = true, isFree = false) else it
                                                                }
                                                            },
                                                            label = { Text("Quote") },
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                                    DeliveryTierEditor(
                                        deliveryAvailable = deliveryAvailable,
                                        flatRateEnabled = flatRateEnabled,
                                        flatFee = flatFeeText,
                                        baseFee = baseFeeText,
                                        baseKm = baseKmText,
                                        extraPerKm = extraPerKmText,
                                        freeAbove = freeAboveText,
                                        onDeliveryAvailableChanged = { deliveryAvailable = it },
                                        onFlatRateChanged = { flatRateEnabled = it },
                                        onFlatFeeChanged = { flatFeeText = it },
                                        onBaseFeeChanged = { baseFeeText = it },
                                        onBaseKmChanged = { baseKmText = it },
                                        onExtraPerKmChanged = { extraPerKmText = it },
                                        onFreeAboveChanged = { freeAboveText = it },
                                    )

                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))
                                    val sameDayMult = rushExpressText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.5
                                    val urgentMult = rushUrgentText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 2.0
                                    Text(
                                        "How Fast Can You Finish? (Optional Extra Charge)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        "Only added if a customer wants their print job rushed. Leave as 1.0 if you don't charge extra.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = cs.surfaceVariant.copy(alpha = 0.5f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text("• Normal (1–2 days): always normal price (a K10 job stays K10)", style = MaterialTheme.typography.bodySmall)
                                            Text("• Same Day (ready before close): a K10 job becomes ${PricingEngine.formatKwacha(10.0 * sameDayMult)}", style = MaterialTheme.typography.bodySmall)
                                            Text("• Urgent (ready in 1–3 hours): a K10 job becomes ${PricingEngine.formatKwacha(10.0 * urgentMult)}", style = MaterialTheme.typography.bodySmall)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = rushExpressText,
                                            onValueChange = { rushExpressText = it },
                                            label = { Text("Same Day price") },
                                            supportingText = { Text("1.5 = +50% extra") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = rushUrgentText,
                                            onValueChange = { rushUrgentText = it },
                                            label = { Text("Urgent price") },
                                            supportingText = { Text("2.0 = double price") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }

                                    val s2Delta = OnboardingValidator.changedNonEmptyFields(stageFieldsMap(2), verifiedSnapshots[2].orEmpty())
                                    AiStageCheckBanner(
                                        stageLabel = "Pricing",
                                        aiAssistant = aiAssistant,
                                        detailsBuilder = { formatFieldsForPrompt(s2Delta) },
                                        externalReview = stageReviews[2],
                                        externalChecking = gateChecking && step == 2,
                                        externalError = stageErrors[2],
                                        onManualCheckOverride = { runStageCheck(2, advanceWhenPassed = false) },
                                        alreadyVerifiedLabel = if (s2Delta.isEmpty() && !verifiedSnapshots[2].isNullOrEmpty()) "Checked — no new edits" else null,
                                    )
                                }
                            }
                        }
                    }

                    if (!validationError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = validationError.orEmpty(),
                                color = cs.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                    if (step in allowContinueAnyway && !runLocalStageCheck(step).hasBlockingErrors) {
                        TextButton(
                            onClick = { advanceOrFinish(step) },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("onboarding_continue_anyway"),
                        ) {
                            Text(if (step < 2) "Continue Anyway →" else "Open Shop Anyway")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (step > 0) {
                        OutlinedButton(
                            onClick = {
                                validationError = null
                                step--
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(52.dp).weight(1f),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text("Back")
                        }
                    }
                    val activeDelta = OnboardingValidator.changedNonEmptyFields(stageFieldsMap(step), verifiedSnapshots[step].orEmpty())
                    val alreadyChecked = activeDelta.isEmpty() && !verifiedSnapshots[step].isNullOrEmpty()
                    Button(
                        onClick = { runStageCheck(step, advanceWhenPassed = true) },
                        enabled = !gateChecking,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .weight(if (step > 0) 1.6f else 1f)
                            .testTag(if (step < 2) "onboarding_next_button" else "onboarding_finish_button"),
                    ) {
                        if (gateChecking) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = cs.onPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Checking edits…")
                        } else if (step < 2) {
                            Text(if (alreadyChecked) "Continue" else "Check & Continue")
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                            Spacer(Modifier.width(6.dp))
                            Text(if (alreadyChecked) "Open Shop" else "Verify & Open Shop")
                        }
                    }
                }
            }
        }
    }
}
