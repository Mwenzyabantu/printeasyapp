package com.example.firebase

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.util.Base64
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File

/**
 * Records microphone audio locally into a compact AAC (.m4a) file and transcribes it
 * accurately via Firebase AI Logic multimodal audio understanding (no API key needed).
 * Also produces Base64 payloads for voice notes sent to the Founder feedback inbox.
 */
object AiVoiceTranscriber {

    private var activeRecorder: MediaRecorder? = null
    private var activeFile: File? = null

    fun startRecording(context: Context): Result<File> = runCatching {
        stopRecording()
        val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        recorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(32_000)
            setAudioSamplingRate(16_000)
            setMaxDuration(120_000)
            setOutputFile(outFile.absolutePath)
            prepare()
            start()
        }
        activeRecorder = recorder
        activeFile = outFile
        outFile
    }

    fun stopRecording(): File? {
        val file = activeFile
        val rec = activeRecorder
        activeRecorder = null
        activeFile = null
        if (rec != null) {
            runCatching { rec.stop() }
            runCatching { rec.release() }
        }
        return file?.takeIf { it.exists() && it.length() > 128L }
    }

    fun cancelRecording() {
        val file = stopRecording()
        file?.delete()
    }

    suspend fun transcribeAudioFile(file: File): Result<String> = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() == 0L) {
            return@withContext Result.failure(IllegalStateException("Recording was empty. Please try speaking again."))
        }
        val bytes = runCatching { file.readBytes() }.getOrElse {
            return@withContext Result.failure(IllegalStateException("Could not read audio recording."))
        }
        if (bytes.size > 10 * 1024 * 1024) {
            return@withContext Result.failure(IllegalStateException("Recording is too long. Please keep clips under 2 minutes."))
        }
        try {
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = RoleAiGuard.FAST_MODEL,
                generationConfig = generationConfig {
                    temperature = 0.0f
                    maxOutputTokens = 1024
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                },
            )
            val prompt = content {
                inlineData(bytes, "audio/mp4")
                text(
                    "Transcribe this spoken audio verbatim into clean, properly punctuated text. " +
                        "Return ONLY the exact transcript text with no commentary, labels, or quotes. " +
                        "If no clear speech is audible, return an empty string."
                )
            }
            val transcript = withTimeout(25_000L) {
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            if (transcript.isBlank()) {
                Result.failure(IllegalStateException("Could not hear clear speech. Please try again closer to the mic."))
            } else {
                Result.success(transcript)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Transcription service unavailable right now. Check your internet connection."))
        }
    }

    fun encodeCompactBase64(file: File, maxBytes: Int = 280_000): String? = runCatching {
        if (!file.exists() || file.length() > maxBytes) return null
        Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
    }.getOrNull()
}
