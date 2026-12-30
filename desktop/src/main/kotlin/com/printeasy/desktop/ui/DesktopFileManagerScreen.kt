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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.sp
import com.printeasy.desktop.data.DesktopFileRecord
import java.awt.Desktop
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class FileFilterTab(val label: String) {
    ALL("All Files"),
    SYNCED("Synced"),
    MARKED("Marked"),
}

/**
 * Elevated File Manager & Quick Look Inspector.
 * Groups documents cleanly by date, supports live search across name/sender/recipient/code,
 * and shows an instant B&W vs Color cost analyzer and action suite on the right.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopFileManagerScreen(
    files: List<DesktopFileRecord>,
    bwRateZmw: Double = 1.5,
    colorRateZmw: Double = 5.0,
    onToggleMarked: (DesktopFileRecord) -> Unit,
    onOpenInStudio: (DesktopFileRecord) -> Unit,
    onSendToCopilot: (DesktopFileRecord) -> Unit,
    onMessage: (String) -> Unit,
) {
    val t = PrintEasyTheme.tokens
    var query by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf(FileFilterTab.ALL) }
    var sourceFilter by remember { mutableStateOf("all") }
    var selectedFile by remember { mutableStateOf<DesktopFileRecord?>(null) }

    val sources = remember(files) {
        listOf("all") + files.map { it.source }.distinct().sorted()
    }

    val filtered = remember(files, query, filterTab, sourceFilter) {
        val q = query.trim().lowercase(Locale.ROOT)
        files.filter { f ->
            val tabOk = when (filterTab) {
                FileFilterTab.ALL -> true
                FileFilterTab.SYNCED -> f.isSynced
                FileFilterTab.MARKED -> f.isMarked
            }
            val srcOk = sourceFilter == "all" || f.source.equals(sourceFilter, ignoreCase = true)
            val qOk = q.isEmpty() ||
                f.fileName.lowercase(Locale.ROOT).contains(q) ||
                f.senderName.lowercase(Locale.ROOT).contains(q) ||
                f.recipientName.lowercase(Locale.ROOT).contains(q) ||
                f.source.lowercase(Locale.ROOT).contains(q) ||
                f.pickupCode.lowercase(Locale.ROOT).contains(q)
            tabOk && srcOk && qOk
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { dateBucketLabel(it.receivedAtMillis) }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = "Document Vault",
            subtitle = "Search, group, star, preview, and price files synced from phones or opened locally.",
            badge = {
                StatusPill(
                    label = "${files.size} files",
                    containerColor = t.purpleSoft,
                    contentColor = t.purple,
                )
            },
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: Date-grouped file ledger
            DesktopCard(modifier = Modifier.weight(1.6f).fillMaxHeight(), padding = 16.dp) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search file name, sender, recipient, source, or code…", style = MaterialTheme.typography.bodySmall) },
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
                    FileFilterTab.entries.forEach { tab ->
                        val count = when (tab) {
                            FileFilterTab.ALL -> files.size
                            FileFilterTab.SYNCED -> files.count { it.isSynced }
                            FileFilterTab.MARKED -> files.count { it.isMarked }
                        }
                        val selected = filterTab == tab
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) t.brand else t.elevatedBg,
                            border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { filterTab = tab },
                        ) {
                            Text(
                                "${tab.label} ($count)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                                color = if (selected) t.onBrand else t.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                    sources.filter { it != "all" }.forEach { src ->
                        val selected = sourceFilter == src
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) t.tealSoft else t.subtleBg,
                            border = BorderStroke(1.dp, if (selected) t.teal.copy(alpha = 0.5f) else t.hairline),
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable {
                                sourceFilter = if (selected) "all" else src
                            },
                        ) {
                            Text(
                                sourceDisplayLabel(src),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (selected) t.teal else t.textSecondary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = t.hairline)
                Spacer(Modifier.height(8.dp))

                if (filtered.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.Description,
                        title = if (files.isEmpty()) "No documents stored yet" else "No matching files",
                        message = if (files.isEmpty()) {
                            "Sync documents from your Android phone or open a file inside Document Studio."
                        } else {
                            "Try clearing filters or searching another filename or sender."
                        },
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        grouped.forEach { (bucket, bucketFiles) ->
                            item(key = "hdr_$bucket") {
                                Text(
                                    text = "${bucket.uppercase()} · ${bucketFiles.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                    ).tabular(),
                                    color = t.textMuted,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 2.dp, start = 2.dp),
                                )
                            }
                            items(bucketFiles, key = { it.id }) { file ->
                                val isSelected = selectedFile?.id == file.id
                                HoverableRowSurface(
                                    selected = isSelected,
                                    onClick = { selectedFile = file },
                                ) {
                                    Box(
                                        modifier = Modifier.size(34.dp).background(if (file.isSynced) t.tealSoft else t.brandSoft, RoundedCornerShape(9.dp)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Description,
                                            contentDescription = null,
                                            tint = if (file.isSynced) t.teal else t.brand,
                                            modifier = Modifier.size(17.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            file.fileName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = t.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            buildString {
                                                append(sourceDisplayLabel(file.source))
                                                if (file.senderName.isNotBlank()) append(" · ${file.senderName}")
                                                if (file.totalPages > 0) append(" · ${file.totalPages}p")
                                                append(" · ${formatFileSize(file.fileSizeBytes)}")
                                            },
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = t.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (file.isSynced) {
                                        StatusPill(label = "Synced", containerColor = t.tealSoft, contentColor = t.teal, icon = Icons.Rounded.Sync)
                                    }
                                    IconButton(onClick = { onToggleMarked(file) }, modifier = Modifier.size(36.dp)) {
                                        Icon(
                                            if (file.isMarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                            contentDescription = "Mark file",
                                            tint = if (file.isMarked) t.warning else t.textMuted,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Right: Quick Look Preview & Cost Analyzer Pane
            DesktopCard(modifier = Modifier.weight(1.0f).fillMaxHeight(), padding = 20.dp) {
                val active = selectedFile?.let { sel -> files.firstOrNull { it.id == sel.id } ?: sel }
                if (active == null) {
                    EmptyStateView(
                        icon = Icons.Rounded.Description,
                        title = "Quick Look Inspector",
                        message = "Select any file on the left to inspect metadata, estimate print costs, or launch Document Studio.",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val estBw = active.totalPages.coerceAtLeast(1) * bwRateZmw
                    val estColor = active.totalPages.coerceAtLeast(1) * colorRateZmw
                    val estAuto = (active.bwPages * bwRateZmw) + (active.colorPages * colorRateZmw)

                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier.size(40.dp).background(t.brandSoft, RoundedCornerShape(10.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = t.brand, modifier = Modifier.size(21.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(active.fileName, style = MaterialTheme.typography.titleMedium, color = t.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${sourceDisplayLabel(active.source)} · ${formatFileSize(active.fileSizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = t.textMuted,
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (active.isSynced) {
                                StatusPill(label = "Phone Synced", containerColor = t.tealSoft, contentColor = t.teal)
                            }
                            if (active.pickupCode.isNotBlank()) {
                                StatusPill(label = "#${active.pickupCode}", containerColor = t.elevatedBg, contentColor = t.textPrimary)
                            }
                            if (active.isMarked) {
                                StatusPill(label = "Starred", containerColor = t.warningSoft, contentColor = t.warning)
                            }
                        }

                        if (active.senderName.isNotBlank() || active.recipientName.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = t.subtleBg,
                                border = BorderStroke(1.dp, t.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Transfer Route", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = t.textMuted)
                                    Text(
                                        "${active.senderName.ifBlank { "—" }}  →  ${active.recipientName.ifBlank { "Counter" }}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = t.textPrimary,
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = t.brandSoft.copy(alpha = if (t.isDark) 0.5f else 0.7f),
                            border = BorderStroke(1.dp, t.brand.copy(alpha = 0.28f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Print Cost Analysis", style = MaterialTheme.typography.labelLarge, color = t.textPrimary)
                                Text(
                                    "${active.totalPages} pages (${active.bwPages} B&W · ${active.colorPages} Color)",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = t.textSecondary,
                                )
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("All B&W", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                    Text("K${"%.2f".format(estBw)}", style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("All Color", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                    Text("K${"%.2f".format(estColor)}", style = MaterialTheme.typography.bodySmall.tabular().copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                }
                                if (active.totalPages > 0) {
                                    HorizontalDivider(color = t.brand.copy(alpha = 0.2f))
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Smart Split", style = MaterialTheme.typography.labelLarge, color = t.brand)
                                        Text("K${"%.2f".format(estAuto)}", style = MaterialTheme.typography.titleSmall.tabular().copy(fontWeight = FontWeight.ExtraBold), color = t.brand)
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.weight(1f))

                        Button(
                            onClick = { onOpenInStudio(active) },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Open in Document Studio")
                        }
                        OutlinedButton(
                            onClick = { onSendToCopilot(active) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, t.hairline),
                            modifier = Modifier.fillMaxWidth().height(42.dp),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Send to Copilot", color = t.textPrimary)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    runCatching { Desktop.getDesktop().open(File(active.storedPath)) }
                                        .onFailure { onMessage("Could not open externally: ${it.message}") }
                                },
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(1.dp, t.hairline),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp), tint = t.textSecondary)
                                Spacer(Modifier.width(5.dp))
                                Text("External", color = t.textPrimary, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    val folder = File(active.storedPath).parentFile
                                    runCatching { if (folder != null) Desktop.getDesktop().open(folder) }
                                        .onFailure { onMessage("Folder not accessible.") }
                                },
                                shape = RoundedCornerShape(9.dp),
                                border = BorderStroke(1.dp, t.hairline),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp), tint = t.textSecondary)
                                Spacer(Modifier.width(5.dp))
                                Text("Folder", color = t.textPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sourceDisplayLabel(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
    "mobile_sync" -> "Phone Sync"
    "lan" -> "Shop Wi-Fi"
    "online" -> "Online"
    "walk_in", "manual" -> "Walk-in"
    else -> raw.replaceFirstChar { it.uppercase() }
}

private fun dateBucketLabel(ts: Long): String {
    val now = System.currentTimeMillis()
    val diffDays = ((now - ts) / (1000L * 60 * 60 * 24)).coerceAtLeast(0)
    return when {
        diffDays == 0L -> "Today"
        diffDays == 1L -> "Yesterday"
        diffDays <= 7L -> "Last 7 Days"
        else -> SimpleDateFormat("MMM yyyy", Locale.US).format(Date(ts))
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes < 1024L -> "${bytes} B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}
