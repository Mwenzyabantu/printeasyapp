package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PhoneAndroid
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.printeasy.desktop.data.PairedDeviceRecord
import com.printeasy.desktop.data.SyncConnectionMode
import com.printeasy.desktop.sync.DesktopSyncServer
import com.printeasy.desktop.sync.QrPosterHelper

/**
 * Elevated Phone ↔ Desktop Sync Workspace with framed QR pairing card,
 * one-click copy for code & URL, paired device cards, and live activity timeline.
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
    val qrBitmap = remember(syncServer.pairingQrPayload()) {
        runCatching { QrPosterHelper.generateQrBitmap(syncServer.pairingQrPayload(), 240) }.getOrNull()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = "Phone Sync",
            subtitle = "Connect Android phones over the same Wi-Fi or hotspot for fast, zero-data document transfers.",
            badge = {
                StatusPill(
                    label = if (isRunning) "Listener Active" else "Listener Stopped",
                    containerColor = if (isRunning) t.successSoft else t.warningSoft,
                    contentColor = if (isRunning) t.success else t.warning,
                    dotColor = if (isRunning) t.success else t.warning,
                )
            },
            actions = {
                if (isRunning) {
                    OutlinedButton(
                        onClick = { syncServer.stop() },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp), tint = t.danger)
                        Spacer(Modifier.width(6.dp))
                        Text("Stop Listener", color = t.textPrimary)
                    }
                } else {
                    Button(
                        onClick = { syncServer.start() },
                        shape = RoundedCornerShape(9.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Listener")
                    }
                }
            },
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: Framed QR Pairing Station
            DesktopCard(modifier = Modifier.weight(1.0f).fillMaxHeight(), padding = 22.dp) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = t.tealSoft,
                        border = BorderStroke(1.dp, t.teal.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Wifi, contentDescription = null, tint = t.teal, modifier = Modifier.size(17.dp))
                            Text(
                                "Same Wi-Fi or phone hotspot = fastest & free file sync.",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = t.teal,
                            )
                        }
                    }

                    // Always keep white frame around QR for effortless camera scanning in dark mode
                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, t.hairline),
                            shadowElevation = 2.dp,
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "Desktop Pairing QR Code",
                                modifier = Modifier.size(216.dp).padding(12.dp),
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("6-DIGIT PAIRING CODE", style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp, fontWeight = FontWeight.Bold), color = t.textMuted)
                        Text(
                            syncServer.pairingCode,
                            style = MaterialTheme.typography.displaySmall.mono().tabular().copy(letterSpacing = 4.sp, fontWeight = FontWeight.ExtraBold),
                            color = t.brand,
                        )
                        Text(
                            syncServer.pairingUrl(),
                            style = MaterialTheme.typography.bodySmall.mono(),
                            color = t.textSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                if (copyTextToClipboard(syncServer.pairingCode)) onStatusMessage("Copied pairing code ${syncServer.pairingCode}")
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, t.hairline),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = t.textSecondary)
                            Spacer(Modifier.width(5.dp))
                            Text("Copy Code", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                        }
                        OutlinedButton(
                            onClick = {
                                if (copyTextToClipboard(syncServer.pairingUrl())) onStatusMessage("Copied LAN URL ${syncServer.pairingUrl()}")
                            },
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, t.hairline),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = t.textSecondary)
                            Spacer(Modifier.width(5.dp))
                            Text("Copy URL", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                        }
                    }

                    Spacer(Modifier.weight(1f))
                    HorizontalDivider(color = t.hairline)
                    Text(
                        "Storage Vault: $storagePath",
                        style = MaterialTheme.typography.labelSmall.mono(),
                        color = t.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            // Right: Paired Devices & Live Sync Timeline
            DesktopCard(modifier = Modifier.weight(1.35f).fillMaxHeight(), padding = 20.dp) {
                Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Paired Devices", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                        StatusPill(label = "${pairedDevices.size} connected", containerColor = t.elevatedBg, contentColor = t.textSecondary)
                    }

                    if (pairedDevices.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = t.subtleBg,
                            border = BorderStroke(1.dp, t.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Box(
                                    modifier = Modifier.size(36.dp).background(t.brandSoft, RoundedCornerShape(10.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = t.brand, modifier = Modifier.size(19.dp))
                                }
                                Text(
                                    "No phone paired yet. Open Print Easy on Android → Files / Sync → Pair Desktop and scan the QR code.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = t.textMuted,
                                )
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            pairedDevices.forEach { d ->
                                val modeEnum = runCatching { SyncConnectionMode.valueOf(d.connectionMode) }.getOrNull()
                                val isFreeLan = modeEnum == SyncConnectionMode.LAN_WIFI
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = t.subtleBg,
                                    border = BorderStroke(1.dp, t.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier.size(34.dp).background(t.brandSoft, RoundedCornerShape(9.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Rounded.Devices, contentDescription = null, tint = t.brand, modifier = Modifier.size(18.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(d.deviceName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                            Text(
                                                "${d.filesReceivedCount} files synced · ${formatRelativeDateTime(d.lastSeenAtMillis)}",
                                                style = MaterialTheme.typography.labelSmall.tabular(),
                                                color = t.textMuted,
                                            )
                                        }
                                        StatusPill(
                                            label = if (isFreeLan) "Wi-Fi Free" else "Mobile Data",
                                            containerColor = if (isFreeLan) t.successSoft else t.warningSoft,
                                            contentColor = if (isFreeLan) t.success else t.warning,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = t.hairline)
                    Text("Real-Time Transfer Activity", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)

                    if (events.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Rounded.Wifi,
                            title = "Waiting for sync events",
                            message = "File uploads, pairing confirmations, and order updates will stream live right here.",
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(events, key = { it.id }) { ev ->
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = t.subtleBg,
                                    border = BorderStroke(1.dp, t.hairline),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            formatCompactTime(ev.timestampMs),
                                            style = MaterialTheme.typography.labelSmall.mono().tabular().copy(fontWeight = FontWeight.Bold),
                                            color = t.brand,
                                        )
                                        Text(ev.message, style = MaterialTheme.typography.bodySmall, color = t.textPrimary, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
