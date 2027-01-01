package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ListAlt
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.printeasy.desktop.data.DesktopFileRecord
import com.printeasy.desktop.data.DesktopOrderRecord
import java.util.Locale

private data class PaletteItem(
    val id: String,
    val group: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val keywords: String,
    val onRun: () -> Unit,
)

/**
 * Raycast-style floating Ctrl+K command palette allowing instant jump across
 * tabs, stored documents, synced orders, theme preferences, and shop actions.
 */
@Composable
fun CommandPaletteOverlay(
    visibleTabs: List<DesktopTab>,
    files: List<DesktopFileRecord>,
    orders: List<DesktopOrderRecord>,
    onNavigate: (DesktopTab) -> Unit,
    onOpenFileInStudio: (String) -> Unit,
    onNewCopilotAgent: () -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onOpenStorageFolder: () -> Unit,
    onDismiss: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    var query by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val allItems = remember(visibleTabs, files, orders) {
        buildList {
            visibleTabs.forEach { tab ->
                add(
                    PaletteItem(
                        id = "nav_${tab.name}",
                        group = "Navigate",
                        title = "Go to ${tab.label}",
                        subtitle = tab.subtitle,
                        icon = Icons.Rounded.Dashboard,
                        keywords = "${tab.label} ${tab.section} ${tab.subtitle}",
                        onRun = { onNavigate(tab) },
                    ),
                )
            }
            add(
                PaletteItem(
                    id = "act_new_agent",
                    group = "Quick Actions",
                    title = "Open Copilot Panel",
                    subtitle = "Toggle the non-obstructive Copilot assistant",
                    icon = Icons.Rounded.AutoAwesome,
                    keywords = "copilot ai agent new chat assistant",
                    onRun = onNewCopilotAgent,
                ),
            )
            add(
                PaletteItem(
                    id = "act_storage",
                    group = "Quick Actions",
                    title = "Open PrintEasyFiles Folder",
                    subtitle = "Reveal local desktop document vault in Explorer",
                    icon = Icons.Rounded.FolderOpen,
                    keywords = "folder explorer files storage directory disk",
                    onRun = onOpenStorageFolder,
                ),
            )
            add(
                PaletteItem(
                    id = "theme_system",
                    group = "Appearance",
                    title = "Theme: Follow System",
                    subtitle = "Match Windows Light/Dark mode automatically",
                    icon = Icons.Rounded.BrightnessAuto,
                    keywords = "theme system auto appearance mode windows",
                    onRun = { onSetTheme(ThemePreference.SYSTEM) },
                ),
            )
            add(
                PaletteItem(
                    id = "theme_light",
                    group = "Appearance",
                    title = "Theme: Crisp Paper Light",
                    subtitle = "High-clarity daylight studio workspace",
                    icon = Icons.Rounded.LightMode,
                    keywords = "theme light white daylight appearance",
                    onRun = { onSetTheme(ThemePreference.LIGHT) },
                ),
            )
            add(
                PaletteItem(
                    id = "theme_dark",
                    group = "Appearance",
                    title = "Theme: Deep Carbon Dark",
                    subtitle = "Low-glare night counter studio workspace",
                    icon = Icons.Rounded.DarkMode,
                    keywords = "theme dark night slate appearance",
                    onRun = { onSetTheme(ThemePreference.DARK) },
                ),
            )
            files.take(20).forEach { rec ->
                add(
                    PaletteItem(
                        id = "file_${rec.id}",
                        group = "Documents",
                        title = rec.fileName,
                        subtitle = "${rec.senderName.ifBlank { "Vault" }} · ${rec.totalPages}p",
                        icon = Icons.Rounded.Description,
                        keywords = "${rec.fileName} ${rec.senderName} ${rec.pickupCode} ${rec.source}",
                        onRun = { onOpenFileInStudio(rec.storedPath) },
                    ),
                )
            }
            orders.take(20).forEach { ord ->
                add(
                    PaletteItem(
                        id = "ord_${ord.id}",
                        group = "Orders",
                        title = "#${ord.pickupCode} · ${ord.fileName}",
                        subtitle = "${ord.customerName} · K${"%.2f".format(ord.totalZmw)} · ${ord.status}",
                        icon = Icons.AutoMirrored.Rounded.ListAlt,
                        keywords = "${ord.pickupCode} ${ord.customerName} ${ord.fileName} ${ord.status}",
                        onRun = {
                            if (ord.filePath.isNotBlank()) onOpenFileInStudio(ord.filePath)
                            else onNavigate(DesktopTab.QUEUE)
                        },
                    ),
                )
            }
        }
    }

    val filtered = remember(allItems, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) allItems.take(18)
        else allItems.filter {
            it.title.lowercase(Locale.ROOT).contains(q) ||
                it.subtitle.lowercase(Locale.ROOT).contains(q) ||
                it.keywords.lowercase(Locale.ROOT).contains(q)
        }
    }

    val grouped = remember(filtered) { filtered.groupBy { it.group } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (t.isDark) 0.56f else 0.30f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss)
            .padding(top = 72.dp, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = t.cardBg,
            border = BorderStroke(1.dp, t.borderStrong),
            shadowElevation = 24.dp,
            modifier = Modifier
                .width(600.dp)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = {}),
        ) {
            Column {
                // Search header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = t.brand, modifier = Modifier.size(20.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                "Type a command, document, order code, or theme…",
                                style = MaterialTheme.typography.bodyLarge,
                                color = t.textMuted,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = t.textPrimary),
                            cursorBrush = SolidColor(t.brand),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Escape) {
                                        onDismiss()
                                        true
                                    } else if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                        filtered.firstOrNull()?.let {
                                            it.onRun()
                                            onDismiss()
                                        }
                                        true
                                    } else false
                                },
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = t.elevatedBg,
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Text(
                            "ESC",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp).mono(),
                            color = t.textMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }

                HorizontalDivider(color = t.hairline)

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("No matching commands for \"$query\".", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        grouped.forEach { (group, items) ->
                            item(key = "grp_$group") {
                                Text(
                                    group.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.7.sp,
                                    ),
                                    color = t.textMuted,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                                )
                            }
                            items(items, key = { it.id }) { item ->
                                PaletteRow(item = item, onRun = {
                                    item.onRun()
                                    onDismiss()
                                })
                            }
                        }
                    }
                }

                HorizontalDivider(color = t.hairline)
                Row(
                    modifier = Modifier.fillMaxWidth().background(t.subtleBg).padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Enter to run top result · Esc to close", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                    Text("${filtered.size} results", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                }
            }
        }
    }
}

@Composable
private fun PaletteRow(
    item: PaletteItem,
    onRun: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .hoverable(interactionSource)
            .background(if (hovered) t.brandSoft else Color.Transparent)
            .clickable(onClick = onRun)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.size(30.dp).background(if (hovered) t.brand.copy(alpha = 0.16f) else t.elevatedBg, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, contentDescription = null, tint = if (hovered) t.brand else t.textSecondary, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (hovered) t.brand else t.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                item.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = t.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hovered) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = t.brand, modifier = Modifier.size(15.dp))
        }
    }
}
