package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.firebase.AiCopilotManager
import com.example.firebase.AiLinkAction
import com.example.firebase.AiRoleScope
import com.example.firebase.AiVoiceTranscriber
import com.example.firebase.RoleAiReply
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Persistent background mini-banner displayed when PrintEasy Copilot is minimized
 * so the user sees live progress or unread replies while working elsewhere in the app.
 */
@Composable
fun CopilotMiniBanner(
    role: AiRoleScope,
    darkTheme: Boolean = false,
    onExpand: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val copilot by AiCopilotManager.stateFor(context, role).collectAsState()
    val showBanner = !copilot.isOpen && copilot.isMinimized && (copilot.isGenerating || copilot.hasUnreadReply)
    val accent = roleAccentColor(role)

    AnimatedVisibility(
        visible = showBanner,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier,
    ) {
        Surface(
            onClick = onExpand,
            shape = RoundedCornerShape(14.dp),
            color = if (darkTheme) Color(0xFF1E293B) else MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.2.dp, accent.copy(alpha = 0.6f)),
            shadowElevation = 4.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("copilot_mini_banner"),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (copilot.isGenerating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            copilot.isGenerating -> "PrintEasy Copilot is replying…"
                            copilot.hasUnreadReply -> "PrintEasy Copilot reply ready"
                            else -> "Chat minimized"
                        },
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (darkTheme) Color.White else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = copilot.activeThread?.title?.ifBlank { "Tap to resume conversation" } ?: "Tap to resume conversation",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (darkTheme) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(onClick = onExpand) {
                    Text("Open", color = accent, fontWeight = FontWeight.Bold)
                }
                if (!copilot.isGenerating) {
                    IconButton(onClick = onDismissBanner, modifier = Modifier.size(40.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Hide chat banner",
                            tint = if (darkTheme) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * PrintEasy Copilot sheet with:
 * - Persistent chat history list (switch chats, start new chat, delete)
 * - Drag-up / button Full-Screen mode on Customer, Shop Owner, Staff, and Founder
 * - Drag-down / button Minimize that keeps AI replying in the background
 * - Microphone voice recording + Firebase AI Logic audio transcription into editable input
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoleAiAssistantSheet(
    role: AiRoleScope,
    darkTheme: Boolean = false,
    onAsk: suspend (String) -> Result<RoleAiReply>,
    onNavigateLink: ((AiLinkAction) -> Unit)? = null,
    onUseDraft: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val copilot by AiCopilotManager.stateFor(context, role).collectAsState()
    val listState = rememberLazyListState()

    var showHistory by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var copiedBanner by remember { mutableStateOf<String?>(null) }

    // Voice recording & Firebase AI Logic transcription state
    var isRecording by remember { mutableStateOf(false) }
    var isTranscribing by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var voiceError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(role) {
        AiCopilotManager.open(context, role)
    }

    LaunchedEffect(isRecording) {
        recordSeconds = 0
        while (isRecording) {
            delay(1000L)
            recordSeconds++
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (isRecording) AiVoiceTranscriber.cancelRecording()
        }
    }

    val startMicRecording: () -> Unit = {
        voiceError = null
        AiVoiceTranscriber.startRecording(context)
            .onSuccess { isRecording = true }
            .onFailure { voiceError = it.message ?: "Could not start microphone." }
    }

    val stopAndTranscribe: () -> Unit = {
        val file = AiVoiceTranscriber.stopRecording()
        isRecording = false
        if (file == null) {
            voiceError = "Recording too short — hold/speak a little longer."
        } else {
            isTranscribing = true
            scope.launch {
                val res = AiVoiceTranscriber.transcribeAudioFile(file)
                file.delete()
                res.onSuccess { transcript ->
                    input = if (input.isBlank()) transcript else "$input $transcript"
                    voiceError = null
                }.onFailure { err ->
                    voiceError = err.message ?: "Transcription failed."
                }
                isTranscribing = false
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startMicRecording()
        else voiceError = "Microphone permission is needed for voice input."
    }

    val activeThread = copilot.activeThread
    val messages = activeThread?.messages.orEmpty()
    val loading = copilot.isGenerating && copilot.generatingThreadId == activeThread?.id

    val accentColor = roleAccentColor(role)
    val sheetBg = if (darkTheme) Color(0xFF0F172A) else MaterialTheme.colorScheme.surface
    val cardBg = if (darkTheme) Color(0xFF1E293B) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val inkColor = if (darkTheme) Color(0xFFF8FAFC) else MaterialTheme.colorScheme.onSurface
    val mutedColor = if (darkTheme) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant
    val timeFmt = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.US) }

    LaunchedEffect(messages.size, activeThread?.id) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }

    val sendQuestion: (String) -> Unit = { raw ->
        val q = raw.trim()
        if (q.isNotEmpty() && !copilot.isGenerating) {
            input = ""
            copiedBanner = null
            voiceError = null
            showHistory = false
            AiCopilotManager.sendQuestionInBackground(context, role, q, onAsk)
        }
    }

    val minimizeAndClose: () -> Unit = {
        AiCopilotManager.minimize(context, role)
        onDismiss()
    }

    Dialog(
        onDismissRequest = minimizeAndClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (copilot.isFullScreen) sheetBg else Color.Black.copy(alpha = 0.45f)),
            contentAlignment = if (copilot.isFullScreen) Alignment.Center else Alignment.BottomCenter,
        ) {
            Surface(
                shape = if (copilot.isFullScreen) RoundedCornerShape(0.dp) else RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = sheetBg,
                modifier = if (copilot.isFullScreen) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.76f)
                },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (copilot.isFullScreen) Modifier.statusBarsPadding() else Modifier)
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 12.dp),
                ) {
                    // Drag handle: swipe UP to expand full screen, swipe DOWN to minimize in background
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(copilot.isFullScreen) {
                                var totalDrag = 0f
                                detectVerticalDragGestures(
                                    onDragStart = { totalDrag = 0f },
                                    onVerticalDrag = { _, dragAmount -> totalDrag += dragAmount },
                                    onDragEnd = {
                                        when {
                                            totalDrag < -70f && !copilot.isFullScreen -> AiCopilotManager.toggleFullScreen(context, role, true)
                                            totalDrag > 90f && copilot.isFullScreen -> AiCopilotManager.toggleFullScreen(context, role, false)
                                            totalDrag > 90f && !copilot.isFullScreen -> minimizeAndClose()
                                        }
                                    },
                                )
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(mutedColor.copy(alpha = 0.4f)),
                        )
                    }

                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.14f),
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = accentColor, modifier = Modifier.size(20.dp))
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                role.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = inkColor,
                                maxLines = 1,
                            )
                            Text(
                                if (showHistory) "Past conversations (${copilot.threads.size})"
                                else (activeThread?.title ?: "New Chat"),
                                style = MaterialTheme.typography.labelSmall,
                                color = mutedColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { showHistory = !showHistory },
                            modifier = Modifier.testTag("ai_history_toggle"),
                        ) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = "Chat history",
                                tint = if (showHistory) accentColor else mutedColor,
                            )
                        }
                        IconButton(
                            onClick = {
                                AiCopilotManager.startNewChat(context, role)
                                showHistory = false
                            },
                            modifier = Modifier.testTag("ai_new_chat_button"),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "New chat", tint = mutedColor)
                        }
                        IconButton(
                            onClick = { AiCopilotManager.toggleFullScreen(context, role) },
                            modifier = Modifier.testTag("ai_fullscreen_toggle"),
                        ) {
                            Icon(
                                if (copilot.isFullScreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                                contentDescription = if (copilot.isFullScreen) "Exit full screen" else "Full screen",
                                tint = mutedColor,
                            )
                        }
                        IconButton(
                            onClick = minimizeAndClose,
                            modifier = Modifier.testTag("ai_sheet_minimize"),
                        ) {
                            Icon(Icons.Rounded.Minimize, contentDescription = "Minimize chat", tint = mutedColor)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    if (showHistory) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Chat History", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = inkColor)
                            OutlinedButton(
                                onClick = {
                                    AiCopilotManager.startNewChat(context, role)
                                    showHistory = false
                                },
                                modifier = Modifier.height(40.dp),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Chat")
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (copilot.threads.isEmpty()) {
                                item {
                                    Text(
                                        "No saved chats yet. Start asking questions and your conversations will be saved automatically.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = mutedColor,
                                        modifier = Modifier.padding(vertical = 20.dp),
                                    )
                                }
                            } else {
                                items(copilot.threads, key = { it.id }) { thread ->
                                    val isCurrent = thread.id == activeThread?.id
                                    Surface(
                                        onClick = {
                                            AiCopilotManager.selectThread(context, role, thread.id)
                                            showHistory = false
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (isCurrent) accentColor.copy(alpha = 0.14f) else cardBg,
                                        border = BorderStroke(1.dp, if (isCurrent) accentColor else mutedColor.copy(alpha = 0.2f)),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    thread.title.ifBlank { "New Chat" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = inkColor,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    "${thread.messages.size} msgs · ${timeFmt.format(Date(thread.updatedAtMillis))}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = mutedColor,
                                                )
                                            }
                                            IconButton(onClick = { AiCopilotManager.deleteThread(context, role, thread.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete chat", tint = mutedColor)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        // Suggestion chips only
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            role.quickPrompts.forEach { prompt ->
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = accentColor.copy(alpha = 0.1f),
                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
                                    modifier = Modifier.clickable(enabled = !copilot.isGenerating) { sendQuestion(prompt) },
                                ) {
                                    Text(
                                        prompt,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (darkTheme) Color.White else accentColor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .heightIn(min = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (messages.isEmpty() && !loading) {
                                item {
                                    Text(
                                        "Tap a suggestion above, type a message, or tap the mic to talk. Swipe down anytime to keep chatting in the background.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = mutedColor,
                                        modifier = Modifier.padding(vertical = 24.dp),
                                    )
                                }
                            }

                            items(messages, key = { it.id }) { msg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start,
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = when {
                                            msg.isUser -> accentColor
                                            msg.isRefusal -> Color(0xFFF59E0B).copy(alpha = if (darkTheme) 0.18f else 0.12f)
                                            else -> cardBg
                                        },
                                        border = if (msg.isRefusal) BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.4f)) else null,
                                        modifier = Modifier.fillMaxWidth(0.94f),
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                msg.text,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (msg.isUser) Color.White else inkColor,
                                            )
                                            if (msg.bulletPoints.isNotEmpty()) {
                                                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    msg.bulletPoints.forEach { b ->
                                                        Text("• $b", style = MaterialTheme.typography.bodySmall, color = inkColor.copy(alpha = 0.92f))
                                                    }
                                                }
                                            }
                                            if (msg.markdownTable.isNotBlank()) {
                                                MarkdownPipeTable(msg.markdownTable, darkTheme, accentColor, inkColor)
                                            }
                                            if (msg.links.isNotEmpty() && onNavigateLink != null) {
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    msg.links.forEach { link ->
                                                        Surface(
                                                            onClick = { onNavigateLink(link) },
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = accentColor.copy(alpha = if (darkTheme) 0.25f else 0.12f),
                                                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                                            ) {
                                                                Icon(
                                                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                                                    contentDescription = null,
                                                                    tint = if (darkTheme) Color.White else accentColor,
                                                                    modifier = Modifier.size(13.dp),
                                                                )
                                                                Text(
                                                                    link.label,
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = if (darkTheme) Color.White else accentColor,
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                            if (msg.suggestedDraft.isNotBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = if (darkTheme) Color(0xFF0F172A) else Color.White,
                                                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                                        Text("Ready draft", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accentColor)
                                                        Text(msg.suggestedDraft, style = MaterialTheme.typography.bodySmall, color = inkColor)
                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            OutlinedButton(
                                                                onClick = {
                                                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                                    cm?.setPrimaryClip(ClipData.newPlainText("PrintEasy Copilot Draft", msg.suggestedDraft))
                                                                    copiedBanner = "Draft copied"
                                                                },
                                                                modifier = Modifier.height(36.dp),
                                                            ) {
                                                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                                                Spacer(Modifier.width(4.dp))
                                                                Text("Copy", style = MaterialTheme.typography.labelSmall)
                                                            }
                                                            if (onUseDraft != null) {
                                                                OutlinedButton(
                                                                    onClick = { onUseDraft(msg.suggestedDraft) },
                                                                    modifier = Modifier.height(36.dp),
                                                                ) {
                                                                    Text("Use Draft", style = MaterialTheme.typography.labelSmall)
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

                            if (loading) {
                                item {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(vertical = 6.dp),
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accentColor)
                                        Text("Replying… (you can minimize and keep working)", style = MaterialTheme.typography.bodySmall, color = mutedColor)
                                    }
                                }
                            }
                        }

                        copiedBanner?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = accentColor, modifier = Modifier.padding(top = 2.dp))
                        }
                        voiceError?.let {
                            Text(it, style = MaterialTheme.typography.labelSmall, color = Color(0xFFEF4444), modifier = Modifier.padding(top = 2.dp))
                        }
                        if (isRecording) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFEF4444).copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.5f)),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFEF4444)))
                                    Text(
                                        "Listening… ${recordSeconds}s — tap stop to transcribe",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (darkTheme) Color.White else Color(0xFFB91C1C),
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(onClick = {
                                        AiVoiceTranscriber.cancelRecording()
                                        isRecording = false
                                    }) { Text("Cancel") }
                                }
                            }
                        }
                        if (isTranscribing) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 4.dp),
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = accentColor)
                                Text("Transcribing with Firebase AI…", style = MaterialTheme.typography.labelSmall, color = mutedColor)
                            }
                        }

                        Spacer(Modifier.height(6.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            // Mic button (records & transcribes via Firebase AI Logic into editable input)
                            Surface(
                                shape = CircleShape,
                                color = if (isRecording) Color(0xFFEF4444) else accentColor.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(enabled = !isTranscribing) {
                                        if (isRecording) {
                                            stopAndTranscribe()
                                        } else {
                                            val hasPerm = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO,
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasPerm) startMicRecording()
                                            else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                    }
                                    .testTag("ai_mic_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                        contentDescription = if (isRecording) "Stop recording and transcribe" else "Record voice question",
                                        tint = if (isRecording) Color.White else accentColor,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = input,
                                onValueChange = { input = it },
                                placeholder = { Text("Ask or edit transcript…", maxLines = 1) },
                                maxLines = 4,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_sheet_input"),
                            )

                            Surface(
                                shape = CircleShape,
                                color = if (input.isNotBlank() && !copilot.isGenerating) accentColor else accentColor.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .size(48.dp)
                                    .clickable(enabled = input.isNotBlank() && !copilot.isGenerating) { sendQuestion(input) }
                                    .testTag("ai_sheet_send"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send question", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun roleAccentColor(role: AiRoleScope): Color = when (role) {
    AiRoleScope.CUSTOMER -> Color(0xFF0F52BA)
    AiRoleScope.SHOP_OWNER -> Color(0xFF059669)
    AiRoleScope.STAFF -> Color(0xFF0891B2)
    AiRoleScope.FOUNDER -> Color(0xFFF59E0B)
}

@Composable
private fun MarkdownPipeTable(
    rawTable: String,
    darkTheme: Boolean,
    accentColor: Color,
    inkColor: Color,
) {
    val rows = remember(rawTable) {
        rawTable.lines()
            .map { it.trim() }
            .filter { it.contains("|") }
            .filterNot { line -> line.replace("|", "").replace("-", "").replace(":", "").trim().isEmpty() }
            .map { line -> line.trim('|').split('|').map { cell -> cell.trim() } }
            .filter { it.isNotEmpty() }
    }
    if (rows.isEmpty()) return
    val borderColor = if (darkTheme) Color(0xFF334155) else Color(0xFFD1D5DB)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (darkTheme) Color(0xFF0F172A) else Color.White,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            rows.forEachIndexed { rIdx, cells ->
                val isHeader = rIdx == 0
                Row(
                    modifier = Modifier
                        .background(if (isHeader) accentColor.copy(alpha = if (darkTheme) 0.2f else 0.1f) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    cells.forEach { cell ->
                        Text(
                            text = cell,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isHeader) FontWeight.ExtraBold else FontWeight.Normal,
                            ),
                            color = inkColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(min = 56.dp, max = 140.dp),
                        )
                    }
                }
                if (rIdx < rows.lastIndex) {
                    HorizontalDivider(color = borderColor.copy(alpha = 0.6f))
                }
            }
        }
    }
}
