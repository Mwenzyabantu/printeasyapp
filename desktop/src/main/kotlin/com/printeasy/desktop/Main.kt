package com.printeasy.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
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
import com.printeasy.desktop.copilot.CopilotNotificationEvent
import com.printeasy.desktop.copilot.CopilotSessionManager
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.data.DesktopDatabase
import com.printeasy.desktop.data.StaffMemberPrivilegeProfile
import com.printeasy.desktop.print.DetectedPrinter
import com.printeasy.desktop.print.WindowsPrintService
import com.printeasy.desktop.sync.DesktopSyncServer
import com.printeasy.desktop.ui.AuditLogScreen
import com.printeasy.desktop.ui.CommandPaletteOverlay
import com.printeasy.desktop.ui.CopilotWorkspaceScreen
import com.printeasy.desktop.ui.DashboardScreen
import com.printeasy.desktop.ui.DesktopFileManagerScreen
import com.printeasy.desktop.ui.DesktopPreferences
import com.printeasy.desktop.ui.DesktopSidebar
import com.printeasy.desktop.ui.DesktopSyncScreen
import com.printeasy.desktop.ui.DesktopTab
import com.printeasy.desktop.ui.DocumentStudioScreen
import com.printeasy.desktop.ui.OrdersQueueScreen
import com.printeasy.desktop.ui.PrintEasyDesktopTheme
import com.printeasy.desktop.ui.PrintEasyTheme
import com.printeasy.desktop.ui.PrintEasyWindowStatusBar
import com.printeasy.desktop.ui.PrintEasyWindowTitleBar
import com.printeasy.desktop.ui.PrintersScreen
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
    val manager = remember {
        CopilotSessionManager().apply {
            createSession(role = DesktopRole.SHOP_OWNER, title = "Main Counter Agent")
        }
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
        runCatching { syncServer.start() }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { syncServer.stop() } }
    }

    var uiPrefs by remember { mutableStateOf(DesktopPreferences.load()) }
    val systemDark = remember { DesktopPreferences.detectSystemDarkTheme() }
    val resolvedDarkTheme = when (uiPrefs.themePreference) {
        ThemePreference.SYSTEM -> systemDark
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
    }

    var commandPaletteOpen by remember { mutableStateOf(false) }

    val windowState = rememberWindowState(width = 1380.dp, height = 860.dp)
    val iconPainter = remember { loadPrintEasyIconPainter() }
    val logoBitmap = remember { loadPrintEasyImageBitmap() }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Print Easy Desktop",
        icon = iconPainter,
        state = windowState,
        undecorated = true,
        onPreviewKeyEvent = { ev ->
            if (ev.type == KeyEventType.KeyDown) {
                if ((ev.isCtrlPressed || ev.isMetaPressed) && ev.key == Key.K) {
                    commandPaletteOpen = !commandPaletteOpen
                    true
                } else if (ev.key == Key.Escape && commandPaletteOpen) {
                    commandPaletteOpen = false
                    true
                } else {
                    false
                }
            } else false
        },
    ) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(1040, 680)
        }
        PrintEasyDesktopTheme(darkTheme = resolvedDarkTheme) {
            PrintEasyDesktopApp(
                windowState = windowState,
                logoBitmap = logoBitmap,
                db = db,
                syncServer = syncServer,
                manager = manager,
                dataRefreshTick = dataRefreshTick,
                onRefreshData = { dataRefreshTick += 1 },
                themePreference = uiPrefs.themePreference,
                onSetTheme = { nextTheme ->
                    val updated = uiPrefs.copy(themePreference = nextTheme)
                    uiPrefs = updated
                    DesktopPreferences.save(updated)
                },
                sidebarCollapsed = uiPrefs.sidebarCollapsed,
                onToggleSidebarCollapse = {
                    val updated = uiPrefs.copy(sidebarCollapsed = !uiPrefs.sidebarCollapsed)
                    uiPrefs = updated
                    DesktopPreferences.save(updated)
                },
                commandPaletteOpen = commandPaletteOpen,
                onSetCommandPaletteOpen = { commandPaletteOpen = it },
                onExitApp = ::exitApplication,
            )
        }
    }
}

@Composable
private fun WindowScope.PrintEasyDesktopApp(
    windowState: WindowState,
    logoBitmap: ImageBitmap?,
    db: DesktopDatabase,
    syncServer: DesktopSyncServer,
    manager: CopilotSessionManager,
    dataRefreshTick: Int,
    onRefreshData: () -> Unit,
    themePreference: ThemePreference,
    onSetTheme: (ThemePreference) -> Unit,
    sidebarCollapsed: Boolean,
    onToggleSidebarCollapse: () -> Unit,
    commandPaletteOpen: Boolean,
    onSetCommandPaletteOpen: (Boolean) -> Unit,
    onExitApp: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val sessions by manager.sessions.collectAsState()
    val activeSessionId by manager.activeSessionId.collectAsState()
    val auditLog by manager.auditLog.collectAsState()
    val isServerRunning by syncServer.running.collectAsState()

    // Flagship Dashboard Overview is the default landing tab
    var selectedTab by remember { mutableStateOf(DesktopTab.DASHBOARD) }
    var currentRole by remember { mutableStateOf(DesktopRole.SHOP_OWNER) }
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

    LaunchedEffect(Unit) {
        printers = runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList())
    }
    LaunchedEffect(manager) {
        manager.notifications.collect { event -> activeToast = event }
    }

    val visibleTabs = remember(currentRole) {
        when (currentRole) {
            DesktopRole.FOUNDER -> listOf(DesktopTab.COPILOT, DesktopTab.AUDIT)
            DesktopRole.STAFF -> DesktopTab.entries.filter { it != DesktopTab.STAFF }
            else -> DesktopTab.entries
        }
    }
    if (selectedTab !in visibleTabs) selectedTab = visibleTabs.first()

    val openStorageFolder = {
        runCatching { Desktop.getDesktop().open(db.storageDir) }
            .onFailure { statusBanner = "Could not open folder: ${db.storageDir.absolutePath}" }
        Unit
    }
    val launchNewAgent = {
        val s = manager.createSession(role = currentRole)
        manager.openSessionFromNotification(s.id)
        selectedTab = DesktopTab.COPILOT
    }
    val sendFileToCopilot: (String) -> Unit = { path ->
        val s = manager.createSession(role = currentRole, title = File(path).name.take(22), attachedFilePath = path)
        manager.openSessionFromNotification(s.id)
        selectedTab = DesktopTab.COPILOT
    }
    val openFileInStudio: (String) -> Unit = { path ->
        studioFilePath = path
        selectedTab = DesktopTab.STUDIO
    }

    val isMaximized = windowState.placement == WindowPlacement.Maximized

    Box(modifier = Modifier.fillMaxSize()) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = t.appCanvas,
            border = if (isMaximized) null else BorderStroke(1.dp, t.borderStrong.copy(alpha = 0.7f)),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Custom Branded Window Title Bar
                PrintEasyWindowTitleBar(
                    logoBitmap = logoBitmap,
                    activeSectionLabel = selectedTab.section,
                    activeTabLabel = selectedTab.label,
                    currentRole = currentRole,
                    onSelectRole = { currentRole = it },
                    isServerRunning = isServerRunning,
                    lanUrl = syncServer.pairingUrl(),
                    themePreference = themePreference,
                    onCycleTheme = { onSetTheme(themePreference.next()) },
                    onOpenCommandPalette = { onSetCommandPaletteOpen(true) },
                    isMaximized = isMaximized,
                    onMinimize = { windowState.isMinimized = true },
                    onToggleMaximize = {
                        windowState.placement = if (isMaximized) WindowPlacement.Floating else WindowPlacement.Maximized
                    },
                    onClose = onExitApp,
                )
                HorizontalDivider(color = t.hairline)

                // Main Shell Row: Collapsible Grouped Sidebar + Active Workspace
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    DesktopSidebar(
                        visibleTabs = visibleTabs,
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                        collapsed = sidebarCollapsed,
                        onToggleCollapse = onToggleSidebarCollapse,
                        ordersBadgeCount = activeOrdersCount,
                        filesBadgeCount = files.size,
                        activeAgentsCount = sessions.size,
                        themePreference = themePreference,
                        onCycleTheme = { onSetTheme(themePreference.next()) },
                        onOpenCommandPalette = { onSetCommandPaletteOpen(true) },
                    )

                    Column(modifier = Modifier.weight(1f).fillMaxHeight().background(t.appCanvas)) {
                        statusBanner?.let { msg ->
                            Surface(
                                color = t.brandSoft,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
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
                                    selectedTab = DesktopTab.COPILOT
                                    manager.openSessionFromNotification(toast.sessionId)
                                    activeToast = null
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.NotificationsActive,
                                        contentDescription = null,
                                        tint = if (toast.isApprovalNeeded) t.danger else t.purple,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Text(
                                        "${toast.title}: ${toast.message} (Click to open)",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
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
                            animationSpec = tween(durationMillis = 150),
                            label = "workspaceCrossfade",
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                        ) { tab ->
                            when (tab) {
                                DesktopTab.DASHBOARD -> DashboardScreen(
                                    currentRole = currentRole,
                                    orders = orders,
                                    files = files,
                                    pairedDevices = pairedDevices,
                                    printers = printers,
                                    sessions = sessions,
                                    isServerRunning = isServerRunning,
                                    lanUrl = syncServer.pairingUrl(),
                                    storageDir = db.storageDir,
                                    onNavigate = { selectedTab = it },
                                    onOpenInStudio = openFileInStudio,
                                    onNewCopilotAgent = launchNewAgent,
                                    onOpenStorageFolder = openStorageFolder,
                                )
                                DesktopTab.QUEUE -> OrdersQueueScreen(
                                    orders = orders,
                                    onOpenInStudio = openFileInStudio,
                                    onSendToCopilot = sendFileToCopilot,
                                    onGoToSync = { selectedTab = DesktopTab.SYNC },
                                )
                                DesktopTab.STUDIO -> DocumentStudioScreen(
                                    initialFilePath = studioFilePath,
                                    onSendToCopilot = sendFileToCopilot,
                                    onStatusMessage = { statusBanner = it },
                                )
                                DesktopTab.FILES -> DesktopFileManagerScreen(
                                    files = files,
                                    onToggleMarked = { rec ->
                                        db.toggleFileMarked(rec.id, !rec.isMarked)
                                        onRefreshData()
                                    },
                                    onOpenInStudio = { rec -> openFileInStudio(rec.storedPath) },
                                    onSendToCopilot = { rec -> sendFileToCopilot(rec.storedPath) },
                                    onMessage = { statusBanner = it },
                                )
                                DesktopTab.SYNC -> DesktopSyncScreen(
                                    syncServer = syncServer,
                                    pairedDevices = pairedDevices,
                                    storagePath = db.storageDir.absolutePath,
                                    onStatusMessage = { statusBanner = it },
                                )
                                DesktopTab.COPILOT -> CopilotWorkspaceScreen(
                                    sessions = sessions,
                                    activeSessionId = activeSessionId,
                                    currentRole = currentRole,
                                    manager = manager,
                                )
                                DesktopTab.STAFF -> StaffAccessScreen(
                                    isOwner = currentRole == DesktopRole.SHOP_OWNER,
                                    profiles = staffProfiles,
                                    onUpdateProfile = { updated ->
                                        db.saveStaffProfile(updated)
                                        onRefreshData()
                                        statusBanner = "Updated privileges for ${updated.displayName}."
                                    },
                                )
                                DesktopTab.PRINTERS -> PrintersScreen(
                                    printers = printers,
                                    onRefresh = {
                                        printers = runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList())
                                        statusBanner = "Detected ${printers.size} printer${if (printers.size == 1) "" else "s"}."
                                    },
                                )
                                DesktopTab.AUDIT -> AuditLogScreen(auditLog = auditLog)
                            }
                        }
                    }
                }

                HorizontalDivider(color = t.hairline)
                PrintEasyWindowStatusBar(
                    isServerRunning = isServerRunning,
                    lanUrl = syncServer.pairingUrl(),
                    pairedCount = pairedDevices.size,
                    printerCount = printers.size,
                    filesCount = files.size,
                    storageDir = db.storageDir,
                    onOpenStorageFolder = openStorageFolder,
                    sessions = sessions,
                    activeSessionId = activeSessionId,
                    onOpenSession = { sid ->
                        selectedTab = DesktopTab.COPILOT
                        manager.openSessionFromNotification(sid)
                    },
                    onNewAgent = launchNewAgent,
                )
            }
        }

        // Raycast-style Ctrl+K Command Palette Overlay
        if (commandPaletteOpen) {
            CommandPaletteOverlay(
                visibleTabs = visibleTabs,
                files = files,
                orders = orders,
                onNavigate = { selectedTab = it },
                onOpenFileInStudio = openFileInStudio,
                onNewCopilotAgent = launchNewAgent,
                onSetTheme = onSetTheme,
                onOpenStorageFolder = openStorageFolder,
                onDismiss = { onSetCommandPaletteOpen(false) },
            )
        }
    }
}
