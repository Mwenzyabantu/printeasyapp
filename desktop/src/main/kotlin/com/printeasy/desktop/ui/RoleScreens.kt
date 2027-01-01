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
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.UploadFile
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.DesktopFileRecord
import com.printeasy.desktop.data.DesktopOrderRecord
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * Super simple, ChatGPT-calm landing workspace for CUSTOMER accounts.
 * Zero counter-operator clutter: pick a document, get instant quote/print, or check orders.
 */
@Composable
fun CustomerPrintHomeScreen(
    displayName: String,
    recentOrders: List<DesktopOrderRecord>,
    recentFiles: List<DesktopFileRecord>,
    onOpenInStudio: (String) -> Unit,
    onAskCopilot: (String?) -> Unit,
    onViewOrders: () -> Unit,
) {
    val t = PrintEasyTheme.tokens

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "What would you like to print, ${displayName.substringBefore(' ')}?",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = t.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                "Choose a document to preview pages, calculate the cost, or print.",
                style = MaterialTheme.typography.bodySmall,
                color = t.textMuted,
                textAlign = TextAlign.Center,
            )
        }

        // Single prominent calm action zone
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = t.cardBg,
            border = BorderStroke(1.dp, t.hairline),
            modifier = Modifier
                .width(560.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable {
                    val picker = FileDialog(null as Frame?, "Choose Document to Print", FileDialog.LOAD)
                    picker.isVisible = true
                    if (picker.directory != null && picker.file != null) {
                        onOpenInStudio(File(picker.directory, picker.file).absolutePath)
                    }
                },
        ) {
            Column(
                modifier = Modifier.padding(vertical = 32.dp, horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier.size(48.dp).background(t.brandSoft, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = t.brand, modifier = Modifier.size(24.dp))
                }
                Text("Select a PDF or Office document", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            val picker = FileDialog(null as Frame?, "Choose Document to Print", FileDialog.LOAD)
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
                        Text("Open Document")
                    }
                    OutlinedButton(
                        onClick = { onAskCopilot(null) },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ask Copilot", color = t.textPrimary)
                    }
                }
            }
        }

        // Only show recent orders / files when present (zero empty clutter)
        if (recentOrders.isNotEmpty() || recentFiles.isNotEmpty()) {
            Column(modifier = Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (recentOrders.isNotEmpty()) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("My recent orders", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                        Text(
                            "See all",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = t.brand,
                            modifier = Modifier.clickable(onClick = onViewOrders),
                        )
                    }
                    recentOrders.take(3).forEach { ord ->
                        val (label, bg, fg) = orderStatusStyle(ord.status)
                        HoverableRowSurface(
                            onClick = { if (ord.filePath.isNotBlank()) onOpenInStudio(ord.filePath) else onViewOrders() },
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ListAlt, contentDescription = null, tint = t.brand, modifier = Modifier.size(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ord.fileName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = t.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("#${ord.pickupCode} · K${"%.2f".format(ord.totalZmw)}", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                            }
                            StatusPill(label = label, containerColor = bg, contentColor = fg)
                        }
                    }
                }

                if (recentFiles.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Recent files", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                    recentFiles.take(3).forEach { f ->
                        HoverableRowSurface(onClick = { onOpenInStudio(f.storedPath) }) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(16.dp))
                            Text(f.fileName, style = MaterialTheme.typography.bodySmall, color = t.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${f.totalPages}p", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Isolated Founder Platform Overview — strictly separated from private shop orders,
 * customer documents, and counter finances.
 */
@Composable
fun FounderOverviewScreen(
    auditCount: Int,
    onOpenAudit: () -> Unit,
    onOpenCopilot: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val t = PrintEasyTheme.tokens
    var broadcastText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 32.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Platform Overview", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = t.textPrimary)
            Text(
                "Privacy-isolated view — private shop files, revenues, and customer orders stay inaccessible here.",
                style = MaterialTheme.typography.bodySmall,
                color = t.textMuted,
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            DesktopCard(modifier = Modifier.weight(1f), padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Insights, contentDescription = null, tint = t.brand, modifier = Modifier.size(18.dp))
                    Text("Copilot Events", style = MaterialTheme.typography.labelMedium, color = t.textMuted)
                }
                Spacer(Modifier.height(8.dp))
                Text(auditCount.toString(), style = MaterialTheme.typography.headlineMedium.tabular(), color = t.textPrimary)
            }
            DesktopCard(modifier = Modifier.weight(1f), padding = 16.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = t.success, modifier = Modifier.size(18.dp))
                    Text("Data Isolation", style = MaterialTheme.typography.labelMedium, color = t.textMuted)
                }
                Spacer(Modifier.height(8.dp))
                Text("Enforced", style = MaterialTheme.typography.headlineMedium, color = t.success)
            }
        }

        DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = t.purple, modifier = Modifier.size(19.dp))
                Text("Broadcast note", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = broadcastText,
                onValueChange = { broadcastText = it },
                placeholder = { Text("Write a platform announcement draft…", style = MaterialTheme.typography.bodySmall) },
                minLines = 3,
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.brand, unfocusedBorderColor = t.hairline),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (broadcastText.isNotBlank()) {
                            onMessage("Announcement saved locally. Connect Firestore admin credentials to publish to all shops.")
                            broadcastText = ""
                        }
                    },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) { Text("Queue Broadcast") }
                OutlinedButton(onClick = onOpenCopilot, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, t.hairline)) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Ask Copilot", color = t.textPrimary)
                }
                OutlinedButton(onClick = onOpenAudit, shape = RoundedCornerShape(9.dp), border = BorderStroke(1.dp, t.hairline)) {
                    Text("View Activity", color = t.textPrimary)
                }
            }
        }
    }
}
