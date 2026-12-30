package com.printeasy.desktop.print

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.printing.PDFPageable
import java.awt.print.PrinterJob
import java.io.File
import javax.print.PrintService
import javax.print.PrintServiceLookup
import javax.print.attribute.HashPrintRequestAttributeSet
import javax.print.attribute.standard.Chromaticity
import javax.print.attribute.standard.Copies
import javax.print.attribute.standard.MediaSizeName
import javax.print.attribute.standard.OrientationRequested
import javax.print.attribute.standard.Sides

data class DetectedPrinter(
    val name: String,
    val isDefault: Boolean,
    val supportsColor: Boolean,
    val supportsDuplex: Boolean,
)

enum class PaperSizeOption(val label: String, val media: MediaSizeName) {
    A4("A4", MediaSizeName.ISO_A4),
    A3("A3", MediaSizeName.ISO_A3),
    LETTER("Letter", MediaSizeName.NA_LETTER),
}

enum class DuplexOption(val label: String, val sides: Sides) {
    ONE_SIDED("One-sided", Sides.ONE_SIDED),
    LONG_EDGE("Double-sided (Long edge)", Sides.TWO_SIDED_LONG_EDGE),
    SHORT_EDGE("Double-sided (Short edge)", Sides.TWO_SIDED_SHORT_EDGE),
}

data class PrintJobConfig(
    val pdfFile: File,
    val selectedPages: List<Int>, // 1-indexed; empty means all pages
    val copies: Int = 1,
    val color: Boolean = false,
    val duplex: DuplexOption = DuplexOption.ONE_SIDED,
    val paperSize: PaperSizeOption = PaperSizeOption.A4,
    val landscape: Boolean = false,
    val printerName: String? = null,
    val jobTitle: String = pdfFile.name,
)

/**
 * Direct Windows / JVM Print Spooler integration.
 * Prints PDFs natively using Apache PDFBox + javax.print with zero Adobe Acrobat dependency.
 */
object WindowsPrintService {

    fun listPrinters(): List<DetectedPrinter> {
        val defaultService = PrintServiceLookup.lookupDefaultPrintService()
        val services = PrintServiceLookup.lookupPrintServices(null, null)
        return services.map { service ->
            val supportsColor = service.isAttributeValueSupported(Chromaticity.COLOR, null, null)
            val supportsDuplex = service.isAttributeValueSupported(Sides.TWO_SIDED_LONG_EDGE, null, null)
            DetectedPrinter(
                name = service.name,
                isDefault = defaultService != null && service.name == defaultService.name,
                supportsColor = supportsColor,
                supportsDuplex = supportsDuplex,
            )
        }.sortedByDescending { it.isDefault }
    }

    /**
     * Converts DOC/DOCX/PPT/PPTX/XLS/XLSX into a print-ready PDF using installed/bundled LibreOffice.
     * Returns null if LibreOffice is not installed on the machine.
     */
    fun convertOfficeToPdfIfAvailable(inputFile: File, outputDir: File): File? {
        val candidates = listOf(
            "soffice",
            "C:\\Program Files\\LibreOffice\\program\\soffice.exe",
            "C:\\Program Files (x86)\\LibreOffice\\program\\soffice.exe",
        )
        val binary = candidates.firstOrNull { path ->
            path == "soffice" || File(path).exists()
        } ?: return null

        outputDir.mkdirs()
        val process = runCatching {
            ProcessBuilder(
                binary,
                "--headless",
                "--convert-to",
                "pdf",
                "--outdir",
                outputDir.absolutePath,
                inputFile.absolutePath,
            ).redirectErrorStream(true).start()
        }.getOrNull() ?: return null

        val exitCode = process.waitFor()
        if (exitCode != 0) return null
        val target = File(outputDir, "${inputFile.nameWithoutExtension}.pdf")
        return target.takeIf { it.exists() }
    }

    /**
     * Prints a subset of pages (e.g. only "cell biology" pages) directly to a Windows printer.
     */
    fun printPdfDirect(config: PrintJobConfig): Result<String> = runCatching {
        val targetService = resolvePrintService(config.printerName)
            ?: error("No printer found. Connect a USB or Wi-Fi printer in Windows Settings.")

        Loader.loadPDF(config.pdfFile).use { fullDoc ->
            val subsetDoc = if (config.selectedPages.isEmpty()) {
                null
            } else {
                buildPageSubset(fullDoc, config.selectedPages)
            }
            val activeDoc = subsetDoc ?: fullDoc
            try {
                val job = PrinterJob.getPrinterJob().apply {
                    printService = targetService
                    jobName = config.jobTitle
                    setPageable(PDFPageable(activeDoc))
                }
                val attrs = HashPrintRequestAttributeSet().apply {
                    add(Copies(config.copies.coerceAtLeast(1)))
                    add(if (config.color) Chromaticity.COLOR else Chromaticity.MONOCHROME)
                    add(config.duplex.sides)
                    add(config.paperSize.media)
                    add(if (config.landscape) OrientationRequested.LANDSCAPE else OrientationRequested.PORTRAIT)
                }
                job.print(attrs)
                "Sent ${activeDoc.numberOfPages} page(s) × ${config.copies} to ${targetService.name}"
            } finally {
                subsetDoc?.close()
            }
        }
    }

    /**
     * Smart Split Print: routes B&W pages to the cheapest laser printer and Color pages to a color printer.
     */
    fun printSmartSplit(
        pdfFile: File,
        bwPages: List<Int>,
        colorPages: List<Int>,
        copies: Int,
        duplex: DuplexOption,
        bwPrinterName: String?,
        colorPrinterName: String?,
    ): Result<List<String>> = runCatching {
        val messages = mutableListOf<String>()
        if (bwPages.isNotEmpty()) {
            messages += printPdfDirect(
                PrintJobConfig(
                    pdfFile = pdfFile,
                    selectedPages = bwPages,
                    copies = copies,
                    color = false,
                    duplex = duplex,
                    printerName = bwPrinterName,
                    jobTitle = "${pdfFile.name} [B&W]",
                ),
            ).getOrThrow()
        }
        if (colorPages.isNotEmpty()) {
            messages += printPdfDirect(
                PrintJobConfig(
                    pdfFile = pdfFile,
                    selectedPages = colorPages,
                    copies = copies,
                    color = true,
                    duplex = duplex,
                    printerName = colorPrinterName ?: bwPrinterName,
                    jobTitle = "${pdfFile.name} [Color]",
                ),
            ).getOrThrow()
        }
        messages
    }

    private fun buildPageSubset(source: PDDocument, pageNumbers1Indexed: List<Int>): PDDocument {
        val out = PDDocument()
        val maxPage = source.numberOfPages
        pageNumbers1Indexed
            .filter { it in 1..maxPage }
            .distinct()
            .sorted()
            .forEach { pageNum ->
                out.importPage(source.getPage(pageNum - 1))
            }
        require(out.numberOfPages > 0) { "No valid pages selected to print." }
        return out
    }

    private fun resolvePrintService(preferredName: String?): PrintService? {
        if (!preferredName.isNullOrBlank()) {
            val match = PrintServiceLookup.lookupPrintServices(null, null)
                .firstOrNull { it.name.equals(preferredName, ignoreCase = true) }
            if (match != null) return match
        }
        return PrintServiceLookup.lookupDefaultPrintService()
            ?: PrintServiceLookup.lookupPrintServices(null, null).firstOrNull()
    }
}
