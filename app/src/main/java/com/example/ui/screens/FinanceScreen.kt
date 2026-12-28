package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.OrderStatus
import com.example.domain.PricingEngine
import com.example.ui.components.ModalSectionCard
import com.example.ui.components.PrintEasyModalSheet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalStatusColors
import com.example.viewmodel.ShopOwnerState
import com.example.viewmodel.ShopOwnerViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class FinancePeriod(val label: String, val days: Int?) {
    TODAY("Today", 1),
    WEEK("7D", 7),
    MONTH("30D", 30),
    ALL("All", null),
}

private data class LedgerItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isInflow: Boolean,
    val paymentMethod: String,
    val timestampMillis: Long,
    val onDelete: (() -> Unit)? = null,
)

@Composable
fun FinanceScreen(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    onExportCsv: (String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    var period by remember { mutableStateOf(FinancePeriod.WEEK) }
    var showAddSale by remember { mutableStateOf(false) }
    var showAddExpense by remember { mutableStateOf(false) }

    val cutoffMillis = remember(period) {
        period.days?.let { days ->
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -(days - 1))
            }.timeInMillis
        } ?: 0L
    }

    val filteredOrders = remember(state.orders, cutoffMillis) {
        state.orders.filter { it.status == OrderStatus.COMPLETED.key && it.updatedAtMillis >= cutoffMillis }
    }
    val filteredSales = remember(state.cashSales, cutoffMillis) {
        state.cashSales.filter { it.createdAtMillis >= cutoffMillis }
    }
    val filteredExpenses = remember(state.expenses, cutoffMillis) {
        state.expenses.filter { it.createdAtMillis >= cutoffMillis }
    }

    val totalIn = remember(filteredOrders, filteredSales) {
        filteredOrders.sumOf { it.shopPayout } + filteredSales.sumOf { it.amount }
    }
    val totalOut = remember(filteredExpenses) {
        filteredExpenses.sumOf { it.amount }
    }
    val netProfit = totalIn - totalOut

    val paymentBreakdown = remember(filteredOrders, filteredSales) {
        val cash = filteredOrders.filter { it.paymentMethod == "cash" }.sumOf { it.shopPayout } +
            filteredSales.filter { it.paymentMethod == "cash" }.sumOf { it.amount }
        val momo = filteredOrders.filter { it.paymentMethod in listOf("mobile_money", "airtel_money", "mtn_momo") }.sumOf { it.shopPayout } +
            filteredSales.filter { it.paymentMethod in listOf("mobile_money", "airtel_money", "mtn_momo") }.sumOf { it.amount }
        val other = (totalIn - cash - momo).coerceAtLeast(0.0)
        Triple(cash, momo, other)
    }

    val sevenDayBars = remember(state.orders, state.cashSales, state.expenses) {
        val cal = Calendar.getInstance()
        val dayFmt = SimpleDateFormat("EE", Locale.getDefault())
        (6 downTo 0).map { ago ->
            val start = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -ago)
            }.timeInMillis
            val end = start + 86_400_000L
            val dayIn = state.orders.filter { it.status == OrderStatus.COMPLETED.key && it.updatedAtMillis in start until end }.sumOf { it.shopPayout } +
                state.cashSales.filter { it.createdAtMillis in start until end }.sumOf { it.amount }
            val dayOut = state.expenses.filter { it.createdAtMillis in start until end }.sumOf { it.amount }
            Triple(dayFmt.format(Date(start)).take(2), dayIn, dayOut)
        }
    }

    val ledger = remember(filteredOrders, filteredSales, filteredExpenses) {
        buildList {
            filteredOrders.forEach { o ->
                add(
                    LedgerItem(
                        id = "ord_${o.id}",
                        title = o.customerName.ifBlank { "Print Order" },
                        subtitle = "#${o.pickupCode} · ${o.totalPages}p",
                        amount = o.shopPayout,
                        isInflow = true,
                        paymentMethod = o.paymentMethod,
                        timestampMillis = o.updatedAtMillis,
                    ),
                )
            }
            filteredSales.forEach { s ->
                add(
                    LedgerItem(
                        id = "sale_${s.id}",
                        title = s.description,
                        subtitle = "Walk-in · ${s.pages}p",
                        amount = s.amount,
                        isInflow = true,
                        paymentMethod = s.paymentMethod,
                        timestampMillis = s.createdAtMillis,
                        onDelete = { viewModel.deleteCashSale(s.id) },
                    ),
                )
            }
            filteredExpenses.forEach { e ->
                add(
                    LedgerItem(
                        id = "exp_${e.id}",
                        title = e.title,
                        subtitle = e.category.replaceFirstChar { it.uppercase() },
                        amount = e.amount,
                        isInflow = false,
                        paymentMethod = e.paymentMethod,
                        timestampMillis = e.createdAtMillis,
                        onDelete = { viewModel.deleteExpense(e.id) },
                    ),
                )
            }
        }.sortedByDescending { it.timestampMillis }
    }

    fun buildCsv(): String = buildString {
        appendLine("Type,Title,Detail,Amount_ZMW,Payment,Timestamp")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        ledger.forEach { item ->
            val type = if (item.isInflow) "IN" else "OUT"
            appendLine("$type,\"${item.title.replace("\"", "\"\"")}\",\"${item.subtitle}\",${"%.2f".format(Locale.US, item.amount)},${item.paymentMethod},${fmt.format(Date(item.timestampMillis))}")
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Segmented period control
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FinancePeriod.entries.forEach { p ->
                            val selected = p == period
                            Surface(
                                onClick = { period = p },
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) cs.surface else cs.surfaceVariant.copy(alpha = 0f),
                                shadowElevation = if (selected) 1.dp else 0.dp,
                                modifier = Modifier.weight(1f).testTag("finance_period_${p.name.lowercase()}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(vertical = 8.dp),
                                ) {
                                    Text(
                                        text = p.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        color = if (selected) cs.onSurface else cs.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Clean Minimalist Net Profit Hero
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Net Profit",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSurfaceVariant,
                            )
                            Text(
                                text = PricingEngine.formatKwacha(netProfit),
                                style = MaterialTheme.typography.headlineLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                ),
                                color = if (netProfit >= 0) cs.onSurface else cs.error,
                            )
                        }

                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = sc.online, modifier = Modifier.size(14.dp))
                                    Text("Revenue", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                                Text(
                                    PricingEngine.formatKwacha(totalIn),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold),
                                    color = sc.online,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = cs.error, modifier = Modifier.size(14.dp))
                                    Text("Expenses", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                                Text(
                                    PricingEngine.formatKwacha(totalOut),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold),
                                    color = cs.error,
                                )
                            }
                        }

                        // Inline minimal payment breakdown
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Cash ${PricingEngine.formatKwacha(paymentBreakdown.first)}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text("MoMo ${PricingEngine.formatKwacha(paymentBreakdown.second)}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            if (paymentBreakdown.third > 0.0) {
                                Text("Other ${PricingEngine.formatKwacha(paymentBreakdown.third)}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Compact Action Row (+ Sale, + Expense, CSV)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Button(
                        onClick = { showAddSale = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("add_sale_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Sale")
                    }
                    OutlinedButton(
                        onClick = { showAddExpense = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(46.dp).testTag("add_expense_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Expense")
                    }
                    Surface(
                        onClick = {
                            if (ledger.isEmpty()) {
                                onMessage("Nothing to export yet.")
                            } else {
                                onExportCsv(buildCsv())
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        color = cs.surface,
                        modifier = Modifier.size(46.dp).testTag("export_csv_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Export CSV", tint = cs.onSurface)
                        }
                    }
                }
            }

            // Minimalist 7-Day Bar Chart
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Last 7 Days",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        val maxVal = sevenDayBars.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(10.0) ?: 10.0
                        val inColor = sc.online
                        val outColor = cs.error.copy(alpha = 0.65f)
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(88.dp),
                        ) {
                            val slotW = size.width / sevenDayBars.size
                            val barW = (slotW * 0.2f).coerceAtLeast(6f)
                            val gap = 4f
                            val baseline = size.height
                            sevenDayBars.forEachIndexed { idx, (_, dIn, dOut) ->
                                val cx = idx * slotW + slotW / 2f
                                val inH = ((dIn / maxVal).toFloat() * (baseline - 6f)).coerceAtLeast(if (dIn > 0) 4f else 2f)
                                val outH = ((dOut / maxVal).toFloat() * (baseline - 6f)).coerceAtLeast(if (dOut > 0) 4f else 2f)
                                drawRoundRect(
                                    color = inColor,
                                    topLeft = Offset(cx - barW - gap / 2f, baseline - inH),
                                    size = Size(barW, inH),
                                    cornerRadius = CornerRadius(4f, 4f),
                                )
                                drawRoundRect(
                                    color = outColor,
                                    topLeft = Offset(cx + gap / 2f, baseline - outH),
                                    size = Size(barW, outH),
                                    cornerRadius = CornerRadius(4f, 4f),
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
                            sevenDayBars.forEach { (lbl, _, _) ->
                                Text(lbl, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            // Hairline-divided Ledger
            item {
                Text(
                    text = "Activity",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surface,
                    border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (ledger.isEmpty()) {
                        Text(
                            text = "No transactions in this period yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(20.dp),
                        )
                    } else {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            val dateFmt = remember { SimpleDateFormat("MMM d · HH:mm", Locale.getDefault()) }
                            ledger.forEachIndexed { idx, item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (item.isInflow) sc.onlineContainer else cs.errorContainer.copy(alpha = 0.7f)),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (item.isInflow) Icons.Rounded.ArrowDownward else Icons.Rounded.ArrowUpward,
                                            contentDescription = null,
                                            tint = if (item.isInflow) sc.online else cs.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = cs.onSurface,
                                        )
                                        Text(
                                            text = "${item.subtitle} · ${dateFmt.format(Date(item.timestampMillis))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = "${if (item.isInflow) "+" else "−"}${PricingEngine.formatKwacha(item.amount)}",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = if (item.isInflow) sc.online else cs.error,
                                    )
                                    if (item.onDelete != null) {
                                        IconButton(onClick = item.onDelete) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (idx < ledger.lastIndex) {
                                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSale) {
        AddSaleDialog(
            onDismiss = { showAddSale = false },
            onSave = { desc, pages, amount, method ->
                viewModel.addCashSale(desc, pages, amount, method)
                showAddSale = false
                onMessage("Sale recorded.")
            },
        )
    }
    if (showAddExpense) {
        AddExpenseDialog(
            onDismiss = { showAddExpense = false },
            onSave = { title, cat, amount, method, note ->
                viewModel.addExpense(title, cat, amount, method, note)
                showAddExpense = false
                onMessage("Expense recorded.")
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSaleDialog(
    onDismiss: () -> Unit,
    onSave: (String, Int, Double, String) -> Unit,
) {
    var desc by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf("1") }
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("cash") }
    val amt = amount.toDoubleOrNull() ?: 0.0
    val sc = LocalStatusColors.current

    PrintEasyModalSheet(
        title = "Record Walk-In Sale",
        subtitle = "Log quick cash or mobile money counter jobs.",
        icon = Icons.Rounded.ArrowDownward,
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
                    enabled = amt > 0.0,
                    onClick = {
                        onSave(desc.ifBlank { "Walk-in print job" }, pages.toIntOrNull()?.coerceAtLeast(1) ?: 1, amt, method)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) { Text("Save Sale") }
            }
        },
    ) {
        ModalSectionCard(title = "Sale Details") {
            OutlinedTextField(
                value = desc,
                onValueChange = { desc = it },
                label = { Text("Description") },
                placeholder = { Text("e.g. Photocopy & binding") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pages,
                    onValueChange = { pages = it.filter(Char::isDigit) },
                    label = { Text("Pages") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(0.9f),
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Amount (K)") },
                    prefix = { Text("K") },
                    textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1.1f),
                )
            }
        }
        ModalSectionCard(title = "Payment Method") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = method == "cash", onClick = { method = "cash" }, label = { Text("Cash") })
                FilterChip(selected = method == "airtel_money", onClick = { method = "airtel_money" }, label = { Text("Airtel") })
                FilterChip(selected = method == "mtn_momo", onClick = { method = "mtn_momo" }, label = { Text("MTN") })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddExpenseDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Double, String, String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("paper") }
    var amount by remember { mutableStateOf("") }
    var method by remember { mutableStateOf("cash") }
    var note by remember { mutableStateOf("") }
    val cats = listOf("paper", "ink", "electricity", "rent", "delivery", "maintenance", "other")
    val amt = amount.toDoubleOrNull() ?: 0.0

    PrintEasyModalSheet(
        title = "Record Expense",
        subtitle = "Track supplies, power, rent, and maintenance costs.",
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
                    enabled = title.isNotBlank() && amt > 0.0,
                    onClick = {
                        onSave(title, category, amt, method, note)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.5f).height(50.dp),
                ) { Text("Save Expense") }
            }
        },
    ) {
        ModalSectionCard(title = "Expense Details") {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Item / Expense") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                label = { Text("Amount (K)") },
                prefix = { Text("K") },
                textStyle = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        ModalSectionCard(title = "Category & Payment") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                cats.forEach { c ->
                    FilterChip(
                        selected = category == c,
                        onClick = { category = c },
                        label = { Text(c.replaceFirstChar { it.uppercase() }) },
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = method == "cash", onClick = { method = "cash" }, label = { Text("Cash") })
                FilterChip(selected = method == "airtel_money", onClick = { method = "airtel_money" }, label = { Text("Airtel") })
                FilterChip(selected = method == "mtn_momo", onClick = { method = "mtn_momo" }, label = { Text("MTN") })
            }
        }
    }
}
