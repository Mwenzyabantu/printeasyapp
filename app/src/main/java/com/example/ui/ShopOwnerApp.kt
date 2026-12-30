package com.example.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppRole
import com.example.data.RoleStore
import com.example.data.ShopStaffPrivilege
import com.example.data.StaffModeStore
import com.example.data.StaffPrivilegeStore
import com.example.data.SupplyReminderStore
import com.example.domain.OrderNotifier
import com.example.domain.OrderStatus
import com.example.domain.SubscriptionReminderHelper
import com.example.firebase.AiCopilotManager
import com.example.firebase.AiRoleScope
import com.example.firebase.AuthScreen
import com.example.firebase.OwnerAiContext
import com.example.firebase.StaffJoinRequestDto
import com.example.firebase.StaffMemberDto
import com.example.firebase.signOutGoogleAndFirebase
import com.example.server.ServerStatus
import com.example.ui.components.AccountProfileDialog
import com.example.ui.components.CopilotMiniBanner
import com.example.ui.components.FounderFeedbackSheet
import com.example.ui.components.RoleAiAssistantSheet
import com.example.ui.screens.CounterServerScreen
import com.example.ui.screens.CustomerHomeScreen
import com.example.ui.screens.FileManagerScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.FounderConsoleScreen
import com.example.ui.screens.MyShopScreen
import com.example.ui.screens.OpsHubTab
import com.example.ui.screens.OrdersQueueScreen
import com.example.ui.screens.ShopOnboardingScreen
import com.example.ui.screens.ShopOpsHubSheet
import com.example.ui.theme.LocalStatusColors
import com.example.viewmodel.ShopOwnerViewModel
import com.example.viewmodel.ShopTab
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopOwnerApp(viewModel: ShopOwnerViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { FirebaseAuth.getInstance() }
    var currentUid by remember { mutableStateOf(auth.currentUser?.uid) }
    var activeRole by remember { mutableStateOf(RoleStore.load(context)) }
    var openBusinessSetup by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            if (firebaseAuth.currentUser == null) {
                currentUid = null
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    val performSignOut: () -> Unit = {
        scope.launch {
            signOutGoogleAndFirebase(context)
            RoleStore.clear(context)
            openBusinessSetup = false
            activeRole = AppRole.CUSTOMER
            currentUid = null
        }
    }

    val switchRole: (AppRole, Boolean) -> Unit = { newRole, startSetup ->
        RoleStore.save(context, newRole)
        openBusinessSetup = startSetup
        activeRole = newRole
    }

    if (currentUid == null) {
        AuthScreen(
            onSignedIn = { uid, role, startSetup ->
                RoleStore.save(context, role)
                openBusinessSetup = startSetup
                activeRole = role
                currentUid = uid
            },
        )
        return
    }

    val isFounderAllowed = RoleStore.isAuthorizedFounder(auth.currentUser?.email) || RoleStore.isApprovedFounderSession(context)
    val resolvedRole = if (activeRole == AppRole.FOUNDER && !isFounderAllowed) {
        AppRole.CUSTOMER
    } else {
        activeRole
    }

    key(currentUid, resolvedRole) {
        when (resolvedRole) {
            AppRole.CUSTOMER -> {
                val state by viewModel.state.collectAsStateWithLifecycle()
                CustomerHomeScreen(
                    state = state,
                    onFetchPublicShops = { viewModel.fetchPublicShops() },
                    onFetchShopReviews = { shopId -> viewModel.fetchShopReviews(shopId) },
                    onSubmitShopReview = { shopId, rating, vote, comment ->
                        viewModel.submitShopReview(shopId, rating, vote, comment)
                    },
                    onSubmitCustomerOrder = { shop, customerName, fileName, bwPages, colorPages, copies, finishing, deliveryMethod, deliveryAddress, paymentMethod, note, pickedUris, colorMode, onDone ->
                        viewModel.submitCustomerRemoteOrder(
                            targetShop = shop,
                            customerName = customerName,
                            fileName = fileName,
                            bwPages = bwPages,
                            colorPages = colorPages,
                            copies = copies,
                            finishing = finishing,
                            deliveryMethod = deliveryMethod,
                            deliveryAddress = deliveryAddress,
                            paymentMethod = paymentMethod,
                            note = note,
                            pickedUris = pickedUris,
                            colorMode = colorMode,
                            onCreated = onDone,
                        )
                    },
                    onFindRemoteOrderByCode = { shopIds, code ->
                        viewModel.findCustomerRemoteOrderByCode(shopIds, code)
                    },
                    onFetchCustomerRemoteOrders = { shopIds ->
                        viewModel.fetchCustomerRemoteOrders(shopIds)
                    },
                    onObserveOrderMessages = { orderId ->
                        viewModel.observeMessages(orderId)
                    },
                    onListenOrderMessagesSynced = { order ->
                        viewModel.listenOrderMessagesSynced(order, isOwnerRole = false)
                    },
                    onSyncLanOrderMessages = { order, lanUrl ->
                        viewModel.syncLanOrderMessagesOnce(order, lanUrl)
                    },
                    onSendOrderMessage = { orderId, text, senderName, shopPublicId, lanUrl ->
                        viewModel.sendMessage(
                            orderId = orderId,
                            text = text,
                            senderRole = "customer",
                            senderNameOverride = senderName,
                            targetShopPublicId = shopPublicId,
                            lanUrl = lanUrl,
                        )
                    },
                    onCancelOrder = { orderId, shopPublicId, lanUrl, onDone ->
                        viewModel.cancelOrder(
                            orderId = orderId,
                            asCustomer = true,
                            customerShopPublicId = shopPublicId,
                            lanUrl = lanUrl,
                            onDone = onDone,
                        )
                    },
                    customerAi = viewModel.customerAi,
                    platformCloud = viewModel.platformCloud,
                    onSwitchToShopOwner = { startSetup -> switchRole(AppRole.SHOP_OWNER, startSetup) },
                    onSignOut = performSignOut,
                )
            }
            AppRole.FOUNDER -> {
                val state by viewModel.state.collectAsStateWithLifecycle()
                FounderConsoleScreen(
                    state = state,
                    platformCloud = viewModel.platformCloud,
                    founderAi = viewModel.founderAi,
                    onFetchPublicShops = { viewModel.fetchPublicShops() },
                    onSaveConfig = { cfg, onDone -> viewModel.updatePlatformConfig(cfg, onDone) },
                    onExitToCustomer = { switchRole(AppRole.CUSTOMER, false) },
                    onSignOut = performSignOut,
                )
            }
            AppRole.SHOP_OWNER, AppRole.SHOP_STAFF -> {
                AuthenticatedShopOwnerApp(
                    viewModel = viewModel,
                    isCloudStaffAccount = resolvedRole == AppRole.SHOP_STAFF,
                    initialForceOnboarding = openBusinessSetup && resolvedRole == AppRole.SHOP_OWNER,
                    onSwitchToCustomer = { switchRole(AppRole.CUSTOMER, false) },
                    onSignOut = {
                        RoleStore.clear(context)
                        openBusinessSetup = false
                        activeRole = AppRole.CUSTOMER
                        currentUid = null
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShopOwnerApp(
    viewModel: ShopOwnerViewModel,
    isCloudStaffAccount: Boolean = false,
    initialForceOnboarding: Boolean = false,
    onSwitchToCustomer: () -> Unit = {},
    onSignOut: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentTab by rememberSaveable { mutableStateOf(ShopTab.ORDERS) }
    var forceOnboarding by rememberSaveable { mutableStateOf(initialForceOnboarding) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showOwnerAi by remember { mutableStateOf(false) }
    var showFeedbackSheet by remember { mutableStateOf(false) }
    var showOpsHub by remember { mutableStateOf(false) }
    var opsHubInitialTab by remember { mutableStateOf(OpsHubTab.PLANS) }
    var showUnlockDialog by remember { mutableStateOf(false) }
    var unlockPinInput by remember { mutableStateOf("") }
    var showUnlockPin by remember { mutableStateOf(false) }
    var dismissedAnnouncementId by remember { mutableStateOf<String?>(null) }
    var subBannerTick by remember { mutableStateOf(0) }
    var staffPrivilegeTick by remember { mutableIntStateOf(0) }
    var ownerSubExpiresAtMillis by remember { mutableStateOf(0L) }
    var ownerSubStatus by remember { mutableStateOf("trial") }
    var ownerSubPlan by remember { mutableStateOf("trial") }

    // Deep-link target from PrintEasy Copilot into OrdersQueueScreen
    var focusOrderId by remember { mutableStateOf<String?>(null) }
    var focusOpenFile by remember { mutableStateOf(false) }
    var focusHistory by remember { mutableStateOf(false) }

    // Unsaved changes guard for My Shop tab
    var dirtyFields by remember { mutableStateOf<List<String>>(emptyList()) }
    var dirtySaveAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var dirtyDiscardAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingTabAfterLeave by remember { mutableStateOf<ShopTab?>(null) }

    // Incoming staff join requests & active staff members (Owner only)
    var incomingStaffRequests by remember { mutableStateOf<List<StaffJoinRequestDto>>(emptyList()) }
    var staffMembers by remember { mutableStateOf<List<StaffMemberDto>>(emptyList()) }
    var notifiedStaffReqIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showSupplyReminderBanner by remember { mutableStateOf(false) }

    val showMessage: (String) -> Unit = { msg ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            showMessage("Server running — enable notifications to see live status.")
        }
        viewModel.startServer()
    }

    val handleToggleServer: () -> Unit = {
        val status = state.server.status
        if (status == ServerStatus.ONLINE || status == ServerStatus.STARTING) {
            viewModel.stopServer()
            showMessage("Offline counter server stopped.")
        } else {
            val needsNotif = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            if (needsNotif) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.startServer()
            }
        }
    }

    if (!state.loaded || state.shop == null) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        return
    }

    val shop = state.shop!!
    val isRestrictedStaff = isCloudStaffAccount || state.staffModeLocked
    val ownerShopPublicId = remember(shop.id, isCloudStaffAccount) {
        if (isCloudStaffAccount) RoleStore.loadStaffShopId(context) else viewModel.publicShopIdForOwner(shop.id).orEmpty()
    }

    val refreshStaffData: () -> Unit = {
        if (!isCloudStaffAccount && ownerShopPublicId.isNotBlank()) {
            scope.launch {
                viewModel.platformCloud.fetchIncomingStaffRequests(ownerShopPublicId).onSuccess { list ->
                    incomingStaffRequests = list
                    list.filter { it.status == "pending" && it.id !in notifiedStaffReqIds }.forEach { req ->
                        notifiedStaffReqIds = notifiedStaffReqIds + req.id
                        OrderNotifier.notifyStaffRequest(context, req.requesterName, shop.name)
                    }
                }
                viewModel.platformCloud.fetchShopStaffMembers(ownerShopPublicId).onSuccess { staffMembers = it }
            }
        }
    }

    LaunchedEffect(ownerShopPublicId, isRestrictedStaff) {
        if (!isRestrictedStaff) {
            refreshStaffData()
            viewModel.fetchPublicShops().onSuccess { list ->
                val mine = list.firstOrNull { it.id == ownerShopPublicId || it.shopCode == shop.shopCode }
                if (mine != null) {
                    ownerSubExpiresAtMillis = mine.subscriptionExpiresAtMillis
                    ownerSubStatus = mine.subscriptionStatus
                    ownerSubPlan = mine.planKey
                }
            }
            if (SupplyReminderStore.isDueNow(context)) {
                showSupplyReminderBanner = true
                OrderNotifier.notifySupplyReminder(context, shop.name)
            }
            while (true) {
                delay(30_000L)
                refreshStaffData()
            }
        }
    }

    val handleReviewStaffRequest: (StaffJoinRequestDto, Boolean) -> Unit = { req, approve ->
        scope.launch {
            viewModel.platformCloud.reviewStaffJoinRequest(req, approve)
                .onSuccess {
                    refreshStaffData()
                    if (approve) {
                        val res = snackbarHostState.showSnackbar(
                            message = "${req.requesterName} joined ${shop.name}!",
                            actionLabel = if (req.requesterEmail.isNotBlank()) "Email Notice" else null,
                            duration = SnackbarDuration.Long,
                        )
                        if (res == SnackbarResult.ActionPerformed && req.requesterEmail.isNotBlank()) {
                            val mailIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${req.requesterEmail}")).apply {
                                putExtra(Intent.EXTRA_SUBJECT, "Approved on ${shop.name} (PrintEasy)")
                                putExtra(Intent.EXTRA_TEXT, "Hi ${req.requesterName},\n\nYour staff access request for ${shop.name} has been accepted! Open PrintEasy, pick Log in as Shop → Staff Member, and sign in with this email.")
                            }
                            runCatching { context.startActivity(mailIntent) }.onFailure { showMessage("No email app found.") }
                        }
                    } else {
                        showMessage("Rejected request from ${req.requesterName}.")
                    }
                }
                .onFailure { showMessage("Failed: ${it.message}") }
        }
    }

    val requestTabChange: (ShopTab) -> Unit = { target ->
        if (target != currentTab) {
            if (currentTab == ShopTab.SHOP && dirtyFields.isNotEmpty()) {
                pendingTabAfterLeave = target
            } else {
                currentTab = target
            }
        }
    }

    if (!isCloudStaffAccount && (!shop.onboardingCompleted || forceOnboarding)) {
        BackHandler(enabled = forceOnboarding) {
            forceOnboarding = false
        }
        ShopOnboardingScreen(
            existingShop = shop,
            aiAssistant = viewModel.aiAssistant,
            onComplete = { updated ->
                viewModel.saveShop(updated) {
                    forceOnboarding = false
                    showMessage("Welcome, ${updated.name}!")
                }
            },
            onMessage = showMessage,
        )
        return
    }

    // Back from secondary tabs returns to Orders Queue (honoring unsaved changes guard on My Shop)
    BackHandler(enabled = currentTab != ShopTab.ORDERS) {
        requestTabChange(ShopTab.ORDERS)
    }

    val pendingOrderCount = remember(state.orders) {
        state.orders.count { it.status == OrderStatus.REQUESTED.key || it.status == OrderStatus.QUOTED.key }
    }
    val statusColors = LocalStatusColors.current
    val isServerOnline = state.server.status == ServerStatus.ONLINE

    val staffPrivileges = remember(staffPrivilegeTick) { StaffPrivilegeStore.load(context) }
    val visibleTabs = remember(isRestrictedStaff, staffPrivileges) {
        if (!isRestrictedStaff) {
            ShopTab.entries
        } else {
            ShopTab.entries.filter { tab ->
                when (tab) {
                    ShopTab.ORDERS -> staffPrivileges.has(ShopStaffPrivilege.VIEW_ORDERS)
                    ShopTab.FILES -> staffPrivileges.has(ShopStaffPrivilege.FILE_MANAGER)
                    ShopTab.COUNTER -> staffPrivileges.has(ShopStaffPrivilege.COUNTER_LAN)
                    ShopTab.FINANCE -> staffPrivileges.has(ShopStaffPrivilege.FINANCE)
                    ShopTab.SHOP -> staffPrivileges.has(ShopStaffPrivilege.SHOP_SETTINGS)
                }
            }.ifEmpty { listOf(ShopTab.ORDERS) }
        }
    }
    if (isRestrictedStaff && currentTab !in visibleTabs) currentTab = visibleTabs.first()

    val lowStockCount = remember(state.supplies) { state.supplies.count { it.quantity <= it.lowThreshold } }
    val pendingStaffReq = remember(incomingStaffRequests) { incomingStaffRequests.firstOrNull { it.status == "pending" } }
    val activeShopAnnouncement = remember(state.announcements, dismissedAnnouncementId) {
        state.announcements.firstOrNull { (it.audience == "all" || it.audience == "shops") && it.id != dismissedAnnouncementId }
    }
    val displayShopName = if (isCloudStaffAccount) RoleStore.loadStaffShopName(context).ifBlank { shop.name } else shop.name

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    title = {
                        Column {
                            Text(
                                text = currentTab.label,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = if (isRestrictedStaff) "$displayShopName · Staff" else displayShopName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isRestrictedStaff) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        Surface(
                            onClick = { requestTabChange(ShopTab.COUNTER) },
                            shape = CircleShape,
                            color = if (isServerOnline) statusColors.onlineContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.padding(end = 4.dp).testTag("server_status_pill"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isServerOnline) statusColors.online else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(8.dp),
                                ) {}
                                Text(
                                    text = if (isServerOnline) "LAN Live" else "LAN Off",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isServerOnline) statusColors.onOnlineContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        // PrintEasy Copilot available to both Owner and Staff (strictly isolated per role!)
                        IconButton(
                            onClick = { showOwnerAi = true },
                            modifier = Modifier.testTag("owner_ai_button"),
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = "PrintEasy Copilot", tint = MaterialTheme.colorScheme.primary)
                        }
                        // Ops Hub (Staff sees Supplies only if permitted; Owner sees Plans + Supplies + Staff Privileges + Storage)
                        if (!isRestrictedStaff || staffPrivileges.has(ShopStaffPrivilege.SUPPLIES)) {
                            IconButton(
                                onClick = {
                                    opsHubInitialTab = if (isRestrictedStaff || lowStockCount > 0) OpsHubTab.SUPPLIES else OpsHubTab.PLANS
                                    showOpsHub = true
                                },
                                modifier = Modifier.testTag("owner_ops_hub_button"),
                            ) {
                                if (lowStockCount > 0) {
                                    BadgedBox(badge = { Badge { Text(lowStockCount.toString()) } }) {
                                        Icon(Icons.Rounded.Inventory2, contentDescription = "Supplies & hub")
                                    }
                                } else {
                                    Icon(Icons.Rounded.Inventory2, contentDescription = "Operations hub")
                                }
                            }
                        }
                        if (!isRestrictedStaff) {
                            IconButton(
                                onClick = { showProfileDialog = true },
                                modifier = Modifier.testTag("owner_profile_button"),
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = "Profile and settings")
                            }
                        } else if (state.staffModeLocked) {
                            IconButton(
                                onClick = { unlockPinInput = ""; showUnlockPin = false; showUnlockDialog = true },
                                modifier = Modifier.testTag("staff_unlock_button"),
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = "Unlock owner mode", tint = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    scope.launch {
                                        signOutGoogleAndFirebase(context)
                                        onSignOut()
                                    }
                                },
                                modifier = Modifier.testTag("staff_sign_out_button"),
                            ) {
                                Icon(Icons.Rounded.Person, contentDescription = "Staff account sign out")
                            }
                        }
                        IconButton(
                            onClick = {
                                viewModel.refreshAddresses()
                                viewModel.refreshCloudPlatformData()
                                if (!isRestrictedStaff) refreshStaffData()
                                showMessage("Refreshed network & cloud status.")
                            },
                            modifier = Modifier.testTag("refresh_network_button"),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh network IP")
                        }
                    },
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        visibleTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { requestTabChange(tab) },
                                icon = { TabIcon(tab, pendingOrderCount) },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        visibleTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { requestTabChange(tab) },
                                icon = { TabIcon(tab, pendingOrderCount) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    // Persistent minimized PrintEasy Copilot banner (Owner / Staff)
                    CopilotMiniBanner(
                        role = if (isRestrictedStaff) AiRoleScope.STAFF else AiRoleScope.SHOP_OWNER,
                        darkTheme = false,
                        onExpand = {
                            AiCopilotManager.open(context, if (isRestrictedStaff) AiRoleScope.STAFF else AiRoleScope.SHOP_OWNER)
                            showOwnerAi = true
                        },
                        onDismissBanner = {
                            AiCopilotManager.close(context, if (isRestrictedStaff) AiRoleScope.STAFF else AiRoleScope.SHOP_OWNER)
                        },
                    )

                    // Escalating Subscription Expiry Banner (dismissible before deadline, STICKY once expired)
                    if (!isRestrictedStaff) {
                        val subBanner = remember(shop.id, shop.name, ownerSubPlan, ownerSubExpiresAtMillis, ownerSubStatus, subBannerTick) {
                            SubscriptionReminderHelper.computeBannerState(
                                context = context,
                                shopId = shop.id,
                                shopName = shop.name,
                                planKey = ownerSubPlan,
                                expiresAtMillis = ownerSubExpiresAtMillis,
                                status = ownerSubStatus,
                            )
                        }
                        if (subBanner != null) {
                            val bannerColor = when (subBanner.severity) {
                                "expired" -> MaterialTheme.colorScheme.error
                                "warning" -> Color(0xFFD97706)
                                else -> MaterialTheme.colorScheme.primary
                            }
                            Surface(
                                color = bannerColor.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, bannerColor),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                    .testTag("subscription_expiry_banner"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(subBanner.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = bannerColor)
                                        Text(subBanner.message, style = MaterialTheme.typography.bodySmall)
                                    }
                                    TextButton(onClick = {
                                        opsHubInitialTab = OpsHubTab.PLANS
                                        showOpsHub = true
                                    }) { Text("Renew") }
                                    if (!subBanner.isSticky) {
                                        IconButton(onClick = {
                                            SubscriptionReminderHelper.dismissUntilNextCooldown(context, shop.id)
                                            subBannerTick++
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remind me later", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Persistent non-dismissible banner for incoming staff join request (Owner only)
                    if (!isRestrictedStaff && pendingStaffReq != null) {
                        Surface(
                            color = Color(0xFFF59E0B).copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                                .testTag("pending_staff_request_banner"),
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Badge, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text("Staff Join Request", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold)
                                        Text("${pendingStaffReq.requesterName} (${pendingStaffReq.requesterEmail}) wants to join your shop.", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = { handleReviewStaffRequest(pendingStaffReq, false) }, modifier = Modifier.weight(1f)) {
                                        Text("Reject")
                                    }
                                    Button(onClick = { handleReviewStaffRequest(pendingStaffReq, true) }, modifier = Modifier.weight(1f)) {
                                        Text("Accept")
                                    }
                                }
                            }
                        }
                    }

                    // Configurable Supply Stock-Check reminder banner
                    if (!isRestrictedStaff && showSupplyReminderBanner) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Text("Quick stock check: update paper & toner counts?", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    showSupplyReminderBanner = false
                                    opsHubInitialTab = OpsHubTab.SUPPLIES
                                    showOpsHub = true
                                }) { Text("Update") }
                                IconButton(onClick = {
                                    SupplyReminderStore.dismissForToday(context)
                                    showSupplyReminderBanner = false
                                }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Snooze reminder", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    if (activeShopAnnouncement != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Campaign, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(activeShopAnnouncement.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(activeShopAnnouncement.body, style = MaterialTheme.typography.bodySmall)
                                }
                                IconButton(onClick = { dismissedAnnouncementId = activeShopAnnouncement.id }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss announcement", modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (currentTab) {
                            ShopTab.ORDERS -> OrdersQueueScreen(
                                state = state,
                                viewModel = viewModel,
                                onMessage = showMessage,
                                focusOrderId = focusOrderId,
                                focusOpenFile = focusOpenFile,
                                focusHistory = focusHistory,
                                onFocusConsumed = {
                                    focusOrderId = null
                                    focusOpenFile = false
                                    focusHistory = false
                                },
                            )
                            ShopTab.FILES -> FileManagerScreen(
                                orders = state.orders,
                                bwRate = shop.priceBw,
                                colorRate = shop.priceColor,
                                allowDesktopSync = !isRestrictedStaff || staffPrivileges.has(ShopStaffPrivilege.DESKTOP_SYNC),
                                onSendToCopilot = { showOwnerAi = true },
                                onMessage = showMessage,
                            )
                            ShopTab.COUNTER -> CounterServerScreen(
                                state = state,
                                onToggleServer = handleToggleServer,
                                onMessage = showMessage,
                            )
                            ShopTab.FINANCE -> FinanceScreen(
                                state = state,
                                viewModel = viewModel,
                                onExportCsv = { fileName, csv -> shareCsvFile(context, fileName, csv, showMessage) },
                                onMessage = showMessage,
                            )
                            ShopTab.SHOP -> MyShopScreen(
                                state = state,
                                viewModel = viewModel,
                                onRerunOnboarding = { forceOnboarding = true },
                                onSignOut = {
                                    scope.launch {
                                        signOutGoogleAndFirebase(context)
                                        onSignOut()
                                    }
                                },
                                onMessage = showMessage,
                                onDirtyStateChanged = { fields, onSave, onDiscard ->
                                    dirtyFields = fields
                                    dirtySaveAction = onSave
                                    dirtyDiscardAction = onDiscard
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    // Unsaved Changes confirmation dialog when leaving My Shop tab (including accidental map taps!)
    pendingTabAfterLeave?.let { targetTab ->
        AlertDialog(
            onDismissRequest = { pendingTabAfterLeave = null },
            title = { Text("Save your changes?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("You changed the following in My Shop:", style = MaterialTheme.typography.bodySmall)
                    dirtyFields.forEach { field ->
                        Text("• $field", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    dirtySaveAction?.invoke()
                    dirtyFields = emptyList()
                    currentTab = targetTab
                    pendingTabAfterLeave = null
                }) { Text("Save Changes") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        dirtyDiscardAction?.invoke()
                        dirtyFields = emptyList()
                        currentTab = targetTab
                        pendingTabAfterLeave = null
                    }) { Text("Discard") }
                    TextButton(onClick = { pendingTabAfterLeave = null }) { Text("Keep Editing") }
                }
            },
        )
    }

    if (showOwnerAi) {
        val aiRole = if (isRestrictedStaff) AiRoleScope.STAFF else AiRoleScope.SHOP_OWNER
        RoleAiAssistantSheet(
            role = aiRole,
            onAsk = { q ->
                if (isRestrictedStaff) {
                    viewModel.ownerAi.askAsStaff(
                        shop = shop,
                        orders = state.orders,
                        supplies = state.supplies,
                        question = q,
                    )
                } else {
                    viewModel.ownerAi.ask(
                        OwnerAiContext(
                            hostShop = shop,
                            orders = state.orders,
                            expenses = state.expenses,
                            cashSales = state.cashSales,
                            supplies = state.supplies,
                        ),
                        q,
                    )
                }
            },
            onNavigateLink = { link ->
                showOwnerAi = false
                when (link.type) {
                    "history" -> {
                        focusHistory = true
                        currentTab = ShopTab.ORDERS
                    }
                    "order" -> {
                        focusOrderId = link.id
                        focusOpenFile = false
                        currentTab = ShopTab.ORDERS
                    }
                    "file" -> {
                        focusOrderId = link.id
                        focusOpenFile = true
                        currentTab = ShopTab.ORDERS
                    }
                    "supplies" -> {
                        opsHubInitialTab = OpsHubTab.SUPPLIES
                        showOpsHub = true
                    }
                    "finance" -> {
                        if (!isRestrictedStaff || staffPrivileges.has(ShopStaffPrivilege.FINANCE)) {
                            currentTab = ShopTab.FINANCE
                        }
                    }
                }
            },
            onDismiss = { showOwnerAi = false },
        )
    }

    if (showOpsHub) {
        ShopOpsHubSheet(
            state = state,
            viewModel = viewModel,
            initialTab = opsHubInitialTab,
            staffOnlyMode = isRestrictedStaff,
            incomingStaffRequests = incomingStaffRequests,
            staffMembers = staffMembers,
            onReviewStaffRequest = handleReviewStaffRequest,
            onRemoveStaffMember = { member ->
                scope.launch {
                    viewModel.platformCloud.removeStaffMember(ownerShopPublicId, member.uid)
                        .onSuccess { showMessage("Removed ${member.displayName}"); refreshStaffData() }
                        .onFailure { showMessage("Failed: ${it.message}") }
                }
            },
            onPrivilegesChanged = { staffPrivilegeTick += 1 },
            onMessage = showMessage,
            onDismiss = { showOpsHub = false },
        )
    }

    if (showUnlockDialog) {
        AlertDialog(
            onDismissRequest = { showUnlockDialog = false },
            title = { Text("Unlock Owner Mode") },
            text = {
                OutlinedTextField(
                    value = unlockPinInput,
                    onValueChange = { unlockPinInput = it.filter(Char::isDigit).take(8) },
                    label = { Text("Enter Owner PIN") },
                    visualTransformation = if (showUnlockPin) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showUnlockPin = !showUnlockPin }) {
                            Icon(
                                if (showUnlockPin) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showUnlockPin) "Hide PIN" else "Show PIN",
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (StaffModeStore.unlockWithPin(context, unlockPinInput)) {
                        viewModel.setStaffModeLocked(false)
                        showUnlockDialog = false
                        showMessage("Owner mode unlocked.")
                    } else {
                        showMessage("Incorrect PIN.")
                    }
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showUnlockDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showProfileDialog) {
        val currentUser = remember { FirebaseAuth.getInstance().currentUser }
        AccountProfileDialog(
            displayName = currentUser?.displayName.orEmpty().ifBlank { shop.ownerName.ifBlank { shop.name } },
            email = currentUser?.email.orEmpty().ifBlank { shop.email },
            roleLabel = "Shop Owner",
            shopName = shop.name,
            shopCode = shop.shopCode,
            darkStyle = false,
            onDismiss = { showProfileDialog = false },
            onOpenSettings = { requestTabChange(ShopTab.SHOP) },
            onRefreshNetwork = {
                viewModel.refreshAddresses()
                showMessage("Refreshed network addresses.")
            },
            onOpenFeedback = { showFeedbackSheet = true },
            onSwitchToCustomer = onSwitchToCustomer,
            onSignOut = {
                scope.launch {
                    signOutGoogleAndFirebase(context)
                    onSignOut()
                }
            },
        )
    }

    if (showFeedbackSheet) {
        FounderFeedbackSheet(
            senderRole = "shop",
            shopName = shop.name,
            config = state.cloudConfig,
            platformCloud = viewModel.platformCloud,
            onDismiss = { showFeedbackSheet = false },
            onToast = showMessage,
        )
    }
}

@Composable
private fun TabIcon(tab: ShopTab, pendingCount: Int) {
    val icon = when (tab) {
        ShopTab.ORDERS -> Icons.Rounded.ListAlt
        ShopTab.FILES -> Icons.Rounded.Folder
        ShopTab.COUNTER -> Icons.Rounded.QrCode2
        ShopTab.FINANCE -> Icons.Rounded.AccountBalanceWallet
        ShopTab.SHOP -> Icons.Rounded.Storefront
    }
    if (tab == ShopTab.ORDERS && pendingCount > 0) {
        BadgedBox(badge = { Badge { Text(pendingCount.toString()) } }) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}

private fun shareCsvFile(context: Context, fileName: String, csv: String, onMessage: (String) -> Unit) {
    runCatching {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
        file.writeText(csv, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export $fileName"))
    }.onFailure {
        onMessage("Could not export report: ${it.message}")
    }
}
