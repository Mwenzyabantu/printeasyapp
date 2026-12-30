package com.printeasy.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.ListAlt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.printeasy.desktop.copilot.AutonomyMode
import com.printeasy.desktop.copilot.CopilotNotificationEvent
import com.printeasy.desktop.copilot.CopilotPermission
import com.printeasy.desktop.copilot.CopilotSessionManager
import com.printeasy.desktop.copilot.CopilotTaskStatus
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.data.DesktopDatabase
import com.printeasy.desktop.data.StaffMemberPrivilegeProfile
import com.printeasy.desktop.print.DetectedPrinter
import com.printeasy.desktop.print.WindowsPrintService
import com.printeasy.desktop.sync.DesktopSyncServer
import com.printeasy.desktop.ui.DesktopFileManagerScreen
import com.printeasy.desktop.ui.DesktopSyncScreen
import com.printeasy.desktop.ui.DocumentStudioScreen
import com.printeasy.desktop.ui.PrintEasyDesktopTheme
import com.printeasy.desktop.ui.StaffAccessScreen
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

private enum class DesktopTab(val label: String) {
    QUEUE("Queue"),
    STUDIO("Studio"),
    FILES("Files"),
    SYNC("Sync"),
    COPILOT("Copilot"),
    STAFF("Staff"),
    PRINTERS("Printers"),
    AUDIT("Audit"),
}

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

    var darkTheme by remember { mutableStateOf(true) }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Print Easy Desktop — Document Studio, File Sync & Parallel Copilot",
        state = rememberWindowState(width = 1360.dp, height = 840.dp),
    ) {
        PrintEasyDesktopTheme(darkTheme = darkTheme) {
            PrintEasyDesktopApp(
                db = db,
                syncServer = syncServer,
                manager = manager,
                dataRefreshTick = dataRefreshTick,
                onRefreshData = { dataRefreshTick += 1 },
                darkTheme = darkTheme,
                onToggleTheme = { darkTheme = !darkTheme },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrintEasyDesktopApp(
    db: DesktopDatabase,
    syncServer: DesktopSyncServer,
    manager: CopilotSessionManager,
    dataRefreshTick: Int,
    onRefreshData: () -> Unit,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val sessions by manager.sessions.collectAsState()
    val activeSessionId by manager.activeSessionId.collectAsState()
    val auditLog by manager.auditLog.collectAsState()

    var selectedTab by remember { mutableStateOf(DesktopTab.STUDIO) }
    var currentRole by remember { mutableStateOf(DesktopRole.SHOP_OWNER) }
    var printers by remember { mutableStateOf<List<DetectedPrinter>>(emptyList()) }
    var activeToast by remember { mutableStateOf<CopilotNotificationEvent?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var studioFilePath by remember { mutableStateOf<String?>(null) }

    val files = remember(dataRefreshTick) { db.listFiles() }
    val orders = remember(dataRefreshTick) { db.listOrders() }
    val pairedDevices = remember(dataRefreshTick) { db.listPairedDevices() }
    val staffProfiles = remember(dataRefreshTick) { db.listStaffProfiles() }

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

    val cs = MaterialTheme.colorScheme
    Scaffold(
        bottomBar = {
            if (sessions.isNotEmpty()) {
                Surface(color = cs.surfaceVariant, tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Live Agents:", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = cs.onSurfaceVariant)
                        sessions.forEach { s ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = if (activeSessionId == s.id && !s.minimized && selectedTab == DesktopTab.COPILOT) cs.primaryContainer else cs.surface,
                                modifier = Modifier.clickable {
                                    selectedTab = DesktopTab.COPILOT
                                    manager.openSessionFromNotification(s.id)
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    when (s.status) {
                                        CopilotTaskStatus.WORKING -> CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                                        CopilotTaskStatus.WAITING_APPROVAL -> Box(Modifier.size(8.dp).background(cs.error, CircleShape))
                                        else -> Box(Modifier.size(8.dp).background(cs.secondary, CircleShape))
                                    }
                                    Text("${s.title}${if (s.unreadCount > 0) " (${s.unreadCount})" else ""}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
                                }
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            selectedTab = DesktopTab.COPILOT
                            manager.createSession(role = currentRole)
                        }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Agent")
                        }
                    }
                }
            }
        },
    ) { padding ->
        Row(modifier = Modifier.fillMaxSize().padding(padding)) {
            NavigationRail(containerColor = cs.surface) {
                Spacer(Modifier.height(8.dp))
                visibleTabs.forEach { tab ->
                    val icon = when (tab) {
                        DesktopTab.QUEUE -> Icons.Rounded.ListAlt
                        DesktopTab.STUDIO -> Icons.Rounded.Description
                        DesktopTab.FILES -> Icons.Rounded.Folder
                        DesktopTab.SYNC -> Icons.Rounded.Sync
                        DesktopTab.COPILOT -> Icons.Rounded.AutoAwesome
                        DesktopTab.STAFF -> Icons.Rounded.AdminPanelSettings
                        DesktopTab.PRINTERS -> Icons.Rounded.Print
                        DesktopTab.AUDIT -> Icons.Rounded.History
                    }
                    NavigationRailItem(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        icon = { Icon(icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onToggleTheme) {
                    Icon(if (darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, contentDescription = "Toggle Theme")
                }
                Spacer(Modifier.height(8.dp))
            }

            Column(modifier = Modifier.weight(1f).fillMaxHeight().background(cs.background)) {
                Surface(color = cs.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text("Print Easy Desktop", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            Text(
                                "${selectedTab.label} · ${files.size} files · ${orders.size} orders · ${pairedDevices.size} paired phone(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(DesktopRole.SHOP_OWNER, DesktopRole.STAFF, DesktopRole.FOUNDER).forEach { role ->
                                FilterChip(
                                    selected = currentRole == role,
                                    onClick = { currentRole = role },
                                    label = { Text(role.label) },
                                )
                            }
                        }
                    }
                }

                statusBanner?.let { msg ->
                    Surface(color = cs.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { statusBanner = null }) { Text("OK") }
                        }
                    }
                }

                activeToast?.let { toast ->
                    Surface(
                        color = if (toast.isApprovalNeeded) cs.errorContainer else cs.primaryContainer,
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedTab = DesktopTab.COPILOT
                            manager.openSessionFromNotification(toast.sessionId)
                            activeToast = null
                        },
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("${toast.title}: ${toast.message} (Click to open chat)", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            TextButton(onClick = { activeToast = null }) { Text("Dismiss") }
                        }
                    }
                }

                when (selectedTab) {
                    DesktopTab.QUEUE -> {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Orders Queue (Synced Live)", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            if (orders.isEmpty()) {
                                Text("No orders synced yet. Pair your phone in the Sync tab to receive live counter orders.", color = cs.onSurfaceVariant)
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(orders, key = { it.id }) { ord ->
                                        Surface(shape = RoundedCornerShape(12.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text("#${ord.pickupCode} · ${ord.fileName}", style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold))
                                                    Text("${ord.customerName} · ${ord.bwPages} B&W, ${ord.colorPages} Color × ${ord.copies} · K${"%.2f".format(ord.totalZmw)} · ${ord.status}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                                }
                                                if (ord.filePath.isNotBlank()) {
                                                    Button(onClick = {
                                                        studioFilePath = ord.filePath
                                                        selectedTab = DesktopTab.STUDIO
                                                    }) { Text("Open in Studio") }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    DesktopTab.STUDIO -> DocumentStudioScreen(
                        initialFilePath = studioFilePath,
                        onSendToCopilot = { path ->
                            val s = manager.createSession(role = currentRole, title = File(path).name.take(22), attachedFilePath = path)
                            manager.openSessionFromNotification(s.id)
                            selectedTab = DesktopTab.COPILOT
                        },
                        onStatusMessage = { statusBanner = it },
                    )
                    DesktopTab.FILES -> DesktopFileManagerScreen(
                        files = files,
                        onToggleMarked = { rec ->
                            db.toggleFileMarked(rec.id, !rec.isMarked)
                            onRefreshData()
                        },
                        onOpenInStudio = { rec ->
                            studioFilePath = rec.storedPath
                            selectedTab = DesktopTab.STUDIO
                        },
                        onSendToCopilot = { rec ->
                            val s = manager.createSession(role = currentRole, title = rec.fileName.take(22), attachedFilePath = rec.storedPath)
                            manager.openSessionFromNotification(s.id)
                            selectedTab = DesktopTab.COPILOT
                        },
                        onMessage = { statusBanner = it },
                    )
                    DesktopTab.SYNC -> DesktopSyncScreen(
                        syncServer = syncServer,
                        pairedDevices = pairedDevices,
                        storagePath = db.storageDir.absolutePath,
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
                    DesktopTab.COPILOT -> {
                        val active = sessions.firstOrNull { it.id == activeSessionId && !it.minimized }
                            ?: sessions.firstOrNull { !it.minimized }
                        if (active == null) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("All Copilot agents are minimized in the Live Agents bar below.", color = cs.onSurfaceVariant)
                                    Button(onClick = { manager.createSession(role = currentRole) }) { Text("Open New Copilot Agent") }
                                }
                            }
                        } else {
                            CopilotWorkspace(active = active, manager = manager)
                        }
                    }
                    DesktopTab.PRINTERS -> {
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Detected Windows Printers", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                OutlinedButton(onClick = { printers = runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList()) }) { Text("Refresh") }
                            }
                            if (printers.isEmpty()) {
                                Text("No system printers detected yet. Connect a USB or Wi-Fi printer and click Refresh.", color = cs.onSurfaceVariant)
                            } else {
                                printers.forEach { p ->
                                    Surface(shape = RoundedCornerShape(12.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                                        Row(modifier = Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Column {
                                                Text(p.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold))
                                                Text("Color: ${if (p.supportsColor) "Yes" else "B&W only"} · Duplex: ${if (p.supportsDuplex) "Yes" else "Manual"}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                            }
                                            if (p.isDefault) Text("Default", style = MaterialTheme.typography.labelMedium, color = cs.primary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    DesktopTab.AUDIT -> {
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Copilot Action Audit Log", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            if (auditLog.isEmpty()) {
                                Text("No Copilot tool actions executed yet.", color = cs.onSurfaceVariant)
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(auditLog) { entry ->
                                        Surface(shape = RoundedCornerShape(10.dp), color = cs.surface, modifier = Modifier.fillMaxWidth()) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("${entry.toolName} · ${entry.decision} · ${entry.operatorRole.label}", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = cs.primary)
                                                Text(entry.summary, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CopilotWorkspace(
    active: com.printeasy.desktop.copilot.CopilotSessionState,
    manager: CopilotSessionManager,
) {
    val cs = MaterialTheme.colorScheme
    var draft by remember(active.id) { mutableStateOf("") }
    val maxPerms = remember(active.role) { CopilotPermission.roleMaximum(active.role) }

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(1.7f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(active.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        Text("${active.role.label} · ${active.statusDetail}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val picker = FileDialog(null as Frame?, "Select Document", FileDialog.LOAD)
                            picker.isVisible = true
                            if (picker.directory != null && picker.file != null) {
                                val selected = File(picker.directory, picker.file)
                                val ext = selected.extension.lowercase()
                                val workingFile = if (ext in setOf("doc", "docx", "ppt", "pptx", "xls", "xlsx")) {
                                    WindowsPrintService.convertOfficeToPdfIfAvailable(selected, File(System.getProperty("java.io.tmpdir"), "printeasy_converted")) ?: selected
                                } else selected
                                manager.attachFile(active.id, workingFile.absolutePath)
                            }
                        }) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (active.attachedFilePath != null) "Change File" else "Attach File")
                        }
                        IconButton(onClick = { manager.minimizeSession(active.id) }) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Minimize to background")
                        }
                    }
                }
                active.attachedFilePath?.let { path ->
                    Surface(shape = RoundedCornerShape(10.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Description, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                            Text(File(path).name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(active.messages, key = { it.id }) { msg ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start) {
                            Surface(shape = RoundedCornerShape(14.dp), color = if (msg.isUser) cs.primaryContainer else cs.surfaceVariant, modifier = Modifier.fillMaxWidth(0.84f)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                                    val pending = msg.pendingAction
                                    if (pending != null && active.pendingApproval?.id == pending.id) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { manager.approvePendingAction(active.id) }) { Text("Approve & Print") }
                                            OutlinedButton(onClick = { manager.rejectPendingAction(active.id) }) { Text("Cancel") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = draft, onValueChange = { draft = it }, placeholder = { Text("e.g. Print only pages covering cell biology, double-sided…") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(
                        onClick = {
                            val text = draft.trim()
                            if (text.isNotEmpty()) {
                                draft = ""
                                manager.submitPrompt(active.id, text)
                            }
                        },
                        modifier = Modifier.height(52.dp),
                    ) { Icon(Icons.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp)) }
                }
            }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(0.95f).fillMaxHeight()) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text("Agent Autonomy", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AutonomyMode.entries.forEach { mode ->
                            FilterChip(selected = active.mode == mode, onClick = { manager.updateMode(active.id, mode) }, label = { Text(mode.label) })
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(active.mode.description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                }
                item {
                    Text("Permissions", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text("Unchecked actions pause for your approval.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
                items(maxPerms.toList()) { perm ->
                    Row(modifier = Modifier.fillMaxWidth().clickable { manager.togglePermission(active.id, perm, perm !in active.allowedPermissions) }, verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = perm in active.allowedPermissions, onCheckedChange = { manager.togglePermission(active.id, perm, it) })
                        Column {
                            Text(perm.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium))
                            if (perm.highImpact) Text("High impact", style = MaterialTheme.typography.labelSmall, color = cs.error)
                        }
                    }
                }
                item {
                    HorizontalDivider()
                    Spacer(Modifier.height(6.dp))
                    Text("Autopilot Safety Caps", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "• Max auto-print: ${active.safetyCaps.maxAutoPrintPages} pages\n• Max auto total: K${"%.2f".format(active.safetyCaps.maxAutoPrintTotalZmw)}\n• Color approval above: ${active.safetyCaps.requireApprovalForColorAbovePages} pages\n• Pre-spool cancel window: ${active.safetyCaps.preSpoolCancelSeconds}s",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
