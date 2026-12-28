package com.example.firebase

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class AccurateLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val provider: String,
    val timeMillis: Long,
) {
    fun formatAccuracy(): String = if (accuracyMeters >= 1000f) {
        String.format(Locale.US, "±%.1f km", accuracyMeters / 1000f)
    } else {
        "±${accuracyMeters.toInt().coerceAtLeast(1)} m"
    }
}

/**
 * Best-effort high-accuracy GPS location fetcher using Android LocationManager.
 * Requests live high-accuracy fixes from GPS + Network providers and returns
 * the tightest horizontal-accuracy reading available (typical phone hardware
 * achieves ~3–8 m outdoors; 2 cm requires external RTK survey receivers).
 */
object HighAccuracyLocationHelper {
    private const val STALE_MS = 2 * 60 * 1000L
    private const val GOOD_ACCURACY_METERS = 8f
    private const val LISTEN_TIMEOUT_MS = 4800L

    @SuppressLint("MissingPermission")
    fun getBestLastKnown(context: Context): AccurateLocation? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER,
        )
        val now = System.currentTimeMillis()
        val candidates = providers.mapNotNull { p ->
            runCatching { lm.getLastKnownLocation(p) }.getOrNull()
        }
        val best = candidates.minByOrNull { loc ->
            val agePenalty = if (now - loc.time > STALE_MS) 250f else 0f
            val acc = if (loc.hasAccuracy()) loc.accuracy else 999f
            acc + agePenalty
        }
        return best?.toAccurate()
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchFreshBestLocation(context: Context): AccurateLocation? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        var best = getBestLastKnown(context)

        // Request an active live fix to tighten accuracy beyond stale cached readings.
        val live = withTimeoutOrNull(LISTEN_TIMEOUT_MS) {
            suspendCancellableCoroutine<Location?> { cont ->
                var bestLive: Location? = null
                val done = java.util.concurrent.atomic.AtomicBoolean(false)

                fun finish(loc: Location?) {
                    if (done.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(loc)
                    }
                }

                val enabledProviders = buildList {
                    if (runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)) {
                        add(LocationManager.GPS_PROVIDER)
                    }
                    if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
                        add(LocationManager.NETWORK_PROVIDER)
                    }
                }

                if (enabledProviders.isEmpty()) {
                    finish(null)
                    return@suspendCancellableCoroutine
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val executor = context.mainExecutor
                    val cancelSignals = mutableListOf<android.os.CancellationSignal>()
                    var remaining = enabledProviders.size
                    enabledProviders.forEach { provider ->
                        val signal = android.os.CancellationSignal()
                        cancelSignals.add(signal)
                        runCatching {
                            lm.getCurrentLocation(provider, signal, executor) { loc ->
                                if (loc != null) {
                                    val prev = bestLive
                                    if (prev == null || accuracyOf(loc) < accuracyOf(prev)) {
                                        bestLive = loc
                                    }
                                    if (accuracyOf(loc) <= GOOD_ACCURACY_METERS) {
                                        cancelSignals.forEach { runCatching { it.cancel() } }
                                        finish(bestLive)
                                        return@getCurrentLocation
                                    }
                                }
                                remaining--
                                if (remaining <= 0) finish(bestLive)
                            }
                        }.onFailure {
                            remaining--
                            if (remaining <= 0) finish(bestLive)
                        }
                    }
                    cont.invokeOnCancellation {
                        cancelSignals.forEach { runCatching { it.cancel() } }
                    }
                } else {
                    val listener = object : LocationListener {
                        override fun onLocationChanged(location: Location) {
                            val prev = bestLive
                            if (prev == null || accuracyOf(location) < accuracyOf(prev)) {
                                bestLive = location
                            }
                            if (accuracyOf(location) <= GOOD_ACCURACY_METERS) {
                                runCatching { lm.removeUpdates(this) }
                                finish(bestLive)
                            }
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    enabledProviders.forEach { provider ->
                        runCatching {
                            lm.requestLocationUpdates(provider, 250L, 0f, listener, Looper.getMainLooper())
                        }
                    }
                    cont.invokeOnCancellation {
                        runCatching { lm.removeUpdates(listener) }
                    }
                }
            }
        }

        if (live != null) {
            val liveAcc = live.toAccurate()
            if (best == null || liveAcc.accuracyMeters <= best.accuracyMeters + 5f || System.currentTimeMillis() - best.timeMillis > STALE_MS) {
                best = liveAcc
            }
        }
        return best
    }

    private fun accuracyOf(loc: Location): Float = if (loc.hasAccuracy()) loc.accuracy else 999f

    private fun Location.toAccurate(): AccurateLocation = AccurateLocation(
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = accuracyOf(this),
        provider = provider ?: "gps",
        timeMillis = time,
    )
}
