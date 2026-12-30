package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.FinancialReportExporter
import com.example.domain.FinancialReportType
import com.example.domain.ReportExportFormat
import com.example.domain.ReportPeriod
import com.example.viewmodel.ShopOwnerState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lets the Shop Owner choose one, two, or multiple real business financial documents
 * (Balance Sheet, Profit & Loss, Cash Flow, Sales Ledger, Expense Log, Inventory Valuation),
 * pick the date range and format (PDF or CSV), and download straight to Downloads/PrintEasy
 * instead of popping up a share sheet.
 */
@Composable
fun FinancialExportDialog(
    state: ShopOwnerState,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var selectedTypes by remember {
        mutableStateOf(
            setOf(
                FinancialReportType.BALANCE_SHEET,
                FinancialReportType.PROFIT_AND_LOSS,
            ),
        )
    }
    var selectedPeriod by remember { mutableStateOf(ReportPeriod.THIS_MONTH) }
    var selectedFormat by remember { mutableStateOf(ReportExportFormat.PDF) }
    var busy by remember { mutableStateOf(false) }

    val orderedSelected = remember(selectedTypes) {
        FinancialReportType.entries.filter { it in selectedTypes }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        icon = { Icon(Icons.Rounded.Description, contentDescription = null, tint = cs.primary) },
        title = { Text("Download Business Documents", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    "Pick one or more documents to save directly to Downloads/PrintEasy/ on your phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )

                // Period selector
                Text("Period", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ReportPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = selectedPeriod == period,
                            onClick = { selectedPeriod = period },
                            label = { Text(period.label, maxLines = 1) },
                            modifier = Modifier.testTag("export_period_${period.name.lowercase()}"),
                        )
                    }
                }

                // Format selector
                Text("File Format", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = selectedFormat == fmt,
                            onClick = { selectedFormat = fmt },
                            label = { Text(fmt.label, maxLines = 1) },
                            modifier = Modifier.testTag("export_format_${fmt.extension}"),
                        )
                    }
                }

                // Document picker list
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "Documents (${selectedTypes.size} selected)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton(
                        onClick = {
                            selectedTypes = if (selectedTypes.size == FinancialReportType.entries.size) {
                                setOf(FinancialReportType.BALANCE_SHEET)
                            } else {
                                FinancialReportType.entries.toSet()
                            }
                        },
                    ) {
                        Text(if (selectedTypes.size == FinancialReportType.entries.size) "Reset" else "Select All")
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FinancialReportType.entries.forEach { report ->
                        val checked = report in selectedTypes
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (checked) cs.primaryContainer.copy(alpha = 0.45f) else cs.surfaceVariant.copy(alpha = 0.35f),
                            border = BorderStroke(
                                1.dp,
                                if (checked) cs.primary else cs.outlineVariant.copy(alpha = 0.6f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedTypes = if (checked) selectedTypes - report else selectedTypes + report
                                }
                                .testTag("export_doc_${report.fileSlug}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedTypes = if (isChecked) selectedTypes + report else selectedTypes - report
                                    },
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(report.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(report.subtitle, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && orderedSelected.isNotEmpty(),
                onClick = {
                    busy = true
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            FinancialReportExporter.saveReportsToDownloads(
                                context = context,
                                state = state,
                                reportTypes = orderedSelected,
                                period = selectedPeriod,
                                format = selectedFormat,
                            )
                        }
                        busy = false
                        result.onSuccess { saved ->
                            val names = saved.joinToString(", ") { it.displayName }
                            onMessage("Saved ${saved.size} ${selectedFormat.extension.uppercase()} file(s) to Downloads/PrintEasy/: $names")
                            onDismiss()
                        }.onFailure { err ->
                            onMessage("Could not save report: ${err.localizedMessage ?: "unknown error"}")
                        }
                    }
                },
                modifier = Modifier.testTag("export_save_downloads_button"),
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (busy) "Saving..." else "Download (${orderedSelected.size})")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    enabled = !busy && orderedSelected.isNotEmpty(),
                    onClick = {
                        FinancialReportExporter.shareReports(
                            context = context,
                            state = state,
                            reportTypes = orderedSelected,
                            period = selectedPeriod,
                            format = selectedFormat,
                        ).onFailure { err ->
                            onMessage("Could not share: ${err.localizedMessage ?: "unknown error"}")
                        }
                    },
                    modifier = Modifier.testTag("export_share_button"),
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Share")
                }
                TextButton(enabled = !busy, onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        },
    )
}
