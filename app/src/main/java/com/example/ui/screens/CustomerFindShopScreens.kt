package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.LocationSearching
import androidx.compose.material.icons.rounded.Map as MapIcon
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PinDrop
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.OperatingHours
import com.example.domain.ShopAvailabilityState
import com.example.firebase.GeocodedPlace
import com.example.firebase.PlaceGeocoder
import com.example.firebase.PublicShopDirectoryItem
import com.example.firebase.RouteInfo
import com.example.firebase.RouteService
import com.example.firebase.ShopRatingSummary
import com.example.ui.components.CustomerShopCard
import com.example.ui.components.CustomerShopMap
import com.example.ui.components.ShopLogoAvatar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FindShopChooserScreen(
    onBack: () -> Unit,
    onScanQr: () -> Unit,
    onFindNearMe: () -> Unit,
    onFindOnMap: () -> Unit,
    onSearchByName: () -> Unit,
    onFindNearPlace: () -> Unit,
) {
    BackHandler { onBack() }
    val cs = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("find_shop_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = "Find a Shop",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    )
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Choose how you want to find a print shop:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 2.dp),
                )

                // Exact requested order:
                // 1. Scan shop QR code
                // 2. Find shop near me
                // 3. Find shop on the map
                // 4. Search by shop name
                // 5. Find shop near a place (last)
                DiscoveryOptionTile(
                    icon = Icons.Rounded.QrCodeScanner,
                    title = "Scan shop QR code",
                    subtitle = "Point your camera at a shop's counter QR code",
                    testTag = "option_scan_qr",
                    onClick = onScanQr,
                )
                DiscoveryOptionTile(
                    icon = Icons.Rounded.MyLocation,
                    title = "Find shop near me",
                    subtitle = "Use high-accuracy GPS to see closest print shops",
                    testTag = "option_find_near_me",
                    onClick = onFindNearMe,
                )
                DiscoveryOptionTile(
                    icon = Icons.Rounded.MapIcon,
                    title = "Find shop on the map",
                    subtitle = "View Default, Satellite, or Terrain map with routes",
                    testTag = "option_find_on_map",
                    onClick = onFindOnMap,
                )
                DiscoveryOptionTile(
                    icon = Icons.Rounded.Search,
                    title = "Search by shop name",
                    subtitle = "Type a shop name, code, or landmark",
                    testTag = "option_search_by_name",
                    onClick = onSearchByName,
                )
                DiscoveryOptionTile(
                    icon = Icons.Rounded.Place,
                    title = "Find shop near a place",
                    subtitle = "Search a place and preview it directly on the map",
                    testTag = "option_find_near_place",
                    onClick = onFindNearPlace,
                )
            }
        }
    }
}

@Composable
private fun DiscoveryOptionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = cs.onSurfaceVariant)
        }
    }
}

enum class ResultsHeaderMode { NEAR_ME, NEAR_PLACE, SEARCH_NAME }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopResultsScreen(
    mode: ResultsHeaderMode,
    title: String,
    anchorLat: Double,
    anchorLng: Double,
    anchorLabel: String,
    userAccuracyMeters: Float?,
    showInlinePlaceMap: Boolean,
    onToggleInlinePlaceMap: (Boolean) -> Unit,
    onInlineReferencePicked: (Double, Double) -> Unit,
    shops: List<Pair<PublicShopDirectoryItem, Double>>,
    summaries: Map<String, ShopRatingSummary>,
    loadingShops: Boolean,
    shopQuery: String,
    onShopQueryChange: (String) -> Unit,
    placeQuery: String,
    onPlaceQueryChange: (String) -> Unit,
    placeResults: List<GeocodedPlace>,
    searchingPlace: Boolean,
    placeError: String?,
    onRunPlaceSearch: () -> Unit,
    onSelectPlace: (GeocodedPlace) -> Unit,
    onLocatePlaceOnMap: () -> Unit,
    onShowNearMeOnMap: () -> Unit,
    onRefreshGps: () -> Unit,
    onRefreshShops: () -> Unit,
    onOpenShop: (PublicShopDirectoryItem, Double) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val cs = MaterialTheme.colorScheme

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("results_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    if (mode == ResultsHeaderMode.NEAR_ME) {
                        FilledTonalButton(
                            onClick = onShowNearMeOnMap,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = CircleShape,
                            modifier = Modifier
                                .height(48.dp)
                                .padding(vertical = 6.dp)
                                .testTag("results_show_on_map_button"),
                        ) {
                            Icon(Icons.Rounded.MapIcon, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Show on map",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                            )
                        }
                        IconButton(onClick = onRefreshGps, modifier = Modifier.testTag("results_gps_button")) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "Update GPS location")
                        }
                    }
                    IconButton(onClick = onRefreshShops, modifier = Modifier.testTag("results_refresh_button")) {
                        if (loadingShops) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh shops")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (mode) {
                    ResultsHeaderMode.NEAR_ME -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                            Text(
                                text = "Closest to: $anchorLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (userAccuracyMeters != null && userAccuracyMeters < 999f) {
                                Surface(shape = CircleShape, color = cs.secondaryContainer) {
                                    Text(
                                        text = "GPS ±${userAccuracyMeters.toInt().coerceAtLeast(1)} m",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = cs.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }

                    ResultsHeaderMode.SEARCH_NAME -> {
                        OutlinedTextField(
                            value = shopQuery,
                            onValueChange = onShopQueryChange,
                            placeholder = { Text("Type shop name, code, or landmark") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            trailingIcon = {
                                if (shopQuery.isNotEmpty()) {
                                    IconButton(onClick = { onShopQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().testTag("results_shop_search_input"),
                        )
                    }

                    ResultsHeaderMode.NEAR_PLACE -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = placeQuery,
                                onValueChange = onPlaceQueryChange,
                                placeholder = { Text("e.g. CBU, Copperbelt University") },
                                leadingIcon = { Icon(Icons.Rounded.LocationSearching, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onRunPlaceSearch() }),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).testTag("results_place_search_input"),
                            )
                            Button(
                                onClick = onRunPlaceSearch,
                                enabled = !searchingPlace,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(54.dp).testTag("results_place_search_button"),
                            ) {
                                if (searchingPlace) {
                                    CircularProgressIndicator(color = cs.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else {
                                    Text("Find")
                                }
                            }
                        }

                        if (!placeError.isNullOrBlank()) {
                            Text(text = placeError, style = MaterialTheme.typography.bodySmall, color = cs.error)
                        }

                        if (placeResults.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = cs.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column {
                                    placeResults.forEachIndexed { idx, place ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    onSelectPlace(place)
                                                    onToggleInlinePlaceMap(true)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(Icons.Rounded.Place, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(place.shortName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                                Text(place.displayName, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, maxLines = 2)
                                            }
                                        }
                                        if (idx < placeResults.lastIndex) {
                                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                        }
                                    }
                                }
                            }
                        }

                        // Expandable inline map preview right inside "Shops Near a Place"
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleInlinePlaceMap(!showInlinePlaceMap) }
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .testTag("locate_place_on_map_button"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(Icons.Rounded.PinDrop, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Locate place on map",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = cs.onSurface,
                                        )
                                        Text(
                                            text = if (showInlinePlaceMap) "Previewing: $anchorLabel · tap map to move pin" else anchorLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Icon(
                                        imageVector = if (showInlinePlaceMap) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        contentDescription = if (showInlinePlaceMap) "Collapse map preview" else "Expand map preview",
                                        tint = cs.onSurfaceVariant,
                                    )
                                }

                                AnimatedVisibility(
                                    visible = showInlinePlaceMap,
                                    enter = expandVertically() + fadeIn(),
                                    exit = shrinkVertically() + fadeOut(),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        CustomerShopMap(
                                            shops = shops.map { it.first },
                                            selectedShopId = shops.firstOrNull()?.first?.id,
                                            centerLat = anchorLat,
                                            centerLng = anchorLng,
                                            centerLabel = anchorLabel,
                                            pickReferenceMode = true,
                                            compactPreviewMode = true,
                                            onReferencePicked = onInlineReferencePicked,
                                            onSelectShop = { picked ->
                                                val dist = shops.firstOrNull { it.first.id == picked.id }?.second ?: 0.0
                                                onOpenShop(picked, dist)
                                            },
                                            onCenterOnUser = {},
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(210.dp),
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = "Tap preview to move reference pin",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = cs.onSurfaceVariant,
                                            )
                                            TextButton(
                                                onClick = onLocatePlaceOnMap,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier.height(48.dp),
                                            ) {
                                                Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Full map", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (shops.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text("No print shops found", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            Text(
                                text = "Try refreshing or picking a different place.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    shops.forEach { (shop, dist) ->
                        CustomerShopCard(
                            shop = shop,
                            distanceKm = if (mode == ResultsHeaderMode.SEARCH_NAME) null else dist,
                            summary = summaries[shop.id],
                            onClick = { onOpenShop(shop, dist) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShopMapScreen(
    title: String,
    subtitle: String,
    shops: List<Pair<PublicShopDirectoryItem, Double>>,
    selectedShopPair: Pair<PublicShopDirectoryItem, Double>?,
    routeInfo: RouteInfo?,
    summaries: Map<String, ShopRatingSummary>,
    centerLat: Double,
    centerLng: Double,
    centerLabel: String,
    userAccuracyMeters: Float? = null,
    pickReferenceMode: Boolean = false,
    onReferencePicked: ((Double, Double) -> Unit)? = null,
    onSelectShop: (PublicShopDirectoryItem) -> Unit,
    onCenterOnUser: () -> Unit,
    onPrintWithShop: (PublicShopDirectoryItem) -> Unit,
    onOpenShopDetail: (PublicShopDirectoryItem, Double) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    var sheetExpanded by remember(selectedShopPair?.first?.id) { mutableStateOf(false) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("map_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Text(text = title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            CustomerShopMap(
                shops = shops.map { it.first },
                selectedShopId = selectedShopPair?.first?.id,
                centerLat = centerLat,
                centerLng = centerLng,
                centerLabel = centerLabel,
                userAccuracyMeters = userAccuracyMeters,
                routePoints = routeInfo?.points.orEmpty(),
                pickReferenceMode = pickReferenceMode,
                onReferencePicked = onReferencePicked,
                onSelectShop = {
                    onSelectShop(it)
                    sheetExpanded = false
                },
                onCenterOnUser = onCenterOnUser,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .padding(bottom = if (selectedShopPair != null) 148.dp else 8.dp),
            )

            // Google Maps-style interactive bottom place sheet
            if (selectedShopPair != null) {
                val shop = selectedShopPair.first
                val distKm = selectedShopPair.second
                val summary = summaries[shop.id]
                val liveStatus = remember(shop.operatingHoursJson, shop.status) {
                    OperatingHours.fromJson(shop.operatingHoursJson).currentLiveStatus(shop.status)
                }
                val dotColor = when (liveStatus.state) {
                    ShopAvailabilityState.OPEN -> Color(0xFF16A34A)
                    ShopAvailabilityState.ON_LUNCH, ShopAvailabilityState.PAUSED -> Color(0xFFD97706)
                    ShopAvailabilityState.CLOSED -> Color(0xFFDC2626)
                }

                Surface(
                    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                    color = cs.surface,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        // Drag handle pill + tap to expand/collapse place sheet
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sheetExpanded = !sheetExpanded }
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(cs.outlineVariant),
                            )
                        }

                        // Header row (logo, name, live status, bold distance, ETA)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { sheetExpanded = !sheetExpanded },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ShopLogoAvatar(
                                shopName = shop.name,
                                logoBase64 = shop.logoBase64,
                                size = 48.dp,
                                cornerRadius = 14.dp,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = shop.name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(dotColor))
                                    Text(
                                        text = liveStatus.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = dotColor,
                                    )
                                    if (summary != null && summary.starCount > 0) {
                                        Icon(Icons.Rounded.Star, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(13.dp))
                                        Text(
                                            text = "${String.format(Locale.US, "%.1f", summary.averageStars)} (${summary.starCount})",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        )
                                    }
                                }
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Surface(shape = RoundedCornerShape(10.dp), color = cs.primaryContainer) {
                                    Text(
                                        text = PlaceGeocoder.formatDistance(routeInfo?.distanceKm ?: distKm),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                        color = cs.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    )
                                }
                                if (routeInfo != null && routeInfo.distanceKm >= 0.02) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.DirectionsWalk, contentDescription = null, modifier = Modifier.size(12.dp), tint = cs.onSurfaceVariant)
                                        Text(RouteService.formatDuration(routeInfo.walkMinutes), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                        Icon(Icons.Rounded.DirectionsCar, contentDescription = null, modifier = Modifier.size(12.dp), tint = cs.onSurfaceVariant)
                                        Text(RouteService.formatDuration(routeInfo.driveMinutes), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        // Google Maps-style horizontal quick action pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MapActionPill(
                                icon = Icons.Rounded.Directions,
                                label = "Directions",
                                primary = true,
                                onClick = {
                                    val geo = Uri.parse("google.navigation:q=${shop.latitude},${shop.longitude}")
                                    val fallback = Uri.parse("https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route=$centerLat,$centerLng;${shop.latitude},${shop.longitude}")
                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, geo)) }
                                        .onFailure { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, fallback)) } }
                                },
                            )
                            MapActionPill(
                                icon = Icons.Rounded.Print,
                                label = "Print",
                                primary = false,
                                onClick = { onPrintWithShop(shop) },
                            )
                            if (shop.phone.isNotBlank()) {
                                MapActionPill(
                                    icon = Icons.Rounded.Call,
                                    label = "Call",
                                    primary = false,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${shop.phone.trim()}")))
                                        }
                                    },
                                )
                            }
                            MapActionPill(
                                icon = Icons.Rounded.Share,
                                label = "Share",
                                primary = false,
                                onClick = {
                                    val body = "${shop.name} (${shop.location.ifBlank { shop.landmarkDirections }})\nhttps://maps.google.com/?q=${shop.latitude},${shop.longitude}"
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, body)
                                                },
                                                "Share ${shop.name}",
                                            ),
                                        )
                                    }
                                },
                            )
                            MapActionPill(
                                icon = if (sheetExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                label = if (sheetExpanded) "Less" else "Details",
                                primary = false,
                                onClick = { sheetExpanded = !sheetExpanded },
                            )
                        }

                        // Expanded Google Maps-style place details
                        AnimatedVisibility(
                            visible = sheetExpanded,
                            enter = expandVertically() + fadeIn(),
                            exit = shrinkVertically() + fadeOut(),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                                if (shop.description.isNotBlank()) {
                                    Text(shop.description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = shop.location.ifBlank { shop.landmarkDirections }.ifBlank { "Pinned on map" },
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                if (shop.openingHours.isNotBlank()) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = cs.primary, modifier = Modifier.size(16.dp))
                                        Text(shop.openingHours, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Surface(shape = CircleShape, color = cs.surfaceVariant) {
                                        Text(
                                            text = "B&W K${String.format(Locale.US, "%.2f", shop.priceBw)}/pg",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                    Surface(shape = CircleShape, color = cs.surfaceVariant) {
                                        Text(
                                            text = "Color K${String.format(Locale.US, "%.2f", shop.priceColor)}/pg",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                    if (summary != null && summary.likes > 0) {
                                        Surface(shape = CircleShape, color = cs.surfaceVariant) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Icon(Icons.Rounded.ThumbUp, contentDescription = null, modifier = Modifier.size(12.dp))
                                                Text("${summary.likes}", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                                Button(
                                    onClick = { onOpenShopDetail(shop, distKm) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("map_sheet_open_shop_button"),
                                ) {
                                    Text("Open Full Shop Page", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapActionPill(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (primary) cs.primary else cs.primaryContainer.copy(alpha = 0.65f),
        modifier = Modifier.height(48.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (primary) cs.onPrimary else cs.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (primary) cs.onPrimary else cs.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}
