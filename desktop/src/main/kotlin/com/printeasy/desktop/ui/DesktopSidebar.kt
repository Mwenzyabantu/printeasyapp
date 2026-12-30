package com.printeasy.desktop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Hybrid collapsible grouped sidebar inspired by Linear & Arc.
 * Animates smoothly between 232.dp (expanded) and 64.dp (icon rail).
 */
@Composable
fun DesktopSidebar(
    visibleTabs: List<DesktopTab>,
    selectedTab: DesktopTab,
    onSelectTab: (DesktopTab) -> Unit,
    collapsed: Boolean,
    onToggleCollapse: () -> Unit,
    ordersBadgeCount: Int,
    filesBadgeCount: Int,
    activeAgentsCount: Int,
    themePreference: ThemePreference,
    onCycleTheme: () -> Unit,
    onOpenCommandPalette: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val sidebarWidth by animateDpAsState(
        targetValue = if (collapsed) 64.dp else 228.dp,
        animationSpec = tween(durationMillis = 180),
        label = "sidebarWidth",
    )

    val sections = remember(visibleTabs) {
        val ordered = listOf("Overview", "Operations", "AI & Team", "System")
        ordered.mapNotNull { sec ->
            val items = visibleTabs.filter { it.section == sec }
            if (items.isEmpty()) null else sec to items
        }
    }

    Surface(
        color = t.sidebarBg,
        modifier = Modifier.width(sidebarWidth).fillMaxHeight(),
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = if (collapsed) 8.dp else 10.dp, vertical = 10.dp),
            ) {
                // Command search bar trigger
                val searchHover = remember { MutableInteractionSource() }
                val isSearchHovered by searchHover.collectIsHoveredAsState()
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSearchHovered) t.cardBg else t.cardBg.copy(alpha = if (t.isDark) 0.5f else 0.72f),
                    border = BorderStroke(1.dp, if (isSearchHovered) t.borderStrong else t.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .hoverable(searchHover)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable(onClick = onOpenCommandPalette),
                ) {
                    if (collapsed) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Search, contentDescription = "Command palette", tint = t.textMuted, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(15.dp))
                            Text(
                                "Search…",
                                style = MaterialTheme.typography.bodySmall,
                                color = t.textMuted,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            Text(
                                "Ctrl+K",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp).mono(),
                                color = t.textMuted,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Grouped navigation list
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    sections.forEach { (sectionLabel, items) ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            if (!collapsed) {
                                Text(
                                    sectionLabel.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                    ),
                                    color = t.textMuted,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
                                )
                            } else {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 2.dp)
                                        .height(1.dp)
                                        .background(t.hairline.copy(alpha = 0.7f)),
                                )
                            }

                            items.forEach { tab ->
                                val badge = when (tab) {
                                    DesktopTab.QUEUE -> ordersBadgeCount.takeIf { it > 0 }
                                    DesktopTab.FILES -> filesBadgeCount.takeIf { it > 0 }
                                    DesktopTab.COPILOT -> activeAgentsCount.takeIf { it > 0 }
                                    else -> null
                                }
                                SidebarNavItem(
                                    icon = tabIcon(tab),
                                    label = tab.label,
                                    selected = selectedTab == tab,
                                    collapsed = collapsed,
                                    badgeCount = badge,
                                    onClick = { onSelectTab(tab) },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = t.hairline)
                Spacer(Modifier.height(8.dp))

                // Footer controls: Theme mode cycle + Collapse/Expand
                val themeIcon = when (themePreference) {
                    ThemePreference.SYSTEM -> Icons.Rounded.BrightnessAuto
                    ThemePreference.LIGHT -> Icons.Rounded.LightMode
                    ThemePreference.DARK -> Icons.Rounded.DarkMode
                }
                SidebarFooterButton(
                    icon = themeIcon,
                    label = "Theme: ${themePreference.label}",
                    collapsed = collapsed,
                    onClick = onCycleTheme,
                )
                Spacer(Modifier.height(3.dp))
                SidebarFooterButton(
                    icon = if (collapsed) Icons.Rounded.ChevronRight else Icons.Rounded.ChevronLeft,
                    label = "Collapse sidebar",
                    collapsed = collapsed,
                    onClick = onToggleCollapse,
                )
            }

            // Crisp right hairline divider
            Box(Modifier.width(1.dp).fillMaxHeight().background(t.hairline))
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    collapsed: Boolean,
    badgeCount: Int?,
    onClick: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    val bg = when {
        selected -> t.navActiveBg
        hovered -> t.navHoverBg
        else -> Color.Transparent
    }
    val border = if (selected) BorderStroke(1.dp, t.hairline) else null
    val iconColor = if (selected) t.navActiveText else if (hovered) t.textPrimary else t.textSecondary
    val textColor = if (selected) t.textPrimary else if (hovered) t.textPrimary else t.textSecondary

    Surface(
        shape = RoundedCornerShape(9.dp),
        color = bg,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
    ) {
        if (collapsed) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = iconColor, modifier = Modifier.size(18.dp))
                if (badgeCount != null && !selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 8.dp)
                            .size(6.dp)
                            .background(t.brand, RoundedCornerShape(999.dp)),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(16.dp)
                            .background(t.brand, RoundedCornerShape(999.dp)),
                    )
                }
                Icon(icon, contentDescription = label, tint = iconColor, modifier = Modifier.size(17.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (badgeCount != null) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (selected) t.brandSoft else t.elevatedBg,
                    ) {
                        Text(
                            badgeCount.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold).tabular(),
                            color = if (selected) t.brand else t.textMuted,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SidebarFooterButton(
    icon: ImageVector,
    label: String,
    collapsed: Boolean,
    onClick: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val interactionSource = remember { MutableInteractionSource() }
    val hovered by interactionSource.collectIsHoveredAsState()

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (hovered) t.navHoverBg else Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        if (collapsed) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = t.textMuted, modifier = Modifier.size(17.dp))
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(icon, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(16.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = t.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun tabIcon(tab: DesktopTab): ImageVector = when (tab) {
    DesktopTab.DASHBOARD -> Icons.Rounded.Dashboard
    DesktopTab.QUEUE -> Icons.AutoMirrored.Rounded.ListAlt
    DesktopTab.STUDIO -> Icons.Rounded.Description
    DesktopTab.FILES -> Icons.Rounded.Folder
    DesktopTab.SYNC -> Icons.Rounded.Sync
    DesktopTab.COPILOT -> Icons.Rounded.AutoAwesome
    DesktopTab.STAFF -> Icons.Rounded.AdminPanelSettings
    DesktopTab.PRINTERS -> Icons.Rounded.Print
    DesktopTab.AUDIT -> Icons.Rounded.History
}
