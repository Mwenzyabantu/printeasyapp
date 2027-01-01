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
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.printeasy.desktop.auth.DesktopUserSession
import com.printeasy.desktop.copilot.DesktopRole
import javax.imageio.ImageIO

fun loadPrintEasyImageBitmap(): ImageBitmap? = runCatching {
    val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("printeasy_icon.png")
        ?: return@runCatching null
    stream.use { ImageIO.read(it)?.toComposeImageBitmap() }
}.getOrNull()

fun loadPrintEasyIconPainter(): Painter? = loadPrintEasyImageBitmap()?.let { BitmapPainter(it) }

/**
 * Calm, minimalist frameless title bar inspired by ChatGPT Desktop & VS Code:
 * - Left: sidebar toggle + app mark + current view title
 * - Right: Copilot toggle icon, compact account avatar menu (role, Settings, Sign Out),
 *          and crisp window caption controls.
 */
@Composable
fun WindowScope.PrintEasyWindowTitleBar(
    logoBitmap: ImageBitmap?,
    activeTabLabel: String,
    userSession: DesktopUserSession,
    copilotDockOpen: Boolean,
    copilotNeedsAttention: Boolean,
    onToggleSidebar: () -> Unit,
    onToggleCopilotDock: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    var accountMenuOpen by remember { mutableStateOf(false) }

    Surface(color = t.chromeBg, modifier = Modifier.fillMaxWidth().height(42.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Left: Sidebar toggle + logo + clean page name inside draggable area
            WindowDraggableArea(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onToggleMaximize() })
                    },
            ) {
                Row(
                    modifier = Modifier.fillMaxHeight().padding(start = 8.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ChromeIconButton(
                        onClick = onToggleSidebar,
                        contentDescription = "Toggle sidebar",
                    ) {
                        Icon(Icons.Rounded.Menu, contentDescription = null, tint = t.textSecondary, modifier = Modifier.size(17.dp))
                    }

                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap,
                            contentDescription = "Print Easy",
                            modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)),
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(t.brand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }

                    Text(
                        "Print Easy",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
                        color = t.textPrimary,
                        maxLines = 1,
                    )

                    Text("·", color = t.textMuted.copy(alpha = 0.6f))

                    Text(
                        activeTabLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = t.textMuted,
                        maxLines = 1,
                    )
                }
            }

            // VS Code-style Copilot dock toggle button
            val copilotHover = remember { MutableInteractionSource() }
            val isCopilotHovered by copilotHover.collectIsHoveredAsState()
            Surface(
                shape = RoundedCornerShape(7.dp),
                color = when {
                    copilotDockOpen -> t.brandSoft
                    isCopilotHovered -> t.navHoverBg
                    else -> Color.Transparent
                },
                border = if (copilotDockOpen) BorderStroke(1.dp, t.brand.copy(alpha = 0.3f)) else null,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .hoverable(copilotHover)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(onClick = onToggleCopilotDock),
            ) {
                Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = "Toggle Copilot",
                            tint = if (copilotDockOpen) t.brand else t.textSecondary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            "Copilot",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = if (copilotDockOpen) FontWeight.SemiBold else FontWeight.Medium),
                            color = if (copilotDockOpen) t.brand else t.textSecondary,
                        )
                    }
                    if (copilotNeedsAttention && !copilotDockOpen) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(6.dp)
                                .background(t.danger, CircleShape),
                        )
                    }
                }
            }

            // Account avatar menu
            Box(modifier = Modifier.padding(end = 6.dp)) {
                val initials = userSession.displayName
                    .split(' ')
                    .filter { it.isNotBlank() }
                    .take(2)
                    .joinToString("") { it.first().uppercase() }
                    .ifBlank { "U" }

                Surface(
                    shape = CircleShape,
                    color = t.elevatedBg,
                    border = BorderStroke(1.dp, t.hairline),
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .clickable { accountMenuOpen = true },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            initials,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = t.textPrimary,
                        )
                    }
                }

                DropdownMenu(
                    expanded = accountMenuOpen,
                    onDismissRequest = { accountMenuOpen = false },
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(userSession.displayName, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                        Text(userSession.email, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        Spacer(Modifier.height(4.dp))
                        StatusPill(label = userSession.role.label, containerColor = t.brandSoft, contentColor = t.brand)
                    }
                    HorizontalDivider(color = t.hairline)
                    DropdownMenuItem(
                        text = { Text("Settings") },
                        leadingIcon = { Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        onClick = {
                            accountMenuOpen = false
                            onOpenSettings()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Sign out / Switch role") },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        onClick = {
                            accountMenuOpen = false
                            onSignOut()
                        },
                    )
                }
            }

            Box(Modifier.width(1.dp).height(16.dp).background(t.hairline))

            TitleBarCaptionButton(onClick = onMinimize, hoverColor = t.navHoverBg) {
                Icon(Icons.Rounded.Minimize, contentDescription = "Minimize", tint = t.textPrimary, modifier = Modifier.size(14.dp))
            }
            TitleBarCaptionButton(onClick = onToggleMaximize, hoverColor = t.navHoverBg) {
                Icon(
                    if (isMaximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
                    contentDescription = if (isMaximized) "Restore" else "Maximize",
                    tint = t.textPrimary,
                    modifier = Modifier.size(12.dp),
                )
            }
            TitleBarCaptionButton(
                onClick = onClose,
                hoverColor = Color(0xFFE11D48),
                hoverContentColor = Color.White,
            ) { hoverTint ->
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = hoverTint ?: t.textPrimary, modifier = Modifier.size(15.dp))
            }
        }
    }
}

@Composable
private fun ChromeIconButton(
    onClick: () -> Unit,
    contentDescription: String,
    content: @Composable () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .hoverable(interactionSource)
            .background(if (hovered) t.navHoverBg else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun TitleBarCaptionButton(
    onClick: () -> Unit,
    hoverColor: Color,
    hoverContentColor: Color? = null,
    content: @Composable (hoverTint: Color?) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .width(42.dp)
            .fillMaxHeight()
            .hoverable(interactionSource)
            .background(if (isHovered) hoverColor else Color.Transparent)
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(if (isHovered) hoverContentColor else null)
    }
}
