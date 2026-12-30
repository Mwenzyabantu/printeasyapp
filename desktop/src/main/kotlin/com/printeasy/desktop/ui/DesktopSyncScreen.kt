package com.printeasy.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.PairedDeviceRecord
import com.printeasy.desktop.data.SyncConnectionMode
import com.printeasy.desktop.sync.DesktopSyncServer
import com.printeasy.desktop.sync.QrPosterHelper
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DesktopSyncScreen(
    syncServer: DesktopSyncServer,
    pairedDevices: List<PairedDeviceRecord>,
    storagePath: String,
) {
    val cs = MaterialTheme.colorScheme
    val isRunning by syncServer.running.collectAsState()
    val events by syncServer.events.collectAsState()
    val qrBitmap = remember(syncServer.pairingQrPayload()) {
        runCatching { QrPosterHelper.generateQrBitmap(syncServer.pairingQrPayload(), 220) }.getOrNull()
    }

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(1.0f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Pair Your Android Phone", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Text(
                    "Connect phone & laptop to the same Wi-Fi or turn on phone hotspot for fast, free document transfers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
                if (qrBitmap != null) {
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.padding(4.dp)) {
                        Image(bitmap = qrBitmap, contentDescription = "Pairing QR", modifier = Modifier.size(210.dp).padding(10.dp))
                    }
                }
                Text("6-Digit Pairing Code", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Text(syncServer.pairingCode, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = cs.primary)
                Text(syncServer.pairingUrl(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isRunning) {
                        OutlinedButton(onClick = { syncServer.stop() }) {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Stop Listener")
                        }
                    } else {
                        Button(onClick = { syncServer.start() }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Start Listener")
                        }
                    }
                }
                HorizontalDivider()
                Text("Desktop storage folder:\n$storagePath", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }

        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(1.3f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Paired Devices (${pairedDevices.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                if (pairedDevices.isEmpty()) {
                    Text("No phone paired yet. Open Print Easy on Android → File Manager / Sync → Pair Desktop.", color = cs.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                } else {
                    pairedDevices.forEach { d ->
                        Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Devices, contentDescription = null, tint = cs.primary)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.deviceName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                    val modeLabel = runCatching { SyncConnectionMode.valueOf(d.connectionMode).label }.getOrDefault(d.connectionMode)
                                    Text(modeLabel, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = cs.secondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                HorizontalDivider()
                Text("Real-Time Sync Activity", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(events, key = { it.id }) { ev ->
                        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ev.timestampMs))
                        Surface(shape = RoundedCornerShape(10.dp), color = cs.surfaceVariant.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(timeStr, style = MaterialTheme.typography.labelSmall, color = cs.primary)
                                Text(ev.message, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
