package com.printeasy.desktop.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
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
import com.printeasy.desktop.copilot.SafetyCaps
import com.printeasy.desktop.print.WindowsPrintService
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/**
 * Non-obstructive right-side Copilot dock inspired by GitHub Copilot in VS Code.
 * Stays hidden until toggled, works beside any screen, and hides all permissions &
 * safety caps inside a collapsible settings drawer with a "Save as daily default" button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CopilotSidePanel(
    sessions: List<CopilotSessionState>,
    activeSessionId: String?,
    currentRole: DesktopRole,
    manager: CopilotSessionManager,
    onSaveAsDailyDefault: (AutonomyMode, Set<CopilotPermission>, SafetyCaps) -> Unit,
    onClose: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val active = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()
    var showSettings by remember { mutableStateOf(false) }
    var showThreadMenu by remember { mutableStateOf(false) }
    var draft by remember(active?.id) { mutableStateOf("") }

    Row(modifier = Modifier.width(340.dp).fillMaxHeight()) {
        Box(Modifier.width(1.dp).fillMaxHeight().background(t.hairline))
        Surface(color = t.sidebarBg, modifier = Modifier.weight(1f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxHeight()) {
                // Minimal header: thread picker + new + settings + close
                Row(
                    modifier = Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.brand, modifier = Modifier.size(16.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showThreadMenu = true }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                active?.title ?: "Copilot",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = t.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Switch chat", tint = t.textMuted, modifier = Modifier.size(15.dp))
                        }
                        DropdownMenu(expanded = showThreadMenu, onDismissRequest = { showThreadMenu = false }) {
                            sessions.forEach { s ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(s.title, fontWeight = if (s.id == active?.id) FontWeight.Bold else FontWeight.Normal)
                                            if (s.unreadCount > 0) {
                                                Box(Modifier.size(6.dp).background(t.danger, CircleShape))
                                            }
                                        }
                                    },
                                    onClick = {
                                        manager.openSessionFromNotification(s.id)
                                        showThreadMenu = false
                                    },
                                )
                            }
                            HorizontalDivider(color = t.hairline)
                            DropdownMenuItem(
                                text = { Text("New chat") },
                                leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                onClick = {
                                    manager.createSession(role = currentRole)
                                    showThreadMenu = false
                                },
                            )
                        }
                    }

                    IconButton(onClick = { manager.createSession(role = currentRole) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "New chat", tint = t.textSecondary, modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = { showSettings = !showSettings }, modifier = Modifier.size(30.dp)) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = "Copilot settings",
                            tint = if (showSettings) t.brand else t.textSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Hide Copilot", tint = t.textSecondary, modifier = Modifier.size(16.dp))
                    }
                }
                HorizontalDivider(color = t.hairline)

                if (active == null) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Button(
                            onClick = { manager.createSession(role = currentRole) },
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                        ) { Text("Start Chat") }
                    }
                } else {
                    // Collapsible AI Configuration Drawer
                    AnimatedVisibility(visible = showSettings) {
                        val maxPerms = remember(active.role) { CopilotPermission.roleMaximum(active.role) }
                        var showAdvancedCaps by remember { mutableStateOf(false) }
                        var maxPagesText by remember(active.id, active.safetyCaps.maxAutoPrintPages) {
                            mutableStateOf(active.safetyCaps.maxAutoPrintPages.toString())
                        }
                        var maxTotalText by remember(active.id, active.safetyCaps.maxAutoPrintTotalZmw) {
                            mutableStateOf(active.safetyCaps.maxAutoPrintTotalZmw.toInt().toString())
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(t.subtleBg)
                                .verticalScroll(rememberScrollState())
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Mode", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textSecondary)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                AutonomyMode.entries.forEach { mode ->
                                    val selected = active.mode == mode
                                    Surface(
                                        shape = RoundedCornerShape(7.dp),
                                        color = if (selected) t.brand else t.cardBg,
                                        border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
                                        modifier = Modifier.clip(RoundedCornerShape(7.dp)).clickable { manager.updateMode(active.id, mode) },
                                    ) {
                                        Text(
                                            mode.label,
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (selected) t.onBrand else t.textSecondary,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                            Text(active.mode.description, style = MaterialTheme.typography.labelSmall.copy(lineHeight = 15.sp), color = t.textMuted)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showAdvancedCaps = !showAdvancedCaps }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (showAdvancedCaps) "Hide permissions & limits" else "Permissions & limits",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = t.brand,
                                )
                                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = t.brand, modifier = Modifier.size(16.dp))
                            }

                            AnimatedVisibility(visible = showAdvancedCaps) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    maxPerms.forEach { perm ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { manager.togglePermission(active.id, perm, perm !in active.allowedPermissions) },
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Checkbox(
                                                checked = perm in active.allowedPermissions,
                                                onCheckedChange = { manager.togglePermission(active.id, perm, it) },
                                                modifier = Modifier.size(28.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(perm.label, style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = maxPagesText,
                                            onValueChange = { raw ->
                                                maxPagesText = raw.filter(Char::isDigit).take(3)
                                                maxPagesText.toIntOrNull()?.let { n ->
                                                    manager.updateSafetyCaps(active.id, active.safetyCaps.copy(maxAutoPrintPages = n.coerceIn(1, 500)))
                                                }
                                            },
                                            label = { Text("Max pgs", fontSize = 10.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            value = maxTotalText,
                                            onValueChange = { raw ->
                                                maxTotalText = raw.filter(Char::isDigit).take(5)
                                                maxTotalText.toDoubleOrNull()?.let { amt ->
                                                    manager.updateSafetyCaps(active.id, active.safetyCaps.copy(maxAutoPrintTotalZmw = amt.coerceIn(1.0, 50000.0)))
                                                }
                                            },
                                            label = { Text("Max K", fontSize = 10.sp) },
                                            singleLine = true,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    onSaveAsDailyDefault(active.mode, active.allowedPermissions, active.safetyCaps)
                                    showSettings = false
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                            ) {
                                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Save as daily default", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                        HorizontalDivider(color = t.hairline)
                    }

                    // Attached file chip (only visible when attached)
                    active.attachedFilePath?.let { path ->
                        Surface(
                            color = t.brandSoft,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = t.brand, modifier = Modifier.size(14.dp))
                                Text(
                                    File(path).name,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = t.brand,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        HorizontalDivider(color = t.hairline)
                    }

                    // Message stream
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(active.messages, key = { it.id }) { msg ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start,
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (msg.isUser) t.brandSoft else t.cardBg,
                                    border = if (msg.isUser) null else BorderStroke(1.dp, t.hairline),
                                    modifier = Modifier.fillMaxWidth(if (msg.isUser) 0.85f else 0.96f),
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            msg.text,
                                            style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                            color = t.textPrimary,
                                        )
                                        val pending = msg.pendingAction
                                        if (pending != null && active.pendingApproval?.id == pending.id) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Button(
                                                    onClick = { manager.approvePendingAction(active.id) },
                                                    shape = RoundedCornerShape(7.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = t.success, contentColor = t.onBrand),
                                                    modifier = Modifier.height(32.dp),
                                                ) { Text("Approve", style = MaterialTheme.typography.labelSmall) }
                                                OutlinedButton(
                                                    onClick = { manager.rejectPendingAction(active.id) },
                                                    shape = RoundedCornerShape(7.dp),
                                                    border = BorderStroke(1.dp, t.hairline),
                                                    modifier = Modifier.height(32.dp),
                                                ) { Text("Cancel", style = MaterialTheme.typography.labelSmall, color = t.textPrimary) }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (active.status == CopilotTaskStatus.WORKING) {
                            item {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 4.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.6.dp, color = t.brand)
                                    Text(active.statusDetail, style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                                }
                            }
                        }
                    }

                    // Minimalist ChatGPT-style bottom composer
                    HorizontalDivider(color = t.hairline)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconButton(
                            onClick = {
                                val picker = FileDialog(null as Frame?, "Attach Document", FileDialog.LOAD)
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
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = "Attach file", tint = t.textSecondary, modifier = Modifier.size(17.dp))
                        }
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text("Ask Copilot…", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = t.brand,
                                unfocusedBorderColor = t.hairline,
                                focusedContainerColor = t.cardBg,
                                unfocusedContainerColor = t.cardBg,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                        val text = draft.trim()
                                        if (text.isNotEmpty()) {
                                            draft = ""
                                            manager.submitPrompt(active.id, text)
                                        }
                                        true
                                    } else false
                                },
                        )
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (draft.isNotBlank()) t.brand else t.elevatedBg,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable(enabled = draft.isNotBlank()) {
                                    val text = draft.trim()
                                    draft = ""
                                    manager.submitPrompt(active.id, text)
                                },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send",
                                    tint = if (draft.isNotBlank()) Color.White else t.textMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
