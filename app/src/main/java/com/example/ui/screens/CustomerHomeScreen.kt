package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddBusiness
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.OrderEntity
import com.example.domain.DeliveryMethod
import com.example.domain.FinishingSelection
import com.example.domain.OrderStatus
import com.example.firebase.GeocodedPlace
import com.example.firebase.HighAccuracyLocationHelper
import com.example.firebase.PlaceGeocoder
import com.example.firebase.PublicShopDirectoryItem
import com.example.firebase.RouteInfo
import com.example.firebase.RouteService
import com.example.firebase.ShopRatingSummary
import com.example.server.ServerStatus
import com.example.ui.components.CustomerPrintOrderDialog
import com.example.ui.components.QrScannerDialog
import com.example.viewmodel.ShopOwnerState
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import com.example.data.OrderMessageEntity
import androidx.compose.material.icons.rounded.SupportAgent
import com.example.firebase.AiCopilotManager
import com.example.firebase.AiRoleScope
import com.example.firebase.CustomerAiContext
import com.example.firebase.CustomerPrintAiEngine
import com.example.firebase.PlatformCloudRepository
import com.example.ui.components.CopilotMiniBanner
import com.example.ui.components.CustomerOrderDetailDialog
import com.example.ui.components.FounderFeedbackSheet
import com.example.ui.components.OrderChatDialog
import com.example.ui.components.RoleAiAssistantSheet
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface CustomerRoute {
    data object Dashboard : CustomerRoute
    data object FindChooser : CustomerRoute
    data object NearMe : CustomerRoute
    data object NearPlace : CustomerRoute
    data object SearchName : CustomerRoute
    data object MapBrowse : CustomerRoute
    data object LocatePlaceMap : CustomerRoute
    data class ShopDetail(val shop: PublicShopDirectoryItem, val distanceKm: Double?) : CustomerRoute
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerHomeScreen(
    state: ShopOwnerState,
    onFetchPublicShops: suspend () -> Result<List<PublicShopDirectoryItem>>,
    onFetchShopReviews: suspend (String) -> Result<ShopRatingSummary>,
    onSubmitShopReview: suspend (shopId: String, rating: Int, vote: String, comment: String) -> Result<Unit>,
    onSubmitCustomerOrder: (
        targetShop: PublicShopDirectoryItem,
        customerName: String,
        fileName: String,
        bwPages: Int,
        colorPages: Int,
        copies: Int,
        finishing: FinishingSelection,
        deliveryMethod: DeliveryMethod,
        deliveryAddress: String,
        paymentMethod: String,
        note: String,
        pickedUris: List<Uri>,
        colorMode: String,
        onCreated: (List<OrderEntity>) -> Unit,
    ) -> Unit,
    onFindRemoteOrderByCode: suspend (shopIds: List<String>, pickupCode: String) -> OrderEntity?,
    onFetchCustomerRemoteOrders: suspend (shopIds: List<String>) -> List<OrderEntity> = { emptyList() },
    onObserveOrderMessages: (String) -> Flow<List<OrderMessageEntity>>,
    onListenOrderMessagesSynced: (OrderEntity) -> com.google.firebase.firestore.ListenerRegistration? = { null },
    onSyncLanOrderMessages: suspend (OrderEntity, String) -> Unit = { _, _ -> },
    onSendOrderMessage: (orderId: String, text: String, senderName: String, shopPublicId: String, lanUrl: String) -> Unit = { _, _, _, _, _ -> },
    onCancelOrder: (orderId: String, shopPublicId: String, lanUrl: String, onDone: (Boolean) -> Unit) -> Unit = { _, _, _, _ -> },
    customerAi: CustomerPrintAiEngine? = null,
    platformCloud: PlatformCloudRepository? = null,
    onSwitchToShopOwner: (startBusinessSetup: Boolean) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val user = remember { FirebaseAuth.getInstance().currentUser }
    val firstName = remember(user) {
        user?.displayName?.trim()?.substringBefore(" ")?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "there"
    }

    var savedRouteName by rememberSaveable { mutableStateOf("Dashboard") }
    var savedDetailShopId by rememberSaveable { mutableStateOf<String?>(null) }
    var savedDetailDistance by rememberSaveable { mutableDoubleStateOf(-1.0) }
    var backStack by remember { mutableStateOf<List<CustomerRoute>>(listOf(CustomerRoute.Dashboard)) }
    val currentRoute = backStack.last()
    val syncRouteState: (CustomerRoute) -> Unit = { r ->
        when (r) {
            CustomerRoute.Dashboard -> { savedRouteName = "Dashboard"; savedDetailShopId = null }
            CustomerRoute.FindChooser -> { savedRouteName = "FindChooser"; savedDetailShopId = null }
            CustomerRoute.NearMe -> { savedRouteName = "NearMe"; savedDetailShopId = null }
            CustomerRoute.NearPlace -> { savedRouteName = "NearPlace"; savedDetailShopId = null }
            CustomerRoute.SearchName -> { savedRouteName = "SearchName"; savedDetailShopId = null }
            CustomerRoute.MapBrowse -> { savedRouteName = "MapBrowse"; savedDetailShopId = null }
            CustomerRoute.LocatePlaceMap -> { savedRouteName = "LocatePlaceMap"; savedDetailShopId = null }
            is CustomerRoute.ShopDetail -> {
                savedRouteName = "ShopDetail"
                savedDetailShopId = r.shop.id
                savedDetailDistance = r.distanceKm ?: -1.0
            }
        }
    }
    val pushRoute: (CustomerRoute) -> Unit = { route ->
        backStack = backStack + route
        syncRouteState(route)
    }
    val popRoute: () -> Unit = {
        if (backStack.size > 1) {
            backStack = backStack.dropLast(1)
            syncRouteState(backStack.last())
        }
    }

    var cloudShops by remember { mutableStateOf<List<PublicShopDirectoryItem>>(emptyList()) }
    var loadingShops by remember { mutableStateOf(false) }
    var showCustomerAi by remember { mutableStateOf(false) }
    var showFeedbackSheet by remember { mutableStateOf(false) }
    var showFilesDialog by remember { mutableStateOf(false) }
    var reviewSummaries by remember { mutableStateOf<Map<String, ShopRatingSummary>>(emptyMap()) }

    var anchorLat by rememberSaveable { mutableDoubleStateOf(state.shop?.latitude ?: -12.8024) }
    var anchorLng by rememberSaveable { mutableDoubleStateOf(state.shop?.longitude ?: 28.2132) }
    var anchorLabel by rememberSaveable { mutableStateOf("Default Area (Kitwe)") }
    var userAccuracyMeters by remember { mutableStateOf<Float?>(null) }
    var showInlinePlaceMap by rememberSaveable { mutableStateOf(false) }

    var shopQuery by rememberSaveable { mutableStateOf("") }
    var placeQuery by rememberSaveable { mutableStateOf("") }
    var placeResults by remember { mutableStateOf<List<GeocodedPlace>>(emptyList()) }
    var searchingPlace by remember { mutableStateOf(false) }
    var placeError by remember { mutableStateOf<String?>(null) }
    var mapSelectedShopId by rememberSaveable { mutableStateOf<String?>(null) }

    var showQrScanner by remember { mutableStateOf(false) }
    var showTrackDialog by remember { mutableStateOf(false) }
    var trackInput by rememberSaveable { mutableStateOf("") }
    var trackSearched by rememberSaveable { mutableStateOf<String?>(null) }
    var trackRemoteResult by remember { mutableStateOf<OrderEntity?>(null) }
    var trackSearchingRemote by remember { mutableStateOf(false) }

    var checkingPrintConnection by remember { mutableStateOf(false) }
    var printOrderShop by remember { mutableStateOf<PublicShopDirectoryItem?>(null) }
    var submittingOrder by remember { mutableStateOf(false) }
    var activeRouteInfo by remember { mutableStateOf<RouteInfo?>(null) }
    var detailOrder by remember { mutableStateOf<OrderEntity?>(null) }
    var chatOrder by remember { mutableStateOf<OrderEntity?>(null) }
    var detailLanReachable by remember { mutableStateOf(false) }

    val notify: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val refreshShops: () -> Unit = {
        scope.launch {
            loadingShops = true
            onFetchPublicShops().onSuccess { list ->
                cloudShops = list
                // Load live review summaries for real listed shops
                val nextSummaries = reviewSummaries.toMutableMap()
                list.take(25).forEach { shop ->
                    onFetchShopReviews(shop.id).onSuccess { nextSummaries[shop.id] = it }
                }
                reviewSummaries = nextSummaries
                // Sync the signed-in customer's remote orders across devices
                if (list.isNotEmpty()) {
                    launch { onFetchCustomerRemoteOrders(list.map { it.id }) }
                }
            }.onFailure { err ->
                notify(err.localizedMessage ?: "Could not load print shops.")
            }
            loadingShops = false
        }
    }

    LaunchedEffect(Unit) {
        refreshShops()
        // Restore route across theme/config changes
        if (backStack.size == 1 && savedRouteName != "Dashboard") {
            val restored: CustomerRoute? = when (savedRouteName) {
                "FindChooser" -> CustomerRoute.FindChooser
                "NearMe" -> CustomerRoute.NearMe
                "NearPlace" -> CustomerRoute.NearPlace
                "SearchName" -> CustomerRoute.SearchName
                "MapBrowse" -> CustomerRoute.MapBrowse
                "LocatePlaceMap" -> CustomerRoute.LocatePlaceMap
                else -> null
            }
            if (restored != null) backStack = listOf(CustomerRoute.Dashboard, restored)
        }
    }

    val allShops = remember(cloudShops) {
        cloudShops
            .filter { it.name.isNotBlank() && it.isVisibleToCustomers() }
            .distinctBy { it.shopCode.ifBlank { it.id } }
    }

    LaunchedEffect(allShops, savedRouteName, savedDetailShopId) {
        if (savedRouteName == "ShopDetail" && !savedDetailShopId.isNullOrBlank() && currentRoute !is CustomerRoute.ShopDetail) {
            val found = allShops.firstOrNull { it.id == savedDetailShopId }
            if (found != null) {
                backStack = listOf(
                    CustomerRoute.Dashboard,
                    CustomerRoute.ShopDetail(found, savedDetailDistance.takeIf { it >= 0.0 }),
                )
            }
        }
    }

    val distanceSortedShops = remember(allShops, anchorLat, anchorLng) {
        allShops
            .map { shop -> shop to PlaceGeocoder.haversineKm(anchorLat, anchorLng, shop.latitude, shop.longitude) }
            .sortedBy { it.second }
    }

    val nameFilteredShops = remember(distanceSortedShops, shopQuery) {
        val q = shopQuery.trim().lowercase()
        if (q.isEmpty()) distanceSortedShops
        else distanceSortedShops.filter { (s, _) ->
            s.name.lowercase().contains(q) ||
                s.shopCode.lowercase().contains(q) ||
                s.location.lowercase().contains(q) ||
                s.landmarkDirections.lowercase().contains(q)
        }
    }

    val applyGps: (Boolean) -> Unit = { navigateOnSuccess ->
        val cached = HighAccuracyLocationHelper.getBestLastKnown(context)
        if (cached != null) {
            anchorLat = cached.latitude
            anchorLng = cached.longitude
            userAccuracyMeters = cached.accuracyMeters
            anchorLabel = "Your GPS Location"
        }
        if (navigateOnSuccess) pushRoute(CustomerRoute.NearMe)
        scope.launch {
            val fresh = HighAccuracyLocationHelper.fetchFreshBestLocation(context)
            if (fresh != null) {
                anchorLat = fresh.latitude
                anchorLng = fresh.longitude
                userAccuracyMeters = fresh.accuracyMeters
                anchorLabel = "Your GPS Location"
                if (navigateOnSuccess || fresh.accuracyMeters <= 25f) {
                    notify("Location locked (${fresh.formatAccuracy()})")
                }
            } else if (cached == null) {
                notify("No GPS fix yet. Turn on location services or search a place.")
            }
        }
    }

    var pendingOpenNearMe by remember { mutableStateOf(false) }
    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            applyGps(pendingOpenNearMe)
        } else {
            notify("Location permission denied — you can still search a place by name.")
            if (pendingOpenNearMe) pushRoute(CustomerRoute.NearMe)
        }
        pendingOpenNearMe = false
    }

    val requestGpsAndMaybeNavigate: (Boolean) -> Unit = { navigate ->
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (hasFine || hasCoarse) {
            applyGps(navigate)
        } else {
            pendingOpenNearMe = navigate
            locationLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
            )
        }
    }

    val runPlaceSearch: () -> Unit = {
        val q = placeQuery.trim()
        if (q.length < 2) {
            placeError = "Type at least 2 letters of a real place."
        } else {
            scope.launch {
                searchingPlace = true
                placeError = null
                PlaceGeocoder.searchPlaces(q).onSuccess { hits ->
                    placeResults = hits
                    if (hits.isEmpty()) placeError = "No real place found for \"$q\"."
                }.onFailure {
                    placeError = "Could not reach map search. Check your connection."
                }
                searchingPlace = false
            }
        }
    }

    val routeTargetShop: PublicShopDirectoryItem? = when (val r = currentRoute) {
        is CustomerRoute.ShopDetail -> r.shop
        CustomerRoute.MapBrowse, CustomerRoute.LocatePlaceMap ->
            distanceSortedShops.firstOrNull { it.first.id == mapSelectedShopId }?.first
                ?: distanceSortedShops.firstOrNull()?.first
        else -> null
    }

    LaunchedEffect(anchorLat, anchorLng, routeTargetShop?.id, routeTargetShop?.latitude, routeTargetShop?.longitude) {
        val target = routeTargetShop
        if (target == null) {
            activeRouteInfo = null
        } else {
            activeRouteInfo = RouteService.fetchRoute(anchorLat, anchorLng, target.latitude, target.longitude)
        }
    }

    val isLanLive = state.server.status == ServerStatus.ONLINE

    // Continuously check LAN availability while viewing a shop so customers seamlessly
    // switch to zero-data Shop Wi-Fi as soon as they step inside the shop.
    val activeDetailShop = (currentRoute as? CustomerRoute.ShopDetail)?.shop
    LaunchedEffect(activeDetailShop?.id, activeDetailShop?.lanServerUrl, isLanLive, state.serverUrl) {
        if (activeDetailShop == null) {
            detailLanReachable = false
            return@LaunchedEffect
        }
        while (true) {
            val localCode = state.shop?.shopCode
            val candidateLanUrl = if (
                isLanLive && !localCode.isNullOrBlank() && activeDetailShop.shopCode.equals(localCode, ignoreCase = true)
            ) {
                state.serverUrl
            } else {
                activeDetailShop.lanServerUrl
            }
            detailLanReachable = candidateLanUrl.isNotBlank() && RouteService.isLanServerReachable(candidateLanUrl)
            delay(12_000L)
        }
    }

    val handlePrintWithShop: (PublicShopDirectoryItem) -> Unit = { shop ->
        if (!checkingPrintConnection) {
            scope.launch {
                checkingPrintConnection = true
                val localCode = state.shop?.shopCode
                val candidateLanUrl = if (
                    isLanLive && !localCode.isNullOrBlank() && shop.shopCode.equals(localCode, ignoreCase = true)
                ) {
                    state.serverUrl
                } else {
                    shop.lanServerUrl
                }
                val reachable = candidateLanUrl.isNotBlank() && RouteService.isLanServerReachable(candidateLanUrl)
                checkingPrintConnection = false
                if (reachable) {
                    openCustomerBrowser(context, candidateLanUrl, notify)
                    notify("Connected over shop Wi-Fi (no mobile data used)")
                } else {
                    printOrderShop = shop
                }
            }
        }
    }

    val handleQrDecoded: (String) -> Unit = { raw ->
        showQrScanner = false
        val cleaned = raw.trim()
        val extractedCode = runCatching {
            val parsed = Uri.parse(cleaned)
            parsed.getQueryParameter("shop")
                ?: parsed.getQueryParameter("code")
                ?: parsed.lastPathSegment?.takeIf {
                    cleaned.contains("/shop/", ignoreCase = true) || cleaned.startsWith("printeasy://", ignoreCase = true)
                }
        }.getOrNull()?.trim().orEmpty()

        val shopMatch = allShops.firstOrNull { shop ->
            val sc = shop.shopCode
            sc.isNotBlank() && (
                sc.equals(cleaned, ignoreCase = true) ||
                    (extractedCode.isNotBlank() && sc.equals(extractedCode, ignoreCase = true)) ||
                    cleaned.contains(sc, ignoreCase = true)
                )
        }

        when {
            shopMatch != null -> {
                val dist = PlaceGeocoder.haversineKm(anchorLat, anchorLng, shopMatch.latitude, shopMatch.longitude)
                pushRoute(CustomerRoute.ShopDetail(shopMatch, dist))
                notify("Opened ${shopMatch.name}")
            }
            cleaned.startsWith("http://", ignoreCase = true) || cleaned.startsWith("https://", ignoreCase = true) -> {
                openCustomerBrowser(context, cleaned, notify)
            }
            else -> {
                shopQuery = extractedCode.ifBlank { cleaned }
                pushRoute(CustomerRoute.SearchName)
                notify("Searching for scanned code: $shopQuery")
            }
        }
    }

    if (showQrScanner) {
        QrScannerDialog(
            onQrDecoded = handleQrDecoded,
            onDismiss = { showQrScanner = false },
        )
    }

    printOrderShop?.let { targetShop ->
        CustomerPrintOrderDialog(
            shop = targetShop,
            defaultCustomerName = user?.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: firstName,
            submitting = submittingOrder,
            onDismiss = { if (!submittingOrder) printOrderShop = null },
            onSubmit = { customerName, fileName, bwPages, colorPages, copies, finishing, deliveryMethod, deliveryAddress, paymentMethod, note, pickedUris, colorMode ->
                submittingOrder = true
                onSubmitCustomerOrder(
                    targetShop,
                    customerName,
                    fileName,
                    bwPages,
                    colorPages,
                    copies,
                    finishing,
                    deliveryMethod,
                    deliveryAddress,
                    paymentMethod,
                    note,
                    pickedUris,
                    colorMode,
                ) { createdList ->
                    submittingOrder = false
                    printOrderShop = null
                    if (createdList.size == 1) {
                        notify("Order sent! Pickup code: #${createdList.first().pickupCode}")
                    } else if (createdList.isNotEmpty()) {
                        val codes = createdList.joinToString(", ") { "#${it.pickupCode}" }
                        notify("Sent ${createdList.size} documents! Codes: $codes")
                    }
                }
            },
        )
    }

    if (showTrackDialog) {
        val localMatched = remember(trackSearched, state.orders) {
            val code = trackSearched?.trim().orEmpty()
            if (code.isEmpty()) null else state.orders.firstOrNull { it.pickupCode.equals(code, ignoreCase = true) }
        }
        val matched = localMatched ?: trackRemoteResult
        AlertDialog(
            onDismissRequest = {
                showTrackDialog = false
                trackSearched = null
                trackRemoteResult = null
            },
            title = { Text("Track Order") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = trackInput,
                        onValueChange = { trackInput = it.take(8) },
                        label = { Text("4-digit pickup code") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth().testTag("track_code_dialog_input"),
                    )
                    if (trackSearchingRemote) {
                        Text(
                            text = "Checking online orders…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (!trackSearched.isNullOrBlank()) {
                        if (matched != null) {
                            val st = OrderStatus.fromKey(matched.status)
                            Text(
                                text = "${matched.fileName}\nShop: ${matched.shopName}\nStatus: ${st.label}\nTotal: K${String.format(Locale.US, "%.2f", matched.total)}" +
                                    if (matched.folderTag.isNotBlank()) "\nShelf: ${matched.folderTag}" else "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            TextButton(
                                onClick = {
                                    showTrackDialog = false
                                    trackSearched = null
                                    trackRemoteResult = null
                                    detailOrder = matched
                                },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Text("Open Order & Chat")
                            }
                        } else {
                            Text(
                                text = "No order with code \"$trackSearched\" found locally or under your online orders.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !trackSearchingRemote,
                    onClick = {
                        val code = trackInput.trim()
                        trackSearched = code
                        trackRemoteResult = null
                        val hasLocal = code.isNotEmpty() && state.orders.any { it.pickupCode.equals(code, ignoreCase = true) }
                        if (code.isNotEmpty() && !hasLocal) {
                            scope.launch {
                                trackSearchingRemote = true
                                trackRemoteResult = onFindRemoteOrderByCode(allShops.map { it.id }, code)
                                trackSearchingRemote = false
                            }
                        }
                    },
                ) {
                    Text("Check")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showTrackDialog = false
                        trackSearched = null
                        trackRemoteResult = null
                    },
                ) {
                    Text("Close")
                }
            },
        )
    }

    detailOrder?.let { target ->
        val freshOrder = state.orders.firstOrNull { it.id == target.id } ?: target
        val msgCount = state.messageCounts[freshOrder.id] ?: 0
        val matchedShop = allShops.firstOrNull {
            it.id == freshOrder.shopId || it.name.equals(freshOrder.shopName, ignoreCase = true)
        }
        val lanCandidate = if (
            isLanLive && matchedShop != null && matchedShop.shopCode.equals(state.shop?.shopCode, ignoreCase = true)
        ) state.serverUrl else matchedShop?.lanServerUrl.orEmpty()

        CustomerOrderDetailDialog(
            order = freshOrder,
            messageCount = msgCount,
            onDismiss = { detailOrder = null },
            onOpenChat = {
                detailOrder = null
                chatOrder = freshOrder
            },
            onOpenShop = {
                detailOrder = null
                if (matchedShop != null) {
                    val dist = PlaceGeocoder.haversineKm(anchorLat, anchorLng, matchedShop.latitude, matchedShop.longitude)
                    pushRoute(CustomerRoute.ShopDetail(matchedShop, dist))
                } else {
                    pushRoute(CustomerRoute.FindChooser)
                }
            },
            onCancelOrder = {
                val targetShopId = matchedShop?.id ?: freshOrder.shopId
                onCancelOrder(freshOrder.id, targetShopId, lanCandidate) { ok ->
                    detailOrder = null
                    notify(if (ok) "Order #${freshOrder.pickupCode} cancelled." else "Could not cancel order (shop may already be printing).")
                }
            },
            onRaiseDispute = if (platformCloud != null) {
                { reason ->
                    scope.launch {
                        platformCloud.createDispute(
                            orderId = freshOrder.id,
                            shopId = matchedShop?.id ?: freshOrder.shopId,
                            shopName = freshOrder.shopName.ifBlank { matchedShop?.name.orEmpty() },
                            pickupCode = freshOrder.pickupCode,
                            raisedByRole = "customer",
                            reason = reason,
                            orderTotal = freshOrder.total,
                        ).onSuccess {
                            notify("Dispute submitted to Founder for review.")
                            detailOrder = null
                        }.onFailure {
                            notify("Could not submit dispute: ${it.message}")
                        }
                    }
                }
            } else null,
        )
    }

    chatOrder?.let { target ->
        val messages by onObserveOrderMessages(target.id).collectAsState(initial = emptyList())
        val matchedShop = allShops.firstOrNull {
            it.id == target.shopId || it.name.equals(target.shopName, ignoreCase = true)
        }
        val lanCandidate = if (
            isLanLive && matchedShop != null && matchedShop.shopCode.equals(state.shop?.shopCode, ignoreCase = true)
        ) state.serverUrl else matchedShop?.lanServerUrl.orEmpty()
        var chatLanActive by remember(target.id, lanCandidate) { mutableStateOf(false) }

        DisposableEffect(target.id) {
            val reg = onListenOrderMessagesSynced(target)
            onDispose { reg?.remove() }
        }
        LaunchedEffect(target.id, lanCandidate) {
            if (lanCandidate.isNotBlank() && target.source == "lan") {
                while (true) {
                    val reachable = RouteService.isLanServerReachable(lanCandidate)
                    chatLanActive = reachable
                    if (reachable) onSyncLanOrderMessages(target, lanCandidate)
                    delay(3_000L)
                }
            }
        }
        val customerDisplayName = user?.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: firstName
        OrderChatDialog(
            order = target,
            messages = messages,
            senderRole = "customer",
            senderName = customerDisplayName,
            connectionLabel = if (chatLanActive) "Shop Wi-Fi" else if (target.source in listOf("online", "web")) "Live Online" else "",
            onDismiss = { chatOrder = null },
            onSendMessage = { text ->
                onSendOrderMessage(
                    target.id,
                    text,
                    customerDisplayName,
                    matchedShop?.id ?: target.shopId,
                    if (chatLanActive) lanCandidate else "",
                )
            },
        )
    }

    if (showCustomerAi && customerAi != null) {
        val selectedShop = (currentRoute as? CustomerRoute.ShopDetail)?.shop?.name.orEmpty()
        RoleAiAssistantSheet(
            role = AiRoleScope.CUSTOMER,
            onAsk = { q ->
                customerAi.ask(
                    CustomerAiContext(
                        publicShops = cloudShops,
                        myOrders = state.orders,
                        selectedShopName = selectedShop,
                    ),
                    q,
                )
            },
            onDismiss = { showCustomerAi = false },
        )
    }

    if (showFeedbackSheet && platformCloud != null) {
        FounderFeedbackSheet(
            senderRole = "customer",
            config = state.cloudConfig,
            platformCloud = platformCloud,
            onDismiss = { showFeedbackSheet = false },
            onToast = notify,
        )
    }

    if (showFilesDialog) {
        Dialog(
            onDismissRequest = { showFilesDialog = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("My Documents", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Preview, print, share, or track files", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showFilesDialog = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close files")
                        }
                    }
                    HorizontalDivider()
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        FileManagerScreen(
                            orders = state.orders,
                            bwRate = 1.5,
                            colorRate = 5.0,
                            allowDesktopSync = false,
                            onSendToCopilot = if (customerAi != null) ({
                                showFilesDialog = false
                                showCustomerAi = true
                            }) else null,
                            onMessage = notify,
                        )
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentRoute,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
            label = "customerRoute",
        ) { route ->
            when (route) {
                CustomerRoute.Dashboard -> CustomerDashboardScreen(
                    firstName = firstName,
                    orders = state.orders,
                    onFindShop = { pushRoute(CustomerRoute.FindChooser) },
                    onScanQr = { showQrScanner = true },
                    onTrackOrder = { showTrackDialog = true },
                    onOpenOrderShop = { order -> detailOrder = order },
                    onOpenBusinessAccount = { onSwitchToShopOwner(true) },
                    onOpenFiles = { showFilesDialog = true },
                    onOpenAiHelper = if (customerAi != null) ({ showCustomerAi = true }) else null,
                    onOpenFeedback = if (platformCloud != null) ({ showFeedbackSheet = true }) else null,
                    onSignOut = onSignOut,
                )

                CustomerRoute.FindChooser -> FindShopChooserScreen(
                    onBack = popRoute,
                    onScanQr = { showQrScanner = true },
                    onFindNearMe = { requestGpsAndMaybeNavigate(true) },
                    onFindOnMap = { pushRoute(CustomerRoute.MapBrowse) },
                    onSearchByName = { pushRoute(CustomerRoute.SearchName) },
                    onFindNearPlace = { pushRoute(CustomerRoute.NearPlace) },
                )

                CustomerRoute.NearMe -> ShopResultsScreen(
                    mode = ResultsHeaderMode.NEAR_ME,
                    title = "Shops Near Me",
                    anchorLat = anchorLat,
                    anchorLng = anchorLng,
                    anchorLabel = anchorLabel,
                    userAccuracyMeters = userAccuracyMeters,
                    showInlinePlaceMap = false,
                    onToggleInlinePlaceMap = {},
                    onInlineReferencePicked = { _, _ -> },
                    shops = distanceSortedShops,
                    summaries = reviewSummaries,
                    loadingShops = loadingShops,
                    shopQuery = shopQuery,
                    onShopQueryChange = { shopQuery = it },
                    placeQuery = placeQuery,
                    onPlaceQueryChange = { placeQuery = it },
                    placeResults = placeResults,
                    searchingPlace = searchingPlace,
                    placeError = placeError,
                    onRunPlaceSearch = runPlaceSearch,
                    onSelectPlace = {},
                    onLocatePlaceOnMap = { pushRoute(CustomerRoute.LocatePlaceMap) },
                    onShowNearMeOnMap = {
                        requestGpsAndMaybeNavigate(false)
                        pushRoute(CustomerRoute.MapBrowse)
                    },
                    onRefreshGps = { requestGpsAndMaybeNavigate(false) },
                    onRefreshShops = refreshShops,
                    onOpenShop = { shop, dist -> pushRoute(CustomerRoute.ShopDetail(shop, dist)) },
                    onBack = popRoute,
                )

                CustomerRoute.NearPlace -> ShopResultsScreen(
                    mode = ResultsHeaderMode.NEAR_PLACE,
                    title = "Shops Near a Place",
                    anchorLat = anchorLat,
                    anchorLng = anchorLng,
                    anchorLabel = anchorLabel,
                    userAccuracyMeters = userAccuracyMeters,
                    showInlinePlaceMap = showInlinePlaceMap,
                    onToggleInlinePlaceMap = { showInlinePlaceMap = it },
                    onInlineReferencePicked = { lat, lng ->
                        anchorLat = lat
                        anchorLng = lng
                        userAccuracyMeters = null
                        anchorLabel = "Pinned spot (${String.format(Locale.US, "%.5f, %.5f", lat, lng)})"
                        notify("Reference place pinned — shops updated")
                    },
                    shops = distanceSortedShops,
                    summaries = reviewSummaries,
                    loadingShops = loadingShops,
                    shopQuery = shopQuery,
                    onShopQueryChange = { shopQuery = it },
                    placeQuery = placeQuery,
                    onPlaceQueryChange = { placeQuery = it; placeError = null },
                    placeResults = placeResults,
                    searchingPlace = searchingPlace,
                    placeError = placeError,
                    onRunPlaceSearch = runPlaceSearch,
                    onSelectPlace = { place ->
                        anchorLat = place.lat
                        anchorLng = place.lng
                        userAccuracyMeters = null
                        anchorLabel = place.shortName
                        placeQuery = place.shortName
                        placeResults = emptyList()
                        showInlinePlaceMap = true
                        notify("Previewing ${place.shortName} on map")
                    },
                    onLocatePlaceOnMap = { pushRoute(CustomerRoute.LocatePlaceMap) },
                    onShowNearMeOnMap = { pushRoute(CustomerRoute.MapBrowse) },
                    onRefreshGps = { requestGpsAndMaybeNavigate(false) },
                    onRefreshShops = refreshShops,
                    onOpenShop = { shop, dist -> pushRoute(CustomerRoute.ShopDetail(shop, dist)) },
                    onBack = popRoute,
                )

                CustomerRoute.SearchName -> ShopResultsScreen(
                    mode = ResultsHeaderMode.SEARCH_NAME,
                    title = "Search by Shop Name",
                    anchorLat = anchorLat,
                    anchorLng = anchorLng,
                    anchorLabel = anchorLabel,
                    userAccuracyMeters = userAccuracyMeters,
                    showInlinePlaceMap = false,
                    onToggleInlinePlaceMap = {},
                    onInlineReferencePicked = { _, _ -> },
                    shops = nameFilteredShops,
                    summaries = reviewSummaries,
                    loadingShops = loadingShops,
                    shopQuery = shopQuery,
                    onShopQueryChange = { shopQuery = it },
                    placeQuery = placeQuery,
                    onPlaceQueryChange = { placeQuery = it },
                    placeResults = emptyList(),
                    searchingPlace = false,
                    placeError = null,
                    onRunPlaceSearch = {},
                    onSelectPlace = {},
                    onLocatePlaceOnMap = { pushRoute(CustomerRoute.LocatePlaceMap) },
                    onShowNearMeOnMap = { pushRoute(CustomerRoute.MapBrowse) },
                    onRefreshGps = {},
                    onRefreshShops = refreshShops,
                    onOpenShop = { shop, dist -> pushRoute(CustomerRoute.ShopDetail(shop, dist)) },
                    onBack = popRoute,
                )

                CustomerRoute.MapBrowse -> {
                    val selected = distanceSortedShops.firstOrNull { it.first.id == mapSelectedShopId }
                        ?: distanceSortedShops.firstOrNull()
                    ShopMapScreen(
                        title = "Find Shop on the Map",
                        subtitle = anchorLabel,
                        shops = distanceSortedShops,
                        selectedShopPair = selected,
                        routeInfo = activeRouteInfo,
                        summaries = reviewSummaries,
                        centerLat = anchorLat,
                        centerLng = anchorLng,
                        centerLabel = anchorLabel,
                        userAccuracyMeters = userAccuracyMeters,
                        onSelectShop = { mapSelectedShopId = it.id },
                        onCenterOnUser = { requestGpsAndMaybeNavigate(false) },
                        onPrintWithShop = handlePrintWithShop,
                        onOpenShopDetail = { shop, dist -> pushRoute(CustomerRoute.ShopDetail(shop, dist)) },
                        onBack = popRoute,
                    )
                }

                CustomerRoute.LocatePlaceMap -> {
                    val selected = distanceSortedShops.firstOrNull { it.first.id == mapSelectedShopId }
                        ?: distanceSortedShops.firstOrNull()
                    ShopMapScreen(
                        title = "Locate place on map",
                        subtitle = "Tap anywhere to set reference place",
                        shops = distanceSortedShops,
                        selectedShopPair = selected,
                        routeInfo = activeRouteInfo,
                        summaries = reviewSummaries,
                        centerLat = anchorLat,
                        centerLng = anchorLng,
                        centerLabel = anchorLabel,
                        userAccuracyMeters = null,
                        pickReferenceMode = true,
                        onReferencePicked = { lat, lng ->
                            anchorLat = lat
                            anchorLng = lng
                            userAccuracyMeters = null
                            anchorLabel = "Pinned spot (${String.format(Locale.US, "%.5f, %.5f", lat, lng)})"
                            notify("Reference place updated — showing nearest shops")
                        },
                        onSelectShop = { mapSelectedShopId = it.id },
                        onCenterOnUser = { requestGpsAndMaybeNavigate(false) },
                        onPrintWithShop = handlePrintWithShop,
                        onOpenShopDetail = { shop, dist -> pushRoute(CustomerRoute.ShopDetail(shop, dist)) },
                        onBack = popRoute,
                    )
                }

                is CustomerRoute.ShopDetail -> {
                    val hasOrderedFromShop = state.orders.any { order ->
                        order.shopId == route.shop.id ||
                            (order.shopName.isNotBlank() && order.shopName.equals(route.shop.name, ignoreCase = true))
                    }
                    CustomerShopDetailScreen(
                        shop = route.shop,
                        distanceKm = route.distanceKm,
                        routeInfo = activeRouteInfo,
                        hasOrderedFromShop = hasOrderedFromShop,
                        checkingPrintConnection = checkingPrintConnection,
                        lanReachable = detailLanReachable,
                        onBack = popRoute,
                        onPrintWithShop = handlePrintWithShop,
                        onFetchReviews = onFetchShopReviews,
                        onSubmitReview = onSubmitShopReview,
                        onSummaryUpdated = { fresh ->
                            reviewSummaries = reviewSummaries + (route.shop.id to fresh)
                        },
                        onMessage = notify,
                    )
                }
            }
        }

        // Minimized PrintEasy Copilot banner (stays live while browsing shops/orders)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 56.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            CopilotMiniBanner(
                role = AiRoleScope.CUSTOMER,
                darkTheme = false,
                onExpand = {
                    AiCopilotManager.open(context, AiRoleScope.CUSTOMER)
                    showCustomerAi = true
                },
                onDismissBanner = { AiCopilotManager.close(context, AiRoleScope.CUSTOMER) },
            )
        }

        // Shared snackbar overlay across all customer screens
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 16.dp),
            contentAlignment = Alignment.BottomCenter,
        ) {
            SnackbarHost(snackbarHostState)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomerDashboardScreen(
    firstName: String,
    orders: List<OrderEntity>,
    onFindShop: () -> Unit,
    onScanQr: () -> Unit,
    onTrackOrder: () -> Unit,
    onOpenOrderShop: (OrderEntity) -> Unit,
    onOpenBusinessAccount: () -> Unit,
    onOpenFiles: () -> Unit = {},
    onOpenAiHelper: (() -> Unit)? = null,
    onOpenFeedback: (() -> Unit)? = null,
    onSignOut: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val fmt = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.US) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.primary),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, tint = cs.onPrimary, modifier = Modifier.size(18.dp))
                        }
                        Column {
                            Text(
                                text = "Print Easy",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "Hi, $firstName",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenFiles,
                        modifier = Modifier.testTag("customer_files_button"),
                    ) {
                        Icon(Icons.Rounded.Folder, contentDescription = "My Files")
                    }
                    if (onOpenFeedback != null) {
                        IconButton(
                            onClick = onOpenFeedback,
                            modifier = Modifier.testTag("customer_feedback_button"),
                        ) {
                            Icon(Icons.Rounded.SupportAgent, contentDescription = "Message Founder Support")
                        }
                    }
                    if (onOpenAiHelper != null) {
                        IconButton(
                            onClick = onOpenAiHelper,
                            modifier = Modifier.testTag("customer_ai_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "PrintEasy Copilot", tint = cs.primary)
                        }
                    }
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("customer_sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out")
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
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Main action card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Where are we printing today?",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = cs.onPrimaryContainer,
                        )
                        Button(
                            onClick = onFindShop,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("dashboard_find_shop_button"),
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Find a Shop", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onScanQr,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_scan_qr_button"),
                            ) {
                                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Scan QR")
                            }
                            FilledTonalButton(
                                onClick = onTrackOrder,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("dashboard_track_code_button"),
                            ) {
                                Icon(Icons.Rounded.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Track Order")
                            }
                        }
                    }
                }

                // Print History section
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = cs.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = "Print History",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }

                if (orders.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cs.surface,
                        tonalElevation = 1.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(28.dp))
                            Text(
                                text = "No prints yet",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = "Your past print jobs will appear here after you print with a shop.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    orders.sortedByDescending { it.createdAtMillis }.forEach { order ->
                        val status = OrderStatus.fromKey(order.status)
                        Surface(
                            onClick = { onOpenOrderShop(order) },
                            shape = RoundedCornerShape(16.dp),
                            color = cs.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(cs.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.Print, contentDescription = null, tint = cs.onSecondaryContainer, modifier = Modifier.size(20.dp))
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = order.fileName,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val sourceBadge = when (order.source) {
                                        "lan" -> "Wi-Fi"
                                        "online", "web" -> "Online"
                                        else -> "Counter"
                                    }
                                    Text(
                                        text = "${order.shopName.ifBlank { "Print Shop" }} · $sourceBadge · ${fmt.format(Date(order.createdAtMillis))}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "K${String.format(Locale.US, "%.2f", order.total)}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Surface(shape = CircleShape, color = cs.primaryContainer) {
                                        Text(
                                            text = status.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = cs.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Subtle compact business account option
                Box(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TextButton(
                        onClick = onOpenBusinessAccount,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("create_business_account_button"),
                    ) {
                        Icon(Icons.Rounded.AddBusiness, contentDescription = null, modifier = Modifier.size(18.dp), tint = cs.onSurfaceVariant)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Create a business account",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun getBestDeviceLocation(context: Context): Pair<Double, Double>? {
    val lm = context.getSystemService(LocationManager::class.java) ?: return null
    val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
    val best = providers
        .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
        .maxByOrNull { it.time }
    return best?.let { it.latitude to it.longitude }
}

private fun openCustomerBrowser(context: Context, raw: String, onMessage: (String) -> Unit) {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) {
        onMessage("This shop does not have a print link ready yet.")
        return
    }
    val normalized = if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "http://$trimmed"
    }
    val uri = runCatching { Uri.parse(normalized) }.getOrNull()
    if (uri == null || uri.host.isNullOrBlank()) {
        onMessage("Invalid shop link.")
        return
    }
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    }.onFailure {
        onMessage("No browser found to open this shop link.")
    }
}
