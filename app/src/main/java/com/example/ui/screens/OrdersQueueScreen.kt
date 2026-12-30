package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import android.graphics.BitmapFactory
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.OrderEntity
import com.example.domain.DeliveryMethod
import com.example.domain.NativePrintHelper
import com.example.domain.OrderStatus
import com.example.domain.PricingEngine
import com.example.ui.components.FolderTagDialog
import com.example.ui.components.ManualOrderDialog
import com.example.ui.components.OrderChatDialog
import com.example.ui.components.QuoteOrderDialog
import com.example.ui.components.VerifyPickupAndPayDialog
import com.example.ui.components.paymentMethodLabel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import com.example.viewmodel.ShopOwnerState
import com.example.viewmodel.ShopOwnerViewModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class QueueFilter(val label: String) {
    NEW("New"),
    PRINTING("Printing"),
    READY("Ready"),
    DELIVERING("Delivering"),
    DONE("Done"),
}

@Composable
fun OrdersQueueScreen(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    focusOrderId: String? = null,
    focusOpenFile: Boolean = false,
    focusHistory: Boolean = false,
    onFocusConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val statusColors = LocalStatusColors.current
    var filter by remember { mutableStateOf(QueueFilter.NEW) }
    var showManualDialog by remember { mutableStateOf(false) }
    var quoteTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var folderTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var verifyTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var chatTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var cancelTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var previewProofPath by remember { mutableStateOf<String?>(null) }
    var pendingProofOrderId by remember { mutableStateOf<String?>(null) }

    androidx.compose.runtime.LaunchedEffect(focusOrderId, focusHistory) {
        if (focusHistory) {
            filter = QueueFilter.DONE
            onFocusConsumed()
        } else if (!focusOrderId.isNullOrBlank()) {
            val match = state.orders.firstOrNull {
                it.id == focusOrderId || it.pickupCode.equals(focusOrderId, ignoreCase = true)
            }
            if (match != null) {
                filter = when (match.status) {
                    OrderStatus.REQUESTED.key, OrderStatus.QUOTED.key -> QueueFilter.NEW
                    OrderStatus.PRINTING.key -> QueueFilter.PRINTING
                    OrderStatus.READY_FOR_PICKUP.key -> QueueFilter.READY
                    OrderStatus.OUT_FOR_DELIVERY.key -> QueueFilter.DELIVERING
                    else -> QueueFilter.DONE
                }
                if (focusOpenFile && !match.filePath.isNullOrBlank()) {
                    val ok = NativePrintHelper.printFile(context, match.filePath, match.fileName.ifBlank { "Order_${match.pickupCode}" })
                    if (!ok) onMessage("Could not open file for #${match.pickupCode}.")
                } else {
                    onMessage("Opened order #${match.pickupCode} (${match.customerName.ifBlank { match.fileName }})")
                }
            } else {
                filter = QueueFilter.DONE
                onMessage("Switched to order history.")
            }
            onFocusConsumed()
        }
    }

    val proofPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val orderId = pendingProofOrderId
        pendingProofOrderId = null
        if (uri != null && orderId != null) {
            viewModel.attachProofPhoto(orderId, uri) { ok ->
                onMessage(if (ok) "Proof-of-print photo attached." else "Could not save proof photo.")
            }
        }
    }

    val counts = remember(state.orders) {
        mapOf(
            QueueFilter.NEW to state.orders.count { it.status == OrderStatus.REQUESTED.key || it.status == OrderStatus.QUOTED.key },
            QueueFilter.PRINTING to state.orders.count { it.status == OrderStatus.PRINTING.key },
            QueueFilter.READY to state.orders.count { it.status == OrderStatus.READY_FOR_PICKUP.key },
            QueueFilter.DELIVERING to state.orders.count { it.status == OrderStatus.OUT_FOR_DELIVERY.key },
            QueueFilter.DONE to state.orders.count { it.status == OrderStatus.COMPLETED.key || it.status == OrderStatus.CANCELLED.key || it.status == OrderStatus.DISPUTED.key },
        )
    }

    val visibleOrders = remember(state.orders, filter) {
        when (filter) {
            QueueFilter.NEW -> state.orders.filter { it.status == OrderStatus.REQUESTED.key || it.status == OrderStatus.QUOTED.key }
            QueueFilter.PRINTING -> state.orders.filter { it.status == OrderStatus.PRINTING.key }
            QueueFilter.READY -> state.orders.filter { it.status == OrderStatus.READY_FOR_PICKUP.key }
            QueueFilter.DELIVERING -> state.orders.filter { it.status == OrderStatus.OUT_FOR_DELIVERY.key }
            QueueFilter.DONE -> state.orders.filter { it.status == OrderStatus.COMPLETED.key || it.status == OrderStatus.CANCELLED.key || it.status == OrderStatus.DISPUTED.key }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Compact Shop Status Banner
            item(key = "hero_banner") {
                val shop = state.shop
                val activeCount = (counts[QueueFilter.NEW] ?: 0) + (counts[QueueFilter.PRINTING] ?: 0) + (counts[QueueFilter.READY] ?: 0)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(MaterialTheme.shapes.extraLarge),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.hero_print_easy),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0xE60B1120), Color(0xBD0B1120), Color(0x550B1120)),
                                ),
                            ),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = shop?.name ?: "Print Shop Counter",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$activeCount active jobs · Code ${shop?.shopCode ?: "----"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Button(
                            onClick = { showManualDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.height(48.dp).testTag("add_manual_job_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Manual", maxLines = 1)
                        }
                    }
                }
            }

            // Filter Pills
            item(key = "filter_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(QueueFilter.entries) { item ->
                        val count = counts[item] ?: 0
                        FilterChip(
                            selected = filter == item,
                            onClick = { filter = item },
                            label = {
                                Text(
                                    text = if (count > 0) "${item.label} ($count)" else item.label,
                                    maxLines = 1,
                                )
                            },
                            modifier = Modifier.testTag("queue_filter_${item.name.lowercase()}"),
                        )
                    }
                }
            }

            if (visibleOrders.isEmpty()) {
                item(key = "empty_state") {
                    Surface(
                        shape = MaterialTheme.shapes.extraLarge,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 40.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Inbox,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                            Text(
                                text = "No ${filter.label.lowercase()} jobs right now",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Start your Counter Server & QR code for walk-in customers, or add a phone/WhatsApp job manually.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            FilledTonalButton(
                                onClick = { showManualDialog = true },
                                modifier = Modifier.height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Manual Job")
                            }
                        }
                    }
                }
            } else {
                items(visibleOrders, key = { it.id }) { order ->
                    OrderQueueCard(
                        order = order,
                        messageCount = state.messageCounts[order.id] ?: 0,
                        isOnlineColor = statusColors.online,
                        onFolderClick = { folderTarget = order },
                        onQuote = { quoteTarget = order },
                        onStartPrinting = {
                            viewModel.updateOrderStatus(order.id, OrderStatus.PRINTING)
                            onMessage("Order #${order.pickupCode} moved to Printing.")
                        },
                        onMarkReady = {
                            viewModel.updateOrderStatus(order.id, OrderStatus.READY_FOR_PICKUP)
                            onMessage("Order #${order.pickupCode} ready — place it in a folder!")
                        },
                        onDispatchCourier = {
                            viewModel.updateOrderStatus(order.id, OrderStatus.OUT_FOR_DELIVERY)
                            onMessage("Order #${order.pickupCode} dispatched for delivery.")
                        },
                        onVerifyAndComplete = { verifyTarget = order },
                        onCancelOrder = { cancelTarget = order },
                        onPrintFile = {
                            val path = order.filePath
                            if (path.isNullOrBlank() || !File(path).exists()) {
                                val msg = if (order.source in listOf("online", "web")) {
                                    "Remote order has no file bytes yet — open Chat or WhatsApp to get the document."
                                } else {
                                    "No attached file for this job (manual entry)."
                                }
                                onMessage(msg)
                            } else {
                                val ok = NativePrintHelper.printFile(context, path, "PrintEasy_${order.pickupCode}_${order.fileName}")
                                onMessage(if (ok) "Sent to Android Print dialog." else "Could not open print preview.")
                            }
                        },
                        onAttachProof = {
                            pendingProofOrderId = order.id
                            proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onPreviewProof = { path -> previewProofPath = path },
                        onOpenChat = { chatTarget = order },
                        onVerifyProof = { verified ->
                            viewModel.verifyOrderPaymentProof(order, verified) { msg -> onMessage(msg) }
                        },
                        onIncrementReprint = {
                            viewModel.incrementOrderReprint(order.id)
                            onMessage("Logged reprint #${order.reprintCount + 1} for #${order.pickupCode}")
                        },
                        onRaiseDispute = {
                            viewModel.raiseOrderDispute(
                                orderId = order.id,
                                shopId = order.shopId,
                                shopName = order.shopName,
                                pickupCode = order.pickupCode,
                                raisedByRole = "shop",
                                reason = "Escalated from shop counter queue for #${order.pickupCode} (${order.fileName}).",
                                orderTotal = order.total,
                            ) { res ->
                                res.onSuccess { onMessage("Dispute escalated to Founder.") }
                                    .onFailure { onMessage("Could not escalate: ${it.message}") }
                            }
                        },
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }

    if (showManualDialog) {
        ManualOrderDialog(
            shop = state.shop,
            onDismiss = { showManualDialog = false },
            onCreate = { customer, file, bw, color, copies, finishing, delivery, address, dist, urgency, payment, folder, note, uris ->
                viewModel.createManualOrder(
                    customerName = customer,
                    fileName = file,
                    bwPages = bw,
                    colorPages = color,
                    copies = copies,
                    finishing = finishing,
                    deliveryMethod = delivery,
                    deliveryAddress = address,
                    distanceKm = dist,
                    urgency = urgency,
                    paymentMethod = payment,
                    folderTag = folder,
                    note = note,
                    pickedUris = uris,
                ) { createdList ->
                    if (createdList.size == 1) {
                        val created = createdList.first()
                        onMessage("Added #${created.pickupCode} (${PricingEngine.formatKwacha(created.total)})")
                    } else if (createdList.isNotEmpty()) {
                        val total = createdList.sumOf { it.total }
                        val codes = createdList.joinToString(", ") { "#${it.pickupCode}" }
                        onMessage("Added ${createdList.size} jobs: $codes (${PricingEngine.formatKwacha(total)})")
                    }
                }
            },
        )
    }

    quoteTarget?.let { order ->
        QuoteOrderDialog(
            order = order,
            onDismiss = { quoteTarget = null },
            onSendQuote = { amount, eta, note ->
                viewModel.sendQuote(order.id, amount, eta, note)
                onMessage("Quote sent for #${order.pickupCode}.")
            },
        )
    }

    folderTarget?.let { order ->
        FolderTagDialog(
            order = order,
            onDismiss = { folderTarget = null },
            onSave = { tag ->
                viewModel.updateFolderTag(order.id, tag)
                onMessage(if (tag.isBlank()) "Folder tag cleared." else "Saved #${order.pickupCode} in $tag.")
            },
        )
    }

    verifyTarget?.let { order ->
        VerifyPickupAndPayDialog(
            order = order,
            onDismiss = { verifyTarget = null },
            onVerified = { method ->
                viewModel.verifyPickupAndPay(order.id, method)
                onMessage("Order #${order.pickupCode} paid (${paymentMethodLabel(method)}) & completed!")
            },
        )
    }

    chatTarget?.let { order ->
        val messages by viewModel.observeMessages(order.id).collectAsState(initial = emptyList())
        DisposableEffect(order.id) {
            val reg = viewModel.listenOrderMessagesSynced(order, isOwnerRole = true)
            onDispose { reg?.remove() }
        }
        OrderChatDialog(
            order = order,
            messages = messages,
            senderRole = "shop",
            senderName = state.shop?.name ?: "Shop Counter",
            connectionLabel = if (order.source in listOf("online", "web")) "Live Online" else if (order.source == "lan") "Shop Wi-Fi" else "",
            onDismiss = { chatTarget = null },
            onSendMessage = { text -> viewModel.sendMessage(order.id, text, senderRole = "shop") },
        )
    }

    cancelTarget?.let { order ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("Cancel Order #${order.pickupCode}?") },
            text = {
                Text("This marks ${order.fileName} for ${order.customerName} as cancelled" +
                    if (order.source in listOf("online", "web")) " and notifies them online." else ".")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelOrder(order.id, asCustomer = false) {
                            onMessage("Order #${order.pickupCode} cancelled.")
                        }
                        cancelTarget = null
                    },
                ) { Text("Yes, Cancel") }
            },
            dismissButton = {
                TextButton(onClick = { cancelTarget = null }) { Text("Keep") }
            },
        )
    }

    previewProofPath?.let { path ->
        val bmp = remember(path) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(path, opts)
            }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { previewProofPath = null },
            title = { Text("Proof of Print") },
            text = {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Proof of print photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(14.dp)),
                    )
                } else {
                    Text("Proof photo could not be loaded from storage.")
                }
            },
            confirmButton = {
                TextButton(onClick = { previewProofPath = null }) { Text("Close") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderQueueCard(
    order: OrderEntity,
    messageCount: Int,
    isOnlineColor: Color,
    onFolderClick: () -> Unit,
    onQuote: () -> Unit,
    onStartPrinting: () -> Unit,
    onMarkReady: () -> Unit,
    onDispatchCourier: () -> Unit,
    onVerifyAndComplete: () -> Unit,
    onCancelOrder: () -> Unit,
    onPrintFile: () -> Unit,
    onAttachProof: () -> Unit,
    onPreviewProof: (String) -> Unit,
    onOpenChat: () -> Unit,
    onVerifyProof: (Boolean) -> Unit = {},
    onIncrementReprint: () -> Unit = {},
    onRaiseDispute: () -> Unit = {},
) {
    val statusColors = LocalStatusColors.current
    val status = OrderStatus.fromKey(order.status)
    val timeText = remember(order.createdAtMillis) {
        SimpleDateFormat("HH:mm · dd MMM", Locale.getDefault()).format(Date(order.createdAtMillis))
    }

    val (sourceLabel, sourceBg, sourceFg) = when (order.source) {
        "lan" -> Triple("LAN QR", statusColors.onlineContainer, statusColors.onOnlineContainer)
        "online" -> Triple("Online", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        else -> Triple("Manual", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("order_card_${order.pickupCode}"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top Row: Pickup code + Source badge + Price
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "#${order.pickupCode}",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            ),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = sourceBg,
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = sourceFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = PricingEngine.formatKwacha(order.total),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (order.paymentStatus == "paid") "Paid · ${paymentMethodLabel(order.paymentMethod)}" else paymentMethodLabel(order.paymentMethod),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (order.paymentStatus == "paid") isOnlineColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Customer & Document info
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = order.customerName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = order.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${order.totalPages}p (${order.bwPages} B&W / ${order.colorPages} Color) × ${order.copies} · ${order.finishingSummary} · ${DeliveryMethod.fromKey(order.deliveryMethod).label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (order.deliveryAddress.isNotBlank()) {
                    Text(
                        text = "Drop-off: ${order.deliveryAddress}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (order.quoteNote.isNotBlank()) {
                    Text(
                        text = "Note: ${order.quoteNote}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "$timeText · ${status.label}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Physical Folder Tag & Proof Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    onClick = onFolderClick,
                    shape = RoundedCornerShape(10.dp),
                    color = if (order.folderTag.isNotBlank()) statusColors.warningContainer else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (order.folderTag.isNotBlank()) statusColors.warning.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.height(48.dp).testTag("folder_chip_${order.pickupCode}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = if (order.folderTag.isNotBlank()) Icons.Rounded.Folder else Icons.Rounded.FolderOpen,
                            contentDescription = "Assign physical folder",
                            tint = if (order.folderTag.isNotBlank()) statusColors.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (order.folderTag.isNotBlank()) order.folderTag else "Assign Folder",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = if (order.folderTag.isNotBlank()) statusColors.onWarningContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                val proofPath = order.proofImagePath
                if (!proofPath.isNullOrBlank()) {
                    val thumb = remember(proofPath) {
                        runCatching {
                            val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
                            BitmapFactory.decodeFile(proofPath, opts)
                        }.getOrNull()
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPreviewProof(proofPath) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    ) {
                        if (thumb != null) {
                            Image(
                                bitmap = thumb.asImageBitmap(),
                                contentDescription = "View proof photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = "Proof photo attached",
                                tint = isOnlineColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = "Proof attached",
                            style = MaterialTheme.typography.labelSmall,
                            color = isOnlineColor,
                        )
                    }
                }
                if (order.paymentProofRef.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (order.paymentProofStatus == "verified") statusColors.onlineContainer else statusColors.warningContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "MoMo/Airtel Ref: ${order.paymentProofRef} (${order.paymentProofStatus.uppercase()})",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (order.paymentProofStatus == "verified") statusColors.onOnlineContainer else statusColors.onWarningContainer,
                            )
                            if (order.paymentProofStatus == "submitted") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onVerifyProof(true) },
                                        modifier = Modifier.weight(1f).height(40.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                    ) { Text("Verify & Paid", style = MaterialTheme.typography.labelSmall) }
                                    OutlinedButton(
                                        onClick = { onVerifyProof(false) },
                                        modifier = Modifier.weight(1f).height(40.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                    ) { Text("Reject", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                                }
                            }
                        }
                    }
                }
                if (order.reprintCount > 0) {
                    Text(
                        text = "Reprints logged: ${order.reprintCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Secondary tool actions (Print, Proof Photo, Chat)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedButton(
                    onClick = onPrintFile,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Print")
                }
                OutlinedButton(
                    onClick = onAttachProof,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Proof")
                }
                OutlinedButton(
                    onClick = onOpenChat,
                    modifier = Modifier.height(48.dp).testTag("owner_chat_${order.pickupCode}"),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(if (messageCount > 0) "Chat ($messageCount)" else "Chat")
                }
                if (status == OrderStatus.REQUESTED || status == OrderStatus.QUOTED) {
                    OutlinedButton(
                        onClick = onCancelOrder,
                        modifier = Modifier.height(48.dp).testTag("owner_cancel_${order.pickupCode}"),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Cancel,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cancel", color = MaterialTheme.colorScheme.error)
                    }
                }
                OutlinedButton(
                    onClick = onIncrementReprint,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Text("+1 Reprint")
                }
                if (status != OrderStatus.CANCELLED) {
                    OutlinedButton(
                        onClick = onRaiseDispute,
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) {
                        Text("Dispute")
                    }
                }
            }

            // Primary Next-Step Action Bar
            when (status) {
                OrderStatus.REQUESTED, OrderStatus.QUOTED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onQuote,
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Quote")
                        }
                        Button(
                            onClick = onStartPrinting,
                            modifier = Modifier.weight(1.3f).height(48.dp).testTag("start_print_${order.pickupCode}"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Start Printing")
                        }
                    }
                }
                OrderStatus.PRINTING -> {
                    Button(
                        onClick = onMarkReady,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("mark_ready_${order.pickupCode}"),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mark Ready for Pickup / Folder")
                    }
                }
                OrderStatus.READY_FOR_PICKUP -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (order.deliveryMethod == DeliveryMethod.DELIVERY.key) {
                            FilledTonalButton(
                                onClick = onDispatchCourier,
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text("Send Courier")
                            }
                        }
                        Button(
                            onClick = onVerifyAndComplete,
                            modifier = Modifier.weight(1.3f).height(48.dp).testTag("verify_handover_${order.pickupCode}"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Verify Code & Pay")
                        }
                    }
                }
                OrderStatus.OUT_FOR_DELIVERY -> {
                    Button(
                        onClick = onVerifyAndComplete,
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Rounded.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Confirm Delivered & Paid")
                    }
                }
                else -> Unit
            }
        }
    }
}
