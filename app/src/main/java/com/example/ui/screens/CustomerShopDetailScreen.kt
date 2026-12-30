package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbDownOffAlt
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material.icons.rounded.ThumbUpOffAlt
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.CapabilityCatalog
import com.example.domain.OperatingHours
import com.example.domain.ShopAvailabilityState
import com.example.firebase.PlaceGeocoder
import com.example.firebase.PublicShopDirectoryItem
import com.example.firebase.RouteInfo
import com.example.firebase.RouteService
import com.example.firebase.ShopRatingSummary
import com.example.ui.components.CustomerShopMap
import com.example.ui.components.ShopLogoAvatar
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ShopRateRow(
    val title: String,
    val value: String,
    val subtitle: String = "",
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CustomerShopDetailScreen(
    shop: PublicShopDirectoryItem,
    distanceKm: Double?,
    routeInfo: RouteInfo?,
    hasOrderedFromShop: Boolean,
    checkingPrintConnection: Boolean,
    lanReachable: Boolean = false,
    onBack: () -> Unit,
    onPrintWithShop: (PublicShopDirectoryItem) -> Unit,
    onFetchReviews: suspend (String) -> Result<ShopRatingSummary>,
    onSubmitReview: suspend (shopId: String, rating: Int, vote: String, comment: String) -> Result<Unit>,
    onSummaryUpdated: (ShopRatingSummary) -> Unit,
    onMessage: (String) -> Unit,
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentUid = remember { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    val cs = MaterialTheme.colorScheme

    var summary by remember(shop.id) { mutableStateOf(ShopRatingSummary()) }
    var loadingReviews by remember(shop.id) { mutableStateOf(true) }
    var showReviewComposer by remember { mutableStateOf(false) }
    var myStars by remember { mutableIntStateOf(0) }
    var myVote by remember { mutableStateOf("") }
    var myComment by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    val liveStatus = remember(shop.operatingHoursJson, shop.status) {
        OperatingHours.fromJson(shop.operatingHoursJson).currentLiveStatus(shop.status)
    }
    val statusDotColor = when (liveStatus.state) {
        ShopAvailabilityState.OPEN -> Color(0xFF16A34A)
        ShopAvailabilityState.ON_LUNCH, ShopAvailabilityState.PAUSED -> Color(0xFFD97706)
        ShopAvailabilityState.CLOSED -> Color(0xFFDC2626)
    }

    // Build ALL configured services & rates dynamically — nothing hardcoded when capabilities exist
    val serviceRows = remember(shop) {
        val rows = mutableListOf<ShopRateRow>()
        if (shop.capabilitiesJson.isNotBlank()) {
            val caps = CapabilityCatalog.settingsFromJson(shop.capabilitiesJson)
            caps.filter { it.enabled }.forEach { setting ->
                val def = CapabilityCatalog.defForKey(setting.key)
                val label = def?.label ?: setting.key.replace('_', ' ')
                    .replaceFirstChar { it.uppercase() }
                val priceLabel = when {
                    setting.askForQuote -> "Ask for quote"
                    setting.isFree -> "Free"
                    else -> "K${String.format(Locale.US, "%.2f", setting.price)} ${setting.unit}"
                }
                rows.add(ShopRateRow(title = label, value = priceLabel))
            }
        }
        if (shop.customCapabilitiesJson.isNotBlank()) {
            val custom = CapabilityCatalog.customFromJson(shop.customCapabilitiesJson)
            custom.forEach { c ->
                val priceLabel = when {
                    c.askForQuote -> "Ask for quote"
                    c.isFree -> "Free"
                    else -> "K${String.format(Locale.US, "%.2f", c.price)} ${c.unit}"
                }
                rows.add(ShopRateRow(title = c.name, value = priceLabel, subtitle = c.category))
            }
        }
        // Fallback only for legacy shop records that haven't saved structured capabilities yet
        if (rows.isEmpty()) {
            rows.add(ShopRateRow("Black & White (A4)", "K${String.format(Locale.US, "%.2f", shop.priceBw)} per page"))
            rows.add(ShopRateRow("Color (A4)", "K${String.format(Locale.US, "%.2f", shop.priceColor)} per page"))
            rows.add(ShopRateRow("Spiral Binding", "K${String.format(Locale.US, "%.2f", shop.bindingPrice)} per book"))
            rows.add(ShopRateRow("Stapling", "K${String.format(Locale.US, "%.2f", shop.staplePrice)} per job"))
            rows.add(ShopRateRow("Lamination", "K${String.format(Locale.US, "%.2f", shop.laminationPrice)} per page"))
            rows.add(ShopRateRow("Hole Punching", "K${String.format(Locale.US, "%.2f", shop.holePunchPrice)} per job"))
        }
        rows
    }

    fun reloadReviews() {
        scope.launch {
            loadingReviews = true
            onFetchReviews(shop.id).onSuccess { fresh ->
                summary = fresh
                onSummaryUpdated(fresh)
                val mine = fresh.reviews.firstOrNull { it.reviewerUid == currentUid }
                if (mine != null) {
                    myStars = mine.rating
                    myVote = mine.vote
                    myComment = mine.comment
                }
            }
            loadingReviews = false
        }
    }

    LaunchedEffect(shop.id) { reloadReviews() }

    fun toggleVote(target: String) {
        if (!hasOrderedFromShop) {
            onMessage("Print from ${shop.name} first to like or dislike this shop.")
            return
        }
        val next = if (myVote == target) "" else target
        myVote = next
        scope.launch {
            onSubmitReview(shop.id, myStars, next, myComment).onSuccess {
                reloadReviews()
            }.onFailure {
                onMessage("Could not save your vote. Check your connection.")
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = cs.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = cs.background),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("shop_detail_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = shop.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
                },
            )
        },
        bottomBar = {
            // Respect system navigation bar (gesture pill / 3-button nav) so button is NEVER covered
            Surface(
                color = cs.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        horizontalAlignment = Alignment.Start,
                    ) {
                        Button(
                            onClick = { onPrintWithShop(shop) },
                            enabled = !checkingPrintConnection,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("print_with_shop_button"),
                        ) {
                            if (checkingPrintConnection) {
                                CircularProgressIndicator(color = cs.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(10.dp))
                                Text("Checking shop Wi-Fi…")
                            } else {
                                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (lanReachable) "Print on Shop Wi-Fi (0 data)" else "Make an Order",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(start = 2.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (lanReachable) Color(0xFF16A34A) else cs.primary),
                            )
                            Text(
                                text = if (lanReachable) "Shop Wi-Fi available · 0 mobile data" else "Online Mode · live sync & chat",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = if (lanReachable) Color(0xFF166534) else cs.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Identity Header
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cs.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            ShopLogoAvatar(
                                shopName = shop.name,
                                logoBase64 = shop.logoBase64,
                                size = 72.dp,
                                cornerRadius = 20.dp,
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = shop.name,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                if (shop.description.isNotBlank()) {
                                    Text(
                                        text = shop.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    if (summary.starCount > 0) {
                                        Surface(shape = CircleShape, color = cs.primaryContainer) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                            ) {
                                                Icon(Icons.Rounded.Star, contentDescription = null, tint = cs.primary, modifier = Modifier.size(13.dp))
                                                Text(
                                                    text = "${String.format(Locale.US, "%.1f", summary.averageStars)} (${summary.starCount})",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = cs.onPrimaryContainer,
                                                )
                                            }
                                        }
                                    }
                                    if (distanceKm != null) {
                                        Text(
                                            text = "${PlaceGeocoder.formatDistance(distanceKm)} away",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = cs.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }

                        if (routeInfo != null && routeInfo.distanceKm >= 0.02) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = cs.secondaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = "${PlaceGeocoder.formatDistance(routeInfo.distanceKm)}  •  Walk ${RouteService.formatDuration(routeInfo.walkMinutes)}  •  Drive ${RouteService.formatDuration(routeInfo.driveMinutes)}" +
                                        if (!routeInfo.isLiveRoute) " (est.)" else "",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = cs.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }

                        if (shop.location.isNotBlank() || shop.landmarkDirections.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                                Column {
                                    if (shop.location.isNotBlank()) Text(text = shop.location, style = MaterialTheme.typography.bodySmall)
                                    if (shop.landmarkDirections.isNotBlank()) {
                                        Text(text = shop.landmarkDirections, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        // Operating hours + live status dot (Shop open / On lunch / Shop closed)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.Schedule, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                if (shop.openingHours.isNotBlank()) {
                                    Text(text = shop.openingHours, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusDotColor),
                                    )
                                    Text(
                                        text = liveStatus.label,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = statusDotColor,
                                    )
                                }
                            }
                        }

                        // Directions + Call
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { openShopMapDirections(context, shop, onMessage) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier.height(48.dp).weight(1f),
                            ) {
                                Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Directions")
                            }
                            if (shop.phone.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${shop.phone}")))
                                        }.onFailure { onMessage("Could not open phone dialer.") }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier.height(48.dp).weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Call")
                                }
                            }
                        }

                        // Like / Dislike buttons (only active after printing with this shop)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = { toggleVote("like") },
                                enabled = hasOrderedFromShop,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("shop_like_button"),
                            ) {
                                Icon(
                                    imageVector = if (myVote == "like") Icons.Rounded.ThumbUp else Icons.Rounded.ThumbUpOffAlt,
                                    contentDescription = "Like shop",
                                    tint = if (!hasOrderedFromShop) cs.onSurfaceVariant.copy(alpha = 0.5f)
                                    else if (myVote == "like") cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Like (${summary.likes})")
                            }
                            OutlinedButton(
                                onClick = { toggleVote("dislike") },
                                enabled = hasOrderedFromShop,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("shop_dislike_button"),
                            ) {
                                Icon(
                                    imageVector = if (myVote == "dislike") Icons.Rounded.ThumbDown else Icons.Rounded.ThumbDownOffAlt,
                                    contentDescription = "Dislike shop",
                                    tint = if (!hasOrderedFromShop) cs.onSurfaceVariant.copy(alpha = 0.5f)
                                    else if (myVote == "dislike") cs.error else cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Dislike (${summary.dislikes})")
                            }
                        }
                        if (!hasOrderedFromShop) {
                            Text(
                                text = "Print from ${shop.name} first to like, dislike, or review.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Inline Shop Location Map Preview
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Location on Map",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .testTag("shop_detail_inline_map"),
                        ) {
                            CustomerShopMap(
                                shops = listOf(shop),
                                selectedShopId = shop.id,
                                centerLat = shop.latitude,
                                centerLng = shop.longitude,
                                centerLabel = shop.name,
                                routePoints = routeInfo?.points.orEmpty(),
                                compactPreviewMode = true,
                                onSelectShop = { },
                                onCenterOnUser = { },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }

                // Dynamic Rates & Services Card (zero hardcoded list when owner configured services)
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Rates & Services",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                        serviceRows.forEach { row ->
                            RateLine(label = row.title, value = row.value, subtitle = row.subtitle)
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                        Text(
                            text = "Payment Methods",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (shop.acceptsCash) DetailChip("Cash")
                            if (shop.acceptsMtn) DetailChip("MTN MoMo")
                            if (shop.acceptsAirtel) DetailChip("Airtel Money")
                            if (shop.acceptsZamtel) DetailChip("Zamtel Money")
                            if (shop.deliveryAvailable) DetailChip("Delivery available")
                        }
                    }
                }

                // Customer Reviews Card
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cs.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Reviews (${summary.reviews.count { it.rating > 0 || it.comment.isNotBlank() }})",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            if (hasOrderedFromShop) {
                                TextButton(
                                    onClick = { showReviewComposer = !showReviewComposer },
                                    modifier = Modifier.height(48.dp).testTag("write_review_toggle"),
                                ) {
                                    Icon(Icons.Rounded.RateReview, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (showReviewComposer) "Close" else if (myStars > 0) "Edit Review" else "Write Review")
                                }
                            }
                        }

                        if (!hasOrderedFromShop) {
                            Text(
                                text = "Only customers who have printed with ${shop.name} can leave a review.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }

                        AnimatedVisibility(visible = hasOrderedFromShop && showReviewComposer) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Your rating:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    for (star in 1..5) {
                                        IconButton(
                                            onClick = { myStars = star },
                                            modifier = Modifier.testTag("review_star_$star"),
                                        ) {
                                            Icon(
                                                imageVector = if (star <= myStars) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                contentDescription = "$star stars",
                                                tint = if (star <= myStars) cs.primary else cs.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = myComment,
                                    onValueChange = { myComment = it.take(500) },
                                    label = { Text("Share your experience (optional)") },
                                    maxLines = 3,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("review_comment_input"),
                                )
                                Button(
                                    onClick = {
                                        if (myStars == 0) {
                                            onMessage("Tap a star rating first.")
                                            return@Button
                                        }
                                        submitting = true
                                        scope.launch {
                                            onSubmitReview(shop.id, myStars, myVote, myComment).onSuccess {
                                                showReviewComposer = false
                                                onMessage("Thanks! Your review has been posted.")
                                                reloadReviews()
                                            }.onFailure {
                                                onMessage("Could not post review right now.")
                                            }
                                            submitting = false
                                        }
                                    },
                                    enabled = !submitting,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("submit_review_button"),
                                ) {
                                    if (submitting) {
                                        CircularProgressIndicator(color = cs.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                    } else {
                                        Text("Post Review")
                                    }
                                }
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                            }
                        }

                        if (loadingReviews) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                            }
                        } else {
                            val visibleReviews = summary.reviews.filter { it.rating > 0 || it.comment.isNotBlank() }
                            if (visibleReviews.isEmpty()) {
                                Text(
                                    text = "No written reviews yet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                )
                            } else {
                                val fmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }
                                visibleReviews.forEachIndexed { idx, rev ->
                                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = rev.reviewerName.ifBlank { "Customer" },
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            )
                                            rev.updatedAt?.toDate()?.let { d ->
                                                Text(
                                                    text = fmt.format(Date(d.time)),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = cs.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        if (rev.rating > 0) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                for (s in 1..5) {
                                                    Icon(
                                                        imageVector = if (s <= rev.rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                        contentDescription = null,
                                                        tint = if (s <= rev.rating) cs.primary else cs.outlineVariant,
                                                        modifier = Modifier.size(14.dp),
                                                    )
                                                }
                                            }
                                        }
                                        if (rev.comment.isNotBlank()) {
                                            Text(text = rev.comment, style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
                                        }
                                    }
                                    if (idx < visibleReviews.lastIndex) {
                                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun RateLine(label: String, value: String, subtitle: String = "") {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle.isNotBlank()) {
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(text = value, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun DetailChip(label: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

private fun openShopMapDirections(
    context: Context,
    shop: PublicShopDirectoryItem,
    onMessage: (String) -> Unit,
) {
    val label = Uri.encode(shop.name)
    val geoUri = Uri.parse("geo:${shop.latitude},${shop.longitude}?q=${shop.latitude},${shop.longitude}($label)")
    val webUri = Uri.parse("https://www.openstreetmap.org/?mlat=${shop.latitude}&mlon=${shop.longitude}#map=16/${shop.latitude}/${shop.longitude}")
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
    }.recoverCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
    }.onFailure {
        onMessage("No maps app found on this device.")
    }
}
