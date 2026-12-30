package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.domain.OrderStatus
import com.example.domain.PricingEngine
import com.example.ui.theme.LocalStatusColors
import com.example.viewmodel.ShopOwnerState
import com.example.viewmodel.ShopOwnerViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun FinanceScreen(
    state: ShopOwnerState,
    viewModel: ShopOwnerViewModel,
    onExportCsv: (fileName: String, csv: String) -> Unit,
    onMessage: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.US) }

    var showTrendDialog by remember { mutableStateOf(false) }
    var showAddSaleDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var filterTab by remember { mutableStateOf("overview") } // overview | sales | expenses

    val completedRevenue = remember(state.orders) {
        state.orders.filter { it.status == OrderStatus.COMPLETED.key }.sumOf { it.shopPayout }
    }
    val walkInRevenue = remember(state.cashSales) { state.cashSales.sumOf { it.amount } }
    val totalIncome = completedRevenue + walkInRevenue
    val totalExpenses = remember(state.expenses) { state.expenses.sumOf { it.amount } }
    val netProfit = totalIncome - totalExpenses

    val buildCsv: () -> String = {
        buildString {
            appendLine("Type,Date,Description,CategoryOrMethod,Amount_ZMW")
            state.orders.filter { it.status == OrderStatus.COMPLETED.key }.forEach { o ->
                val d = dateFmt.format(Date(o.updatedAtMillis)).replace(",", " ")
                appendLine("Order,\"$d\",\"#${o.pickupCode} ${o.fileName.replace("\"", "'")}\",${o.paymentMethod},${String.format(Locale.US, "%.2f", o.shopPayout)}")
            }
            state.cashSales.forEach { s ->
                val d = dateFmt.format(Date(s.createdAtMillis)).replace(",", " ")
                appendLine("CashSale,\"$d\",\"${s.description.replace("\"", "'")}\",${s.paymentMethod},${String.format(Locale.US, "%.2f", s.amount)}")
            }
            state.expenses.forEach { e ->
                val d = dateFmt.format(Date(e.createdAtMillis)).replace(",", " ")
                appendLine("Expense,\"$d\",\"${e.title.replace("\"", "'")}\",${e.category},-${String.format(Locale.US, "%.2f", e.amount)}")
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FinanceKpiCard("Money In", PricingEngine.formatKwacha(totalIncome), "Orders + Walk-ins", sc.online, Modifier.weight(1f))
                    FinanceKpiCard("Money Out", PricingEngine.formatKwacha(totalExpenses), "${state.expenses.size} expense(s)", cs.error, Modifier.weight(1f))
                }
            }
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (netProfit >= 0) sc.onlineContainer else cs.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Net ${if (netProfit >= 0) "Profit" else "Loss"}", style = MaterialTheme.typography.labelMedium)
                            Text(
                                PricingEngine.formatKwacha(netProfit),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (netProfit >= 0) sc.onOnlineContainer else cs.onErrorContainer,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = { showTrendDialog = true }, modifier = Modifier.testTag("finance_trend_button")) {
                                Icon(Icons.Rounded.ShowChart, contentDescription = "Money flow trend chart")
                            }
                            IconButton(
                                onClick = {
                                    onExportCsv("printeasy_finance.csv", buildCsv())
                                    onMessage("Prepared finance CSV export.")
                                },
                                modifier = Modifier.testTag("finance_export_csv_button"),
                            ) {
                                Icon(Icons.Rounded.Download, contentDescription = "Export finance CSV")
                            }
                        }
                    }
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { showAddSaleDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_cash_sale_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cash Sale")
                    }
                    OutlinedButton(
                        onClick = { showAddExpenseDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("add_expense_button"),
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Expense")
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filterTab == "overview", onClick = { filterTab = "overview" }, label = { Text("Overview") })
                    FilterChip(selected = filterTab == "sales", onClick = { filterTab = "sales" }, label = { Text("Sales (${state.cashSales.size})") })
                    FilterChip(selected = filterTab == "expenses", onClick = { filterTab = "expenses" }, label = { Text("Expenses (${state.expenses.size})") })
                }
            }

            if (filterTab == "overview" || filterTab == "sales") {
                item {
                    Text("Recent Walk-In Sales", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                if (state.cashSales.isEmpty()) {
                    item {
                        Text("No walk-in cash sales recorded yet.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                } else {
                    items(state.cashSales.sortedByDescending { it.createdAtMillis }, key = { "sale_${it.id}" }) { sale ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surface,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(sale.description, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${sale.pages}p · ${sale.paymentMethod.replace('_', ' ').uppercase()} · ${dateFmt.format(Date(sale.createdAtMillis))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                Text(PricingEngine.formatKwacha(sale.amount), fontWeight = FontWeight.Bold, color = sc.online)
                                IconButton(onClick = { viewModel.deleteCashSale(sale.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete sale", tint = cs.error)
                                }
                            }
                        }
                    }
                }
            }

            if (filterTab == "overview" || filterTab == "expenses") {
                item {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = cs.outlineVariant.copy(alpha = 0.5f))
                    Text("Recent Expenses", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                }
                if (state.expenses.isEmpty()) {
                    item {
                        Text("No expenses recorded yet.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                } else {
                    items(state.expenses.sortedByDescending { it.createdAtMillis }, key = { "exp_${it.id}" }) { exp ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.surface,
                            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(exp.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        "${exp.category.uppercase()} · ${exp.paymentMethod.replace('_', ' ').uppercase()} · ${dateFmt.format(Date(exp.createdAtMillis))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                Text("-${PricingEngine.formatKwacha(exp.amount)}", fontWeight = FontWeight.Bold, color = cs.error)
                                IconButton(onClick = { viewModel.deleteExpense(exp.id) }) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete expense", tint = cs.error)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTrendDialog) {
        CashFlowTrendDialog(state = state, onDismiss = { showTrendDialog = false })
    }

    if (showAddSaleDialog) {
        var desc by remember { mutableStateOf("") }
        var pagesText by remember { mutableStateOf("1") }
        var amountText by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("cash") }
        AlertDialog(
            onDismissRequest = { showAddSaleDialog = false },
            title = { Text("Record Walk-In Sale") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(desc, { desc = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(pagesText, { pagesText = it.filter(Char::isDigit) }, label = { Text("Pages") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (K)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("cash" to "Cash", "mtn_momo" to "MTN", "airtel_money" to "Airtel").forEach { (k, l) ->
                            FilterChip(selected = method == k, onClick = { method = k }, label = { Text(l) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt <= 0.0) { onMessage("Enter a valid amount."); return@Button }
                    viewModel.addCashSale(desc.ifBlank { "Walk-in print" }, pagesText.toIntOrNull()?.coerceAtLeast(1) ?: 1, amt, method)
                    showAddSaleDialog = false
                    onMessage("Sale saved.")
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddSaleDialog = false }) { Text("Cancel") } },
        )
    }

    if (showAddExpenseDialog) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("paper") }
        var amountText by remember { mutableStateOf("") }
        var method by remember { mutableStateOf("cash") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddExpenseDialog = false },
            title = { Text("Record Expense") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Expense title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(amountText, { amountText = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Amount (K)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("paper", "toner", "electricity", "other").forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.replaceFirstChar { it.uppercase() }) })
                        }
                    }
                    OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (title.isBlank() || amt <= 0.0) { onMessage("Enter title and valid amount."); return@Button }
                    viewModel.addExpense(title.trim(), category, amt, method, note.trim())
                    showAddExpenseDialog = false
                    onMessage("Expense saved.")
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddExpenseDialog = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun FinanceKpiCard(title: String, value: String, subtitle: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = accent)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CashFlowTrendDialog(
    state: ShopOwnerState,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val sc = LocalStatusColors.current
    var rangeDays by remember { mutableStateOf(14) }
    val series = remember(state.orders, state.cashSales, state.expenses, rangeDays) {
        val cal = Calendar.getInstance()
        val fmt = SimpleDateFormat("d/M", Locale.US)
        (rangeDays - 1 downTo 0).map { ago ->
            val start = (cal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                add(Calendar.DAY_OF_YEAR, -ago)
            }.timeInMillis
            val end = start + 86_400_000L
            val rev = state.orders.filter { it.status == OrderStatus.COMPLETED.key && it.updatedAtMillis in start until end }.sumOf { it.shopPayout } +
                state.cashSales.filter { it.createdAtMillis in start until end }.sumOf { it.amount }
            val exp = state.expenses.filter { it.createdAtMillis in start until end }.sumOf { it.amount }
            Triple(fmt.format(Date(start)), rev, exp)
        }
    }
    val totalRev = series.sumOf { it.second }
    val totalExp = series.sumOf { it.third }
    val net = totalRev - totalExp

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Money Flow Over Time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7 to "7D", 14 to "14D", 30 to "30D", 90 to "90D").forEach { (days, lbl) ->
                        FilterChip(selected = rangeDays == days, onClick = { rangeDays = days }, label = { Text(lbl) })
                    }
                }
                val maxVal = series.maxOfOrNull { maxOf(it.second, it.third) }?.coerceAtLeast(10.0) ?: 10.0
                val revColor = sc.online
                val expColor = cs.error
                Canvas(
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                ) {
                    val stepX = if (series.size <= 1) size.width else size.width / (series.size - 1).toFloat()
                    val baseline = size.height - 8f
                    val revPath = Path()
                    val expPath = Path()
                    series.forEachIndexed { idx, (_, r, e) ->
                        val x = idx * stepX
                        val rY = baseline - ((r / maxVal).toFloat() * (baseline - 12f))
                        val eY = baseline - ((e / maxVal).toFloat() * (baseline - 12f))
                        if (idx == 0) { revPath.moveTo(x, rY); expPath.moveTo(x, eY) }
                        else { revPath.lineTo(x, rY); expPath.lineTo(x, eY) }
                    }
                    drawLine(color = Color.Gray.copy(alpha = 0.25f), start = Offset(0f, baseline), end = Offset(size.width, baseline), strokeWidth = 2f)
                    drawPath(path = revPath, color = revColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
                    drawPath(path = expPath, color = expColor, style = Stroke(width = 4f, cap = StrokeCap.Round))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(series.firstOrNull()?.first.orEmpty(), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Text(series.lastOrNull()?.first.orEmpty(), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Revenue: ${PricingEngine.formatKwacha(totalRev)}", style = MaterialTheme.typography.labelSmall, color = revColor, fontWeight = FontWeight.Bold)
                    Text("Expenses: ${PricingEngine.formatKwacha(totalExp)}", style = MaterialTheme.typography.labelSmall, color = expColor, fontWeight = FontWeight.Bold)
                }
                Text(
                    "Net ${if (net >= 0) "Profit" else "Loss"}: ${PricingEngine.formatKwacha(net)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (net >= 0) revColor else expColor,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
