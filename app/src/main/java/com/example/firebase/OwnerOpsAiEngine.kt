package com.example.firebase

import com.example.data.CashSaleEntity
import com.example.data.ExpenseEntity
import com.example.data.OrderEntity
import com.example.data.ShopEntity
import com.example.data.SupplyItemEntity
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Isolated AI context for a single Shop Owner.
 * Contains ONLY this shop's orders (full searchable history with exact dates & file names),
 * expenses, walk-in sales, and supplies. Never receives other shops' data or founder controls.
 */
data class OwnerAiContext(
    val hostShop: ShopEntity?,
    val orders: List<OrderEntity>,
    val expenses: List<ExpenseEntity>,
    val cashSales: List<CashSaleEntity>,
    val supplies: List<SupplyItemEntity>,
)

class OwnerOpsAiEngine {
    private val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val dayFmt = SimpleDateFormat("EEEE", Locale.US)
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)

    suspend fun ask(context: OwnerAiContext, question: String): Result<RoleAiReply> {
        val now = System.currentTimeMillis()
        val dayStart = now - 24L * 60L * 60L * 1000L
        val ordersToday = context.orders.filter { it.createdAtMillis >= dayStart }
        val salesToday = context.cashSales.filter { it.createdAtMillis >= dayStart }
        val expensesToday = context.expenses.filter { it.createdAtMillis >= dayStart }
        val totalRevenue = context.orders.filter { it.status == "completed" }.sumOf { it.total } + context.cashSales.sumOf { it.amount }
        val totalExpenses = context.expenses.sumOf { it.amount }

        val payload = JSONObject().apply {
            context.hostShop?.let { s ->
                put("shop", JSONObject().apply {
                    put("name", s.name)
                    put("code", s.shopCode)
                    put("status", s.status)
                    put("priceBwZmw", s.priceBw)
                    put("priceColorZmw", s.priceColor)
                    put("stapleZmw", s.staplePrice)
                    put("bindingZmw", s.bindingPrice)
                    put("laminationZmw", s.laminationPrice)
                    put("deliveryAvailable", s.deliveryAvailable)
                })
            }
            put("financeSummary", JSONObject().apply {
                put("ordersTodayCount", ordersToday.size)
                put("ordersTodayValueZmw", ordersToday.sumOf { it.total })
                put("walkInSalesTodayZmw", salesToday.sumOf { it.amount })
                put("expensesTodayZmw", expensesToday.sumOf { it.amount })
                put("lifetimeRevenueZmw", totalRevenue)
                put("lifetimeExpensesZmw", totalExpenses)
                put("netProfitZmw", totalRevenue - totalExpenses)
                put("pendingOrdersCount", context.orders.count { it.status in listOf("requested", "quoted", "printing") })
                put("readyForPickupCount", context.orders.count { it.status == "ready_for_pickup" })
                put("unverifiedPaymentProofs", context.orders.count { it.paymentProofStatus == "submitted" })
                put("totalReprintsLogged", context.orders.sumOf { it.reprintCount })
            })
            put("ordersHistory", JSONArray().apply {
                context.orders.sortedByDescending { it.createdAtMillis }.take(60).forEach { o ->
                    put(JSONObject().apply {
                        put("id", o.id)
                        put("pickupCode", o.pickupCode)
                        put("date", dateFmt.format(Date(o.createdAtMillis)))
                        put("dayOfWeek", dayFmt.format(Date(o.createdAtMillis)))
                        put("time", timeFmt.format(Date(o.createdAtMillis)))
                        put("customerName", o.customerName)
                        put("fileName", o.fileName)
                        put("hasFile", !o.filePath.isNullOrBlank())
                        put("status", o.status)
                        put("source", o.source)
                        put("pages", o.totalPages * o.copies)
                        put("finishing", o.finishingSummary)
                        put("folderTag", o.folderTag)
                        put("note", o.quoteNote.take(120))
                        put("totalZmw", o.total)
                        put("paymentStatus", o.paymentStatus)
                        put("proofStatus", o.paymentProofStatus)
                        put("reprints", o.reprintCount)
                    })
                }
            })
            put("recentCashSales", JSONArray().apply {
                context.cashSales.sortedByDescending { it.createdAtMillis }.take(25).forEach { s ->
                    put(JSONObject().apply {
                        put("date", dateFmt.format(Date(s.createdAtMillis)))
                        put("description", s.description)
                        put("pages", s.pages)
                        put("amountZmw", s.amount)
                        put("payment", s.paymentMethod)
                    })
                }
            })
            put("recentExpenses", JSONArray().apply {
                context.expenses.sortedByDescending { it.createdAtMillis }.take(25).forEach { e ->
                    put(JSONObject().apply {
                        put("date", dateFmt.format(Date(e.createdAtMillis)))
                        put("title", e.title)
                        put("category", e.category)
                        put("amountZmw", e.amount)
                    })
                }
            })
            put("supplies", JSONArray().apply {
                context.supplies.take(25).forEach { item ->
                    put(JSONObject().apply {
                        put("name", item.name)
                        put("qty", item.quantity)
                        put("unit", item.unit)
                        put("lowAt", item.lowThreshold)
                        put("unitCostZmw", item.unitCostZmw)
                    })
                }
            })
        }

        val lower = question.lowercase()
        val preferRich = lower.contains("table") || lower.contains("breakdown") || lower.contains("last week") || lower.contains("compare") || lower.contains("forecast") || lower.contains("briefing") || lower.contains("thesis")
        return RoleAiGuard.runScopedQuery(
            role = AiRoleScope.SHOP_OWNER,
            roleRules = "You are PrintEasy Copilot for the SHOP OWNER. You have full access to THIS shop's orders history (including dates, days of week, customer names, filenames, notes, status, totals), walk-in sales, expenses, and supplies. Answer flexibly like a real personal assistant! Give markdown tables for breakdowns, search orders by date/name/document topic (like 'thesis', 'John', 'last week Monday'), and include clickable links (type 'order', 'file', 'history', 'supplies', or 'finance') with the exact order id. Only decline completely unrelated trivia or requests for other shops' private data.",
            scopedContextJson = payload.toString(),
            question = question,
            preferRichModel = preferRich,
        )
    }

    /**
     * Strictly isolated Staff Copilot — physically strips ALL owner finances, profit, expenses,
     * cash-sale totals, and billing details before building the prompt!
     */
    suspend fun askAsStaff(shop: ShopEntity?, orders: List<OrderEntity>, supplies: List<SupplyItemEntity>, question: String): Result<RoleAiReply> {
        val payload = JSONObject().apply {
            shop?.let { s ->
                put("shop", JSONObject().apply {
                    put("name", s.name)
                    put("code", s.shopCode)
                    put("status", s.status)
                    put("priceBwZmw", s.priceBw)
                    put("priceColorZmw", s.priceColor)
                    put("bindingZmw", s.bindingPrice)
                    put("laminationZmw", s.laminationPrice)
                })
            }
            put("ordersQueueAndHistory", JSONArray().apply {
                orders.sortedByDescending { it.createdAtMillis }.take(50).forEach { o ->
                    put(JSONObject().apply {
                        put("id", o.id)
                        put("pickupCode", o.pickupCode)
                        put("date", dateFmt.format(Date(o.createdAtMillis)))
                        put("dayOfWeek", dayFmt.format(Date(o.createdAtMillis)))
                        put("customerName", o.customerName)
                        put("fileName", o.fileName)
                        put("hasFile", !o.filePath.isNullOrBlank())
                        put("status", o.status)
                        put("pages", o.totalPages * o.copies)
                        put("finishing", o.finishingSummary)
                        put("folderTag", o.folderTag)
                        put("note", o.quoteNote.take(100))
                        put("totalZmw", o.total)
                        put("paymentStatus", o.paymentStatus)
                    })
                }
            })
            put("supplies", JSONArray().apply {
                supplies.take(25).forEach { item ->
                    put(JSONObject().apply {
                        put("name", item.name)
                        put("qty", item.quantity)
                        put("unit", item.unit)
                        put("lowAt", item.lowThreshold)
                    })
                }
            })
        }
        return RoleAiGuard.runScopedQuery(
            role = AiRoleScope.STAFF,
            roleRules = "You are PrintEasy Copilot for a SHOP STAFF MEMBER (NOT the owner). Help them check orders, find customer files, shelf/folder tags, pickup codes, stock levels, and draft polite pickup messages. Include clickable links (type 'order', 'file', 'history', or 'supplies'). STRICTLY REFUSE any question about shop revenue, profit, expenses, owner earnings, salaries, subscriptions, or B2B accounts — explain politely that only the shop owner can view financial reports.",
            scopedContextJson = payload.toString(),
            question = question,
            preferRichModel = false,
        )
    }
}
