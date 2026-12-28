package com.example.firebase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class GeocodedPlace(
    val displayName: String,
    val shortName: String,
    val lat: Double,
    val lng: Double,
    val placeType: String,
)

/**
 * Real-place geocoding powered by OpenStreetMap Nominatim (no API key needed).
 * Returns verified real-world coordinates so map searches always land on genuine places.
 */
object PlaceGeocoder {
    private const val USER_AGENT = "PrintEasyApp/1.0 (com.aistudio.printeasy.k7m2qr)"
    private const val TIMEOUT_MS = 8000

    suspend fun searchPlaces(query: String, limit: Int = 6): Result<List<GeocodedPlace>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.length < 2) return@withContext Result.success(emptyList())
            var conn: HttpURLConnection? = null
            try {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                val endpoint = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=$limit&addressdetails=0&q=$encoded"
                conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "application/json")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("Could not reach place search (HTTP $code)."))
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                val out = buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                        val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                        val display = obj.optString("display_name").trim()
                        if (display.isEmpty()) continue
                        val short = obj.optString("name").trim()
                            .ifEmpty { display.substringBefore(",").trim() }
                        val type = obj.optString("type").replace('_', ' ').trim()
                        add(
                            GeocodedPlace(
                                displayName = display,
                                shortName = short,
                                lat = lat,
                                lng = lon,
                                placeType = type,
                            ),
                        )
                    }
                }
                Result.success(out)
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                conn?.disconnect()
            }
        }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    fun formatDistance(km: Double): String = when {
        km < 0.05 -> "Here"
        km < 1.0 -> "${(km * 1000).toInt()} m"
        km < 10.0 -> String.format(Locale.US, "%.1f km", km)
        else -> String.format(Locale.US, "%.0f km", km)
    }
}
