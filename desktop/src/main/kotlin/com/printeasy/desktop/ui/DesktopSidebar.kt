package com.printeasy.desktop.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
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
 * Calm, ChatGPT-minimalist sidebar: no loud section headers, no extra clutter.
 * Smoothly collapses between 196.dp and 54.dp icon rail.
 */
@Composable
fun DesktopSidebar(
    visibleTabs: List<DesktopTab>,
    selectedTab: DesktopTab,
    onSelectTab: (DesktopTab) -> Unit,
    collapsed: Boolean,
    ordersBadgeCount: Int,
) {
    val t = PrintEasyTheme.tokens
    val sidebarWidth by animateDpAsState(
        targetValue = if (collapsed) 54.dp else 196.dp,
        animationSpec = tween(durationMillis = 160),
        label = "sidebarWidth",
    )

    val mainTabs = remember(visibleTabs) { visibleTabs.filter { it != DesktopTab.SETTINGS } }
    val showSettings = DesktopTab.SETTINGS in visibleTabs

    Surface(
        color = t.sidebarBg,
        modifier = Modifier.width(sidebarWidth).fillMaxHeight(),
    ) {
        Row(modifier = Modifier.fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = if (collapsed) 7.dp else 10.dp, vertical = 10.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    mainTabs.forEach { tab ->
                        val badge = if (tab == DesktopTab.QUEUE) ordersBadgeCount.takeIf { it > 0 } else null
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

                if (showSettings) {
                    Spacer(Modifier.height(6.dp))
                    SidebarNavItem(
                        icon = Icons.Rounded.Settings,
                        label = DesktopTab.SETTINGS.label,
                        selected = selectedTab == DesktopTab.SETTINGS,
                        collapsed = collapsed,
                        badgeCount = null,
                        onClick = { onSelectTab(DesktopTab.SETTINGS) },
                    )
                }
            }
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
    val iconColor = if (selected) t.brand else if (hovered) t.textPrimary else t.textSecondary
    val textColor = if (selected) t.textPrimary else if (hovered) t.textPrimary else t.textSecondary

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .hoverable(interactionSource)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        if (collapsed) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = iconColor, modifier = Modifier.size(18.dp))
                if (badgeCount != null && !selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 7.dp)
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
                Icon(icon, contentDescription = label, tint = iconColor, modifier = Modifier.size(17.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (badgeCount != null) {
                    Text(
                        badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold).tabular(),
                        color = t.brand,
                    )
                }
            }
        }
    }
}

private fun tabIcon(tab: DesktopTab): ImageVector = when (tab) {
    DesktopTab.DASHBOARD -> Icons.Rounded.Home
    DesktopTab.CUSTOMER_PRINT -> Icons.Rounded.Print
    DesktopTab.QUEUE -> Icons.AutoMirrored.Rounded.ListAlt
    DesktopTab.STUDIO -> Icons.Rounded.Description
    DesktopTab.FILES -> Icons.Rounded.Folder
    DesktopTab.SYNC -> Icons.Rounded.Sync
    DesktopTab.STAFF -> Icons.Rounded.AdminPanelSettings
    DesktopTab.FOUNDER_OVERVIEW -> Icons.Rounded.Insights
    DesktopTab.PRINTERS -> Icons.Rounded.Print
    DesktopTab.AUDIT -> Icons.Rounded.History
    DesktopTab.SETTINGS -> Icons.Rounded.Settings
}
