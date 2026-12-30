package com.printeasy.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.data.StaffMemberPrivilegeProfile
import com.printeasy.desktop.data.StaffPrivilege

/**
 * Owner-only Staff Privilege matrix.
 * Staff accounts see a locked view and can never modify their own or others' privileges.
 */
@Composable
fun StaffAccessScreen(
    isOwner: Boolean,
    profiles: List<StaffMemberPrivilegeProfile>,
    onUpdateProfile: (StaffMemberPrivilegeProfile) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    if (!isOwner) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(shape = RoundedCornerShape(16.dp), color = cs.surface) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = cs.primary)
                    Text("Owner-Only Setting", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "Only the Shop Owner can grant full access or adjust staff privileges.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("Staff Privileges", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            Text(
                "Staff share the same clean interface as the Shop Owner. Grant full access or toggle individual tools below.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        items(profiles, key = { it.staffId }) { profile ->
            Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text(profile.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(profile.email.ifBlank { "Counter staff account" }, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Full Owner Access", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = profile.fullOwnerAccess,
                                onCheckedChange = { enabled ->
                                    onUpdateProfile(profile.copy(fullOwnerAccess = enabled))
                                },
                            )
                        }
                    }
                    if (!profile.fullOwnerAccess) {
                        HorizontalDivider()
                        StaffPrivilege.entries.forEach { priv ->
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = priv in profile.privileges,
                                    onCheckedChange = { checked ->
                                        val next = if (checked) profile.privileges + priv else profile.privileges - priv
                                        onUpdateProfile(profile.copy(privileges = next))
                                    },
                                )
                                Column {
                                    Text(priv.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                                    Text(priv.description, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
