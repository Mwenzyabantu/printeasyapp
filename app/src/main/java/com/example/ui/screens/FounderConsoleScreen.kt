package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.PlatformConfigEntity
import com.example.domain.EmailTemplateBuilder
import com.example.domain.OrderNotifier
import com.example.domain.SubscriptionReminderHelper
import com.example.firebase.AiCopilotManager
import com.example.firebase.AiRoleScope
import com.example.firebase.AnnouncementDto
import com.example.firebase.DisputeDto
import com.example.firebase.FeedbackMessageDto
import com.example.firebase.FeedbackThreadDto
import com.example.firebase.FounderAiContext
import com.example.firebase.FounderAnalystAiEngine
import com.example.firebase.FounderJoinRequestDto
import com.example.firebase.FounderWalletDto
import com.example.firebase.PlatformCloudConfigDto
import com.example.firebase.PlatformCloudRepository
import com.example.firebase.PublicShopDirectoryItem
import com.example.firebase.SubscriptionRequestDto
import com.example.ui.components.AccountProfileDialog
import com.example.ui.components.CopilotMiniBanner
import com.example.ui.components.RoleAiAssistantSheet
import com.example.viewmodel.ShopOwnerState
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

private enum class FounderTab(val label: String) {
    OVERVIEW("Overview"),
    SHOPS("Shops"),
    SUBS("Subs"),
    FEEDBACK("Feedback"),
    TEAM("Team"),
    WALLETS("Wallets"),
    DISPUTES("Disputes"),
    PLANS("Plans"),
    BROADCASTS("Alerts"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FounderConsoleScreen(
    state: ShopOwnerState,
    platformCloud: PlatformCloudRepository,
    founderAi: FounderAnalystAiEngine,
    onFetchPublicShops: suspend () -> Result<List<PublicShopDirectoryItem>>,
    onSaveConfig: (PlatformConfigEntity, onDone: () -> Unit) -> Unit,
    onExitToCustomer: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val userEmail = remember { FirebaseAuth.getInstance().currentUser?.email.orEmpty() }
    val userDisplayName = remember { FirebaseAuth.getInstance().currentUser?.displayName.orEmpty() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    // Founder-specific Dark / Light toggle (defaults to Dark, independent of phone system theme)
    var isDarkTheme by rememberSaveable { mutableStateOf(true) }
    val colors = remember(isDarkTheme) { FounderThemeColors.of(isDarkTheme) }

    var activeTab by rememberSaveable { mutableStateOf(FounderTab.OVERVIEW) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showAnalystAi by remember { mutableStateOf(false) }
    var selectedShopDetails by remember { mutableStateOf<PublicShopDirectoryItem?>(null) }

    var directoryShops by remember { mutableStateOf<List<PublicShopDirectoryItem>>(emptyList()) }
    var subRequests by remember { mutableStateOf<List<SubscriptionRequestDto>>(emptyList()) }
    var disputes by remember { mutableStateOf<List<DisputeDto>>(emptyList()) }
    var announcements by remember { mutableStateOf<List<AnnouncementDto>>(emptyList()) }
    var wallets by remember { mutableStateOf<List<FounderWalletDto>>(emptyList()) }
    var founderRequests by remember { mutableStateOf<List<FounderJoinRequestDto>>(emptyList()) }
    var feedbackThreads by remember { mutableStateOf<List<FeedbackThreadDto>>(emptyList()) }
    var activeFeedbackThread by remember { mutableStateOf<FeedbackThreadDto?>(null) }
    var activeFeedbackMessages by remember { mutableStateOf<List<FeedbackMessageDto>>(emptyList()) }
    var notifiedFeedbackIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var notifiedJoinReqIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var cloudCfg by remember { mutableStateOf(state.cloudConfig) }

    val disputeNotes = remember { mutableStateMapOf<String, String>() }

    // Wallets form
    var wOrg by remember { mutableStateOf("") }
    var wContact by remember { mutableStateOf("") }
    var wPhone by remember { mutableStateOf("") }
    var wOpeningAmount by remember { mutableStateOf("500") }
    var wNote by remember { mutableStateOf("") }

    // Plans & Founder Contact form
    var starterInput by remember { mutableStateOf("75") }
    var growthInput by remember { mutableStateOf("150") }
    var proInput by remember { mutableStateOf("290") }
    var trialDaysInput by remember { mutableStateOf("14") }
    var retentionInput by remember { mutableStateOf("72") }
    var mtnInput by remember { mutableStateOf("") }
    var airtelInput by remember { mutableStateOf("") }
    var zamtelInput by remember { mutableStateOf("") }
    var acctNameInput by remember { mutableStateOf("Print Easy Zambia") }
    var founderEmailInput by remember { mutableStateOf(userEmail) }
    var founderPhoneInput by remember { mutableStateOf("") }
    var founderLocationInput by remember { mutableStateOf("") }
    var maintenanceInput by remember { mutableStateOf("") }

    // Alerts form
    var annTitle by remember { mutableStateOf("") }
    var annBody by remember { mutableStateOf("") }
    var annAudience by remember { mutableStateOf("all") }
    var annShopTargetMode by remember { mutableStateOf("all_shops") } // all_shops | specific_shops
    var annSelectedShopIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var annSeverity by remember { mutableStateOf("info") }
    var sendingAiReminders by remember { mutableStateOf(false) }

    val toast: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val refreshAll: () -> Unit = {
        scope.launch {
            onFetchPublicShops().onSuccess { directoryShops = it }
            platformCloud.fetchPlatformConfig().onSuccess { cfg ->
                cloudCfg = cfg
                starterInput = fmtFounderNum(cfg.starterMonthlyZmw)
                growthInput = fmtFounderNum(cfg.growthMonthlyZmw)
                proInput = fmtFounderNum(cfg.proMonthlyZmw)
                trialDaysInput = cfg.trialDays.toString()
                retentionInput = cfg.fileRetentionHours.toString()
                mtnInput = cfg.mtnCollectionNumber
                airtelInput = cfg.airtelCollectionNumber
                zamtelInput = cfg.zamtelCollectionNumber
                acctNameInput = cfg.collectionAccountName
                founderEmailInput = cfg.founderEmail.ifBlank { userEmail }
                founderPhoneInput = cfg.founderPhone
                founderLocationInput = cfg.founderLocation
                maintenanceInput = cfg.maintenanceNotice
            }
            platformCloud.fetchAllSubscriptionRequests().onSuccess { subRequests = it }
            platformCloud.fetchAllDisputes().onSuccess { disputes = it }
            platformCloud.fetchAnnouncements().onSuccess { announcements = it }
            platformCloud.fetchFounderWallets().onSuccess { wallets = it }
            platformCloud.fetchAllFounderRequests().onSuccess { list ->
                founderRequests = list
                list.filter { it.status == "pending" && it.id !in notifiedJoinReqIds }.forEach { req ->
                    notifiedJoinReqIds = notifiedJoinReqIds + req.id
                    OrderNotifier.notifyFounderJoinRequest(context, req.requesterName.ifBlank { req.requesterEmail }, req.requesterEmail)
                }
            }
            platformCloud.fetchAllFeedbackThreads().onSuccess { list ->
                feedbackThreads = list
                list.filter { it.hasUnreadFounder && it.id !in notifiedFeedbackIds }.forEach { fb ->
                    notifiedFeedbackIds = notifiedFeedbackIds + fb.id
                    OrderNotifier.notifyFounderFeedback(context, fb.senderName, fb.lastMessage.ifBlank { "New feedback message" })
                }
            }
        }
    }

    LaunchedEffect(Unit) { refreshAll() }

    val verifiedCount = directoryShops.count { it.isVerified }
    val wifiShops = directoryShops.count { it.lanServerUrl.isNotBlank() }
    val pendingSubs = subRequests.count { it.status == "pending" }
    val openDisputes = disputes.count { it.status in listOf("open", "reviewing") }
    val unreadFeedback = feedbackThreads.count { it.hasUnreadFounder }
    val pendingTeam = founderRequests.count { it.status == "pending" }
    val approvedMrr = subRequests.filter { it.status == "approved" }.sumOf { it.amountZmw }
    val planBreakdown = remember(directoryShops) { directoryShops.groupingBy { it.planKey.ifBlank { "trial" } }.eachCount() }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = colors.textPrimary,
        unfocusedTextColor = colors.textPrimary,
        focusedBorderColor = colors.accent,
        unfocusedBorderColor = colors.border,
        focusedLabelColor = colors.accent,
        unfocusedLabelColor = colors.textMuted,
        cursorColor = colors.accent,
    )

    val grantTrialDays: (PublicShopDirectoryItem, Int) -> Unit = { shop, days ->
        val expires = System.currentTimeMillis() + days * 86_400_000L
        scope.launch {
            platformCloud.updateShopFounderStatus(
                shopId = shop.id,
                planKey = "trial",
                subscriptionStatus = "trial",
                subscriptionExpiresAtMillis = expires,
            ).onSuccess {
                toast("Granted ${days}-day free trial to ${shop.name}")
                selectedShopDetails = shop.copy(planKey = "trial", subscriptionStatus = "trial", subscriptionExpiresAtMillis = expires)
                refreshAll()
            }.onFailure { toast("Failed: ${it.message}") }
        }
    }

    val activatePaidMonth: (PublicShopDirectoryItem) -> Unit = { shop ->
        val base = maxOf(System.currentTimeMillis(), shop.subscriptionExpiresAtMillis)
        val expires = base + 30L * 86_400_000L
        val nextPlan = if (shop.planKey == "trial" || shop.planKey.isBlank()) "starter" else shop.planKey
        scope.launch {
            platformCloud.updateShopFounderStatus(
                shopId = shop.id,
                planKey = nextPlan,
                subscriptionStatus = "active",
                subscriptionExpiresAtMillis = expires,
            ).onSuccess {
                toast("Activated 30-day plan for ${shop.name}")
                selectedShopDetails = shop.copy(planKey = nextPlan, subscriptionStatus = "active", subscriptionExpiresAtMillis = expires)
                refreshAll()
            }.onFailure { toast("Failed: ${it.message}") }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = colors.bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.bg, titleContentColor = colors.textPrimary),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(Brush.linearGradient(listOf(colors.accent, colors.cyan)), CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text("Founder Command", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold))
                            Text(userEmail, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                    }
                },
                actions = {
                    IconButton(onClick = { isDarkTheme = !isDarkTheme }, modifier = Modifier.testTag("founder_theme_toggle")) {
                        Icon(
                            if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                            tint = colors.accent,
                        )
                    }
                    IconButton(onClick = { showAnalystAi = true }, modifier = Modifier.testTag("founder_ai_button")) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = "PrintEasy Copilot", tint = colors.accent)
                    }
                    IconButton(onClick = { refreshAll(); toast("Cloud data refreshed") }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh cloud data", tint = colors.textMuted)
                    }
                    IconButton(onClick = { showProfileDialog = true }, modifier = Modifier.testTag("founder_profile_button")) {
                        Icon(Icons.Rounded.Person, contentDescription = "Founder profile & settings", tint = colors.textPrimary)
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            CopilotMiniBanner(
                role = AiRoleScope.FOUNDER,
                darkTheme = isDarkTheme,
                onExpand = {
                    AiCopilotManager.open(context, AiRoleScope.FOUNDER)
                    showAnalystAi = true
                },
                onDismissBanner = { AiCopilotManager.close(context, AiRoleScope.FOUNDER) },
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FounderTab.entries.forEach { tab ->
                    val badge = when (tab) {
                        FounderTab.SUBS -> pendingSubs
                        FounderTab.DISPUTES -> openDisputes
                        FounderTab.FEEDBACK -> unreadFeedback
                        FounderTab.TEAM -> pendingTeam
                        else -> 0
                    }
                    FilterChip(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        label = { Text(if (badge > 0) "${tab.label} ($badge)" else tab.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.accent,
                            selectedLabelColor = colors.onAccent,
                            containerColor = colors.surface,
                            labelColor = colors.textMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = activeTab == tab,
                            borderColor = colors.border,
                            selectedBorderColor = colors.accent,
                        ),
                        modifier = Modifier.testTag("founder_tab_${tab.name.lowercase()}"),
                    )
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when (activeTab) {
                        FounderTab.OVERVIEW -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FounderKpiCard(colors, "Directory Shops", "${directoryShops.size}", "$verifiedCount verified", colors.accent, Modifier.weight(1f))
                                FounderKpiCard(colors, "Wi-Fi Studios", "$wifiShops", "LAN-ready", colors.cyan, Modifier.weight(1f))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FounderKpiCard(colors, "Approved Subs", "K${fmtFounderNum(approvedMrr)}", "$pendingSubs pending", colors.green, Modifier.weight(1f))
                                FounderKpiCard(colors, "Open Disputes", "$openDisputes", "$unreadFeedback unread msgs", colors.amber, Modifier.weight(1f))
                            }
                            if (pendingTeam > 0) {
                                FounderCard(colors, "Pending Founder Team Request ($pendingTeam)", borderColor = colors.amber) {
                                    Text("Review new founder access requests immediately.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                    Button(onClick = { activeTab = FounderTab.TEAM }, colors = ButtonDefaults.buttonColors(containerColor = colors.amber, contentColor = Color(0xFF0B1120))) {
                                        Text("Review Team Requests")
                                    }
                                }
                            }
                            FounderCard(colors, "Subscription Plan Mix") {
                                if (planBreakdown.isEmpty()) {
                                    Text("No public shops synced yet.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                } else {
                                    planBreakdown.forEach { (plan, cnt) ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(plan.replaceFirstChar { it.uppercase() }, color = colors.textPrimary, style = MaterialTheme.typography.bodyMedium)
                                            Text("$cnt shop${if (cnt == 1) "" else "s"}", color = colors.cyan, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                            FounderCard(colors, "Executive Actions") {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { showAnalystAi = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Copilot")
                                    }
                                    OutlinedButton(onClick = { activeTab = FounderTab.FEEDBACK }, border = BorderStroke(1.dp, colors.border), modifier = Modifier.weight(1f)) {
                                        Text("Feedback ($unreadFeedback)", color = colors.textPrimary)
                                    }
                                }
                            }
                        }

                        FounderTab.SHOPS -> {
                            Text("Tap a shop card for safe details, verification, trials, and plans. Private orders & financials are hidden.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                            if (directoryShops.isEmpty()) {
                                FounderCard(colors, "No shops found") {
                                    Text("Shops appear here once owners finish setup and sync online.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                directoryShops.forEach { s ->
                                    val isSuspended = s.moderationStatus == "suspended"
                                    val cardBorder = when {
                                        isSuspended -> colors.rose
                                        s.isVerified -> colors.green
                                        else -> colors.border
                                    }
                                    val daysLeft = s.daysUntilExpiry()
                                    FounderCard(
                                        colors = colors,
                                        title = s.name,
                                        borderColor = cardBorder,
                                        onClick = { selectedShopDetails = s },
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            if (s.isVerified) {
                                                Surface(shape = CircleShape, color = colors.green.copy(alpha = 0.16f)) {
                                                    Row(Modifier.padding(horizontal = 8.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                        Icon(Icons.Rounded.Verified, contentDescription = null, tint = colors.green, modifier = Modifier.size(13.dp))
                                                        Text("Verified", color = colors.green, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                            if (isSuspended) {
                                                Surface(shape = CircleShape, color = colors.rose.copy(alpha = 0.16f)) {
                                                    Text("Suspended", color = colors.rose, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                                                }
                                            }
                                            Surface(shape = CircleShape, color = (if (s.isVisibleToCustomers()) colors.cyan else colors.amber).copy(alpha = 0.15f)) {
                                                Text(
                                                    if (s.isVisibleToCustomers()) "Live to Customers" else "Hidden",
                                                    color = if (s.isVisibleToCustomers()) colors.cyan else colors.amber,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                )
                                            }
                                        }
                                        Text("${s.landmarkDirections.ifBlank { s.location }} · #${s.shopCode}", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                        Text(
                                            "${s.planKey.uppercase()} (${s.subscriptionStatus.uppercase()})" +
                                                if (s.subscriptionExpiresAtMillis > 0L) " · ends ${fmtFounderDate(s.subscriptionExpiresAtMillis)}" + (daysLeft?.let { if (it < 0) " (overdue)" else " (${it}d)" }.orEmpty()) else "",
                                            color = if (daysLeft != null && daysLeft < 0) colors.rose else colors.cyan,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        platformCloud.updateShopFounderStatus(s.id, isVerified = !s.isVerified)
                                                            .onSuccess { toast(if (s.isVerified) "Unverified ${s.name}" else "Verified ${s.name}"); refreshAll() }
                                                            .onFailure { toast("Failed: ${it.message}") }
                                                    }
                                                },
                                                border = BorderStroke(1.dp, if (s.isVerified) colors.green else colors.border),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(if (s.isVerified) "Unverify" else "Verify", color = if (s.isVerified) colors.green else colors.textPrimary, style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val nextMod = if (isSuspended) "active" else "suspended"
                                                    scope.launch {
                                                        platformCloud.updateShopFounderStatus(s.id, moderationStatus = nextMod)
                                                            .onSuccess { toast("Shop marked $nextMod"); refreshAll() }
                                                            .onFailure { toast("Failed: ${it.message}") }
                                                    }
                                                },
                                                border = BorderStroke(1.dp, if (isSuspended) colors.green else colors.rose),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(if (isSuspended) "Restore" else "Suspend", color = if (isSuspended) colors.green else colors.rose, style = MaterialTheme.typography.labelSmall)
                                            }
                                            OutlinedButton(
                                                onClick = { selectedShopDetails = s },
                                                border = BorderStroke(1.dp, colors.cyan),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Trial/Plan", color = colors.cyan, style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        FounderTab.SUBS -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Review subscription proofs & send reminders.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Button(
                                    enabled = !sendingAiReminders,
                                    onClick = {
                                        val dueShops = directoryShops.filter { (it.daysUntilExpiry() ?: 99) <= 7 }
                                        if (dueShops.isEmpty()) {
                                            toast("No shops expiring within 7 days.")
                                            return@Button
                                        }
                                        sendingAiReminders = true
                                        scope.launch {
                                            var sent = 0
                                            dueShops.forEach { sh ->
                                                val days = sh.daysUntilExpiry() ?: 0
                                                val msg = SubscriptionReminderHelper.draftAiReminderMessage(sh.name, sh.planKey, days)
                                                platformCloud.publishAnnouncement(
                                                    title = if (days < 0) "Subscription Expired — Renew Now" else "Subscription Renewal Reminder",
                                                    body = msg,
                                                    audience = "shops",
                                                    severity = "warning",
                                                    targetShopIds = listOf(sh.id),
                                                ).onSuccess { sent++ }
                                            }
                                            sendingAiReminders = false
                                            toast("Sent $sent AI-drafted reminder(s).")
                                            refreshAll()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (sendingAiReminders) "Sending..." else "AI Reminders", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            if (subRequests.isEmpty()) {
                                FounderCard(colors, "No subscription payments yet") {
                                    Text("Monthly renewal proofs appear here for approval.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                subRequests.forEach { req ->
                                    FounderCard(colors, "${req.shopName} · ${req.planKey.uppercase()} (${req.monthsCount} mo)") {
                                        Text("K${fmtFounderNum(req.amountZmw)} via ${req.paymentNetwork.replace('_', ' ').uppercase()} · Ref: ${req.transactionRef}", color = colors.cyan, style = MaterialTheme.typography.bodySmall)
                                        if (req.receiptNote.isNotBlank()) Text("Note: ${req.receiptNote}", color = colors.textMuted, style = MaterialTheme.typography.labelSmall)
                                        Text("Status: ${req.status.uppercase()}", color = when (req.status) {
                                            "approved" -> colors.green
                                            "rejected" -> colors.rose
                                            else -> colors.amber
                                        }, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                        if (req.status == "pending") {
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            platformCloud.reviewSubscriptionRequest(req, true, "Verified & activated")
                                                                .onSuccess { toast("Approved ${req.shopName}!"); refreshAll() }
                                                                .onFailure { toast("Error: ${it.message}") }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.White),
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Approve")
                                                }
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            platformCloud.reviewSubscriptionRequest(req, false, "Reference not matched")
                                                                .onSuccess { toast("Rejected request"); refreshAll() }
                                                                .onFailure { toast("Error: ${it.message}") }
                                                        }
                                                    },
                                                    border = BorderStroke(1.dp, colors.rose),
                                                    modifier = Modifier.weight(1f),
                                                ) { Text("Reject", color = colors.rose) }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        FounderTab.FEEDBACK -> {
                            Text("Direct human messages from customers and shop owners (text, voice notes, transcripts, photos).", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                            if (feedbackThreads.isEmpty()) {
                                FounderCard(colors, "No feedback messages yet") {
                                    Text("When customers or shop owners message Founder Support, threads appear here.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                feedbackThreads.forEach { fb ->
                                    FounderCard(
                                        colors = colors,
                                        title = "${fb.senderName} (${fb.senderRole.uppercase()})",
                                        borderColor = if (fb.hasUnreadFounder) colors.accent else colors.border,
                                        onClick = {
                                            activeFeedbackThread = fb
                                            scope.launch {
                                                platformCloud.fetchFeedbackMessages(fb.id).onSuccess { activeFeedbackMessages = it }
                                                platformCloud.markFeedbackRead(fb.id, asFounder = true)
                                                refreshAll()
                                            }
                                        },
                                    ) {
                                        if (fb.shopName.isNotBlank()) Text("Shop: ${fb.shopName}", color = colors.cyan, style = MaterialTheme.typography.labelSmall)
                                        Text(fb.lastMessage.ifBlank { "Open thread" }, color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                        if (fb.hasUnreadFounder) Text("UNREAD", color = colors.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        FounderTab.TEAM -> {
                            Text("Approve or reject requests to join the Founder team. Decisions generate ready-to-send business emails.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                            if (founderRequests.isEmpty()) {
                                FounderCard(colors, "No team join requests") {
                                    Text("If anyone signs in to Founder Console without approval, their request appears here.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                founderRequests.forEach { req ->
                                    FounderTeamRequestCard(
                                        req = req,
                                        colors = colors,
                                        onReview = { approve, note ->
                                            scope.launch {
                                                platformCloud.reviewFounderJoinRequest(req, approve, note)
                                                    .onSuccess {
                                                        toast(if (approve) "Approved ${req.requesterName}" else "Rejected ${req.requesterName}")
                                                        val email = EmailTemplateBuilder.founderJoinDecision(
                                                            applicantEmail = req.requesterEmail,
                                                            applicantName = req.requesterName,
                                                            approved = approve,
                                                            note = note,
                                                        )
                                                        EmailTemplateBuilder.openEmailDraft(context, email)
                                                        refreshAll()
                                                    }
                                                    .onFailure { toast("Error: ${it.message}") }
                                            }
                                        },
                                        onEmailApplicant = {
                                            val email = EmailTemplateBuilder.founderJoinDecision(
                                                applicantEmail = req.requesterEmail,
                                                applicantName = req.requesterName,
                                                approved = req.status == "approved",
                                                note = req.reviewNote,
                                            )
                                            EmailTemplateBuilder.openEmailDraft(context, email)
                                        },
                                    )
                                }
                            }
                        }

                        FounderTab.WALLETS -> {
                            Text("Track partner & B2B wallet accounts, contact details, and balances.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                            FounderCard(colors, "Create Partner / B2B Wallet") {
                                OutlinedTextField(wOrg, { wOrg = it }, label = { Text("Shop / Organization Name") }, colors = fieldColors, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(wContact, { wContact = it }, label = { Text("Contact Name") }, colors = fieldColors, singleLine = true, modifier = Modifier.weight(1f))
                                    OutlinedTextField(wPhone, { wPhone = it }, label = { Text("Phone") }, colors = fieldColors, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(wOpeningAmount, { wOpeningAmount = it }, label = { Text("Opening Amount") }, prefix = { Text("K", color = colors.accent, fontWeight = FontWeight.Bold) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = fieldColors, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(wNote, { wNote = it }, label = { Text("Notes (optional)") }, colors = fieldColors, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Button(
                                    onClick = {
                                        if (wOrg.isBlank()) { toast("Enter shop or organization name."); return@Button }
                                        val opening = wOpeningAmount.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                                        scope.launch {
                                            platformCloud.saveFounderWallet(FounderWalletDto(orgName = wOrg.trim(), contactName = wContact.trim(), phone = wPhone.trim(), openingAmountZmw = opening, balanceZmw = opening, note = wNote.trim()))
                                                .onSuccess { wOrg = ""; wContact = ""; wPhone = ""; wOpeningAmount = "500"; wNote = ""; toast("Wallet created!"); refreshAll() }
                                                .onFailure { toast("Failed: ${it.message}") }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) { Text("Save Partner Wallet", fontWeight = FontWeight.Bold) }
                            }
                            wallets.forEach { w ->
                                FounderCard(colors, w.orgName) {
                                    Text(listOfNotNull(w.contactName.takeIf { it.isNotBlank() }, w.phone.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { "No contact details" }, color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                    Text("Balance: K${fmtFounderNum(w.balanceZmw)} · Opening: K${fmtFounderNum(w.openingAmountZmw)}", color = colors.cyan, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { scope.launch { platformCloud.saveFounderWallet(w.copy(balanceZmw = (w.balanceZmw - 50.0).coerceAtLeast(0.0))).onSuccess { refreshAll() } } }, border = BorderStroke(1.dp, colors.border), modifier = Modifier.weight(1f)) { Text("-K50", color = colors.textPrimary) }
                                        Button(onClick = { scope.launch { platformCloud.saveFounderWallet(w.copy(balanceZmw = w.balanceZmw + 100.0)).onSuccess { toast("Topped up"); refreshAll() } } }, colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.White), modifier = Modifier.weight(1f)) { Text("+K100") }
                                        IconButton(onClick = { scope.launch { platformCloud.deleteFounderWallet(w.id).onSuccess { toast("Removed wallet"); refreshAll() } } }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete wallet", tint = colors.rose)
                                        }
                                    }
                                }
                            }
                        }

                        FounderTab.DISPUTES -> {
                            Text("Review escalated disputes and post resolution notes.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                            if (disputes.isEmpty()) {
                                FounderCard(colors, "Clean slate — no disputes") {
                                    Text("Customer or owner disputes appear here.", color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                }
                            } else {
                                disputes.forEach { d ->
                                    val noteVal = disputeNotes[d.id] ?: d.resolutionNote
                                    FounderCard(colors, "${d.shopName} · #${d.pickupCode.ifBlank { d.orderId.take(6) }}") {
                                        Text("Raised by ${d.raisedByRole.uppercase()} · Value K${fmtFounderNum(d.orderTotal)}", color = colors.cyan, style = MaterialTheme.typography.labelSmall)
                                        Text(d.reason, color = colors.textPrimary, style = MaterialTheme.typography.bodySmall)
                                        Text("Status: ${d.status.uppercase()}", color = colors.amber, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelSmall)
                                        if (d.status in listOf("open", "reviewing")) {
                                            OutlinedTextField(
                                                value = noteVal,
                                                onValueChange = { disputeNotes[d.id] = it },
                                                label = { Text("Resolution note") },
                                                colors = fieldColors,
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            platformCloud.resolveDispute(d.id, "reviewing", noteVal.ifBlank { "Under Founder review" })
                                                                .onSuccess { toast("Marked Reviewing"); refreshAll() }
                                                        }
                                                    },
                                                    border = BorderStroke(1.dp, colors.amber),
                                                    modifier = Modifier.weight(1f),
                                                ) { Text("Reviewing", color = colors.amber, style = MaterialTheme.typography.labelSmall) }
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            platformCloud.resolveDispute(d.id, "resolved", noteVal.ifBlank { "Resolved by Founder" })
                                                                .onSuccess { toast("Resolved"); refreshAll() }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = colors.green, contentColor = Color.White),
                                                    modifier = Modifier.weight(1f),
                                                ) { Text("Resolved", style = MaterialTheme.typography.labelSmall) }
                                                OutlinedButton(
                                                    onClick = {
                                                        scope.launch {
                                                            platformCloud.resolveDispute(d.id, "refunded", noteVal.ifBlank { "Approved refund by Founder" })
                                                                .onSuccess { toast("Refunded"); refreshAll() }
                                                        }
                                                    },
                                                    border = BorderStroke(1.dp, colors.accent),
                                                    modifier = Modifier.weight(1f),
                                                ) { Text("Refund", color = colors.accent, style = MaterialTheme.typography.labelSmall) }
                                            }
                                        } else if (d.resolutionNote.isNotBlank()) {
                                            Text("Resolution: ${d.resolutionNote}", color = colors.textMuted, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                            }
                        }

                        FounderTab.PLANS -> {
                            FounderCard(colors, "Subscription Tiers, Collection & Founder Contact") {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(starterInput, { starterInput = it }, label = { Text("Starter K/mo") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = fieldColors, modifier = Modifier.weight(1f))
                                    OutlinedTextField(growthInput, { growthInput = it }, label = { Text("Growth K/mo") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = fieldColors, modifier = Modifier.weight(1f))
                                    OutlinedTextField(proInput, { proInput = it }, label = { Text("Pro K/mo") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = fieldColors, modifier = Modifier.weight(1f))
                                }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(trialDaysInput, { trialDaysInput = it }, label = { Text("Trial Days") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors, modifier = Modifier.weight(1f))
                                    OutlinedTextField(retentionInput, { retentionInput = it }, label = { Text("File Retain (h)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = fieldColors, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(acctNameInput, { acctNameInput = it }, label = { Text("Collection Account Name") }, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(mtnInput, { mtnInput = it }, label = { Text("MTN MoMo #") }, colors = fieldColors, modifier = Modifier.weight(1f))
                                    OutlinedTextField(airtelInput, { airtelInput = it }, label = { Text("Airtel #") }, colors = fieldColors, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(zamtelInput, { zamtelInput = it }, label = { Text("Zamtel # (optional)") }, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(founderEmailInput, { founderEmailInput = it }, label = { Text("Founder Support Email") }, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(founderPhoneInput, { founderPhoneInput = it }, label = { Text("Founder Phone") }, colors = fieldColors, modifier = Modifier.weight(1f))
                                    OutlinedTextField(founderLocationInput, { founderLocationInput = it }, label = { Text("Founder Office/City") }, colors = fieldColors, modifier = Modifier.weight(1f))
                                }
                                OutlinedTextField(maintenanceInput, { maintenanceInput = it }, label = { Text("Maintenance Banner (optional)") }, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                                Button(
                                    onClick = {
                                        val nextCloud = PlatformCloudConfigDto(
                                            starterMonthlyZmw = starterInput.toDoubleOrNull() ?: 75.0,
                                            growthMonthlyZmw = growthInput.toDoubleOrNull() ?: 150.0,
                                            proMonthlyZmw = proInput.toDoubleOrNull() ?: 290.0,
                                            trialDays = trialDaysInput.toIntOrNull() ?: 14,
                                            fileRetentionHours = retentionInput.toIntOrNull() ?: 72,
                                            mtnCollectionNumber = mtnInput.trim(),
                                            airtelCollectionNumber = airtelInput.trim(),
                                            zamtelCollectionNumber = zamtelInput.trim(),
                                            collectionAccountName = acctNameInput.trim().ifBlank { "Print Easy Zambia" },
                                            founderEmail = founderEmailInput.trim(),
                                            founderPhone = founderPhoneInput.trim(),
                                            founderLocation = founderLocationInput.trim(),
                                            maintenanceNotice = maintenanceInput.trim(),
                                        )
                                        scope.launch {
                                            platformCloud.savePlatformConfig(nextCloud)
                                                .onSuccess {
                                                    onSaveConfig(
                                                        state.platformConfig.copy(
                                                            starterMonthlyZmw = nextCloud.starterMonthlyZmw,
                                                            growthMonthlyZmw = nextCloud.growthMonthlyZmw,
                                                            proMonthlyZmw = nextCloud.proMonthlyZmw,
                                                            trialDays = nextCloud.trialDays,
                                                            fileRetentionHours = nextCloud.fileRetentionHours,
                                                        ),
                                                    ) { toast("Plans & contact info synced live!") }
                                                }
                                                .onFailure { toast("Failed: ${it.message}") }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Publish Plans & Founder Contact")
                                }
                            }
                        }

                        FounderTab.BROADCASTS -> {
                            FounderCard(colors, "Publish Targeted Alert") {
                                OutlinedTextField(annTitle, { annTitle = it }, label = { Text("Headline") }, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(annBody, { annBody = it }, label = { Text("Message") }, minLines = 2, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("all", "shops", "customers").forEach { aud ->
                                        FilterChip(
                                            selected = annAudience == aud,
                                            onClick = { annAudience = aud },
                                            label = { Text(aud.uppercase()) },
                                        )
                                    }
                                }
                                // Inline selector between Audience and Severity when Shops is selected
                                if (annAudience == "shops") {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = annShopTargetMode == "all_shops",
                                            onClick = { annShopTargetMode = "all_shops" },
                                            label = { Text("All Shops") },
                                        )
                                        FilterChip(
                                            selected = annShopTargetMode == "specific_shops",
                                            onClick = { annShopTargetMode = "specific_shops" },
                                            label = { Text("Specific Shops (${annSelectedShopIds.size})") },
                                        )
                                    }
                                    if (annShopTargetMode == "specific_shops") {
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            directoryShops.forEach { sh ->
                                                val checked = sh.id in annSelectedShopIds
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable {
                                                            annSelectedShopIds = if (checked) annSelectedShopIds - sh.id else annSelectedShopIds + sh.id
                                                        }
                                                        .padding(vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Checkbox(checked = checked, onCheckedChange = { on ->
                                                        annSelectedShopIds = if (on) annSelectedShopIds + sh.id else annSelectedShopIds - sh.id
                                                    })
                                                    Text("${sh.name} (#${sh.shopCode})", color = colors.textPrimary, style = MaterialTheme.typography.bodySmall)
                                                }
                                            }
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("info", "warning", "promo").forEach { sev ->
                                        FilterChip(selected = annSeverity == sev, onClick = { annSeverity = sev }, label = { Text(sev.uppercase()) })
                                    }
                                }
                                Button(
                                    onClick = {
                                        if (annTitle.isBlank() || annBody.isBlank()) {
                                            toast("Enter both headline and message.")
                                            return@Button
                                        }
                                        if (annAudience == "shops" && annShopTargetMode == "specific_shops" && annSelectedShopIds.isEmpty()) {
                                            toast("Select at least one shop.")
                                            return@Button
                                        }
                                        val targets = if (annAudience == "shops" && annShopTargetMode == "specific_shops") {
                                            annSelectedShopIds.toList()
                                        } else {
                                            emptyList()
                                        }
                                        scope.launch {
                                            platformCloud.publishAnnouncement(annTitle, annBody, annAudience, annSeverity, targets)
                                                .onSuccess {
                                                    annTitle = ""; annBody = ""; annSelectedShopIds = emptySet()
                                                    toast("Alert published!")
                                                    refreshAll()
                                                }
                                                .onFailure { toast("Failed: ${it.message}") }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text("Send Alert")
                                }
                            }
                            announcements.forEach { a ->
                                val scopeLabel = if (a.targetShopIds.isNotEmpty()) "${a.targetShopIds.size} SHOP(S)" else a.audience.uppercase()
                                FounderCard(colors, "${a.title} · $scopeLabel") {
                                    Text(a.body, color = colors.textMuted, style = MaterialTheme.typography.bodySmall)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        IconButton(onClick = {
                                            scope.launch { platformCloud.deleteAnnouncement(a.id).onSuccess { toast("Deleted"); refreshAll() } }
                                        }) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete alert", tint = colors.rose)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    selectedShopDetails?.let { shop ->
        FounderSafeShopDetailsDialog(
            shop = shop,
            colors = colors,
            onDismiss = { selectedShopDetails = null },
            onToggleVerify = {
                scope.launch {
                    platformCloud.updateShopFounderStatus(shop.id, isVerified = !shop.isVerified)
                        .onSuccess {
                            selectedShopDetails = shop.copy(isVerified = !shop.isVerified)
                            toast(if (shop.isVerified) "Unverified ${shop.name}" else "Verified ${shop.name}")
                            refreshAll()
                        }
                }
            },
            onToggleSuspend = {
                val nextMod = if (shop.moderationStatus == "suspended") "active" else "suspended"
                scope.launch {
                    platformCloud.updateShopFounderStatus(shop.id, moderationStatus = nextMod)
                        .onSuccess {
                            selectedShopDetails = shop.copy(moderationStatus = nextMod)
                            toast("Marked $nextMod")
                            refreshAll()
                        }
                }
            },
            onGrantTrialDays = { days -> grantTrialDays(shop, days) },
            onActivatePaidMonth = { activatePaidMonth(shop) },
        )
    }

    activeFeedbackThread?.let { fb ->
        FounderFeedbackDetailDialog(
            thread = fb,
            messages = activeFeedbackMessages,
            colors = colors,
            onDismiss = { activeFeedbackThread = null },
            onSendReply = { text ->
                scope.launch {
                    platformCloud.sendFeedbackMessage(
                        threadId = fb.id,
                        senderRole = "founder",
                        senderName = userDisplayName.ifBlank { "PrintEasy Founder" },
                        text = text,
                    ).onSuccess {
                        platformCloud.fetchFeedbackMessages(fb.id).onSuccess { activeFeedbackMessages = it }
                        refreshAll()
                    }.onFailure { toast("Failed: ${it.message}") }
                }
            },
            onEmailUser = {
                EmailTemplateBuilder.openEmailDraft(
                    context,
                    com.example.domain.FormattedBusinessEmail(
                        to = fb.senderEmail,
                        subject = "Reply from PrintEasy Founder Support",
                        plainTextBody = "Hi ${fb.senderName},\n\nThank you for reaching out via PrintEasy Feedback. We have replied directly inside the app — please open PrintEasy → Support to view our response.\n\nWarm regards,\nPrintEasy Founder Team",
                        htmlBody = "<p>Hi ${fb.senderName},</p><p>We have replied directly inside PrintEasy.</p>",
                    ),
                )
            },
        )
    }

    if (showProfileDialog) {
        AccountProfileDialog(
            displayName = userDisplayName.ifBlank { "Print Easy Founder" },
            email = userEmail,
            roleLabel = "Founder · Platform Admin",
            darkStyle = isDarkTheme,
            onDismiss = { showProfileDialog = false },
            onSwitchToCustomer = onExitToCustomer,
            onSignOut = onSignOut,
        )
    }

    if (showAnalystAi) {
        RoleAiAssistantSheet(
            role = AiRoleScope.FOUNDER,
            darkTheme = isDarkTheme,
            onAsk = { q ->
                founderAi.ask(
                    FounderAiContext(
                        publicShops = directoryShops,
                        subscriptionRequests = subRequests,
                        disputes = disputes,
                        wallets = wallets,
                        config = cloudCfg,
                        activeAnnouncementsCount = announcements.size,
                    ),
                    q,
                )
            },
            onUseDraft = { draft ->
                annBody = draft
                activeTab = FounderTab.BROADCASTS
                showAnalystAi = false
                toast("Copied draft into Alerts composer.")
            },
            onDismiss = { showAnalystAi = false },
        )
    }
}
