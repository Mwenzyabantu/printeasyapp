package com.printeasy.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.PairedDeviceRecord
import com.printeasy.desktop.data.SyncConnectionMode
import com.printeasy.desktop.sync.DesktopAutoSyncEngine
import com.printeasy.desktop.sync.DesktopSyncServer
import com.printeasy.desktop.sync.DesktopSyncTransport
import com.printeasy.desktop.sync.QrPosterHelper

/**
 * Clean, zero-code Sync screen.
 * By default your signed-in phone connects automatically over Wi-Fi (all files fast & free)
 * or over the Internet Relay (small files auto-sync, large files wait for manual sync).
 * QR / 6-digit manual pairing is neatly tucked inside a collapsible section.
 */
@Composable
fun DesktopSyncScreen(
    syncServer: DesktopSyncServer,
    pairedDevices: List<PairedDeviceRecord>,
    storagePath: String,
    onStatusMessage: (String) -> Unit = {},
) {
    val t = PrintEasyTheme.tokens
    val isRunning by syncServer.running.collectAsState()
    val events by syncServer.events.collectAsState()
    val transport by DesktopAutoSyncEngine.transportState.collectAsState()
    val cloudPeers by DesktopAutoSyncEngine.cloudPeers.collectAsState()
    val pendingLarge by DesktopAutoSyncEngine.cloudPendingLargeFiles.collectAsState()

    var showManualQr by remember { mutableStateOf(false) }
    var showActivity by remember { mutableStateOf(false) }

    val qrBitmap = remember(showManualQr, syncServer.pairingQrPayload()) {
        if (!showManualQr) null
        else runCatching { QrPosterHelper.generateQrBitmap(syncServer.pairingQrPayload(), 200) }.getOrNull()
    }

    val (statusLabel, statusBg, statusFg) = when (transport) {
        DesktopSyncTransport.LAN_FAST -> Triple("Connected on Wi-Fi", t.successSoft, t.success)
        DesktopSyncTransport.INTERNET_RELAY -> Triple("Connected via Internet", t.brandSoft, t.brand)
        DesktopSyncTransport.WAITING -> Triple("Auto-connect ready", t.elevatedBg, t.textSecondary)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("Sync", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = t.textPrimary)
                Text(
                    "Sign in with the same account on your phone and PC to connect automatically — no code or QR needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textMuted,
                )
            }
            if (isRunning) {
                OutlinedButton(
                    onClick = { syncServer.stop() },
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(15.dp), tint = t.danger)
                    Spacer(Modifier.width(5.dp))
                    Text("Pause", color = t.textPrimary)
                }
            } else {
                Button(
                    onClick = { syncServer.start() },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Resume")
                }
            }
        }

        // Live Automatic Connection Summary Card
        DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier.size(40.dp).background(statusBg, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (transport == DesktopSyncTransport.INTERNET_RELAY) Icons.Rounded.Cloud else Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = statusFg,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(statusLabel, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                        Text(
                            when (transport) {
                                DesktopSyncTransport.LAN_FAST -> "All files (including large PDFs) sync fast & free over local Wi-Fi."
                                DesktopSyncTransport.INTERNET_RELAY -> "Small files (≤ 2 MB) sync automatically. Large files wait for manual sync."
                                DesktopSyncTransport.WAITING -> "Listening on ${syncServer.pairingUrl()} and Internet Relay."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textMuted,
                        )
                    }
                }
                Box(Modifier.size(8.dp).background(if (isRunning) statusFg else t.warning, CircleShape))
            }
        }

        // Connected Devices (LAN + Cloud combined cleanly)
        val totalConnected = pairedDevices.size + cloudPeers.size
        if (totalConnected > 0) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Your devices", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                pairedDevices.forEach { d ->
                    val isLan = runCatching { SyncConnectionMode.valueOf(d.connectionMode) }.getOrNull() == SyncConnectionMode.LAN_WIFI
                    DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp, cornerRadius = 11.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Devices, contentDescription = null, tint = t.brand, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(d.deviceName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                Text("${d.filesReceivedCount} files · ${formatRelativeDateTime(d.lastSeenAtMillis)}", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                            }
                            StatusPill(
                                label = if (isLan) "Wi-Fi Fast" else "Internet",
                                containerColor = if (isLan) t.successSoft else t.brandSoft,
                                contentColor = if (isLan) t.success else t.brand,
                            )
                        }
                    }
                }
                cloudPeers.forEach { peer ->
                    DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp, cornerRadius = 11.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.Cloud, contentDescription = null, tint = t.brand, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.deviceName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                Text("Seen ${formatRelativeDateTime(peer.lastSeenAtMs)}", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                            }
                            StatusPill(label = "Internet", containerColor = t.brandSoft, contentColor = t.brand)
                        }
                    }
                }
            }
        }

        // Large files waiting for manual sync over Internet
        if (pendingLarge.isNotEmpty()) {
            DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                Text("Large cloud files (> 2 MB · Manual sync)", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pendingLarge.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.fileName, style = MaterialTheme.typography.bodySmall, color = t.textPrimary)
                                Text("${"%.1f".format(item.sizeBytes / (1024.0 * 1024.0))} MB", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                            }
                            StatusPill(label = "Manual", containerColor = t.warningSoft, contentColor = t.warning)
                        }
                    }
                }
            }
        }

        // Collapsible Manual QR / Code Pairing (hidden by default!)
        DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showManualQr = !showManualQr }
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Connect manually (QR or code)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textSecondary)
                    Icon(
                        if (showManualQr) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        tint = t.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                AnimatedVisibility(visible = showManualQr) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HorizontalDivider(color = t.hairline)
                        Text(
                            "Only needed if connecting a device signed into a different account.",
                            style = MaterialTheme.typography.labelSmall,
                            color = t.textMuted,
                        )
                        qrBitmap?.let { bmp ->
                            Surface(shape = RoundedCornerShape(14.dp), color = Color.White, border = BorderStroke(1.dp, t.hairline)) {
                                Image(bitmap = bmp, contentDescription = "Manual pairing QR", modifier = Modifier.size(180.dp).padding(10.dp))
                            }
                        }
                        Text(syncServer.pairingCode, style = MaterialTheme.typography.headlineMedium.mono().tabular(), color = t.brand)
                        Text(syncServer.pairingUrl(), style = MaterialTheme.typography.labelSmall.mono(), color = t.textMuted)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { if (copyTextToClipboard(syncServer.pairingCode)) onStatusMessage("Copied code ${syncServer.pairingCode}") },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, t.hairline),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = t.textSecondary)
                                Spacer(Modifier.width(5.dp))
                                Text("Copy Code", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                            }
                            OutlinedButton(
                                onClick = { if (copyTextToClipboard(syncServer.pairingUrl())) onStatusMessage("Copied URL ${syncServer.pairingUrl()}") },
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, t.hairline),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = t.textSecondary)
                                Spacer(Modifier.width(5.dp))
                                Text("Copy URL", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                            }
                        }
                    }
                }
            }
        }

        // Collapsible Recent Activity Log
        if (events.isNotEmpty()) {
            DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 0.dp) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showActivity = !showActivity }
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Recent activity (${events.size})", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textSecondary)
                        Icon(
                            if (showActivity) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = t.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    AnimatedVisibility(visible = showActivity) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            HorizontalDivider(color = t.hairline)
                            events.take(15).forEach { ev ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(formatCompactTime(ev.timestampMs), style = MaterialTheme.typography.labelSmall.mono(), color = t.brand)
                                    Text(ev.message, style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
