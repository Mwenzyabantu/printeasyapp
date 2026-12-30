package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.domain.PricingEngine
import com.example.sync.DesktopPairingManager
import com.example.ui.components.DesktopPairingDialog
import com.example.ui.components.InAppDocPreviewDialog
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MobileFileTab(val label: String) {
    ALL("All"),
    SYNCED("Synced"),
    ON_PHONE("On Phone"),
    MARKED("Marked"),
}

private enum class MobileFileSort(val label: String) {
    NEWEST("Newest"),
    NAME("Name"),
    SIZE("Size"),
    COST("Cost"),
}

/**
 * Compact, minimalist Built-In File Manager shared by Customer, Shop Owner, and Staff.
 * Tapping any file opens the In-App Previewer FIRST, with Print, External Open, Share,
 * B&W vs Color Cost Analysis, Mark/Star, Send to Copilot, and Phone ↔ Desktop Sync.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileManagerScreen(
    orders: List<OrderEntity>,
    bwRate: Double,
    colorRate: Double,
    allowDesktopSync: Boolean = true,
    onSendToCopilot: ((OrderEntity) -> Unit)? = null,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var refreshTick by remember { mutableIntStateOf(0) }
    val syncedIds = remember(refreshTick) { DesktopPairingManager.getSyncedIds(context) }
    val markedIds = remember(refreshTick) { DesktopPairingManager.getMarkedIds(context) }
    val pairedDesktop = remember(refreshTick) { DesktopPairingManager.loadPairedDesktop(context) }

    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(MobileFileTab.ALL) }
    var sort by remember { mutableStateOf(MobileFileSort.NEWEST) }
    var previewOrder by remember { mutableStateOf<OrderEntity?>(null) }
    var showPairingDialog by remember { mutableStateOf(false) }

    val filtered = remember(orders, query, tab, sort, syncedIds, markedIds) {
        val q = query.trim().lowercase(Locale.ROOT)
        val matching = orders.filter { o ->
            val hasLocal = o.filePath?.let { File(it).exists() } == true
            val tabOk = when (tab) {
                MobileFileTab.ALL -> true
                MobileFileTab.SYNCED -> o.id in syncedIds
                MobileFileTab.ON_PHONE -> hasLocal
                MobileFileTab.MARKED -> o.id in markedIds
            }
            val qOk = q.isEmpty() ||
                o.fileName.lowercase(Locale.ROOT).contains(q) ||
                o.customerName.lowercase(Locale.ROOT).contains(q) ||
                o.shopName.lowercase(Locale.ROOT).contains(q) ||
                o.source.lowercase(Locale.ROOT).contains(q) ||
                o.pickupCode.lowercase(Locale.ROOT).contains(q)
            tabOk && qOk
        }
        when (sort) {
            MobileFileSort.NEWEST -> matching.sortedByDescending { it.createdAtMillis }
            MobileFileSort.NAME -> matching.sortedBy { it.fileName.lowercase(Locale.ROOT) }
            MobileFileSort.SIZE -> matching.sortedByDescending { it.fileSizeBytes }
            MobileFileSort.COST -> matching.sortedByDescending { it.total }
        }
    }

    val grouped = remember(filtered, sort) {
        if (sort == MobileFileSort.NEWEST) {
            filtered.groupBy { bucketDateLabel(it.createdAtMillis) }
        } else {
            mapOf(sort.label to filtered)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Desktop Sync Banner (compact!)
        if (allowDesktopSync) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (pairedDesktop != null) cs.primaryContainer.copy(alpha = 0.55f) else cs.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Computer, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (pairedDesktop != null) "Paired: ${pairedDesktop.hostName}" else "Connect Windows Desktop",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        Text(
                            text = if (pairedDesktop != null) "${syncedIds.size} synced · Tap to send more files" else "Transfer docs fast over Wi-Fi / Hotspot",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    if (pairedDesktop != null) {
                        Button(onClick = { showPairingDialog = true }, modifier = Modifier.height(40.dp).testTag("open_desktop_sync_button")) {
                            Text("Sync", style = MaterialTheme.typography.labelMedium)
                        }
                    } else {
                        OutlinedButton(onClick = { showPairingDialog = true }, modifier = Modifier.height(40.dp).testTag("open_desktop_pair_button")) {
                            Text("Pair", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Search Bar
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search file, sender, shop, source, or code…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("file_manager_search_input"),
        )

        // Filter tabs
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            MobileFileTab.entries.forEach { t ->
                val count = when (t) {
                    MobileFileTab.ALL -> orders.size
                    MobileFileTab.SYNCED -> orders.count { it.id in syncedIds }
                    MobileFileTab.ON_PHONE -> orders.count { it.filePath?.let { p -> File(p).exists() } == true }
                    MobileFileTab.MARKED -> orders.count { it.id in markedIds }
                }
                FilterChip(
                    selected = tab == t,
                    onClick = { tab = t },
                    label = { Text("${t.label} ($count)") },
                )
            }
        }

        // Compact sort chips
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MobileFileSort.entries.forEach { s ->
                FilterChip(
                    selected = sort == s,
                    onClick = { sort = s },
                    label = { Text(s.label, style = MaterialTheme.typography.labelSmall) },
                )
            }
        }

        if (filtered.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    if (orders.isEmpty()) "Documents from your orders will appear here." else "No files match your filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                grouped.forEach { (bucket, itemsInBucket) ->
                    item(key = "hdr_$bucket") {
                        Text(
                            text = "$bucket (${itemsInBucket.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.primary,
                            modifier = Modifier.padding(top = 6.dp, bottom = 2.dp),
                        )
                    }
                    items(itemsInBucket, key = { it.id }) { ord ->
                        val isSynced = ord.id in syncedIds
                        val isMarked = ord.id in markedIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { previewOrder = ord }
                                .testTag("file_card_${ord.id}"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = cs.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        ord.fileName,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        buildString {
                                            append("#${ord.pickupCode} · ${ord.source.uppercase(Locale.ROOT)}")
                                            if (ord.customerName.isNotBlank()) append(" · ${ord.customerName}")
                                            if (ord.totalPages > 0) append(" · ${ord.totalPages}p")
                                            append(" · ${PricingEngine.formatKwacha(ord.total)}")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (isSynced) {
                                    Icon(Icons.Rounded.Sync, contentDescription = "Synced to Desktop", tint = cs.primary, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = {
                                        DesktopPairingManager.toggleMarked(context, ord.id)
                                        refreshTick += 1
                                    },
                                ) {
                                    Icon(
                                        if (isMarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = "Mark file",
                                        tint = if (isMarked) cs.primary else cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(16.dp)) }
            }
        }
    }

    previewOrder?.let { ord ->
        InAppDocPreviewDialog(
            order = ord,
            isSynced = ord.id in syncedIds,
            isMarked = ord.id in markedIds,
            bwRate = bwRate,
            colorRate = colorRate,
            onDismiss = { previewOrder = null },
            onToggleMarked = {
                DesktopPairingManager.toggleMarked(context, ord.id)
                refreshTick += 1
            },
            onSyncToDesktop = if (allowDesktopSync) {
                {
                    val pc = pairedDesktop
                    if (pc == null) {
                        previewOrder = null
                        showPairingDialog = true
                    } else {
                        scope.launch {
                            val res = DesktopPairingManager.uploadOrderFileToDesktop(context, pc, ord)
                            refreshTick += 1
                            onMessage(res.message)
                        }
                    }
                }
            } else null,
            onSendToCopilot = onSendToCopilot?.let { cb ->
                {
                    previewOrder = null
                    cb(ord)
                }
            },
            onMessage = onMessage,
        )
    }

    if (showPairingDialog) {
        DesktopPairingDialog(
            orders = orders,
            onSyncedUpdated = { refreshTick += 1 },
            onDismiss = { showPairingDialog = false },
            onMessage = onMessage,
        )
    }
}

private fun bucketDateLabel(ts: Long): String {
    val diffDays = ((System.currentTimeMillis() - ts) / 86_400_000L).coerceAtLeast(0)
    return when {
        diffDays == 0L -> "Today"
        diffDays == 1L -> "Yesterday"
        diffDays <= 7L -> "Last 7 Days"
        else -> SimpleDateFormat("MMM yyyy", Locale.US).format(Date(ts))
    }
}
