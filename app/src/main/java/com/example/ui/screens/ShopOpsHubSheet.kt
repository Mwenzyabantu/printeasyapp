package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.ShopStaffPrivilege
import com.example.data.StaffModeStore
import com.example.data.StaffPrivilegeStore
import com.example.data.SupplyItemEntity
import com.example.data.SupplyReminderFrequency
import com.example.data.SupplyReminderStore
import com.example.data.SupplyValidator
import com.example.domain.FileCleanupManager
import com.example.firebase.StaffJoinRequestDto
import com.example.firebase.StaffMemberDto
import com.example.firebase.SubscriptionTierSpec
import com.example.viewmodel.ShopOwnerState
import com.example.viewmodel.ShopOwnerViewModel
import java.util.Locale

enum class OpsHubTab(val label: String) {
    PLANS("Subscription"),
    SUPPLIES("Supplies"),
    STAFF("Staff & Storage"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopOpsHubSheet(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    initialTab: OpsHubTab = OpsHubTab.PLANS,
    staffOnlyMode: Boolean = false,
    incomingStaffRequests: List<StaffJoinRequestDto> = emptyList(),
    staffMembers: List<StaffMemberDto> = emptyList(),
    onReviewStaffRequest: (StaffJoinRequestDto, Boolean) -> Unit = { _, _ -> },
    onRemoveStaffMember: (StaffMemberDto) -> Unit = {},
    onPrivilegesChanged: () -> Unit = {},
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val availableTabs = if (staffOnlyMode) listOf(OpsHubTab.SUPPLIES) else OpsHubTab.entries
    var tab by remember(staffOnlyMode, initialTab) {
        mutableStateOf(if (staffOnlyMode) OpsHubTab.SUPPLIES else initialTab)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (staffOnlyMode) "Shop Supplies" else "Shop Operations Hub",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }

            if (availableTabs.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    availableTabs.forEach { t ->
                        val pendingCount = if (t == OpsHubTab.STAFF) incomingStaffRequests.count { it.status == "pending" } else 0
                        FilterChip(
                            selected = tab == t,
                            onClick = { tab = t },
                            label = { Text(if (pendingCount > 0) "${t.label} ($pendingCount)" else t.label) },
                            modifier = Modifier.testTag("ops_tab_${t.name.lowercase()}"),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (tab) {
                    OpsHubTab.PLANS -> SubscriptionTabContent(state, viewModel, onMessage)
                    OpsHubTab.SUPPLIES -> SuppliesTabContent(state, viewModel, context, staffOnlyMode, onMessage)
                    OpsHubTab.STAFF -> StaffAndStorageTabContent(
                        state = state,
                        viewModel = viewModel,
                        context = context,
                        incomingRequests = incomingStaffRequests,
                        staffMembers = staffMembers,
                        onReviewRequest = onReviewStaffRequest,
                        onRemoveMember = onRemoveStaffMember,
                        onPrivilegesChanged = onPrivilegesChanged,
                        onMessage = onMessage,
                        onDismiss = onDismiss,
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionTabContent(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    onMessage: (String) -> Unit,
) {
    val tiers = remember(state.cloudConfig) { SubscriptionTierSpec.listFrom(state.cloudConfig) }
    var selectedPlan by remember { mutableStateOf("pro") }
    var months by remember { mutableStateOf("1") }
    var network by remember { mutableStateOf("mtn_momo") }
    var txRef by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF059669).copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color(0xFF059669).copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                Text("Current plan: PRO STUDIO · ACTIVE", fontWeight = FontWeight.ExtraBold, color = Color(0xFF047857))
            }
            Text(
                "All features are unlocked at full Pro Studio access so you can test every tool freely. 0% commission on Shop Wi-Fi & walk-in jobs.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }

    tiers.forEach { t ->
        val isCurrent = t.key == "pro"
        val isSel = selectedPlan == t.key
        Surface(
            onClick = { selectedPlan = t.key },
            shape = RoundedCornerShape(14.dp),
            color = if (isSel) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = BorderStroke(if (isSel) 2.dp else 1.dp, if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isCurrent) "${t.label} (Active)" else t.label, fontWeight = FontWeight.Bold)
                    Text("K${t.monthlyZmw.toInt()}/mo", fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                }
                t.highlights.forEach { h -> Text("• $h", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }

    val cfg = state.cloudConfig
    if (cfg.mtnCollectionNumber.isNotBlank() || cfg.airtelCollectionNumber.isNotBlank() || cfg.zamtelCollectionNumber.isNotBlank()) {
        Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Pay to: ${cfg.collectionAccountName}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                if (cfg.mtnCollectionNumber.isNotBlank()) Text("MTN MoMo: ${cfg.mtnCollectionNumber}", style = MaterialTheme.typography.bodySmall)
                if (cfg.airtelCollectionNumber.isNotBlank()) Text("Airtel Money: ${cfg.airtelCollectionNumber}", style = MaterialTheme.typography.bodySmall)
                if (cfg.zamtelCollectionNumber.isNotBlank()) Text("Zamtel Money: ${cfg.zamtelCollectionNumber}", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("mtn_momo" to "MTN", "airtel_money" to "Airtel", "zamtel_money" to "Zamtel").forEach { (k, label) ->
            FilterChip(selected = network == k, onClick = { network = k }, label = { Text(label) })
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(txRef, { txRef = it }, label = { Text("Transaction Ref") }, singleLine = true, modifier = Modifier.weight(1.7f))
        OutlinedTextField(months, { months = it.filter(Char::isDigit) }, label = { Text("Months") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(0.9f))
    }
    OutlinedTextField(note, { note = it }, label = { Text("Sender Name / Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Button(
        onClick = {
            if (txRef.trim().length < 3) {
                onMessage("Enter your MoMo / Airtel transaction reference.")
                return@Button
            }
            viewModel.submitSubscriptionPayment(
                planKey = selectedPlan,
                monthsCount = months.toIntOrNull()?.coerceIn(1, 12) ?: 1,
                paymentNetwork = network,
                transactionRef = txRef,
                receiptNote = note,
            ) { res ->
                res.onSuccess {
                    txRef = ""
                    note = ""
                    onMessage("Subscription payment submitted for Founder approval!")
                }.onFailure { onMessage("Could not submit: ${it.message}") }
            }
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) { Text("Submit Renewal Proof") }
}

@Composable
private fun SuppliesTabContent(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    context: Context,
    staffOnlyMode: Boolean,
    onMessage: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var qty by remember { mutableStateOf("5") }
    var unit by remember { mutableStateOf("reams") }
    var lowAt by remember { mutableStateOf("2") }
    var cost by remember { mutableStateOf("85") }
    var logExpense by remember { mutableStateOf(!staffOnlyMode) }
    var validationWarning by remember { mutableStateOf<String?>(null) }

    var reminderEnabled by remember { mutableStateOf(SupplyReminderStore.isEnabled(context)) }
    var reminderFreq by remember { mutableStateOf(SupplyReminderStore.frequency(context)) }
    var closingHour by remember { mutableIntStateOf(SupplyReminderStore.closingHour(context)) }

    if (!staffOnlyMode) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Stock-Check Reminders", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        Text("Prompts you to update stock counts.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = {
                            reminderEnabled = it
                            SupplyReminderStore.setEnabled(context, it)
                            onMessage(if (it) "Stock reminders turned ON." else "Stock reminders turned OFF.")
                        },
                    )
                }
                if (reminderEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        SupplyReminderFrequency.entries.forEach { f ->
                            FilterChip(
                                selected = reminderFreq == f,
                                onClick = {
                                    reminderFreq = f
                                    SupplyReminderStore.setFrequency(context, f)
                                },
                                label = { Text(f.label) },
                            )
                        }
                    }
                    if (reminderFreq == SupplyReminderFrequency.DAILY) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Closing hour:", style = MaterialTheme.typography.labelSmall)
                            OutlinedButton(onClick = {
                                closingHour = (closingHour - 1).coerceIn(8, 23)
                                SupplyReminderStore.setClosingHour(context, closingHour)
                            }) { Text("-") }
                            Text(String.format(Locale.US, "%02d:00", closingHour), fontWeight = FontWeight.Bold)
                            OutlinedButton(onClick = {
                                closingHour = (closingHour + 1).coerceIn(8, 23)
                                SupplyReminderStore.setClosingHour(context, closingHour)
                            }) { Text("+") }
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            SupplyReminderStore.markCheckedNow(context)
                            onMessage("Supplies marked as checked today!")
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Mark Stock Checked Now") }
                }
            }
        }
    }

    Text("Track paper, toner, spirals, and lamination stock.", style = MaterialTheme.typography.bodySmall)
    state.supplies.forEach { item ->
        val low = item.quantity <= item.lowThreshold
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (low) Color(0xFFF59E0B).copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            border = if (low) BorderStroke(1.dp, Color(0xFFF59E0B)) else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (low) Icons.Rounded.Warning else Icons.Rounded.Inventory2, contentDescription = null, tint = if (low) Color(0xFFD97706) else MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, fontWeight = FontWeight.Bold)
                        Text("${item.quantity} ${item.unit} left (warn at ${item.lowThreshold})", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!staffOnlyMode) {
                        IconButton(onClick = { viewModel.deleteSupplyItem(item.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete item", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { viewModel.adjustSupplyItem(item, -1.0, false) }, modifier = Modifier.weight(1f)) { Text("-1 Used") }
                    Button(onClick = {
                        viewModel.adjustSupplyItem(item, 1.0, !staffOnlyMode && logExpense)
                        onMessage("Restocked ${item.name}${if (!staffOnlyMode && logExpense && item.unitCostZmw > 0) " & logged to Finance Expenses" else ""}")
                    }, modifier = Modifier.weight(1f)) { Text("+1 Restock") }
                }
            }
        }
    }

    if (!staffOnlyMode) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = logExpense, onCheckedChange = { logExpense = it })
                Column(Modifier.weight(1f)) {
                    Text("Record restock cost in Finance Expenses", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "When you tap +1 Restock, the item's Unit Cost (K) is automatically added as an expense in Finance so your profit stays accurate.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    OutlinedTextField(
        name,
        {
            name = it
            validationWarning = null
        },
        label = { Text("Item (e.g. A4 Paper 80gsm, Black Toner)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(qty, { qty = it }, label = { Text("Qty") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        OutlinedTextField(unit, { unit = it }, label = { Text("Unit") }, modifier = Modifier.weight(1f))
        OutlinedTextField(lowAt, { lowAt = it }, label = { Text("Alert at") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        if (!staffOnlyMode) {
            OutlinedTextField(cost, { cost = it }, label = { Text("Cost K") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
    }

    validationWarning?.let { warn ->
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color(0xFFF59E0B).copy(alpha = 0.14f),
            border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(warn, style = MaterialTheme.typography.bodySmall, color = Color(0xFFB45309))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { validationWarning = null }, modifier = Modifier.weight(1f)) { Text("Edit Name") }
                    Button(
                        onClick = {
                            viewModel.saveSupplyItem(
                                SupplyItemEntity(
                                    name = name.trim(),
                                    category = "other",
                                    quantity = qty.toDoubleOrNull() ?: 0.0,
                                    unit = unit.trim().ifBlank { "pcs" },
                                    lowThreshold = lowAt.toDoubleOrNull() ?: 1.0,
                                    unitCostZmw = cost.toDoubleOrNull() ?: 0.0,
                                ),
                            )
                            name = ""
                            validationWarning = null
                            onMessage("Supply item added.")
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Add Anyway") }
                }
            }
        }
    }

    Button(
        onClick = {
            if (name.isBlank()) {
                onMessage("Enter supply item name.")
                return@Button
            }
            val check = SupplyValidator.validate(name)
            if (!check.isLikelyReal) {
                validationWarning = check.message
                return@Button
            }
            viewModel.saveSupplyItem(
                SupplyItemEntity(
                    name = name.trim(),
                    category = check.detectedCategory,
                    quantity = qty.toDoubleOrNull() ?: 0.0,
                    unit = unit.trim().ifBlank { "pcs" },
                    lowThreshold = lowAt.toDoubleOrNull() ?: 1.0,
                    unitCostZmw = cost.toDoubleOrNull() ?: 0.0,
                ),
            )
            name = ""
            validationWarning = null
            onMessage("Supply item added (${check.detectedCategory}).")
        },
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) {
        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text("Add Supply Item")
    }
}

@Composable
private fun StaffAndStorageTabContent(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    context: Context,
    incomingRequests: List<StaffJoinRequestDto>,
    staffMembers: List<StaffMemberDto>,
    onReviewRequest: (StaffJoinRequestDto, Boolean) -> Unit,
    onRemoveMember: (StaffMemberDto) -> Unit,
    onPrivilegesChanged: () -> Unit,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var hasPin by remember { mutableStateOf(StaffModeStore.hasPin(context)) }
    var pinInput by remember { mutableStateOf("") }
    var showPin by remember { mutableStateOf(false) }
    var privilegeState by remember { mutableStateOf(StaffPrivilegeStore.load(context)) }
    var usageMb by remember {
        mutableStateOf(FileCleanupManager.measureUploadsUsageBytes(context) / (1024.0 * 1024.0))
    }

    // Staff Join Requests & Active Team
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Badge, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Shop Staff Team", fontWeight = FontWeight.Bold)
            }
            Text(
                "Staff can log in under \"Log in as Shop → Staff Member\", search your shop name, and request access. You approve who joins.",
                style = MaterialTheme.typography.bodySmall,
            )

            val pending = incomingRequests.filter { it.status == "pending" }
            if (pending.isNotEmpty()) {
                Text("Pending Requests", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color(0xFFD97706))
                pending.forEach { req ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(req.requesterName, fontWeight = FontWeight.Bold)
                            Text(req.requesterEmail, style = MaterialTheme.typography.labelSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { onReviewRequest(req, false) }, modifier = Modifier.weight(1f)) { Text("Reject") }
                                Button(onClick = { onReviewRequest(req, true) }, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Accept")
                                }
                            }
                        }
                    }
                }
            }

            if (staffMembers.isEmpty()) {
                Text("No approved staff members yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                HorizontalDivider()
                Text("Active Staff (${staffMembers.size})", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                staffMembers.forEach { m ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(m.displayName, fontWeight = FontWeight.SemiBold)
                            Text(m.email, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (m.email.isNotBlank()) {
                            IconButton(onClick = {
                                val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${m.email}")).apply {
                                    putExtra(Intent.EXTRA_SUBJECT, "Approved on ${m.shopName} (PrintEasy)")
                                    putExtra(Intent.EXTRA_TEXT, "Hi ${m.displayName},\n\nYour staff access request for ${m.shopName} has been approved! Open PrintEasy, choose Log in as Shop → Staff Member, and sign in with this email.")
                                }
                                runCatching { context.startActivity(mailIntent) }.onFailure { onMessage("No email app found.") }
                            }) {
                                Icon(Icons.Rounded.Email, contentDescription = "Send approval email", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        IconButton(onClick = { onRemoveMember(m) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remove staff member", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }

    // Owner-only Staff Privileges control (Staff accounts cannot view or edit this card)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth().testTag("staff_privileges_card"),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.WorkspacePremium, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f)) {
                    Text("Staff Privileges", fontWeight = FontWeight.Bold)
                    Text(
                        "Staff share the exact same layout as you — disabled items stay hidden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Full Owner Access", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Let staff use every owner feature on this shop.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = privilegeState.fullOwnerAccess,
                    onCheckedChange = { enabled ->
                        val next = privilegeState.copy(fullOwnerAccess = enabled)
                        privilegeState = next
                        StaffPrivilegeStore.save(context, next)
                        onPrivilegesChanged()
                    },
                    modifier = Modifier.testTag("staff_full_owner_access_switch"),
                )
            }
            HorizontalDivider()
            ShopStaffPrivilege.entries.forEach { priv ->
                val checked = privilegeState.has(priv)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = checked,
                        enabled = !privilegeState.fullOwnerAccess,
                        onCheckedChange = { isChecked ->
                            val updatedSet = if (isChecked) {
                                privilegeState.privileges + priv
                            } else {
                                privilegeState.privileges - priv
                            }
                            val next = privilegeState.copy(privileges = updatedSet)
                            privilegeState = next
                            StaffPrivilegeStore.save(context, next)
                            onPrivilegesChanged()
                        },
                        modifier = Modifier.testTag("staff_priv_${priv.key}"),
                    )
                    Column(Modifier.weight(1f)) {
                        Text(priv.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                        Text(
                            priv.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    // Shared Counter Quick-Lock PIN with eye toggle
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Counter Device Lock (Owner PIN)", fontWeight = FontWeight.Bold)
            }
            Text("Handing this phone to a staff member? Lock Finance, My Shop, Subscriptions, and Settings behind your PIN.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = pinInput,
                onValueChange = { pinInput = it.filter(Char::isDigit).take(8) },
                label = { Text(if (hasPin) "Change Owner PIN (4–8 digits)" else "Create Owner PIN (4–8 digits)") },
                visualTransformation = if (showPin) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPin = !showPin }) {
                        Icon(
                            if (showPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPin) "Hide PIN" else "Show PIN",
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        if (StaffModeStore.setPin(context, pinInput)) {
                            hasPin = true
                            pinInput = ""
                            showPin = false
                            onMessage("Owner PIN saved securely.")
                        } else onMessage("PIN must be 4–8 digits.")
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Save PIN") }
                Button(
                    enabled = hasPin,
                    onClick = {
                        if (StaffModeStore.lockForStaff(context)) {
                            viewModel.setStaffModeLocked(true)
                            onMessage("Staff Counter Mode enabled.")
                            onDismiss()
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Lock for Staff") }
            }
        }
    }

    // Wi-Fi Upload Storage Cleanup with unambiguous labels
    val hasTempFiles = usageMb >= 0.01
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Wi-Fi Upload Storage Cleanup", fontWeight = FontWeight.Bold)
            }
            Text(
                if (hasTempFiles) {
                    "Local upload cache: ${String.format(Locale.US, "%.1f", usageMb)} MB · Auto-retention: ${state.platformConfig.fileRetentionHours} hrs."
                } else {
                    "No temporary upload files stored right now (0.0 MB). Auto-retention: ${state.platformConfig.fileRetentionHours} hrs."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = hasTempFiles,
                    onClick = {
                        viewModel.runFileCleanup(includeCompletedNow = false) { res ->
                            usageMb = FileCleanupManager.measureUploadsUsageBytes(context) / (1024.0 * 1024.0)
                            onMessage("Removed ${res.deletedFiles} expired file(s) (${res.freedBytes / 1024} KB freed).")
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Clear Expired Files") }
                Button(
                    enabled = hasTempFiles,
                    onClick = {
                        viewModel.runFileCleanup(includeCompletedNow = true) { res ->
                            usageMb = FileCleanupManager.measureUploadsUsageBytes(context) / (1024.0 * 1024.0)
                            onMessage("Removed ${res.deletedFiles} finished file(s) (${res.freedBytes / 1024} KB freed).")
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Clear Finished Files") }
            }
        }
    }
}
