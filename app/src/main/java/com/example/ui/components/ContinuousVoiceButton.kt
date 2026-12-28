package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.firebase.ShopAiAssistant
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Silent, user-controlled in-app voice recorder + AI transcription.
 * Does NOT use Google SpeechRecognizer at all — zero chimes, zero premature cutoffs!
 * Records compact AAC/M4A audio via MediaRecorder while showing a live waveform and timer,
 * and ONLY stops when the user explicitly taps Stop (or Cancel).
 */
@Composable
fun ContinuousVoiceControl(
    aiAssistant: ShopAiAssistant,
    isRecording: Boolean,
    isTranscribing: Boolean,
    onRecordingChange: (Boolean) -> Unit,
    onTranscribingChange: (Boolean) -> Unit,
    onAmplitude: (Float) -> Unit,
    onElapsedSeconds: (Int) -> Unit,
    onTranscriptReady: (String) -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var recorderRef by remember { mutableStateOf<MediaRecorder?>(null) }
    var audioFileRef by remember { mutableStateOf<File?>(null) }

    fun releaseRecorder(deleteFile: Boolean) {
        val r = recorderRef
        recorderRef = null
        if (r != null) {
            runCatching { r.stop() }
            runCatching { r.reset() }
            runCatching { r.release() }
        }
        if (deleteFile) {
            audioFileRef?.let { runCatching { it.delete() } }
            audioFileRef = null
        }
    }

    fun startRecording() {
        releaseRecorder(deleteFile = true)
        val outFile = File(context.cacheDir, "printeasy_voice_${System.currentTimeMillis()}.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        val started = runCatching {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioSamplingRate(16_000)
            recorder.setAudioEncodingBitRate(32_000)
            recorder.setAudioChannels(1)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            recorder.start()
        }.isSuccess

        if (!started) {
            runCatching { recorder.release() }
            runCatching { outFile.delete() }
            onMessage("Could not start microphone. Check mic permission and try again.")
            return
        }
        recorderRef = recorder
        audioFileRef = outFile
        onElapsedSeconds(0)
        onAmplitude(0f)
        onRecordingChange(true)
    }

    fun cancelRecording() {
        onRecordingChange(false)
        onAmplitude(0f)
        onElapsedSeconds(0)
        releaseRecorder(deleteFile = true)
        onMessage("Recording cancelled.")
    }

    fun stopAndTranscribe() {
        val file = audioFileRef
        onRecordingChange(false)
        onAmplitude(0f)
        releaseRecorder(deleteFile = false)

        if (file == null || !file.exists() || file.length() < 512L) {
            file?.let { runCatching { it.delete() } }
            audioFileRef = null
            onMessage("Recording was too short — tap Speak and try again.")
            return
        }

        onTranscribingChange(true)
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { file.readBytes() }.getOrElse { ByteArray(0) }
            }
            // Always clean up temp audio file right away.
            runCatching { file.delete() }
            audioFileRef = null

            if (bytes.isEmpty()) {
                onTranscribingChange(false)
                onMessage("Could not read recording. Please try again.")
                return@launch
            }
            if (bytes.size > 18 * 1024 * 1024) {
                onTranscribingChange(false)
                onMessage("Recording is too long (over 18 MB). Please record a shorter clip.")
                return@launch
            }

            aiAssistant.transcribeAudio(bytes, "audio/mp4").fold(
                onSuccess = { transcript ->
                    val clean = transcript.trim()
                    if (clean.isEmpty()) {
                        onMessage("No speech detected — check your mic and speak clearly.")
                    } else {
                        onTranscriptReady(clean)
                        onMessage("Voice transcribed! Review your text or tap Fill Form with AI.")
                    }
                },
                onFailure = { err ->
                    onMessage(err.localizedMessage ?: "Transcription failed. Check internet and try again.")
                },
            )
            onTranscribingChange(false)
        }
    }

    // Live amplitude + timer loop (silent local polling, zero beeps).
    LaunchedEffect(isRecording) {
        if (!isRecording) return@LaunchedEffect
        var elapsedMs = 0L
        while (isRecording) {
            val amp = runCatching { recorderRef?.maxAmplitude ?: 0 }.getOrDefault(0)
            // Normalize 0..32767 to 0..1 with slight perceptual curve.
            val norm = (amp / 14_000f).coerceIn(0f, 1f)
            onAmplitude(norm)
            onElapsedSeconds((elapsedMs / 1000L).toInt())
            delay(90L)
            elapsedMs += 90L
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) startRecording() else onMessage("Microphone permission denied — allow mic access to record.")
    }

    DisposableEffect(Unit) {
        onDispose {
            releaseRecorder(deleteFile = true)
        }
    }

    when {
        isTranscribing -> {
            OutlinedButton(
                onClick = {},
                enabled = false,
                shape = RoundedCornerShape(12.dp),
                modifier = modifier.height(48.dp).testTag("smart_setup_transcribing"),
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Transcribing…")
            }
        }

        !isRecording -> {
            OutlinedButton(
                onClick = {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO,
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) startRecording() else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = modifier.height(48.dp).testTag("smart_setup_voice_button"),
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = "Start silent recording", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Speak")
            }
        }

        else -> {
            Row(
                modifier = modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = { cancelRecording() },
                    modifier = Modifier.testTag("smart_setup_cancel_voice_button"),
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Cancel recording",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = { stopAndTranscribe() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("smart_setup_stop_voice_button"),
                ) {
                    Icon(Icons.Rounded.Stop, contentDescription = "Stop recording and transcribe", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Stop & Transcribe")
                }
            }
        }
    }
}

@Composable
fun ListeningLiveBanner(
    visible: Boolean,
    amplitude: Float,
    elapsedSeconds: Int,
) {
    val cs = MaterialTheme.colorScheme
    val pulse = rememberInfiniteTransition(label = "rec_pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "dot_alpha",
    )

    val bars = remember { mutableStateListOf<Float>().apply { repeat(22) { add(0.12f) } } }
    LaunchedEffect(amplitude, visible) {
        if (!visible) return@LaunchedEffect
        bars.removeAt(0)
        bars.add(amplitude.coerceIn(0.08f, 1f))
    }

    val mm = elapsedSeconds / 60
    val ss = elapsedSeconds % 60
    val timerText = "%d:%02d".format(mm, ss)

    AnimatedVisibility(visible = visible) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.errorContainer.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .alpha(dotAlpha)
                                .background(cs.error, CircleShape),
                        )
                        Text(
                            text = "Recording (silent, no cutoff)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onErrorContainer,
                        )
                    }
                    Text(
                        text = timerText,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = cs.error,
                    )
                }

                // Real-time audio waveform meter
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    bars.forEach { level ->
                        val barH = (4f + level * 24f).dp
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(barH)
                                .clip(RoundedCornerShape(999.dp))
                                .background(cs.error.copy(alpha = 0.45f + level * 0.55f)),
                        )
                    }
                }
            }
        }
    }
}
