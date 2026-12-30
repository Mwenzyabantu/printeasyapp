package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.copilot.CopilotAuditEntry
import com.printeasy.desktop.print.DetectedPrinter

@Composable
fun PrintersScreen(
    printers: List<DetectedPrinter>,
    onRefresh: () -> Unit,
) {
    val t = PrintEasyTheme.tokens

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = "Windows Printers",
            subtitle = "Connected USB, Ethernet, and Wi-Fi printers detected through the Windows Print Spooler.",
            badge = {
                StatusPill(
                    label = "${printers.size} detected",
                    containerColor = if (printers.isNotEmpty()) t.successSoft else t.elevatedBg,
                    contentColor = if (printers.isNotEmpty()) t.success else t.textMuted,
                    dotColor = if (printers.isNotEmpty()) t.success else null,
                )
            },
            actions = {
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = t.textSecondary)
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh", color = t.textPrimary)
                }
            },
        )

        if (printers.isEmpty()) {
            DesktopCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
                EmptyStateView(
                    icon = Icons.Rounded.Print,
                    title = "No printers detected yet",
                    message = "Connect a USB or Wi-Fi printer to Windows and click Refresh above.",
                    modifier = Modifier.fillMaxSize(),
                    action = {
                        OutlinedButton(onClick = onRefresh, shape = RoundedCornerShape(9.dp)) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Scan Printers")
                        }
                    },
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                items(printers, key = { it.name }) { p ->
                    DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(40.dp).background(if (p.isDefault) t.brandSoft else t.elevatedBg, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = null, tint = if (p.isDefault) t.brand else t.textSecondary, modifier = Modifier.size(20.dp))
                            }
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(p.name, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                                Text(
                                    "Color: ${if (p.supportsColor) "Supported" else "B&W only"}  ·  Duplex: ${if (p.supportsDuplex) "Automatic" else "Manual"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = t.textMuted,
                                )
                            }
                            if (p.supportsColor) {
                                StatusPill(label = "Color", containerColor = t.purpleSoft, contentColor = t.purple)
                            } else {
                                StatusPill(label = "Mono", containerColor = t.elevatedBg, contentColor = t.textSecondary)
                            }
                            if (p.isDefault) {
                                StatusPill(label = "Default", containerColor = t.brandSoft, contentColor = t.brand)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AuditLogScreen(
    auditLog: List<CopilotAuditEntry>,
) {
    val t = PrintEasyTheme.tokens

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = "Copilot Audit Log",
            subtitle = "Immutable record of tool actions, approvals, and safety-cap decisions.",
            badge = {
                StatusPill(
                    label = "${auditLog.size} events",
                    containerColor = t.elevatedBg,
                    contentColor = t.textSecondary,
                )
            },
        )

        if (auditLog.isEmpty()) {
            DesktopCard(modifier = Modifier.fillMaxWidth().weight(1f)) {
                EmptyStateView(
                    icon = Icons.Rounded.History,
                    title = "No Copilot actions recorded yet",
                    message = "Once Copilot runs a scan, quote, or print job, every approval and decision will appear here.",
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(auditLog) { entry ->
                    val (bg, fg) = when (entry.decision.uppercase()) {
                        "APPROVED", "AUTO_RUN" -> t.successSoft to t.success
                        "DENIED", "BLOCKED_BY_CAP" -> t.dangerSoft to t.danger
                        else -> t.brandSoft to t.brand
                    }
                    DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp, cornerRadius = 11.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                formatCompactTime(entry.timestampMs),
                                style = MaterialTheme.typography.labelSmall.mono().tabular().copy(fontWeight = FontWeight.Bold),
                                color = t.textMuted,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(entry.toolName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                Text(entry.summary, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                            }
                            StatusPill(label = entry.operatorRole.label, containerColor = t.elevatedBg, contentColor = t.textSecondary)
                            StatusPill(label = entry.decision, containerColor = bg, contentColor = fg)
                        }
                    }
                }
            }
        }
    }
}
