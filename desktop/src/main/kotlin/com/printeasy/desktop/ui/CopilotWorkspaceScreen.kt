package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.printeasy.desktop.copilot.AutonomyMode
import com.printeasy.desktop.copilot.CopilotPermission
import com.printeasy.desktop.copilot.CopilotSessionManager
import com.printeasy.desktop.copilot.CopilotSessionState
import com.printeasy.desktop.copilot.CopilotTaskStatus
import com.printeasy.desktop.copilot.DesktopRole
import com.printeasy.desktop.print.WindowsPrintService
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * 3-Pane Desktop Copilot Studio:
 * - Left: Parallel Agent Threads switcher
 * - Center: Conversation Stream with starter suggestion chips & composer
 * - Right: Autonomy Mode, Permissions Matrix & Safety Caps Inspector
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopilotWorkspaceScreen(
    sessions: List<CopilotSessionState>,
    activeSessionId: String?,
    currentRole: DesktopRole,
    manager: CopilotSessionManager,
) {
    val t = PrintEasyTheme.tokens
    val active = sessions.firstOrNull { it.id == activeSessionId && !it.minimized }
        ?: sessions.firstOrNull { !it.minimized }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = "PrintEasy Copilot",
            subtitle = "Run parallel document & counter agents with human-in-the-loop safety caps.",
            badge = {
                StatusPill(
                    label = "${sessions.size} agent${if (sessions.size == 1) "" else "s"}",
                    containerColor = t.purpleSoft,
                    contentColor = t.purple,
                )
            },
            actions = {
                Button(
                    onClick = { manager.createSession(role = currentRole) },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Agent")
                }
            },
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Left Pane: Parallel Agent Threads
            DesktopCard(modifier = Modifier.width(220.dp).fillMaxHeight(), padding = 12.dp) {
                Text(
                    "AGENT THREADS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp),
                    color = t.textMuted,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(6.dp))
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sessions, key = { it.id }) { s ->
                        val isActive = active?.id == s.id
                        HoverableRowSurface(
                            selected = isActive,
                            onClick = { manager.openSessionFromNotification(s.id) },
                        ) {
                            when (s.status) {
                                CopilotTaskStatus.WORKING -> CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.6.dp, color = t.brand)
                                CopilotTaskStatus.WAITING_APPROVAL -> Box(Modifier.size(7.dp).background(t.danger, CircleShape))
                                else -> Box(Modifier.size(7.dp).background(if (s.minimized) t.textMuted else t.teal, CircleShape))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    s.title,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium),
                                    color = if (isActive) t.brand else t.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    if (s.minimized) "Minimized" else s.mode.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = t.textMuted,
                                    maxLines = 1,
                                )
                            }
                            if (s.unreadCount > 0) {
                                StatusPill(label = s.unreadCount.toString(), containerColor = t.dangerSoft, contentColor = t.danger)
                            }
                        }
                    }
                }
            }

            if (active == null) {
                DesktopCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    EmptyStateView(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "All agents minimized",
                        message = "Click an agent thread on the left or start a fresh Copilot session.",
                        modifier = Modifier.fillMaxSize(),
                        action = {
                            Button(
                                onClick = { manager.createSession(role = currentRole) },
                                shape = RoundedCornerShape(9.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                            ) { Text("Launch New Copilot Agent") }
                        },
                    )
                }
            } else {
                var draft by remember(active.id) { mutableStateOf("") }
                val maxPerms = remember(active.role) { CopilotPermission.roleMaximum(active.role) }

                // Center Pane: Conversation Stream & Composer
                DesktopCard(modifier = Modifier.weight(1.65f).fillMaxHeight(), padding = 16.dp) {
                    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(active.title, style = MaterialTheme.typography.titleMedium, color = t.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    StatusPill(label = active.role.label, containerColor = t.elevatedBg, contentColor = t.textSecondary)
                                }
                                Text(active.statusDetail, style = MaterialTheme.typography.labelSmall, color = t.textMuted, maxLines = 1)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = {
                                        val picker = FileDialog(null as Frame?, "Select Document", FileDialog.LOAD)
                                        picker.isVisible = true
                                        if (picker.directory != null && picker.file != null) {
                                            val selected = File(picker.directory, picker.file)
                                            val ext = selected.extension.lowercase()
                                            val workingFile = if (ext in setOf("doc", "docx", "ppt", "pptx", "xls", "xlsx")) {
                                                WindowsPrintService.convertOfficeToPdfIfAvailable(
                                                    selected,
                                                    File(System.getProperty("java.io.tmpdir"), "printeasy_converted"),
                                                ) ?: selected
                                            } else selected
                                            manager.attachFile(active.id, workingFile.absolutePath)
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, t.hairline),
                                ) {
                                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(15.dp), tint = t.textSecondary)
                                    Spacer(Modifier.width(5.dp))
                                    Text(if (active.attachedFilePath != null) "Change File" else "Attach File", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                                }
                                IconButton(onClick = { manager.minimizeSession(active.id) }) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Minimize to background", tint = t.textMuted)
                                }
                            }
                        }

                        active.attachedFilePath?.let { path ->
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = t.brandSoft,
                                border = BorderStroke(1.dp, t.brand.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.Description, contentDescription = null, tint = t.brand, modifier = Modifier.size(17.dp))
                                    Text(File(path).name, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), color = t.brand, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        HorizontalDivider(color = t.hairline)

                        if (active.messages.isEmpty()) {
                            Column(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Box(
                                    modifier = Modifier.size(48.dp).background(t.purpleSoft, RoundedCornerShape(14.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(24.dp))
                                }
                                Spacer(Modifier.height(10.dp))
                                Text("How can Copilot help this counter?", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)
                                Spacer(Modifier.height(4.dp))
                                Text("Attach a PDF or try one of the quick prompts below.", style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                                Spacer(Modifier.height(14.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    listOf(
                                        "Quote B&W vs Color cost",
                                        "Select pages covering summary",
                                        "Prepare smart split print plan",
                                    ).forEach { suggestion ->
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = t.subtleBg,
                                            border = BorderStroke(1.dp, t.hairline),
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(999.dp))
                                                .clickable { manager.submitPrompt(active.id, suggestion) },
                                        ) {
                                            Text(
                                                suggestion,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                color = t.textPrimary,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(active.messages, key = { it.id }) { msg ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (msg.isUser) t.brandSoft else t.subtleBg,
                                            border = BorderStroke(1.dp, if (msg.isUser) t.brand.copy(alpha = 0.25f) else t.hairline),
                                            modifier = Modifier.fillMaxWidth(0.84f),
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Text(msg.text, style = MaterialTheme.typography.bodyMedium, color = t.textPrimary)
                                                val pending = msg.pendingAction
                                                if (pending != null && active.pendingApproval?.id == pending.id) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        Button(
                                                            onClick = { manager.approvePendingAction(active.id) },
                                                            shape = RoundedCornerShape(8.dp),
                                                            colors = ButtonDefaults.buttonColors(containerColor = t.success, contentColor = t.onBrand),
                                                        ) { Text("Approve & Print") }
                                                        OutlinedButton(
                                                            onClick = { manager.rejectPendingAction(active.id) },
                                                            shape = RoundedCornerShape(8.dp),
                                                            border = BorderStroke(1.dp, t.hairline),
                                                        ) { Text("Cancel", color = t.textPrimary) }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { draft = it },
                                placeholder = { Text("Ask to scan, quote, select pages, or prepare a print job…", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = t.brand,
                                    unfocusedBorderColor = t.hairline,
                                    focusedContainerColor = t.subtleBg,
                                    unfocusedContainerColor = t.subtleBg,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    val text = draft.trim()
                                    if (text.isNotEmpty()) {
                                        draft = ""
                                        manager.submitPrompt(active.id, text)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                                modifier = Modifier.height(50.dp),
                            ) { Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send", modifier = Modifier.size(18.dp)) }
                        }
                    }
                }

                // Right Pane: Autonomy, Permissions & Safety Caps Inspector
                DesktopCard(modifier = Modifier.width(280.dp).fillMaxHeight(), padding = 16.dp) {
                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item {
                            Text("Agent Autonomy", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutonomyMode.entries.forEach { mode ->
                                    val selected = active.mode == mode
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) t.brand else t.elevatedBg,
                                        border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { manager.updateMode(active.id, mode) },
                                    ) {
                                        Text(
                                            mode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) t.onBrand else t.textSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(active.mode.description, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = t.hairline)
                        }
                        item {
                            Text("Permissions", style = MaterialTheme.typography.titleSmall, color = t.textPrimary)
                            Text("Unchecked actions pause for approval.", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        }
                        items(maxPerms.toList()) { perm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { manager.togglePermission(active.id, perm, perm !in active.allowedPermissions) }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = perm in active.allowedPermissions,
                                    onCheckedChange = { manager.togglePermission(active.id, perm, it) },
                                )
                                Column {
                                    Text(perm.label, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), color = t.textPrimary)
                                    if (perm.highImpact) {
                                        Text("High impact", style = MaterialTheme.typography.labelSmall, color = t.danger)
                                    }
                                }
                            }
                        }
                        item {
                            HorizontalDivider(color = t.hairline)
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = t.subtleBg,
                                border = BorderStroke(1.dp, t.hairline),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Icon(Icons.Rounded.Shield, contentDescription = null, tint = t.success, modifier = Modifier.size(15.dp))
                                        Text("Safety Caps", style = MaterialTheme.typography.labelLarge, color = t.textPrimary)
                                    }
                                    Text("Max auto-print: ${active.safetyCaps.maxAutoPrintPages} pages", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                                    Text("Max auto total: K${"%.2f".format(active.safetyCaps.maxAutoPrintTotalZmw)}", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                                    Text("Color approval: >${active.safetyCaps.requireApprovalForColorAbovePages} pages", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                                    Text("Cancel window: ${active.safetyCaps.preSpoolCancelSeconds}s", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
