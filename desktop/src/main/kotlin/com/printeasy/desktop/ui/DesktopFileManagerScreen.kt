package com.printeasy.desktop.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
    val cs = MaterialTheme.colorScheme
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

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // Left: Compact, minimalist grouped list
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(1.6f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search file name, sender, recipient, source, or code…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FileFilterTab.entries.forEach { t ->
                        val count = when (t) {
                            FileFilterTab.ALL -> files.size
                            FileFilterTab.SYNCED -> files.count { it.isSynced }
                            FileFilterTab.MARKED -> files.count { it.isMarked }
                        }
                        FilterChip(
                            selected = filterTab == t,
                            onClick = { filterTab = t },
                            label = { Text("${t.label} ($count)") },
                        )
                    }
                    sources.forEach { src ->
                        if (src != "all") {
                            FilterChip(
                                selected = sourceFilter == src,
                                onClick = { sourceFilter = if (sourceFilter == src) "all" else src },
                                label = { Text(sourceDisplayLabel(src)) },
                            )
                        }
                    }
                }

                HorizontalDivider()

                if (filtered.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (files.isEmpty()) "No files yet. Sync from your Android phone or open a document in Document Studio." else "No matching files found.",
                            color = cs.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        grouped.forEach { (bucket, bucketFiles) ->
                            item(key = "hdr_$bucket") {
                                Text(
                                    text = "$bucket (${bucketFiles.size})",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = cs.primary,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                                )
                            }
                            items(bucketFiles, key = { it.id }) { file ->
                                val isSelected = selectedFile?.id == file.id
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) cs.primaryContainer.copy(alpha = 0.45f) else cs.surfaceVariant.copy(alpha = 0.55f),
                                    modifier = Modifier.fillMaxWidth().clickable { selectedFile = file },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                file.fileName,
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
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
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (file.isSynced) {
                                            Icon(Icons.Rounded.Sync, contentDescription = "Synced", tint = cs.secondary, modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { onToggleMarked(file) }) {
                                            Icon(
                                                if (file.isMarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                contentDescription = "Mark file",
                                                tint = if (file.isMarked) cs.primary else cs.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Right: In-App Preview & Quick Actions Inspector
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(1.0f).fillMaxHeight()) {
            val active = selectedFile?.let { sel -> files.firstOrNull { it.id == sel.id } ?: sel }
            if (active == null) {
                Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                    Text("Click any file card to preview details, analyze B&W vs Color cost, print, or send to Copilot.", color = cs.onSurfaceVariant)
                }
            } else {
                val estBw = active.totalPages.coerceAtLeast(1) * bwRateZmw
                val estColor = active.totalPages.coerceAtLeast(1) * colorRateZmw
                val estAuto = (active.bwPages * bwRateZmw) + (active.colorPages * colorRateZmw)

                Column(modifier = Modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(active.fileName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "${sourceDisplayLabel(active.source)} · ${formatFileSize(active.fileSizeBytes)}" +
                            if (active.pickupCode.isNotBlank()) " · Code #${active.pickupCode}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    if (active.senderName.isNotBlank() || active.recipientName.isNotBlank()) {
                        Text(
                            "From: ${active.senderName.ifBlank { "—" }}   →   To: ${active.recipientName.ifBlank { "Counter" }}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }

                    Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Cost Analysis", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                            Text("Pages: ${active.totalPages} (${active.bwPages} B&W, ${active.colorPages} Color)", style = MaterialTheme.typography.bodySmall)
                            Text("All B&W: K${"%.2f".format(estBw)}  ·  All Color: K${"%.2f".format(estColor)}", style = MaterialTheme.typography.bodySmall)
                            if (active.totalPages > 0) {
                                Text("Smart Auto Split: K${"%.2f".format(estAuto)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold), color = cs.primary)
                            }
                        }
                    }

                    Button(onClick = { onOpenInStudio(active) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Document Studio & Print")
                    }
                    OutlinedButton(onClick = { onSendToCopilot(active) }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Send to PrintEasy Copilot")
                    }
                    OutlinedButton(onClick = {
                        runCatching { Desktop.getDesktop().open(File(active.storedPath)) }
                            .onFailure { onMessage("Could not open externally: ${it.message}") }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in External App")
                    }
                    OutlinedButton(onClick = {
                        val folder = File(active.storedPath).parentFile
                        runCatching { if (folder != null) Desktop.getDesktop().open(folder) }
                            .onFailure { onMessage("Folder not accessible.") }
                    }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Show in Folder")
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
