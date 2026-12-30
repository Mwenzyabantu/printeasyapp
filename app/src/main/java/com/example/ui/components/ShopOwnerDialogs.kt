package com.example.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.OrderEntity
import com.example.data.ShopEntity
import com.example.domain.DeliveryMethod
import com.example.domain.FinishingSelection
import com.example.domain.PricingEngine
import com.example.domain.ShopPricing
import com.example.domain.UrgencyTier
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors

val PAYMENT_METHODS = listOf(
    "cash" to "Cash",
    "airtel_money" to "Airtel Money",
    "mtn_momo" to "MTN MoMo",
    "card" to "Card",
)

val EXPENSE_CATEGORIES = listOf(
    "paper" to "Paper",
    "toner" to "Toner / Ink",
    "electricity" to "Electricity",
    "rent" to "Rent",
    "delivery" to "Delivery",
    "maintenance" to "Maintenance",
    "salary" to "Staff",
    "other" to "Other",
)

private val QUICK_FOLDERS = listOf(
    "Folder A",
    "Folder B",
    "Folder C",
    "Ready Rack",
    "Drawer 1",
    "Shelf 2",
)

fun paymentMethodLabel(key: String): String = when (key) {
    "airtel_money" -> "Airtel Money"
    "mtn_momo" -> "MTN MoMo"
    "mobile_money" -> "Mobile Money"
    "card" -> "Card"
    "escrow" -> "Escrow"
    else -> "Cash"
}

fun expenseCategoryLabel(key: String): String =
    EXPENSE_CATEGORIES.firstOrNull { it.first == key }?.second ?: key.replaceFirstChar { it.uppercase() }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderTagDialog(
    order: OrderEntity,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var tag by remember(order.id) { mutableStateOf(order.folderTag) }

    PrintEasyModalSheet(
        title = "Physical Folder · #${order.pickupCode}",
        subtitle = "Remember where you placed ${order.customerName}'s printed pages.",
        icon = Icons.Rounded.Folder,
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
                        onSave(tag.trim())
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp).testTag("folder_tag_save_button"),
                ) { Text("Save Folder") }
            }
        },
    ) {
        ModalSectionCard(title = "Location Label") {
            OutlinedTextField(
                value = tag,
                onValueChange = { tag = it.take(32) },
                label = { Text("Folder / Shelf / Drawer") },
                placeholder = { Text("e.g. Folder A, Rack 2") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("folder_tag_input"),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                QUICK_FOLDERS.forEach { preset ->
                    FilterChip(
                        selected = tag.equals(preset, ignoreCase = true),
                        onClick = { tag = preset },
                        label = { Text(preset) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VerifyPickupAndPayDialog(
    order: OrderEntity,
    onDismiss: () -> Unit,
    onVerified: (paymentMethod: String) -> Unit,
) {
    var input by remember(order.id) { mutableStateOf("") }
    var method by remember(order.id) {
        mutableStateOf(
            when (order.paymentMethod) {
                "airtel_money", "mtn_momo", "card" -> order.paymentMethod
                else -> "cash"
            },
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    val sc = LocalStatusColors.current

    PrintEasyModalSheet(
        title = "Release Order & Pay",
        subtitle = "Check ${order.customerName}'s 4-digit pickup code before handing over.",
        icon = Icons.Rounded.CheckCircle,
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
                            onVerified(method)
                            onDismiss()
                        } else {
                            error = "Code does not match #${order.pickupCode}."
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.6f).height(50.dp).testTag("confirm_pickup_pay_button"),
                ) { Text("Mark Paid & Hand Over") }
            }
        },
    ) {
        if (order.folderTag.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Stored in ${order.folderTag} · ${order.fileName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        ModalSectionCard(title = "Confirm 4-Digit Code") {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it.filter { c -> c.isDigit() }.take(4)
                    error = null
                },
                label = { Text("Pickup Code") },
                isError = error != null,
                supportingText = error?.let { msg -> { Text(msg) } },
                textStyle = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("pickup_code_input"),
            )
        }

        ModalSectionCard(title = "Collect ${PricingEngine.formatKwacha(order.total)} Via") {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                PAYMENT_METHODS.forEach { (key, label) ->
                    FilterChip(
                        selected = method == key,
                        onClick = { method = key },
                        label = { Text(label) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManualOrderDialog(
    onDismiss: () -> Unit,
    onCreate: (
        customerName: String,
        fileName: String,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        deliveryAddress: String,
        distanceKm: Double,
        urgency: UrgencyTier,
        paymentMethod: String,
        folderTag: String,
        note: String,
        pickedUris: List<Uri>,
    ) -> Unit,
    shop: ShopEntity? = null,
) {
    val context = LocalContext.current
    var customer by remember { mutableStateOf("") }
    var fileName by remember { mutableStateOf("") }
    var attachedFiles by remember { mutableStateOf<List<Pair<Uri, String>>>(emptyList()) }
    var bwText by remember { mutableStateOf("1") }
    var colorText by remember { mutableStateOf("0") }
    var copiesText by remember { mutableStateOf("1") }
    var staple by remember { mutableStateOf(false) }
    var binding by remember { mutableStateOf(false) }
    var lamination by remember { mutableStateOf(false) }
    var holePunch by remember { mutableStateOf(false) }
    var deliveryMethod by remember { mutableStateOf(DeliveryMethod.PICKUP) }
    var address by remember { mutableStateOf("") }
    var distanceText by remember { mutableStateOf("2.0") }
    var urgency by remember { mutableStateOf(UrgencyTier.STANDARD) }
    var paymentMethod by remember { mutableStateOf("cash") }
    var folderTag by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val existing = attachedFiles.map { it.first.toString() }.toSet()
        val added = uris
            .filter { it.toString() !in existing }
            .distinctBy { it.toString() }
            .map { uri ->
                val resolved = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Selected_Doc.pdf" }
                    ?: "Selected_Doc.pdf"
                uri to resolved
            }
        if (added.isNotEmpty()) {
            attachedFiles = attachedFiles + added
            if (fileName.isBlank()) fileName = added.first().second
        }
    }

    val safeBw = (bwText.toIntOrNull() ?: 0).let { bw ->
        val c = colorText.toIntOrNull() ?: 0
        if (bw == 0 && c == 0) 1 else bw
    }
    val safeColor = colorText.toIntOrNull() ?: 0
    val safeCopies = (copiesText.toIntOrNull() ?: 1).coerceAtLeast(1)
    val safeDist = distanceText.toDoubleOrNull() ?: 1.0
    val finishing = FinishingSelection(staple, binding, lamination, holePunch)

    val liveTotal = remember(shop, safeBw, safeColor, safeCopies, finishing, deliveryMethod, safeDist, urgency) {
        val pricing = ShopPricing(
            priceBw = shop?.priceBw ?: 1.5,
            priceColor = shop?.priceColor ?: 5.0,
            staplePrice = shop?.staplePrice ?: 2.0,
            bindingPrice = shop?.bindingPrice ?: 15.0,
            laminationPrice = shop?.laminationPrice ?: 10.0,
            holePunchPrice = shop?.holePunchPrice ?: 1.0,
            deliveryBaseRate = shop?.deliveryBaseRate ?: 15.0,
            deliveryGradient = shop?.deliveryGradient ?: 0.25,
            deliveryMinCharge = shop?.deliveryMinCharge ?: 15.0,
            rushStandard = 1.0,
            rushExpress = shop?.rushExpress ?: 1.5,
            rushUrgent = shop?.rushUrgent ?: 2.0,
            commissionPercent = 0.0,
            platformFlatFee = 0.0,
        )
        PricingEngine.calculate(pricing, safeBw, safeColor, safeCopies, finishing, deliveryMethod, safeDist, urgency).customerTotal
    }

    PrintEasyModalSheet(
        title = "New Manual Print Job",
        subtitle = "Log a WhatsApp, phone, or walk-in job with a 4-digit pickup code.",
        icon = Icons.Rounded.PostAdd,
        onDismiss = onDismiss,
        footer = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Estimated Total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = PricingEngine.formatKwacha(liveTotal),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(50.dp),
                    ) { Text("Cancel") }
                    Button(
                        onClick = {
                            onCreate(
                                customer.trim().ifBlank { "Walk-in Customer" },
                                fileName.trim().ifBlank { "Counter_Job.pdf" },
                                safeBw,
                                safeColor,
                                safeCopies,
                                finishing,
                                deliveryMethod,
                                address.trim(),
                                safeDist,
                                urgency,
                                paymentMethod,
                                folderTag.trim(),
                                note.trim(),
                                attachedFiles.map { it.first },
                            )
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(50.dp).testTag("manual_order_submit_button"),
                    ) {
                        Text(if (attachedFiles.size > 1) "Add ${attachedFiles.size} Jobs" else "Add to Queue")
                    }
                }
            }
        },
    ) {
        ModalSectionCard(title = "Customer & Document") {
            OutlinedTextField(
                value = customer,
                onValueChange = { customer = it },
                label = { Text("Customer Name") },
                placeholder = { Text("e.g. Chanda Mwale") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("manual_customer_input"),
            )
            if (attachedFiles.size <= 1) {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Document Title") },
                    placeholder = { Text("e.g. Thesis Draft.pdf") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            OutlinedButton(
                onClick = {
                    filePicker.launch(arrayOf("application/pdf", "image/*", "text/plain", "*/*"))
                },
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("manual_order_pick_files_button"),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (attachedFiles.isNotEmpty()) {
                        "Add More Files (${attachedFiles.size} attached)"
                    } else {
                        "Attach PDF / Images (optional)"
                    },
                )
            }
            if (attachedFiles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    attachedFiles.forEachIndexed { idx, (uri, name) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(
                                    onClick = { attachedFiles = attachedFiles.filterNot { it.first == uri } },
                                    modifier = Modifier.testTag("manual_remove_file_$idx"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove $name",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (attachedFiles.size > 1) {
                        Text(
                            text = "Each file creates a separate job in the queue. Delivery is charged only once.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        ModalSectionCard(title = "Pages & Finishing") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = bwText,
                    onValueChange = { bwText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("B&W pg") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = colorText,
                    onValueChange = { colorText = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Color pg") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = copiesText,
                    onValueChange = { copiesText = it.filter { c -> c.isDigit() }.take(3) },
                    label = { Text("Copies") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = staple, onClick = { staple = !staple }, label = { Text("Staple") })
                FilterChip(selected = binding, onClick = { binding = !binding }, label = { Text("Binding") })
                FilterChip(selected = lamination, onClick = { lamination = !lamination }, label = { Text("Laminate") })
                FilterChip(selected = holePunch, onClick = { holePunch = !holePunch }, label = { Text("Punch") })
            }
        }

        ModalSectionCard(title = "Handover, Speed & Payment") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DeliveryMethod.entries.forEach { entry ->
                    FilterChip(
                        selected = deliveryMethod == entry,
                        onClick = { deliveryMethod = entry },
                        label = { Text(entry.label) },
                    )
                }
            }
            if (deliveryMethod == DeliveryMethod.DELIVERY) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Drop-off Address") },
                        singleLine = true,
                        modifier = Modifier.weight(1.6f),
                    )
                    OutlinedTextField(
                        value = distanceText,
                        onValueChange = { distanceText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("km") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(0.7f),
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                UrgencyTier.entries.forEach { tier ->
                    FilterChip(
                        selected = urgency == tier,
                        onClick = { urgency = tier },
                        label = { Text(tier.label) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PAYMENT_METHODS.forEach { (key, label) ->
                    FilterChip(
                        selected = paymentMethod == key,
                        onClick = { paymentMethod = key },
                        label = { Text(label) },
                    )
                }
            }
        }

        ModalSectionCard(title = "Folder & Note (Optional)") {
            OutlinedTextField(
                value = folderTag,
                onValueChange = { folderTag = it.take(32) },
                label = { Text("Physical Folder") },
                placeholder = { Text("e.g. Folder A") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Customer Note") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    onDismiss: () -> Unit,
    onAdd: (title: String, category: String, amount: Double, paymentMethod: String, note: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("paper") }
    var amount by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("cash") }
    var note by remember { mutableStateOf("") }
    val parsed = amount.toDoubleOrNull() ?: 0.0

    PrintEasyModalSheet(
        title = "Log Business Expense",
        subtitle = "Track paper, ink, rent, or power costs in your ledger.",
        icon = Icons.Rounded.ReceiptLong,
        accentColor = MaterialTheme.colorScheme.error,
        onDismiss = onDismiss,
        footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text("Cancel") }
                Button(
                    enabled = title.isNotBlank() && parsed > 0.0,
                    onClick = {
                        onAdd(title.trim(), category, parsed, paymentMethod, note.trim())
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp).testTag("expense_save_button"),
                ) { Text("Save Expense") }
            }
        },
    ) {
        ModalSectionCard(title = "Expense Details") {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("What did you spend on? *") },
                placeholder = { Text("e.g. 5 Reams A4 Paper") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("expense_title_input"),
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount (K) *") },
                prefix = { Text("K") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("expense_amount_input"),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note / Supplier (optional)") },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ModalSectionCard(title = "Category & Payment") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EXPENSE_CATEGORIES.forEach { (key, label) ->
                    FilterChip(
                        selected = category == key,
                        onClick = { category = key },
                        label = { Text(label) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PAYMENT_METHODS.forEach { (key, label) ->
                    FilterChip(
                        selected = paymentMethod == key,
                        onClick = { paymentMethod = key },
                        label = { Text(label) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddCashSaleDialog(
    onDismiss: () -> Unit,
    onAdd: (description: String, pages: Int, amount: Double, paymentMethod: String) -> Unit,
) {
    var description by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf("1") }
    var amount by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("cash") }
    val parsed = amount.toDoubleOrNull() ?: 0.0
    val sc = LocalStatusColors.current

    PrintEasyModalSheet(
        title = "Quick Walk-In Sale",
        subtitle = "Record a quick photocopy, scan, or counter sale directly into Money In.",
        icon = Icons.Rounded.AddShoppingCart,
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
                    enabled = description.isNotBlank() && parsed > 0.0,
                    onClick = {
                        onAdd(
                            description.trim(),
                            (pages.toIntOrNull() ?: 1).coerceAtLeast(1),
                            parsed,
                            paymentMethod,
                        )
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp).testTag("cash_sale_save_button"),
                ) { Text("Record Sale") }
            }
        },
    ) {
        ModalSectionCard(title = "Sale Details") {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description *") },
                placeholder = { Text("e.g. Photocopy ID / Binding") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("cash_sale_desc_input"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pages,
                    onValueChange = { pages = it.filter { c -> c.isDigit() }.take(4) },
                    label = { Text("Pages") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.8f),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount (K) *") },
                    prefix = { Text("K") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    singleLine = true,
                    modifier = Modifier.weight(1.2f).testTag("cash_sale_amount_input"),
                )
            }
        }
        ModalSectionCard(title = "Received Via") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PAYMENT_METHODS.forEach { (key, label) ->
                    FilterChip(
                        selected = paymentMethod == key,
                        onClick = { paymentMethod = key },
                        label = { Text(label) },
                    )
                }
            }
        }
    }
}

@Composable
fun MapPinEditorDialog(
    initialLat: Double,
    initialLng: Double,
    shopTitle: String,
    onDismiss: () -> Unit,
    onSave: (lat: Double, lng: Double) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    var lat by remember { mutableDoubleStateOf(initialLat) }
    var lng by remember { mutableDoubleStateOf(initialLng) }

    PrintEasyModalSheet(
        title = "Update Shop Map Pin",
        subtitle = "Tap on Street or Terrain view to pin your storefront.",
        icon = Icons.Rounded.LocationOn,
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
                        onSave(lat, lng)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp).testTag("map_pin_save_button"),
                ) { Text("Save Pin") }
            }
        },
    ) {
        OsmLocationPicker(
            latitude = lat,
            longitude = lng,
            shopTitle = shopTitle,
            onLocationChanged = { newLat, newLng ->
                lat = newLat
                lng = newLng
            },
            onStatusMessage = onStatusMessage,
        )
    }
}
