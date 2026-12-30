package com.example.server

import android.content.Context
import com.example.data.PrintEasyRepository
import com.example.domain.DeliveryMethod
import com.example.domain.OrderStatus
import com.example.domain.PricingEngine
import com.example.domain.UrgencyTier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong

/**
 * Shared state holder bridging LocalServerService, Room PrintEasyRepository,
 * and the Compose UI.
 */
object ServerController {

    private val _state = MutableStateFlow(ServerRuntimeState())
    val state: StateFlow<ServerRuntimeState> = _state.asStateFlow()

    private val nextLogId = AtomicLong(1L)

    @Volatile
    private var activeServer: LocalHttpServer? = null

    fun startServer(port: Int, context: Context? = null): Result<Unit> {
        val existing = activeServer
        if (existing != null && existing.isRunning && existing.port == port) {
            return Result.success(Unit)
        }
        stopServerInternal(logStop = false)

        val repo = context?.let { PrintEasyRepository.getInstance(it.applicationContext) }
        val filesDir = context?.applicationContext?.filesDir

        if (repo != null) {
            runBlocking { repo.ensureSeeded() }
        }

        _state.update {
            it.copy(
                status = ServerStatus.STARTING,
                port = port,
                lastError = null,
            )
        }

        val server = LocalHttpServer(
            port = port,
            filesDir = filesDir,
            shopProvider = {
                if (repo != null) runBlocking { repo.getHostShop() }
                else throw IllegalStateException("Repository unavailable")
            },
            ordersProvider = {
                if (repo != null) runBlocking { repo.getOrdersSnapshot() } else emptyList()
            },
            orderByIdProvider = { id ->
                if (repo != null) runBlocking { repo.getOrderById(id) } else null
            },
            orderByCodeProvider = { code ->
                if (repo != null) runBlocking { repo.getOrderByPickupCode(code) } else null
            },
            onLanOrderUpload = { upload ->
                if (repo == null) null
                else runBlocking {
                    val shop = repo.getHostShop()
                    val totalPages = upload.analysis.totalPages.coerceAtLeast(1)
                    val (bwPages, colorPages) = when (upload.colorMode) {
                        "bw" -> totalPages to 0
                        "color" -> 0 to totalPages
                        else -> upload.analysis.bwPages to upload.analysis.colorPages
                    }
                    val created = repo.createOrder(
                        shop = shop,
                        customerName = upload.customerName,
                        source = "lan",
                        analysis = upload.analysis,
                        fallbackFileName = upload.fileName,
                        bwPages = bwPages,
                        colorPages = colorPages,
                        copies = upload.copies,
                        finishing = upload.finishing,
                        deliveryMethod = DeliveryMethod.IN_SHOP,
                        deliveryAddress = "In-Shop Counter",
                        distanceKm = 0.0,
                        urgency = UrgencyTier.STANDARD,
                        paymentMethod = upload.paymentMethod,
                        note = upload.note,
                    )
                    recordMessage(
                        sender = "${created.customerName} (#${created.pickupCode})",
                        message = "Uploaded ${created.fileName} • ${created.totalPages}p × ${created.copies} (${PricingEngine.formatKwacha(created.total)})",
                        clientIp = upload.clientIp,
                    )
                    created
                }
            },
            onOrderStatusUpdate = { orderId, newStatus ->
                if (repo == null) false
                else runBlocking {
                    if (repo.getOrderById(orderId) == null) return@runBlocking false
                    repo.updateOrderStatus(orderId, newStatus)
                    recordSystem("Counter PC Update", "Order $orderId → ${newStatus.label}")
                    true
                }
            },
            onRequestLogged = { method, path, clientIp, statusCode ->
                recordRequest(method, path, clientIp, statusCode)
            },
            onMessageReceived = { sender, message, clientIp ->
                recordMessage(sender, message, clientIp)
            },
            statusProvider = {
                val snapshot = _state.value
                val started = snapshot.startedAtMillis ?: System.currentTimeMillis()
                val uptimeSec = ((System.currentTimeMillis() - started) / 1000L).coerceAtLeast(0L)
                Triple(uptimeSec, snapshot.requestCount, snapshot.messageCount)
            },
            onServerError = { errorMsg ->
                _state.update { current ->
                    current.copy(
                        status = ServerStatus.ERROR,
                        lastError = errorMsg,
                        logs = prependLog(
                            current.logs,
                            ServerLogEntry(
                                id = nextLogId.getAndIncrement(),
                                timestampMillis = System.currentTimeMillis(),
                                type = LogEntryType.ERROR,
                                title = "Server Error",
                                detail = errorMsg,
                            ),
                        ),
                    )
                }
            },
            onClientSeen = { clientIp, deviceName ->
                recordClientSeen(clientIp, deviceName)
            },
            assetProvider = context?.applicationContext?.let { appCtx ->
                { assetPath ->
                    runCatching {
                        appCtx.assets.open(assetPath).use { it.readBytes() }
                    }.getOrNull()
                }
            },
            messagesProvider = { orderId ->
                if (repo == null) emptyList()
                else runBlocking { repo.getMessagesForOrder(orderId) }
            },
            onOrderMessage = { orderId, senderRole, senderName, message, clientIp ->
                if (repo == null) null
                else runBlocking {
                    repo.sendMessage(orderId, senderRole, senderName, message)
                    recordMessage(
                        sender = "$senderName ($orderId)",
                        message = message,
                        clientIp = clientIp,
                    )
                    repo.getMessagesForOrder(orderId).lastOrNull()
                }
            },
            onOrderCancel = { orderId, clientIp ->
                if (repo == null) false
                else runBlocking {
                    val existing = repo.getOrderById(orderId) ?: return@runBlocking false
                    repo.updateOrderStatus(orderId, OrderStatus.CANCELLED)
                    recordSystem("Order Cancelled", "#${existing.pickupCode} cancelled by customer ($clientIp)")
                    true
                }
            },
        )

        return try {
            server.start()
            activeServer = server
            val now = System.currentTimeMillis()
            _state.update { current ->
                current.copy(
                    status = ServerStatus.ONLINE,
                    port = port,
                    startedAtMillis = now,
                    lastError = null,
                    logs = prependLog(
                        current.logs,
                        ServerLogEntry(
                            id = nextLogId.getAndIncrement(),
                            timestampMillis = now,
                            type = LogEntryType.SYSTEM,
                            title = "Server Started",
                            detail = "Customer Portal & PC Counter ready on port $port",
                        ),
                    ),
                )
            }
            Result.success(Unit)
        } catch (e: IOException) {
            val friendly = when {
                e.message?.contains("EADDRINUSE", ignoreCase = true) == true ||
                    e.message?.contains("Address already in use", ignoreCase = true) == true ->
                    "Port $port is already in use. Choose another port and try again."
                e.message?.contains("EACCES", ignoreCase = true) == true ||
                    e.message?.contains("Permission denied", ignoreCase = true) == true ->
                    "Port $port is restricted by Android. Use 1024–65535."
                else -> e.message ?: "Failed to start server on port $port."
            }
            _state.update { current ->
                current.copy(
                    status = ServerStatus.ERROR,
                    startedAtMillis = null,
                    lastError = friendly,
                    logs = prependLog(
                        current.logs,
                        ServerLogEntry(
                            id = nextLogId.getAndIncrement(),
                            timestampMillis = System.currentTimeMillis(),
                            type = LogEntryType.ERROR,
                            title = "Start Failed",
                            detail = friendly,
                        ),
                    ),
                )
            }
            Result.failure(e)
        }
    }

    fun stopServer() {
        stopServerInternal(logStop = true)
    }

    private fun stopServerInternal(logStop: Boolean) {
        val server = activeServer
        activeServer = null
        server?.stop()

        _state.update { current ->
            val updatedLogs = if (logStop && (current.status == ServerStatus.ONLINE || current.status == ServerStatus.STARTING)) {
                prependLog(
                    current.logs,
                    ServerLogEntry(
                        id = nextLogId.getAndIncrement(),
                        timestampMillis = System.currentTimeMillis(),
                        type = LogEntryType.SYSTEM,
                        title = "Server Stopped",
                        detail = "Closed port ${current.port}",
                    ),
                )
            } else current.logs
            current.copy(
                status = ServerStatus.OFFLINE,
                startedAtMillis = null,
                logs = updatedLogs,
            )
        }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    private fun recordSystem(title: String, detail: String) {
        _state.update { current ->
            current.copy(
                logs = prependLog(
                    current.logs,
                    ServerLogEntry(
                        id = nextLogId.getAndIncrement(),
                        timestampMillis = System.currentTimeMillis(),
                        type = LogEntryType.SYSTEM,
                        title = title,
                        detail = detail,
                    ),
                ),
            )
        }
    }

    private fun recordRequest(method: String, path: String, clientIp: String, statusCode: Int) {
        _state.update { current ->
            current.copy(
                requestCount = current.requestCount + 1,
                logs = prependLog(
                    current.logs,
                    ServerLogEntry(
                        id = nextLogId.getAndIncrement(),
                        timestampMillis = System.currentTimeMillis(),
                        type = LogEntryType.REQUEST,
                        title = "$method $path",
                        detail = "From $clientIp",
                        clientIp = clientIp,
                        statusCode = statusCode,
                    ),
                ),
            )
        }
    }

    private fun recordMessage(sender: String, message: String, clientIp: String) {
        _state.update { current ->
            current.copy(
                requestCount = current.requestCount + 1,
                messageCount = current.messageCount + 1,
                logs = prependLog(
                    current.logs,
                    ServerLogEntry(
                        id = nextLogId.getAndIncrement(),
                        timestampMillis = System.currentTimeMillis(),
                        type = LogEntryType.MESSAGE,
                        title = sender,
                        detail = message,
                        clientIp = clientIp,
                        statusCode = 200,
                    ),
                ),
            )
        }
    }

    private fun recordClientSeen(clientIp: String, deviceName: String) {
        val now = System.currentTimeMillis()
        val id = "$clientIp|$deviceName"
        _state.update { current ->
            val existing = current.connectedClients.firstOrNull { it.id == id }
            val updated = if (existing != null) {
                current.connectedClients.map {
                    if (it.id == id) it.copy(lastSeenMillis = now) else it
                }.sortedByDescending { it.lastSeenMillis }
            } else {
                (listOf(
                    ConnectedClient(
                        id = id,
                        deviceName = deviceName,
                        ip = clientIp,
                        firstSeenMillis = now,
                        lastSeenMillis = now,
                    ),
                ) + current.connectedClients).take(ServerRuntimeState.MAX_CLIENTS)
            }
            current.copy(connectedClients = updated)
        }
    }

    private fun prependLog(existing: List<ServerLogEntry>, entry: ServerLogEntry): List<ServerLogEntry> {
        return buildList(minOf(existing.size + 1, ServerRuntimeState.MAX_LOG_ENTRIES)) {
            add(entry)
            val limit = ServerRuntimeState.MAX_LOG_ENTRIES - 1
            for (i in 0 until minOf(existing.size, limit)) add(existing[i])
        }
    }
}
