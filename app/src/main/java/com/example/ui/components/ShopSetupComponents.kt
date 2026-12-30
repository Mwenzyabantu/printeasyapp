package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.CapabilityCatalog
import com.example.domain.CapabilityCategory
import com.example.domain.CapabilitySetting
import com.example.domain.CustomCapability
import com.example.domain.DaySchedule
import com.example.domain.OperatingHours
import com.example.domain.PricingEngine
import com.example.firebase.AiCapabilityValidation
import com.example.firebase.AiReviewResult
import com.example.firebase.AiSmartProfileResult
import com.example.firebase.ShopAiAssistant
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import kotlinx.coroutines.launch

@Composable
fun OperatingHoursEditor(
    hours: OperatingHours,
    onHoursChanged: (OperatingHours) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val errors = remember(hours) { hours.validate() }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
            Text(
                text = "Operating Hours & Lunch Break",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            )
        }
        Text(
            text = "Pick exact open, close, and optional lunch break times — no typing mistakes.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AssistChip(
                onClick = { onHoursChanged(hours.applyPreset("everyday")) },
                label = { Text("Every day (incl. Sun)") },
                modifier = Modifier.testTag("hours_preset_everyday"),
            )
            AssistChip(
                onClick = { onHoursChanged(hours.applyPreset("sun_fri")) },
                label = { Text("Sun–Fri 8–5") },
                modifier = Modifier.testTag("hours_preset_sun_fri"),
            )
            AssistChip(
                onClick = { onHoursChanged(hours.applyPreset("mon_sat_lunch")) },
                label = { Text("Mon–Sat + Lunch") },
                modifier = Modifier.testTag("hours_preset_lunch"),
            )
            AssistChip(
                onClick = { onHoursChanged(hours.applyPreset("mon_fri")) },
                label = { Text("Mon–Fri 8–5") },
                modifier = Modifier.testTag("hours_preset_mon_fri"),
            )
            AssistChip(
                onClick = { onHoursChanged(hours.applyMonFriToWeekdays()) },
                label = { Text("Copy Mon → Fri") },
            )
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
                hours.days.forEachIndexed { idx, day ->
                    DayScheduleRow(
                        schedule = day,
                        onChanged = { updated ->
                            val next = hours.days.toMutableList()
                            next[idx] = updated
                            onHoursChanged(hours.copy(days = next))
                        },
                    )
                    if (idx < hours.days.lastIndex) {
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.55f))
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceVariant.copy(alpha = 0.55f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Preview: ${hours.toSummaryString()}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        if (errors.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    errors.forEach { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = cs.onErrorContainer)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayScheduleRow(
    schedule: DaySchedule,
    onChanged: (DaySchedule) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Checkbox(
                    checked = schedule.open,
                    onCheckedChange = { onChanged(schedule.copy(open = it)) },
                    modifier = Modifier.testTag("day_toggle_${schedule.dayKey}"),
                )
                Text(
                    text = schedule.dayLabel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (schedule.open) cs.onSurface else cs.onSurfaceVariant,
                )
            }
            if (!schedule.open) {
                Text("Closed", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TimeDropdown(
                        value = schedule.openTime,
                        onSelected = { onChanged(schedule.copy(openTime = it)) },
                        label = "Open",
                    )
                    Text("–", color = cs.onSurfaceVariant)
                    TimeDropdown(
                        value = schedule.closeTime,
                        onSelected = { onChanged(schedule.copy(closeTime = it)) },
                        label = "Close",
                    )
                }
            }
        }

        AnimatedVisibility(visible = schedule.open) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Lunch break",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = schedule.hasLunchBreak,
                        onCheckedChange = { onChanged(schedule.copy(hasLunchBreak = it)) },
                    )
                }
                if (schedule.hasLunchBreak) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TimeDropdown(
                            value = schedule.breakStart,
                            onSelected = { onChanged(schedule.copy(breakStart = it)) },
                            label = "From",
                        )
                        Text("–", color = cs.onSurfaceVariant)
                        TimeDropdown(
                            value = schedule.breakEnd,
                            onSelected = { onChanged(schedule.copy(breakEnd = it)) },
                            label = "To",
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeDropdown(
    value: String,
    onSelected: (String) -> Unit,
    label: String,
) {
    var expanded by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = cs.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, cs.outlineVariant),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = cs.onSurface,
                )
                Icon(Icons.Rounded.ExpandMore, contentDescription = label, modifier = Modifier.size(16.dp), tint = cs.onSurfaceVariant)
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DaySchedule.TIME_OPTIONS.forEach { t ->
                DropdownMenuItem(
                    text = { Text(t, fontFamily = JetBrainsMonoFontFamily) },
                    onClick = {
                        onSelected(t)
                        expanded = false
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapabilitiesSelector(
    capabilities: List<CapabilitySetting>,
    customCapabilities: List<CustomCapability>,
    onCapabilitiesChanged: (List<CapabilitySetting>) -> Unit,
    onCustomChanged: (List<CustomCapability>) -> Unit,
    aiAssistant: ShopAiAssistant,
    onMessage: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var showAddCustom by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CapabilityCategory.entries.filter { it != CapabilityCategory.SPECIALTY }.forEach { category ->
            val items = CapabilityCatalog.PRESETS.filter { it.category == category }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = category.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                ) {
                    Column {
                        items.forEachIndexed { idx, def ->
                            val cur = capabilities.firstOrNull { it.key == def.key }
                                ?: CapabilitySetting(
                                    key = def.key,
                                    enabled = def.defaultEnabled,
                                    price = def.defaultPrice,
                                    isFree = false,
                                    askForQuote = false,
                                    unit = def.defaultUnit,
                                )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val updated = capabilities.map {
                                            if (it.key == def.key) it.copy(enabled = !it.enabled) else it
                                        }
                                        onCapabilitiesChanged(updated)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Checkbox(
                                    checked = cur.enabled,
                                    onCheckedChange = { checked ->
                                        val updated = capabilities.map {
                                            if (it.key == def.key) it.copy(enabled = checked) else it
                                        }
                                        onCapabilitiesChanged(updated)
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(def.label, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                    Text(def.shortHint, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                            }
                            if (idx < items.lastIndex) {
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }

        // Custom capabilities section
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Custom Services", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text("Add anything else you offer (banners, CVs, stamps, portraits…)", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            OutlinedButton(
                onClick = { showAddCustom = true },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("add_custom_capability_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add")
            }
        }

        if (customCapabilities.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, cs.outlineVariant),
            ) {
                Column {
                    customCapabilities.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(item.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    if (item.aiVerified) {
                                        Icon(
                                            Icons.Rounded.Verified,
                                            contentDescription = "AI verified",
                                            tint = LocalStatusColors.current.online,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                }
                                val priceStr = when {
                                    item.askForQuote -> "Ask for Quote"
                                    item.isFree -> "Free"
                                    else -> "${PricingEngine.formatKwacha(item.price)} / ${item.unit.removePrefix("per ")}"
                                }
                                Text("${item.category} · $priceStr", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                            IconButton(
                                onClick = { onCustomChanged(customCapabilities.filterNot { it.id == item.id }) },
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove ${item.name}", tint = cs.error)
                            }
                        }
                        if (idx < customCapabilities.lastIndex) {
                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        }
    }

    if (showAddCustom) {
        AddCustomCapabilityDialog(
            aiAssistant = aiAssistant,
            onDismiss = { showAddCustom = false },
            onAdd = { added ->
                onCustomChanged(customCapabilities + added)
                showAddCustom = false
                onMessage("Added \"${added.name}\".")
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomCapabilityDialog(
    aiAssistant: ShopAiAssistant,
    onDismiss: () -> Unit,
    onAdd: (CustomCapability) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("per job") }
    var priceText by remember { mutableStateOf("") }
    var askForQuote by remember { mutableStateOf(false) }
    var isFree by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var aiResult by remember { mutableStateOf<AiCapabilityValidation?>(null) }
    var aiError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    PrintEasyModalSheet(
        title = "Add Custom Service",
        subtitle = "Add anything extra your print shop offers — banners, stamps, typing, portraits.",
        icon = Icons.Rounded.Add,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        val cleanName = name.trim()
                        if (cleanName.isEmpty()) return@Button
                        val p = priceText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                        onAdd(
                            CustomCapability(
                                name = cleanName,
                                category = aiResult?.category ?: "Specialty",
                                unit = unit,
                                price = if (askForQuote || isFree) 0.0 else p,
                                isFree = isFree && !askForQuote,
                                askForQuote = askForQuote,
                                aiVerified = aiResult?.isValid == true,
                                aiNote = aiResult?.reason.orEmpty(),
                            ),
                        )
                    },
                    enabled = name.isNotBlank() && (aiResult == null || aiResult?.isValid == true),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) {
                    Text("Add Service")
                }
            }
        },
    ) {
        ModalSectionCard(title = "Service Details") {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    aiResult = null
                    aiError = null
                },
                label = { Text("Service name") },
                placeholder = { Text("e.g. Thesis Hardcover Binding") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Short description (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        ModalSectionCard(title = "How You Charge") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CapabilityCatalog.UNITS.forEach { u ->
                    FilterChip(
                        selected = unit == u,
                        onClick = { unit = u },
                        label = { Text(u) },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = !askForQuote && !isFree,
                    onClick = { askForQuote = false; isFree = false },
                    label = { Text("Fixed") },
                )
                FilterChip(
                    selected = isFree && !askForQuote,
                    onClick = { isFree = true; askForQuote = false; priceText = "0" },
                    label = { Text("Free") },
                )
                FilterChip(
                    selected = askForQuote,
                    onClick = { askForQuote = true; isFree = false },
                    label = { Text("Quote") },
                )
            }
            if (!askForQuote && !isFree) {
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { raw ->
                        val cleaned = raw.filter { it.isDigit() || it == '.' }
                        if (cleaned.count { it == '.' } <= 1) priceText = cleaned
                    },
                    label = { Text("Price (K)") },
                    prefix = { Text("K") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        OutlinedButton(
            onClick = {
                if (name.isBlank()) {
                    aiError = "Type a service name first."
                    return@OutlinedButton
                }
                checking = true
                aiError = null
                scope.launch {
                    aiAssistant.validateCustomCapability(name, priceText, note).fold(
                        onSuccess = { res ->
                            aiResult = res
                            if (res.isValid) {
                                name = res.normalizedName
                                unit = res.suggestedUnit
                                askForQuote = res.askForQuote
                                if (!res.askForQuote && priceText.isBlank() && res.suggestedPriceZmw > 0.0) {
                                    priceText = "%.2f".format(res.suggestedPriceZmw)
                                }
                            }
                        },
                        onFailure = { err ->
                            aiError = err.localizedMessage ?: "Could not reach AI check."
                        },
                    )
                    checking = false
                }
            },
            enabled = !checking,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp),
        ) {
            if (checking) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(if (checking) "Checking with AI…" else "Verify with AI")
        }

        aiResult?.let { res ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (res.isValid) LocalStatusColors.current.onlineContainer else cs.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (res.isValid) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (res.isValid) LocalStatusColors.current.online else cs.error,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(
                            if (res.isValid) "Looks valid — ${res.category}" else "Needs revision",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        if (res.reason.isNotBlank()) {
                            Text(res.reason, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        if (!aiError.isNullOrBlank()) {
            Text(aiError.orEmpty(), color = cs.error, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun DeliveryTierEditor(
    deliveryAvailable: Boolean,
    flatRateEnabled: Boolean,
    flatFee: String,
    baseFee: String,
    baseKm: String,
    extraPerKm: String,
    freeAbove: String,
    onDeliveryAvailableChanged: (Boolean) -> Unit,
    onFlatRateChanged: (Boolean) -> Unit,
    onFlatFeeChanged: (String) -> Unit,
    onBaseFeeChanged: (String) -> Unit,
    onBaseKmChanged: (String) -> Unit,
    onExtraPerKmChanged: (String) -> Unit,
    onFreeAboveChanged: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Offer Delivery", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                Text("Turn off if customers only pick up at your shop.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
            Switch(checked = deliveryAvailable, onCheckedChange = onDeliveryAvailableChanged)
        }

        AnimatedVisibility(visible = deliveryAvailable) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !flatRateEnabled,
                        onClick = { onFlatRateChanged(false) },
                        label = { Text("By distance") },
                    )
                    FilterChip(
                        selected = flatRateEnabled,
                        onClick = { onFlatRateChanged(true) },
                        label = { Text("Flat fee") },
                    )
                }

                if (flatRateEnabled) {
                    OutlinedTextField(
                        value = flatFee,
                        onValueChange = onFlatFeeChanged,
                        label = { Text("Flat delivery fee (K)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = baseFee,
                            onValueChange = onBaseFeeChanged,
                            label = { Text("Base fee (K)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = baseKm,
                            onValueChange = onBaseKmChanged,
                            label = { Text("Covers (km)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    OutlinedTextField(
                        value = extraPerKm,
                        onValueChange = onExtraPerKmChanged,
                        label = { Text("Extra charge per km after base (K)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                OutlinedTextField(
                    value = freeAbove,
                    onValueChange = onFreeAboveChanged,
                    label = { Text("Free delivery above order total (K, optional)") },
                    placeholder = { Text("0 = never free") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                val preview = PricingEngine.formatDeliveryExamples(
                    flatRateEnabled = flatRateEnabled,
                    flatFee = flatFee.toDoubleOrNull() ?: 0.0,
                    baseFee = baseFee.toDoubleOrNull() ?: 0.0,
                    baseKm = baseKm.toDoubleOrNull() ?: 0.0,
                    extraPerKm = extraPerKm.toDoubleOrNull() ?: 0.0,
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Customer examples", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Text(preview, style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold), color = cs.primary)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SmartSetupAssistantCard(
    aiAssistant: ShopAiAssistant,
    draftText: String,
    onDraftTextChanged: (String) -> Unit,
    onApplyProfile: (AiSmartProfileResult) -> Unit,
    onMessage: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var isRecording by remember { mutableStateOf(false) }
    var isTranscribing by remember { mutableStateOf(false) }
    var amplitude by remember { mutableStateOf(0f) }
    var elapsedSeconds by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AiSmartProfileResult?>(null) }
    val scope = rememberCoroutineScope()

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.primaryContainer.copy(alpha = 0.38f),
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                Text("Smart Setup Assistant", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
            }
            Text(
                "Tap Speak to record silently inside the app — zero beeps, no cutoffs on pauses. It only stops when you tap Stop & Transcribe, then AI turns your voice into text and fills the form for review.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            OutlinedTextField(
                value = draftText,
                onValueChange = onDraftTextChanged,
                placeholder = { Text("e.g. Campus Print Hub opposite Restaurant Shop Block A. Open Sun–Fri 8–5 with lunch 12–1. MTN 0966..., Airtel 0977.... We do B&W K1.50, color K5, thesis binding & CV typing.") },
                maxLines = 5,
                modifier = Modifier.fillMaxWidth().testTag("smart_setup_input"),
            )
            ListeningLiveBanner(
                visible = isRecording,
                amplitude = amplitude,
                elapsedSeconds = elapsedSeconds,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContinuousVoiceControl(
                    aiAssistant = aiAssistant,
                    isRecording = isRecording,
                    isTranscribing = isTranscribing,
                    onRecordingChange = { isRecording = it },
                    onTranscribingChange = { isTranscribing = it },
                    onAmplitude = { amplitude = it },
                    onElapsedSeconds = { elapsedSeconds = it },
                    onTranscriptReady = { transcript ->
                        val next = if (draftText.isBlank()) transcript else "${draftText.trim()} $transcript"
                        onDraftTextChanged(next)
                    },
                    onMessage = onMessage,
                    modifier = if (isRecording) Modifier.weight(1f) else Modifier,
                )
                if (!isRecording) {
                    Button(
                        onClick = {
                            if (draftText.isBlank()) {
                                onMessage("Speak or describe your shop first.")
                                return@Button
                            }
                            loading = true
                            scope.launch {
                                aiAssistant.smartProfileFromDescription(draftText).fold(
                                    onSuccess = { res ->
                                        result = res
                                        onApplyProfile(res)
                                    },
                                    onFailure = { err -> onMessage(err.localizedMessage ?: "AI helper unavailable.") },
                                )
                                loading = false
                            }
                        },
                        enabled = !loading && !isTranscribing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("smart_setup_button"),
                    ) {
                        if (loading) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = cs.onPrimary, modifier = Modifier.size(16.dp))
                        } else {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (loading) "Filling form…" else "Fill Form with AI")
                    }
                }
            }

            result?.let { res ->
                val highlights = res.extractedHighlights()
                HorizontalDivider(color = cs.primary.copy(alpha = 0.2f))
                Text(
                    "Applied to your form — review below before continuing:",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = cs.primary,
                )
                Text(res.summary, style = MaterialTheme.typography.bodySmall)
                if (highlights.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        highlights.forEach { h ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = cs.surface,
                                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.25f)),
                            ) {
                                Text(
                                    h,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = { result = null }) {
                    Text("Dismiss summary")
                }
            }
        }
    }
}

@Composable
fun AiStageCheckBanner(
    stageLabel: String,
    detailsBuilder: () -> String,
    aiAssistant: ShopAiAssistant,
    onApplyDescription: ((String) -> Unit)? = null,
    externalReview: AiReviewResult? = null,
    externalChecking: Boolean = false,
    externalError: String? = null,
    onReviewCompleted: ((AiReviewResult) -> Unit)? = null,
    onManualCheckOverride: (() -> Unit)? = null,
    alreadyVerifiedLabel: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    val scope = rememberCoroutineScope()
    var localChecking by remember { mutableStateOf(false) }
    var localReview by remember { mutableStateOf<AiReviewResult?>(null) }
    var localError by remember { mutableStateOf<String?>(null) }

    val checking = externalChecking || localChecking
    val review = externalReview ?: localReview
    val error = externalError ?: localError

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            onClick = {
                if (onManualCheckOverride != null) {
                    onManualCheckOverride()
                    return@OutlinedButton
                }
                val details = detailsBuilder()
                if (details.isBlank()) {
                    val quick = AiReviewResult(true, "Nothing new to check — looks ready.", emptyList(), emptyList())
                    localReview = quick
                    onReviewCompleted?.invoke(quick)
                    return@OutlinedButton
                }
                localChecking = true
                localError = null
                scope.launch {
                    aiAssistant.reviewShopSetup(stageLabel, details).fold(
                        onSuccess = {
                            localReview = it
                            onReviewCompleted?.invoke(it)
                        },
                        onFailure = { localError = it.localizedMessage ?: "AI check timed out — you can still continue." },
                    )
                    localChecking = false
                }
            },
            enabled = !checking,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("ai_check_${stageLabel.lowercase().replace(" ", "_")}"),
        ) {
            if (checking) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    checking -> "Checking $stageLabel…"
                    !alreadyVerifiedLabel.isNullOrBlank() -> alreadyVerifiedLabel
                    else -> "AI Check $stageLabel"
                },
            )
        }

        if (!error.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onErrorContainer,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }

        review?.let { r ->
            val passed = r.isValid && r.warnings.isEmpty()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (passed) sc.onlineContainer else cs.errorContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, if (passed) sc.online.copy(alpha = 0.35f) else cs.error.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            if (passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = if (passed) sc.online else cs.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            r.summary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (passed) sc.onOnlineContainer else cs.onErrorContainer,
                        )
                    }
                    r.warnings.forEach { w ->
                        Text("• $w", style = MaterialTheme.typography.labelSmall, color = cs.error)
                    }
                    r.suggestions.forEach { s ->
                        Text("• $s", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                    if (onApplyDescription != null && r.suggestedDescription.isNotBlank()) {
                        TextButton(onClick = { onApplyDescription(r.suggestedDescription) }) {
                            Text("Use suggested tagline")
                        }
                    }
                }
            }
        }
    }
}
