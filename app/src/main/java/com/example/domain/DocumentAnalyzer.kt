package com.example.domain

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

data class DocumentAnalysisResult(
    val storedFileName: String,
    val displayFileName: String,
    val absolutePath: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val totalPages: Int,
    val colorPages: Int,
    val bwPages: Int,
    val detectionMethod: String,
)

/**
 * Saves uploaded documents safely inside app-private storage and performs
 * real offline PDF page counting + color-content sampling via PdfRenderer.
 */
object DocumentAnalyzer {

    private val ALLOWED_EXTENSIONS = setOf(
        "pdf", "png", "jpg", "jpeg", "webp", "txt",
        "doc", "docx", "ppt", "pptx", "xls", "xlsx", "csv", "rtf", "odt", "zip",
    )

    fun getUploadsDir(filesDir: File): File {
        return File(filesDir, "print_jobs").apply {
            if (!exists()) mkdirs()
        }
    }

    fun sanitizeFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
        return cleaned.ifBlank { "document.pdf" }
    }

    fun extensionOf(fileName: String): String {
        return fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
    }

    fun isAllowedExtension(fileName: String): Boolean {
        val ext = extensionOf(fileName)
        return ext.isEmpty() || ext in ALLOWED_EXTENSIONS
    }

    fun guessMimeType(fileName: String): String = when (extensionOf(fileName)) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "txt" -> "text/plain"
        "csv" -> "text/csv"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "zip" -> "application/zip"
        else -> "application/octet-stream"
    }

    fun saveStream(filesDir: File, originalName: String, input: InputStream): File {
        val safeName = sanitizeFileName(originalName)
        val ext = extensionOf(safeName).ifEmpty { "pdf" }
        val baseWithoutExt = safeName.substringBeforeLast('.', safeName).take(48)
        val uniqueName = "${UUID.randomUUID().toString().take(8)}_${baseWithoutExt}.$ext"
        val dest = File(getUploadsDir(filesDir), uniqueName)

        try {
            dest.outputStream().buffered(64 * 1024).use { out ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buf)
                    if (read == -1) break
                    out.write(buf, 0, read)
                }
                out.flush()
            }
        } catch (e: Exception) {
            dest.delete()
            throw e
        }
        return dest
    }

    fun saveBytes(filesDir: File, originalName: String, bytes: ByteArray): File {
        return bytes.inputStream().use { saveStream(filesDir, originalName, it) }
    }

    fun analyzeFile(file: File, displayFileName: String): DocumentAnalysisResult {
        val ext = extensionOf(displayFileName).ifEmpty { extensionOf(file.name) }
        val mime = guessMimeType(displayFileName)

        return when {
            ext == "pdf" -> analyzePdf(file, displayFileName, mime)
            ext in setOf("png", "jpg", "jpeg", "webp") -> analyzeImage(file, displayFileName, mime)
            ext == "txt" -> analyzeText(file, displayFileName, mime)
            else -> DocumentAnalysisResult(
                storedFileName = file.name,
                displayFileName = displayFileName,
                absolutePath = file.absolutePath,
                mimeType = mime,
                fileSizeBytes = file.length(),
                totalPages = 1,
                colorPages = 0,
                bwPages = 1,
                detectionMethod = "default",
            )
        }
    }

    private fun analyzePdf(file: File, displayName: String, mime: String): DocumentAnalysisResult {
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pageCount = renderer.pageCount.coerceAtLeast(1)
                    // Inspect every page up to 100 pages for exact B&W vs Color counts; proportionally estimate only above 100.
                    val sampleLimit = minOf(pageCount, 100)
                    var sampledColor = 0
                    for (i in 0 until sampleLimit) {
                        val pageIdx = if (pageCount <= sampleLimit) i else ((i.toFloat() / sampleLimit) * pageCount).toInt().coerceIn(0, pageCount - 1)
                        renderer.openPage(pageIdx).use { page ->
                            val w = 96
                            val h = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * w)
                                .toInt()
                                .coerceIn(64, 160)
                            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(Color.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                if (bitmapHasColor(bitmap)) sampledColor++
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                    val estimatedColor = if (pageCount <= sampleLimit) {
                        sampledColor
                    } else {
                        kotlin.math.round((sampledColor.toFloat() / sampleLimit) * pageCount).toInt()
                            .coerceIn(0, pageCount)
                    }
                    DocumentAnalysisResult(
                        storedFileName = file.name,
                        displayFileName = displayName,
                        absolutePath = file.absolutePath,
                        mimeType = mime,
                        fileSizeBytes = file.length(),
                        totalPages = pageCount,
                        colorPages = estimatedColor,
                        bwPages = (pageCount - estimatedColor).coerceAtLeast(0),
                        detectionMethod = if (pageCount <= sampleLimit) "PdfRenderer (exact)" else "PdfRenderer (100p sample)",
                    )
                }
            }
        } catch (_: Exception) {
            DocumentAnalysisResult(
                storedFileName = file.name,
                displayFileName = displayName,
                absolutePath = file.absolutePath,
                mimeType = mime,
                fileSizeBytes = file.length(),
                totalPages = 1,
                colorPages = 0,
                bwPages = 1,
                detectionMethod = "fallback",
            )
        }
    }

    private fun analyzeImage(file: File, displayName: String, mime: String): DocumentAnalysisResult {
        val hasColor = try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts)
            if (bitmap != null) {
                try {
                    bitmapHasColor(bitmap)
                } finally {
                    bitmap.recycle()
                }
            } else true
        } catch (_: Exception) {
            true
        }
        return DocumentAnalysisResult(
            storedFileName = file.name,
            displayFileName = displayName,
            absolutePath = file.absolutePath,
            mimeType = mime,
            fileSizeBytes = file.length(),
            totalPages = 1,
            colorPages = if (hasColor) 1 else 0,
            bwPages = if (hasColor) 0 else 1,
            detectionMethod = "image_scan",
        )
    }

    private fun analyzeText(file: File, displayName: String, mime: String): DocumentAnalysisResult {
        val lines = try {
            file.useLines { it.count() }
        } catch (_: Exception) {
            1
        }
        val estimatedPages = ((lines + 44) / 45).coerceAtLeast(1)
        return DocumentAnalysisResult(
            storedFileName = file.name,
            displayFileName = displayName,
            absolutePath = file.absolutePath,
            mimeType = mime,
            fileSizeBytes = file.length(),
            totalPages = estimatedPages,
            colorPages = 0,
            bwPages = estimatedPages,
            detectionMethod = "text_lines",
        )
    }

    /**
     * Checks if a significant fraction of pixels have visible chroma (not grayscale).
     */
    private fun bitmapHasColor(bitmap: Bitmap): Boolean {
        val stepX = (bitmap.width / 28).coerceAtLeast(1)
        val stepY = (bitmap.height / 28).coerceAtLeast(1)
        var colorPixels = 0
        var totalSampled = 0
        var y = 0
        while (y < bitmap.height) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                val diff = maxOf(abs(r - g), abs(g - b), abs(r - b))
                if (diff > 24) colorPixels++
                totalSampled++
                x += stepX
            }
            y += stepY
        }
        return totalSampled > 0 && colorPixels.toFloat() / totalSampled > 0.015f
    }

    /**
     * Deletes uploaded files older than [retentionHours] for customer privacy.
     */
    fun purgeExpiredFiles(filesDir: File, retentionHours: Int): Int {
        val dir = getUploadsDir(filesDir)
        val cutoff = System.currentTimeMillis() - (retentionHours.coerceAtLeast(1) * 3_600_000L)
        var deleted = 0
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff && file.delete()) {
                deleted++
            }
        }
        return deleted
    }
}
