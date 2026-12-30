package com.example.domain

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.B2bWalletEntity
import com.example.data.CashSaleEntity
import com.example.data.ExpenseEntity
import com.example.data.OrderEntity
import com.example.data.ShopEntity
import com.example.data.SupplyItemEntity
import com.example.viewmodel.ShopOwnerState
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class FinancialReportType(
    val fileSlug: String,
    val title: String,
    val subtitle: String,
) {
    BALANCE_SHEET(
        fileSlug = "balance_sheet",
        title = "Balance Sheet",
        subtitle = "Assets, liabilities, receivables & owner equity snapshot",
    ),
    PROFIT_AND_LOSS(
        fileSlug = "profit_and_loss",
        title = "Profit & Loss Statement",
        subtitle = "Revenue, operating expenses, net profit & margin",
    ),
    CASH_FLOW(
        fileSlug = "cash_flow_statement",
        title = "Cash Flow Statement",
        subtitle = "Money in vs money out grouped by payment method",
    ),
    SALES_LEDGER(
        fileSlug = "sales_orders_ledger",
        title = "Sales & Orders Ledger",
        subtitle = "Completed print orders & walk-in cash sales itemized",
    ),
    EXPENSE_LOG(
        fileSlug = "expense_log",
        title = "Operating Expense Log",
        subtitle = "All business expenses with category totals",
    ),
    INVENTORY_VALUATION(
        fileSlug = "inventory_valuation",
        title = "Supplies & Inventory Valuation",
        subtitle = "Paper, toner & consumables stock value + low-stock flags",
    ),
}

enum class ReportPeriod(val label: String) {
    ALL_TIME("All Time"),
    THIS_MONTH("This Month"),
    LAST_30_DAYS("Last 30D"),
    LAST_7_DAYS("Last 7D"),
    TODAY("Today"),
}

enum class ReportExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF Document", "pdf", "application/pdf"),
    CSV("Spreadsheet (CSV)", "csv", "text/csv"),
}

data class SavedReportFile(
    val displayName: String,
    val locationLabel: String,
    val uri: Uri?,
)

private data class ReportDataSlice(
    val shopName: String,
    val shopCode: String,
    val shopLocation: String,
    val shopPhone: String,
    val periodLabel: String,
    val generatedLabel: String,
    val completedOrders: List<OrderEntity>,
    val pendingOrders: List<OrderEntity>,
    val cashSales: List<CashSaleEntity>,
    val expenses: List<ExpenseEntity>,
    val supplies: List<SupplyItemEntity>,
    val wallets: List<B2bWalletEntity>,
) {
    val ordersRevenue: Double = completedOrders.sumOf { it.shopPayout }
    val walkInRevenue: Double = cashSales.sumOf { it.amount }
    val totalRevenue: Double = ordersRevenue + walkInRevenue
    val totalExpenses: Double = expenses.sumOf { it.amount }
    val netProfit: Double = totalRevenue - totalExpenses
    val marginPercent: Double = if (totalRevenue > 0.0) (netProfit / totalRevenue) * 100.0 else 0.0
    val pendingReceivables: Double = pendingOrders.sumOf { it.shopPayout }
    val unsettledFees: Double = completedOrders.filter { !it.commissionSettled }.sumOf { it.platformFee }
    val suppliesValue: Double = supplies.sumOf { it.quantity * it.unitCostZmw }
    val b2bPrepaidLiability: Double = wallets.sumOf { it.balanceZmw.coerceAtLeast(0.0) }
}

object FinancialReportExporter {

    private val shortDateFmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
    private val dateTimeFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US)
    private val fileStampFmt = SimpleDateFormat("yyyyMMdd", Locale.US)

    private const val PAGE_W = 595 // A4 width in PostScript points (72 dpi)
    private const val PAGE_H = 842 // A4 height in PostScript points
    private const val MARGIN = 36f
    private const val CONTENT_W = PAGE_W - MARGIN * 2

    fun saveReportsToDownloads(
        context: Context,
        state: ShopOwnerState,
        reportTypes: List<FinancialReportType>,
        period: ReportPeriod,
        format: ReportExportFormat,
    ): Result<List<SavedReportFile>> = runCatching {
        require(reportTypes.isNotEmpty()) { "Select at least one financial document." }
        val slice = buildSlice(state, period)
        val stamp = fileStampFmt.format(Date())
        val shopSlug = slice.shopName.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "printeasy" }

        reportTypes.map { type ->
            val fileName = "${shopSlug}_${type.fileSlug}_${stamp}.${format.extension}"
            val bytes = when (format) {
                ReportExportFormat.PDF -> renderPdfBytes(slice, type)
                ReportExportFormat.CSV -> renderCsvBytes(slice, type)
            }
            writeToDownloads(context, fileName, format.mimeType, bytes)
        }
    }

    fun shareReports(
        context: Context,
        state: ShopOwnerState,
        reportTypes: List<FinancialReportType>,
        period: ReportPeriod,
        format: ReportExportFormat,
    ): Result<Int> = runCatching {
        require(reportTypes.isNotEmpty()) { "Select at least one financial document." }
        val slice = buildSlice(state, period)
        val stamp = fileStampFmt.format(Date())
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val uris = ArrayList<Uri>()

        reportTypes.forEach { type ->
            val safeName = "printeasy_${type.fileSlug}_${stamp}.${format.extension}"
            val file = File(dir, safeName)
            val bytes = when (format) {
                ReportExportFormat.PDF -> renderPdfBytes(slice, type)
                ReportExportFormat.CSV -> renderCsvBytes(slice, type)
            }
            file.writeBytes(bytes)
            uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        }

        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uris.first())
                putExtra(Intent.EXTRA_SUBJECT, "${slice.shopName} — ${reportTypes.first().title}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = format.mimeType
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                putExtra(Intent.EXTRA_SUBJECT, "${slice.shopName} — Financial Documents (${reportTypes.size})")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(Intent.createChooser(intent, "Share ${reportTypes.size} business document(s)"))
        uris.size
    }

    private fun buildSlice(state: ShopOwnerState, period: ReportPeriod): ReportDataSlice {
        val shop: ShopEntity? = state.shop
        val cutoff = periodStartMillis(period)
        val completed = state.orders
            .filter { it.status == OrderStatus.COMPLETED.key && it.updatedAtMillis >= cutoff }
            .sortedByDescending { it.updatedAtMillis }
        val pending = state.orders
            .filter {
                it.status != OrderStatus.COMPLETED.key &&
                    it.status != OrderStatus.CANCELLED.key &&
                    it.createdAtMillis >= cutoff
            }
            .sortedByDescending { it.createdAtMillis }
        val sales = state.cashSales
            .filter { it.createdAtMillis >= cutoff }
            .sortedByDescending { it.createdAtMillis }
        val expenses = state.expenses
            .filter { it.createdAtMillis >= cutoff }
            .sortedByDescending { it.createdAtMillis }

        return ReportDataSlice(
            shopName = shop?.name?.ifBlank { "Print Easy Shop" } ?: "Print Easy Shop",
            shopCode = shop?.shopCode.orEmpty(),
            shopLocation = shop?.location.orEmpty(),
            shopPhone = shop?.phone.orEmpty(),
            periodLabel = period.label,
            generatedLabel = dateTimeFmt.format(Date()),
            completedOrders = completed,
            pendingOrders = pending,
            cashSales = sales,
            expenses = expenses,
            supplies = state.supplies.sortedBy { it.name.lowercase(Locale.US) },
            wallets = state.b2bWallets.sortedBy { it.orgName.lowercase(Locale.US) },
        )
    }

    private fun periodStartMillis(period: ReportPeriod): Long {
        if (period == ReportPeriod.ALL_TIME) return 0L
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        when (period) {
            ReportPeriod.TODAY -> Unit
            ReportPeriod.LAST_7_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -6)
            ReportPeriod.LAST_30_DAYS -> cal.add(Calendar.DAY_OF_YEAR, -29)
            ReportPeriod.THIS_MONTH -> cal.set(Calendar.DAY_OF_MONTH, 1)
            ReportPeriod.ALL_TIME -> return 0L
        }
        return cal.timeInMillis
    }

    private fun writeToDownloads(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): SavedReportFile {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/PrintEasy")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads.")
            resolver.openOutputStream(uri)?.use { out ->
                out.write(bytes)
                out.flush()
            } ?: error("Could not write file to Downloads.")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            SavedReportFile(fileName, "Downloads/PrintEasy/$fileName", uri)
        } else {
            val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
            val folder = File(baseDir, "PrintEasy").apply { mkdirs() }
            val file = File(folder, fileName)
            file.writeBytes(bytes)
            SavedReportFile(fileName, file.absolutePath, Uri.fromFile(file))
        }
    }

    // -------------------------------------------------------------------------
    // PDF Rendering (Android native PdfDocument — clean, printable A4 reports)
    // -------------------------------------------------------------------------
    private fun renderPdfBytes(slice: ReportDataSlice, type: FinancialReportType): ByteArray {
        val doc = PdfDocument()
        val writer = PdfPageWriter(doc, slice, type)
        writer.drawReportHeader()

        when (type) {
            FinancialReportType.BALANCE_SHEET -> drawBalanceSheet(writer, slice)
            FinancialReportType.PROFIT_AND_LOSS -> drawProfitAndLoss(writer, slice)
            FinancialReportType.CASH_FLOW -> drawCashFlow(writer, slice)
            FinancialReportType.SALES_LEDGER -> drawSalesLedger(writer, slice)
            FinancialReportType.EXPENSE_LOG -> drawExpenseLog(writer, slice)
            FinancialReportType.INVENTORY_VALUATION -> drawInventoryValuation(writer, slice)
        }

        writer.finishAllPages()
        return ByteArrayOutputStream().use { out ->
            doc.writeTo(out)
            doc.close()
            out.toByteArray()
        }
    }

    private fun drawBalanceSheet(w: PdfPageWriter, s: ReportDataSlice) {
        val cashOnHand = s.netProfit.coerceAtLeast(0.0)
        val totalAssets = cashOnHand + s.pendingReceivables + s.suppliesValue
        val overdraft = if (s.netProfit < 0.0) -s.netProfit else 0.0
        val totalLiabilities = s.unsettledFees + s.b2bPrepaidLiability + overdraft
        val ownerEquity = totalAssets - totalLiabilities

        w.drawKpiRow(
            listOf(
                "Total Assets" to PricingEngine.formatKwacha(totalAssets),
                "Total Liabilities" to PricingEngine.formatKwacha(totalLiabilities),
                "Owner's Equity" to PricingEngine.formatKwacha(ownerEquity),
            ),
        )

        w.drawSectionTitle("ASSETS")
        w.drawTwoColRow("Net Cash & Mobile Money (from recorded sales less expenses)", PricingEngine.formatKwacha(cashOnHand))
        w.drawTwoColRow("Accounts Receivable (${s.pendingOrders.size} open print order(s))", PricingEngine.formatKwacha(s.pendingReceivables))
        w.drawTwoColRow("Inventory & Supplies (${s.supplies.size} stocked item(s))", PricingEngine.formatKwacha(s.suppliesValue))
        w.drawTotalRow("TOTAL ASSETS", PricingEngine.formatKwacha(totalAssets))

        w.space(12f)
        w.drawSectionTitle("LIABILITIES")
        w.drawTwoColRow("Platform Fees Payable (unsettled completed orders)", PricingEngine.formatKwacha(s.unsettledFees))
        w.drawTwoColRow("Prepaid Customer B2B Wallets (${s.wallets.size} org(s))", PricingEngine.formatKwacha(s.b2bPrepaidLiability))
        if (overdraft > 0.0) {
            w.drawTwoColRow("Operating Deficit / Cash Shortfall", PricingEngine.formatKwacha(overdraft))
        }
        w.drawTotalRow("TOTAL LIABILITIES", PricingEngine.formatKwacha(totalLiabilities))

        w.space(12f)
        w.drawSectionTitle("OWNER'S EQUITY")
        w.drawTwoColRow("Retained Earnings & Net Shop Capital (Assets - Liabilities)", PricingEngine.formatKwacha(ownerEquity))
        w.drawTotalRow("TOTAL LIABILITIES & EQUITY", PricingEngine.formatKwacha(totalLiabilities + ownerEquity))

        w.space(16f)
        w.drawFootnote("Note: Figures are compiled directly from recorded orders, walk-in sales, expenses, supplies unit costs, and B2B wallet balances inside Print Easy for the selected period (${s.periodLabel}). External bank loans or fixed equipment depreciation are not tracked unless added separately.")
    }

    private fun drawProfitAndLoss(w: PdfPageWriter, s: ReportDataSlice) {
        w.drawKpiRow(
            listOf(
                "Total Revenue" to PricingEngine.formatKwacha(s.totalRevenue),
                "Total Expenses" to PricingEngine.formatKwacha(s.totalExpenses),
                "Net ${if (s.netProfit >= 0) "Profit" else "Loss"}" to PricingEngine.formatKwacha(s.netProfit),
            ),
        )

        w.drawSectionTitle("REVENUE")
        w.drawTwoColRow("Completed Print Orders (${s.completedOrders.size} order(s))", PricingEngine.formatKwacha(s.ordersRevenue))
        w.drawTwoColRow("Walk-In Cash & Counter Sales (${s.cashSales.size} sale(s))", PricingEngine.formatKwacha(s.walkInRevenue))
        w.drawTotalRow("TOTAL REVENUE", PricingEngine.formatKwacha(s.totalRevenue))

        w.space(12f)
        w.drawSectionTitle("OPERATING EXPENSES BY CATEGORY")
        val byCat = s.expenses.groupBy { it.category.ifBlank { "other" }.lowercase(Locale.US) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .toList()
            .sortedByDescending { it.second }
        if (byCat.isEmpty()) {
            w.drawTwoColRow("No expenses recorded in this period", PricingEngine.formatKwacha(0.0))
        } else {
            byCat.forEach { (cat, sum) ->
                w.drawTwoColRow(cat.replaceFirstChar { it.uppercase() }, PricingEngine.formatKwacha(sum))
            }
        }
        w.drawTotalRow("TOTAL OPERATING EXPENSES", PricingEngine.formatKwacha(s.totalExpenses))

        w.space(12f)
        w.drawSectionTitle("BOTTOM LINE")
        w.drawTotalRow("NET ${if (s.netProfit >= 0) "PROFIT" else "LOSS"}", PricingEngine.formatKwacha(s.netProfit))
        w.drawTwoColRow("Net Profit Margin", String.format(Locale.US, "%.1f%%", s.marginPercent))
        w.drawTwoColRow("Total Completed Pages Printed", s.completedOrders.sumOf { it.totalPages * it.copies }.plus(s.cashSales.sumOf { it.pages }).toString())
    }

    private fun drawCashFlow(w: PdfPageWriter, s: ReportDataSlice) {
        w.drawKpiRow(
            listOf(
                "Cash Inflows" to PricingEngine.formatKwacha(s.totalRevenue),
                "Cash Outflows" to PricingEngine.formatKwacha(s.totalExpenses),
                "Net Cash Flow" to PricingEngine.formatKwacha(s.netProfit),
            ),
        )

        val inflowsByMethod = mutableMapOf<String, Double>()
        s.completedOrders.forEach {
            val k = formatMethod(it.paymentMethod)
            inflowsByMethod[k] = (inflowsByMethod[k] ?: 0.0) + it.shopPayout
        }
        s.cashSales.forEach {
            val k = formatMethod(it.paymentMethod)
            inflowsByMethod[k] = (inflowsByMethod[k] ?: 0.0) + it.amount
        }

        val outflowsByMethod = mutableMapOf<String, Double>()
        s.expenses.forEach {
            val k = formatMethod(it.paymentMethod)
            outflowsByMethod[k] = (outflowsByMethod[k] ?: 0.0) + it.amount
        }

        w.drawSectionTitle("CASH INFLOWS BY PAYMENT CHANNEL")
        if (inflowsByMethod.isEmpty()) {
            w.drawTwoColRow("No cash inflows recorded", PricingEngine.formatKwacha(0.0))
        } else {
            inflowsByMethod.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                w.drawTwoColRow(k, PricingEngine.formatKwacha(v))
            }
        }
        w.drawTotalRow("TOTAL INFLOWS", PricingEngine.formatKwacha(s.totalRevenue))

        w.space(12f)
        w.drawSectionTitle("CASH OUTFLOWS BY PAYMENT CHANNEL")
        if (outflowsByMethod.isEmpty()) {
            w.drawTwoColRow("No cash outflows recorded", PricingEngine.formatKwacha(0.0))
        } else {
            outflowsByMethod.entries.sortedByDescending { it.value }.forEach { (k, v) ->
                w.drawTwoColRow(k, "-${PricingEngine.formatKwacha(v)}")
            }
        }
        w.drawTotalRow("TOTAL OUTFLOWS", "-${PricingEngine.formatKwacha(s.totalExpenses)}")

        w.space(12f)
        w.drawSectionTitle("NET POSITION BY CHANNEL")
        val allChannels = (inflowsByMethod.keys + outflowsByMethod.keys).sorted()
        allChannels.forEach { ch ->
            val net = (inflowsByMethod[ch] ?: 0.0) - (outflowsByMethod[ch] ?: 0.0)
            w.drawTwoColRow(ch, PricingEngine.formatKwacha(net))
        }
        w.drawTotalRow("NET CASH FLOW (${s.periodLabel.uppercase(Locale.US)})", PricingEngine.formatKwacha(s.netProfit))
    }

    private fun drawSalesLedger(w: PdfPageWriter, s: ReportDataSlice) {
        w.drawKpiRow(
            listOf(
                "Print Orders" to "${s.completedOrders.size}",
                "Walk-In Sales" to "${s.cashSales.size}",
                "Combined Sales" to PricingEngine.formatKwacha(s.totalRevenue),
            ),
        )

        w.drawSectionTitle("COMPLETED PRINT ORDERS")
        w.drawTableHeader(listOf("Date" to 0.17f, "Code / File" to 0.37f, "Customer" to 0.18f, "Method" to 0.13f, "Amount" to 0.15f))
        if (s.completedOrders.isEmpty()) {
            w.drawTwoColRow("No completed print orders in this period", "-")
        } else {
            s.completedOrders.forEach { o ->
                w.drawTableRow(
                    listOf(
                        shortDateFmt.format(Date(o.updatedAtMillis)) to 0.17f,
                        "#${o.pickupCode} ${o.fileName}" to 0.37f,
                        o.customerName.ifBlank { "Walk-in" } to 0.18f,
                        formatMethod(o.paymentMethod) to 0.13f,
                        PricingEngine.formatKwacha(o.shopPayout) to 0.15f,
                    ),
                )
            }
        }
        w.drawTotalRow("PRINT ORDERS SUBTOTAL", PricingEngine.formatKwacha(s.ordersRevenue))

        w.space(12f)
        w.drawSectionTitle("WALK-IN CASH SALES")
        w.drawTableHeader(listOf("Date" to 0.18f, "Description" to 0.44f, "Pages" to 0.09f, "Method" to 0.14f, "Amount" to 0.15f))
        if (s.cashSales.isEmpty()) {
            w.drawTwoColRow("No walk-in cash sales in this period", "-")
        } else {
            s.cashSales.forEach { sale ->
                w.drawTableRow(
                    listOf(
                        shortDateFmt.format(Date(sale.createdAtMillis)) to 0.18f,
                        sale.description to 0.44f,
                        sale.pages.toString() to 0.09f,
                        formatMethod(sale.paymentMethod) to 0.14f,
                        PricingEngine.formatKwacha(sale.amount) to 0.15f,
                    ),
                )
            }
        }
        w.drawTotalRow("WALK-IN SUBTOTAL", PricingEngine.formatKwacha(s.walkInRevenue))
    }

    private fun drawExpenseLog(w: PdfPageWriter, s: ReportDataSlice) {
        w.drawKpiRow(
            listOf(
                "Entries" to "${s.expenses.size}",
                "Total Spent" to PricingEngine.formatKwacha(s.totalExpenses),
                "Top Category" to (
                    s.expenses.groupBy { it.category }
                        .maxByOrNull { (_, l) -> l.sumOf { it.amount } }
                        ?.key?.replaceFirstChar { it.uppercase() } ?: "None"
                    ),
            ),
        )

        w.drawSectionTitle("ITEMIZED EXPENSES")
        w.drawTableHeader(listOf("Date" to 0.17f, "Expense / Note" to 0.37f, "Category" to 0.16f, "Method" to 0.15f, "Amount" to 0.15f))
        if (s.expenses.isEmpty()) {
            w.drawTwoColRow("No expenses recorded in this period", "-")
        } else {
            s.expenses.forEach { e ->
                val label = if (e.note.isBlank()) e.title else "${e.title} (${e.note})"
                w.drawTableRow(
                    listOf(
                        shortDateFmt.format(Date(e.createdAtMillis)) to 0.17f,
                        label to 0.37f,
                        e.category.replaceFirstChar { it.uppercase() } to 0.16f,
                        formatMethod(e.paymentMethod) to 0.15f,
                        PricingEngine.formatKwacha(e.amount) to 0.15f,
                    ),
                )
            }
        }
        w.drawTotalRow("TOTAL EXPENSES", PricingEngine.formatKwacha(s.totalExpenses))
    }

    private fun drawInventoryValuation(w: PdfPageWriter, s: ReportDataSlice) {
        val lowCount = s.supplies.count { it.quantity <= it.lowThreshold }
        w.drawKpiRow(
            listOf(
                "Tracked Items" to "${s.supplies.size}",
                "Low-Stock Alerts" to "$lowCount",
                "Stock Value" to PricingEngine.formatKwacha(s.suppliesValue),
            ),
        )

        w.drawSectionTitle("SUPPLIES & CONSUMABLES")
        w.drawTableHeader(listOf("Item Name" to 0.30f, "Category" to 0.15f, "Qty" to 0.16f, "Unit Cost" to 0.14f, "Value" to 0.15f, "Flag" to 0.10f))
        if (s.supplies.isEmpty()) {
            w.drawTwoColRow("No supplies added yet in Operations Hub → Supplies", "-")
        } else {
            s.supplies.forEach { item ->
                val valTotal = item.quantity * item.unitCostZmw
                val flag = if (item.quantity <= item.lowThreshold) "LOW" else "OK"
                w.drawTableRow(
                    listOf(
                        item.name to 0.30f,
                        item.category.replaceFirstChar { it.uppercase() } to 0.15f,
                        "${formatQty(item.quantity)} ${item.unit}" to 0.16f,
                        PricingEngine.formatKwacha(item.unitCostZmw) to 0.14f,
                        PricingEngine.formatKwacha(valTotal) to 0.15f,
                        flag to 0.10f,
                    ),
                )
            }
        }
        w.drawTotalRow("TOTAL INVENTORY VALUE", PricingEngine.formatKwacha(s.suppliesValue))
    }

    // -------------------------------------------------------------------------
    // CSV Rendering (when user explicitly chooses Spreadsheet / CSV)
    // -------------------------------------------------------------------------
    private fun renderCsvBytes(s: ReportDataSlice, type: FinancialReportType): ByteArray {
        val csv = buildString {
            appendLine("# ${s.shopName} — ${type.title} (${s.periodLabel}) — Generated ${s.generatedLabel}")
            when (type) {
                FinancialReportType.BALANCE_SHEET -> {
                    val cashOnHand = s.netProfit.coerceAtLeast(0.0)
                    val totalAssets = cashOnHand + s.pendingReceivables + s.suppliesValue
                    val overdraft = if (s.netProfit < 0.0) -s.netProfit else 0.0
                    val totalLiab = s.unsettledFees + s.b2bPrepaidLiability + overdraft
                    val equity = totalAssets - totalLiab
                    appendLine("Section,LineItem,Amount_ZMW")
                    appendLine("Asset,Net Cash & Mobile Money,${fmtNum(cashOnHand)}")
                    appendLine("Asset,Accounts Receivable (Open Orders),${fmtNum(s.pendingReceivables)}")
                    appendLine("Asset,Supplies & Inventory Value,${fmtNum(s.suppliesValue)}")
                    appendLine("Asset,TOTAL ASSETS,${fmtNum(totalAssets)}")
                    appendLine("Liability,Platform Fees Payable,${fmtNum(s.unsettledFees)}")
                    appendLine("Liability,Prepaid B2B Wallets,${fmtNum(s.b2bPrepaidLiability)}")
                    if (overdraft > 0) appendLine("Liability,Operating Deficit,${fmtNum(overdraft)}")
                    appendLine("Liability,TOTAL LIABILITIES,${fmtNum(totalLiab)}")
                    appendLine("Equity,Owner's Equity (Net Capital),${fmtNum(equity)}")
                }
                FinancialReportType.PROFIT_AND_LOSS -> {
                    appendLine("Section,Item,Amount_ZMW")
                    appendLine("Revenue,Completed Print Orders,${fmtNum(s.ordersRevenue)}")
                    appendLine("Revenue,Walk-In Sales,${fmtNum(s.walkInRevenue)}")
                    appendLine("Revenue,TOTAL REVENUE,${fmtNum(s.totalRevenue)}")
                    s.expenses.groupBy { it.category }.forEach { (cat, list) ->
                        appendLine("Expense,${esc(cat)},${fmtNum(list.sumOf { it.amount })}")
                    }
                    appendLine("Expense,TOTAL EXPENSES,${fmtNum(s.totalExpenses)}")
                    appendLine("Net,NET PROFIT / LOSS,${fmtNum(s.netProfit)}")
                }
                FinancialReportType.CASH_FLOW -> {
                    appendLine("Direction,PaymentMethod,Amount_ZMW")
                    s.completedOrders.groupBy { formatMethod(it.paymentMethod) }.forEach { (m, l) ->
                        appendLine("Inflow (Orders),${esc(m)},${fmtNum(l.sumOf { it.shopPayout })}")
                    }
                    s.cashSales.groupBy { formatMethod(it.paymentMethod) }.forEach { (m, l) ->
                        appendLine("Inflow (Walk-ins),${esc(m)},${fmtNum(l.sumOf { it.amount })}")
                    }
                    s.expenses.groupBy { formatMethod(it.paymentMethod) }.forEach { (m, l) ->
                        appendLine("Outflow (Expenses),${esc(m)},-${fmtNum(l.sumOf { it.amount })}")
                    }
                    appendLine("Net,All Channels,${fmtNum(s.netProfit)}")
                }
                FinancialReportType.SALES_LEDGER -> {
                    appendLine("Type,Date,Reference,Customer,Method,Amount_ZMW")
                    s.completedOrders.forEach { o ->
                        appendLine("Order,${esc(shortDateFmt.format(Date(o.updatedAtMillis)))},${esc("#${o.pickupCode} ${o.fileName}")},${esc(o.customerName)},${esc(formatMethod(o.paymentMethod))},${fmtNum(o.shopPayout)}")
                    }
                    s.cashSales.forEach { sale ->
                        appendLine("WalkIn,${esc(shortDateFmt.format(Date(sale.createdAtMillis)))},${esc(sale.description)},Walk-in,${esc(formatMethod(sale.paymentMethod))},${fmtNum(sale.amount)}")
                    }
                }
                FinancialReportType.EXPENSE_LOG -> {
                    appendLine("Date,Title,Category,Method,Note,Amount_ZMW")
                    s.expenses.forEach { e ->
                        appendLine("${esc(shortDateFmt.format(Date(e.createdAtMillis)))},${esc(e.title)},${esc(e.category)},${esc(formatMethod(e.paymentMethod))},${esc(e.note)},${fmtNum(e.amount)}")
                    }
                }
                FinancialReportType.INVENTORY_VALUATION -> {
                    appendLine("Item,Category,Quantity,Unit,UnitCost_ZMW,TotalValue_ZMW,Status")
                    s.supplies.forEach { item ->
                        val status = if (item.quantity <= item.lowThreshold) "LOW" else "OK"
                        appendLine("${esc(item.name)},${esc(item.category)},${formatQty(item.quantity)},${esc(item.unit)},${fmtNum(item.unitCostZmw)},${fmtNum(item.quantity * item.unitCostZmw)},$status")
                    }
                }
            }
        }
        return csv.toByteArray(Charsets.UTF_8)
    }

    private fun fmtNum(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun formatQty(v: Double): String = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)

    private fun esc(raw: String): String = "\"${raw.replace("\"", "'").replace('\n', ' ')}\""

    private fun formatMethod(raw: String): String = when (raw.lowercase(Locale.US)) {
        "mtn_momo" -> "MTN MoMo"
        "airtel_money" -> "Airtel"
        "zamtel_money" -> "Zamtel"
        "card" -> "Card"
        "mobile_money" -> "MoMo"
        "escrow" -> "Escrow"
        else -> "Cash"
    }

    private class PdfPageWriter(
        private val doc: PdfDocument,
        private val slice: ReportDataSlice,
        private val type: FinancialReportType,
    ) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas = Canvas()
        private var y = MARGIN

        private val brandBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0D9488") }
        private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
        private val zebraPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#CBD5E1"); strokeWidth = 0.8f }
        private val whiteTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 18f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val whiteSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1"); textSize = 9.5f
        }
        private val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E"); textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B"); textSize = 9.5f
        }
        private val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textSize = 10f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B"); textSize = 8f
        }
        private val kpiLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569"); textSize = 8f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val kpiValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A"); textSize = 13f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private var rowIndex = 0

        init {
            startNewPage()
        }

        private fun startNewPage() {
            finishCurrentPage()
            pageNumber += 1
            val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNumber).create()
            val page = doc.startPage(info)
            currentPage = page
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            y = MARGIN
            if (pageNumber > 1) {
                canvas.drawText("${slice.shopName} — ${type.title} (cont.)", MARGIN, y + 10f, mutedPaint)
                y += 22f
                canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, linePaint)
                y += 12f
            }
        }

        private fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_H - MARGIN - 24f) {
                startNewPage()
            }
        }

        private fun finishCurrentPage() {
            currentPage?.let { page ->
                val c = page.canvas
                c.drawLine(MARGIN, PAGE_H - MARGIN - 12f, PAGE_W - MARGIN, PAGE_H - MARGIN - 12f, linePaint)
                c.drawText("Print Easy Business Report · Generated ${slice.generatedLabel}", MARGIN, PAGE_H - MARGIN + 2f, mutedPaint)
                val pText = "Page $pageNumber"
                c.drawText(pText, PAGE_W - MARGIN - mutedPaint.measureText(pText), PAGE_H - MARGIN + 2f, mutedPaint)
                doc.finishPage(page)
            }
            currentPage = null
        }

        fun finishAllPages() = finishCurrentPage()

        fun drawReportHeader() {
            canvas.drawRoundRect(MARGIN, y, PAGE_W - MARGIN, y + 72f, 8f, 8f, brandBgPaint)
            canvas.drawRect(MARGIN, y + 66f, PAGE_W - MARGIN, y + 72f, accentPaint)
            canvas.drawText(type.title, MARGIN + 16f, y + 28f, whiteTitlePaint)
            val shopLine = listOfNotNull(
                slice.shopName,
                slice.shopCode.takeIf { it.isNotBlank() }?.let { "Code: $it" },
                slice.shopLocation.takeIf { it.isNotBlank() },
            ).joinToString("  ·  ")
            canvas.drawText(fit(shopLine, whiteSubPaint, CONTENT_W - 140f), MARGIN + 16f, y + 46f, whiteSubPaint)
            val periodText = "Period: ${slice.periodLabel}"
            canvas.drawText(periodText, PAGE_W - MARGIN - 16f - whiteSubPaint.measureText(periodText), y + 28f, whiteSubPaint)
            canvas.drawText(slice.generatedLabel, PAGE_W - MARGIN - 16f - whiteSubPaint.measureText(slice.generatedLabel), y + 46f, whiteSubPaint)
            y += 88f
        }

        fun drawKpiRow(items: List<Pair<String, String>>) {
            ensureSpace(58f)
            val gap = 10f
            val cardW = (CONTENT_W - gap * (items.size - 1)) / items.size
            items.forEachIndexed { idx, (label, value) ->
                val left = MARGIN + idx * (cardW + gap)
                canvas.drawRoundRect(left, y, left + cardW, y + 46f, 6f, 6f, cardBgPaint)
                canvas.drawText(label.uppercase(Locale.US), left + 10f, y + 16f, kpiLabelPaint)
                canvas.drawText(fit(value, kpiValPaint, cardW - 20f), left + 10f, y + 36f, kpiValPaint)
            }
            y += 60f
        }

        fun drawSectionTitle(title: String) {
            ensureSpace(26f)
            canvas.drawText(title, MARGIN, y + 12f, sectionPaint)
            y += 17f
            canvas.drawLine(MARGIN, y, PAGE_W - MARGIN, y, accentPaint)
            y += 8f
            rowIndex = 0
        }

        fun drawTwoColRow(label: String, rightValue: String) {
            ensureSpace(20f)
            if (rowIndex % 2 == 1) {
                canvas.drawRect(MARGIN, y - 2f, PAGE_W - MARGIN, y + 15f, zebraPaint)
            }
            canvas.drawText(fit(label, bodyPaint, CONTENT_W - 120f), MARGIN + 4f, y + 10f, bodyPaint)
            val w = bodyPaint.measureText(rightValue)
            canvas.drawText(rightValue, PAGE_W - MARGIN - 4f - w, y + 10f, bodyPaint)
            y += 18f
            rowIndex++
        }

        fun drawTotalRow(label: String, rightValue: String) {
            ensureSpace(24f)
            canvas.drawRect(MARGIN, y - 2f, PAGE_W - MARGIN, y + 18f, cardBgPaint)
            canvas.drawText(fit(label, boldPaint, CONTENT_W - 130f), MARGIN + 6f, y + 12f, boldPaint)
            val w = boldPaint.measureText(rightValue)
            canvas.drawText(rightValue, PAGE_W - MARGIN - 6f - w, y + 12f, boldPaint)
            y += 24f
        }

        fun drawTableHeader(cols: List<Pair<String, Float>>) {
            ensureSpace(22f)
            canvas.drawRect(MARGIN, y - 2f, PAGE_W - MARGIN, y + 16f, cardBgPaint)
            var x = MARGIN + 4f
            cols.forEachIndexed { idx, (label, frac) ->
                val cw = CONTENT_W * frac
                val drawX = if (idx == cols.lastIndex) x + cw - 8f - boldPaint.measureText(label) else x
                canvas.drawText(label, drawX.coerceAtLeast(x), y + 11f, kpiLabelPaint)
                x += cw
            }
            y += 19f
            rowIndex = 0
        }

        fun drawTableRow(cols: List<Pair<String, Float>>) {
            ensureSpace(19f)
            if (rowIndex % 2 == 1) {
                canvas.drawRect(MARGIN, y - 2f, PAGE_W - MARGIN, y + 14f, zebraPaint)
            }
            var x = MARGIN + 4f
            cols.forEachIndexed { idx, (text, frac) ->
                val cw = CONTENT_W * frac
                val clipped = fit(text, bodyPaint, cw - 8f)
                val drawX = if (idx == cols.lastIndex && cols.size <= 5) {
                    (x + cw - 8f - bodyPaint.measureText(clipped)).coerceAtLeast(x)
                } else x
                canvas.drawText(clipped, drawX, y + 10f, bodyPaint)
                x += cw
            }
            y += 16f
            rowIndex++
        }

        fun drawFootnote(text: String) {
            val words = text.split(" ")
            var line = ""
            words.forEach { word ->
                val test = if (line.isEmpty()) word else "$line $word"
                if (mutedPaint.measureText(test) > CONTENT_W) {
                    ensureSpace(12f)
                    canvas.drawText(line, MARGIN, y + 9f, mutedPaint)
                    y += 11f
                    line = word
                } else {
                    line = test
                }
            }
            if (line.isNotEmpty()) {
                ensureSpace(12f)
                canvas.drawText(line, MARGIN, y + 9f, mutedPaint)
                y += 12f
            }
        }

        fun space(dp: Float) { y += dp }

        private fun fit(text: String, paint: Paint, maxWidth: Float): String {
            if (paint.measureText(text) <= maxWidth) return text
            var s = text
            while (s.length > 3 && paint.measureText("$s…") > maxWidth) {
                s = s.dropLast(1)
            }
            return "$s…"
        }
    }
}
