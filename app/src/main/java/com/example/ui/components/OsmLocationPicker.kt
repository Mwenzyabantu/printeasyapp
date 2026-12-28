package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material.icons.rounded.Map as MapIcon
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.JetBrainsMonoFontFamily
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale

private enum class MapLayer(val label: String) {
    STREET("Street"),
    TERRAIN("Terrain"),
}

/**
 * Interactive pin picker with Street View (default) and Terrain View layers.
 * Initializes osmdroid cache & download threads before creating MapView, calls onResume()
 * immediately on mount so tiles load on first frame, and renders a crisp custom pin marker.
 */
@Composable
fun OsmLocationPicker(
    latitude: Double,
    longitude: Double,
    shopTitle: String,
    onLocationChanged: (lat: Double, lng: Double) -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val safeLat = if (latitude == 0.0 && longitude == 0.0) -12.80240 else latitude
    val safeLng = if (latitude == 0.0 && longitude == 0.0) 28.21320 else longitude

    remember(context) {
        val cfg = Configuration.getInstance()
        val prefs = context.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
        cfg.load(context, prefs)
        val baseDir = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        val tileDir = File(baseDir, "tiles").apply { mkdirs() }
        cfg.osmdroidBasePath = baseDir
        cfg.osmdroidTileCache = tileDir
        cfg.userAgentValue = "PrintEasyShopOwner/1.0 (com.aistudio.printeasy.k7m2qr)"
        cfg.tileDownloadThreads = 4
        cfg.tileFileSystemThreads = 4
        cfg.tileFileSystemCacheMaxBytes = 64L * 1024L * 1024L
        cfg.isDebugMode = false
        true
    }

    val pinDrawable = remember(context) { createShopPinDrawable(context) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var markerRef by remember { mutableStateOf<Marker?>(null) }
    var selectedLayer by remember { mutableStateOf(MapLayer.STREET) }
    var retryTick by remember { mutableIntStateOf(0) }
    var useOsmBackup by remember { mutableStateOf(false) }
    var latText by remember(safeLat) { mutableStateOf("%.5f".format(Locale.US, safeLat)) }
    var lngText by remember(safeLng) { mutableStateOf("%.5f".format(Locale.US, safeLng)) }
    val hasInternet = remember(retryTick) { isOnline(context) }

    val streetTileSource = remember { MapTileSources.streetTileSource }

    fun activeTileSource(): OnlineTileSourceBase = when {
        selectedLayer == MapLayer.TERRAIN -> MapTileSources.esriTerrainTileSource
        useOsmBackup -> TileSourceFactory.MAPNIK
        else -> streetTileSource
    }

    val movePin: (Double, Double, Boolean) -> Unit = { newLat, newLng, recenter ->
        val clampedLat = newLat.coerceIn(-85.0, 85.0)
        val clampedLng = newLng.coerceIn(-180.0, 180.0)
        val pt = GeoPoint(clampedLat, clampedLng)
        markerRef?.position = pt
        if (recenter) {
            mapViewRef?.controller?.animateTo(pt)
        }
        mapViewRef?.invalidate()
        latText = "%.5f".format(Locale.US, clampedLat)
        lngText = "%.5f".format(Locale.US, clampedLng)
        onLocationChanged(clampedLat, clampedLng)
    }

    val fetchCurrentLocation: () -> Unit = {
        val loc = getBestLastKnownLocation(context)
        if (loc != null) {
            movePin(loc.first, loc.second, true)
            onStatusMessage("Pinned your current GPS location.")
        } else {
            onStatusMessage("No recent GPS fix yet — tap the map directly to pin your shop.")
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            fetchCurrentLocation()
        } else {
            onStatusMessage("Location permission denied — tap anywhere on the map to pin manually.")
        }
    }

    val currentMapView = mapViewRef
    DisposableEffect(lifecycleOwner, currentMapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> currentMapView?.onResume()
                Lifecycle.Event.ON_PAUSE -> currentMapView?.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .height(292.dp),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    factory = { ctx ->
                        MapView(ctx).apply {
                            setUseDataConnection(true)
                            isTilesScaledToDpi = true
                            setMultiTouchControls(true)
                            minZoomLevel = 3.0
                            maxZoomLevel = 18.0
                            setTileSource(activeTileSource())
                            val startPoint = GeoPoint(safeLat, safeLng)
                            controller.setZoom(15.0)
                            controller.setCenter(startPoint)

                            val pin = Marker(this).apply {
                                position = startPoint
                                icon = pinDrawable
                                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                                title = shopTitle.ifBlank { "My Print Shop" }
                            }
                            overlays.add(pin)
                            markerRef = pin

                            val tapReceiver = object : MapEventsReceiver {
                                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                                    p ?: return false
                                    movePin(p.latitude, p.longitude, false)
                                    return true
                                }

                                override fun longPressHelper(p: GeoPoint?): Boolean {
                                    p ?: return false
                                    movePin(p.latitude, p.longitude, true)
                                    return true
                                }
                            }
                            overlays.add(0, MapEventsOverlay(tapReceiver))

                            setOnTouchListener { v, event ->
                                when (event.actionMasked) {
                                    android.view.MotionEvent.ACTION_DOWN,
                                    android.view.MotionEvent.ACTION_MOVE,
                                    -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                    android.view.MotionEvent.ACTION_UP,
                                    android.view.MotionEvent.ACTION_CANCEL,
                                    -> v.parent?.requestDisallowInterceptTouchEvent(false)
                                }
                                false
                            }

                            // Crucial: resume immediately inside Compose AndroidView so tiles download on first frame.
                            onResume()
                            post {
                                controller.setCenter(startPoint)
                                invalidate()
                            }
                            mapViewRef = this
                        }
                    },
                    update = { view ->
                        val desired = activeTileSource()
                        if (view.tileProvider.tileSource.name() != desired.name()) {
                            view.tileProvider.clearTileCache()
                            view.setTileSource(desired)
                            view.onResume()
                        }
                        markerRef?.title = shopTitle.ifBlank { "My Print Shop" }
                        view.postInvalidate()
                    },
                    onRelease = { view ->
                        view.onPause()
                        view.onDetach()
                        if (mapViewRef === view) {
                            mapViewRef = null
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp)),
                )

                // Top-left hint badge
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = if (hasInternet) "Tap to place pin" else "No internet for tiles",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                }

                // Top-right Street / Terrain segmented toggle
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        MapLayer.entries.forEach { layer ->
                            val selected = selectedLayer == layer
                            Surface(
                                onClick = {
                                    selectedLayer = layer
                                    useOsmBackup = false
                                },
                                shape = RoundedCornerShape(999.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                modifier = Modifier.testTag("map_layer_${layer.name.lowercase()}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        imageVector = if (layer == MapLayer.STREET) Icons.Rounded.MapIcon else Icons.Rounded.Terrain,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = layer.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom-left Retry / Alt-Source pill
                Surface(
                    onClick = {
                        retryTick++
                        if (selectedLayer == MapLayer.STREET) {
                            useOsmBackup = !useOsmBackup
                        }
                        mapViewRef?.let { mv ->
                            mv.tileProvider.clearTileCache()
                            mv.setTileSource(activeTileSource())
                            mv.invalidate()
                        }
                        onStatusMessage(
                            if (selectedLayer == MapLayer.STREET && useOsmBackup) {
                                "Switched to alternate street map tiles."
                            } else {
                                "Reloading ${selectedLayer.label.lowercase()} map tiles…"
                            },
                        )
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(10.dp)
                        .testTag("map_retry_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload map tiles",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Reload",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        )
                    }
                }

                // Zoom controls
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SmallFloatingActionButton(
                        onClick = { mapViewRef?.controller?.zoomIn() },
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Zoom in")
                    }
                    SmallFloatingActionButton(
                        onClick = { mapViewRef?.controller?.zoomOut() },
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Zoom out")
                    }
                }
            }
        }

        // GPS button + Coordinates
        FilledTonalButton(
            onClick = {
                val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                if (hasFine || hasCoarse) {
                    fetchCurrentLocation()
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                        ),
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("use_gps_button"),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 14.dp),
        ) {
            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Use My Current GPS Location")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = latText,
                onValueChange = { raw ->
                    latText = raw
                    raw.toDoubleOrNull()?.let { movePin(it, safeLng, true) }
                },
                label = { Text("Latitude") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = lngText,
                onValueChange = { raw ->
                    lngText = raw
                    raw.toDoubleOrNull()?.let { movePin(safeLat, it, true) }
                },
                label = { Text("Longitude") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun createShopPinDrawable(context: Context): BitmapDrawable {
    val density = context.resources.displayMetrics.density
    val w = (36f * density).toInt().coerceAtLeast(72)
    val h = (46f * density).toInt().coerceAtLeast(92)
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val cx = w / 2f
    val circleY = w / 2f - 2f * density
    val radius = w * 0.36f

    // Ground shadow
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(90, 0, 0, 0)
    }
    canvas.drawOval(cx - radius * 0.45f, h - 6f * density, cx + radius * 0.45f, h - 1f * density, shadowPaint)

    // Pin teardrop shape
    val path = Path().apply {
        addCircle(cx, circleY, radius, Path.Direction.CW)
        moveTo(cx - radius * 0.72f, circleY + radius * 0.56f)
        lineTo(cx, h - 3f * density)
        lineTo(cx + radius * 0.72f, circleY + radius * 0.56f)
        close()
    }

    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 3f * density
    }
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor("#1D4ED8")
        style = Paint.Style.FILL
    }
    canvas.drawPath(path, fillPaint)
    canvas.drawPath(path, strokePaint)

    val centerDot = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
    }
    canvas.drawCircle(cx, circleY, radius * 0.38f, centerDot)

    return BitmapDrawable(context.resources, bmp)
}

private fun isOnline(context: Context): Boolean {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

@SuppressLint("MissingPermission")
private fun getBestLastKnownLocation(context: Context): Pair<Double, Double>? {
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val providers = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.PASSIVE_PROVIDER,
    )
    var bestTime = -1L
    var bestPair: Pair<Double, Double>? = null
    for (p in providers) {
        val loc = runCatching { lm.getLastKnownLocation(p) }.getOrNull() ?: continue
        if (loc.time > bestTime) {
            bestTime = loc.time
            bestPair = loc.latitude to loc.longitude
        }
    }
    return bestPair
}
