package com.example.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import com.example.data.OrderEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

enum class NetworkKind(val label: String, val isMeteredCellular: Boolean) {
    WIFI_OR_LAN("Wi-Fi / Local Network (Fast & Free)", false),
    CELLULAR("Mobile Data (Uses Data Bundle)", true),
    OFFLINE("Offline", false),
}

data class PairedDesktopInfo(
    val baseUrl: String,
    val hostName: String,
    val pairingCode: String,
    val storagePath: String = "",
    val pairedAtMillis: Long = System.currentTimeMillis(),
)

data class SyncUploadResult(
    val orderId: String,
    val fileName: String,
    val ok: Boolean,
    val message: String,
)

/**
 * Manages pairing between Android and Print Easy Desktop (Windows),
 * smart Wi-Fi vs Mobile Data detection, synced/marked file tracking,
 * and selective file transfer over LAN HTTP.
 */
object DesktopPairingManager {
    private const val PREFS = "print_easy_desktop_sync"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_BASE_URL = "desktop_base_url"
    private const val KEY_HOST_NAME = "desktop_host_name"
    private const val KEY_PAIR_CODE = "desktop_pair_code"
    private const val KEY_STORAGE_PATH = "desktop_storage_path"
    private const val KEY_PAIRED_AT = "desktop_paired_at"
    private const val KEY_SYNCED_IDS = "synced_file_ids"
    private const val KEY_MARKED_IDS = "marked_file_ids"

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 60_000

    fun deviceId(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getString(KEY_DEVICE_ID, null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString(KEY_DEVICE_ID, it).apply()
        }
    }

    fun detectNetworkKind(context: Context): NetworkKind {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return NetworkKind.OFFLINE
        val net = cm.activeNetwork ?: return NetworkKind.OFFLINE
        val caps = cm.getNetworkCapabilities(net) ?: return NetworkKind.OFFLINE
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.WIFI_OR_LAN
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkKind.CELLULAR
            else -> NetworkKind.OFFLINE
        }
    }

    fun loadPairedDesktop(context: Context): PairedDesktopInfo? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val url = p.getString(KEY_BASE_URL, "").orEmpty()
        if (url.isBlank()) return null
        return PairedDesktopInfo(
            baseUrl = url,
            hostName = p.getString(KEY_HOST_NAME, "PrintEasy-PC").orEmpty(),
            pairingCode = p.getString(KEY_PAIR_CODE, "").orEmpty(),
            storagePath = p.getString(KEY_STORAGE_PATH, "").orEmpty(),
            pairedAtMillis = p.getLong(KEY_PAIRED_AT, 0L),
        )
    }

    fun unpair(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_BASE_URL)
            .remove(KEY_HOST_NAME)
            .remove(KEY_PAIR_CODE)
            .remove(KEY_STORAGE_PATH)
            .remove(KEY_PAIRED_AT)
            .apply()
    }

    fun getSyncedIds(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_SYNCED_IDS, emptySet())?.toSet() ?: emptySet()

    fun markSynced(context: Context, id: String) {
        val next = getSyncedIds(context) + id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY_SYNCED_IDS, next).apply()
    }

    fun getMarkedIds(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY_MARKED_IDS, emptySet())?.toSet() ?: emptySet()

    fun toggleMarked(context: Context, id: String): Boolean {
        val current = getMarkedIds(context)
        val nowMarked = id !in current
        val next = if (nowMarked) current + id else current - id
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putStringSet(KEY_MARKED_IDS, next).apply()
        return nowMarked
    }

    /**
     * Parses either a direct URL (http://192.168.x.x:8090) or a Desktop QR payload
     * (printeasy-pair://connect?url=...&code=...&host=...).
     */
    fun parsePairingInput(rawUrlOrQr: String, fallbackCode: String): Pair<String, String> {
        val trimmed = rawUrlOrQr.trim()
        if (trimmed.startsWith("printeasy-pair://")) {
            val query = trimmed.substringAfter('?', "")
            val params = query.split("&").mapNotNull {
                val k = it.substringBefore('=', "")
                val v = it.substringAfter('=', "")
                if (k.isBlank()) null else k to v
            }.toMap()
            return (params["url"].orEmpty().trimEnd('/')) to (params["code"].orEmpty().ifBlank { fallbackCode })
        }
        val cleanUrl = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed.trimEnd('/')
        } else {
            "http://${trimmed.trimEnd('/')}"
        }
        return cleanUrl to fallbackCode.trim()
    }

    const val INTERNET_AUTO_SYNC_LIMIT_BYTES = 2L * 1024L * 1024L

    private fun persistPairedDesktop(context: Context, info: PairedDesktopInfo) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_BASE_URL, info.baseUrl)
            .putString(KEY_HOST_NAME, info.hostName)
            .putString(KEY_PAIR_CODE, info.pairingCode)
            .putString(KEY_STORAGE_PATH, info.storagePath)
            .putLong(KEY_PAIRED_AT, info.pairedAtMillis)
            .apply()
    }

    /**
     * Zero-code, zero-QR auto-pair with a Print Easy Desktop running the same signed-in account.
     */
    suspend fun autoPairWithDesktop(
        context: Context,
        baseUrl: String,
        accountHash: String,
    ): Result<PairedDesktopInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = baseUrl.trim().trimEnd('/')
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "Invalid Desktop address."
            }
            require(accountHash.isNotBlank()) { "Sign in first to auto-connect." }
            val netMode = if (detectNetworkKind(context).isMeteredCellular) "MOBILE_DATA_RELAY" else "LAN_WIFI"
            val payload = JSONObject()
                .put("accountHash", accountHash)
                .put("deviceId", deviceId(context))
                .put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                .put("networkMode", netMode)
                .toString()

            val (httpCode, bodyText) = postJson("$cleanUrl/api/sync/auto-pair", payload)
            if (httpCode !in 200..299) {
                val errMsg = runCatching { JSONObject(bodyText).optString("error") }.getOrNull().orEmpty()
                error(errMsg.ifBlank { "Auto-connect failed (HTTP $httpCode)" })
            }
            val json = JSONObject(bodyText)
            val info = PairedDesktopInfo(
                baseUrl = json.optString("url", cleanUrl).ifBlank { cleanUrl },
                hostName = json.optString("hostName", "PrintEasy-PC"),
                pairingCode = "AUTO",
                storagePath = json.optString("storagePath", ""),
            )
            persistPairedDesktop(context, info)
            info
        }
    }

    suspend fun pairWithDesktop(
        context: Context,
        rawUrlOrQr: String,
        pairingCode: String,
    ): Result<PairedDesktopInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, code) = parsePairingInput(rawUrlOrQr, pairingCode)
            require(baseUrl.startsWith("http")) { "Enter your Desktop IP:port (e.g. 192.168.1.25:8090)." }
            require(code.length >= 4) { "Enter the 6-digit pairing code shown on Desktop." }

            val netMode = if (detectNetworkKind(context).isMeteredCellular) "MOBILE_DATA_RELAY" else "LAN_WIFI"
            val payload = JSONObject()
                .put("code", code)
                .put("deviceId", deviceId(context))
                .put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                .put("networkMode", netMode)
                .toString()

            val (httpCode, bodyText) = postJson("$baseUrl/api/pair/confirm", payload)
            if (httpCode !in 200..299) {
                val errMsg = runCatching { JSONObject(bodyText).optString("error") }.getOrNull().orEmpty()
                error(errMsg.ifBlank { "Pairing failed (HTTP $httpCode)" })
            }
            val json = JSONObject(bodyText)
            val info = PairedDesktopInfo(
                baseUrl = baseUrl,
                hostName = json.optString("hostName", "PrintEasy-PC"),
                pairingCode = code,
                storagePath = json.optString("storagePath", ""),
            )
            persistPairedDesktop(context, info)
            info
        }
    }

    suspend fun uploadOrderFileToDesktop(
        context: Context,
        desktop: PairedDesktopInfo,
        order: OrderEntity,
        deleteLocalAfterSync: Boolean = false,
    ): SyncUploadResult = withContext(Dispatchers.IO) {
        val path = order.filePath
        val file = path?.let { File(it) }
        if (file == null || !file.exists()) {
            return@withContext SyncUploadResult(order.id, order.fileName, false, "File not stored on phone.")
        }
        val netMode = if (detectNetworkKind(context).isMeteredCellular) "MOBILE_DATA_RELAY" else "LAN_WIFI"
        val enc = { s: String -> URLEncoder.encode(s, "UTF-8") }
        val urlStr = "${desktop.baseUrl}/api/sync/upload" +
            "?name=${enc(order.fileName)}" +
            "&sender=${enc(order.customerName)}" +
            "&recipient=${enc(order.shopName)}" +
            "&source=${enc(order.source)}" +
            "&pickupCode=${enc(order.pickupCode)}" +
            "&deviceName=${enc("${Build.MANUFACTURER} ${Build.MODEL}".trim())}" +
            "&receivedAt=${order.createdAtMillis}" +
            "&networkMode=$netMode"

        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Content-Type", "application/octet-stream")
                setFixedLengthStreamingMode(file.length())
            }
            try {
                file.inputStream().use { input ->
                    conn.outputStream.use { output -> input.copyTo(output) }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext SyncUploadResult(order.id, order.fileName, false, "HTTP $code")
                }
                markSynced(context, order.id)
                pushOrderMetadata(desktop, order)
                if (deleteLocalAfterSync) {
                    runCatching { file.delete() }
                }
                SyncUploadResult(order.id, order.fileName, true, "Synced to ${desktop.hostName}")
            } finally {
                conn.disconnect()
            }
        }.getOrElse { err ->
            SyncUploadResult(order.id, order.fileName, false, err.message ?: "Transfer failed")
        }
    }

    private fun pushOrderMetadata(desktop: PairedDesktopInfo, order: OrderEntity) {
        runCatching {
            val payload = JSONObject()
                .put("id", order.id)
                .put("pickupCode", order.pickupCode)
                .put("customerName", order.customerName)
                .put("fileName", order.fileName)
                .put("filePath", "")
                .put("source", order.source)
                .put("status", order.status)
                .put("bwPages", order.bwPages)
                .put("colorPages", order.colorPages)
                .put("copies", order.copies)
                .put("totalZmw", order.total)
                .put("note", order.quoteNote)
                .put("updatedAtMillis", order.updatedAtMillis)
                .toString()
            postJson("${desktop.baseUrl}/api/sync/orders", payload)
        }
    }

    private fun postJson(urlStr: String, jsonBody: String): Pair<Int, String> {
        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setFixedLengthStreamingMode(bytes.size)
        }
        return try {
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            conn.disconnect()
        }
    }
}
