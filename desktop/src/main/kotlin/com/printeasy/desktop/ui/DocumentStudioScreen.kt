package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.printeasy.desktop.copilot.DocumentIntelligenceEngine
import com.printeasy.desktop.copilot.DocumentScanResult
import com.printeasy.desktop.print.DetectedPrinter
import com.printeasy.desktop.print.DuplexOption
import com.printeasy.desktop.print.PaperSizeOption
import com.printeasy.desktop.print.PrintJobConfig
import com.printeasy.desktop.print.WindowsPrintService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.util.Locale

/**
 * Built-in Zero-Third-Party-App Document Studio for Windows.
 * Inspect PDF/Office pages via thumbnails, select/exclude pages, override B&W vs Color per page,
 * calculate exact Kwacha pricing & savings, and print directly through the Windows Print Spooler.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentStudioScreen(
    initialFilePath: String?,
    bwRateZmw: Double = 1.5,
    colorRateZmw: Double = 5.0,
    onSendToCopilot: (String) -> Unit,
    onStatusMessage: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    var activeFilePath by remember(initialFilePath) { mutableStateOf(initialFilePath) }
    var scanning by remember { mutableStateOf(false) }
    var scanProgress by remember { mutableStateOf("") }
    var scanResult by remember { mutableStateOf<DocumentScanResult?>(null) }
    var selectedPages by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var colorOverridePages by remember { mutableStateOf<Map<Int, Boolean>>(emptyMap()) }
    val thumbCache = remember { mutableStateMapOf<Int, ImageBitmap>() }

    var copiesText by remember { mutableStateOf("1") }
    var duplex by remember { mutableStateOf(DuplexOption.ONE_SIDED) }
    var paperSize by remember { mutableStateOf(PaperSizeOption.A4) }
    var landscape by remember { mutableStateOf(false) }
    var smartSplit by remember { mutableStateOf(true) }
    var printers by remember { mutableStateOf<List<DetectedPrinter>>(emptyList()) }
    var selectedBwPrinter by remember { mutableStateOf<String?>(null) }
    var selectedColorPrinter by remember { mutableStateOf<String?>(null) }
    var topicFilter by remember { mutableStateOf("") }
    var printing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        printers = withContext(Dispatchers.IO) { runCatching { WindowsPrintService.listPrinters() }.getOrDefault(emptyList()) }
        val def = printers.firstOrNull { it.isDefault } ?: printers.firstOrNull()
        selectedBwPrinter = def?.name
        selectedColorPrinter = printers.firstOrNull { it.supportsColor }?.name ?: def?.name
    }

    LaunchedEffect(activeFilePath) {
        val rawPath = activeFilePath ?: return@LaunchedEffect
        val file = File(rawPath)
        if (!file.exists()) {
            onStatusMessage("File not found: ${file.name}")
            return@LaunchedEffect
        }
        thumbCache.clear()
        scanning = true
        scanResult = null
        val pdfFile = withContext(Dispatchers.IO) {
            val ext = file.extension.lowercase(Locale.ROOT)
            if (ext in setOf("doc", "docx", "ppt", "pptx", "xls", "xlsx")) {
                WindowsPrintService.convertOfficeToPdfIfAvailable(
                    file,
                    File(System.getProperty("java.io.tmpdir"), "printeasy_studio_pdf"),
                )
            } else if (ext == "pdf") {
                file
            } else {
                null
            }
        }
        if (pdfFile == null) {
            scanning = false
            onStatusMessage("Preview requires PDF or LibreOffice for Office files.")
            return@LaunchedEffect
        }
        val scanned = withContext(Dispatchers.IO) {
            runCatching {
                DocumentIntelligenceEngine.scanPdf(pdfFile, sampleDpi = 42f) { cur, total ->
                    scanProgress = "Scanning page $cur / $total…"
                }
            }.getOrNull()
        }
        scanResult = scanned
        if (scanned != null) {
            selectedPages = scanned.pages.map { it.pageNumber }.toSet()
            colorOverridePages = scanned.pages.associate { it.pageNumber to it.isColor }
            withContext(Dispatchers.IO) {
                scanned.pages.take(24).forEach { p ->
                    runCatching {
                        val img = DocumentIntelligenceEngine.renderPagePreview(pdfFile, p.pageNumber, dpi = 68f)
                        thumbCache[p.pageNumber] = img.toComposeImageBitmap()
                    }
                }
            }
        }
        scanning = false
    }

    val chosenList = remember(selectedPages) { selectedPages.sorted() }
    val colorList = remember(chosenList, colorOverridePages) { chosenList.filter { colorOverridePages[it] == true } }
    val bwList = remember(chosenList, colorList) { chosenList - colorList.toSet() }
    val copies = copiesText.toIntOrNull()?.coerceIn(1, 200) ?: 1
    val estTotal = ((bwList.size * bwRateZmw) + (colorList.size * colorRateZmw)) * copies
    val allColorTotal = (chosenList.size * colorRateZmw) * copies
    val savings = (allColorTotal - estTotal).coerceAtLeast(0.0)

    Row(modifier = Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        // Left: Page Thumbnail Grid & Selection
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(1.75f).fillMaxHeight()) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            scanResult?.file?.name ?: "Document Studio (Zero Third-Party Apps)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (scanResult != null) {
                                "${scanResult!!.totalPages} pages · ${selectedPages.size} selected · Click thumbnail to include/exclude"
                            } else {
                                "Open a PDF or Office document to inspect pages, toggle color/B&W, and print directly."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val picker = FileDialog(null as Frame?, "Open Document in Studio", FileDialog.LOAD)
                            picker.isVisible = true
                            if (picker.directory != null && picker.file != null) {
                                activeFilePath = File(picker.directory, picker.file).absolutePath
                            }
                        }) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open File")
                        }
                        if (activeFilePath != null) {
                            OutlinedButton(onClick = { onSendToCopilot(activeFilePath!!) }) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ask Copilot")
                            }
                        }
                    }
                }

                if (scanResult != null) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = topicFilter,
                            onValueChange = { topicFilter = it },
                            placeholder = { Text("Select pages by topic (e.g. cell biology)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = {
                            val s = scanResult ?: return@Button
                            val matches = DocumentIntelligenceEngine.findPagesByTopic(s, topicFilter)
                            if (matches.isEmpty()) {
                                onStatusMessage("No pages matched \"$topicFilter\".")
                            } else {
                                selectedPages = matches.map { it.pageNumber }.toSet()
                                onStatusMessage("Selected ${matches.size} pages matching \"$topicFilter\".")
                            }
                        }) { Text("Select Topic") }
                        OutlinedButton(onClick = { selectedPages = scanResult!!.pages.map { it.pageNumber }.toSet() }) { Text("All") }
                        OutlinedButton(onClick = { selectedPages = emptySet() }) { Text("None") }
                    }
                }

                HorizontalDivider()

                when {
                    scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator()
                            Text(scanProgress.ifBlank { "Scanning document…" }, color = cs.onSurfaceVariant)
                        }
                    }
                    scanResult == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Click Open File or pick a document from File Manager to preview pages here.", color = cs.onSurfaceVariant)
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 148.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(scanResult!!.pages, key = { it.pageNumber }) { insight ->
                                val isSelected = insight.pageNumber in selectedPages
                                val isColor = colorOverridePages[insight.pageNumber] == true
                                val thumb = thumbCache[insight.pageNumber]

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) cs.primaryContainer.copy(alpha = 0.25f) else cs.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) cs.primary else cs.onSurfaceVariant.copy(alpha = 0.2f),
                                    ),
                                    modifier = Modifier.clickable {
                                        selectedPages = if (isSelected) selectedPages - insight.pageNumber else selectedPages + insight.pageNumber
                                    },
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier.fillMaxWidth().aspectRatio(0.74f).background(cs.surface, RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb,
                                                    contentDescription = "Page ${insight.pageNumber}",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize().padding(2.dp),
                                                )
                                            } else {
                                                Text("Page ${insight.pageNumber}", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = cs.primary,
                                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp),
                                                )
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text("Pg ${insight.pageNumber}", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (isColor) cs.primary.copy(alpha = 0.16f) else cs.surfaceVariant,
                                                modifier = Modifier.clickable {
                                                    colorOverridePages = colorOverridePages + (insight.pageNumber to !isColor)
                                                },
                                            ) {
                                                Row(modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                    Icon(Icons.Rounded.Palette, contentDescription = null, modifier = Modifier.size(11.dp))
                                                    Text(if (isColor) "Color" else "B&W", style = MaterialTheme.typography.labelSmall)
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

        // Right: Native Print Controls & Live Quote
        Surface(shape = RoundedCornerShape(16.dp), color = cs.surface, modifier = Modifier.weight(0.95f).fillMaxHeight()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Print Controls", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))

                Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Selected Range: ${DocumentIntelligenceEngine.formatCompactRanges(chosenList)}", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        Text("B&W: ${bwList.size}p (${DocumentIntelligenceEngine.formatCompactRanges(bwList)})", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        Text("Color: ${colorList.size}p (${DocumentIntelligenceEngine.formatCompactRanges(colorList)})", style = MaterialTheme.typography.labelSmall, color = cs.primary)
                    }
                }

                OutlinedTextField(
                    value = copiesText,
                    onValueChange = { copiesText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Copies") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Text("Sides", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DuplexOption.entries.forEach { d ->
                        FilterChip(selected = duplex == d, onClick = { duplex = d }, label = { Text(d.label.substringBefore(" (")) })
                    }
                }

                Text("Paper & Orientation", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaperSizeOption.entries.forEach { p ->
                        FilterChip(selected = paperSize == p, onClick = { paperSize = p }, label = { Text(p.label) })
                    }
                    FilterChip(selected = landscape, onClick = { landscape = !landscape }, label = { Text(if (landscape) "Landscape" else "Portrait") })
                }

                Text("Routing Mode", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = smartSplit, onClick = { smartSplit = true }, label = { Text("Smart Split B&W / Color") })
                    FilterChip(selected = !smartSplit, onClick = { smartSplit = false }, label = { Text("Single Job") })
                }

                Text("Color Actions", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        colorOverridePages = chosenList.associateWith { false }
                    }) { Text("All B&W") }
                    OutlinedButton(onClick = {
                        colorOverridePages = chosenList.associateWith { true }
                    }) { Text("All Color") }
                    OutlinedButton(onClick = {
                        scanResult?.let { s -> colorOverridePages = s.pages.associate { it.pageNumber to it.isColor } }
                    }) { Text("Auto") }
                }

                HorizontalDivider()

                Surface(shape = RoundedCornerShape(12.dp), color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Estimated Customer Total", style = MaterialTheme.typography.labelSmall, color = cs.onPrimaryContainer)
                        Text("K${"%.2f".format(estTotal)}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = cs.onPrimaryContainer)
                        if (savings > 0.0) {
                            Text("Saves K${"%.2f".format(savings)} vs all-color", style = MaterialTheme.typography.labelSmall, color = cs.onPrimaryContainer)
                        }
                    }
                }

                Button(
                    onClick = {
                        val s = scanResult ?: return@Button
                        if (chosenList.isEmpty()) {
                            onStatusMessage("Select at least one page to print.")
                            return@Button
                        }
                        printing = true
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                if (smartSplit) {
                                    WindowsPrintService.printSmartSplit(
                                        pdfFile = s.file,
                                        bwPages = bwList,
                                        colorPages = colorList,
                                        copies = copies,
                                        duplex = duplex,
                                        bwPrinterName = selectedBwPrinter,
                                        colorPrinterName = selectedColorPrinter,
                                    ).map { it.joinToString(" | ") }
                                } else {
                                    WindowsPrintService.printPdfDirect(
                                        PrintJobConfig(
                                            pdfFile = s.file,
                                            selectedPages = chosenList,
                                            copies = copies,
                                            color = colorList.isNotEmpty(),
                                            duplex = duplex,
                                            paperSize = paperSize,
                                            landscape = landscape,
                                            printerName = selectedBwPrinter,
                                        ),
                                    )
                                }
                            }
                            printing = false
                            res.onSuccess { onStatusMessage(it) }.onFailure { onStatusMessage("Print failed: ${it.message}") }
                        }
                    },
                    enabled = !printing && scanResult != null && chosenList.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (printing) "Sending to Printer…" else "Print Now (${chosenList.size}p × $copies)")
                }
            }
        }
    }
}
