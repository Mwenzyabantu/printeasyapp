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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.CapabilityCatalog
import com.example.domain.DeliveryMethod
import com.example.domain.DocumentAnalyzer
import com.example.domain.FinishingSelection
import com.example.firebase.PublicShopDirectoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class AttachedDocItem(
    val uri: Uri,
    val name: String,
    val totalPages: Int = 0,
    val bwPages: Int = 0,
    val colorPages: Int = 0,
    val detectionMethod: String = "",
    val analyzing: Boolean = false,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerPrintOrderDialog(
    shop: PublicShopDirectoryItem,
    defaultCustomerName: String,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (
        customerName: String,
        fileName: String,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        deliveryAddress: String,
        paymentMethod: String,
        note: String,
        pickedUris: List<Uri>,
        colorMode: String,
    ) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var attachedDocs by remember { mutableStateOf<List<AttachedDocItem>>(emptyList()) }
    var fileName by remember { mutableStateOf("") }
    var colorMode by remember { mutableStateOf("auto") } // auto | bw | color

    var bwText by remember { mutableStateOf("1") }
    var colorText by remember { mutableStateOf("0") }
    var copiesText by remember { mutableStateOf("1") }
    var staple by remember { mutableStateOf(false) }
    var binding by remember { mutableStateOf(false) }
    var lamination by remember { mutableStateOf(false) }
    var delivery by remember { mutableStateOf(DeliveryMethod.PICKUP) }
    var address by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    val capSettings = remember(shop.capabilitiesJson) {
        if (shop.capabilitiesJson.isNotBlank()) CapabilityCatalog.settingsFromJson(shop.capabilitiesJson) else emptyList()
    }
    val stapleCap = remember(capSettings) { capSettings.firstOrNull { it.key == "stapling" } }
    val bindCap = remember(capSettings) { capSettings.firstOrNull { it.key == "binding" } }
    val lamCap = remember(capSettings) { capSettings.firstOrNull { it.key == "lamination" } }

    fun capLabel(base: String, capPrice: Double, isFree: Boolean, isQuote: Boolean): String = when {
        isQuote -> "$base (Quote)"
        isFree -> "$base (Free)"
        capPrice <= 0.0 -> "$base (Free)"
        else -> "$base (K${fmtOrderMoney(capPrice)})"
    }

    val availablePayments = remember(shop) {
        buildList {
            if (shop.acceptsCash) add("cash" to "Cash")
            if (shop.acceptsMtn) add("mtn_momo" to "MTN MoMo")
            if (shop.acceptsAirtel) add("airtel_money" to "Airtel Money")
            if (shop.acceptsZamtel) add("zamtel_money" to "Zamtel")
            if (isEmpty()) add("cash" to "Cash")
        }
    }
    var paymentKey by remember(availablePayments) { mutableStateOf(availablePayments.first().first) }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val analyzingAny = attachedDocs.any { it.analyzing }
    val detectedTotalPages = attachedDocs.sumOf { it.totalPages }
    val detectedBwPages = attachedDocs.sumOf { it.bwPages }
    val detectedColorPages = attachedDocs.sumOf { it.colorPages }

    fun applyColorMode(mode: String, total: Int, autoBw: Int, autoColor: Int) {
        colorMode = mode
        if (total <= 0) return
        when (mode) {
            "bw" -> {
                bwText = total.toString()
                colorText = "0"
            }
            "color" -> {
                bwText = "0"
                colorText = total.toString()
            }
            else -> {
                bwText = autoBw.coerceAtLeast(0).toString()
                colorText = autoColor.coerceAtLeast(0).toString()
            }
        }
    }

    fun syncPageFieldsFromDocs(docs: List<AttachedDocItem>, mode: String) {
        val total = docs.sumOf { it.totalPages }
        val autoBw = docs.sumOf { it.bwPages }
        val autoColor = docs.sumOf { it.colorPages }
        if (total > 0) {
            applyColorMode(mode, total, autoBw, autoColor)
        } else if (docs.isEmpty()) {
            bwText = "1"
            colorText = "0"
        }
    }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val existing = attachedDocs.map { it.uri.toString() }.toSet()
        val newItems = uris
            .filter { it.toString() !in existing }
            .distinctBy { it.toString() }
            .map { uri ->
                val resolvedName = runCatching {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Document.pdf" }
                    ?: "Document.pdf"
                AttachedDocItem(uri = uri, name = resolvedName, analyzing = true)
            }
        if (newItems.isEmpty()) return@rememberLauncherForActivityResult

        attachedDocs = attachedDocs + newItems
        if (fileName.isBlank()) {
            fileName = newItems.first().name
        }

        scope.launch {
            newItems.forEach { item ->
                val analyzed = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(item.uri)?.use { input ->
                            val tempDir = context.cacheDir.resolve("preview_docs").apply { mkdirs() }
                            val saved = DocumentAnalyzer.saveStream(tempDir, item.name, input)
                            val result = DocumentAnalyzer.analyzeFile(saved, item.name)
                            saved.delete()
                            result
                        }
                    }.getOrNull()
                }
                attachedDocs = attachedDocs.map { existingItem ->
                    if (existingItem.uri == item.uri) {
                        existingItem.copy(
                            totalPages = analyzed?.totalPages ?: 0,
                            bwPages = analyzed?.bwPages ?: 0,
                            colorPages = analyzed?.colorPages ?: 0,
                            detectionMethod = analyzed?.detectionMethod.orEmpty(),
                            analyzing = false,
                        )
                    } else {
                        existingItem
                    }
                }
                syncPageFieldsFromDocs(attachedDocs, colorMode)
            }
        }
    }

    val bwPages = bwText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val colorPages = colorText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val copies = copiesText.toIntOrNull()?.coerceAtLeast(1) ?: 1

    val docCount = attachedDocs.size.coerceAtLeast(1)
    val stapleFee = if (!staple || stapleCap?.askForQuote == true || stapleCap?.isFree == true) 0.0 else (stapleCap?.price ?: shop.staplePrice) * docCount
    val bindFee = if (!binding || bindCap?.askForQuote == true || bindCap?.isFree == true) 0.0 else (bindCap?.price ?: shop.bindingPrice) * docCount
    val lamFee = if (!lamination || lamCap?.askForQuote == true || lamCap?.isFree == true) 0.0 else (lamCap?.price ?: shop.laminationPrice) * docCount

    val requiresQuote = (staple && stapleCap?.askForQuote == true) ||
        (binding && bindCap?.askForQuote == true) ||
        (lamination && lamCap?.askForQuote == true)

    val estPrinting = ((bwPages * shop.priceBw) + (colorPages * shop.priceColor)) * copies
    val estTotal = estPrinting + stapleFee + bindFee + lamFee

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Print, contentDescription = null, tint = cs.primary)
                Text("Make an Order · ${shop.name}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Attach one or more documents and get a 4-digit pickup code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )

                OutlinedButton(
                    onClick = { docPicker.launch(arrayOf("application/pdf", "image/*", "*/*")) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("order_pick_file_button"),
                ) {
                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            analyzingAny -> "Reading pages…"
                            attachedDocs.isNotEmpty() -> "Add More Documents (${attachedDocs.size} attached)"
                            else -> "Attach Documents (PDF / Photo)"
                        },
                    )
                }

                if (attachedDocs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        attachedDocs.forEachIndexed { idx, doc ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Description,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = doc.name,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = when {
                                                doc.analyzing -> "Reading pages…"
                                                doc.totalPages > 0 -> "${doc.totalPages} pg (${doc.bwPages} B&W, ${doc.colorPages} Color)"
                                                else -> "Ready to send"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (doc.totalPages > 0) cs.primary else cs.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val updated = attachedDocs.filterNot { it.uri == doc.uri }
                                            attachedDocs = updated
                                            if (updated.size == 1) fileName = updated.first().name
                                            syncPageFieldsFromDocs(updated, colorMode)
                                        },
                                        modifier = Modifier.testTag("remove_attached_doc_$idx"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Remove ${doc.name}",
                                            tint = cs.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (detectedTotalPages > 0) {
                        Text(
                            text = "Total detected: $detectedTotalPages page${if (detectedTotalPages == 1) "" else "s"} ($detectedBwPages B&W, $detectedColorPages Color) across ${attachedDocs.size} file${if (attachedDocs.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                        )
                    }
                    if (attachedDocs.size > 1) {
                        Text(
                            text = "Each document gets its own pickup code. Delivery fee is charged only once.",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }

                if (attachedDocs.size <= 1) {
                    OutlinedTextField(
                        value = fileName,
                        onValueChange = { fileName = it },
                        label = { Text("Document name") },
                        placeholder = { Text("e.g. Assignment_2.pdf") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text("Color Mode", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = colorMode == "auto",
                        onClick = { applyColorMode("auto", detectedTotalPages, detectedBwPages, detectedColorPages) },
                        label = { Text("Auto Detect") },
                    )
                    FilterChip(
                        selected = colorMode == "bw",
                        onClick = {
                            val total = detectedTotalPages.takeIf { it > 0 } ?: (bwPages + colorPages).coerceAtLeast(1)
                            applyColorMode("bw", total, total, 0)
                        },
                        label = { Text("All B&W") },
                    )
                    FilterChip(
                        selected = colorMode == "color",
                        onClick = {
                            val total = detectedTotalPages.takeIf { it > 0 } ?: (bwPages + colorPages).coerceAtLeast(1)
                            applyColorMode("color", total, 0, total)
                        },
                        label = { Text("All Color") },
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bwText,
                        onValueChange = { bwText = it.filter(Char::isDigit).take(4) },
                        label = { Text(if (attachedDocs.size > 1) "Total B&W" else "B&W pages") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = colorText,
                        onValueChange = { colorText = it.filter(Char::isDigit).take(4) },
                        label = { Text(if (attachedDocs.size > 1) "Total Color" else "Color pages") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = copiesText,
                        onValueChange = { copiesText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Copies") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                Text("Finishing", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = staple,
                        onClick = { staple = !staple },
                        label = { Text(capLabel("Staple", stapleCap?.price ?: shop.staplePrice, stapleCap?.isFree == true, stapleCap?.askForQuote == true)) },
                    )
                    FilterChip(
                        selected = binding,
                        onClick = { binding = !binding },
                        label = { Text(capLabel("Bind", bindCap?.price ?: shop.bindingPrice, bindCap?.isFree == true, bindCap?.askForQuote == true)) },
                    )
                    FilterChip(
                        selected = lamination,
                        onClick = { lamination = !lamination },
                        label = { Text(capLabel("Laminate", lamCap?.price ?: shop.laminationPrice, lamCap?.isFree == true, lamCap?.askForQuote == true)) },
                    )
                }

                if (requiresQuote) {
                    Text(
                        text = "One or more selected options require a quote — the shop owner will review and send your final price before printing.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.primary,
                    )
                }

                Text("Pickup or Delivery", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = delivery == DeliveryMethod.PICKUP, onClick = { delivery = DeliveryMethod.PICKUP }, label = { Text("Pickup") })
                    if (shop.deliveryAvailable) {
                        FilterChip(selected = delivery == DeliveryMethod.DELIVERY, onClick = { delivery = DeliveryMethod.DELIVERY }, label = { Text("Delivery") })
                    }
                }
                if (delivery == DeliveryMethod.DELIVERY) {
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Delivery address / room") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }

                Text("Payment Method", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availablePayments.forEach { (key, label) ->
                        FilterChip(selected = paymentKey == key, onClick = { paymentKey = key }, label = { Text(label) })
                    }
                }

                OutlinedTextField(value = note, onValueChange = { note = it.take(200) }, label = { Text("Note for shop (optional)") }, maxLines = 2, modifier = Modifier.fillMaxWidth())

                HorizontalDivider()
                Surface(shape = RoundedCornerShape(12.dp), color = cs.primaryContainer.copy(alpha = 0.6f), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (requiresQuote) "Estimated base (+ quote)" else "Estimated total", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "K${fmtOrderMoney(estTotal)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = cs.onPrimaryContainer,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        defaultCustomerName,
                        fileName.ifBlank { attachedDocs.firstOrNull()?.name ?: "Document.pdf" },
                        bwPages.coerceAtLeast(if (colorPages == 0) 1 else 0),
                        colorPages,
                        copies,
                        FinishingSelection(staple = staple, binding = binding, lamination = lamination),
                        delivery,
                        address.trim(),
                        paymentKey,
                        note.trim(),
                        attachedDocs.map { it.uri },
                        colorMode,
                    )
                },
                enabled = !submitting && !analyzingAny,
                modifier = Modifier.height(48.dp).testTag("submit_print_order_button"),
            ) {
                if (submitting) {
                    CircularProgressIndicator(color = cs.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    val label = when {
                        requiresQuote && attachedDocs.size > 1 -> "Request Quote (${attachedDocs.size})"
                        requiresQuote -> "Request Quote"
                        attachedDocs.size > 1 -> "Send ${attachedDocs.size} Files"
                        else -> "Send Print Order"
                    }
                    Text(label)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting, modifier = Modifier.height(48.dp)) { Text("Cancel") }
        },
    )
}

private fun fmtOrderMoney(v: Double): String = String.format(Locale.US, "%.2f", v)
