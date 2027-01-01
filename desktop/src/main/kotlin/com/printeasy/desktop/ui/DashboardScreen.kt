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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.DesktopFileRecord
import com.printeasy.desktop.data.DesktopOrderRecord
import com.printeasy.desktop.data.PairedDeviceRecord
import com.printeasy.desktop.print.DetectedPrinter
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale

/**
 * Calm, ChatGPT-minimalist Shop Owner Home.
 * Shows only what matters at a glance: 3 clean stats, 2 primary buttons, and recent activity.
 * All secondary tools stay cleanly tucked in the sidebar & Settings.
 */
@Composable
fun DashboardScreen(
    displayName: String,
    orders: List<DesktopOrderRecord>,
    files: List<DesktopFileRecord>,
    pairedDevices: List<PairedDeviceRecord>,
    printers: List<DetectedPrinter>,
    defaultPrinterLabel: String,
    onNavigate: (DesktopTab) -> Unit,
    onOpenInStudio: (String) -> Unit,
) {
    val t = PrintEasyTheme.tokens

    val activeOrdersCount = remember(orders) {
        orders.count { it.status.lowercase(Locale.ROOT) !in setOf("completed", "cancelled") }
    }
    val totalRevenue = remember(orders) {
        orders.filter { it.status.lowercase(Locale.ROOT) != "cancelled" }.sumOf { it.totalZmw }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Minimal greeting + 2 clear primary actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "Hi, ${displayName.substringBefore(' ')}",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = t.textPrimary,
                )
                Text(
                    if (printers.isEmpty()) "No printer connected" else "Default printer: $defaultPrinterLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = t.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onNavigate(DesktopTab.SYNC) },
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp), tint = t.textSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text(if (pairedDevices.isEmpty()) "Sync Phone" else "${pairedDevices.size} Paired", color = t.textPrimary)
                }
                Button(
                    onClick = {
                        val picker = FileDialog(null as Frame?, "Open Document", FileDialog.LOAD)
                        picker.isVisible = true
                        if (picker.directory != null && picker.file != null) {
                            onOpenInStudio(File(picker.directory, picker.file).absolutePath)
                        }
                    },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Print Document")
                }
            }
        }

        // 3 quiet stat tiles
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QuietStatCard("Active orders", activeOrdersCount.toString(), Modifier.weight(1f)) { onNavigate(DesktopTab.QUEUE) }
            QuietStatCard("Revenue", "K${"%.2f".format(totalRevenue)}", Modifier.weight(1f)) { onNavigate(DesktopTab.QUEUE) }
            QuietStatCard("Saved files", files.size.toString(), Modifier.weight(1f)) { onNavigate(DesktopTab.FILES) }
        }

        // Recent Orders (minimal clean list)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Recent orders", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                if (orders.isNotEmpty()) {
                    Row(
                        modifier = Modifier.clickable { onNavigate(DesktopTab.QUEUE) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("All orders", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = t.brand)
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = t.brand, modifier = Modifier.size(13.dp))
                    }
                }
            }

            if (orders.isEmpty()) {
                DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 28.dp) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Rounded.ListAlt,
                        title = "No orders yet",
                        message = "Orders sent from your phone will show up here automatically.",
                        action = {
                            OutlinedButton(onClick = { onNavigate(DesktopTab.SYNC) }, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, t.hairline)) {
                                Text("Connect phone", color = t.textPrimary)
                            }
                        },
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    orders.take(5).forEach { ord ->
                        val (label, bg, fg) = orderStatusStyle(ord.status)
                        HoverableRowSurface(
                            onClick = {
                                if (ord.filePath.isNotBlank()) onOpenInStudio(ord.filePath) else onNavigate(DesktopTab.QUEUE)
                            },
                        ) {
                            Text(
                                "#${ord.pickupCode}",
                                style = MaterialTheme.typography.labelSmall.mono().copy(fontWeight = FontWeight.Bold),
                                color = t.textMuted,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ord.fileName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(ord.customerName, style = MaterialTheme.typography.labelSmall, color = t.textMuted, maxLines = 1)
                            }
                            StatusPill(label = label, containerColor = bg, contentColor = fg)
                            Text("K${"%.2f".format(ord.totalZmw)}", style = MaterialTheme.typography.labelMedium.tabular(), color = t.textPrimary)
                        }
                    }
                }
            }
        }

        // Only show recent files when the vault actually has files
        if (files.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Recent files", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                    Row(
                        modifier = Modifier.clickable { onNavigate(DesktopTab.FILES) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Open files", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = t.brand)
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = t.brand, modifier = Modifier.size(13.dp))
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    files.take(4).forEach { rec ->
                        HoverableRowSurface(onClick = { onOpenInStudio(rec.storedPath) }) {
                            Box(
                                modifier = Modifier.size(28.dp).background(t.brandSoft, RoundedCornerShape(7.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = t.brand, modifier = Modifier.size(15.dp))
                            }
                            Text(rec.fileName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = t.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${rec.totalPages}p", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuietStatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = t.cardBg,
        border = BorderStroke(1.dp, t.hairline),
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
            Text(value, style = MaterialTheme.typography.headlineMedium.tabular().copy(fontWeight = FontWeight.Bold), color = t.textPrimary)
        }
    }
}
