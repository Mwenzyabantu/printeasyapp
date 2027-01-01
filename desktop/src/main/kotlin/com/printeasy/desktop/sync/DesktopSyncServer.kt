package com.printeasy.desktop.sync

import com.printeasy.desktop.copilot.DocumentIntelligenceEngine
import com.printeasy.desktop.data.DesktopDatabase
import com.printeasy.desktop.data.DesktopFileRecord
import com.printeasy.desktop.data.DesktopOrderRecord
import com.printeasy.desktop.data.PairedDeviceRecord
import com.printeasy.desktop.data.SyncConnectionMode
import com.printeasy.desktop.data.SyncEventRecord
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.request.header
import io.ktor.server.request.receiveChannel
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.UUID
import kotlin.random.Random

/**
 * Embedded Ktor LAN Pairing & Real-Time Sync Server for Print Easy Desktop.
 * Allows paired Android phones (on the same Wi-Fi/Hotspot — or relayed on mobile data)
 * to send selective documents, pull desktop files, and exchange real-time order updates.
 */
class DesktopSyncServer(
    private val db: DesktopDatabase,
    private val port: Int = 8090,
    private val onDataChanged: () -> Unit = {},
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var server: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null

    val pairingCode: String = (100000 + Random.nextInt(900000)).toString()
    val hostName: String = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("PrintEasy-PC")

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running.asStateFlow()

    private val _events = MutableStateFlow<List<SyncEventRecord>>(emptyList())
    val events: StateFlow<List<SyncEventRecord>> = _events.asStateFlow()

    fun localLanIp(): String {
        return runCatching {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback && !it.isVirtual }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        }.getOrNull() ?: "127.0.0.1"
    }

    fun pairingUrl(): String = "http://${localLanIp()}:$port"

    fun pairingQrPayload(): String = "printeasy-pair://connect?url=${pairingUrl()}&code=$pairingCode&host=${hostName}"

    fun start() {
        if (_running.value) return
        server = embeddedServer(Netty, port = port, host = "0.0.0.0") {
            routing {
                get("/api/pair/info") {
                    val payload = buildJsonObject {
                        put("ok", true)
                        put("app", "PrintEasyDesktop")
                        put("hostName", hostName)
                        put("url", pairingUrl())
                        put("storagePath", db.storageDir.absolutePath)
                        put("requiresPairingCode", false)
                        put("supportsAutoPair", true)
                    }
                    call.respondText(payload.toString(), ContentType.Application.Json)
                }

                // Zero-code, zero-QR auto-pair when the signed-in phone shares the same account email hash.
                post("/api/sync/auto-pair") {
                    val body = runCatching { json.decodeFromString<JsonObject>(call.receiveText()) }.getOrNull()
                    val accountHash = body?.get("accountHash")?.jsonPrimitive?.content.orEmpty()
                    val deviceId = body?.get("deviceId")?.jsonPrimitive?.content.orEmpty().ifBlank { UUID.randomUUID().toString() }
                    val deviceName = body?.get("deviceName")?.jsonPrimitive?.content.orEmpty().ifBlank { "Android Phone" }
                    val networkMode = body?.get("networkMode")?.jsonPrimitive?.content.orEmpty()
                        .ifBlank { SyncConnectionMode.LAN_WIFI.name }

                    if (!DesktopAutoSyncEngine.matchesAccountHash(accountHash)) {
                        call.respondText(
                            buildJsonObject {
                                put("ok", false)
                                put("error", "Different account signed in on Desktop.")
                            }.toString(),
                            ContentType.Application.Json,
                            HttpStatusCode.Unauthorized,
                        )
                        return@post
                    }

                    val device = PairedDeviceRecord(
                        deviceId = deviceId,
                        deviceName = deviceName,
                        lastIpAddress = call.request.header("X-Forwarded-For") ?: "",
                        connectionMode = networkMode,
                        lastSeenAtMillis = System.currentTimeMillis(),
                    )
                    db.upsertPairedDevice(device)
                    if (networkMode == SyncConnectionMode.LAN_WIFI.name) {
                        DesktopAutoSyncEngine.markLanPeerActive()
                    }
                    logEvent("paired", "Auto-connected with $deviceName (${if (networkMode == SyncConnectionMode.LAN_WIFI.name) "Same Wi-Fi" else "Internet"})")
                    onDataChanged()

                    call.respondText(
                        buildJsonObject {
                            put("ok", true)
                            put("hostName", hostName)
                            put("deviceId", deviceId)
                            put("url", pairingUrl())
                            put("storagePath", db.storageDir.absolutePath)
                        }.toString(),
                        ContentType.Application.Json,
                    )
                }

                post("/api/pair/confirm") {
                    val body = runCatching { json.decodeFromString<JsonObject>(call.receiveText()) }.getOrNull()
                    val code = body?.get("code")?.jsonPrimitive?.content.orEmpty()
                    val deviceId = body?.get("deviceId")?.jsonPrimitive?.content.orEmpty().ifBlank { UUID.randomUUID().toString() }
                    val deviceName = body?.get("deviceName")?.jsonPrimitive?.content.orEmpty().ifBlank { "Android Phone" }
                    val networkMode = body?.get("networkMode")?.jsonPrimitive?.content.orEmpty()
                        .ifBlank { SyncConnectionMode.LAN_WIFI.name }

                    if (code != pairingCode) {
                        call.respondText(
                            buildJsonObject {
                                put("ok", false)
                                put("error", "Invalid 6-digit pairing code.")
                            }.toString(),
                            ContentType.Application.Json,
                            HttpStatusCode.Unauthorized,
                        )
                        return@post
                    }

                    val device = PairedDeviceRecord(
                        deviceId = deviceId,
                        deviceName = deviceName,
                        lastIpAddress = call.request.header("X-Forwarded-For") ?: "",
                        connectionMode = networkMode,
                        lastSeenAtMillis = System.currentTimeMillis(),
                    )
                    db.upsertPairedDevice(device)
                    logEvent("paired", "Paired with $deviceName ($networkMode)")
                    if (networkMode == SyncConnectionMode.MOBILE_DATA_RELAY.name) {
                        logEvent("warning", "$deviceName is on mobile data. Recommend Wi-Fi or Hotspot for large files.")
                    }
                    onDataChanged()

                    call.respondText(
                        buildJsonObject {
                            put("ok", true)
                            put("hostName", hostName)
                            put("deviceId", deviceId)
                            put("storagePath", db.storageDir.absolutePath)
                        }.toString(),
                        ContentType.Application.Json,
                    )
                }

                get("/api/sync/status") {
                    val files = db.listFiles()
                    val orders = db.listOrders()
                    val devices = db.listPairedDevices()
                    call.respondText(
                        buildJsonObject {
                            put("ok", true)
                            put("hostName", hostName)
                            put("filesCount", files.size)
                            put("ordersCount", orders.size)
                            put("pairedDevices", devices.size)
                            put("storagePath", db.storageDir.absolutePath)
                        }.toString(),
                        ContentType.Application.Json,
                    )
                }

                get("/api/sync/files") {
                    val payload = json.encodeToString(db.listFiles())
                    call.respondText(payload, ContentType.Application.Json)
                }

                get("/api/sync/files/{id}/download") {
                    val id = call.parameters["id"].orEmpty()
                    val rec = db.listFiles().firstOrNull { it.id == id }
                    val f = rec?.let { File(it.storedPath) }
                    if (rec == null || f == null || !f.exists()) {
                        call.respondText("Not found", status = HttpStatusCode.NotFound)
                        return@get
                    }
                    call.respondBytes(f.readBytes(), ContentType.Application.OctetStream)
                }

                // Streams file bytes from paired Android phone directly into Desktop's ~/PrintEasyFiles folder
                post("/api/sync/upload") {
                    val rawName = call.request.queryParameters["name"].orEmpty().ifBlank { "Synced_Doc.pdf" }
                    val safeName = rawName.substringAfterLast('/').substringAfterLast('\\')
                        .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                        .take(90)
                        .ifBlank { "Synced_Doc.pdf" }
                    val senderName = call.request.queryParameters["sender"].orEmpty()
                    val recipientName = call.request.queryParameters["recipient"].orEmpty()
                    val source = call.request.queryParameters["source"].orEmpty().ifBlank { "mobile_sync" }
                    val pickupCode = call.request.queryParameters["pickupCode"].orEmpty()
                    val peerName = call.request.queryParameters["deviceName"].orEmpty().ifBlank { "Paired Phone" }
                    val receivedAt = call.request.queryParameters["receivedAt"]?.toLongOrNull() ?: System.currentTimeMillis()
                    val note = call.request.queryParameters["note"].orEmpty()
                    val networkMode = call.request.queryParameters["networkMode"].orEmpty()

                    val dest = File(db.storageDir, "${UUID.randomUUID().toString().take(8)}_$safeName")
                    val bytesWritten = runCatching {
                        call.receiveChannel().toInputStream().use { input ->
                            dest.outputStream().buffered(64 * 1024).use { output ->
                                input.copyTo(output)
                            }
                        }
                    }.getOrElse {
                        dest.delete()
                        call.respondText(
                            buildJsonObject {
                                put("ok", false)
                                put("error", "Failed writing file: ${it.message}")
                            }.toString(),
                            ContentType.Application.Json,
                            HttpStatusCode.InternalServerError,
                        )
                        return@post
                    }

                    val isPdf = safeName.endsWith(".pdf", ignoreCase = true)
                    val scan = if (isPdf) runCatching { DocumentIntelligenceEngine.scanPdf(dest) }.getOrNull() else null

                    val record = DesktopFileRecord(
                        fileName = rawName,
                        storedPath = dest.absolutePath,
                        mimeType = if (isPdf) "application/pdf" else "application/octet-stream",
                        fileSizeBytes = bytesWritten,
                        totalPages = scan?.totalPages ?: 0,
                        bwPages = scan?.bwPages?.size ?: 0,
                        colorPages = scan?.colorPages?.size ?: 0,
                        source = source,
                        senderName = senderName,
                        recipientName = recipientName,
                        pickupCode = pickupCode,
                        isSynced = true,
                        syncedPeerName = peerName,
                        notes = note,
                        receivedAtMillis = receivedAt,
                    )
                    db.upsertFile(record)
                    logEvent(
                        "file_received",
                        "Received $rawName (${bytesWritten / 1024} KB) from $peerName${if (networkMode == SyncConnectionMode.MOBILE_DATA_RELAY.name) " [mobile data]" else ""}",
                    )
                    onDataChanged()

                    call.respondText(
                        buildJsonObject {
                            put("ok", true)
                            put("fileId", record.id)
                            put("storedPath", record.storedPath)
                            put("totalPages", record.totalPages)
                            put("bwPages", record.bwPages)
                            put("colorPages", record.colorPages)
                        }.toString(),
                        ContentType.Application.Json,
                    )
                }

                get("/api/sync/orders") {
                    call.respondText(json.encodeToString(db.listOrders()), ContentType.Application.Json)
                }

                post("/api/sync/orders") {
                    val order = runCatching { json.decodeFromString<DesktopOrderRecord>(call.receiveText()) }.getOrNull()
                    if (order == null) {
                        call.respondText(
                            buildJsonObject { put("ok", false); put("error", "Invalid order payload") }.toString(),
                            ContentType.Application.Json,
                            HttpStatusCode.BadRequest,
                        )
                        return@post
                    }
                    db.upsertOrder(order)
                    logEvent("order_updated", "Order #${order.pickupCode} (${order.fileName}) → ${order.status}")
                    onDataChanged()
                    call.respondText(buildJsonObject { put("ok", true); put("id", order.id) }.toString(), ContentType.Application.Json)
                }
            }
        }
        server?.start(wait = false)
        _running.value = true
        logEvent("paired", "Desktop sync listener started at ${pairingUrl()}")
    }

    fun stop() {
        server?.stop(500, 1000)
        server = null
        _running.value = false
    }

    private fun logEvent(type: String, message: String) {
        _events.update { list -> (listOf(SyncEventRecord(type = type, message = message)) + list).take(100) }
    }
}
