package com.printeasy.desktop.copilot

import org.apache.pdfbox.Loader
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.awt.image.BufferedImage
import java.io.File
import java.util.Locale
import kotlin.math.abs

data class PageInsight(
    val pageNumber: Int, // 1-indexed
    val isColor: Boolean,
    val colorPixelRatio: Double,
    val textSnippet: String,
    val fullText: String,
)

data class DocumentScanResult(
    val file: File,
    val totalPages: Int,
    val pages: List<PageInsight>,
) {
    val colorPages: List<Int> get() = pages.filter { it.isColor }.map { it.pageNumber }
    val bwPages: List<Int> get() = pages.filterNot { it.isColor }.map { it.pageNumber }
}

data class TopicMatch(
    val pageNumber: Int,
    val score: Int,
    val isColor: Boolean,
    val excerpt: String,
)

/**
 * Pure JVM document intelligence powered by Apache PDFBox 3.x.
 * Enables PrintEasy Desktop & Copilot to read, inspect color vs B&W per page,
 * search for topics (e.g. "cell biology"), and render previews with ZERO Adobe dependency.
 */
object DocumentIntelligenceEngine {

    /**
     * Scans all pages of a PDF: extracts text and samples rendered pixels for color saturation.
     */
    fun scanPdf(
        file: File,
        sampleDpi: Float = 48f,
        onProgress: (currentPage: Int, totalPages: Int) -> Unit = { _, _ -> },
    ): DocumentScanResult {
        Loader.loadPDF(file).use { document ->
            val total = document.numberOfPages
            val renderer = PDFRenderer(document)
            val stripper = PDFTextStripper()
            val insights = ArrayList<PageInsight>(total)

            for (index in 0 until total) {
                val pageNum = index + 1
                onProgress(pageNum, total)

                stripper.startPage = pageNum
                stripper.endPage = pageNum
                val text = runCatching { stripper.getText(document).trim() }.getOrDefault("")
                val snippet = text.replace(Regex("\\s+"), " ").take(220)

                val image = renderer.renderImageWithDPI(index, sampleDpi, ImageType.RGB)
                val colorRatio = computeColorPixelRatio(image)
                val isColor = colorRatio >= 0.008 // >= 0.8% saturated pixels counts as color page

                insights += PageInsight(
                    pageNumber = pageNum,
                    isColor = isColor,
                    colorPixelRatio = colorRatio,
                    textSnippet = snippet,
                    fullText = text,
                )
            }
            return DocumentScanResult(file = file, totalPages = total, pages = insights)
        }
    }

    /**
     * Renders a crisp preview thumbnail for the built-in Document Studio.
     */
    fun renderPagePreview(file: File, pageNumber1Indexed: Int, dpi: Float = 110f): BufferedImage {
        Loader.loadPDF(file).use { document ->
            val safeIndex = (pageNumber1Indexed - 1).coerceIn(0, (document.numberOfPages - 1).coerceAtLeast(0))
            return PDFRenderer(document).renderImageWithDPI(safeIndex, dpi, ImageType.RGB)
        }
    }

    /**
     * Matches pages relevant to a natural-language topic (e.g., "cell biology", "chapter 4 mitosis").
     */
    fun findPagesByTopic(scan: DocumentScanResult, rawTopic: String): List<TopicMatch> {
        val stopWords = setOf(
            "the", "and", "for", "with", "that", "this", "from", "only", "pages",
            "page", "print", "having", "about", "info", "information", "on", "in", "of",
        )
        val normalizedPhrase = rawTopic.trim().lowercase(Locale.ROOT)
        val keywords = normalizedPhrase
            .split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()

        if (keywords.isEmpty()) return emptyList()

        return scan.pages.mapNotNull { page ->
            val haystack = page.fullText.lowercase(Locale.ROOT)
            if (haystack.isBlank()) return@mapNotNull null

            var score = 0
            if (normalizedPhrase.length >= 4 && haystack.contains(normalizedPhrase)) {
                score += 10
            }
            for (kw in keywords) {
                var start = 0
                var hits = 0
                while (true) {
                    val found = haystack.indexOf(kw, start)
                    if (found < 0) break
                    hits += 1
                    start = found + kw.length
                    if (hits >= 8) break
                }
                if (hits > 0) score += hits * 2
            }

            if (score <= 0) null else {
                val firstKeyword = keywords.firstOrNull { haystack.contains(it) } ?: keywords.first()
                val idx = haystack.indexOf(firstKeyword).coerceAtLeast(0)
                val excerptStart = (idx - 50).coerceAtLeast(0)
                val excerptEnd = (idx + 120).coerceAtMost(page.fullText.length)
                val excerpt = page.fullText
                    .substring(excerptStart, excerptEnd)
                    .replace(Regex("\\s+"), " ")
                    .trim()
                TopicMatch(
                    pageNumber = page.pageNumber,
                    score = score,
                    isColor = page.isColor,
                    excerpt = excerpt,
                )
            }
        }.sortedWith(compareBy<TopicMatch> { it.pageNumber })
    }

    /**
     * Converts [1, 2, 3, 7, 10, 11] into compact print range "1-3, 7, 10-11".
     */
    fun formatCompactRanges(pages: List<Int>): String {
        val sorted = pages.filter { it > 0 }.distinct().sorted()
        if (sorted.isEmpty()) return "None"
        val ranges = mutableListOf<String>()
        var start = sorted.first()
        var prev = start
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            if (current == prev + 1) {
                prev = current
            } else {
                ranges += if (start == prev) "$start" else "$start-$prev"
                start = current
                prev = current
            }
        }
        ranges += if (start == prev) "$start" else "$start-$prev"
        return ranges.joinToString(", ")
    }

    private fun computeColorPixelRatio(image: BufferedImage): Double {
        val w = image.width
        val h = image.height
        val step = 2
        var sampled = 0
        var chromatic = 0

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val rgb = image.getRGB(x, y)
                val r = (rgb shr 16) and 0xFF
                val g = (rgb shr 8) and 0xFF
                val b = rgb and 0xFF
                val spread = maxOf(abs(r - g), abs(g - b), abs(r - b))
                if (spread > 26) chromatic += 1
                sampled += 1
                x += step
            }
            y += step
        }
        return if (sampled == 0) 0.0 else chromatic.toDouble() / sampled.toDouble()
    }
}
