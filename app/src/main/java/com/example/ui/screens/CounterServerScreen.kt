package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.OFFICIAL_PRINT_EASY_WEB_URL
import com.example.domain.QrCodeGenerator
import com.example.domain.QrPosterPrinter
import com.example.server.ConnectedClient
import com.example.server.ServerStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import com.example.viewmodel.ShopOwnerState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CounterServerScreen(
    state: ShopOwnerState,
    onToggleServer: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    val isOnline = state.server.status == ServerStatus.ONLINE
    val isStarting = state.server.status == ServerStatus.STARTING
    var showGuide by remember { mutableStateOf(false) }
    var devicesExpanded by remember { mutableStateOf(false) }

    val localLanUrl = state.serverUrl
    val permanentOnlineUrl = remember(state.shop?.onlineWebBaseUrl, state.shop?.shopCode, localLanUrl, isOnline) {
        val shop = state.shop
        when {
            shop != null && shop.shopCode.isNotBlank() -> shop.onlineShopUrl()
            isOnline && localLanUrl.startsWith("http") -> localLanUrl
            else -> OFFICIAL_PRINT_EASY_WEB_URL
        }
    }
    val smartQrPayload = remember(state.shop?.onlineWebBaseUrl, state.shop?.shopCode, localLanUrl, isOnline) {
        val shop = state.shop
        when {
            shop != null && shop.shopCode.isNotBlank() ->
                shop.smartQrUrl(if (isOnline && localLanUrl.startsWith("http")) localLanUrl else null)
            isOnline && localLanUrl.startsWith("http") -> localLanUrl
            else -> OFFICIAL_PRINT_EASY_WEB_URL
        }
    }
    val qrBitmap = remember(smartQrPayload) { QrCodeGenerator.generate(smartQrPayload, 512) }

    val now = System.currentTimeMillis()
    val clients = state.server.connectedClients
    val activeCount = remember(clients, now) { clients.count { it.isConnectedNow(now) } }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Minimal Counter QR & Start/Stop card
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // QR Code (Dual-Address Smart QR when server is online)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.size(220.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) {
                                if (qrBitmap != null) {
                                    Image(
                                        bitmap = qrBitmap.asImageBitmap(),
                                        contentDescription = "Customer QR code for $permanentOnlineUrl",
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }

                        // Permanent QR address + Copy Link + Uptime directly below scan instruction
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = cs.primaryContainer.copy(alpha = 0.65f),
                            ) {
                                Text(
                                    text = if (isOnline) "Smart QR · Online + Shop Wi-Fi" else "Permanent QR · Never changes",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                )
                            }
                            Text(
                                text = permanentOnlineUrl,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = cs.onSurface,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("server_address_text"),
                            )
                            OutlinedButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("PrintEasy Shop Link", permanentOnlineUrl))
                                    onMessage("Shop link copied!")
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp).testTag("copy_shop_link_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Link")
                            }
                            Text(
                                text = if (isOnline) {
                                    "Customers scan this QR or open the address on shop Wi-Fi."
                                } else {
                                    "Tap Start Server below so nearby devices can connect."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            // Uptime placed directly below the scan instruction line
                            Surface(
                                shape = CircleShape,
                                color = if (isOnline) sc.onlineContainer else cs.surfaceVariant,
                                modifier = Modifier.testTag("server_uptime_pill"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (isOnline) sc.online else cs.onSurfaceVariant),
                                    )
                                    Text(
                                        text = if (isOnline) "Uptime · ${state.uptimeText}" else "Uptime · Offline",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isOnline) sc.onOnlineContainer else cs.onSurfaceVariant,
                                    )
                                }
                            }
                            if (isOnline) {
                                Text(
                                    text = "Direct Wi-Fi: $localLanUrl",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("server_local_lan_url"),
                                )
                            }
                        }

                        // Save & Print permanent QR Code actions
                        state.shop?.let { shop ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        QrPosterPrinter.saveQrPosterToGallery(
                                            context = context,
                                            shop = shop,
                                            targetUrl = permanentOnlineUrl,
                                            isOfflineLan = false,
                                        ).fold(
                                            onSuccess = { msg -> onMessage(msg) },
                                            onFailure = { err -> onMessage(err.localizedMessage ?: "Could not save QR image.") },
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("download_qr_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save QR", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val ok = QrPosterPrinter.printPoster(context, shop, permanentOnlineUrl, isOfflineLan = false)
                                        onMessage(if (ok) "Opening print preview for QR poster…" else "Could not open print preview.")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("print_qr_button"),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                ) {
                                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Print QR", maxLines = 1)
                                }
                            }
                        }

                        // Primary Start / Stop Button moved BELOW Save QR & Print QR
                        Button(
                            onClick = onToggleServer,
                            enabled = !isStarting,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isOnline) cs.error else cs.primary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("toggle_server_button"),
                        ) {
                            Icon(
                                imageVector = if (isOnline) Icons.Rounded.Stop else Icons.Rounded.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (isOnline) "Stop Server" else "Start Server",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }

                        if (!state.server.lastError.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = state.server.lastError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onErrorContainer,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Expandable "How to connect other devices" guide
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showGuide = !showGuide }
                                .padding(16.dp)
                                .testTag("connect_guide_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.HelpOutline, contentDescription = null, tint = cs.primary)
                                Text(
                                    text = "How to connect other devices",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                            Icon(
                                if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle guide",
                                tint = cs.onSurfaceVariant,
                            )
                        }

                        AnimatedVisibility(visible = showGuide) {
                            Column(
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("1. Turn on Mobile Hotspot on this phone (or connect both devices to the same Wi-Fi).", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                Text("2. Tap Start Server above.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                Text("3. Ask customers to scan the QR code or type the address shown below it in their browser. No internet needed.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                Text("4. Open $localLanUrl/counter on your shop PC to download & print files straight to your printer.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Live Connected Devices (collapsed by default)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { devicesExpanded = !devicesExpanded }
                                .padding(16.dp)
                                .testTag("connected_devices_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.Devices, contentDescription = null, tint = cs.primary)
                                Column {
                                    Text(
                                        text = "Connected Devices",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = if (clients.isEmpty()) {
                                            "No devices yet"
                                        } else {
                                            "$activeCount connected · ${clients.size} total"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (activeCount > 0) sc.onlineContainer else cs.surfaceVariant,
                                ) {
                                    Text(
                                        text = activeCount.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                        color = if (activeCount > 0) sc.onOnlineContainer else cs.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                                Icon(
                                    if (devicesExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = "Expand devices",
                                    tint = cs.onSurfaceVariant,
                                )
                            }
                        }

                        AnimatedVisibility(visible = devicesExpanded) {
                            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                                if (clients.isEmpty()) {
                                    Text(
                                        text = "Devices that scan your QR code or open the address will appear here.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                } else {
                                    clients.forEachIndexed { idx, client ->
                                        ConnectedDeviceRow(client = client, nowMillis = now)
                                        if (idx < clients.lastIndex) {
                                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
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
}

@Composable
private fun ConnectedDeviceRow(
    client: ConnectedClient,
    nowMillis: Long,
) {
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    val active = client.isConnectedNow(nowMillis)
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val connectedAt = remember(client.firstSeenMillis) { timeFmt.format(Date(client.firstSeenMillis)) }
    val durationText = formatDuration(
        ((if (active) nowMillis else client.lastSeenMillis) - client.firstSeenMillis).coerceAtLeast(0L),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = client.deviceName,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = cs.onSurface,
            )
            Text(
                text = "Joined $connectedAt · $durationText",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
            )
        }
        Surface(
            shape = CircleShape,
            color = if (active) sc.onlineContainer else cs.surfaceVariant,
        ) {
            Text(
                text = if (active) "Connected" else "Left",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) sc.onOnlineContainer else cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
    }
}

private fun formatDuration(millis: Long): String {
    val totalSec = millis / 1000L
    val mins = totalSec / 60L
    val hours = mins / 60L
    return when {
        hours > 0 -> "${hours}h ${mins % 60}m"
        mins > 0 -> "${mins}m"
        else -> "Just now"
    }
}
