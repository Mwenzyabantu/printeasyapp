package com.example.server

import androidx.compose.runtime.Immutable

enum class ServerStatus {
    OFFLINE,
    STARTING,
    ONLINE,
    ERROR,
}

enum class LogEntryType {
    SYSTEM,
    REQUEST,
    MESSAGE,
    ERROR,
}

@Immutable
data class NetworkAddress(
    val ip: String,
    val interfaceName: String,
    val label: String,
    val priority: Int,
)

@Immutable
data class ServerLogEntry(
    val id: Long,
    val timestampMillis: Long,
    val type: LogEntryType,
    val title: String,
    val detail: String,
    val clientIp: String? = null,
    val statusCode: Int? = null,
)

@Immutable
data class ConnectedClient(
    val id: String,
    val deviceName: String,
    val ip: String,
    val firstSeenMillis: Long,
    val lastSeenMillis: Long,
) {
    fun isConnectedNow(nowMillis: Long = System.currentTimeMillis()): Boolean =
        (nowMillis - lastSeenMillis) <= ACTIVE_WINDOW_MS

    companion object {
        const val ACTIVE_WINDOW_MS = 120_000L

        fun parseDeviceName(userAgent: String?): String {
            val ua = userAgent.orEmpty()
            if (ua.isBlank()) return "Connected Device"
            return when {
                ua.contains("iPhone", true) -> "iPhone"
                ua.contains("iPad", true) -> "iPad"
                ua.contains("TECNO", true) -> "Tecno Phone"
                ua.contains("Infinix", true) -> "Infinix Phone"
                ua.contains("itel", true) -> "itel Phone"
                ua.contains("SM-", true) || ua.contains("Samsung", true) -> "Samsung Phone"
                ua.contains("Redmi", true) -> "Redmi Phone"
                ua.contains("Xiaomi", true) || ua.contains("Mi ", true) -> "Xiaomi Phone"
                ua.contains("HUAWEI", true) || ua.contains("HONOR", true) -> "Huawei Phone"
                ua.contains("Pixel", true) -> "Google Pixel"
                ua.contains("Nokia", true) -> "Nokia Phone"
                ua.contains("OPPO", true) -> "OPPO Phone"
                ua.contains("vivo", true) -> "vivo Phone"
                ua.contains("Android", true) -> "Android Phone"
                ua.contains("Windows", true) -> "Windows PC"
                ua.contains("Macintosh", true) || ua.contains("Mac OS", true) -> "Mac"
                ua.contains("CrOS", true) -> "Chromebook"
                ua.contains("Linux", true) -> "Linux PC"
                else -> "Web Browser"
            }
        }

        fun parseDeviceFormFactor(userAgent: String?): String {
            val ua = userAgent.orEmpty()
            return when {
                ua.contains("iPad", true) || ua.contains("Tablet", true) -> "tablet"
                ua.contains("iPhone", true) || ua.contains("iPod", true) ||
                    ua.contains("Mobile", true) ||
                    (ua.contains("Android", true) && !ua.contains("Tablet", true)) -> "phone"
                ua.contains("Windows", true) || ua.contains("Macintosh", true) ||
                    ua.contains("Mac OS", true) || ua.contains("CrOS", true) ||
                    ua.contains("X11", true) || ua.contains("Linux", true) -> "desktop"
                else -> "desktop"
            }
        }
    }
}

@Immutable
data class ServerRuntimeState(
    val status: ServerStatus = ServerStatus.OFFLINE,
    val port: Int = DEFAULT_PORT,
    val startedAtMillis: Long? = null,
    val requestCount: Int = 0,
    val messageCount: Int = 0,
    val lastError: String? = null,
    val logs: List<ServerLogEntry> = emptyList(),
    val connectedClients: List<ConnectedClient> = emptyList(),
) {
    companion object {
        const val DEFAULT_PORT = 8080
        const val MIN_PORT = 1024
        const val MAX_PORT = 65535
        const val MAX_LOG_ENTRIES = 120
        const val MAX_CLIENTS = 60
    }
}
