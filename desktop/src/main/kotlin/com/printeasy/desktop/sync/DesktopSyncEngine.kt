package com.printeasy.desktop.sync

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.security.MessageDigest
import java.util.Locale

@Serializable
data class CloudPeerDevice(
    val deviceId: String,
    val deviceName: String,
    val kind: String, // "desktop" | "android"
    val lanUrl: String = "",
    val lastSeenAtMs: Long = System.currentTimeMillis(),
)

@Serializable
data class CloudFileManifestEntry(
    val id: String,
    val fileName: String,
    val sizeBytes: Long,
    val remotePath: String,
    val mimeType: String = "application/octet-stream",
    val uploadedBy: String = "",
    val pickupCode: String = "",
    val customerName: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
)

enum class DesktopSyncTransport(val label: String) {
    LAN_FAST("Same Wi-Fi (Fast & Free)"),
    INTERNET_RELAY("Internet Relay (Large files manual)"),
    WAITING("Waiting for your phone"),
}

/**
 * Automatic zero-code, zero-QR account sync engine for Print Easy Desktop:
 * 1) Broadcasts a lightweight UDP beacon on port 47531 containing only the SHA-256 hash
 *    of the signed-in user's email (never plaintext email) so Android finds & connects
 *    automatically on the same Wi-Fi/hotspot.
 * 2) Publishes presence & file manifest via Supabase Storage when configured so devices
 *    stay connected over the Internet too — auto-syncing small files (<= internetAutoLimitMb)
 *    and holding large files for manual sync.
 */
object DesktopAutoSyncEngine {
    const val UDP_DISCOVERY_PORT = 47531
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var beaconJob: Job? = null
    private var cloudJob: Job? = null

    @Volatile private var currentEmailHash: String = ""
    @Volatile private var currentHostName: String = "PrintEasy-PC"
    @Volatile private var currentLanUrl: String = ""
    @Volatile private var currentPort: Int = 8090
    @Volatile private var internetAutoLimitBytes: Long = 2L * 1024L * 1024L

    val desktopDeviceId: String by lazy {
        val dir = File(System.getProperty("user.home"), ".printeasy").apply { if (!dirExists(this)) mkdirs() }
        val f = File(dir, "device_id.txt")
        if (f.exists()) f.readText().trim().ifBlank { generateAndSave(f) } else generateAndSave(f)
    }

    private val _transportState = MutableStateFlow(DesktopSyncTransport.WAITING)
    val transportState: StateFlow<DesktopSyncTransport> = _transportState.asStateFlow()

    private val _cloudPeers = MutableStateFlow<List<CloudPeerDevice>>(emptyList())
    val cloudPeers: StateFlow<List<CloudPeerDevice>> = _cloudPeers.asStateFlow()

    private val _cloudPendingLargeFiles = MutableStateFlow<List<CloudFileManifestEntry>>(emptyList())
    val cloudPendingLargeFiles: StateFlow<List<CloudFileManifestEntry>> = _cloudPendingLargeFiles.asStateFlow()

    private fun dirExists(f: File): Boolean = f.exists() && f.isDirectory

    private fun generateAndSave(f: File): String {
        val id = "pc_${java.util.UUID.randomUUID().toString().take(12)}"
        runCatching { f.writeText(id) }
        return id
    }

    fun hashAccountEmail(email: String?): String {
        val normalized = email?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (normalized.isEmpty()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun matchesAccountHash(incomingHash: String?): Boolean {
        val active = currentEmailHash
        return active.isNotEmpty() && !incomingHash.isNullOrBlank() && active == incomingHash.trim()
    }

    fun updateAccountAndNetwork(
        email: String?,
        hostName: String,
        lanUrl: String,
        httpPort: Int,
        internetAutoSyncLimitBytes: Long = 2L * 1024L * 1024L,
    ) {
        currentEmailHash = hashAccountEmail(email)
        currentHostName = hostName
        currentLanUrl = lanUrl
        currentPort = httpPort
        internetAutoLimitBytes = internetAutoSyncLimitBytes
        if (currentEmailHash.isNotEmpty()) {
            startLoopsIfNeeded()
        } else {
            stop()
        }
    }

    fun markLanPeerActive() {
        _transportState.value = DesktopSyncTransport.LAN_FAST
    }

    private fun startLoopsIfNeeded() {
        if (beaconJob?.isActive != true) {
            beaconJob = scope.launch {
                while (isActive) {
                    if (currentEmailHash.isNotEmpty() && currentLanUrl.isNotBlank()) {
                        sendUdpBeacon()
                    }
                    delay(2_500L)
                }
            }
        }
        if (cloudJob?.isActive != true) {
            cloudJob = scope.launch {
                while (isActive) {
                    val hash = currentEmailHash
                    if (hash.isNotEmpty() && SupabaseStorageClient.isConfigured()) {
                        runCatching { syncCloudPresenceAndManifest(hash) }
                    }
                    delay(25_000L)
                }
            }
        }
    }

    private fun sendUdpBeacon() {
        val payload = buildJsonObject {
            put("app", "printeasy")
            put("v", 1)
            put("accountHash", currentEmailHash)
            put("hostName", currentHostName)
            put("url", currentLanUrl)
            put("port", currentPort)
        }.toString().toByteArray(Charsets.UTF_8)

        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                // Global broadcast
                runCatching {
                    socket.send(DatagramPacket(payload, payload.size, InetAddress.getByName("255.255.255.255"), UDP_DISCOVERY_PORT))
                }
                // Subnet-specific broadcast addresses (much more reliable on Windows Wi-Fi/hotspots)
                NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                    .filter { it.isUp && !it.isLoopback }
                    .flatMap { it.interfaceAddresses }
                    .mapNotNull { it.broadcast }
                    .filterIsInstance<Inet4Address>()
                    .distinct()
                    .forEach { bcast ->
                        runCatching {
                            socket.send(DatagramPacket(payload, payload.size, bcast, UDP_DISCOVERY_PORT))
                        }
                    }
            }
        }
    }

    private suspend fun syncCloudPresenceAndManifest(accountHash: String) {
        val me = CloudPeerDevice(
            deviceId = desktopDeviceId,
            deviceName = currentHostName,
            kind = "desktop",
            lanUrl = currentLanUrl,
            lastSeenAtMs = System.currentTimeMillis(),
        )
        val tmp = File.createTempFile("pe_presence_", ".json")
        try {
            tmp.writeText(json.encodeToString(me))
            SupabaseStorageClient.uploadFile(
                file = tmp,
                remotePath = "sync/$accountHash/devices/$desktopDeviceId.json",
                contentType = "application/json",
            )
        } finally {
            tmp.delete()
        }

        // Check peer device presence files
        val deviceFiles = SupabaseStorageClient.listFiles("sync/$accountHash/devices").getOrDefault(emptyList())
        val peers = mutableListOf<CloudPeerDevice>()
        val now = System.currentTimeMillis()
        deviceFiles.filter { it.name.endsWith(".json") && !it.name.startsWith(desktopDeviceId) }.forEach { f ->
            runCatching {
                val text = java.net.URI(f.publicUrl).toURL().readText()
                val dev = json.decodeFromString<CloudPeerDevice>(text)
                if (now - dev.lastSeenAtMs < 5 * 60_000L) {
                    peers.add(dev)
                }
            }
        }
        _cloudPeers.value = peers
        if (_transportState.value != DesktopSyncTransport.LAN_FAST && peers.isNotEmpty()) {
            _transportState.value = DesktopSyncTransport.INTERNET_RELAY
        }

        // Check files published under sync/<accountHash>/files and flag large ones for manual sync
        val cloudFiles = SupabaseStorageClient.listFiles("sync/$accountHash/files").getOrDefault(emptyList())
        val large = cloudFiles
            .filter { it.sizeBytes > internetAutoLimitBytes }
            .map {
                CloudFileManifestEntry(
                    id = it.path,
                    fileName = it.name,
                    sizeBytes = it.sizeBytes,
                    remotePath = it.path,
                    mimeType = it.mimeType.ifBlank { "application/octet-stream" },
                )
            }
        _cloudPendingLargeFiles.value = large
    }

    fun stop() {
        beaconJob?.cancel()
        beaconJob = null
        cloudJob?.cancel()
        cloudJob = null
        _transportState.value = DesktopSyncTransport.WAITING
        _cloudPeers.value = emptyList()
    }
}
