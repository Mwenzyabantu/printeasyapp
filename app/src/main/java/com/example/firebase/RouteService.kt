package com.example.firebase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.util.GeoPoint
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.roundToInt

data class RouteInfo(
    val points: List<GeoPoint>,
    val distanceKm: Double,
    val driveMinutes: Int,
    val walkMinutes: Int,
    val isLiveRoute: Boolean,
)

/**
 * Free, zero-API-key road routing & ETA estimator powered by OSRM (Open Source Routing Machine).
 * Falls back gracefully to a smart straight-line estimate when offline or rate-limited.
 */
object RouteService {
    private const val TIMEOUT_MS = 6000
    private const val USER_AGENT = "PrintEasyApp/1.0 (com.aistudio.printeasy.k7m2qr)"

    suspend fun fetchRoute(
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double,
    ): RouteInfo = withContext(Dispatchers.IO) {
        val straightKm = PlaceGeocoder.haversineKm(startLat, startLng, endLat, endLng)
        if (straightKm < 0.02) {
            return@withContext RouteInfo(
                points = listOf(GeoPoint(startLat, startLng), GeoPoint(endLat, endLng)),
                distanceKm = straightKm,
                driveMinutes = 0,
                walkMinutes = 0,
                isLiveRoute = true,
            )
        }
        val driveRes = runCatching { queryOsrm("driving", startLat, startLng, endLat, endLng) }.getOrNull()
        val walkRes = runCatching { queryOsrm("foot", startLat, startLng, endLat, endLng) }.getOrNull()

        if (driveRes != null) {
            val distKm = driveRes.distanceMeters / 1000.0
            val driveMins = (driveRes.durationSeconds / 60.0).roundToInt().coerceAtLeast(1)
            val walkMins = if (walkRes != null) {
                (walkRes.durationSeconds / 60.0).roundToInt().coerceAtLeast(1)
            } else {
                estimateWalkMinutes(distKm)
            }
            return@withContext RouteInfo(
                points = driveRes.points,
                distanceKm = distKm,
                driveMinutes = driveMins,
                walkMinutes = walkMins,
                isLiveRoute = true,
            )
        }

        val estRoadKm = straightKm * 1.25
        RouteInfo(
            points = listOf(GeoPoint(startLat, startLng), GeoPoint(endLat, endLng)),
            distanceKm = estRoadKm,
            driveMinutes = estimateDriveMinutes(estRoadKm),
            walkMinutes = estimateWalkMinutes(estRoadKm),
            isLiveRoute = false,
        )
    }

    private data class OsrmResult(
        val points: List<GeoPoint>,
        val distanceMeters: Double,
        val durationSeconds: Double,
    )

    private fun queryOsrm(
        profile: String,
        startLat: Double,
        startLng: Double,
        endLat: Double,
        endLng: Double,
    ): OsrmResult? {
        var conn: HttpURLConnection? = null
        return try {
            val urlStr = "https://router.project-osrm.org/route/v1/$profile/$startLng,$startLat;$endLng,$endLat?overview=full&geometries=geojson"
            conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val routes = root.optJSONArray("routes") ?: return null
            if (routes.length() == 0) return null
            val first = routes.getJSONObject(0)
            val distance = first.optDouble("distance", 0.0)
            val duration = first.optDouble("duration", 0.0)
            val coords = first.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return null
            val pts = buildList(coords.length()) {
                for (i in 0 until coords.length()) {
                    val pair = coords.optJSONArray(i) ?: continue
                    val lon = pair.optDouble(0, Double.NaN)
                    val lat = pair.optDouble(1, Double.NaN)
                    if (!lat.isNaN() && !lon.isNaN()) add(GeoPoint(lat, lon))
                }
            }
            if (pts.size < 2) null else OsrmResult(pts, distance, duration)
        } finally {
            conn?.disconnect()
        }
    }

    fun formatDuration(minutes: Int): String = when {
        minutes <= 0 -> "<1 min"
        minutes < 60 -> "$minutes min"
        else -> {
            val h = minutes / 60
            val m = minutes % 60
            if (m == 0) "${h}h" else "${h}h ${m}m"
        }
    }

    fun estimateWalkMinutes(km: Double): Int = ((km / 4.8) * 60.0).roundToInt().coerceAtLeast(1)
    fun estimateDriveMinutes(km: Double): Int = ((km / 28.0) * 60.0).roundToInt().coerceAtLeast(1)

    /**
     * Quick LAN reachability probe so customers on the same Wi-Fi network as the shop
     * connect directly over local Wi-Fi without using mobile data bundles.
     */
    suspend fun isLanServerReachable(lanUrl: String?): Boolean = withContext(Dispatchers.IO) {
        val clean = lanUrl?.trim()?.trimEnd('/').orEmpty()
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            return@withContext false
        }
        var conn: HttpURLConnection? = null
        try {
            val pingUrl = if (clean.endsWith("/api/ping")) clean else "$clean/api/ping"
            conn = (URL(pingUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1300
                readTimeout = 1300
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
            }
            if (conn.responseCode !in 200..299) return@withContext false
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            body.contains("Print Easy", ignoreCase = true) || body.contains("\"lan\":true", ignoreCase = true)
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    /**
     * Fetches live order status from the shop's LAN server without using mobile data.
     */
    suspend fun fetchLanOrderMessages(lanUrl: String, idOrCode: String): List<org.json.JSONObject>? =
        withContext(Dispatchers.IO) {
            val clean = lanUrl.trim().trimEnd('/')
            if (clean.isEmpty() || idOrCode.isBlank()) return@withContext null
            var conn: HttpURLConnection? = null
            try {
                val safeId = java.net.URLEncoder.encode(idOrCode, "UTF-8")
                conn = (URL("$clean/api/orders/$safeId/messages").openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 1500
                    readTimeout = 1800
                    setRequestProperty("Accept", "application/json")
                }
                if (conn.responseCode !in 200..299) return@withContext null
                val arr = org.json.JSONArray(conn.inputStream.bufferedReader().use { it.readText() })
                buildList(arr.length()) {
                    for (i in 0 until arr.length()) {
                        arr.optJSONObject(i)?.let { add(it) }
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun postLanOrderMessage(
        lanUrl: String,
        idOrCode: String,
        senderRole: String,
        senderName: String,
        message: String,
    ): Boolean = withContext(Dispatchers.IO) {
        val clean = lanUrl.trim().trimEnd('/')
        if (clean.isEmpty() || idOrCode.isBlank() || message.isBlank()) return@withContext false
        var conn: HttpURLConnection? = null
        try {
            val safeId = java.net.URLEncoder.encode(idOrCode, "UTF-8")
            val payload = JSONObject().apply {
                put("senderRole", senderRole)
                put("senderName", senderName.take(100))
                put("message", message.take(1000))
            }.toString().toByteArray(Charsets.UTF_8)
            conn = (URL("$clean/api/orders/$safeId/messages").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 1500
                readTimeout = 2000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(payload) }
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun cancelLanOrder(lanUrl: String, idOrCode: String): Boolean = withContext(Dispatchers.IO) {
        val clean = lanUrl.trim().trimEnd('/')
        if (clean.isEmpty() || idOrCode.isBlank()) return@withContext false
        var conn: HttpURLConnection? = null
        try {
            val safeId = java.net.URLEncoder.encode(idOrCode, "UTF-8")
            conn = (URL("$clean/api/orders/$safeId/cancel").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 1500
                readTimeout = 2000
            }
            conn.responseCode in 200..299
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }
}
