package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.view.MotionEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Map as MapIcon
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SatelliteAlt
import androidx.compose.material.icons.rounded.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.firebase.PublicShopDirectoryItem
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File

private enum class CustomerMapLayer(val label: String, val icon: ImageVector) {
    STREET("Default", Icons.Rounded.MapIcon),
    SATELLITE("Satellite", Icons.Rounded.SatelliteAlt),
    TERRAIN("Terrain", Icons.Rounded.Terrain),
}

@Composable
fun CustomerShopMap(
    shops: List<PublicShopDirectoryItem>,
    selectedShopId: String?,
    centerLat: Double,
    centerLng: Double,
    centerLabel: String,
    userAccuracyMeters: Float? = null,
    routePoints: List<GeoPoint> = emptyList(),
    pickReferenceMode: Boolean = false,
    compactPreviewMode: Boolean = false,
    onReferencePicked: ((Double, Double) -> Unit)? = null,
    onSelectShop: (PublicShopDirectoryItem) -> Unit,
    onCenterOnUser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    remember(context) {
        val cfg = Configuration.getInstance()
        val prefs = context.getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
        cfg.load(context, prefs)
        val baseDir = File(context.cacheDir, "osmdroid").apply { mkdirs() }
        val tileDir = File(baseDir, "tiles").apply { mkdirs() }
        cfg.osmdroidBasePath = baseDir
        cfg.osmdroidTileCache = tileDir
        cfg.userAgentValue = "PrintEasyCustomer/1.0 (com.aistudio.printeasy.k7m2qr)"
        cfg.tileDownloadThreads = 4
        cfg.tileFileSystemThreads = 4
        cfg.tileFileSystemCacheMaxBytes = 64L * 1024L * 1024L
        cfg.isDebugMode = false
        true
    }

    // Google Maps-inspired pin palette & glyphs
    val shopPin = remember(context) { createGoogleStylePin(context, 0xFF1A73E8.toInt(), large = false, showPrinterGlyph = true) }
    val selectedShopPin = remember(context) { createGoogleStylePin(context, 0xFFEA4335.toInt(), large = true, showPrinterGlyph = true) }
    val referencePin = remember(context) { createGoogleStylePin(context, 0xFF7C3AED.toInt(), large = true, showPrinterGlyph = false) }
    val userDot = remember(context) { createUserDotDrawable(context) }

    var mapViewRef by remember { mutableStateOf<MapView?>(null) }
    var layer by remember { mutableStateOf(CustomerMapLayer.STREET) }
    var showLayerPicker by remember { mutableStateOf(false) }
    var lastFittedRouteKey by remember { mutableStateOf<String?>(null) }

    val streetTileSource = remember { MapTileSources.streetTileSource }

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
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(centerLat, centerLng, mapViewRef) {
        mapViewRef?.controller?.animateTo(GeoPoint(centerLat, centerLng))
    }

    LaunchedEffect(layer, mapViewRef) {
        val mv = mapViewRef ?: return@LaunchedEffect
        val src = when (layer) {
            CustomerMapLayer.STREET -> streetTileSource
            CustomerMapLayer.SATELLITE -> MapTileSources.esriSatelliteTileSource
            CustomerMapLayer.TERRAIN -> MapTileSources.esriTerrainTileSource
        }
        mv.setTileSource(src)
        mv.invalidate()
    }

    LaunchedEffect(
        shops,
        selectedShopId,
        centerLat,
        centerLng,
        centerLabel,
        userAccuracyMeters,
        routePoints,
        pickReferenceMode,
        mapViewRef,
    ) {
        val mv = mapViewRef ?: return@LaunchedEffect
        mv.overlays.clear()

        if (pickReferenceMode && onReferencePicked != null) {
            val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                    showLayerPicker = false
                    if (p != null) onReferencePicked(p.latitude, p.longitude)
                    return true
                }

                override fun longPressHelper(p: GeoPoint?): Boolean {
                    showLayerPicker = false
                    if (p != null) onReferencePicked(p.latitude, p.longitude)
                    return true
                }
            })
            mv.overlays.add(tapOverlay)
        } else {
            mv.overlays.add(
                MapEventsOverlay(object : MapEventsReceiver {
                    override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                        showLayerPicker = false
                        return false
                    }
                    override fun longPressHelper(p: GeoPoint?): Boolean = false
                }),
            )
        }

        // Real road route polyline with crisp Google Maps double-stroke casing
        if (routePoints.size >= 2) {
            val casingLine = Polyline(mv).apply {
                setPoints(routePoints)
                outlinePaint.color = 0xFF174EA6.toInt()
                outlinePaint.strokeWidth = 14f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                outlinePaint.isAntiAlias = true
            }
            val innerLine = Polyline(mv).apply {
                setPoints(routePoints)
                outlinePaint.color = 0xFF4285F4.toInt()
                outlinePaint.strokeWidth = 9f
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.strokeJoin = Paint.Join.ROUND
                outlinePaint.isAntiAlias = true
            }
            mv.overlays.add(casingLine)
            mv.overlays.add(innerLine)
        }

        // User GPS accuracy halo circle (scaled cleanly to reported horizontal accuracy)
        if (!pickReferenceMode && userAccuracyMeters != null && userAccuracyMeters in 2f..500f) {
            val circle = Polygon(mv).apply {
                points = Polygon.pointsAsCircle(GeoPoint(centerLat, centerLng), userAccuracyMeters.toDouble())
                fillPaint.color = 0x224285F4
                outlinePaint.color = 0x661A73E8
                outlinePaint.strokeWidth = 2f
            }
            mv.overlays.add(circle)
        }

        // Reference / Customer anchor marker
        val anchor = Marker(mv).apply {
            position = GeoPoint(centerLat, centerLng)
            title = centerLabel
            icon = if (pickReferenceMode) referencePin else userDot
            if (pickReferenceMode) {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            } else {
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            }
        }
        mv.overlays.add(anchor)

        // Registered shop markers (draw unselected first, selected on top)
        val sortedForDraw = shops.sortedBy { if (it.id == selectedShopId) 1 else 0 }
        sortedForDraw.forEach { shop ->
            if (shop.latitude !in -85.0..85.0 || shop.longitude !in -180.0..180.0) return@forEach
            val isSelected = shop.id == selectedShopId
            val marker = Marker(mv).apply {
                position = GeoPoint(shop.latitude, shop.longitude)
                title = shop.name
                snippet = shop.location.ifBlank { shop.landmarkDirections }
                icon = if (isSelected) selectedShopPin else shopPin
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                setOnMarkerClickListener { _, _ ->
                    showLayerPicker = false
                    onSelectShop(shop)
                    true
                }
            }
            mv.overlays.add(marker)
        }

        // Smoothly fit route bounds once per selected shop + anchor pair (like Google Maps)
        val routeKey = "${selectedShopId.orEmpty()}:${routePoints.size}:${centerLat.toInt()}:${centerLng.toInt()}"
        if (!compactPreviewMode && !pickReferenceMode && routePoints.size >= 2 && routeKey != lastFittedRouteKey) {
            lastFittedRouteKey = routeKey
            runCatching {
                val box = BoundingBox.fromGeoPoints(routePoints)
                mv.zoomToBoundingBox(box, true, 120)
            }
        }
        mv.invalidate()
    }

    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(if (compactPreviewMode) 18.dp else 22.dp),
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
        color = cs.surfaceVariant,
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { ctx ->
                    MapView(ctx).apply {
                        setUseDataConnection(true)
                        isTilesScaledToDpi = true
                        setMultiTouchControls(true)
                        minZoomLevel = 3.0
                        maxZoomLevel = 20.0
                        setTileSource(streetTileSource)
                        controller.setZoom(if (compactPreviewMode) 15.0 else 14.5)
                        controller.setCenter(GeoPoint(centerLat, centerLng))
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> v.parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
                        }
                        onResume()
                        mapViewRef = this
                    }
                },
                onRelease = { view ->
                    view.onPause()
                    view.onDetach()
                    if (mapViewRef === view) mapViewRef = null
                },
                modifier = Modifier.fillMaxSize(),
            )

            // Top-left status pill (accuracy or tap hint)
            Surface(
                shape = CircleShape,
                color = cs.surface.copy(alpha = 0.94f),
                shadowElevation = 3.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp),
            ) {
                val pillText = when {
                    pickReferenceMode -> "Tap map to pin place"
                    userAccuracyMeters != null && userAccuracyMeters < 999f ->
                        "${shops.size} shop${if (shops.size == 1) "" else "s"} · ±${userAccuracyMeters.toInt().coerceAtLeast(1)} m"
                    else -> "${shops.size} shop${if (shops.size == 1) "" else "s"}"
                }
                Text(
                    text = pillText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            // Top-right Google Maps-style floating circular Layers button + clean 3-option picker
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    onClick = { showLayerPicker = !showLayerPicker },
                    shape = CircleShape,
                    color = cs.surface.copy(alpha = 0.96f),
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("customer_map_layer_toggle"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = "Map type",
                            tint = if (showLayerPicker) cs.primary else cs.onSurface,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = showLayerPicker,
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    exit = fadeOut() + scaleOut(targetScale = 0.9f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cs.surface.copy(alpha = 0.97f),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CustomerMapLayer.entries.forEach { option ->
                                val active = option == layer
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            layer = option
                                            showLayerPicker = false
                                        }
                                        .padding(4.dp)
                                        .testTag("map_layer_${option.name.lowercase()}"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (active) cs.primaryContainer else cs.surfaceVariant)
                                            .border(
                                                width = if (active) 2.dp else 1.dp,
                                                color = if (active) cs.primary else cs.outlineVariant.copy(alpha = 0.5f),
                                                shape = RoundedCornerShape(12.dp),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = option.icon,
                                            contentDescription = option.label,
                                            tint = if (active) cs.primary else cs.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (active) cs.primary else cs.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom-right floating Google Maps-style controls
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (!compactPreviewMode) {
                    SmallFloatingActionButton(
                        onClick = onCenterOnUser,
                        shape = CircleShape,
                        containerColor = cs.surface.copy(alpha = 0.96f),
                        contentColor = Color(0xFF1A73E8),
                        modifier = Modifier.testTag("customer_map_center_button"),
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "Center on my location")
                    }
                }
                SmallFloatingActionButton(
                    onClick = { mapViewRef?.controller?.zoomIn() },
                    shape = CircleShape,
                    containerColor = cs.surface.copy(alpha = 0.96f),
                    contentColor = cs.onSurface,
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in")
                }
                SmallFloatingActionButton(
                    onClick = { mapViewRef?.controller?.zoomOut() },
                    shape = CircleShape,
                    containerColor = cs.surface.copy(alpha = 0.96f),
                    contentColor = cs.onSurface,
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out")
                }
            }
        }
    }
}

private fun createGoogleStylePin(
    context: Context,
    fillColor: Int,
    large: Boolean,
    showPrinterGlyph: Boolean,
): BitmapDrawable {
    val size = if (large) 104 else 82
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val headRadius = size * 0.29f
    val headCy = size * 0.34f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Soft ground shadow ellipse
    paint.color = 0x33000000
    canvas.drawOval(cx - size * 0.14f, size * 0.90f, cx + size * 0.14f, size * 0.97f, paint)

    // White outer border teardrop
    val outerPath = Path().apply {
        addCircle(cx, headCy, headRadius, Path.Direction.CW)
        moveTo(cx - headRadius * 0.76f, headCy + headRadius * 0.56f)
        lineTo(cx, size * 0.93f)
        lineTo(cx + headRadius * 0.76f, headCy + headRadius * 0.56f)
        close()
    }
    paint.color = 0xFFFFFFFF.toInt()
    canvas.drawPath(outerPath, paint)

    // Main pin fill
    val innerRadius = headRadius * 0.85f
    val innerPath = Path().apply {
        addCircle(cx, headCy, innerRadius, Path.Direction.CW)
        moveTo(cx - innerRadius * 0.76f, headCy + innerRadius * 0.56f)
        lineTo(cx, size * 0.87f)
        lineTo(cx + innerRadius * 0.76f, headCy + innerRadius * 0.56f)
        close()
    }
    paint.color = fillColor
    canvas.drawPath(innerPath, paint)

    // Inner glyph
    paint.color = 0xFFFFFFFF.toInt()
    if (showPrinterGlyph) {
        val w = innerRadius * 0.95f
        val h = innerRadius * 0.56f
        // Paper tray top
        canvas.drawRoundRect(cx - w * 0.32f, headCy - h * 0.72f, cx + w * 0.32f, headCy - h * 0.18f, 2f, 2f, paint)
        // Printer body
        canvas.drawRoundRect(cx - w * 0.55f, headCy - h * 0.24f, cx + w * 0.55f, headCy + h * 0.34f, 4f, 4f, paint)
        // Printed sheet bottom
        paint.color = fillColor
        canvas.drawRect(cx - w * 0.3f, headCy + h * 0.12f, cx + w * 0.3f, headCy + h * 0.30f, paint)
        paint.color = 0xFFFFFFFF.toInt()
        canvas.drawRect(cx - w * 0.26f, headCy + h * 0.18f, cx + w * 0.26f, headCy + h * 0.66f, paint)
    } else {
        canvas.drawCircle(cx, headCy, innerRadius * 0.36f, paint)
    }

    return BitmapDrawable(context.resources, bmp)
}

private fun createUserDotDrawable(context: Context): BitmapDrawable {
    val size = 66
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    val cx = size / 2f
    val cy = size / 2f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Soft outer halo
    paint.color = 0x334285F4
    canvas.drawCircle(cx, cy, 30f, paint)
    // Crisp white ring
    paint.color = 0xFFFFFFFF.toInt()
    canvas.drawCircle(cx, cy, 15f, paint)
    // Iconic Google blue center dot
    paint.color = 0xFF1A73E8.toInt()
    canvas.drawCircle(cx, cy, 10.5f, paint)
    return BitmapDrawable(context.resources, bmp)
}
