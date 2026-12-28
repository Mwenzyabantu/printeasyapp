package com.example.ui.components

import android.net.Uri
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
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.DeliveryMethod
import com.example.domain.FinishingSelection
import com.example.firebase.PublicShopDirectoryItem
import java.util.Locale

/**
 * In-app print order sheet used when the customer isn't connected to the shop's
 * local Wi-Fi network — saves a real order with a 4-digit pickup code instead of
 * opening a dead external web page.
 */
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
        pickedUri: Uri?,
    ) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("") }
    var bwText by remember { mutableStateOf("1") }
    var colorText by remember { mutableStateOf("0") }
    var copiesText by remember { mutableStateOf("1") }
    var staple by remember { mutableStateOf(false) }
    var binding by remember { mutableStateOf(false) }
    var lamination by remember { mutableStateOf(false) }
    var delivery by remember { mutableStateOf(DeliveryMethod.PICKUP) }
    var address by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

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

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            pickedUri = uri
            if (fileName.isBlank()) {
                fileName = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "Document.pdf" } ?: "Document.pdf"
            }
        }
    }

    val bwPages = bwText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val colorPages = colorText.toIntOrNull()?.coerceAtLeast(0) ?: 0
    val copies = copiesText.toIntOrNull()?.coerceAtLeast(1) ?: 1
    val estPrinting = ((bwPages * shop.priceBw) + (colorPages * shop.priceColor)) * copies
    val estFinishing = (if (staple) shop.staplePrice else 0.0) +
        (if (binding) shop.bindingPrice else 0.0) +
        (if (lamination) shop.laminationPrice else 0.0)
    val estTotal = estPrinting + estFinishing

    AlertDialog(
        onDismissRequest = { if (!submitting) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Print, contentDescription = null, tint = cs.primary)
                Text(
                    text = "Print with ${shop.name}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Not on ${shop.name}'s shop Wi-Fi right now — send your print request right here and get a 4-digit pickup code.",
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
                    Text(if (pickedUri != null) "File Selected" else "Attach Document (PDF / Photo)")
                }

                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Document name") },
                    placeholder = { Text("e.g. Assignment_2.pdf") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = bwText,
                        onValueChange = { bwText = it.filter(Char::isDigit).take(4) },
                        label = { Text("B&W pages") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = colorText,
                        onValueChange = { colorText = it.filter(Char::isDigit).take(4) },
                        label = { Text("Color pages") },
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
                    FilterChip(selected = staple, onClick = { staple = !staple }, label = { Text("Staple") })
                    FilterChip(selected = binding, onClick = { binding = !binding }, label = { Text("Binding") })
                    FilterChip(selected = lamination, onClick = { lamination = !lamination }, label = { Text("Laminate") })
                }

                Text("Pickup or Delivery", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = delivery == DeliveryMethod.PICKUP,
                        onClick = { delivery = DeliveryMethod.PICKUP },
                        label = { Text("Pickup") },
                    )
                    if (shop.deliveryAvailable) {
                        FilterChip(
                            selected = delivery == DeliveryMethod.DELIVERY,
                            onClick = { delivery = DeliveryMethod.DELIVERY },
                            label = { Text("Delivery") },
                        )
                    }
                }
                if (delivery == DeliveryMethod.DELIVERY) {
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Delivery address / room") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Text("Payment Method", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    availablePayments.forEach { (key, label) ->
                        FilterChip(
                            selected = paymentKey == key,
                            onClick = { paymentKey = key },
                            label = { Text(label) },
                        )
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(200) },
                    label = { Text("Note for shop (optional)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )

                HorizontalDivider()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Estimated total", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "K${String.format(Locale.US, "%.2f", estTotal)}",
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
                        fileName.ifBlank { "Document.pdf" },
                        bwPages.coerceAtLeast(if (colorPages == 0) 1 else 0),
                        colorPages,
                        copies,
                        FinishingSelection(staple = staple, binding = binding, lamination = lamination),
                        delivery,
                        address.trim(),
                        paymentKey,
                        note.trim(),
                        pickedUri,
                    )
                },
                enabled = !submitting,
                modifier = Modifier.height(48.dp).testTag("submit_print_order_button"),
            ) {
                if (submitting) {
                    CircularProgressIndicator(color = cs.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Text("Send Print Order")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !submitting, modifier = Modifier.height(48.dp)) {
                Text("Cancel")
            }
        },
    )
}
