package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.OrderEntity
import com.example.sync.AutoConnectManager
import com.example.sync.AutoConnectTransport
import com.example.sync.DesktopPairingManager
import com.example.sync.NetworkKind
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class SyncDatePreset(val label: String) {
    ALL("All"),
    TODAY("Today"),
    LAST_3_DAYS("Last 3 Days"),
    LAST_7_DAYS("Last 7 Days"),
    SPECIFIC_DAY("Pick Date"),
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        String.format(Locale.US, "%d KB", (bytes / 1024L).coerceAtLeast(1L))
    }
}

/**
 * Clean, zero-code Phone <-> Desktop sync dialog.
 * - Automatically connects when the same account is signed in on both devices (no code or QR needed).
 * - On the same Wi-Fi/hotspot: all file sizes sync fast & free over LAN.
 * - Over the Internet (different Wi-Fi or mobile data): small files (<= 2 MB) auto-sync;
 *   large files (> 2 MB) stay flagged for manual sync to protect data bundles.
 * - Manual IP + 6-digit pairing is kept collapsed by default for linking a different account.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopPairingDialog(
    orders: List<OrderEntity>,
    onSyncedUpdated: () -> Unit,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    val autoState by AutoConnectManager.state.collectAsStateWithLifecycle()
    val networkKind = remember { DesktopPairingManager.detectNetworkKind(context) }

    val paired = autoState.pairedDesktop ?: DesktopPairingManager.loadPairedDesktop(context)
    val isConnected = autoState.transport != AutoConnectTransport.WAITING || paired != null
    val isLanFast = autoState.transport == AutoConnectTransport.LAN_FAST && !networkKind.isMeteredCellular

    var showManualPairing by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf(paired?.baseUrl ?: "192.168.1.") }
    var codeInput by remember { mutableStateOf("") }
    var pairingBusy by remember { mutableStateOf(false) }

    // Selective sync state (defaults to ALL local files)
    val localFileOrders = remember(orders) {
        orders.filter { o -> o.filePath?.let { File(it).exists() } == true }
            .sortedByDescending { it.createdAtMillis }
    }
    var datePreset by remember { mutableStateOf(SyncDatePreset.ALL) }
    var specificDayStartMillis by remember { mutableStateOf<Long?>(null) }
    var deleteLocalAfterSync by remember { mutableStateOf(false) }
    var showDataWarningConfirm by remember { mutableStateOf(false) }

    val matchingByDate = remember(localFileOrders, datePreset, specificDayStartMillis) {
        val nowCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = nowCal.timeInMillis
        val dayMs = 86_400_000L
        localFileOrders.filter { o ->
            when (datePreset) {
                SyncDatePreset.ALL -> true
                SyncDatePreset.TODAY -> o.createdAtMillis >= todayStart
                SyncDatePreset.LAST_3_DAYS -> o.createdAtMillis >= todayStart - (2 * dayMs)
                SyncDatePreset.LAST_7_DAYS -> o.createdAtMillis >= todayStart - (6 * dayMs)
                SyncDatePreset.SPECIFIC_DAY -> {
                    val s = specificDayStartMillis ?: return@filter true
                    o.createdAtMillis in s until (s + dayMs)
                }
            }
        }
    }

    var selectedIds by remember { mutableStateOf(localFileOrders.map { it.id }.toSet()) }
    LaunchedEffect(matchingByDate) {
        selectedIds = matchingByDate.map { it.id }.toSet()
    }

    val selectedOrders = matchingByDate.filter { it.id in selectedIds }
    val selectedHasLargeFile = selectedOrders.any { ord ->
        val size = ord.filePath?.let { File(it).length() } ?: 0L
        AutoConnectManager.isLargeForInternet(size)
    }

    var syncing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressText by remember { mutableStateOf("") }

    fun startSyncNow(forceManualLarge: Boolean) {
        if (selectedOrders.isEmpty()) {
            onMessage("Select at least one document to sync.")
            return
        }
        syncing = true
        scope.launch {
            var okCount = 0
            var skippedLarge = 0
            selectedOrders.forEachIndexed { idx, ord ->
                progress = idx.toFloat() / selectedOrders.size.toFloat()
                progressText = "Syncing ${idx + 1}/${selectedOrders.size}: ${ord.fileName}"
                val res = AutoConnectManager.syncFileSmart(
                    context = context,
                    order = ord,
                    forceManual = forceManualLarge,
                    deleteLocalAfterSync = deleteLocalAfterSync,
                )
                if (res.ok) {
                    okCount += 1
                } else if (res.message.contains("Large file", ignoreCase = true)) {
                    skippedLarge += 1
                }
            }
            progress = 1f
            syncing = false
            onSyncedUpdated()
            val summary = buildString {
                append("Synced $okCount of ${selectedOrders.size} document(s)")
                if (skippedLarge > 0) append(" ($skippedLarge large file(s) paused for manual sync)")
                append(".")
            }
            onMessage(summary)
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!syncing && !pairingBusy) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Computer, contentDescription = null, tint = cs.primary)
                Text(
                    "Phone ↔ Desktop Sync",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { AutoConnectManager.triggerManualRefresh(context) },
                    modifier = Modifier.testTag("desktop_sync_refresh_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh connection")
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Auto-connect status banner
                val bannerColor = when {
                    isLanFast -> cs.primaryContainer.copy(alpha = 0.75f)
                    autoState.transport == AutoConnectTransport.INTERNET_RELAY -> cs.secondaryContainer.copy(alpha = 0.8f)
                    networkKind.isMeteredCellular -> cs.errorContainer
                    else -> cs.surfaceVariant
                }
                val bannerIcon = when {
                    isLanFast -> Icons.Rounded.Wifi
                    autoState.transport == AutoConnectTransport.INTERNET_RELAY -> Icons.Rounded.CloudDone
                    networkKind.isMeteredCellular -> Icons.Rounded.Warning
                    else -> Icons.Rounded.Wifi
                }
                val bannerTitle = when {
                    isLanFast -> "Connected on Wi-Fi${paired?.hostName?.let { " · $it" }.orEmpty()}"
                    autoState.transport == AutoConnectTransport.INTERNET_RELAY ->
                        "Connected via Internet${autoState.cloudPeers.firstOrNull()?.deviceName?.let { " · $it" }.orEmpty()}"
                    else -> "Auto-connect ready"
                }
                val bannerSubtitle = when {
                    isLanFast -> "Same network detected — all file sizes sync fast and free."
                    autoState.transport == AutoConnectTransport.INTERNET_RELAY ->
                        "Small files (≤ 2 MB) sync automatically. Large files wait for your tap."
                    networkKind.isMeteredCellular ->
                        "On mobile data. Sign in on your PC to connect automatically; large files stay manual."
                    else -> "Sign in with the same account on Print Easy Desktop — connects automatically."
                }

                Surface(shape = RoundedCornerShape(12.dp), color = bannerColor, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            bannerIcon,
                            contentDescription = null,
                            tint = if (networkKind.isMeteredCellular && !isLanFast) cs.error else cs.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(bannerTitle, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            Text(bannerSubtitle, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    }
                }

                // If connected to a desktop, show quick disconnect option without clutter
                if (paired != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            if (paired.pairingCode == "AUTO") "Auto-linked via your account" else "Linked: ${paired.hostName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                        TextButton(onClick = {
                            DesktopPairingManager.unpair(context)
                            AutoConnectManager.refreshPairedFromPrefs(context)
                        }) {
                            Text("Unlink")
                        }
                    }
                }

                // Pending large files discovered over Internet relay (> 2 MB)
                if (autoState.pendingLargeFiles.isNotEmpty() && !isLanFast) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.tertiaryContainer.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "${autoState.pendingLargeFiles.size} large cloud file(s) waiting (> 2 MB)",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            autoState.pendingLargeFiles.take(3).forEach { f ->
                                Text(
                                    "• ${f.name} (${formatFileSize(f.sizeBytes)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                if (isConnected) {
                    HorizontalDivider()
                    Text("Documents to Sync", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SyncDatePreset.entries.forEach { preset ->
                            FilterChip(
                                selected = datePreset == preset,
                                onClick = {
                                    if (preset == SyncDatePreset.SPECIFIC_DAY) {
                                        val cal = Calendar.getInstance()
                                        DatePickerDialog(
                                            context,
                                            { _, year, month, day ->
                                                val chosen = Calendar.getInstance().apply {
                                                    set(year, month, day, 0, 0, 0)
                                                    set(Calendar.MILLISECOND, 0)
                                                }
                                                specificDayStartMillis = chosen.timeInMillis
                                                datePreset = SyncDatePreset.SPECIFIC_DAY
                                            },
                                            cal.get(Calendar.YEAR),
                                            cal.get(Calendar.MONTH),
                                            cal.get(Calendar.DAY_OF_MONTH),
                                        ).show()
                                    } else {
                                        datePreset = preset
                                    }
                                },
                                leadingIcon = if (preset == SyncDatePreset.SPECIFIC_DAY) {
                                    { Icon(Icons.Rounded.CalendarToday, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                } else null,
                                label = {
                                    Text(
                                        if (preset == SyncDatePreset.SPECIFIC_DAY && specificDayStartMillis != null) {
                                            SimpleDateFormat("MMM d", Locale.US).format(Date(specificDayStartMillis!!))
                                        } else preset.label,
                                    )
                                },
                            )
                        }
                    }

                    if (matchingByDate.isEmpty()) {
                        Text("No phone-stored documents match this filter.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            matchingByDate.forEach { ord ->
                                val sizeBytes = ord.filePath?.let { File(it).length() } ?: 0L
                                val isLarge = AutoConnectManager.isLargeForInternet(sizeBytes)
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                    Checkbox(
                                        checked = ord.id in selectedIds,
                                        onCheckedChange = { checked ->
                                            selectedIds = if (checked) selectedIds + ord.id else selectedIds - ord.id
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ord.fileName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            buildString {
                                                append("#${ord.pickupCode} · ${formatFileSize(sizeBytes)}")
                                                if (!isLanFast && isLarge) append(" · Manual over Internet")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (!isLanFast && isLarge) cs.error else cs.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Keep on Desktop only", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text("Remove phone copy after sync succeeds", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        Switch(checked = deleteLocalAfterSync, onCheckedChange = { deleteLocalAfterSync = it })
                    }

                    if (syncing) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(progressText, style = MaterialTheme.typography.labelSmall, color = cs.primary)
                    }
                }

                // Collapsed manual pairing fallback (different account or blocked broadcast)
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clickable { showManualPairing = !showManualPairing }
                        .testTag("desktop_manual_pair_toggle"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Connect manually (different account)",
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant,
                    )
                    Icon(
                        if (showManualPairing) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showManualPairing) "Hide manual pairing" else "Show manual pairing",
                        tint = cs.onSurfaceVariant,
                    )
                }

                AnimatedVisibility(visible = showManualPairing) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = urlInput,
                            onValueChange = { urlInput = it },
                            label = { Text("Desktop Address or QR Text") },
                            placeholder = { Text("192.168.1.25:8090") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("desktop_pair_url_input"),
                        )
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it.filter(Char::isDigit).take(6) },
                            label = { Text("6-Digit Pairing Code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("desktop_pair_code_input"),
                        )
                        Button(
                            onClick = {
                                pairingBusy = true
                                scope.launch {
                                    DesktopPairingManager.pairWithDesktop(context, urlInput, codeInput)
                                        .onSuccess { info ->
                                            AutoConnectManager.refreshPairedFromPrefs(context)
                                            onMessage("Paired with ${info.hostName}!")
                                            showManualPairing = false
                                        }
                                        .onFailure { err ->
                                            onMessage(err.message ?: "Pairing failed.")
                                        }
                                    pairingBusy = false
                                }
                            },
                            enabled = !pairingBusy,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("desktop_pair_confirm_button"),
                        ) {
                            Text(if (pairingBusy) "Connecting…" else "Pair Manually")
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isConnected) {
                Button(
                    onClick = {
                        if (!isLanFast && (networkKind == NetworkKind.CELLULAR || selectedHasLargeFile)) {
                            showDataWarningConfirm = true
                        } else {
                            startSyncNow(forceManualLarge = true)
                        }
                    },
                    enabled = !syncing && selectedIds.isNotEmpty(),
                    modifier = Modifier.height(48.dp).testTag("desktop_sync_send_button"),
                ) {
                    Text(if (syncing) "Syncing…" else "Sync ${selectedIds.size} File(s)")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !syncing, modifier = Modifier.height(48.dp)) { Text("Close") }
        },
    )

    if (showDataWarningConfirm) {
        AlertDialog(
            onDismissRequest = { showDataWarningConfirm = false },
            title = { Text("Confirm Internet Sync") },
            text = {
                Text(
                    if (selectedHasLargeFile) {
                        "One or more selected files are over 2 MB. Sending them over the Internet may use your data bundle. Connect both devices to the same Wi-Fi for fast, free syncing, or send manually now."
                    } else {
                        "You are on mobile data. Send these ${selectedIds.size} small document(s) via the Internet now?"
                    },
                )
            },
            confirmButton = {
                Button(onClick = {
                    showDataWarningConfirm = false
                    startSyncNow(forceManualLarge = true)
                }) { Text("Sync Now") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDataWarningConfirm = false
                    startSyncNow(forceManualLarge = false)
                }) { Text("Small Files Only") }
            },
        )
    }
}
