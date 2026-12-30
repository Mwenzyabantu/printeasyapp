package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * Profile & Settings modal shown when tapping the profile icon in Owner or Founder mode.
 * Keeps role switching intentionally tucked inside Profile & Settings instead of
 * bouncing users straight to Customer mode from the app bar.
 */
@Composable
fun AccountProfileDialog(
    displayName: String,
    email: String,
    roleLabel: String,
    shopName: String? = null,
    shopCode: String? = null,
    darkStyle: Boolean = false,
    onDismiss: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onRefreshNetwork: (() -> Unit)? = null,
    onOpenFeedback: (() -> Unit)? = null,
    onSwitchToCustomer: () -> Unit,
    onSignOut: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val containerColor = if (darkStyle) Color(0xFF141821) else cs.surface
    val cardColor = if (darkStyle) Color(0xFF1C2230) else cs.surfaceVariant.copy(alpha = 0.45f)
    val primaryText = if (darkStyle) Color(0xFFF3F6FC) else cs.onSurface
    val secondaryText = if (darkStyle) Color(0xFF9AA6BD) else cs.onSurfaceVariant
    val borderColor = if (darkStyle) Color(0xFF2B3447) else cs.outlineVariant.copy(alpha = 0.7f)
    val accentColor = if (darkStyle) Color(0xFFF5B749) else cs.primary
    val accentContainer = if (darkStyle) Color(0x33F5B749) else cs.primaryContainer
    val onAccentContainer = if (darkStyle) Color(0xFFF5B749) else cs.onPrimaryContainer

    val initial = (displayName.ifBlank { email }.ifBlank { "P" })
        .trim()
        .first()
        .uppercaseChar()
        .toString()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("account_profile_dialog"),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Profile & Settings",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = primaryText,
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("profile_dialog_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close profile",
                            tint = secondaryText,
                        )
                    }
                }

                // Account Summary Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardColor,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(accentContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (initial.isNotBlank()) {
                                Text(
                                    text = initial,
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = onAccentContainer,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = onAccentContainer,
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = displayName.ifBlank { "Print Easy User" },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = primaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (email.isNotBlank()) {
                                Text(
                                    text = email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = secondaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = accentContainer,
                                ) {
                                    Text(
                                        text = roleLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = onAccentContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                                if (!shopCode.isNullOrBlank()) {
                                    Text(
                                        text = "Code: $shopCode",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = secondaryText,
                                    )
                                }
                            }
                        }
                    }
                }

                if (!shopName.isNullOrBlank()) {
                    Text(
                        text = "Active shop: $shopName",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryText,
                    )
                }

                // Settings & Quick Actions
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (onOpenSettings != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenSettings()
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, borderColor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_shop_settings_button"),
                        ) {
                            Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Shop Settings & Pricing", modifier = Modifier.weight(1f))
                        }
                    }

                    if (onRefreshNetwork != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onRefreshNetwork()
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, borderColor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_refresh_network_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Refresh Network Address", modifier = Modifier.weight(1f))
                        }
                    }

                    if (onOpenFeedback != null) {
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onOpenFeedback()
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, borderColor),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = primaryText),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("profile_feedback_button"),
                        ) {
                            Icon(Icons.Rounded.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Message Founder Support", modifier = Modifier.weight(1f))
                        }
                    }
                }

                HorizontalDivider(color = borderColor)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Need to print somewhere else?",
                        style = MaterialTheme.typography.labelSmall,
                        color = secondaryText,
                    )
                    Button(
                        onClick = {
                            onDismiss()
                            onSwitchToCustomer()
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = if (darkStyle) Color(0xFF141821) else cs.onPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_login_as_customer_button"),
                    ) {
                        Icon(Icons.Rounded.ShoppingBag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Log in as Customer", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onSignOut()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("profile_sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
