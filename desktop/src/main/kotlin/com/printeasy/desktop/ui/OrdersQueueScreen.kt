package com.printeasy.desktop.ui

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
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.DesktopOrderRecord
import java.util.Locale

private enum class OrderFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    PRINTING("Printing"),
    READY("Ready"),
    COMPLETED("Completed"),
}

/**
 * Upgraded split-pane Orders Queue with filter pills, instant search,
 * dense hoverable rows, and a right-side Order Detail Inspector panel.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OrdersQueueScreen(
    orders: List<DesktopOrderRecord>,
    onOpenInStudio: (String) -> Unit,
    onSendToCopilot: (String) -> Unit,
    onGoToSync: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(OrderFilter.ALL) }
    var selectedOrderId by remember { mutableStateOf<String?>(null) }

    val filtered = remember(orders, query, filter) {
        val q = query.trim().lowercase(Locale.ROOT)
        orders.filter { ord ->
            val st = ord.status.lowercase(Locale.ROOT)
            val statusOk = when (filter) {
                OrderFilter.ALL -> true
                OrderFilter.PENDING -> st in setOf("requested", "pending", "quoted")
                OrderFilter.PRINTING -> st == "printing"
                OrderFilter.READY -> st in setOf("ready_for_pickup", "ready")
                OrderFilter.COMPLETED -> st == "completed"
            }
            val qOk = q.isEmpty() ||
                ord.pickupCode.lowercase(Locale.ROOT).contains(q) ||
                ord.customerName.lowercase(Locale.ROOT).contains(q) ||
                ord.fileName.lowercase(Locale.ROOT).contains(q)
            statusOk && qOk
        }
    }

    val activeOrder = remember(filtered, selectedOrderId) {
        filtered.firstOrNull { it.id == selectedOrderId } ?: filtered.firstOrNull()
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = "Orders Queue",
            subtitle = "Real-time incoming jobs synced from your Android counter app.",
            badge = {
                StatusPill(
                    label = "${orders.size} total",
                    containerColor = t.brandSoft,
                    contentColor = t.brand,
                )
            },
            actions = {
                OutlinedButton(
                    onClick = onGoToSync,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) {
                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp), tint = t.teal)
                    Spacer(Modifier.width(6.dp))
                    Text("Phone Sync", color = t.textPrimary)
                }
            },
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: Filterable order ledger
            DesktopCard(modifier = Modifier.weight(1.55f).fillMaxHeight(), padding = 16.dp) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search pickup code, customer, or document…", style = MaterialTheme.typography.bodySmall) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = t.brand,
                        unfocusedBorderColor = t.hairline,
                        focusedContainerColor = t.subtleBg,
                        unfocusedContainerColor = t.subtleBg,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OrderFilter.entries.forEach { f ->
                        val count = when (f) {
                            OrderFilter.ALL -> orders.size
                            OrderFilter.PENDING -> orders.count { it.status.lowercase(Locale.ROOT) in setOf("requested", "pending", "quoted") }
                            OrderFilter.PRINTING -> orders.count { it.status.lowercase(Locale.ROOT) == "printing" }
                            OrderFilter.READY -> orders.count { it.status.lowercase(Locale.ROOT) in setOf("ready_for_pickup", "ready") }
                            OrderFilter.COMPLETED -> orders.count { it.status.lowercase(Locale.ROOT) == "completed" }
                        }
                        val selected = filter == f
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) t.brand else t.elevatedBg,
                            border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { filter = f },
                        ) {
                            Text(
                                "${f.label} ($count)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = if (selected) t.onBrand else t.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = t.hairline)
                Spacer(Modifier.height(10.dp))

                if (filtered.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.AutoMirrored.Rounded.ListAlt,
                        title = if (orders.isEmpty()) "No orders synced yet" else "No matching orders",
                        message = if (orders.isEmpty()) {
                            "Pair your Android phone in Phone Sync to stream orders directly to this desk."
                        } else {
                            "Try clearing the search query or selecting another status pill."
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered, key = { it.id }) { ord ->
                            val (statusLabel, statusBg, statusFg) = orderStatusStyle(ord.status)
                            val isSelected = activeOrder?.id == ord.id
                            HoverableRowSurface(
                                selected = isSelected,
                                onClick = { selectedOrderId = ord.id },
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSelected) t.cardBg else t.elevatedBg,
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
                                        "${ord.customerName} · ${ord.source.replace('_', ' ')} · ${formatRelativeDateTime(ord.updatedAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = t.textMuted,
                                        maxLines = 1,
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

            // Right: Order Detail Inspector
            DesktopCard(modifier = Modifier.weight(0.95f).fillMaxHeight(), padding = 20.dp) {
                if (activeOrder == null) {
                    EmptyStateView(
                        icon = Icons.Rounded.Description,
                        title = "Order Inspector",
                        message = "Select an order from the queue to inspect specs, notes, and launch Document Studio.",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val (statusLabel, statusBg, statusFg) = orderStatusStyle(activeOrder.status)
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = t.elevatedBg,
                                border = BorderStroke(1.dp, t.hairline),
                            ) {
                                Text(
                                    "#${activeOrder.pickupCode}",
                                    style = MaterialTheme.typography.titleSmall.mono().copy(fontWeight = FontWeight.Bold),
                                    color = t.textPrimary,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                            StatusPill(label = statusLabel, containerColor = statusBg, contentColor = statusFg)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                activeOrder.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = t.textPrimary,
                            )
                            Text(
                                "Customer: ${activeOrder.customerName}",
                                style = MaterialTheme.typography.bodySmall,
                                color = t.textSecondary,
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = t.subtleBg,
                            border = BorderStroke(1.dp, t.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                InspectorMetaRow("B&W Pages", "${activeOrder.bwPages}")
                                InspectorMetaRow("Color Pages", "${activeOrder.colorPages}")
                                InspectorMetaRow("Copies", "${activeOrder.copies}")
                                InspectorMetaRow("Source", activeOrder.source.replace('_', ' ').replaceFirstChar { it.uppercase() })
                                HorizontalDivider(color = t.hairline)
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Order Total", style = MaterialTheme.typography.labelLarge, color = t.textSecondary)
                                    Text(
                                        "K${"%.2f".format(activeOrder.totalZmw)}",
                                        style = MaterialTheme.typography.titleMedium.tabular().copy(fontWeight = FontWeight.Bold),
                                        color = t.brand,
                                    )
                                }
                            }
                        }

                        if (activeOrder.note.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = t.warningSoft,
                                border = BorderStroke(1.dp, t.warning.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Customer Note", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = t.warning)
                                    Text(activeOrder.note, style = MaterialTheme.typography.bodySmall, color = t.textPrimary)
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        val hasFile = activeOrder.filePath.isNotBlank()
                        Button(
                            onClick = { onOpenInStudio(activeOrder.filePath) },
                            enabled = hasFile,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (hasFile) "Open in Document Studio" else "No Local File Attached")
                        }
                        if (hasFile) {
                            OutlinedButton(
                                onClick = { onSendToCopilot(activeOrder.filePath) },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, t.hairline),
                                modifier = Modifier.fillMaxWidth().height(42.dp),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Analyze with Copilot", color = t.textPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorMetaRow(label: String, value: String) {
    val t = PrintEasyTheme.tokens
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
        Text(value, style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
    }
}
