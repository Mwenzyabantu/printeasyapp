package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.firebase.FeedbackMessageDto
import com.example.firebase.FeedbackThreadDto
import com.example.firebase.FounderJoinRequestDto
import com.example.firebase.PublicShopDirectoryItem
import com.example.ui.components.FeedbackMessageBubble
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FounderThemeColors(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val border: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val accent: Color,
    val onAccent: Color,
    val cyan: Color,
    val green: Color,
    val amber: Color,
    val rose: Color,
) {
    companion object {
        fun of(isDark: Boolean): FounderThemeColors = if (isDark) {
            FounderThemeColors(
                isDark = true,
                bg = Color(0xFF0B1120),
                surface = Color(0xFF151E32),
                border = Color(0xFF26334D),
                textPrimary = Color(0xFFF3F6FC),
                textMuted = Color(0xFF94A3B8),
                accent = Color(0xFFF59E0B),
                onAccent = Color(0xFF0B1120),
                cyan = Color(0xFF22D3EE),
                green = Color(0xFF10B981),
                amber = Color(0xFFF59E0B),
                rose = Color(0xFFFB7185),
            )
        } else {
            FounderThemeColors(
                isDark = false,
                bg = Color(0xFFF8FAFC),
                surface = Color(0xFFFFFFFF),
                border = Color(0xFFE2E8F0),
                textPrimary = Color(0xFF0F172A),
                textMuted = Color(0xFF64748B),
                accent = Color(0xFFD97706),
                onAccent = Color(0xFFFFFFFF),
                cyan = Color(0xFF0284C7),
                green = Color(0xFF059669),
                amber = Color(0xFFD97706),
                rose = Color(0xFFE11D48),
            )
        }
    }
}

@Composable
fun FounderKpiCard(
    colors: FounderThemeColors,
    title: String,
    value: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = accent)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        }
    }
}

@Composable
fun FounderCard(
    colors: FounderThemeColors,
    title: String,
    borderColor: Color = colors.border,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val body: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            content()
        }
    }
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(),
        ) { body() }
    } else {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth(),
        ) { body() }
    }
}

/**
 * Privacy-safe Shop Details modal for Founders.
 * Displays ONLY public/operational metadata (location, contact, hours, pricing summary, verification, trial/sub).
 * Deliberately excludes revenue, profits, expenses, customer count, and order count.
 */
@Composable
fun FounderSafeShopDetailsDialog(
    shop: PublicShopDirectoryItem,
    colors: FounderThemeColors,
    onDismiss: () -> Unit,
    onToggleVerify: () -> Unit,
    onToggleSuspend: () -> Unit,
    onGrantTrialDays: (Int) -> Unit,
    onActivatePaidMonth: () -> Unit,
) {
    var customDaysInput by remember { mutableStateOf("14") }
    val daysLeft = shop.daysUntilExpiry()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, if (shop.isVerified) colors.green else colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .testTag("founder_safe_shop_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(shop.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        if (shop.isVerified) {
                            Icon(Icons.Rounded.Verified, contentDescription = "Verified shop", tint = colors.green, modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close details", tint = colors.textMuted)
                    }
                }

                Text(
                    text = "Safe directory profile — private shop orders, revenue, profits, expenses, and customer counts are hidden.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted,
                )

                HorizontalDivider(color = colors.border)

                SafeInfoRow(colors, "Shop Code", "#${shop.shopCode}")
                SafeInfoRow(colors, "Location", shop.landmarkDirections.ifBlank { shop.location }.ifBlank { "Not set" })
                SafeInfoRow(colors, "Phone / WhatsApp", listOf(shop.phone, shop.whatsapp).filter { it.isNotBlank() }.distinct().joinToString(" · ").ifBlank { "Not provided" })
                SafeInfoRow(colors, "Hours", shop.openingHours.ifBlank { "Standard hours" })
                SafeInfoRow(
                    colors,
                    "Pricing Summary",
                    "B&W K${fmtFounderNum(shop.priceBw)} · Color K${fmtFounderNum(shop.priceColor)} · Staple K${fmtFounderNum(shop.staplePrice)} · Bind K${fmtFounderNum(shop.bindingPrice)}",
                )
                SafeInfoRow(colors, "Verification", if (shop.isVerified) "Verified" else "Unverified")
                SafeInfoRow(colors, "Moderation", shop.moderationStatus.uppercase())
                SafeInfoRow(
                    colors,
                    "Subscription",
                    "${shop.planKey.uppercase()} (${shop.subscriptionStatus.uppercase()})" +
                        if (shop.subscriptionExpiresAtMillis > 0L) {
                            " · until ${fmtFounderDate(shop.subscriptionExpiresAtMillis)}" +
                                (daysLeft?.let { if (it < 0) " (${-it}d overdue)" else " (${it}d left)" }.orEmpty())
                        } else "",
                )
                SafeInfoRow(colors, "Visible to Customers", if (shop.isVisibleToCustomers()) "YES" else "NO (requires Verified + Active/Trial + Not Suspended)")
                SafeInfoRow(colors, "Web URL", shop.onlineUrl())

                HorizontalDivider(color = colors.border)

                Text("Grant Free Trial", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onGrantTrialDays(7) }, border = BorderStroke(1.dp, colors.cyan), modifier = Modifier.weight(1f)) {
                        Text("7d Trial", color = colors.cyan, style = MaterialTheme.typography.labelSmall)
                    }
                    OutlinedButton(onClick = { onGrantTrialDays(30) }, border = BorderStroke(1.dp, colors.cyan), modifier = Modifier.weight(1f)) {
                        Text("30d Trial", color = colors.cyan, style = MaterialTheme.typography.labelSmall)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customDaysInput,
                        onValueChange = { customDaysInput = it.filter(Char::isDigit).take(3) },
                        label = { Text("Custom days") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val d = customDaysInput.toIntOrNull()?.coerceIn(1, 365) ?: 14
                            onGrantTrialDays(d)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.cyan, contentColor = Color(0xFF082F49)),
                        modifier = Modifier.height(48.dp),
                    ) { Text("Apply") }
                }

                Button(
                    onClick = onActivatePaidMonth,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text("Activate Paid Subscription (30 days)", fontWeight = FontWeight.Bold) }

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onToggleVerify,
                        border = BorderStroke(1.dp, if (shop.isVerified) colors.green else colors.border),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(if (shop.isVerified) "Unverify" else "Verify Shop", color = if (shop.isVerified) colors.green else colors.textPrimary)
                    }
                    OutlinedButton(
                        onClick = onToggleSuspend,
                        border = BorderStroke(1.dp, if (shop.moderationStatus == "suspended") colors.green else colors.rose),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) {
                        Text(
                            if (shop.moderationStatus == "suspended") "Restore" else "Suspend",
                            color = if (shop.moderationStatus == "suspended") colors.green else colors.rose,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeInfoRow(colors: FounderThemeColors, label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        Text(value, style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun FounderTeamRequestCard(
    req: FounderJoinRequestDto,
    colors: FounderThemeColors,
    onReview: (approve: Boolean, note: String) -> Unit,
    onEmailApplicant: () -> Unit,
) {
    var note by remember { mutableStateOf("") }
    val statusColor = when (req.status) {
        "approved" -> colors.green
        "rejected" -> colors.rose
        else -> colors.amber
    }
    FounderCard(colors, req.requesterName.ifBlank { req.requesterEmail }, borderColor = if (req.status == "pending") colors.amber else colors.border) {
        Text("Email: ${req.requesterEmail}", color = colors.textPrimary, style = MaterialTheme.typography.bodySmall)
        Text("Account ID: ${req.requesterUid.take(18)}...", color = colors.textMuted, style = MaterialTheme.typography.labelSmall)
        if (req.reason.isNotBlank()) Text("Reason: ${req.reason}", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
        Text("Status: ${req.status.uppercase()}", color = statusColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)

        if (req.status == "pending") {
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Decision note (optional)") },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.border,
                    focusedLabelColor = colors.accent,
                    unfocusedLabelColor = colors.textMuted,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onReview(false, note) },
                    border = BorderStroke(1.dp, colors.rose),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text("Reject", color = colors.rose) }
                Button(
                    onClick = { onReview(true, note) },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Approve")
                }
            }
        } else {
            OutlinedButton(
                onClick = onEmailApplicant,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) {
                Icon(Icons.Rounded.Email, contentDescription = null, tint = colors.accent, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Send Business Email Notice", color = colors.textPrimary)
            }
        }
    }
}

@Composable
fun FounderFeedbackDetailDialog(
    thread: FeedbackThreadDto,
    messages: List<FeedbackMessageDto>,
    colors: FounderThemeColors,
    onDismiss: () -> Unit,
    onSendReply: (String) -> Unit,
    onEmailUser: () -> Unit,
) {
    var replyText by remember { mutableStateOf("") }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("founder_feedback_detail_dialog"),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(thread.senderName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text(
                            "${thread.senderRole.uppercase()}" +
                                (if (thread.shopName.isNotBlank()) " · ${thread.shopName}" else "") +
                                (if (thread.senderEmail.isNotBlank()) " · ${thread.senderEmail}" else ""),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted,
                        )
                    }
                    if (thread.senderEmail.isNotBlank()) {
                        IconButton(onClick = onEmailUser) {
                            Icon(Icons.Rounded.Email, contentDescription = "Email user", tint = colors.accent)
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close thread", tint = colors.textMuted)
                    }
                }
                HorizontalDivider(color = colors.border)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp, max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (messages.isEmpty()) {
                        Text("No messages in this thread yet.", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                    } else {
                        messages.forEach { msg ->
                            FeedbackMessageBubble(
                                msg = msg,
                                isMine = msg.senderRole == "founder",
                                timeText = msg.createdAt?.seconds?.let { fmtFounderTime(it * 1000L) }.orEmpty(),
                                darkTheme = colors.isDark,
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = { Text("Write reply to user...") },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary,
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.border,
                        ),
                        maxLines = 3,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            if (replyText.isNotBlank()) {
                                onSendReply(replyText.trim())
                                replyText = ""
                            }
                        },
                        modifier = Modifier.testTag("founder_feedback_send_button"),
                    ) {
                        Icon(Icons.Rounded.Send, contentDescription = "Send reply", tint = colors.accent)
                    }
                }
            }
        }
    }
}

fun fmtFounderNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.2f", v)

fun fmtFounderDate(millis: Long): String =
    runCatching { SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(millis)) }.getOrDefault("")

fun fmtFounderTime(millis: Long): String =
    runCatching { SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(millis)) }.getOrDefault("")
