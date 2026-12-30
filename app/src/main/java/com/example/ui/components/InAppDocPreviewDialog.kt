package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.OrderEntity
import com.example.domain.NativePrintHelper
import com.example.domain.PricingEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * In-App Document Previewer (opens FIRST before external apps).
 * Supports PDF page-by-page rendering via PdfRenderer, image preview, TXT preview,
 * B&W vs Color cost analysis, native Print, Share, Mark/Star, Sync to Desktop, and Send to Copilot.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InAppDocPreviewDialog(
    order: OrderEntity,
    isSynced: Boolean,
    isMarked: Boolean,
    bwRate: Double,
    colorRate: Double,
    onDismiss: () -> Unit,
    onToggleMarked: () -> Unit,
    onSyncToDesktop: (() -> Unit)? = null,
    onSendToCopilot: (() -> Unit)? = null,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val file = remember(order.filePath) { order.filePath?.let { File(it) }?.takeIf { it.exists() } }
    val ext = remember(order.fileName) { order.fileName.substringAfterLast('.', "").lowercase(Locale.ROOT) }

    var pageIndex by remember(order.id) { mutableIntStateOf(0) }
    var totalPdfPages by remember(order.id) { mutableIntStateOf(0) }
    var previewBitmap by remember(order.id, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var textPreview by remember(order.id) { mutableStateOf<String?>(null) }
    var showCostPanel by remember { mutableStateOf(true) }

    LaunchedEffect(file, pageIndex, ext) {
        if (file == null) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            when {
                ext == "pdf" -> runCatching {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            totalPdfPages = renderer.pageCount
                            if (renderer.pageCount > 0) {
                                val safe = pageIndex.coerceIn(0, renderer.pageCount - 1)
                                renderer.openPage(safe).use { page ->
                                    val w = 960
                                    val h = (w.toFloat() * page.height / page.width.coerceAtLeast(1)).toInt().coerceIn(300, 1800)
                                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    previewBitmap = bmp
                                }
                            }
                        }
                    }
                }
                ext in setOf("png", "jpg", "jpeg", "webp") -> runCatching {
                    previewBitmap = BitmapFactory.decodeFile(file.absolutePath)
                }
                ext in setOf("txt", "csv", "md") -> runCatching {
                    textPreview = file.readText().take(4000)
                }
            }
        }
    }

    val safePages = (totalPdfPages.takeIf { it > 0 } ?: order.totalPages).coerceAtLeast(1)
    val estAllBw = safePages * bwRate
    val estAllColor = safePages * colorRate
    val estAuto = (order.bwPages * bwRate) + (order.colorPages * colorRate)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            color = cs.surface,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            order.fileName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            buildString {
                                append("#${order.pickupCode} · ${order.source.uppercase(Locale.ROOT)}")
                                if (isSynced) append(" · Synced")
                                if (file == null) append(" · Cloud/Metadata only")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isSynced) cs.primary else cs.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onToggleMarked, modifier = Modifier.testTag("preview_mark_button")) {
                        Icon(
                            if (isMarked) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                            contentDescription = "Mark file",
                            tint = if (isMarked) cs.primary else cs.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close preview")
                    }
                }
                HorizontalDivider()

                // Main preview area
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        previewBitmap != null -> {
                            Surface(shape = RoundedCornerShape(12.dp), color = Color.White, tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                                Image(
                                    bitmap = previewBitmap!!.asImageBitmap(),
                                    contentDescription = "Preview of ${order.fileName}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(
                                        (previewBitmap!!.width.toFloat() / previewBitmap!!.height.coerceAtLeast(1)).coerceIn(0.55f, 1.8f),
                                    ),
                                )
                            }
                            if (ext == "pdf" && totalPdfPages > 1) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    IconButton(
                                        onClick = { if (pageIndex > 0) pageIndex -= 1 },
                                        enabled = pageIndex > 0,
                                    ) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous page") }
                                    Text("Page ${pageIndex + 1} of $totalPdfPages", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                                    IconButton(
                                        onClick = { if (pageIndex < totalPdfPages - 1) pageIndex += 1 },
                                        enabled = pageIndex < totalPdfPages - 1,
                                    ) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Next page") }
                                }
                            }
                        }
                        textPreview != null -> {
                            Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                                Text(textPreview!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                            }
                        }
                        else -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(160.dp).background(cs.surfaceVariant, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        if (file == null) "Document file is stored on Desktop or another device." else "Preview unavailable for .$ext — tap Open Externally.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant,
                                    )
                                    Text("From: ${order.customerName}  →  ${order.shopName}", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    if (showCostPanel) {
                        Surface(shape = RoundedCornerShape(12.dp), color = cs.primaryContainer.copy(alpha = 0.55f), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Print Cost Analysis ($safePages page${if (safePages == 1) "" else "s"})", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = cs.onPrimaryContainer)
                                Text(
                                    "All B&W: ${PricingEngine.formatKwacha(estAllBw)}  ·  All Color: ${PricingEngine.formatKwacha(estAllColor)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onPrimaryContainer,
                                )
                                if (order.bwPages + order.colorPages > 0) {
                                    Text(
                                        "Auto Split (${order.bwPages} B&W, ${order.colorPages} Color): ${PricingEngine.formatKwacha(estAuto)}",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = cs.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // Compact Action Bar
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (file != null) {
                        Button(onClick = {
                            NativePrintHelper.printFile(context, file.absolutePath, order.fileName)
                        }) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Print")
                        }
                        OutlinedButton(onClick = { openOrShareFile(context, file, order.mimeType, share = false, onMessage = onMessage) }) {
                            Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("External")
                        }
                        OutlinedButton(onClick = { openOrShareFile(context, file, order.mimeType, share = true, onMessage = onMessage) }) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                    if (onSyncToDesktop != null && file != null) {
                        OutlinedButton(onClick = onSyncToDesktop) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (isSynced) "Re-Sync PC" else "Sync to PC")
                        }
                    }
                    if (onSendToCopilot != null) {
                        OutlinedButton(onClick = onSendToCopilot) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ask Copilot")
                        }
                    }
                    OutlinedButton(onClick = { showCostPanel = !showCostPanel }) {
                        Text(if (showCostPanel) "Hide Cost" else "Analyze Cost")
                    }
                }
            }
        }
    }
}

private fun openOrShareFile(
    context: Context,
    file: File,
    mimeType: String,
    share: Boolean,
    onMessage: (String) -> Unit,
) {
    runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val safeMime = mimeType.ifBlank { "*/*" }
        val intent = if (share) {
            Intent(Intent.ACTION_SEND).apply {
                type = safeMime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, safeMime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        context.startActivity(Intent.createChooser(intent, if (share) "Share ${file.name}" else "Open ${file.name}"))
    }.onFailure {
        onMessage("No app available to open this file: ${it.message}")
    }
}
