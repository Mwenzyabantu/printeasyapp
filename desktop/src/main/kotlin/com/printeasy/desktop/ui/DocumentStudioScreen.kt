package com.printeasy.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
 * Elevated Zero-Third-Party-App Document Studio for Windows.
 * Inspect PDF/Office pages via crisp thumbnails, select/exclude pages, toggle B&W vs Color
 * per page, calculate exact Kwacha pricing & savings, and print via Windows Print Spooler.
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
    val t = PrintEasyTheme.tokens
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

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageHeader(
            title = scanResult?.file?.name ?: "Document Studio",
            subtitle = if (scanResult != null) {
                "${scanResult!!.totalPages} pages · ${selectedPages.size} selected · Click thumbnail to include or exclude"
            } else {
                "Inspect PDF or Office pages, toggle B&W / Color per page, and print directly."
            },
            badge = if (scanResult != null) {
                {
                    StatusPill(
                        label = "${selectedPages.size}/${scanResult!!.totalPages} selected",
                        containerColor = t.brandSoft,
                        contentColor = t.brand,
                    )
                }
            } else null,
            actions = {
                if (activeFilePath != null) {
                    OutlinedButton(
                        onClick = { onSendToCopilot(activeFilePath!!) },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ask Copilot", color = t.textPrimary)
                    }
                }
                Button(
                    onClick = {
                        val picker = FileDialog(null as Frame?, "Open Document in Studio", FileDialog.LOAD)
                        picker.isVisible = true
                        if (picker.directory != null && picker.file != null) {
                            activeFilePath = File(picker.directory, picker.file).absolutePath
                        }
                    },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open File")
                }
            },
        )

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Left: Page Thumbnail Canvas
            DesktopCard(modifier = Modifier.weight(1.75f).fillMaxHeight(), padding = 16.dp) {
                if (scanResult != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = topicFilter,
                            onValueChange = { topicFilter = it },
                            placeholder = { Text("Select pages by topic (e.g. cell biology)…", style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(17.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(9.dp),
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
                                val s = scanResult ?: return@Button
                                val matches = DocumentIntelligenceEngine.findPagesByTopic(s, topicFilter)
                                if (matches.isEmpty()) {
                                    onStatusMessage("No pages matched \"$topicFilter\".")
                                } else {
                                    selectedPages = matches.map { it.pageNumber }.toSet()
                                    onStatusMessage("Selected ${matches.size} pages matching \"$topicFilter\".")
                                }
                            },
                            shape = RoundedCornerShape(9.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Select Topic") }
                        OutlinedButton(
                            onClick = { selectedPages = scanResult!!.pages.map { it.pageNumber }.toSet() },
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, t.hairline),
                            modifier = Modifier.height(48.dp),
                        ) { Text("All", color = t.textPrimary) }
                        OutlinedButton(
                            onClick = { selectedPages = emptySet() },
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, t.hairline),
                            modifier = Modifier.height(48.dp),
                        ) { Text("None", color = t.textPrimary) }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = t.hairline)
                    Spacer(Modifier.height(12.dp))
                }

                when {
                    scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = t.brand, strokeWidth = 2.5.dp)
                            Text(scanProgress.ifBlank { "Scanning document…" }, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                        }
                    }
                    scanResult == null -> EmptyStateView(
                        icon = Icons.Rounded.Description,
                        title = "No document open",
                        message = "Click Open File above or choose a document from your Vault to inspect pages and print.",
                        modifier = Modifier.fillMaxSize(),
                        action = {
                            OutlinedButton(
                                onClick = {
                                    val picker = FileDialog(null as Frame?, "Open Document in Studio", FileDialog.LOAD)
                                    picker.isVisible = true
                                    if (picker.directory != null && picker.file != null) {
                                        activeFilePath = File(picker.directory, picker.file).absolutePath
                                    }
                                },
                                shape = RoundedCornerShape(9.dp),
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Browse Local Files")
                            }
                        },
                    )
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 152.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(scanResult!!.pages, key = { it.pageNumber }) { insight ->
                                val isSelected = insight.pageNumber in selectedPages
                                val isColor = colorOverridePages[insight.pageNumber] == true
                                val thumb = thumbCache[insight.pageNumber]
                                val hoverSource = remember { MutableInteractionSource() }
                                val isHovered by hoverSource.collectIsHoveredAsState()

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) t.brandSoft.copy(alpha = if (t.isDark) 0.5f else 0.7f) else t.subtleBg,
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = when {
                                            isSelected -> t.brand
                                            isHovered -> t.borderStrong
                                            else -> t.hairline
                                        },
                                    ),
                                    modifier = Modifier
                                        .hoverable(hoverSource)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedPages = if (isSelected) selectedPages - insight.pageNumber else selectedPages + insight.pageNumber
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(0.74f)
                                                .background(if (t.isDark) Color(0xFF0F172A) else Color.White, RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (thumb != null) {
                                                Image(
                                                    bitmap = thumb,
                                                    contentDescription = "Page ${insight.pageNumber}",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier.fillMaxSize().padding(3.dp),
                                                )
                                            } else {
                                                Text("Page ${insight.pageNumber}", style = MaterialTheme.typography.labelMedium.tabular(), color = t.textMuted)
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = t.brand,
                                                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(19.dp),
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Pg ${insight.pageNumber}", style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold), color = t.textPrimary)
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isColor) t.brandSoft else t.elevatedBg,
                                                border = BorderStroke(1.dp, if (isColor) t.brand.copy(alpha = 0.35f) else t.hairline),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable { colorOverridePages = colorOverridePages + (insight.pageNumber to !isColor) },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Palette,
                                                        contentDescription = null,
                                                        tint = if (isColor) t.brand else t.textMuted,
                                                        modifier = Modifier.size(11.dp),
                                                    )
                                                    Text(
                                                        if (isColor) "Color" else "B&W",
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = if (isColor) t.brand else t.textSecondary,
                                                    )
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

            // Right: Print & Pricing Inspector
            DesktopCard(modifier = Modifier.weight(0.95f).fillMaxHeight(), padding = 18.dp) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Print Inspector", style = MaterialTheme.typography.titleMedium, color = t.textPrimary)

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = t.subtleBg,
                        border = BorderStroke(1.dp, t.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                "Range: ${DocumentIntelligenceEngine.formatCompactRanges(chosenList)}",
                                style = MaterialTheme.typography.bodySmall.mono().copy(fontWeight = FontWeight.SemiBold),
                                color = t.textPrimary,
                            )
                            Text("B&W: ${bwList.size}p (${DocumentIntelligenceEngine.formatCompactRanges(bwList)})", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textMuted)
                            Text("Color: ${colorList.size}p (${DocumentIntelligenceEngine.formatCompactRanges(colorList)})", style = MaterialTheme.typography.labelSmall.tabular(), color = t.brand)
                        }
                    }

                    OutlinedTextField(
                        value = copiesText,
                        onValueChange = { copiesText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Copies") },
                        singleLine = true,
                        shape = RoundedCornerShape(9.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = t.brand,
                            unfocusedBorderColor = t.hairline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    StudioOptionGroup("Sides") {
                        DuplexOption.entries.forEach { d ->
                            StudioPill(
                                label = d.label.substringBefore(" ("),
                                selected = duplex == d,
                                onClick = { duplex = d },
                            )
                        }
                    }

                    StudioOptionGroup("Paper & Orientation") {
                        PaperSizeOption.entries.forEach { p ->
                            StudioPill(
                                label = p.label,
                                selected = paperSize == p,
                                onClick = { paperSize = p },
                            )
                        }
                        StudioPill(
                            label = if (landscape) "Landscape" else "Portrait",
                            selected = landscape,
                            onClick = { landscape = !landscape },
                        )
                    }

                    StudioOptionGroup("Routing Mode") {
                        StudioPill(label = "Smart Split B&W / Color", selected = smartSplit, onClick = { smartSplit = true })
                        StudioPill(label = "Single Job", selected = !smartSplit, onClick = { smartSplit = false })
                    }

                    StudioOptionGroup("Quick Color Override") {
                        OutlinedButton(onClick = { colorOverridePages = chosenList.associateWith { false } }, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, t.hairline)) {
                            Text("All B&W", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                        }
                        OutlinedButton(onClick = { colorOverridePages = chosenList.associateWith { true } }, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, t.hairline)) {
                            Text("All Color", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                        }
                        OutlinedButton(onClick = { scanResult?.let { s -> colorOverridePages = s.pages.associate { it.pageNumber to it.isColor } } }, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, t.hairline)) {
                            Text("Auto", style = MaterialTheme.typography.labelSmall, color = t.textPrimary)
                        }
                    }

                    HorizontalDivider(color = t.hairline)

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = t.brandSoft,
                        border = BorderStroke(1.dp, t.brand.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("Estimated Customer Total", style = MaterialTheme.typography.labelSmall, color = t.textSecondary)
                            Text(
                                "K${"%.2f".format(estTotal)}",
                                style = MaterialTheme.typography.headlineMedium.tabular().copy(fontWeight = FontWeight.ExtraBold),
                                color = t.brand,
                            )
                            if (savings > 0.0) {
                                Text(
                                    "Smart Split saves K${"%.2f".format(savings)} vs all-color",
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.SemiBold),
                                    color = t.success,
                                )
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
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (printing) "Sending to Printer…" else "Print Now (${chosenList.size}p × $copies)")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioOptionGroup(title: String, content: @Composable () -> Unit) {
    val t = PrintEasyTheme.tokens
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = t.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            content()
        }
    }
}

@Composable
private fun StudioPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val t = PrintEasyTheme.tokens
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) t.brand else t.elevatedBg,
        border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onClick),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = if (selected) t.onBrand else t.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}
