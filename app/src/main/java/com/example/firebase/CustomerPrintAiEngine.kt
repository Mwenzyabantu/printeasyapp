package com.example.firebase

import com.example.data.OrderEntity
import org.json.JSONArray
import org.json.JSONObject

/**
 * Isolated AI context for Customers.
 * Physically contains ONLY public shop catalog rows and the current customer's own orders.
 * Never receives shop profits, expenses, cash sales, other customers, or founder analytics.
 */
data class CustomerAiContext(
    val publicShops: List<PublicShopDirectoryItem>,
    val myOrders: List<OrderEntity>,
    val selectedShopName: String = "",
)

class CustomerPrintAiEngine {
    suspend fun ask(context: CustomerAiContext, question: String): Result<RoleAiReply> {
        val payload = JSONObject().apply {
            if (context.selectedShopName.isNotBlank()) put("selectedShop", context.selectedShopName)
            put("publicShops", JSONArray().apply {
                context.publicShops.take(25).forEach { s ->
                    put(JSONObject().apply {
                        put("name", s.name)
                        put("code", s.shopCode)
                        put("status", s.status)
                        put("isVerified", s.isVerified)
                        put("landmark", s.landmarkDirections.ifBlank { s.location })
                        put("priceBwZmw", s.priceBw)
                        put("priceColorZmw", s.priceColor)
                        put("stapleZmw", s.staplePrice)
                        put("bindingZmw", s.bindingPrice)
                        put("laminationZmw", s.laminationPrice)
                        put("deliveryAvailable", s.deliveryAvailable)
                        put("hasShopWifi", s.lanServerUrl.isNotBlank())
                        put("openingHours", s.openingHours)
                    })
                }
            })
            put("myOrders", JSONArray().apply {
                val df = java.text.SimpleDateFormat("yyyy-MM-dd (EEE)", java.util.Locale.US)
                context.myOrders.sortedByDescending { it.createdAtMillis }.take(30).forEach { o ->
                    put(JSONObject().apply {
                        put("id", o.id)
                        put("date", df.format(java.util.Date(o.createdAtMillis)))
                        put("pickupCode", o.pickupCode)
                        put("shopName", o.shopName)
                        put("fileName", o.fileName)
                        put("status", o.status)
                        put("totalZmw", o.total)
                        put("paymentMethod", o.paymentMethod)
                        put("paymentStatus", o.paymentStatus)
                        put("paymentProofStatus", o.paymentProofStatus)
                        put("source", o.source)
                        put("folderTag", o.folderTag)
                        put("bwPages", o.bwPages)
                        put("colorPages", o.colorPages)
                        put("copies", o.copies)
                    })
                }
            })
        }
        return RoleAiGuard.runScopedQuery(
            role = AiRoleScope.CUSTOMER,
            roleRules = "You are PrintEasy Copilot helping a CUSTOMER. Help compare nearby open shops, estimate costs using listed rates, recommend paper/binding/lamination, explain Shop Wi-Fi zero-data uploads, track their own orders (with dates & clickable order links), and draft polite messages to print shops. Only refuse requests for shop private profits/owner finances or unrelated trivia.",
            scopedContextJson = payload.toString(),
            question = question,
        )
    }
}
