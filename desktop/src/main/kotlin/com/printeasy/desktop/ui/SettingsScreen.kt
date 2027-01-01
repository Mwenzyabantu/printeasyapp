package com.printeasy.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.auth.DesktopAuthManager
import com.printeasy.desktop.copilot.AutonomyMode
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.print.DetectedPrinter
import com.printeasy.desktop.print.DuplexOption
import com.printeasy.desktop.print.PaperSizeOption
import java.io.File

/**
 * Clean, collapsible Settings screen giving the user complete control over:
 * - Appearance (System / Light / Dark)
 * - Default B&W and Color Printers (no hardcoded printer defaults!)
 * - Default Print Options & Rates
 * - Daily Copilot Defaults
 * - LAN Sync & Local Storage Folder
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    currentRole: DesktopRole,
    prefs: DesktopUiPrefs,
    printers: List<DetectedPrinter>,
    storageDir: File,
    lanUrl: String,
    isServerRunning: Boolean,
    onUpdatePrefs: (DesktopUiPrefs) -> Unit,
    onRefreshPrinters: () -> Unit,
    onOpenStorageFolder: () -> Unit,
    onOpenAuditLog: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val isShopAdmin = currentRole == DesktopRole.SHOP_OWNER || currentRole == DesktopRole.STAFF

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = t.textPrimary)

        // Appearance (always visible, compact)
        SettingsGroupCard(title = "Appearance", defaultExpanded = true) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemePreference.entries.forEach { mode ->
                    val selected = prefs.themePreference == mode
                    val icon = when (mode) {
                        ThemePreference.SYSTEM -> Icons.Rounded.BrightnessAuto
                        ThemePreference.LIGHT -> Icons.Rounded.LightMode
                        ThemePreference.DARK -> Icons.Rounded.DarkMode
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) t.brandSoft else t.subtleBg,
                        border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { onUpdatePrefs(prefs.copy(themePreference = mode)) },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(icon, contentDescription = null, tint = if (selected) t.brand else t.textMuted, modifier = Modifier.size(16.dp))
                            Text(
                                mode.label,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) t.brand else t.textPrimary,
                            )
                        }
                    }
                }
            }
        }

        // Printers & Print Defaults (Owner / Staff / Customer can pick their own printer!)
        if (currentRole != DesktopRole.FOUNDER) {
            SettingsGroupCard(title = "Printers & defaults", defaultExpanded = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${printers.size} printer${if (printers.size == 1) "" else "s"} detected",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted,
                    )
                    OutlinedButton(onClick = onRefreshPrinters, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, t.hairline)) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = t.textSecondary)
                        Spacer(Modifier.width(5.dp))
                        Text("Refresh", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                    }
                }

                if (printers.isEmpty()) {
                    Text(
                        "No printers found yet. Connect a USB or Wi-Fi printer in Windows Settings, then click Refresh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = t.textMuted,
                    )
                } else {
                    Text("Default B&W printer", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PrinterChoiceChip("System default", prefs.defaultBwPrinterName.isBlank()) {
                            onUpdatePrefs(prefs.copy(defaultBwPrinterName = ""))
                        }
                        printers.forEach { p ->
                            PrinterChoiceChip(p.name, prefs.defaultBwPrinterName.equals(p.name, ignoreCase = true)) {
                                onUpdatePrefs(prefs.copy(defaultBwPrinterName = p.name))
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Text("Default Color printer", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        PrinterChoiceChip("Same as B&W", prefs.defaultColorPrinterName.isBlank()) {
                            onUpdatePrefs(prefs.copy(defaultColorPrinterName = ""))
                        }
                        printers.forEach { p ->
                            val label = if (p.supportsColor) "${p.name} (Color)" else p.name
                            PrinterChoiceChip(label, prefs.defaultColorPrinterName.equals(p.name, ignoreCase = true)) {
                                onUpdatePrefs(prefs.copy(defaultColorPrinterName = p.name))
                            }
                        }
                    }
                }

                HorizontalDivider(color = t.hairline)

                Text("Paper & sides defaults", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaperSizeOption.entries.forEach { p ->
                        PrinterChoiceChip(p.label, prefs.defaultPaperSize == p) {
                            onUpdatePrefs(prefs.copy(defaultPaperSize = p))
                        }
                    }
                    DuplexOption.entries.forEach { d ->
                        PrinterChoiceChip(d.label.substringBefore(" ("), prefs.defaultDuplex == d) {
                            onUpdatePrefs(prefs.copy(defaultDuplex = d))
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("Smart Split B&W / Color", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = t.textPrimary)
                        Text("Route B&W and color pages automatically to save toner", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    }
                    Switch(
                        checked = prefs.defaultSmartSplit,
                        onCheckedChange = { onUpdatePrefs(prefs.copy(defaultSmartSplit = it)) },
                    )
                }
            }
        }

        // Editable Pricing (Owner only — collapsed by default!)
        if (currentRole == DesktopRole.SHOP_OWNER) {
            var bwText by remember(prefs.bwRateZmw) { mutableStateOf(prefs.bwRateZmw.toString()) }
            var colorText by remember(prefs.colorRateZmw) { mutableStateOf(prefs.colorRateZmw.toString()) }

            SettingsGroupCard(title = "Print rates (Kwacha)", defaultExpanded = false) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = bwText,
                        onValueChange = { raw ->
                            bwText = raw.filter { it.isDigit() || it == '.' }
                            bwText.toDoubleOrNull()?.let { onUpdatePrefs(prefs.copy(bwRateZmw = it)) }
                        },
                        label = { Text("B&W per page (K)") },
                        singleLine = true,
                        shape = RoundedCornerShape(9.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.brand, unfocusedBorderColor = t.hairline),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = colorText,
                        onValueChange = { raw ->
                            colorText = raw.filter { it.isDigit() || it == '.' }
                            colorText.toDoubleOrNull()?.let { onUpdatePrefs(prefs.copy(colorRateZmw = it)) }
                        },
                        label = { Text("Color per page (K)") },
                        singleLine = true,
                        shape = RoundedCornerShape(9.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.brand, unfocusedBorderColor = t.hairline),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        // Daily Copilot Defaults (collapsed by default!)
        SettingsGroupCard(title = "Copilot defaults (saved every day)", defaultExpanded = false) {
            Text("Default mode for new chats", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AutonomyMode.entries.forEach { mode ->
                    PrinterChoiceChip(mode.label, prefs.defaultCopilotMode == mode) {
                        onUpdatePrefs(prefs.copy(defaultCopilotMode = mode))
                    }
                }
            }
            Text(prefs.defaultCopilotMode.description, style = MaterialTheme.typography.labelSmall, color = t.textMuted)

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                var pagesText by remember(prefs.maxAutoPrintPages) { mutableStateOf(prefs.maxAutoPrintPages.toString()) }
                var totalText by remember(prefs.maxAutoPrintTotalZmw) { mutableStateOf(prefs.maxAutoPrintTotalZmw.toInt().toString()) }
                OutlinedTextField(
                    value = pagesText,
                    onValueChange = { raw ->
                        pagesText = raw.filter(Char::isDigit).take(3)
                        pagesText.toIntOrNull()?.let { onUpdatePrefs(prefs.copy(maxAutoPrintPages = it.coerceIn(1, 500))) }
                    },
                    label = { Text("Auto-print max pages") },
                    singleLine = true,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { raw ->
                        totalText = raw.filter(Char::isDigit).take(5)
                        totalText.toDoubleOrNull()?.let { onUpdatePrefs(prefs.copy(maxAutoPrintTotalZmw = it.coerceIn(1.0, 50000.0))) }
                    },
                    label = { Text("Auto-print max K") },
                    singleLine = true,
                    shape = RoundedCornerShape(9.dp),
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // System, LAN Sync, Storage & Google Sign-In Config (collapsed by default!)
        SettingsGroupCard(title = "System & storage", defaultExpanded = false) {
            if (isShopAdmin) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("LAN Wi-Fi Sync", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = t.textPrimary)
                        Text(if (isServerRunning) lanUrl else "Offline", style = MaterialTheme.typography.labelSmall.mono(), color = t.textMuted)
                    }
                    StatusPill(
                        label = if (isServerRunning) "Online" else "Stopped",
                        containerColor = if (isServerRunning) t.successSoft else t.warningSoft,
                        contentColor = if (isServerRunning) t.success else t.warning,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onOpenStorageFolder, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, t.hairline)) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp), tint = t.textSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Open ${storageDir.name}", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                }
                if (currentRole == DesktopRole.SHOP_OWNER || currentRole == DesktopRole.FOUNDER) {
                    OutlinedButton(onClick = onOpenAuditLog, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, t.hairline)) {
                        Text("View activity log", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                    }
                }
            }
            HorizontalDivider(color = t.hairline)
            Text(
                "Preferences file: ${DesktopPreferences.prefsFilePath()}",
                style = MaterialTheme.typography.labelSmall.mono(),
                color = t.textMuted,
            )
            Text(
                "Google OAuth config: ${DesktopAuthManager.authConfigPath()}",
                style = MaterialTheme.typography.labelSmall.mono(),
                color = t.textMuted,
            )
            Text("Print Easy Desktop v1.0.0", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
        }
    }
}

@Composable
private fun SettingsGroupCard(
    title: String,
    defaultExpanded: Boolean,
    content: @Composable () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    var expanded by remember { mutableStateOf(defaultExpanded) }

    DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                Icon(
                    if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = t.textMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    HorizontalDivider(color = t.hairline)
                    content()
                }
            }
        }
    }
}

@Composable
private fun PrinterChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) t.brandSoft else t.subtleBg,
        border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = t.brand, modifier = Modifier.size(13.dp))
            } else {
                Icon(Icons.Rounded.Print, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(13.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                color = if (selected) t.brand else t.textPrimary,
                maxLines = 1,
            )
        }
    }
}
