package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.OrderEntity
import com.example.data.OrderMessageEntity
import com.example.domain.OrderStatus
import com.example.domain.PricingEngine
import com.example.domain.SubscriptionPlan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun QuoteOrderDialog(
    order: OrderEntity,
    onDismiss: () -> Unit,
    onSendQuote: (amount: Double, eta: String, note: String) -> Unit,
) {
    var amount by remember(order.id) { mutableStateOf("%.2f".format(order.total)) }
    var eta by remember(order.id) { mutableStateOf(order.quoteEta.ifBlank { "20 mins" }) }
    var note by remember(order.id) { mutableStateOf("") }

    PrintEasyModalSheet(
        title = "Send Quote · #${order.pickupCode}",
        subtitle = "${order.fileName} · ${order.totalPages}p × ${order.copies} (${order.customerName})",
        icon = Icons.Rounded.ReceiptLong,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        val parsed = amount.toDoubleOrNull() ?: order.total
                        onSendQuote(parsed, eta, note)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) { Text("Send Quote") }
            }
        },
    ) {
        ModalSectionCard(title = "Price & Timing") {
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Final Amount (K)") },
                prefix = { Text("K") },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = eta,
                onValueChange = { eta = it },
                label = { Text("Estimated Ready Time") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Message to customer") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun VerifyPickupDialog(
    order: OrderEntity,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val sc = LocalStatusColors.current

    PrintEasyModalSheet(
        title = "Verify Pickup Code",
        subtitle = "Ask ${order.customerName} for the 4-digit code to release ${order.fileName}.",
        icon = Icons.Rounded.Verified,
        accentColor = sc.online,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        if (input == order.pickupCode) {
                            onVerified()
                            onDismiss()
                        } else {
                            error = "Code doesn't match. Please double-check."
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) { Text("Verify & Complete") }
            }
        },
    ) {
        ModalSectionCard(title = "Collect ${PricingEngine.formatKwacha(order.total)}") {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it.filter { c -> c.isDigit() }.take(4)
                    error = null
                },
                label = { Text("4-Digit Pickup Code") },
                isError = error != null,
                supportingText = error?.let { msg -> { Text(msg) } },
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun OrderChatDialog(
    order: OrderEntity,
    messages: List<OrderMessageEntity>,
    senderRole: String,
    senderName: String,
    connectionLabel: String = "",
    onDismiss: () -> Unit,
    onSendMessage: (String) -> Unit,
) {
    var draft by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val sub = buildString {
        append("${order.customerName} · ${order.fileName}")
        if (connectionLabel.isNotBlank()) append(" · $connectionLabel")
    }

    val isChatClosed = OrderStatus.fromKey(order.status) in listOf(OrderStatus.COMPLETED, OrderStatus.CANCELLED)

    PrintEasyModalSheet(
        title = "Order Chat · #${order.pickupCode}",
        subtitle = sub,
        icon = Icons.AutoMirrored.Rounded.Chat,
        onDismiss = onDismiss,
        scrollable = false,
        footer = {
            if (isChatClosed) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("order_chat_closed_banner"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (OrderStatus.fromKey(order.status) == OrderStatus.COMPLETED) {
                            "Chat closed after collection/delivery."
                        } else {
                            "Chat closed because this order was cancelled."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(1000) },
                        placeholder = { Text("Write a message…") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("order_chat_input"),
                    )
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                onSendMessage(draft.trim())
                                draft = ""
                            }
                        },
                        modifier = Modifier.testTag("order_chat_send_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send as $senderName",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        },
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 180.dp, max = 340.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (messages.isEmpty()) {
                item {
                    Text(
                        text = "No messages yet. Ask about paper type, page ranges, or pickup timing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderRole == senderRole
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isMine) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = msg.senderName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = timeFmt.format(Date(msg.createdAtMillis)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = msg.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CustomerOrderDetailDialog(
    order: OrderEntity,
    messageCount: Int,
    onDismiss: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenShop: () -> Unit,
    onCancelOrder: () -> Unit,
    onRaiseDispute: ((reason: String) -> Unit)? = null,
) {
    val status = OrderStatus.fromKey(order.status)
    val canCancel = status == OrderStatus.REQUESTED || status == OrderStatus.QUOTED
    val canDispute = onRaiseDispute != null && status != OrderStatus.CANCELLED
    val sc = LocalStatusColors.current
    var showCancelConfirm by remember { mutableStateOf(false) }
    var showDisputeForm by remember { mutableStateOf(false) }
    var disputeReason by remember { mutableStateOf("") }

    val sourceText = when (order.source) {
        "lan" -> "Shop Wi-Fi (0 data)"
        "online", "web" -> "Online Mode"
        else -> "Counter"
    }
    val statusTint = when (status) {
        OrderStatus.COMPLETED, OrderStatus.READY_FOR_PICKUP -> sc.online
        OrderStatus.CANCELLED, OrderStatus.DISPUTED -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

    PrintEasyModalSheet(
        title = "Order #${order.pickupCode}",
        subtitle = "${order.shopName.ifBlank { "Print Shop" }} · $sourceText",
        icon = Icons.Rounded.ReceiptLong,
        accentColor = statusTint,
        onDismiss = onDismiss,
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onOpenShop,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp),
                    ) { Text("View Shop") }
                    Button(
                        onClick = onOpenChat,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1.3f).height(48.dp).testTag("customer_order_chat_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(if (messageCount > 0) "Chat ($messageCount)" else "Chat")
                    }
                }
                if (canCancel) {
                    if (showCancelConfirm) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showCancelConfirm = false },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp),
                            ) { Text("Keep Order") }
                            Button(
                                onClick = {
                                    showCancelConfirm = false
                                    onCancelOrder()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("confirm_cancel_order_button"),
                            ) { Text("Yes, Cancel") }
                        }
                    } else {
                        OutlinedButton(
                            onClick = { showCancelConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("customer_cancel_order_button"),
                        ) { Text("Cancel Order", color = MaterialTheme.colorScheme.error) }
                    }
                }
                if (canDispute && !showDisputeForm) {
                    OutlinedButton(
                        onClick = { showDisputeForm = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("customer_raise_dispute_button"),
                    ) { Text("Report Issue / Raise Dispute") }
                }
            }
        },
    ) {
        ModalSectionCard(title = order.fileName) {
            Text(
                text = "Status: ${status.label}" + if (order.folderTag.isNotBlank()) " · Shelf ${order.folderTag}" else "",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = statusTint,
            )
            if (status == OrderStatus.QUOTED) {
                Text(
                    text = "Quote ready! Review the price and message the shop before confirming if you have any questions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = "${order.totalPages}p (${order.bwPages} B&W / ${order.colorPages} Color) × ${order.copies}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (order.finishingSummary.isNotBlank()) {
                Text(
                    text = "Finishing: ${order.finishingSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Total: ${PricingEngine.formatKwacha(order.total)} · ${if (order.paymentStatus == "paid") "Paid" else "Unpaid"}",
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            )
            if (order.quoteNote.isNotBlank()) {
                Text(
                    text = "Note: ${order.quoteNote}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (showDisputeForm && onRaiseDispute != null) {
            ModalSectionCard(title = "Report Issue to Founder") {
                OutlinedTextField(
                    value = disputeReason,
                    onValueChange = { disputeReason = it.take(500) },
                    label = { Text("Describe the issue") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("dispute_reason_input"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { showDisputeForm = false }, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text("Cancel")
                    }
                    Button(
                        enabled = disputeReason.isNotBlank(),
                        onClick = {
                            onRaiseDispute(disputeReason.trim())
                            disputeReason = ""
                            showDisputeForm = false
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("submit_dispute_button"),
                    ) { Text("Submit") }
                }
            }
        }
    }
}

@Composable
fun RateOrderDialog(
    order: OrderEntity,
    onDismiss: () -> Unit,
    onSubmit: (rating: Int, comment: String) -> Unit,
) {
    var stars by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    PrintEasyModalSheet(
        title = "Rate ${order.shopName}",
        subtitle = "Share quick feedback on #${order.pickupCode}.",
        icon = Icons.Rounded.Star,
        accentColor = Color(0xFFF59E0B),
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        onSubmit(stars, comment)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) { Text("Submit Review") }
            }
        },
    ) {
        ModalSectionCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                for (i in 1..5) {
                    IconButton(onClick = { stars = i }) {
                        Icon(
                            imageVector = if (i <= stars) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "$i stars",
                            tint = if (i <= stars) Color(0xFFF59E0B) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            }
            OutlinedTextField(
                value = comment,
                onValueChange = { comment = it },
                label = { Text("Comment (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun AddPartnerShopDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, location: String, bw: Double, color: Double, plan: SubscriptionPlan) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var bw by remember { mutableStateOf("1.50") }
    var color by remember { mutableStateOf("5.00") }
    var plan by remember { mutableStateOf(SubscriptionPlan.PRO) }

    PrintEasyModalSheet(
        title = "Onboard Partner Shop",
        subtitle = "Add a new Print Easy partner storefront.",
        icon = Icons.Rounded.Storefront,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text("Cancel") }
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onAdd(
                            name,
                            location,
                            bw.toDoubleOrNull() ?: 1.5,
                            color.toDoubleOrNull() ?: 5.0,
                            plan,
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) { Text("Add Shop") }
            }
        },
    ) {
        ModalSectionCard(title = "Shop Profile") {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Shop Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("partner_name_input"),
            )
            OutlinedTextField(
                value = location,
                onValueChange = { location = it },
                label = { Text("Location / Area") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ModalSectionCard(title = "Base Rates & Plan") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bw,
                    onValueChange = { bw = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("B&W (K)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = color,
                    onValueChange = { color = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Color (K)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SubscriptionPlan.entries.forEach { entry ->
                    FilterChip(
                        selected = plan == entry,
                        onClick = { plan = entry },
                        label = { Text(entry.label) },
                    )
                }
            }
        }
    }
}
