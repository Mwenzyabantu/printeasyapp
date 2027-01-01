package com.example.server

import android.os.Build
import com.example.data.OrderEntity
import com.example.data.OrderMessageEntity
import com.example.data.ShopEntity
import com.example.data.resolveOnlineWebBaseUrl
import com.example.domain.DocumentAnalysisResult
import com.example.domain.DocumentAnalyzer
import com.example.domain.FinishingSelection
import com.example.domain.OrderStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class IncomingLanUpload(
    val fileName: String,
    val customerName: String,
    val copies: Int,
    val estPages: Int,
    val colorMode: String, // auto | bw | color
    val finishing: FinishingSelection,
    val paymentMethod: String,
    val note: String,
    val analysis: DocumentAnalysisResult,
    val clientIp: String,
)

/**
 * Pure Kotlin HTTP/1.1 ServerSocket engine powering Print Easy offline LAN:
 * - Serves Customer In-Shop Portal (/), Shop PC Counter Dashboard (/counter), Order Tracker (/order/<code>)
 * - Streams files of any size directly to app-private storage (limited only by device free space)
 * - Streams uploaded files back to a counter PC browser for instant printing
 */
class LocalHttpServer(
    val port: Int,
    private val filesDir: File? = null,
    private val deviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifEmpty { "Android Device" },
    private val shopProvider: () -> ShopEntity = { defaultFallbackShop() },
    private val ordersProvider: () -> List<OrderEntity> = { emptyList() },
    private val orderByIdProvider: (String) -> OrderEntity? = { null },
    private val orderByCodeProvider: (String) -> OrderEntity? = { null },
    private val onLanOrderUpload: (IncomingLanUpload) -> OrderEntity? = { null },
    private val onOrderStatusUpdate: (orderId: String, status: OrderStatus) -> Boolean = { _, _ -> false },
    private val onRequestLogged: (method: String, path: String, clientIp: String, statusCode: Int) -> Unit,
    private val onMessageReceived: (sender: String, message: String, clientIp: String) -> Unit,
    private val statusProvider: () -> Triple<Long, Int, Int>,
    private val onServerError: (String) -> Unit,
    private val onClientSeen: (clientIp: String, deviceName: String) -> Unit = { _, _ -> },
    private val assetProvider: ((String) -> ByteArray?)? = null,
    private val messagesProvider: (orderId: String) -> List<OrderMessageEntity> = { emptyList() },
    private val onOrderMessage: (orderId: String, senderRole: String, senderName: String, message: String, clientIp: String) -> OrderMessageEntity? = { _, _, _, _, _ -> null },
    private val onOrderCancel: (orderId: String, clientIp: String) -> Boolean = { _, _ -> false },
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workerPool: ExecutorService? = null

    val isRunning: Boolean
        get() = running.get()

    @Throws(IOException::class)
    fun start() {
        if (!running.compareAndSet(false, true)) return
        try {
            val socket = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", port), 32)
            }
            serverSocket = socket
            workerPool = Executors.newFixedThreadPool(MAX_WORKERS)
            acceptThread = Thread({ acceptLoop(socket) }, "PrintEasy-HttpAccept").apply {
                isDaemon = true
                start()
            }
        } catch (e: IOException) {
            running.set(false)
            closeQuietly()
            throw e
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        closeQuietly()
    }

    private fun closeQuietly() {
        try {
            serverSocket?.close()
        } catch (_: IOException) {
        }
        serverSocket = null
        workerPool?.shutdownNow()
        workerPool = null
        acceptThread?.interrupt()
        acceptThread = null
    }

    private fun acceptLoop(socket: ServerSocket) {
        while (running.get() && !socket.isClosed) {
            try {
                val client = socket.accept()
                val pool = workerPool
                if (pool == null || pool.isShutdown) {
                    client.close()
                    break
                }
                pool.execute { handleClient(client) }
            } catch (_: SocketException) {
                if (running.get()) onServerError("Server socket closed unexpectedly.")
                break
            } catch (e: Exception) {
                if (running.get()) onServerError(e.message ?: "Unexpected server error.")
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val clientIp = socket.inetAddress?.hostAddress ?: "unknown"
        try {
            socket.soTimeout = SOCKET_TIMEOUT_MS
            val input = BufferedInputStream(socket.getInputStream(), 16 * 1024)
            val output = socket.getOutputStream()

            val requestLine = readLineLimited(input, MAX_REQUEST_LINE_BYTES) ?: return
            if (requestLine.isEmpty()) return

            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                writeBytesResponse(output, 400, "Bad Request", "text/plain; charset=utf-8", "Bad Request".toByteArray(), false)
                return
            }

            val method = parts[0].uppercase(Locale.ROOT)
            val rawTarget = parts[1]
            val targetNoHash = rawTarget.substringBefore('#')
            val path = targetNoHash.substringBefore('?')
            val queryString = targetNoHash.substringAfter('?', "")
            val queryParams = parseQueryParams(queryString)

            val headers = mutableMapOf<String, String>()
            var headerBytes = 0
            while (true) {
                val line = readLineLimited(input, MAX_HEADER_LINE_BYTES) ?: break
                if (line.isEmpty()) break
                headerBytes += line.length
                if (headerBytes > MAX_TOTAL_HEADER_BYTES) {
                    writeBytesResponse(output, 431, "Request Header Fields Too Large", "text/plain; charset=utf-8", "Headers too large".toByteArray(), false)
                    return
                }
                val colon = line.indexOf(':')
                if (colon > 0) {
                    headers[line.substring(0, colon).trim().lowercase(Locale.ROOT)] = line.substring(colon + 1).trim()
                }
            }

            val contentLength = headers["content-length"]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            val isHead = method == "HEAD"
            if (path != "/favicon.ico") {
                onClientSeen(clientIp, ConnectedClient.parseDeviceName(headers["user-agent"]))
            }

            if (method == "OPTIONS") {
                writeBytesResponse(output, 204, "No Content", "text/plain; charset=utf-8", ByteArray(0), true)
                return
            }

            if (method == "POST" && path == "/api/inshop/upload") {
                handleFileUpload(queryParams, contentLength, input, output, clientIp)
                return
            }

            if (contentLength > MAX_JSON_BODY_BYTES) {
                writeJson(output, 413, "Payload Too Large", """{"error":"Payload too large."}""", false)
                onRequestLogged(method, path, clientIp, 413)
                return
            }

            val bodyBytes = if (contentLength > 0 && method == "POST") {
                readExactBytes(input, contentLength.toInt())
            } else {
                ByteArray(0)
            }

            routeRequest(method, path, queryParams, headers, bodyBytes, clientIp, output, isHead)
        } catch (_: Exception) {
            // Keep server resilient against aborted client sockets.
        } finally {
            try {
                socket.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun handleFileUpload(
        query: Map<String, String>,
        contentLength: Long,
        input: InputStream,
        output: OutputStream,
        clientIp: String,
    ) {
        val dir = filesDir
        if (dir == null) {
            writeJson(output, 503, "Service Unavailable", """{"error":"File storage is not ready."}""", false)
            onRequestLogged("POST", "/api/inshop/upload", clientIp, 503)
            return
        }
        if (contentLength <= 0L) {
            writeJson(output, 400, "Bad Request", """{"error":"Empty file upload."}""", false)
            onRequestLogged("POST", "/api/inshop/upload", clientIp, 400)
            return
        }
        val freeSpace = dir.usableSpace
        if (freeSpace > 0L && contentLength > freeSpace - (8L * 1024L * 1024L)) {
            writeJson(output, 507, "Insufficient Storage", """{"error":"Not enough free storage on the shop phone for this file."}""", false)
            onRequestLogged("POST", "/api/inshop/upload", clientIp, 507)
            return
        }

        val rawName = query["name"].orEmpty().ifBlank { "document.pdf" }
        val safeName = DocumentAnalyzer.sanitizeFileName(rawName)
        if (!DocumentAnalyzer.isAllowedExtension(safeName)) {
            writeJson(output, 415, "Unsupported Media Type", """{"error":"Unsupported file type. Send PDF, images, Office docs, TXT, or ZIP."}""", false)
            onRequestLogged("POST", "/api/inshop/upload", clientIp, 415)
            return
        }

        val savedFile = try {
            val limited = BoundedInputStream(input, contentLength)
            DocumentAnalyzer.saveStream(dir, safeName, limited)
        } catch (e: Exception) {
            writeJson(output, 500, "Internal Server Error", """{"error":"${WebPageTemplate.escapeJson(e.message ?: "Failed to save file.")}"}""", false)
            onRequestLogged("POST", "/api/inshop/upload", clientIp, 500)
            return
        }

        val analysis = DocumentAnalyzer.analyzeFile(savedFile, safeName)
        val copies = query["copies"]?.toIntOrNull()?.coerceIn(1, 200) ?: 1
        val estPages = query["estPages"]?.toIntOrNull()?.coerceIn(1, 1000) ?: 1
        val colorMode = query["colorMode"].orEmpty().ifBlank { "auto" }
        val finishing = FinishingSelection(
            staple = query["staple"] == "1",
            binding = query["binding"] == "1",
            lamination = query["lamination"] == "1",
            holePunch = query["holePunch"] == "1",
        )
        val payment = when (query["payment"].orEmpty().lowercase(Locale.ROOT)) {
            "airtel_money" -> "airtel_money"
            "mtn_momo" -> "mtn_momo"
            "mobile_money" -> "mobile_money"
            else -> "cash"
        }
        val customer = query["customer"].orEmpty().take(60).ifBlank { "Walk-in ($clientIp)" }
        val note = query["note"].orEmpty().take(300)

        val finalAnalysis = if (analysis.detectionMethod == "default" || analysis.detectionMethod == "fallback") {
            analysis.copy(
                totalPages = estPages,
                colorPages = if (colorMode == "color") estPages else 0,
                bwPages = if (colorMode == "color") 0 else estPages,
            )
        } else analysis

        val order = onLanOrderUpload(
            IncomingLanUpload(
                fileName = safeName,
                customerName = customer,
                copies = copies,
                estPages = estPages,
                colorMode = colorMode,
                finishing = finishing,
                paymentMethod = payment,
                note = note,
                analysis = finalAnalysis,
                clientIp = clientIp,
            ),
        )

        if (order == null) {
            savedFile.delete()
            writeJson(output, 500, "Internal Server Error", """{"error":"Could not create print order."}""", false)
            onRequestLogged("POST", "/api/inshop/upload", clientIp, 500)
            return
        }

        val json = buildString {
            append("{")
            append("\"ok\":true,")
            append("\"id\":\"").append(WebPageTemplate.escapeJson(order.id)).append("\",")
            append("\"pickupCode\":\"").append(WebPageTemplate.escapeJson(order.pickupCode)).append("\",")
            append("\"fileName\":\"").append(WebPageTemplate.escapeJson(order.fileName)).append("\",")
            append("\"totalPages\":").append(order.totalPages).append(",")
            append("\"colorPages\":").append(order.colorPages).append(",")
            append("\"bwPages\":").append(order.bwPages).append(",")
            append("\"copies\":").append(order.copies).append(",")
            append("\"total\":").append("%.2f".format(Locale.US, order.total))
            append("}")
        }
        writeJson(output, 200, "OK", json, false)
        onRequestLogged("POST", "/api/inshop/upload", clientIp, 200)
    }

    private fun routeRequest(
        method: String,
        path: String,
        query: Map<String, String>,
        headers: Map<String, String>,
        bodyBytes: ByteArray,
        clientIp: String,
        output: OutputStream,
        isHead: Boolean,
    ) {
        val shop = shopProvider()
        when {
            (method == "GET" || method == "HEAD") && path == "/styles.css" && assetProvider != null -> {
                val css = assetProvider.invoke("webapp/styles.css")
                if (css != null) {
                    writeBytesResponse(output, 200, "OK", "text/css; charset=utf-8", css, isHead)
                    onRequestLogged(method, path, clientIp, 200)
                } else {
                    writeBytesResponse(output, 404, "Not Found", "text/plain; charset=utf-8", "Not found".toByteArray(), isHead)
                }
            }

            (method == "GET" || method == "HEAD") && (
                path == "/app.js" || path == "/supabase-config.js" || path == "/supabase-storage.js"
                ) && assetProvider != null -> {
                val js = assetProvider.invoke("webapp$path")
                if (js != null) {
                    writeBytesResponse(output, 200, "OK", "application/javascript; charset=utf-8", js, isHead)
                    onRequestLogged(method, path, clientIp, 200)
                } else {
                    writeBytesResponse(output, 404, "Not Found", "text/plain; charset=utf-8", "Not found".toByteArray(), isHead)
                }
            }

            (method == "GET" || method == "HEAD") && (
                path == "/favicon.png" || path == "/icon-192.png" || path == "/icon-512.png" || path == "/manifest.webmanifest"
                ) && assetProvider != null -> {
                val assetName = "webapp${path}"
                val mime = if (path.endsWith(".webmanifest")) "application/manifest+json; charset=utf-8" else "image/png"
                val bytes = assetProvider.invoke(assetName)
                if (bytes != null) {
                    writeBytesResponse(output, 200, "OK", mime, bytes, isHead)
                    onRequestLogged(method, path, clientIp, 200)
                } else {
                    writeBytesResponse(output, 404, "Not Found", "text/plain; charset=utf-8", "Not found".toByteArray(), isHead)
                }
            }

            (method == "GET" || method == "HEAD") && (
                path == "/" || path == "/index.html" || path == "/in-shop" ||
                    path == "/orders" || path == "/files" || path.startsWith("/shop/")
                ) -> {
                val webIndex = assetProvider?.invoke("webapp/index.html")
                if (webIndex != null) {
                    writeBytesResponse(output, 200, "OK", "text/html; charset=utf-8", webIndex, isHead)
                } else {
                    val ua = headers["user-agent"]
                    val detectedDevice = ConnectedClient.parseDeviceName(ua)
                    val formFactor = ConnectedClient.parseDeviceFormFactor(ua)
                    val html = WebPageTemplate.buildInShopPortal(shop, detectedDevice, formFactor)
                    writeBytesResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8), isHead)
                }
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path == "/counter" -> {
                val html = WebPageTemplate.buildCounterDashboard(shop)
                writeBytesResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8), isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path == "/poster" -> {
                val html = WebPageTemplate.buildPrintablePoster(shop)
                writeBytesResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8), isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/order/") -> {
                val code = path.removePrefix("/order/").substringBefore('/').trim()
                val html = WebPageTemplate.buildOrderTracker(code)
                writeBytesResponse(output, 200, "OK", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8), isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path == "/api/shop" -> {
                val obj = JSONObject().apply {
                    put("id", shop.id)
                    put("name", shop.name)
                    put("description", shop.description)
                    put("location", shop.location)
                    put("landmarkDirections", shop.landmarkDirections)
                    put("logoBase64", shop.logoBase64)
                    put("shopCode", shop.shopCode)
                    put("status", shop.status)
                    put("phone", shop.phone)
                    put("whatsapp", shop.whatsapp)
                    put("openingHours", shop.openingHours)
                    put("operatingHoursJson", shop.operatingHoursJson)
                    put("capabilitiesJson", shop.capabilitiesJson)
                    put("customCapabilitiesJson", shop.customCapabilitiesJson)
                    put("acceptsCash", shop.acceptsCash)
                    put("acceptsMtn", shop.acceptsMtn)
                    put("acceptsAirtel", shop.acceptsAirtel)
                    put("acceptsZamtel", shop.acceptsZamtel)
                    put("deliveryAvailable", shop.deliveryAvailable)
                    put("latitude", shop.latitude)
                    put("longitude", shop.longitude)
                    put("priceBw", shop.priceBw)
                    put("priceColor", shop.priceColor)
                    put("staplePrice", shop.staplePrice)
                    put("bindingPrice", shop.bindingPrice)
                    put("laminationPrice", shop.laminationPrice)
                    put("holePunchPrice", shop.holePunchPrice)
                    put("onlineWebBaseUrl", resolveOnlineWebBaseUrl(shop.onlineWebBaseUrl))
                    put("lanMode", true)
                }
                writeJson(output, 200, "OK", obj.toString(), isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path == "/api/orders" -> {
                val orders = ordersProvider()
                val json = buildString {
                    append("[")
                    orders.forEachIndexed { idx, o ->
                        if (idx > 0) append(",")
                        val hasFile = !o.filePath.isNullOrBlank() && File(o.filePath).exists()
                        append("{")
                        append("\"id\":\"").append(WebPageTemplate.escapeJson(o.id)).append("\",")
                        append("\"pickupCode\":\"").append(WebPageTemplate.escapeJson(o.pickupCode)).append("\",")
                        append("\"customerName\":\"").append(WebPageTemplate.escapeJson(o.customerName)).append("\",")
                        append("\"fileName\":\"").append(WebPageTemplate.escapeJson(o.fileName)).append("\",")
                        append("\"totalPages\":").append(o.totalPages).append(",")
                        append("\"colorPages\":").append(o.colorPages).append(",")
                        append("\"bwPages\":").append(o.bwPages).append(",")
                        append("\"copies\":").append(o.copies).append(",")
                        append("\"finishing\":\"").append(WebPageTemplate.escapeJson(o.finishingSummary)).append("\",")
                        append("\"total\":").append("%.2f".format(Locale.US, o.total)).append(",")
                        append("\"folderTag\":\"").append(WebPageTemplate.escapeJson(o.folderTag)).append("\",")
                        append("\"paymentMethod\":\"").append(WebPageTemplate.escapeJson(o.paymentMethod)).append("\",")
                        append("\"paymentStatus\":\"").append(WebPageTemplate.escapeJson(o.paymentStatus)).append("\",")
                        append("\"statusKey\":\"").append(WebPageTemplate.escapeJson(o.status)).append("\",")
                        append("\"status\":\"").append(WebPageTemplate.escapeJson(OrderStatus.fromKey(o.status).label)).append("\",")
                        append("\"hasFile\":").append(hasFile)
                        append("}")
                    }
                    append("]")
                }
                writeJson(output, 200, "OK", json, isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/api/orders/") && path.endsWith("/file") -> {
                val orderId = path.removePrefix("/api/orders/").removeSuffix("/file").trim('/')
                val order = orderByIdProvider(orderId)
                val file = order?.filePath?.let { File(it) }
                if (order == null || file == null || !file.exists()) {
                    writeJson(output, 404, "Not Found", """{"error":"File not available."}""", isHead)
                    onRequestLogged(method, path, clientIp, 404)
                    return
                }
                val safeDownloadName = DocumentAnalyzer.sanitizeFileName(order.fileName)
                streamFileResponse(output, file, order.mimeType, safeDownloadName, isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            method == "POST" && path.startsWith("/api/orders/") && path.endsWith("/status") -> {
                val orderId = path.removePrefix("/api/orders/").removeSuffix("/status").trim('/')
                val raw = String(bodyBytes, StandardCharsets.UTF_8)
                val statusKey = try {
                    JSONObject(raw).optString("status", "")
                } catch (_: Exception) {
                    ""
                }
                val ok = if (statusKey.isNotBlank()) {
                    onOrderStatusUpdate(orderId, OrderStatus.fromKey(statusKey))
                } else false
                if (ok) {
                    writeJson(output, 200, "OK", """{"ok":true}""", false)
                    onRequestLogged(method, path, clientIp, 200)
                } else {
                    writeJson(output, 400, "Bad Request", """{"error":"Invalid order or status."}""", false)
                    onRequestLogged(method, path, clientIp, 400)
                }
            }

            (method == "GET" || method == "HEAD") && path.startsWith("/api/orders/") && path.endsWith("/messages") -> {
                val rawId = path.removePrefix("/api/orders/").removeSuffix("/messages").trim('/')
                val idOrCode = runCatching { URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId)
                val order = orderByIdProvider(idOrCode) ?: orderByCodeProvider(idOrCode)
                if (order == null) {
                    writeJson(output, 404, "Not Found", """{"error":"Order not found."}""", isHead)
                    onRequestLogged(method, path, clientIp, 404)
                } else {
                    val arr = JSONArray()
                    messagesProvider(order.id).forEach { m ->
                        arr.put(
                            JSONObject().apply {
                                put("id", m.id.toString())
                                put("orderId", m.orderId)
                                put("senderRole", m.senderRole)
                                put("senderName", m.senderName)
                                put("message", m.message)
                                put("createdAtMillis", m.createdAtMillis)
                            },
                        )
                    }
                    writeJson(output, 200, "OK", arr.toString(), isHead)
                    onRequestLogged(method, path, clientIp, 200)
                }
            }

            method == "POST" && path.startsWith("/api/orders/") && path.endsWith("/messages") -> {
                val rawId = path.removePrefix("/api/orders/").removeSuffix("/messages").trim('/')
                val idOrCode = runCatching { URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId)
                val order = orderByIdProvider(idOrCode) ?: orderByCodeProvider(idOrCode)
                if (order == null) {
                    writeJson(output, 404, "Not Found", """{"error":"Order not found."}""", false)
                    onRequestLogged(method, path, clientIp, 404)
                } else {
                    val raw = String(bodyBytes, StandardCharsets.UTF_8)
                    val json = runCatching { JSONObject(raw) }.getOrNull()
                    val msg = json?.optString("message", "")?.trim().orEmpty().take(1000)
                    val role = if (json?.optString("senderRole", "customer") == "shop") "shop" else "customer"
                    val sender = json?.optString("senderName", "")?.trim().orEmpty()
                        .ifBlank { if (role == "shop") shop.name else order.customerName }
                        .take(100)
                    if (msg.isEmpty()) {
                        writeJson(output, 400, "Bad Request", """{"error":"Message cannot be empty."}""", false)
                        onRequestLogged(method, path, clientIp, 400)
                    } else {
                        val saved = onOrderMessage(order.id, role, sender, msg, clientIp)
                        val resp = JSONObject().apply {
                            put("ok", saved != null)
                            put("orderId", order.id)
                            put("senderRole", role)
                            put("senderName", sender)
                            put("message", msg)
                            put("createdAtMillis", saved?.createdAtMillis ?: System.currentTimeMillis())
                        }
                        writeJson(output, if (saved != null) 200 else 500, if (saved != null) "OK" else "Error", resp.toString(), false)
                        onRequestLogged(method, path, clientIp, if (saved != null) 200 else 500)
                    }
                }
            }

            method == "POST" && path.startsWith("/api/orders/") && path.endsWith("/cancel") -> {
                val rawId = path.removePrefix("/api/orders/").removeSuffix("/cancel").trim('/')
                val idOrCode = runCatching { URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId)
                val order = orderByIdProvider(idOrCode) ?: orderByCodeProvider(idOrCode)
                val ok = if (order != null && order.status in listOf(OrderStatus.REQUESTED.key, OrderStatus.QUOTED.key)) {
                    onOrderCancel(order.id, clientIp)
                } else false
                if (ok) {
                    writeJson(output, 200, "OK", """{"ok":true,"status":"cancelled"}""", false)
                    onRequestLogged(method, path, clientIp, 200)
                } else {
                    writeJson(output, 400, "Bad Request", """{"error":"Order cannot be cancelled at this stage."}""", false)
                    onRequestLogged(method, path, clientIp, 400)
                }
            }

            (method == "GET" || method == "HEAD") && path == "/api/order-status" -> {
                val code = query["code"].orEmpty().trim()
                val order = if (code.isNotEmpty()) orderByCodeProvider(code) else null
                if (order == null) {
                    writeJson(output, 404, "Not Found", """{"error":"Order not found."}""", isHead)
                    onRequestLogged(method, path, clientIp, 404)
                } else {
                    val label = OrderStatus.fromKey(order.status).label
                    val obj = JSONObject().apply {
                        put("id", order.id)
                        put("shopId", order.shopId)
                        put("shopName", order.shopName)
                        put("pickupCode", order.pickupCode)
                        put("customerName", order.customerName)
                        put("fileName", order.fileName)
                        put("status", order.status)
                        put("statusLabel", label)
                        put("totalPages", order.totalPages)
                        put("colorPages", order.colorPages)
                        put("bwPages", order.bwPages)
                        put("copies", order.copies)
                        put("finishing", order.finishingSummary)
                        put("folderTag", order.folderTag)
                        put("paymentMethod", order.paymentMethod)
                        put("paymentStatus", order.paymentStatus)
                        put("total", String.format(Locale.US, "%.2f", order.total).toDouble())
                        put("eta", order.quoteEta)
                        put("note", order.quoteNote)
                        put("source", order.source)
                    }
                    writeJson(output, 200, "OK", obj.toString(), isHead)
                    onRequestLogged(method, path, clientIp, 200)
                }
            }

            (method == "GET" || method == "HEAD") && path == "/api/status" -> {
                val (uptimeSec, reqCount, msgCount) = statusProvider()
                val json = """{"online":true,"app":"Print Easy","shop":"${WebPageTemplate.escapeJson(shop.name)}","device":"${WebPageTemplate.escapeJson(deviceName)}","port":$port,"uptimeSeconds":$uptimeSec,"requestCount":${reqCount + 1},"messageCount":$msgCount}"""
                writeJson(output, 200, "OK", json, isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            (method == "GET" || method == "HEAD") && path == "/api/ping" -> {
                val obj = JSONObject().apply {
                    put("status", "ok")
                    put("app", "Print Easy")
                    put("shopId", shop.id)
                    put("shopCode", shop.shopCode)
                    put("shopName", shop.name)
                    put("lan", true)
                    put("timestamp", System.currentTimeMillis())
                }
                writeJson(output, 200, "OK", obj.toString(), isHead)
                onRequestLogged(method, path, clientIp, 200)
            }

            method == "POST" && path == "/api/message" -> {
                handlePostMessage(headers["content-type"].orEmpty(), bodyBytes, clientIp, output)
            }

            (method == "GET" || method == "HEAD") && path == "/favicon.ico" -> {
                writeBytesResponse(output, 204, "No Content", "image/x-icon", ByteArray(0), true)
            }

            method != "GET" && method != "HEAD" && method != "POST" && method != "OPTIONS" -> {
                writeJson(output, 405, "Method Not Allowed", """{"error":"Method not allowed"}""", false)
                onRequestLogged(method, path, clientIp, 405)
            }

            else -> {
                val html = """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>404 — Print Easy</title><style>body{font-family:system-ui,sans-serif;padding:32px;background:#f4f7fb;color:#0f172a}a{color:#1d4ed8}</style></head><body><h1>404 Not Found</h1><p>No page at <code>${WebPageTemplate.escapeHtml(path)}</code>.</p><p><a href="/">Back to Print Easy portal</a></p></body></html>"""
                writeBytesResponse(output, 404, "Not Found", "text/html; charset=utf-8", html.toByteArray(StandardCharsets.UTF_8), isHead)
                onRequestLogged(method, path, clientIp, 404)
            }
        }
    }

    private fun handlePostMessage(contentType: String, bodyBytes: ByteArray, clientIp: String, output: OutputStream) {
        val raw = String(bodyBytes, StandardCharsets.UTF_8)
        var sender = ""
        var message = ""
        if (contentType.contains("application/json", ignoreCase = true)) {
            try {
                val json = JSONObject(raw)
                sender = json.optString("sender", "").trim()
                message = json.optString("message", "").trim()
            } catch (_: Exception) {
                writeJson(output, 400, "Bad Request", """{"error":"Invalid JSON."}""", false)
                onRequestLogged("POST", "/api/message", clientIp, 400)
                return
            }
        } else {
            message = raw.trim()
        }
        if (message.isEmpty()) {
            writeJson(output, 400, "Bad Request", """{"error":"Message cannot be empty."}""", false)
            onRequestLogged("POST", "/api/message", clientIp, 400)
            return
        }
        val cleanSender = sender.take(60).ifEmpty { clientIp }
        onMessageReceived(cleanSender, message.take(400), clientIp)
        writeJson(output, 200, "OK", """{"ok":true,"sender":"${WebPageTemplate.escapeJson(cleanSender)}"}""", false)
    }

    private fun parseQueryParams(queryString: String): Map<String, String> {
        if (queryString.isBlank()) return emptyMap()
        val result = mutableMapOf<String, String>()
        for (pair in queryString.split('&')) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                result[k] = v
            }
        }
        return result
    }

    private fun readLineLimited(input: InputStream, maxBytes: Int): String? {
        val buffer = ByteArrayOutputStream()
        var readAny = false
        while (buffer.size() < maxBytes) {
            val b = input.read()
            if (b == -1) return if (readAny) buffer.toString("UTF-8") else null
            readAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
        }
        return buffer.toString("UTF-8")
    }

    private fun readExactBytes(input: InputStream, length: Int): ByteArray {
        val data = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val count = input.read(data, offset, length - offset)
            if (count == -1) break
            offset += count
        }
        return if (offset == length) data else data.copyOf(offset)
    }

    private fun writeJson(output: OutputStream, code: Int, reason: String, json: String, isHead: Boolean) {
        writeBytesResponse(output, code, reason, "application/json; charset=utf-8", json.toByteArray(StandardCharsets.UTF_8), isHead)
    }

    private fun writeBytesResponse(
        output: OutputStream,
        statusCode: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
        isHead: Boolean,
    ) {
        val headers = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, HEAD, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Access-Control-Allow-Private-Network: true\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (!isHead && body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private fun streamFileResponse(
        output: OutputStream,
        file: File,
        mimeType: String,
        downloadName: String,
        isHead: Boolean,
    ) {
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: ").append(mimeType).append("\r\n")
            append("Content-Length: ").append(file.length()).append("\r\n")
            append("Content-Disposition: attachment; filename=\"").append(downloadName).append("\"\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Private-Network: true\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(headers.toByteArray(StandardCharsets.US_ASCII))
        if (!isHead) {
            FileInputStream(file).use { input ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                }
            }
        }
        output.flush()
    }

    private class BoundedInputStream(
        private val delegate: InputStream,
        private var remaining: Long,
    ) : InputStream() {
        override fun read(): Int {
            if (remaining <= 0L) return -1
            val b = delegate.read()
            if (b != -1) remaining--
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (remaining <= 0L) return -1
            val toRead = minOf(len.toLong(), remaining).toInt()
            val count = delegate.read(b, off, toRead)
            if (count > 0) remaining -= count
            return count
        }
    }

    companion object {
        private const val MAX_WORKERS = 12
        private const val SOCKET_TIMEOUT_MS = 120_000
        private const val MAX_REQUEST_LINE_BYTES = 8 * 1024
        private const val MAX_HEADER_LINE_BYTES = 4 * 1024
        private const val MAX_TOTAL_HEADER_BYTES = 16 * 1024
        private const val MAX_JSON_BODY_BYTES = 64 * 1024L

        fun formatUptime(totalSeconds: Long): String {
            val s = totalSeconds.coerceAtLeast(0L)
            val h = s / 3600
            val m = (s % 3600) / 60
            val sec = s % 60
            return when {
                h > 0 -> "${h}h ${m}m ${sec}s"
                m > 0 -> "${m}m ${sec}s"
                else -> "${sec}s"
            }
        }

        private fun defaultFallbackShop(): ShopEntity = ShopEntity(
            id = "shop_fastprint_host",
            name = "FastPrint Campus",
            location = "Local Counter",
            shopCode = "FP2026",
            distanceKm = 0.0,
            status = "active",
            isVerified = true,
            isHostShop = true,
            planKey = "pro",
            rating = 4.9,
            reviewCount = 0,
            priceBw = 1.50,
            priceColor = 5.00,
            staplePrice = 2.00,
            bindingPrice = 15.00,
            laminationPrice = 10.00,
            holePunchPrice = 1.00,
            deliveryAvailable = true,
            deliveryBaseRate = 20.00,
            deliveryGradient = 0.25,
            deliveryMinCharge = 10.00,
            rushStandard = 1.0,
            rushExpress = 1.5,
            rushUrgent = 2.0,
        )
    }
}
