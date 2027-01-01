package com.example.sync

import android.content.Context
import android.os.Build
import com.example.data.OrderEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

enum class AutoConnectTransport(val label: String) {
    LAN_FAST("Connected on Wi-Fi"),
    INTERNET_RELAY("Connected via Internet"),
    WAITING("Auto-connect ready"),
}

data class CloudPeerDevice(
    val deviceId: String,
    val deviceName: String,
    val kind: String,
    val lanUrl: String = "",
    val lastSeenAtMs: Long = 0L,
)

data class AutoConnectState(
    val transport: AutoConnectTransport = AutoConnectTransport.WAITING,
    val accountHash: String = "",
    val pairedDesktop: PairedDesktopInfo? = null,
    val cloudPeers: List<CloudPeerDevice> = emptyList(),
    val pendingLargeFiles: List<CloudStoredFile> = emptyList(),
    val lastMessage: String = "",
    val isScanning: Boolean = false,
)

/**
 * Automatic zero-code, zero-QR connection engine for Print Easy Android:
 * 1) Listens for Desktop UDP beacons on port 47531 and auto-pairs over LAN when the
 *    SHA-256 hash of the signed-in email matches (fast, free, all file sizes).
 * 2) Publishes presence & checks peer devices via Supabase Storage so phone and PC
 *    stay connected over the Internet too — auto-syncing small files (<= 2 MB) while
 *    holding large files (> 2 MB) for manual user confirmation.
 */
object AutoConnectManager {
    const val UDP_DISCOVERY_PORT = 47531
    const val INTERNET_AUTO_SYNC_LIMIT_BYTES = DesktopPairingManager.INTERNET_AUTO_SYNC_LIMIT_BYTES

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var udpJob: Job? = null
    private var cloudJob: Job? = null

    @Volatile private var activeAccountHash: String = ""
    @Volatile private var lastLanPairAttemptMs: Long = 0L
    @Volatile private var lastLanConfirmedMs: Long = 0L
    @Volatile private var lastAttemptedUrl: String = ""

    private val _state = MutableStateFlow(AutoConnectState())
    val state: StateFlow<AutoConnectState> = _state.asStateFlow()

    fun hashAccountEmail(email: String?): String {
        val normalized = email?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun shouldAutoSyncFile(sizeBytes: Long, transport: AutoConnectTransport = _state.value.transport): Boolean {
        return when (transport) {
            AutoConnectTransport.LAN_FAST -> true
            AutoConnectTransport.INTERNET_RELAY -> sizeBytes <= INTERNET_AUTO_SYNC_LIMIT_BYTES
            AutoConnectTransport.WAITING -> false
        }
    }

    fun isLargeForInternet(sizeBytes: Long): Boolean = sizeBytes > INTERNET_AUTO_SYNC_LIMIT_BYTES

    fun start(context: Context, email: String?) {
        val appContext = context.applicationContext
        val hash = hashAccountEmail(email)
        val savedDesktop = DesktopPairingManager.loadPairedDesktop(appContext)
        if (hash.isEmpty()) {
            stop()
            return
        }
        val hashChanged = activeAccountHash != hash
        activeAccountHash = hash
        _state.update {
            it.copy(
                accountHash = hash,
                pairedDesktop = savedDesktop,
                isScanning = true,
            )
        }
        if (hashChanged) {
            lastLanPairAttemptMs = 0L
            lastLanConfirmedMs = 0L
            lastAttemptedUrl = ""
        }
        startUdpListener(appContext)
        startCloudPresenceLoop(appContext)
    }

    fun stop() {
        udpJob?.cancel()
        udpJob = null
        cloudJob?.cancel()
        cloudJob = null
        activeAccountHash = ""
        lastLanConfirmedMs = 0L
        _state.value = AutoConnectState()
    }

    fun refreshPairedFromPrefs(context: Context) {
        val saved = DesktopPairingManager.loadPairedDesktop(context.applicationContext)
        _state.update { state ->
            val nextTransport = if (saved == null && state.transport == AutoConnectTransport.LAN_FAST) {
                if (state.cloudPeers.isNotEmpty()) AutoConnectTransport.INTERNET_RELAY else AutoConnectTransport.WAITING
            } else state.transport
            state.copy(pairedDesktop = saved, transport = nextTransport)
        }
    }

    /**
     * Trigger a single immediate check against the currently paired desktop or cloud relay.
     */
    fun triggerManualRefresh(context: Context) {
        val appContext = context.applicationContext
        val hash = activeAccountHash
        if (hash.isEmpty()) return
        scope.launch {
            if (SupabaseStorageClient.isConfigured()) {
                runCatching { syncCloudPresenceAndFiles(appContext, hash) }
            }
        }
    }

    /**
     * Smart upload:
     * - On Wi-Fi/LAN with a live Desktop connection: uploads directly over LAN (all sizes free & fast).
     * - Over Internet relay: auto-uploads small files (<= 2 MB) to Supabase Storage; holds large files
     *   (> 2 MB) until `forceManual = true`.
     */
    suspend fun syncFileSmart(
        context: Context,
        order: OrderEntity,
        forceManual: Boolean = false,
        deleteLocalAfterSync: Boolean = false,
    ): SyncUploadResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val file = order.filePath?.let { File(it) }
        if (file == null || !file.exists()) {
            return@withContext SyncUploadResult(order.id, order.fileName, false, "File not stored on phone.")
        }
        val stateSnap = _state.value
        val desktop = stateSnap.pairedDesktop ?: DesktopPairingManager.loadPairedDesktop(appContext)
        val onLan = stateSnap.transport == AutoConnectTransport.LAN_FAST &&
            !DesktopPairingManager.detectNetworkKind(appContext).isMeteredCellular

        if (desktop != null && onLan) {
            val lanRes = DesktopPairingManager.uploadOrderFileToDesktop(
                context = appContext,
                desktop = desktop,
                order = order,
                deleteLocalAfterSync = deleteLocalAfterSync,
            )
            if (lanRes.ok) {
                return@withContext lanRes
            }
        }

        // Fall back to Internet relay (Supabase Storage)
        if (!SupabaseStorageClient.isConfigured()) {
            return@withContext SyncUploadResult(
                order.id,
                order.fileName,
                false,
                "PC not reachable on Wi-Fi and cloud relay is unavailable.",
            )
        }
        if (isLargeForInternet(file.length()) && !forceManual) {
            return@withContext SyncUploadResult(
                order.id,
                order.fileName,
                false,
                "Large file (>2 MB) — tap Sync Now to upload over Internet.",
            )
        }
        val hash = activeAccountHash
        if (hash.isEmpty()) {
            return@withContext SyncUploadResult(order.id, order.fileName, false, "Sign in to sync over Internet.")
        }
        val safeName = order.fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "Document.pdf" }
        val remotePath = "sync/$hash/files/${order.pickupCode.ifBlank { order.id.take(6) }}_$safeName"
        val uploadRes = SupabaseStorageClient.uploadFile(
            file = file,
            remotePath = remotePath,
            contentType = guessMimeType(safeName),
        )
        uploadRes.fold(
            onSuccess = {
                DesktopPairingManager.markSynced(appContext, order.id)
                if (deleteLocalAfterSync) runCatching { file.delete() }
                SyncUploadResult(order.id, order.fileName, true, "Synced via Internet relay")
            },
            onFailure = { err ->
                SyncUploadResult(order.id, order.fileName, false, err.message ?: "Internet sync failed")
            },
        )
    }

    private fun startUdpListener(appContext: Context) {
        if (udpJob?.isActive == true) return
        udpJob = scope.launch {
            var socket: DatagramSocket? = null
            try {
                socket = DatagramSocket(null).apply {
                    reuseAddress = true
                    soTimeout = 3_000
                    bind(InetSocketAddress(UDP_DISCOVERY_PORT))
                }
                val buffer = ByteArray(2048)
                while (isActive) {
                    val packet = DatagramPacket(buffer, buffer.size)
                    try {
                        socket.receive(packet)
                        val text = String(packet.data, packet.offset, packet.length, Charsets.UTF_8)
                        handleBeacon(appContext, text)
                    } catch (_: SocketTimeoutException) {
                        // Mark LAN stale if no beacon or confirmation in 18s
                        if (_state.value.transport == AutoConnectTransport.LAN_FAST &&
                            System.currentTimeMillis() - lastLanConfirmedMs > 18_000L
                        ) {
                            _state.update { s ->
                                s.copy(
                                    transport = if (s.cloudPeers.isNotEmpty()) {
                                        AutoConnectTransport.INTERNET_RELAY
                                    } else {
                                        AutoConnectTransport.WAITING
                                    },
                                )
                            }
                        }
                    } catch (_: Throwable) {
                        delay(1_000L)
                    }
                }
            } catch (_: Throwable) {
                // Socket bind failed (e.g., restricted sandbox); cloud relay still handles connection
            } finally {
                runCatching { socket?.close() }
            }
        }
    }

    private suspend fun handleBeacon(appContext: Context, jsonText: String) {
        val hash = activeAccountHash
        if (hash.isEmpty()) return
        val obj = runCatching { JSONObject(jsonText) }.getOrNull() ?: return
        if (obj.optString("app") != "printeasy") return
        val beaconHash = obj.optString("accountHash").trim()
        if (beaconHash != hash) return
        val lanUrl = obj.optString("url").trim().trimEnd('/')
        if (!lanUrl.startsWith("http")) return

        val now = System.currentTimeMillis()
        // If already confirmed on this exact URL recently, just keep the heartbeat alive
        if (lanUrl == lastAttemptedUrl &&
            _state.value.transport == AutoConnectTransport.LAN_FAST &&
            now - lastLanConfirmedMs < 20_000L
        ) {
            lastLanConfirmedMs = now
            return
        }
        // Throttle handshake attempts to once every 6s per URL
        if (lanUrl == lastAttemptedUrl && now - lastLanPairAttemptMs < 6_000L) return
        tryAutoPair(appContext, lanUrl, hash)
    }

    private suspend fun tryAutoPair(appContext: Context, lanUrl: String, hash: String) {
        lastLanPairAttemptMs = System.currentTimeMillis()
        lastAttemptedUrl = lanUrl
        DesktopPairingManager.autoPairWithDesktop(appContext, lanUrl, hash)
            .onSuccess { info ->
                lastLanConfirmedMs = System.currentTimeMillis()
                _state.update {
                    it.copy(
                        transport = AutoConnectTransport.LAN_FAST,
                        pairedDesktop = info,
                        lastMessage = "Auto-connected to ${info.hostName} on Wi-Fi",
                    )
                }
            }
    }

    private fun startCloudPresenceLoop(appContext: Context) {
        if (cloudJob?.isActive == true) return
        cloudJob = scope.launch {
            while (isActive) {
                val hash = activeAccountHash
                if (hash.isNotEmpty() && SupabaseStorageClient.isConfigured()) {
                    runCatching { syncCloudPresenceAndFiles(appContext, hash) }
                }
                delay(25_000L)
            }
        }
    }

    private suspend fun syncCloudPresenceAndFiles(appContext: Context, accountHash: String) {
        val deviceId = DesktopPairingManager.deviceId(appContext)
        val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Phone" }
        val payload = JSONObject()
            .put("deviceId", deviceId)
            .put("deviceName", deviceName)
            .put("kind", "android")
            .put("lanUrl", "")
            .put("lastSeenAtMs", System.currentTimeMillis())
            .toString()

        val tmp = File.createTempFile("pe_presence_", ".json", appContext.cacheDir)
        try {
            tmp.writeText(payload)
            SupabaseStorageClient.uploadFile(
                file = tmp,
                remotePath = "sync/$accountHash/devices/$deviceId.json",
                contentType = "application/json",
            )
        } finally {
            runCatching { tmp.delete() }
        }

        val deviceFiles = SupabaseStorageClient.listFiles("sync/$accountHash/devices").getOrDefault(emptyList())
        val peers = mutableListOf<CloudPeerDevice>()
        val now = System.currentTimeMillis()
        deviceFiles.filter { it.name.endsWith(".json") && !it.name.startsWith(deviceId) }.forEach { f ->
            runCatching {
                val text = URI(f.publicUrl).toURL().readText()
                val obj = JSONObject(text)
                val lastSeen = obj.optLong("lastSeenAtMs", 0L)
                if (now - lastSeen < 5 * 60_000L) {
                    peers.add(
                        CloudPeerDevice(
                            deviceId = obj.optString("deviceId", f.name.removeSuffix(".json")),
                            deviceName = obj.optString("deviceName", "PrintEasy-PC"),
                            kind = obj.optString("kind", "desktop"),
                            lanUrl = obj.optString("lanUrl", ""),
                            lastSeenAtMs = lastSeen,
                        ),
                    )
                }
            }
        }

        // Fallback LAN attempt via advertised lanUrl if router blocks UDP broadcast
        val desktopPeers = peers.filter { it.kind == "desktop" }
        val onWifi = !DesktopPairingManager.detectNetworkKind(appContext).isMeteredCellular &&
            DesktopPairingManager.detectNetworkKind(appContext) == NetworkKind.WIFI_OR_LAN
        if (onWifi && _state.value.transport != AutoConnectTransport.LAN_FAST) {
            desktopPeers.firstOrNull { it.lanUrl.startsWith("http") }?.let { pc ->
                tryAutoPair(appContext, pc.lanUrl, accountHash)
            }
        }

        val cloudFiles = SupabaseStorageClient.listFiles("sync/$accountHash/files").getOrDefault(emptyList())
        val large = cloudFiles.filter { it.sizeBytes > INTERNET_AUTO_SYNC_LIMIT_BYTES }

        _state.update { s ->
            val nextTransport = when {
                s.transport == AutoConnectTransport.LAN_FAST -> AutoConnectTransport.LAN_FAST
                desktopPeers.isNotEmpty() -> AutoConnectTransport.INTERNET_RELAY
                else -> AutoConnectTransport.WAITING
            }
            s.copy(
                transport = nextTransport,
                cloudPeers = desktopPeers,
                pendingLargeFiles = large,
            )
        }
    }

    private fun guessMimeType(name: String): String {
        val lower = name.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".pdf") -> "application/pdf"
            lower.endsWith(".png") -> "image/png"
            lower.endsWith(".jpg") || lower.endsWith(".jpeg") -> "image/jpeg"
            lower.endsWith(".docx") -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            lower.endsWith(".doc") -> "application/msword"
            lower.endsWith(".txt") -> "text/plain"
            else -> "application/octet-stream"
        }
    }
}
