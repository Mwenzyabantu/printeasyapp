package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.CapabilityCatalog
import com.example.domain.OperatingHours
import com.example.domain.PricingEngine
import com.example.domain.ShopStatus
import com.example.ui.components.AiStageCheckBanner
import com.example.ui.components.CapabilitiesSelector
import com.example.ui.components.DeliveryTierEditor
import com.example.ui.components.OperatingHoursEditor
import com.example.ui.components.OsmLocationPicker
import com.example.ui.components.PrintEasyGlassDialog
import com.example.ui.components.ShopLogoPickerRow
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.ShopOwnerState
import com.example.viewmodel.ShopOwnerViewModel
import com.google.firebase.auth.FirebaseAuth

@Composable
fun MyShopScreen(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    onRerunOnboarding: () -> Unit,
    onSignOut: () -> Unit,
    onMessage: (String) -> Unit,
    onDirtyStateChanged: (changedFields: List<String>, onSave: () -> Unit, onDiscard: () -> Unit) -> Unit = { _, _, _ -> },
) {
    val shop = state.shop ?: return
    val cs = MaterialTheme.colorScheme
    val syncing by viewModel.syncing.collectAsStateWithLifecycle()
    val lastSync by viewModel.lastSyncStatus.collectAsStateWithLifecycle()
    val user = remember { FirebaseAuth.getInstance().currentUser }

    // All editable business profile state (mirrors onboarding)
    var name by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.name) }
    var ownerName by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.ownerName) }
    var description by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.description) }
    var logoBase64 by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.logoBase64) }
    var status by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(ShopStatus.fromKey(shop.status)) }
    var email by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.email) }
    var phone by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.phone) }
    var whatsapp by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.whatsapp) }
    var mtnNumber by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.mtnNumber) }
    var airtelNumber by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.airtelNumber) }
    var zamtelNumber by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.zamtelNumber) }
    var acceptsCash by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.acceptsCash) }
    var acceptsMtn by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.acceptsMtn) }
    var acceptsAirtel by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.acceptsAirtel) }
    var acceptsZamtel by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.acceptsZamtel) }

    var operatingHours by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(OperatingHours.fromJson(shop.operatingHoursJson)) }
    var capabilities by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(CapabilityCatalog.settingsFromJson(shop.capabilitiesJson)) }
    var customCapabilities by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(CapabilityCatalog.customFromJson(shop.customCapabilitiesJson)) }

    var address by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.location) }
    var landmarkDirections by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.landmarkDirections) }
    var lat by remember(shop.id, shop.updatedAtMillis) { mutableDoubleStateOf(shop.latitude) }
    var lng by remember(shop.id, shop.updatedAtMillis) { mutableDoubleStateOf(shop.longitude) }

    var deliveryAvailable by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.deliveryAvailable) }
    var flatRateEnabled by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(shop.deliveryFlatRateEnabled) }
    var flatFeeText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf("%.2f".format(shop.deliveryFlatFee)) }
    var baseFeeText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf("%.2f".format(shop.deliveryBaseRate)) }
    var baseKmText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf("%.1f".format(shop.deliveryBaseKm)) }
    var extraPerKmText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf("%.2f".format(shop.deliveryExtraPerKm)) }
    var freeAboveText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf(if (shop.deliveryFreeAbove > 0) "%.2f".format(shop.deliveryFreeAbove) else "") }

    var rushExpressText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf("%.2f".format(shop.rushExpress)) }
    var rushUrgentText by remember(shop.id, shop.updatedAtMillis) { mutableStateOf("%.2f".format(shop.rushUrgent)) }

    var showClearDialog by remember { mutableStateOf(false) }

    fun saveAll() {
        val hoursErrors = operatingHours.validate()
        if (hoursErrors.isNotEmpty()) {
            onMessage(hoursErrors.first())
            return
        }
        val bwPrice = capabilities.firstOrNull { it.key == "bw_a4" }?.price ?: shop.priceBw
        val colorPrice = capabilities.firstOrNull { it.key == "color_a4" }?.price ?: shop.priceColor
        val staplePrice = capabilities.firstOrNull { it.key == "stapling" }?.price ?: shop.staplePrice
        val bindPrice = capabilities.firstOrNull { it.key == "spiral_binding" }?.price ?: shop.bindingPrice
        val lamPrice = capabilities.firstOrNull { it.key == "lamination" }?.price ?: shop.laminationPrice
        val punchPrice = capabilities.firstOrNull { it.key == "hole_punching" }?.price ?: shop.holePunchPrice

        viewModel.saveShop(
            shop.copy(
                name = name.trim().ifBlank { shop.name },
                ownerName = ownerName.trim(),
                description = description.trim(),
                status = status.key,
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
            ),
        ) {
            onMessage("Shop settings saved & synced.")
        }
    }

    fun discardAll() {
        name = shop.name
        ownerName = shop.ownerName
        description = shop.description
        logoBase64 = shop.logoBase64
        status = ShopStatus.fromKey(shop.status)
        email = shop.email
        phone = shop.phone
        whatsapp = shop.whatsapp
        mtnNumber = shop.mtnNumber
        airtelNumber = shop.airtelNumber
        zamtelNumber = shop.zamtelNumber
        acceptsCash = shop.acceptsCash
        acceptsMtn = shop.acceptsMtn
        acceptsAirtel = shop.acceptsAirtel
        acceptsZamtel = shop.acceptsZamtel
        operatingHours = OperatingHours.fromJson(shop.operatingHoursJson)
        capabilities = CapabilityCatalog.settingsFromJson(shop.capabilitiesJson)
        customCapabilities = CapabilityCatalog.customFromJson(shop.customCapabilitiesJson)
        address = shop.location
        landmarkDirections = shop.landmarkDirections
        lat = shop.latitude
        lng = shop.longitude
        deliveryAvailable = shop.deliveryAvailable
        flatRateEnabled = shop.deliveryFlatRateEnabled
        flatFeeText = "%.2f".format(shop.deliveryFlatFee)
        baseFeeText = "%.2f".format(shop.deliveryBaseRate)
        baseKmText = "%.1f".format(shop.deliveryBaseKm)
        extraPerKmText = "%.2f".format(shop.deliveryExtraPerKm)
        freeAboveText = if (shop.deliveryFreeAbove > 0) "%.2f".format(shop.deliveryFreeAbove) else ""
        rushExpressText = "%.2f".format(shop.rushExpress)
        rushUrgentText = "%.2f".format(shop.rushUrgent)
    }

    val changedFields = buildList {
        if (name != shop.name) add("Shop name")
        if (ownerName != shop.ownerName) add("Owner / manager name")
        if (description != shop.description) add("Public tagline")
        if (logoBase64 != shop.logoBase64) add("Shop logo")
        if (status.key != shop.status) add("Shop status (${status.label})")
        if (phone != shop.phone || whatsapp != shop.whatsapp || email != shop.email) add("Contact details")
        if (mtnNumber != shop.mtnNumber || airtelNumber != shop.airtelNumber || zamtelNumber != shop.zamtelNumber) add("Mobile money numbers")
        if (acceptsCash != shop.acceptsCash || acceptsMtn != shop.acceptsMtn || acceptsAirtel != shop.acceptsAirtel || acceptsZamtel != shop.acceptsZamtel) add("Accepted payment methods")
        if (operatingHours.toJson() != OperatingHours.fromJson(shop.operatingHoursJson).toJson()) add("Operating hours")
        if (kotlin.math.abs(lat - shop.latitude) > 0.00001 || kotlin.math.abs(lng - shop.longitude) > 0.00001) add("Map location pin")
        if (address != shop.location) add("Street address")
        if (landmarkDirections != shop.landmarkDirections) add("Landmark directions")
        if (CapabilityCatalog.settingsToJson(capabilities) != CapabilityCatalog.settingsToJson(CapabilityCatalog.settingsFromJson(shop.capabilitiesJson)) ||
            CapabilityCatalog.customToJson(customCapabilities) != CapabilityCatalog.customToJson(CapabilityCatalog.customFromJson(shop.customCapabilitiesJson))
        ) add("Services & pricing")
        if (deliveryAvailable != shop.deliveryAvailable || flatRateEnabled != shop.deliveryFlatRateEnabled ||
            flatFeeText != "%.2f".format(shop.deliveryFlatFee) || baseFeeText != "%.2f".format(shop.deliveryBaseRate) ||
            baseKmText != "%.1f".format(shop.deliveryBaseKm) || extraPerKmText != "%.2f".format(shop.deliveryExtraPerKm) ||
            freeAboveText != (if (shop.deliveryFreeAbove > 0) "%.2f".format(shop.deliveryFreeAbove) else "")
        ) add("Delivery settings")
        if (rushExpressText != "%.2f".format(shop.rushExpress) || rushUrgentText != "%.2f".format(shop.rushUrgent)) add("Rush turnaround pricing")
    }

    androidx.compose.runtime.LaunchedEffect(changedFields) {
        onDirtyStateChanged(changedFields, { saveAll() }, { discardAll() })
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onDirtyStateChanged(emptyList(), {}, {}) }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Shop Status Card (Open / Paused / Closed)
            item {
                SettingsCard(title = "Shop Status", icon = true) {
                    Text(
                        text = "Code: ${shop.shopCode}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = cs.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ShopStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status == st,
                                onClick = { status = st },
                                label = { Text(st.label) },
                                modifier = Modifier.testTag("shop_status_${st.key}"),
                            )
                        }
                    }
                }
            }

            // Public Profile & Contact Numbers
            item {
                SettingsCard(title = "Business Info & Contacts") {
                    ShopLogoPickerRow(
                        shopName = name,
                        logoBase64 = logoBase64,
                        onLogoChanged = { logoBase64 = it },
                        onMessage = onMessage,
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Shop Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ownerName, onValueChange = { ownerName = it }, label = { Text("Owner / Manager") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Public Tagline") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone Call") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = mtnNumber, onValueChange = { mtnNumber = it }, label = { Text("MTN MoMo") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = airtelNumber, onValueChange = { airtelNumber = it }, label = { Text("Airtel Money") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = zamtelNumber, onValueChange = { zamtelNumber = it }, label = { Text("Zamtel (opt)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email (opt)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = acceptsCash, onClick = { acceptsCash = !acceptsCash }, label = { Text("Cash") })
                        FilterChip(selected = acceptsMtn, onClick = { acceptsMtn = !acceptsMtn }, label = { Text("MTN") })
                        FilterChip(selected = acceptsAirtel, onClick = { acceptsAirtel = !acceptsAirtel }, label = { Text("Airtel") })
                        FilterChip(selected = acceptsZamtel, onClick = { acceptsZamtel = !acceptsZamtel }, label = { Text("Zamtel") })
                    }
                }
            }

            // Operating Hours with Lunch Break
            item {
                SettingsCard(title = "Hours & Schedule") {
                    OperatingHoursEditor(hours = operatingHours, onHoursChanged = { operatingHours = it })
                }
            }

            // Location Pin + Optional Address
            item {
                SettingsCard(title = "Location") {
                    OsmLocationPicker(
                        latitude = lat,
                        longitude = lng,
                        shopTitle = name,
                        onLocationChanged = { a, b -> lat = a; lng = b },
                        onStatusMessage = onMessage,
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Street Address (Optional)") },
                        placeholder = { Text("e.g. Jumbo Drive, Copper Street, Kitwe, Zambia") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = landmarkDirections,
                        onValueChange = { landmarkDirections = it },
                        label = { Text("Landmark / Campus Directions (Optional)") },
                        placeholder = { Text("e.g. Just opposite Restaurant Shop, Block A") },
                        supportingText = { Text("Great for universities, malls, or shared buildings.") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Capabilities & Custom Services
            item {
                SettingsCard(title = "Capabilities & Custom Services") {
                    CapabilitiesSelector(
                        capabilities = capabilities,
                        customCapabilities = customCapabilities,
                        onCapabilitiesChanged = { capabilities = it },
                        onCustomChanged = { customCapabilities = it },
                        aiAssistant = viewModel.aiAssistant,
                        onMessage = onMessage,
                    )
                }
            }

            // Pricing per enabled service + Delivery Tiers + Turnaround
            item {
                SettingsCard(title = "Pricing & Delivery") {
                    val priceDrafts = remember(shop.id) { mutableStateMapOf<String, String>() }
                    capabilities.filter { it.enabled }.forEach { cap ->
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
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(def.label, style = MaterialTheme.typography.bodyMedium)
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

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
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

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                    val sameDayMult = rushExpressText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 1.5
                    val urgentMult = rushUrgentText.toDoubleOrNull()?.coerceAtLeast(1.0) ?: 2.0
                    Text("How Fast Can You Finish? (Optional Extra Charge)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    Text(
                        "Normal (1–2 days): a K10 job stays K10 · Same Day: ${PricingEngine.formatKwacha(10.0 * sameDayMult)} · Urgent (1–3 hrs): ${PricingEngine.formatKwacha(10.0 * urgentMult)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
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

                    AiStageCheckBanner(
                        stageLabel = "Shop Profile",
                        aiAssistant = viewModel.aiAssistant,
                        onApplyDescription = { description = it },
                        detailsBuilder = {
                            "Name: $name\nDescription: $description\nPhone: $phone | WhatsApp: $whatsapp | MTN: $mtnNumber | Airtel: $airtelNumber\nHours: ${operatingHours.toSummaryString()}\nAddress: $address\nDelivery flat=$flatRateEnabled base=K$baseFeeText/${baseKmText}km extra=K$extraPerKmText"
                        },
                    )
                }
            }

            // Save button
            item {
                Button(
                    onClick = { saveAll() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_shop_settings_button"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Save Changes")
                }
            }

            // Account & Cloud Sync
            item {
                SettingsCard(title = "Account & Cloud Sync") {
                    Text(
                        text = user?.email ?: user?.displayName ?: "Signed in with Google",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    )
                    if (!lastSync.isNullOrBlank()) {
                        Text(lastSync.orEmpty(), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.syncNow { onMessage(it) } },
                            enabled = !syncing,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("sync_now_button"),
                        ) {
                            if (syncing) {
                                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            } else {
                                Icon(Icons.Rounded.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text("Sync Now")
                        }
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).testTag("sign_out_button"),
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out")
                        }
                    }
                }
            }

            // Setup Wizard & Clear All Shop Data
            item {
                SettingsCard(title = "Data & Setup") {
                    OutlinedButton(
                        onClick = onRerunOnboarding,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Run Setup Wizard Again")
                    }
                    OutlinedButton(
                        onClick = { showClearDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().testTag("clear_all_data_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear All Shop Data")
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        PrintEasyGlassDialog(
            title = "Clear All Shop Data?",
            message = "Choose whether to clear only orders, sales, and expenses, or reset the entire shop back to initial setup. This also clears synced cloud records.",
            icon = Icons.Rounded.DeleteForever,
            accentColor = cs.error,
            onDismiss = { showClearDialog = false },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        showClearDialog = false
                        viewModel.resetAllShopData { onMessage(it) }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.error),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Full Reset") }
                OutlinedButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearOperationalData { onMessage(it) }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Clear Orders & Finance Only") }
                OutlinedButton(
                    onClick = { showClearDialog = false },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Cancel") }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    icon: Boolean = false,
    content: @Composable () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (icon) Icon(Icons.Rounded.Storefront, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            }
            content()
        }
    }
}
