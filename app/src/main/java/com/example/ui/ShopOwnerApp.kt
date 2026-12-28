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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AppRole
import com.example.data.RoleStore
import com.example.domain.OrderStatus
import com.example.server.ServerStatus
import com.example.ui.screens.CounterServerScreen
import com.example.ui.screens.CustomerHomeScreen
import com.example.ui.screens.FinanceScreen
import com.example.ui.screens.FounderConsoleScreen
import com.example.ui.screens.MyShopScreen
import com.example.ui.screens.OrdersQueueScreen
import com.example.ui.screens.ShopOnboardingScreen
import com.example.ui.theme.LocalStatusColors
import com.example.viewmodel.ShopOwnerViewModel
import com.example.viewmodel.ShopTab
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import com.example.firebase.AuthScreen
import com.example.firebase.signOutGoogleAndFirebase
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopOwnerApp(viewModel: ShopOwnerViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val auth = remember { FirebaseAuth.getInstance() }
    var currentUid by remember { mutableStateOf(auth.currentUser?.uid) }
    var activeRole by remember { mutableStateOf(RoleStore.load(context)) }
    var openBusinessSetup by rememberSaveable { mutableStateOf(false) }

    // Only react to sign-OUT here; sign-IN transitions go exclusively through AuthScreen.onSignedIn
    // so the selected role (Customer / Shop Owner / Founder) is always verified & applied first.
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

    val resolvedRole = if (activeRole == AppRole.FOUNDER && !RoleStore.isAuthorizedFounder(auth.currentUser?.email)) {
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
                    onSubmitCustomerOrder = { shop, customerName, fileName, bwPages, colorPages, copies, finishing, deliveryMethod, deliveryAddress, paymentMethod, note, pickedUri, onDone ->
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
                            pickedUri = pickedUri,
                            onCreated = onDone,
                        )
                    },
                    onSwitchToShopOwner = { startSetup -> switchRole(AppRole.SHOP_OWNER, startSetup) },
                    onSignOut = performSignOut,
                )
            }
            AppRole.FOUNDER -> {
                val state by viewModel.state.collectAsStateWithLifecycle()
                FounderConsoleScreen(
                    state = state,
                    onFetchPublicShops = { viewModel.fetchPublicShops() },
                    onSaveConfig = { cfg, onDone -> viewModel.updatePlatformConfig(cfg, onDone) },
                    onOpenShopOwner = { switchRole(AppRole.SHOP_OWNER, false) },
                    onExitToCustomer = { switchRole(AppRole.CUSTOMER, false) },
                    onSignOut = performSignOut,
                )
            }
            AppRole.SHOP_OWNER -> {
                AuthenticatedShopOwnerApp(
                    viewModel = viewModel,
                    initialForceOnboarding = openBusinessSetup,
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
    if (!shop.onboardingCompleted || forceOnboarding) {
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

    // Back from secondary tabs returns to Orders Queue
    BackHandler(enabled = currentTab != ShopTab.ORDERS) {
        currentTab = ShopTab.ORDERS
    }

    val pendingOrderCount = remember(state.orders) {
        state.orders.count { it.status == OrderStatus.REQUESTED.key || it.status == OrderStatus.QUOTED.key }
    }
    val statusColors = LocalStatusColors.current
    val isServerOnline = state.server.status == ServerStatus.ONLINE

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
                                text = shop.name,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    actions = {
                        // Subtle server live indicator pill
                        Surface(
                            onClick = { currentTab = ShopTab.COUNTER },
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
                        IconButton(
                            onClick = onSwitchToCustomer,
                            modifier = Modifier.testTag("switch_to_customer_button"),
                        ) {
                            Icon(Icons.Rounded.Person, contentDescription = "Switch to customer view")
                        }
                        IconButton(
                            onClick = {
                                viewModel.refreshAddresses()
                                showMessage("Refreshed network addresses.")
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
                        ShopTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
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
                        ShopTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { TabIcon(tab, pendingOrderCount) },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        ShopTab.ORDERS -> OrdersQueueScreen(
                            state = state,
                            viewModel = viewModel,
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
                            onExportCsv = { csv -> shareText(context, csv, "Export Cash Flow CSV") },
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
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: ShopTab, pendingCount: Int) {
    val icon = when (tab) {
        ShopTab.ORDERS -> Icons.Rounded.ListAlt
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

private fun copyToClipboard(context: Context, text: String, onMessage: (String) -> Unit) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText("Print Easy URL", text))
    onMessage("Copied: $text")
}

private fun shareText(context: Context, body: String, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, body)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

private fun openUrl(context: Context, url: String, onMessage: (String) -> Unit) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }.onFailure {
        onMessage("No browser available to open $url")
    }
}

private fun openSettings(context: Context, action: String, onMessage: (String) -> Unit) {
    val intent = Intent(action)
    runCatching { context.startActivity(intent) }.onFailure {
        runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }.onFailure {
            onMessage("Could not open device settings.")
        }
    }
}
