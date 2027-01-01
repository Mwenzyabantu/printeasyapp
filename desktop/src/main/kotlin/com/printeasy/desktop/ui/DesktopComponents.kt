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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DesktopTab(
    val label: String,
    val section: String,
    val subtitle: String,
) {
    DASHBOARD("Home", "Main", "Overview and recent activity"),
    CUSTOMER_PRINT("Print", "Main", "Quote and prepare documents to print"),
    QUEUE("Orders", "Main", "Incoming and tracked print jobs"),
    STUDIO("Studio", "Main", "Preview and print PDFs"),
    FILES("Files", "Main", "Saved and synced documents"),
    SYNC("Sync", "Main", "Connect your phone over Wi-Fi"),
    STAFF("Team", "Manage", "Staff access and permissions"),
    FOUNDER_OVERVIEW("Overview", "Main", "Platform health summary"),
    PRINTERS("Printers", "Manage", "Default printers and print setup"),
    AUDIT("Activity", "Manage", "History of Copilot actions"),
    SETTINGS("Settings", "Manage", "Printers, rates, Copilot, and appearance"),
}

/**
 * Hairline-bordered desktop card inspired by Linear & Stripe Dashboard.
 */
@Composable
fun DesktopCard(
    modifier: Modifier = Modifier,
    padding: Dp = 18.dp,
    cornerRadius: Dp = 14.dp,
    backgroundColor: Color = PrintEasyTheme.tokens.cardBg,
    borderColor: Color = PrintEasyTheme.tokens.hairline,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(modifier = Modifier.padding(padding), content = content)
    }
}

/**
 * Standard workspace page header with crisp title, subtitle, and optional right actions.
 */
@Composable
fun PageHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    badge: (@Composable () -> Unit)? = null,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val t = PrintEasyTheme.tokens
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                badge?.invoke()
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = t.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (actions != null) {
            Spacer(Modifier.width(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = actions,
            )
        }
    }
}

/**
 * Compact tinted status pill with optional live dot or icon.
 */
@Composable
fun StatusPill(
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    dotColor: Color? = null,
    icon: ImageVector? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (dotColor != null) {
                Box(Modifier.size(6.dp).background(dotColor, CircleShape))
            } else if (icon != null) {
                Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(12.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}

/**
 * Crisp KPI metric card for the Dashboard overview.
 */
@Composable
fun KpiMetricCard(
    title: String,
    value: String,
    caption: String,
    icon: ImageVector,
    tint: Color,
    softBg: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Surface(
        modifier = modifier
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = RoundedCornerShape(14.dp),
        color = if (isHovered && onClick != null) t.cardHover else t.cardBg,
        border = BorderStroke(1.dp, if (isHovered && onClick != null) t.borderStrong else t.hairline),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = t.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier.size(30.dp).background(softBg, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    value,
                    style = MaterialTheme.typography.headlineMedium.tabular(),
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Interactive quick-action tile used on Dashboard right column.
 */
@Composable
fun QuickActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    softBg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    Surface(
        modifier = modifier
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (isHovered) t.cardHover else t.subtleBg,
        border = BorderStroke(1.dp, if (isHovered) t.borderStrong else t.hairline),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier.size(32.dp).background(softBg, RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(17.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = t.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * Clean centered empty state with soft icon frame and optional action button.
 */
@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val t = PrintEasyTheme.tokens
    Column(
        modifier = modifier.fillMaxWidth().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(t.elevatedBg, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = t.textMuted,
        )
        if (action != null) {
            Spacer(Modifier.height(14.dp))
            action()
        }
    }
}

/**
 * Reusable hover-reactive row container with hairline selection ring.
 */
@Composable
fun HoverableRowSurface(
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        selected -> t.brandSoft
        isHovered -> t.cardHover
        else -> t.subtleBg.copy(alpha = if (t.isDark) 0.55f else 0.7f)
    }
    val border = when {
        selected -> t.brand.copy(alpha = 0.5f)
        isHovered -> t.borderStrong
        else -> t.hairline
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

/**
 * Maps an order status string to semantic colors + clean display label.
 */
@Composable
fun orderStatusStyle(status: String): Triple<String, Color, Color> {
    val t = PrintEasyTheme.tokens
    return when (status.lowercase(Locale.ROOT)) {
        "requested", "pending" -> Triple("Pending", t.warningSoft, t.warning)
        "quoted" -> Triple("Quoted", t.purpleSoft, t.purple)
        "printing" -> Triple("Printing", t.brandSoft, t.brand)
        "ready_for_pickup", "ready" -> Triple("Ready", t.tealSoft, t.teal)
        "completed" -> Triple("Completed", t.successSoft, t.success)
        "cancelled" -> Triple("Cancelled", t.dangerSoft, t.danger)
        else -> Triple(status.replaceFirstChar { it.uppercase() }, t.elevatedBg, t.textSecondary)
    }
}

fun copyTextToClipboard(text: String): Boolean = runCatching {
    val selection = StringSelection(text)
    Toolkit.getDefaultToolkit().systemClipboard.setContents(selection, selection)
    true
}.getOrDefault(false)

fun formatCompactTime(ts: Long): String =
    SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))

fun formatRelativeDateTime(ts: Long): String {
    val now = System.currentTimeMillis()
    val diffMins = ((now - ts) / 60_000L).coerceAtLeast(0)
    return when {
        diffMins < 1 -> "Just now"
        diffMins < 60 -> "${diffMins}m ago"
        diffMins < 1440 -> "${diffMins / 60}h ago"
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(ts))
    }
}
