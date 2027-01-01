package com.printeasy.desktop.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
 * Clean, uncluttered Document Studio.
 * Shows only the essentials by default (pages, printer selector, copies, total, Print).
 * Paper size, duplex, orientation, smart split, quick overrides, and topic search live
 * neatly inside collapsible "More options" so the interface feels effortless.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentStudioScreen(
    initialFilePath: String?,
    prefs: DesktopUiPrefs,
    printers: List<DetectedPrinter>,
    onSaveDefaultPrinter: (bwPrinter: String, colorPrinter: String) -> Unit,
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

    var copiesText by remember(prefs.defaultCopies) { mutableStateOf(prefs.defaultCopies.toString()) }
    var duplex by remember(prefs.defaultDuplex) { mutableStateOf(prefs.defaultDuplex) }
    var paperSize by remember(prefs.defaultPaperSize) { mutableStateOf(prefs.defaultPaperSize) }
    var landscape by remember { mutableStateOf(false) }
    var smartSplit by remember(prefs.defaultSmartSplit) { mutableStateOf(prefs.defaultSmartSplit) }
    var selectedBwPrinter by remember(prefs.defaultBwPrinterName, printers) {
        mutableStateOf(
            prefs.defaultBwPrinterName.takeIf { it.isNotBlank() }
                ?: printers.firstOrNull { it.isDefault }?.name
                ?: printers.firstOrNull()?.name,
        )
    }
    var selectedColorPrinter by remember(prefs.defaultColorPrinterName, printers) {
        mutableStateOf(
            prefs.defaultColorPrinterName.takeIf { it.isNotBlank() }
                ?: printers.firstOrNull { it.supportsColor }?.name
                ?: selectedBwPrinter,
        )
    }
    var showMoreOptions by remember { mutableStateOf(false) }
    var showTopicSearch by remember { mutableStateOf(false) }
    var topicFilter by remember { mutableStateOf("") }
    var printing by remember { mutableStateOf(false) }
    var printerMenuOpen by remember { mutableStateOf(false) }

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
            } else null
        }
        if (pdfFile == null) {
            scanning = false
            onStatusMessage("Preview requires PDF (or LibreOffice for Office files).")
            return@LaunchedEffect
        }
        val scanned = withContext(Dispatchers.IO) {
            runCatching {
                DocumentIntelligenceEngine.scanPdf(pdfFile, sampleDpi = 42f) { cur, total ->
                    scanProgress = "Scanning $cur / $total…"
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
    val estTotal = ((bwList.size * prefs.bwRateZmw) + (colorList.size * prefs.colorRateZmw)) * copies
    val allColorTotal = (chosenList.size * prefs.colorRateZmw) * copies
    val savings = (allColorTotal - estTotal).coerceAtLeast(0.0)

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Minimal Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    scanResult?.file?.name ?: "Studio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = t.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (scanResult != null) {
                    Text(
                        "${selectedPages.size} of ${scanResult!!.totalPages} pages selected",
                        style = MaterialTheme.typography.labelSmall,
                        color = t.textMuted,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (scanResult != null) {
                    OutlinedButton(
                        onClick = { showTopicSearch = !showTopicSearch },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(15.dp), tint = t.textSecondary)
                        Spacer(Modifier.width(5.dp))
                        Text("Find pages", color = t.textPrimary)
                    }
                    OutlinedButton(
                        onClick = { activeFilePath?.let(onSendToCopilot) },
                        shape = RoundedCornerShape(9.dp),
                        border = BorderStroke(1.dp, t.hairline),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = t.purple, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Copilot", color = t.textPrimary)
                    }
                }
                Button(
                    onClick = {
                        val picker = FileDialog(null as Frame?, "Open Document", FileDialog.LOAD)
                        picker.isVisible = true
                        if (picker.directory != null && picker.file != null) {
                            activeFilePath = File(picker.directory, picker.file).absolutePath
                        }
                    },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open File")
                }
            }
        }

        // Collapsible Topic Search Bar
        AnimatedVisibility(visible = showTopicSearch && scanResult != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = topicFilter,
                    onValueChange = { topicFilter = it },
                    placeholder = { Text("Find pages covering a topic…", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(9.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.brand, unfocusedBorderColor = t.hairline),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val s = scanResult ?: return@Button
                        val matches = DocumentIntelligenceEngine.findPagesByTopic(s, topicFilter)
                        if (matches.isEmpty()) onStatusMessage("No pages matched \"$topicFilter\".")
                        else selectedPages = matches.map { it.pageNumber }.toSet()
                    },
                    shape = RoundedCornerShape(9.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                ) { Text("Select") }
                OutlinedButton(
                    onClick = { selectedPages = scanResult!!.pages.map { it.pageNumber }.toSet() },
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) { Text("All", color = t.textPrimary) }
                OutlinedButton(
                    onClick = { selectedPages = emptySet() },
                    shape = RoundedCornerShape(9.dp),
                    border = BorderStroke(1.dp, t.hairline),
                ) { Text("None", color = t.textPrimary) }
            }
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Main thumbnail canvas
            DesktopCard(modifier = Modifier.weight(1.85f).fillMaxHeight(), padding = 14.dp) {
                when {
                    scanning -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = t.brand, strokeWidth = 2.5.dp)
                            Text(scanProgress.ifBlank { "Loading…" }, style = MaterialTheme.typography.bodySmall, color = t.textMuted)
                        }
                    }
                    scanResult == null -> EmptyStateView(
                        icon = Icons.Rounded.Description,
                        title = "Open a document to start",
                        message = "Click Open File to preview pages, pick B&W or Color, and print.",
                        modifier = Modifier.fillMaxSize(),
                    )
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
                                val hoverSource = remember { MutableInteractionSource() }
                                val isHovered by hoverSource.collectIsHoveredAsState()

                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) t.brandSoft.copy(alpha = if (t.isDark) 0.45f else 0.65f) else t.subtleBg,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = when {
                                            isSelected -> t.brand
                                            isHovered -> t.borderStrong
                                            else -> t.hairline
                                        },
                                    ),
                                    modifier = Modifier
                                        .hoverable(hoverSource)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            selectedPages = if (isSelected) selectedPages - insight.pageNumber else selectedPages + insight.pageNumber
                                        },
                                ) {
                                    Column(modifier = Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(0.74f)
                                                .background(if (t.isDark) Color(0xFF0F172A) else Color.White, RoundedCornerShape(7.dp)),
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
                                                Text("${insight.pageNumber}", style = MaterialTheme.typography.labelMedium, color = t.textMuted)
                                            }
                                            if (isSelected) {
                                                Icon(
                                                    Icons.Rounded.CheckCircle,
                                                    contentDescription = "Selected",
                                                    tint = t.brand,
                                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(17.dp),
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Pg ${insight.pageNumber}", style = MaterialTheme.typography.labelSmall.tabular(), color = t.textPrimary)
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (isColor) t.brandSoft else t.elevatedBg,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(999.dp))
                                                    .clickable { colorOverridePages = colorOverridePages + (insight.pageNumber to !isColor) },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                                ) {
                                                    Icon(Icons.Rounded.Palette, contentDescription = null, tint = if (isColor) t.brand else t.textMuted, modifier = Modifier.size(10.dp))
                                                    Text(if (isColor) "Color" else "B&W", style = MaterialTheme.typography.labelSmall, color = if (isColor) t.brand else t.textSecondary)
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

            // Clean, compact Print Bar on the right (essentials only; extras collapsed!)
            DesktopCard(modifier = Modifier.width(280.dp).fillMaxHeight(), padding = 16.dp) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Printer picker (user has full control!)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Printer", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textSecondary)
                        Box {
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = t.subtleBg,
                                border = BorderStroke(1.dp, t.hairline),
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).clickable { printerMenuOpen = true },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        selectedBwPrinter ?: "No printer detected",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = t.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = t.textMuted, modifier = Modifier.size(16.dp))
                                }
                            }
                            DropdownMenu(expanded = printerMenuOpen, onDismissRequest = { printerMenuOpen = false }) {
                                if (printers.isEmpty()) {
                                    DropdownMenuItem(text = { Text("No printers found") }, onClick = { printerMenuOpen = false })
                                } else {
                                    printers.forEach { p ->
                                        DropdownMenuItem(
                                            text = { Text(p.name) },
                                            onClick = {
                                                selectedBwPrinter = p.name
                                                if (p.supportsColor) selectedColorPrinter = p.name
                                                onSaveDefaultPrinter(p.name, selectedColorPrinter ?: p.name)
                                                printerMenuOpen = false
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = copiesText,
                        onValueChange = { copiesText = it.filter(Char::isDigit).take(3) },
                        label = { Text("Copies") },
                        singleLine = true,
                        shape = RoundedCornerShape(9.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = t.brand, unfocusedBorderColor = t.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Collapsible More Options (Paper, Sides, Orientation, Smart Split, Quick Overrides)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(7.dp))
                            .clickable { showMoreOptions = !showMoreOptions }
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "More options",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = t.brand,
                        )
                        Icon(
                            if (showMoreOptions) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = t.brand,
                            modifier = Modifier.size(17.dp),
                        )
                    }

                    AnimatedVisibility(visible = showMoreOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            StudioOptionGroup("Sides") {
                                DuplexOption.entries.forEach { d ->
                                    StudioPill(d.label.substringBefore(" ("), duplex == d) { duplex = d }
                                }
                            }
                            StudioOptionGroup("Paper") {
                                PaperSizeOption.entries.forEach { p ->
                                    StudioPill(p.label, paperSize == p) { paperSize = p }
                                }
                                StudioPill(if (landscape) "Landscape" else "Portrait", landscape) { landscape = !landscape }
                            }
                            StudioOptionGroup("Routing") {
                                StudioPill("Smart Split", smartSplit) { smartSplit = true }
                                StudioPill("Single Job", !smartSplit) { smartSplit = false }
                            }
                            StudioOptionGroup("Color Override") {
                                StudioPill("All B&W", false) { colorOverridePages = chosenList.associateWith { false } }
                                StudioPill("All Color", false) { colorOverridePages = chosenList.associateWith { true } }
                                StudioPill("Auto", false) { scanResult?.let { s -> colorOverridePages = s.pages.associate { it.pageNumber to it.isColor } } }
                            }
                        }
                    }

                    Spacer(Modifier.weight(1f))
                    HorizontalDivider(color = t.hairline)

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Estimated total", style = MaterialTheme.typography.labelSmall, color = t.textMuted)
                        Text(
                            "K${"%.2f".format(estTotal)}",
                            style = MaterialTheme.typography.headlineMedium.tabular().copy(fontWeight = FontWeight.Bold),
                            color = t.textPrimary,
                        )
                        if (savings > 0.0) {
                            Text("Saves K${"%.2f".format(savings)}", style = MaterialTheme.typography.labelSmall.tabular(), color = t.success)
                        }
                    }

                    Button(
                        onClick = {
                            val s = scanResult ?: return@Button
                            if (chosenList.isEmpty()) {
                                onStatusMessage("Select at least one page.")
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
                                res.onSuccess(onStatusMessage).onFailure { onStatusMessage("Print failed: ${it.message}") }
                            }
                        },
                        enabled = !printing && scanResult != null && chosenList.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = t.brand, contentColor = t.onBrand),
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(if (printing) "Printing…" else "Print (${chosenList.size}p)")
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
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = t.textSecondary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            content()
        }
    }
}

@Composable
private fun StudioPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val t = PrintEasyTheme.tokens
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = if (selected) t.brand else t.elevatedBg,
        border = BorderStroke(1.dp, if (selected) t.brand else t.hairline),
        modifier = Modifier.clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = if (selected) t.onBrand else t.textSecondary,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}
