package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SupportAgent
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.domain.EmailTemplateBuilder
import com.example.firebase.AiVoiceTranscriber
import com.example.firebase.FeedbackMessageDto
import com.example.firebase.FeedbackThreadDto
import com.example.firebase.PlatformCloudConfigDto
import com.example.firebase.PlatformCloudRepository
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Direct Customer / Shop Owner -> Founder Feedback Chat (human-to-human, NOT AI).
 * Supports text, recorded voice notes (playable inline), AI speech-to-text transcripts,
 * and photo attachments via zero-permission Android Photo Picker.
 */
@Composable
fun FounderFeedbackSheet(
    senderRole: String, // "customer" | "shop"
    shopName: String = "",
    config: PlatformCloudConfigDto,
    platformCloud: PlatformCloudRepository,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val user = remember { FirebaseAuth.getInstance().currentUser }
    val senderName = remember(user) {
        user?.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@")
            ?: "PrintEasy User"
    }

    var thread by remember { mutableStateOf<FeedbackThreadDto?>(null) }
    var messages by remember { mutableStateOf<List<FeedbackMessageDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var sending by remember { mutableStateOf(false) }

    var input by remember { mutableStateOf("") }
    var pendingAudioBase64 by remember { mutableStateOf("") }
    var pendingTranscript by remember { mutableStateOf("") }
    var pendingPhotoBase64 by remember { mutableStateOf("") }

    var isRecording by remember { mutableStateOf(false) }
    var recordSecs by remember { mutableIntStateOf(0) }
    var isTranscribing by remember { mutableStateOf(false) }
    var statusErr by remember { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val cs = MaterialTheme.colorScheme
    val fmt = remember { SimpleDateFormat("dd MMM · HH:mm", Locale.US) }

    LaunchedEffect(Unit) {
        platformCloud.ensureMyFeedbackThread(senderRole, shopName).onSuccess { t ->
            thread = t
            platformCloud.fetchFeedbackMessages(t.id).onSuccess { messages = it }
            platformCloud.markFeedbackRead(t.id, asFounder = false)
        }.onFailure { statusErr = it.message ?: "Could not open feedback chat." }
        loading = false
    }

    LaunchedEffect(isRecording) {
        recordSecs = 0
        while (isRecording) {
            delay(1000L)
            recordSecs++
        }
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) runCatching { listState.animateScrollToItem(messages.lastIndex) }
    }

    DisposableEffect(Unit) {
        onDispose { if (isRecording) AiVoiceTranscriber.cancelRecording() }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val encoded = withContext(Dispatchers.IO) { compressImageUriToBase64(context, uri) }
                if (encoded != null) {
                    pendingPhotoBase64 = encoded
                    statusErr = null
                } else {
                    statusErr = "Could not compress selected photo. Try a smaller image."
                }
            }
        }
    }

    val startRec: () -> Unit = {
        statusErr = null
        AiVoiceTranscriber.startRecording(context)
            .onSuccess { isRecording = true }
            .onFailure { statusErr = it.message ?: "Microphone unavailable." }
    }

    val stopRec: (alsoTranscribe: Boolean) -> Unit = { alsoTranscribe ->
        val file = AiVoiceTranscriber.stopRecording()
        isRecording = false
        if (file == null) {
            statusErr = "Recording too short."
        } else {
            val b64 = AiVoiceTranscriber.encodeCompactBase64(file)
            if (b64 != null) {
                pendingAudioBase64 = b64
            } else {
                statusErr = "Voice clip is too large to attach — transcribing text instead."
            }
            if (alsoTranscribe) {
                isTranscribing = true
                scope.launch {
                    AiVoiceTranscriber.transcribeAudioFile(file)
                        .onSuccess { tx ->
                            pendingTranscript = tx
                            input = if (input.isBlank()) tx else "$input $tx"
                        }
                        .onFailure { statusErr = it.message ?: "Could not transcribe voice note." }
                    file.delete()
                    isTranscribing = false
                }
            } else {
                file.delete()
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRec()
        else statusErr = "Microphone permission is needed to record voice notes."
    }

    val sendMsg: () -> Unit = {
        val activeThread = thread
        if (activeThread != null && !sending && (input.isNotBlank() || pendingAudioBase64.isNotBlank() || pendingPhotoBase64.isNotBlank())) {
            val textOut = input.trim()
            val txOut = pendingTranscript.trim()
            val audioOut = pendingAudioBase64
            val photoOut = pendingPhotoBase64
            sending = true
            scope.launch {
                platformCloud.sendFeedbackMessage(
                    threadId = activeThread.id,
                    senderRole = if (senderRole == "shop") "shop" else "customer",
                    senderName = senderName,
                    text = textOut,
                    voiceTranscript = txOut,
                    audioBase64 = audioOut,
                    photoBase64 = photoOut,
                ).onSuccess {
                    input = ""
                    pendingTranscript = ""
                    pendingAudioBase64 = ""
                    pendingPhotoBase64 = ""
                    platformCloud.fetchFeedbackMessages(activeThread.id).onSuccess { messages = it }
                    onToast("Sent directly to the Founder!")
                }.onFailure {
                    statusErr = it.message ?: "Failed to send message."
                }
                sending = false
            }
        }
    }

    val founderEmail = config.founderEmail.ifBlank { "mwenyabantumwenda@gmail.com" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = cs.surface,
                modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Surface(shape = CircleShape, color = cs.primaryContainer, modifier = Modifier.size(40.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.SupportAgent, contentDescription = null, tint = cs.primary)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Feedback · Chat with Founder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("Direct human support (voice note, text, or photo)", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close feedback") }
                    }

                    // Founder direct contact card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.surfaceVariant.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Contact Founder Directly", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.primary)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                                Text(
                                    founderEmail,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.clickable {
                                        val mail = EmailTemplateBuilder.feedbackAlertToFounder(
                                            founderEmail = founderEmail,
                                            senderName = senderName,
                                            senderRole = senderRole,
                                            senderEmail = user?.email.orEmpty(),
                                            previewMessage = input.ifBlank { "I would like to share feedback about PrintEasy." },
                                            hasAudio = pendingAudioBase64.isNotBlank(),
                                            hasPhoto = pendingPhotoBase64.isNotBlank(),
                                        )
                                        EmailTemplateBuilder.openEmailDraft(context, mail)
                                    },
                                    color = cs.primary,
                                )
                            }
                            if (config.founderPhone.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                                    Text(
                                        config.founderPhone,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.primary,
                                        modifier = Modifier.clickable {
                                            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${config.founderPhone}"))) }
                                        },
                                    )
                                }
                            }
                            if (config.founderLocation.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(14.dp), tint = cs.onSurfaceVariant)
                                    Text(config.founderLocation, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

                    if (loading) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f).fillMaxWidth().heightIn(min = 120.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (messages.isEmpty()) {
                                item {
                                    Text(
                                        "Share what's working or what needs fixing. You can type, attach a photo, or record a voice note — the Founder receives it directly and gets notified.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 18.dp),
                                    )
                                }
                            }
                            items(messages, key = { it.id }) { msg ->
                                FeedbackMessageBubble(
                                    msg = msg,
                                    isMine = msg.senderRole != "founder",
                                    timeText = msg.createdAt?.toDate()?.let { fmt.format(Date(it.time)) }.orEmpty(),
                                    darkTheme = false,
                                )
                            }
                        }
                    }

                    // Pending attachment previews
                    if (pendingAudioBase64.isNotBlank() || pendingPhotoBase64.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (pendingAudioBase64.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(8.dp), color = cs.primaryContainer) {
                                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Voice note ready", style = MaterialTheme.typography.labelSmall)
                                        IconButton(onClick = { pendingAudioBase64 = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove voice", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                            if (pendingPhotoBase64.isNotBlank()) {
                                Surface(shape = RoundedCornerShape(8.dp), color = cs.secondaryContainer) {
                                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Photo ready", style = MaterialTheme.typography.labelSmall)
                                        IconButton(onClick = { pendingPhotoBase64 = "" }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove photo", modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isRecording) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Recording voice note… ${recordSecs}s", style = MaterialTheme.typography.labelMedium, color = cs.onErrorContainer, modifier = Modifier.weight(1f))
                                TextButton(onClick = { stopRec(false) }) { Text("Voice Only") }
                                TextButton(onClick = { stopRec(true) }) { Text("+ Transcribe") }
                            }
                        }
                    }
                    if (isTranscribing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text("Transcribing voice note…", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    }
                    statusErr?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = cs.error) }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.testTag("feedback_photo_button"),
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = "Attach photo", tint = cs.primary)
                        }
                        IconButton(
                            onClick = {
                                if (isRecording) {
                                    stopRec(true)
                                } else {
                                    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (ok) startRec() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier.testTag("feedback_mic_button"),
                        ) {
                            Icon(
                                if (isRecording) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isRecording) "Stop recording" else "Record voice note",
                                tint = if (isRecording) cs.error else cs.primary,
                            )
                        }
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            placeholder = { Text("Write feedback to Founder…") },
                            maxLines = 3,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f).testTag("feedback_input"),
                        )
                        IconButton(
                            onClick = sendMsg,
                            enabled = !sending,
                            modifier = Modifier.testTag("feedback_send_button"),
                        ) {
                            if (sending) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Send feedback", tint = cs.primary)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val mail = EmailTemplateBuilder.feedbackAlertToFounder(
                                founderEmail = founderEmail,
                                senderName = senderName,
                                senderRole = senderRole,
                                senderEmail = user?.email.orEmpty(),
                                previewMessage = input.ifBlank { messages.lastOrNull()?.text ?: "Feedback submitted in PrintEasy" },
                                hasAudio = pendingAudioBase64.isNotBlank() || messages.any { it.audioBase64.isNotBlank() },
                                hasPhoto = pendingPhotoBase64.isNotBlank() || messages.any { it.photoBase64.isNotBlank() },
                            )
                            EmailTemplateBuilder.openEmailDraft(context, mail)
                        },
                        modifier = Modifier.fillMaxWidth().height(40.dp),
                    ) {
                        Icon(Icons.Rounded.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send Email Alert to Founder", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
fun FeedbackMessageBubble(
    msg: FeedbackMessageDto,
    isMine: Boolean,
    timeText: String,
    darkTheme: Boolean,
) {
    val context = LocalContext.current
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { player?.release() }
            player = null
        }
    }

    val bg = when {
        isMine && darkTheme -> Color(0xFFF59E0B).copy(alpha = 0.25f)
        isMine -> MaterialTheme.colorScheme.primaryContainer
        darkTheme -> Color(0xFF1E293B)
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val ink = if (darkTheme) Color(0xFFF8FAFC) else MaterialTheme.colorScheme.onSurface
    val muted = if (darkTheme) Color(0xFF94A3B8) else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = if (isMine) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            modifier = Modifier.fillMaxWidth(0.86f),
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text(msg.senderName.ifBlank { msg.senderRole.uppercase() }, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ink)
                    if (timeText.isNotBlank()) Text(timeText, style = MaterialTheme.typography.labelSmall, color = muted)
                }
                if (msg.photoBase64.isNotBlank()) {
                    val bmp = remember(msg.photoBase64) {
                        runCatching {
                            val bytes = Base64.decode(msg.photoBase64, Base64.NO_WRAP)
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        }.getOrNull()
                    }
                    bmp?.let {
                        Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "Feedback attachment photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(10.dp)),
                        )
                    }
                }
                if (msg.audioBase64.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            if (playing) {
                                runCatching { player?.stop(); player?.release() }
                                player = null
                                playing = false
                            } else {
                                runCatching {
                                    val tmp = File(context.cacheDir, "fb_play_${msg.id.ifBlank { "clip" }}.m4a")
                                    tmp.writeBytes(Base64.decode(msg.audioBase64, Base64.NO_WRAP))
                                    val mp = MediaPlayer().apply {
                                        setDataSource(tmp.absolutePath)
                                        setOnCompletionListener {
                                            playing = false
                                            it.release()
                                            player = null
                                        }
                                        prepare()
                                        start()
                                    }
                                    player = mp
                                    playing = true
                                }
                            }
                        },
                        modifier = Modifier.height(38.dp),
                    ) {
                        Icon(if (playing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (playing) "Stop Voice Note" else "Play Voice Note", style = MaterialTheme.typography.labelSmall, color = ink)
                    }
                }
                if (msg.text.isNotBlank()) {
                    Text(msg.text, style = MaterialTheme.typography.bodySmall, color = ink)
                }
                if (msg.voiceTranscript.isNotBlank() && msg.voiceTranscript != msg.text) {
                    Text("Transcript: ${msg.voiceTranscript}", style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
        }
    }
}

private fun compressImageUriToBase64(context: android.content.Context, uri: Uri): String? = runCatching {
    val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val maxSide = 720
    val scale = minOf(1f, maxSide.toFloat() / maxOf(raw.width, raw.height).coerceAtLeast(1))
    val resized = if (scale < 1f) {
        Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt().coerceAtLeast(1), (raw.height * scale).toInt().coerceAtLeast(1), true)
    } else raw
    val out = ByteArrayOutputStream()
    resized.compress(Bitmap.CompressFormat.JPEG, 70, out)
    if (resized != raw) raw.recycle()
    resized.recycle()
    val bytes = out.toByteArray()
    if (bytes.size > 240_000) return null
    Base64.encodeToString(bytes, Base64.NO_WRAP)
}.getOrNull()
