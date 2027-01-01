package com.printeasy.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowScope
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.printeasy.desktop.auth.DesktopAuthManager
import com.printeasy.desktop.auth.DesktopUserSession
import com.printeasy.desktop.copilot.CopilotNotificationEvent
import com.printeasy.desktop.copilot.CopilotSessionManager
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.data.DesktopDatabase
import com.printeasy.desktop.data.StaffMemberPrivilegeProfile
import com.printeasy.desktop.print.DetectedPrinter
import com.printeasy.desktop.print.WindowsPrintService
import com.printeasy.desktop.sync.DesktopAutoSyncEngine
import com.printeasy.desktop.sync.DesktopSyncServer
import com.printeasy.desktop.ui.AuditLogScreen
import com.printeasy.desktop.ui.CommandPaletteOverlay
import com.printeasy.desktop.ui.CopilotSidePanel
import com.printeasy.desktop.ui.CustomerPrintHomeScreen
import com.printeasy.desktop.ui.DashboardScreen
import com.printeasy.desktop.ui.DesktopFileManagerScreen
import com.printeasy.desktop.ui.DesktopLoginScreen
import com.printeasy.desktop.ui.DesktopPreferences
import com.printeasy.desktop.ui.DesktopSidebar
import com.printeasy.desktop.ui.DesktopSyncScreen
import com.printeasy.desktop.ui.DesktopTab
import com.printeasy.desktop.ui.DesktopUiPrefs
import com.printeasy.desktop.ui.DocumentStudioScreen
import com.printeasy.desktop.ui.FounderOverviewScreen
import com.printeasy.desktop.ui.OrdersQueueScreen
import com.printeasy.desktop.ui.PrintEasyDesktopTheme
import com.printeasy.desktop.ui.PrintEasyTheme
import com.printeasy.desktop.ui.PrintEasyWindowTitleBar
import com.printeasy.desktop.ui.PrintersScreen
import com.printeasy.desktop.ui.SettingsScreen
import com.printeasy.desktop.ui.StaffAccessScreen
import com.printeasy.desktop.ui.ThemePreference
import com.printeasy.desktop.ui.loadPrintEasyIconPainter
import com.printeasy.desktop.ui.loadPrintEasyImageBitmap
import java.awt.Desktop
import java.awt.Dimension
import java.io.File
import java.util.Locale

fun main() = application {
    val db = remember { DesktopDatabase() }
    var uiPrefs by remember { mutableStateOf(DesktopPreferences.load()) }
    var userSession by remember { mutableStateOf(DesktopAuthManager.loadSession()) }

    val manager = remember {
        CopilotSessionManager(
            defaultBwRateZmw = uiPrefs.bwRateZmw,
            defaultColorRateZmw = uiPrefs.colorRateZmw,
            defaultBwPrinterName = uiPrefs.defaultBwPrinterName.takeIf { it.isNotBlank() },
            defaultColorPrinterName = uiPrefs.defaultColorPrinterName.takeIf { it.isNotBlank() },
            defaultMode = uiPrefs.defaultCopilotMode,
            defaultSafetyCaps = uiPrefs.safetyCaps(),
            defaultCustomPermissions = if (uiPrefs.hasCustomCopilotPermissions) uiPrefs.defaultCopilotPermissions else null,
        )
    }

    var dataRefreshTick by remember { mutableIntStateOf(0) }
    val syncServer = remember {
        DesktopSyncServer(db = db, onDataChanged = { dataRefreshTick += 1 })
    }

    LaunchedEffect(Unit) {
        if (db.listStaffProfiles().isEmpty()) {
            db.saveStaffProfile(
                StaffMemberPrivilegeProfile(
                    staffId = "default_staff",
                    displayName = "Counter Staff",
                    email = "staff@shop.local",
                ),
            )
        }
        if (uiPrefs.autoStartLanSync) {
            runCatching { syncServer.start() }
        }
    }
    LaunchedEffect(userSession?.email) {
        DesktopAutoSyncEngine.updateAccountAndNetwork(
            email = userSession?.email,
            hostName = syncServer.hostName,
            lanUrl = syncServer.pairingUrl(),
            httpPort = 8090,
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            DesktopAutoSyncEngine.stop()
            runCatching { syncServer.stop() }
        }
    }

    val systemDark = remember { DesktopPreferences.detectSystemDarkTheme() }
    val resolvedDarkTheme = when (uiPrefs.themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    var commandPaletteOpen by remember { mutableStateOf(false) }

    val updatePrefs: (DesktopUiPrefs) -> Unit = { next ->
        uiPrefs = next
        DesktopPreferences.save(next)
        manager.updateDailyDefaults(
            bwRateZmw = next.bwRateZmw,
            colorRateZmw = next.colorRateZmw,
            bwPrinterName = next.defaultBwPrinterName,
            colorPrinterName = next.defaultColorPrinterName,
            mode = next.defaultCopilotMode,
            safetyCaps = next.safetyCaps(),
            customPermissions = if (next.hasCustomCopilotPermissions) next.defaultCopilotPermissions else null,
        )
    }

    val windowState = rememberWindowState(width = 1280.dp, height = 800.dp)
    val iconPainter = remember { loadPrintEasyIconPainter() }
    val logoBitmap = remember { loadPrintEasyImageBitmap() }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Print Easy",
        icon = iconPainter,
        state = windowState,
        undecorated = true,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown && userSession != null) {
                when {
                    (ev.isCtrlPressed || ev.isMetaPressed) && ev.key == Key.K -> {
                        commandPaletteOpen = !commandPaletteOpen
                        true
                    }
                    (ev.isCtrlPressed || ev.isMetaPressed) && ev.key == Key.I -> {
                        updatePrefs(uiPrefs.copy(copilotDockOpen = !uiPrefs.copilotDockOpen))
                        true
                    }
                    ev.key == Key.Escape && commandPaletteOpen -> {
                        commandPaletteOpen = false
                        true
                    }
                    else -> false
                }
            } else false
        },
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(960, 640)
        }
        PrintEasyDesktopTheme(darkTheme = resolvedDarkTheme) {
            val isMaximized = windowState.placement == WindowPlacement.Maximized
            val activeUser = userSession
            if (activeUser == null) {
                DesktopLoginScreen(
                    logoBitmap = logoBitmap,
                    isMaximized = isMaximized,
                    onMinimize = { windowState.isMinimized = true },
                    onToggleMaximize = {
                        windowState.placement = if (isMaximized) WindowPlacement.Floating else WindowPlacement.Maximized
                    },
                    onClose = ::exitApplication,
                    onSignedIn = { signedIn ->
                        userSession = signedIn
                        // Seed a clean starter chat for the active role if none exists
                        if (manager.sessions.value.none { it.role == signedIn.role }) {
                            manager.createSession(role = signedIn.role, title = "Chat 1")
                        }
                    },
                )
            } else {
                PrintEasyDesktopApp(
                    windowState = windowState,
                    logoBitmap = logoBitmap,
                    userSession = activeUser,
                    db = db,
                    syncServer = syncServer,
                    manager = manager,
                    uiPrefs = uiPrefs,
                    onUpdatePrefs = updatePrefs,
                    dataRefreshTick = dataRefreshTick,
                    onRefreshData = { dataRefreshTick += 1 },
                    commandPaletteOpen = commandPaletteOpen,
                    onSetCommandPaletteOpen = { commandPaletteOpen = it },
                    onSignOut = {
                        DesktopAuthManager.signOut()
                        commandPaletteOpen = false
                        userSession = null
                    },
                    onExitApp = ::exitApplication,
                )
            }
        }
    }
}

@Composable
private fun WindowScope.PrintEasyDesktopApp(
    windowState: WindowState,
    logoBitmap: ImageBitmap?,
    userSession: DesktopUserSession,
    db: DesktopDatabase,
    syncServer: DesktopSyncServer,
    manager: CopilotSessionManager,
    uiPrefs: DesktopUiPrefs,
    onUpdatePrefs: (DesktopUiPrefs) -> Unit,
    dataRefreshTick: Int,
    onRefreshData: () -> Unit,
    commandPaletteOpen: Boolean,
    onSetCommandPaletteOpen: (Boolean) -> Unit,
    onSignOut: () -> Unit,
    onExitApp: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val currentRole = userSession.role
    val sessions by manager.sessions.collectAsState()
    val activeSessionId by manager.activeSessionId.collectAsState()
    val auditLog by manager.auditLog.collectAsState()
    val isServerRunning by syncServer.running.collectAsState()

    val visibleTabs = remember(currentRole) {
        when (currentRole) {
            DesktopRole.SHOP_OWNER -> listOf(
                DesktopTab.DASHBOARD,
                DesktopTab.QUEUE,
                DesktopTab.STUDIO,
                DesktopTab.FILES,
                DesktopTab.SYNC,
                DesktopTab.STAFF,
                DesktopTab.SETTINGS,
            )
            DesktopRole.STAFF -> listOf(
                DesktopTab.QUEUE,
                DesktopTab.STUDIO,
                DesktopTab.FILES,
                DesktopTab.SYNC,
                DesktopTab.SETTINGS,
            )
            DesktopRole.CUSTOMER -> listOf(
                DesktopTab.CUSTOMER_PRINT,
                DesktopTab.QUEUE,
                DesktopTab.FILES,
                DesktopTab.SETTINGS,
            )
            DesktopRole.FOUNDER -> listOf(
                DesktopTab.FOUNDER_OVERVIEW,
                DesktopTab.AUDIT,
                DesktopTab.SETTINGS,
            )
        }
    }

    var selectedTab by remember(currentRole) { mutableStateOf(visibleTabs.first()) }
    var printers by remember { mutableStateOf<List<DetectedPrinter>>(emptyList()) }
    var activeToast by remember { mutableStateOf<CopilotNotificationEvent?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var studioFilePath by remember { mutableStateOf<String?>(null) }

    val files = remember(dataRefreshTick) { db.listFiles() }
    val orders = remember(dataRefreshTick) { db.listOrders() }
    val pairedDevices = remember(dataRefreshTick) { db.listPairedDevices() }
    val staffProfiles = remember(dataRefreshTick) { db.listStaffProfiles() }

    val activeOrdersCount = remember(orders) {
        orders.count { it.status.lowercase(Locale.ROOT) !in setOf("completed", "cancelled") }
    }
    val copilotNeedsAttention = remember(sessions) {
        sessions.any { it.unreadCount > 0 || it.pendingApproval != null }
    }

    LaunchedEffect(currentRole) {
        if (sessions.none { it.role == currentRole }) {
            manager.createSession(role = currentRole, title = "Chat 1")
        }
    }
    LaunchedEffect(Unit) {
        printers = runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList())
    }
    LaunchedEffect(manager) {
        manager.notifications.collect { event ->
            if (!uiPrefs.copilotDockOpen || event.isApprovalNeeded) {
                activeToast = event
            }
        }
    }

    if (selectedTab !in visibleTabs) selectedTab = visibleTabs.first()

    val openStorageFolder = {
        runCatching { Desktop.getDesktop().open(db.storageDir) }
            .onFailure { statusBanner = "Could not open folder: ${db.storageDir.absolutePath}" }
        Unit
    }
    val openCopilotWithFile: (String?) -> Unit = { path ->
        val existing = sessions.firstOrNull { it.role == currentRole }
            ?: manager.createSession(role = currentRole, title = "Chat 1")
        if (!path.isNullOrBlank()) manager.attachFile(existing.id, path)
        manager.openSessionFromNotification(existing.id)
        onUpdatePrefs(uiPrefs.copy(copilotDockOpen = true))
    }
    val openFileInStudio: (String) -> Unit = { path ->
        studioFilePath = path
        if (DesktopTab.STUDIO in visibleTabs) {
            selectedTab = DesktopTab.STUDIO
        } else {
            // Customers print cleanly via Studio view even if not listed in top-level nav
            selectedTab = DesktopTab.STUDIO
        }
    }
    val effectiveDefaultPrinterLabel = remember(uiPrefs.defaultBwPrinterName, printers) {
        uiPrefs.defaultBwPrinterName.takeIf { it.isNotBlank() }
            ?: printers.firstOrNull { it.isDefault }?.name
            ?: printers.firstOrNull()?.name
            ?: "System default"
    }

    val isMaximized = windowState.placement == WindowPlacement.Maximized

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = t.appCanvas,
            border = if (isMaximized) null else BorderStroke(1.dp, t.borderStrong.copy(alpha = 0.65f)),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Ultra-clean ChatGPT/VS Code-inspired title bar (no noisy status bar!)
                PrintEasyWindowTitleBar(
                    logoBitmap = logoBitmap,
                    activeTabLabel = selectedTab.label,
                    userSession = userSession,
                    copilotDockOpen = uiPrefs.copilotDockOpen,
                    copilotNeedsAttention = copilotNeedsAttention,
                    onToggleSidebar = { onUpdatePrefs(uiPrefs.copy(sidebarCollapsed = !uiPrefs.sidebarCollapsed)) },
                    onToggleCopilotDock = { onUpdatePrefs(uiPrefs.copy(copilotDockOpen = !uiPrefs.copilotDockOpen)) },
                    onOpenSettings = { selectedTab = DesktopTab.SETTINGS },
                    onSignOut = onSignOut,
                    isMaximized = isMaximized,
                    onMinimize = { windowState.isMinimized = true },
                    onToggleMaximize = {
                        windowState.placement = if (isMaximized) WindowPlacement.Floating else WindowPlacement.Maximized
                    },
                    onClose = onExitApp,
                )
                HorizontalDivider(color = t.hairline)

                // Body Row: Slim Sidebar | Main Workspace | Collapsible Right Copilot Side Panel
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    DesktopSidebar(
                        visibleTabs = visibleTabs,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        collapsed = uiPrefs.sidebarCollapsed,
                        ordersBadgeCount = if (currentRole == DesktopRole.CUSTOMER) 0 else activeOrdersCount,
                    )

                    Column(modifier = Modifier.weight(1f).fillMaxHeight().background(t.appCanvas)) {
                        statusBanner?.let { msg ->
                            Surface(color = t.brandSoft, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(msg, style = MaterialTheme.typography.bodySmall, color = t.brand, modifier = Modifier.weight(1f))
                                    TextButton(onClick = { statusBanner = null }) { Text("Dismiss", color = t.brand) }
                                }
                            }
                            HorizontalDivider(color = t.brand.copy(alpha = 0.2f))
                        }

                        activeToast?.let { toast ->
                            Surface(
                                color = if (toast.isApprovalNeeded) t.dangerSoft else t.purpleSoft,
                                modifier = Modifier.fillMaxWidth().clickable {
                                    manager.openSessionFromNotification(toast.sessionId)
                                    onUpdatePrefs(uiPrefs.copy(copilotDockOpen = true))
                                    activeToast = null
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (toast.isApprovalNeeded) t.danger else t.purple,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        "${toast.title}: ${toast.message}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = t.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = { activeToast = null }) { Text("Dismiss") }
                                }
                            }
                            HorizontalDivider(color = t.hairline)
                        }

                        Crossfade(
                            targetState = selectedTab,
                            animationSpec = tween(durationMillis = 130),
                            label = "workspaceCrossfade",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { tab ->
                            when (tab) {
                                DesktopTab.DASHBOARD -> DashboardScreen(
                                    displayName = userSession.displayName,
                                    orders = orders,
                                    files = files,
                                    pairedDevices = pairedDevices,
                                    printers = printers,
                                    defaultPrinterLabel = effectiveDefaultPrinterLabel,
                                    onNavigate = { selectedTab = it },
                                    onOpenInStudio = openFileInStudio,
                                )
                                DesktopTab.CUSTOMER_PRINT -> CustomerPrintHomeScreen(
                                    displayName = userSession.displayName,
                                    recentOrders = orders,
                                    recentFiles = files,
                                    onOpenInStudio = openFileInStudio,
                                    onAskCopilot = openCopilotWithFile,
                                    onViewOrders = { selectedTab = DesktopTab.QUEUE },
                                )
                                DesktopTab.FOUNDER_OVERVIEW -> FounderOverviewScreen(
                                    auditCount = auditLog.size,
                                    onOpenAudit = { selectedTab = DesktopTab.AUDIT },
                                    onOpenCopilot = { openCopilotWithFile(null) },
                                    onMessage = { statusBanner = it },
                                )
                                DesktopTab.QUEUE -> OrdersQueueScreen(
                                    orders = orders,
                                    onOpenInStudio = openFileInStudio,
                                    onSendToCopilot = { path -> openCopilotWithFile(path) },
                                    onGoToSync = {
                                        if (DesktopTab.SYNC in visibleTabs) selectedTab = DesktopTab.SYNC
                                        else selectedTab = DesktopTab.CUSTOMER_PRINT
                                    },
                                )
                                DesktopTab.STUDIO -> DocumentStudioScreen(
                                    initialFilePath = studioFilePath,
                                    prefs = uiPrefs,
                                    printers = printers,
                                    onSaveDefaultPrinter = { bw, color ->
                                        onUpdatePrefs(uiPrefs.copy(defaultBwPrinterName = bw, defaultColorPrinterName = color))
                                        statusBanner = "Saved default printer: $bw"
                                    },
                                    onSendToCopilot = { path -> openCopilotWithFile(path) },
                                    onStatusMessage = { statusBanner = it },
                                )
                                DesktopTab.FILES -> DesktopFileManagerScreen(
                                    files = files,
                                    bwRateZmw = uiPrefs.bwRateZmw,
                                    colorRateZmw = uiPrefs.colorRateZmw,
                                    onToggleMarked = { rec ->
                                        db.toggleFileMarked(rec.id, !rec.isMarked)
                                        onRefreshData()
                                    },
                                    onOpenInStudio = { rec -> openFileInStudio(rec.storedPath) },
                                    onSendToCopilot = { rec -> openCopilotWithFile(rec.storedPath) },
                                    onMessage = { statusBanner = it },
                                )
                                DesktopTab.SYNC -> DesktopSyncScreen(
                                    syncServer = syncServer,
                                    pairedDevices = pairedDevices,
                                    storagePath = db.storageDir.absolutePath,
                                    onStatusMessage = { statusBanner = it },
                                )
                                DesktopTab.STAFF -> StaffAccessScreen(
                                    isOwner = currentRole == DesktopRole.SHOP_OWNER,
                                    profiles = staffProfiles,
                                    onUpdateProfile = { updated ->
                                        db.saveStaffProfile(updated)
                                        onRefreshData()
                                        statusBanner = "Updated access for ${updated.displayName}."
                                    },
                                )
                                DesktopTab.PRINTERS -> PrintersScreen(
                                    printers = printers,
                                    onRefresh = {
                                        printers = runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList())
                                        statusBanner = "Found ${printers.size} printer${if (printers.size == 1) "" else "s"}."
                                    },
                                )
                                DesktopTab.AUDIT -> AuditLogScreen(auditLog = auditLog)
                                DesktopTab.SETTINGS -> SettingsScreen(
                                    currentRole = currentRole,
                                    prefs = uiPrefs,
                                    printers = printers,
                                    storageDir = db.storageDir,
                                    lanUrl = syncServer.pairingUrl(),
                                    isServerRunning = isServerRunning,
                                    onUpdatePrefs = onUpdatePrefs,
                                    onRefreshPrinters = {
                                        printers = runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList())
                                        statusBanner = "Found ${printers.size} printer${if (printers.size == 1) "" else "s"}."
                                    },
                                    onOpenStorageFolder = openStorageFolder,
                                    onOpenAuditLog = { selectedTab = DesktopTab.AUDIT },
                                )
                            }
                        }
                    }

                    // VS Code-style non-obstructive collapsible Copilot side panel
                    AnimatedVisibility(
                        visible = uiPrefs.copilotDockOpen,
                        enter = expandHorizontally(animationSpec = tween(160)),
                        exit = shrinkHorizontally(animationSpec = tween(150)),
                    ) {
                        CopilotSidePanel(
                            sessions = sessions,
                            activeSessionId = activeSessionId,
                            currentRole = currentRole,
                            manager = manager,
                            onSaveAsDailyDefault = { mode, perms, caps ->
                                onUpdatePrefs(
                                    uiPrefs.copy(
                                        defaultCopilotMode = mode,
                                        defaultCopilotPermissions = perms,
                                        hasCustomCopilotPermissions = true,
                                        maxAutoPrintPages = caps.maxAutoPrintPages,
                                        maxAutoPrintTotalZmw = caps.maxAutoPrintTotalZmw,
                                        requireColorApprovalAbovePages = caps.requireApprovalForColorAbovePages,
                                        preSpoolCancelSeconds = caps.preSpoolCancelSeconds,
                                    ),
                                )
                                statusBanner = "Saved Copilot defaults for every future session."
                            },
                            onClose = { onUpdatePrefs(uiPrefs.copy(copilotDockOpen = false)) },
                        )
                    }
                }
            }
        }

        if (commandPaletteOpen) {
            CommandPaletteOverlay(
                visibleTabs = visibleTabs,
                files = files,
                orders = orders,
                onNavigate = { selectedTab = it },
                onOpenFileInStudio = openFileInStudio,
                onNewCopilotAgent = { openCopilotWithFile(null) },
                onSetTheme = { theme -> onUpdatePrefs(uiPrefs.copy(themePreference = theme)) },
                onOpenStorageFolder = openStorageFolder,
                onDismiss = { onSetCommandPaletteOpen(false) },
            )
        }
    }
}
