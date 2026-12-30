package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.OrderEntity
import com.example.sync.DesktopPairingManager
import com.example.sync.NetworkKind
import com.example.sync.PairedDesktopInfo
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

/**
 * Dialog for pairing Android with Print Easy Desktop (Windows), warning when on Mobile Data,
 * and selectively choosing which documents to sync by date range (defaults to ALL) + checkboxes.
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

    var paired by remember { mutableStateOf(DesktopPairingManager.loadPairedDesktop(context)) }
    val networkKind = remember { DesktopPairingManager.detectNetworkKind(context) }

    var urlInput by remember { mutableStateOf(paired?.baseUrl ?: "192.168.1.") }
    var codeInput by remember { mutableStateOf(paired?.pairingCode.orEmpty()) }
    var pairingBusy by remember { mutableStateOf(false) }

    // Selective sync state (defaults to ALL local files!)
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

    var syncing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var progressText by remember { mutableStateOf("") }

    fun startSyncNow(target: PairedDesktopInfo) {
        val toSend = matchingByDate.filter { it.id in selectedIds }
        if (toSend.isEmpty()) {
            onMessage("Select at least one document to sync.")
            return
        }
        syncing = true
        scope.launch {
            var okCount = 0
            toSend.forEachIndexed { idx, ord ->
                progress = idx.toFloat() / toSend.size.toFloat()
                progressText = "Sending ${idx + 1}/${toSend.size}: ${ord.fileName}"
                val res = DesktopPairingManager.uploadOrderFileToDesktop(
                    context = context,
                    desktop = target,
                    order = ord,
                    deleteLocalAfterSync = deleteLocalAfterSync,
                )
                if (res.ok) okCount += 1
            }
            progress = 1f
            syncing = false
            onSyncedUpdated()
            onMessage("Synced $okCount of ${toSend.size} document(s) to ${target.hostName}.")
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = { if (!syncing && !pairingBusy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Computer, contentDescription = null, tint = cs.primary)
                Text("Phone ↔ Desktop Sync", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Network status + cellular warning
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (networkKind.isMeteredCellular) cs.errorContainer else cs.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (networkKind.isMeteredCellular) Icons.Rounded.Warning else Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = if (networkKind.isMeteredCellular) cs.error else cs.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (networkKind.isMeteredCellular) {
                                "On Mobile Data — sending large files may use your data bundle. Connect both devices to the same Wi-Fi or turn on your hotspot for fast, free transfers."
                            } else {
                                networkKind.label
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }

                if (paired == null) {
                    Text(
                        "Open Print Easy Desktop → Sync tab on your laptop and enter its address and 6-digit code (or paste the QR text).",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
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
                                        paired = info
                                        onMessage("Paired with ${info.hostName}!")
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
                        Text(if (pairingBusy) "Connecting…" else "Pair with Desktop")
                    }
                } else {
                    Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Paired: ${paired!!.hostName}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                Text(paired!!.baseUrl, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                DesktopPairingManager.unpair(context)
                                paired = null
                            }) { Text("Unpair") }
                        }
                    }

                    HorizontalDivider()
                    Text("Choose Documents to Send to Desktop", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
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
                        Text("No phone-stored documents match this date filter.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            matchingByDate.forEach { ord ->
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
                                            "#${ord.pickupCode} · ${ord.customerName} · ${SimpleDateFormat("MMM d", Locale.US).format(Date(ord.createdAtMillis))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Keep on Desktop only", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            Text("Remove phone copy after Desktop confirms receipt", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        Switch(checked = deleteLocalAfterSync, onCheckedChange = { deleteLocalAfterSync = it })
                    }

                    if (syncing) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text(progressText, style = MaterialTheme.typography.labelSmall, color = cs.primary)
                    }
                }
            }
        },
        confirmButton = {
            if (paired != null) {
                Button(
                    onClick = {
                        if (networkKind == NetworkKind.CELLULAR) {
                            showDataWarningConfirm = true
                        } else {
                            startSyncNow(paired!!)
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

    if (showDataWarningConfirm && paired != null) {
        AlertDialog(
            onDismissRequest = { showDataWarningConfirm = false },
            title = { Text("You're on Mobile Data") },
            text = {
                Text("Sending ${selectedIds.size} document(s) over mobile data may use your bundle. For fast, free transfers, connect both devices to the same Wi-Fi or turn on your phone's hotspot.")
            },
            confirmButton = {
                Button(onClick = {
                    showDataWarningConfirm = false
                    startSyncNow(paired!!)
                }) { Text("Send Anyway") }
            },
            dismissButton = {
                TextButton(onClick = { showDataWarningConfirm = false }) { Text("Connect Wi-Fi First") }
            },
        )
    }
}
