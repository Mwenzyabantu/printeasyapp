package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.printeasy.desktop.copilot.CopilotSessionState
import com.printeasy.desktop.copilot.CopilotTaskStatus
import com.printeasy.desktop.copilot.DesktopRole
import java.io.File
import javax.imageio.ImageIO

/**
 * Loads the unified Print Easy logo icon from desktop resources.
 * Used identically for the native taskbar/window icon and the custom title bar.
 */
fun loadPrintEasyImageBitmap(): ImageBitmap? = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("printeasy_icon.png")
        ?: return@runCatching null
    stream.use { ImageIO.read(it)?.toComposeImageBitmap() }
}.getOrNull()

fun loadPrintEasyIconPainter(): Painter? = loadPrintEasyImageBitmap()?.let { BitmapPainter(it) }

/**
 * Custom frameless Windows 11-inspired title bar with draggable window area,
 * unified Print Easy logo, breadcrumb context, Ctrl+K quick-command search pill,
 * role switcher, 3-way System/Light/Dark theme cycle, and crisp window controls.
 */
@Composable
fun WindowScope.PrintEasyWindowTitleBar(
    logoBitmap: ImageBitmap?,
    activeSectionLabel: String,
    activeTabLabel: String,
    currentRole: DesktopRole,
    onSelectRole: (DesktopRole) -> Unit,
    isServerRunning: Boolean,
    lanUrl: String,
    themePreference: ThemePreference,
    onCycleTheme: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    val t = PrintEasyTheme.tokens

    Surface(color = t.chromeBg, modifier = Modifier.fillMaxWidth().height(46.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Draggable brand + breadcrumb area (double-click to maximize/restore)
            WindowDraggableArea(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onToggleMaximize() })
                    },
            ) {
                Row(
                    modifier = Modifier.fillMaxHeight().padding(start = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap,
                            contentDescription = "Print Easy logo",
                            modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(t.brand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }

                    Text(
                        "Print Easy",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = t.textPrimary,
                        maxLines = 1,
                    )

                    Text("/", style = MaterialTheme.typography.labelMedium, color = t.textMuted.copy(alpha = 0.55f))

                    Text(
                        activeSectionLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = t.textMuted,
                        maxLines = 1,
                    )

                    Text("/", style = MaterialTheme.typography.labelMedium, color = t.textMuted.copy(alpha = 0.55f))

                    Text(
                        activeTabLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = t.textPrimary,
                        maxLines = 1,
                    )

                    Spacer(Modifier.width(4.dp))

                    // Subtle live sync beacon
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isServerRunning) t.successSoft else t.elevatedBg,
                        border = BorderStroke(1.dp, if (isServerRunning) t.success.copy(alpha = 0.25f) else t.hairline),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(if (isServerRunning) t.success else t.warning, CircleShape),
                            )
                            Text(
                                if (isServerRunning) lanUrl.removePrefix("http://") else "Offline",
                                style = MaterialTheme.typography.labelSmall.mono().tabular(),
                                color = if (isServerRunning) t.success else t.textMuted,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Center/Right Ctrl+K command palette trigger pill
            val searchHoverSource = remember { MutableInteractionSource() }
            val searchHovered by searchHoverSource.collectIsHoveredAsState()
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (searchHovered) t.cardBg else t.subtleBg,
                border = BorderStroke(1.dp, if (searchHovered) t.borderStrong else t.hairline),
                modifier = Modifier
                    .padding(end = 10.dp)
                    .hoverable(searchHoverSource)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onOpenCommandPalette),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Quick search", tint = t.textMuted, modifier = Modifier.size(14.dp))
                    Text(
                        "Quick jump…",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted,
                        maxLines = 1,
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = t.elevatedBg,
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Text(
                            "Ctrl+K",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold).mono(),
                            color = t.textSecondary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            // Segmented role switcher (Owner / Staff / Founder)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = t.subtleBg,
                border = BorderStroke(1.dp, t.hairline),
                modifier = Modifier.padding(end = 8.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(2.dp),
                ) {
                    listOf(DesktopRole.SHOP_OWNER, DesktopRole.STAFF, DesktopRole.FOUNDER).forEach { role ->
                        val selected = currentRole == role
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (selected) t.cardBg else Color.Transparent,
                            border = if (selected) BorderStroke(1.dp, t.hairline) else null,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onSelectRole(role) },
                        ) {
                            Text(
                                text = when (role) {
                                    DesktopRole.SHOP_OWNER -> "Owner"
                                    DesktopRole.STAFF -> "Staff"
                                    DesktopRole.FOUNDER -> "Founder"
                                    DesktopRole.CUSTOMER -> "Customer"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selected) t.textPrimary else t.textMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // 3-way Theme Cycle pill (System -> Light -> Dark)
            val themeIcon = when (themePreference) {
                ThemePreference.SYSTEM -> Icons.Rounded.BrightnessAuto
                ThemePreference.LIGHT -> Icons.Rounded.LightMode
                ThemePreference.DARK -> Icons.Rounded.DarkMode
            }
            val themeHoverSource = remember { MutableInteractionSource() }
            val themeHovered by themeHoverSource.collectIsHoveredAsState()
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = if (themeHovered) t.cardBg else Color.Transparent,
                border = if (themeHovered) BorderStroke(1.dp, t.hairline) else null,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .hoverable(themeHoverSource)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onCycleTheme),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(themeIcon, contentDescription = "Cycle theme", tint = t.textSecondary, modifier = Modifier.size(14.dp))
                    Text(
                        themePreference.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = t.textSecondary,
                        maxLines = 1,
                    )
                }
            }

            // Divider before native window caption controls
            Box(
                modifier = Modifier
                    .padding(horizontal = 2.dp)
                    .width(1.dp)
                    .height(18.dp)
                    .background(t.hairline),
            )

            TitleBarIconButton(
                onClick = onMinimize,
                hoverColor = t.navHoverBg,
            ) {
                Icon(Icons.Rounded.Minimize, contentDescription = "Minimize window", tint = t.textPrimary, modifier = Modifier.size(15.dp))
            }
            TitleBarIconButton(
                onClick = onToggleMaximize,
                hoverColor = t.navHoverBg,
            ) {
                Icon(
                    if (isMaximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
                    contentDescription = if (isMaximized) "Restore window" else "Maximize window",
                    tint = t.textPrimary,
                    modifier = Modifier.size(13.dp),
                )
            }
            TitleBarIconButton(
                onClick = onClose,
                hoverColor = Color(0xFFE11D48),
                hoverContentColor = Color.White,
            ) { hoverTint ->
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Close Print Easy",
                    tint = hoverTint ?: t.textPrimary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun TitleBarIconButton(
    onClick: () -> Unit,
    hoverColor: Color,
    hoverContentColor: Color? = null,
    content: @Composable (hoverTint: Color?) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .width(44.dp)
            .fillMaxHeight()
            .hoverable(interactionSource)
            .background(if (isHovered) hoverColor else Color.Transparent)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(if (isHovered) hoverContentColor else null)
    }
}

/**
 * Refined bottom status bar integrated with live telemetry (LAN sync, paired devices,
 * detected printers, clickable storage folder) and parallel Copilot agent chips.
 */
@Composable
fun PrintEasyWindowStatusBar(
    isServerRunning: Boolean,
    lanUrl: String,
    pairedCount: Int,
    printerCount: Int,
    filesCount: Int,
    storageDir: File,
    onOpenStorageFolder: () -> Unit,
    sessions: List<CopilotSessionState>,
    activeSessionId: String?,
    onOpenSession: (String) -> Unit,
    onNewAgent: () -> Unit,
) {
    val t = PrintEasyTheme.tokens

    Surface(color = t.chromeBg, modifier = Modifier.fillMaxWidth().height(32.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(if (isServerRunning) t.success else t.warning, CircleShape),
                )
                Text(
                    if (isServerRunning) "Sync Ready ($lanUrl)" else "Sync Offline",
                    style = MaterialTheme.typography.labelSmall.mono().tabular(),
                    color = t.textMuted,
                    maxLines = 1,
                )
            }

            StatusDivider()

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, modifier = Modifier.size(13.dp), tint = t.textMuted)
                Text("$pairedCount paired", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(13.dp), tint = t.textMuted)
                Text(
                    "$printerCount printer${if (printerCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = t.textMuted,
                )
            }

            StatusDivider()

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable(onClick = onOpenStorageFolder)
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Icon(Icons.Rounded.FolderOpen, contentDescription = "Open storage folder", modifier = Modifier.size(13.dp), tint = t.brand)
                Text(
                    "${storageDir.name} ($filesCount)",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold).tabular(),
                    color = t.brand,
                    maxLines = 1,
                )
            }

            Spacer(Modifier.weight(1f))

            // Background Copilot agent chips
            sessions.take(4).forEach { s ->
                val isActive = activeSessionId == s.id && !s.minimized
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (isActive) t.brandSoft else t.cardBg,
                    border = BorderStroke(1.dp, if (isActive) t.brand.copy(alpha = 0.4f) else t.hairline),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .clickable { onOpenSession(s.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        when (s.status) {
                            CopilotTaskStatus.WORKING -> CircularProgressIndicator(
                                modifier = Modifier.size(9.dp),
                                strokeWidth = 1.5.dp,
                                color = t.brand,
                            )
                            CopilotTaskStatus.WAITING_APPROVAL -> Box(Modifier.size(6.dp).background(t.danger, CircleShape))
                            else -> Box(Modifier.size(6.dp).background(t.teal, CircleShape))
                        }
                        Text(
                            "${s.title}${if (s.unreadCount > 0) " (${s.unreadCount})" else ""}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = if (isActive) t.brand else t.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = t.brandSoft,
                border = BorderStroke(1.dp, t.brand.copy(alpha = 0.3f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable(onClick = onNewAgent),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(12.dp), tint = t.brand)
                    Text("Agent", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = t.brand)
                }
            }

            StatusDivider()

            Text("v1.0.0", style = MaterialTheme.typography.labelSmall.mono(), color = t.textMuted)
        }
    }
}

@Composable
private fun StatusDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(14.dp)
            .background(PrintEasyTheme.tokens.hairline),
    )
}
