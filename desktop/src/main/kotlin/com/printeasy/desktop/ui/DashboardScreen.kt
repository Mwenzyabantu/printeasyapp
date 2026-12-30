package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.copilot.CopilotSessionState
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.data.DesktopFileRecord
import com.printeasy.desktop.data.DesktopOrderRecord
import com.printeasy.desktop.data.PairedDeviceRecord
import com.printeasy.desktop.print.DetectedPrinter
import java.io.File
import java.util.Calendar
import java.util.Locale

/**
 * Executive Dashboard Overview — flagship landing workspace inspired by
 * Stripe Dashboard, Linear, and Arc. Gives instant visibility into revenue,
 * live order queue, documents stored, printer readiness, and quick actions.
 */
@Composable
fun DashboardScreen(
    currentRole: DesktopRole,
    orders: List<DesktopOrderRecord>,
    files: List<DesktopFileRecord>,
    pairedDevices: List<PairedDeviceRecord>,
    printers: List<DetectedPrinter>,
    sessions: List<CopilotSessionState>,
    isServerRunning: Boolean,
    lanUrl: String,
    storageDir: File,
    onNavigate: (DesktopTab) -> Unit,
    onOpenInStudio: (String) -> Unit,
    onNewCopilotAgent: () -> Unit,
    onOpenStorageFolder: () -> Unit,
) {
    val t = PrintEasyTheme.tokens

    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 0..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val activeOrders = remember(orders) {
        orders.filter { it.status.lowercase(Locale.ROOT) !in setOf("completed", "cancelled") }
    }
    val completedRevenue = remember(orders) {
        orders.filter { it.status.lowercase(Locale.ROOT) != "cancelled" }.sumOf { it.totalZmw }
    }
    val syncedFilesCount = remember(files) { files.count { it.isSynced } }
    val pendingCount = remember(orders) {
        orders.count { it.status.lowercase(Locale.ROOT) in setOf("requested", "pending") }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Executive Greeting Header
        PageHeader(
            title = "$greeting, ${currentRole.label}",
            subtitle = "Here is what is happening across your counter, documents, and paired devices.",
            badge = {
                StatusPill(
                    label = if (isServerRunning) "LAN Live" else "LAN Offline",
                    containerColor = if (isServerRunning) t.successSoft else t.warningSoft,
                    contentColor = if (isServerRunning) t.success else t.warning,
                    dotColor = if (isServerRunning) t.success else t.warning,
                )
            },
            actions = {
                OutlinedButton(
                    onClick = onNewCopilotAgent,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = t.purple)
                    Spacer(Modifier.width(6.dp))
                    Text("New Agent", color = t.textPrimary)
                }
                Button(
                    onClick = { onNavigate(DesktopTab.STUDIO) },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open Studio")
                }
            },
        )

        // 4 KPI Metric Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            KpiMetricCard(
                title = "Order Volume",
                value = "K${"%.2f".format(completedRevenue)}",
                caption = "${orders.size} total order${if (orders.size == 1) "" else "s"} tracked",
                icon = Icons.Rounded.Payments,
                tint = t.success,
                softBg = t.successSoft,
                onClick = { onNavigate(DesktopTab.QUEUE) },
                modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
                title = "Active Queue",
                value = activeOrders.size.toString(),
                caption = if (pendingCount > 0) "$pendingCount awaiting review" else "All caught up",
                icon = Icons.AutoMirrored.Rounded.ListAlt,
                tint = t.brand,
                softBg = t.brandSoft,
                onClick = { onNavigate(DesktopTab.QUEUE) },
                modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
                title = "Documents Vault",
                value = files.size.toString(),
                caption = "$syncedFilesCount synced from phone",
                icon = Icons.Rounded.Description,
                tint = t.purple,
                softBg = t.purpleSoft,
                onClick = { onNavigate(DesktopTab.FILES) },
                modifier = Modifier.weight(1f),
            )
            KpiMetricCard(
                title = "Printers & Sync",
                value = "${printers.size} / ${pairedDevices.size}",
                caption = if (printers.isEmpty()) "Connect printer in Printers" else "${printers.size} ready · ${pairedDevices.size} paired",
                icon = Icons.Rounded.Print,
                tint = t.teal,
                softBg = t.tealSoft,
                onClick = { onNavigate(DesktopTab.PRINTERS) },
                modifier = Modifier.weight(1f),
            )
        }

        // Asymmetric Bento Workspace Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            // Left Column (1.45f): Recent Orders + Recent Documents
            Column(
                modifier = Modifier.weight(1.45f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DesktopCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Recent Print Orders", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                            Text("Synced in real time from your Android counter app", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        }
                        TextButton(onClick = { onNavigate(DesktopTab.QUEUE) }) {
                            Text("View all", color = t.brand)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = t.brand, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (orders.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Rounded.ListAlt,
                            title = "No orders synced yet",
                            message = "Pair your Android phone in the Sync tab to receive live counter orders right here.",
                            action = {
                                OutlinedButton(onClick = { onNavigate(DesktopTab.SYNC) }, shape = RoundedCornerShape(9.dp)) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pair Phone Now")
                                }
                            },
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            orders.take(5).forEach { ord ->
                                val (statusLabel, statusBg, statusFg) = orderStatusStyle(ord.status)
                                HoverableRowSurface(
                                    onClick = {
                                        if (ord.filePath.isNotBlank()) onOpenInStudio(ord.filePath)
                                        else onNavigate(DesktopTab.QUEUE)
                                    },
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = t.elevatedBg,
                                        border = BorderStroke(1.dp, t.hairline),
                                    ) {
                                        Text(
                                            "#${ord.pickupCode}",
                                            style = MaterialTheme.typography.labelSmall.mono().copy(fontWeight = FontWeight.Bold),
                                            color = t.textPrimary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            ord.fileName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = t.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${ord.customerName} · ${ord.bwPages} B&W, ${ord.colorPages} Color × ${ord.copies}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = t.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    StatusPill(label = statusLabel, containerColor = statusBg, contentColor = statusFg)
                                    Text(
                                        "K${"%.2f".format(ord.totalZmw)}",
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        color = t.textPrimary,
                                    )
                                }
                            }
                        }
                    }
                }

                // Recent Documents Shelf
                DesktopCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Recent Documents", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                            Text("Stored in ${storageDir.name} for instant preview & printing", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        }
                        TextButton(onClick = { onNavigate(DesktopTab.FILES) }) {
                            Text("Open Vault", color = t.brand)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = t.brand, modifier = Modifier.size(14.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (files.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Rounded.Description,
                            title = "Vault is empty",
                            message = "Open a PDF in Document Studio or sync files from your phone to see them here.",
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            files.take(4).forEach { rec ->
                                HoverableRowSurface(onClick = { onOpenInStudio(rec.storedPath) }) {
                                    Box(
                                        modifier = Modifier.size(32.dp).background(t.brandSoft, RoundedCornerShape(8.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = t.brand, modifier = Modifier.size(16.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            rec.fileName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = t.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            "${rec.senderName.ifBlank { "Local" }} · ${rec.totalPages}p · ${formatRelativeDateTime(rec.receivedAtMillis)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = t.textMuted,
                                            maxLines = 1,
                                        )
                                    }
                                    if (rec.isSynced) {
                                        StatusPill(label = "Synced", containerColor = t.tealSoft, contentColor = t.teal)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right Column (1.0f): Quick Actions + Hardware & Sync Readiness + Active Copilot
            Column(
                modifier = Modifier.weight(1.0f),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DesktopCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Quick Actions", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                    Text("One-click launch into core counter workflows", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        QuickActionTile(
                            title = "Document Studio",
                            subtitle = "Preview & print PDFs",
                            icon = Icons.Rounded.Print,
                            tint = t.brand,
                            softBg = t.brandSoft,
                            onClick = { onNavigate(DesktopTab.STUDIO) },
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionTile(
                            title = "Pair Phone",
                            subtitle = "QR Wi-Fi transfer",
                            icon = Icons.Rounded.PhoneAndroid,
                            tint = t.teal,
                            softBg = t.tealSoft,
                            onClick = { onNavigate(DesktopTab.SYNC) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        QuickActionTile(
                            title = "Launch Copilot",
                            subtitle = "${sessions.size} agent${if (sessions.size == 1) "" else "s"} ready",
                            icon = Icons.Rounded.AutoAwesome,
                            tint = t.purple,
                            softBg = t.purpleSoft,
                            onClick = onNewCopilotAgent,
                            modifier = Modifier.weight(1f),
                        )
                        QuickActionTile(
                            title = "Storage Folder",
                            subtitle = storageDir.name,
                            icon = Icons.Rounded.FolderOpen,
                            tint = t.warning,
                            softBg = t.warningSoft,
                            onClick = onOpenStorageFolder,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // System & Printer Readiness Card
                DesktopCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Station Readiness", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                    Spacer(Modifier.height(12.dp))
                    ReadinessRow(
                        label = "LAN Sync Listener",
                        value = if (isServerRunning) lanUrl.removePrefix("http://") else "Stopped",
                        ok = isServerRunning,
                        icon = Icons.Rounded.Wifi,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = t.hairline)
                    ReadinessRow(
                        label = "Windows Printers",
                        value = if (printers.isEmpty()) "None detected" else "${printers.size} online",
                        ok = printers.isNotEmpty(),
                        icon = Icons.Rounded.Print,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = t.hairline)
                    ReadinessRow(
                        label = "Paired Phones",
                        value = if (pairedDevices.isEmpty()) "Not paired yet" else "${pairedDevices.size} connected",
                        ok = pairedDevices.isNotEmpty(),
                        icon = Icons.Rounded.PhoneAndroid,
                    )
                }

                // Copilot Active Snapshot
                DesktopCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Active Role & Copilot", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                        StatusPill(label = currentRole.label, containerColor = t.brandSoft, contentColor = t.brand)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${sessions.size} Copilot session${if (sessions.size == 1) "" else "s"} running. Use Ctrl+K anytime to jump between orders, files, themes, or launch a new agent.",
                        style = MaterialTheme.typography.bodySmall,
                        color = t.textMuted,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { onNavigate(DesktopTab.COPILOT) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open Copilot Workspace", color = t.textPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadinessRow(
    label: String,
    value: String,
    ok: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    val t = PrintEasyTheme.tokens
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (ok) t.success else t.textMuted, modifier = Modifier.size(16.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = t.textSecondary, modifier = Modifier.weight(1f))
        Box(Modifier.size(6.dp).background(if (ok) t.success else Color(0xFFF59E0B), CircleShape))
        Text(
            value,
            style = MaterialTheme.typography.labelSmall.mono().tabular().copy(fontWeight = FontWeight.SemiBold),
            color = if (ok) t.textPrimary else t.textMuted,
            maxLines = 1,
        )
    }
}
