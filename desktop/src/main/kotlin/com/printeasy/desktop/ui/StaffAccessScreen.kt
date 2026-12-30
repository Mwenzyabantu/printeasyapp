package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.StaffMemberPrivilegeProfile
import com.printeasy.desktop.data.StaffPrivilege

/**
 * Elevated Owner-only Staff Privilege matrix.
 * Staff accounts see a locked view and can never modify their own or others' privileges.
 */
@Composable
fun StaffAccessScreen(
    isOwner: Boolean,
    profiles: List<StaffMemberPrivilegeProfile>,
    onUpdateProfile: (StaffMemberPrivilegeProfile) -> Unit,
) {
    val t = PrintEasyTheme.tokens

    if (!isOwner) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            DesktopCard(padding = 32.dp) {
                EmptyStateView(
                    icon = Icons.Rounded.Lock,
                    title = "Owner-Only Setting",
                    message = "Only the Shop Owner can grant full access or adjust individual staff privileges.",
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            PageHeader(
                title = "Staff Privileges",
                subtitle = "Staff share the same clean workspace as the Owner. Grant full access or toggle individual tools below.",
                badge = {
                    StatusPill(
                        label = "${profiles.size} profile${if (profiles.size == 1) "" else "s"}",
                        containerColor = t.brandSoft,
                        contentColor = t.brand,
                    )
                },
            )
        }
        items(profiles, key = { it.staffId }) { profile ->
            DesktopCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).background(if (profile.fullOwnerAccess) t.successSoft else t.brandSoft, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (profile.fullOwnerAccess) Icons.Rounded.AdminPanelSettings else Icons.Rounded.Person,
                                contentDescription = null,
                                tint = if (profile.fullOwnerAccess) t.success else t.brand,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(profile.displayName, style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                                StatusPill(
                                    label = if (profile.fullOwnerAccess) "Full Access" else "${profile.privileges.size} tools enabled",
                                    containerColor = if (profile.fullOwnerAccess) t.successSoft else t.elevatedBg,
                                    contentColor = if (profile.fullOwnerAccess) t.success else t.textSecondary,
                                )
                            }
                            Text(profile.email.ifBlank { "Counter staff account" }, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Full Owner Access", style = MaterialTheme.typography.labelMedium, color = t.textSecondary)
                            Switch(
                                checked = profile.fullOwnerAccess,
                                onCheckedChange = { enabled ->
                                    onUpdateProfile(profile.copy(fullOwnerAccess = enabled))
                                },
                            )
                        }
                    }

                    if (!profile.fullOwnerAccess) {
                        HorizontalDivider(color = t.hairline)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StaffPrivilege.entries.forEach { priv ->
                                val enabled = priv in profile.privileges
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (enabled) t.brandSoft.copy(alpha = if (t.isDark) 0.4f else 0.55f) else t.subtleBg,
                                    border = BorderStroke(1.dp, if (enabled) t.brand.copy(alpha = 0.25f) else t.hairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            val next = if (enabled) profile.privileges - priv else profile.privileges + priv
                                            onUpdateProfile(profile.copy(privileges = next))
                                        },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = enabled,
                                            onCheckedChange = { checked ->
                                                val next = if (checked) profile.privileges + priv else profile.privileges - priv
                                                onUpdateProfile(profile.copy(privileges = next))
                                            },
                                        )
                                        Column {
                                            Text(priv.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.textPrimary)
                                            Text(priv.description, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
