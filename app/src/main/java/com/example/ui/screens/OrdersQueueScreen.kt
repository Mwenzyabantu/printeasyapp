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
import androidx.compose.runtime.Composable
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
) {
    val context = LocalContext.current
    val statusColors = LocalStatusColors.current
    var filter by remember { mutableStateOf(QueueFilter.NEW) }
    var showManualDialog by remember { mutableStateOf(false) }
    var quoteTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var folderTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var verifyTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var chatTarget by remember { mutableStateOf<OrderEntity?>(null) }
    var pendingProofOrderId by remember { mutableStateOf<String?>(null) }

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
                        onPrintFile = {
                            val path = order.filePath
                            if (path.isNullOrBlank() || !File(path).exists()) {
                                onMessage("No attached file for this job (manual entry).")
                            } else {
                                val ok = NativePrintHelper.printFile(context, path, "PrintEasy_${order.pickupCode}_${order.fileName}")
                                onMessage(if (ok) "Sent to Android Print dialog." else "Could not open print preview.")
                            }
                        },
                        onAttachProof = {
                            pendingProofOrderId = order.id
                            proofPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onOpenChat = { chatTarget = order },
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
            onCreate = { customer, file, bw, color, copies, finishing, delivery, address, dist, urgency, payment, folder, note, uri ->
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
                    pickedUri = uri,
                ) { created ->
                    onMessage("Added #${created.pickupCode} (${PricingEngine.formatKwacha(created.total)})")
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
        OrderChatDialog(
            order = order,
            messages = messages,
            senderRole = "shop",
            senderName = state.shop?.name ?: "Shop Counter",
            onDismiss = { chatTarget = null },
            onSendMessage = { text -> viewModel.sendMessage(order.id, text) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OrderQueueCard(
    order: OrderEntity,
    isOnlineColor: Color,
    onFolderClick: () -> Unit,
    onQuote: () -> Unit,
    onStartPrinting: () -> Unit,
    onMarkReady: () -> Unit,
    onDispatchCourier: () -> Unit,
    onVerifyAndComplete: () -> Unit,
    onPrintFile: () -> Unit,
    onAttachProof: () -> Unit,
    onOpenChat: () -> Unit,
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
                if (!order.proofImagePath.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = "Proof photo attached",
                            tint = isOnlineColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Proof attached",
                            style = MaterialTheme.typography.labelSmall,
                            color = isOnlineColor,
                        )
                    }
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
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Chat")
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
