package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlatformConfigEntity
import com.example.firebase.FounderPalette
import com.example.firebase.PublicShopDirectoryItem
import com.example.viewmodel.ShopOwnerState
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FounderConsoleScreen(
    state: ShopOwnerState,
    onFetchPublicShops: suspend () -> Result<List<PublicShopDirectoryItem>>,
    onSaveConfig: (PlatformConfigEntity, onDone: () -> Unit) -> Unit,
    onOpenShopOwner: () -> Unit,
    onExitToCustomer: () -> Unit,
    onSignOut: () -> Unit,
) {
    BackHandler { onExitToCustomer() }

    val userEmail = remember { FirebaseAuth.getInstance().currentUser?.email.orEmpty() }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var commissionInput by remember { mutableStateOf("") }
    var flatFeeInput by remember { mutableStateOf("") }
    var retentionInput by remember { mutableStateOf("") }
    var disputeInput by remember { mutableStateOf("") }
    var autoAcceptInShop by remember { mutableStateOf(true) }
    var directoryShops by remember { mutableStateOf<List<PublicShopDirectoryItem>>(emptyList()) }

    LaunchedEffect(Unit) {
        onFetchPublicShops().onSuccess { directoryShops = it }
    }

    LaunchedEffect(state.platformConfig) {
        val cfg = state.platformConfig
        commissionInput = formatEditableNumber(cfg.defaultCommissionPercent)
        flatFeeInput = formatEditableNumber(cfg.flatServiceFeeZmw)
        retentionInput = cfg.fileRetentionHours.toString()
        disputeInput = cfg.disputeWindowHours.toString()
        autoAcceptInShop = cfg.autoAcceptInShop
    }

    val totalOrders = state.orders.size
    val grossOrderVolume = remember(state.orders) { state.orders.sumOf { it.total } }
    val totalPlatformFees = remember(state.orders) { state.orders.sumOf { it.platformFee } }
    val totalCashSales = remember(state.cashSales) { state.cashSales.sumOf { it.amount } }
    val activeShopLabel = state.shop?.name?.takeIf { it.isNotBlank() } ?: "Not configured"

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = FounderPalette.TextPrimary,
        unfocusedTextColor = FounderPalette.TextPrimary,
        focusedBorderColor = FounderPalette.Accent,
        unfocusedBorderColor = FounderPalette.Border,
        focusedLabelColor = FounderPalette.Accent,
        unfocusedLabelColor = FounderPalette.TextMuted,
        cursorColor = FounderPalette.Accent,
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(FounderPalette.BgTop, FounderPalette.BgBottom))),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = FounderPalette.BgTop,
                    titleContentColor = FounderPalette.TextPrimary,
                    actionIconContentColor = FounderPalette.TextMuted,
                    navigationIconContentColor = FounderPalette.TextPrimary,
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onExitToCustomer,
                        modifier = Modifier.testTag("founder_exit_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Exit Founder Console")
                    }
                },
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(FounderPalette.Accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = FounderPalette.OnAccent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = "Founder's Console",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = FounderPalette.TextPrimary,
                            )
                            Text(
                                text = userEmail.ifBlank { "Verified founder" },
                                style = MaterialTheme.typography.labelSmall,
                                color = FounderPalette.Accent,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("founder_sign_out_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = "Sign out")
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Real local DB snapshot metrics
                Text(
                    text = "LIVE DEVICE SNAPSHOT",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    ),
                    color = FounderPalette.TextMuted,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FounderMetricCard(
                        label = "Listed Shops",
                        value = directoryShops.size.toString(),
                        modifier = Modifier.weight(1f),
                        accent = true,
                    )
                    FounderMetricCard(
                        label = "Orders",
                        value = totalOrders.toString(),
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FounderMetricCard(
                        label = "Order Volume",
                        value = String.format(Locale.US, "K%.2f", grossOrderVolume),
                        modifier = Modifier.weight(1f),
                    )
                    FounderMetricCard(
                        label = "Platform Fees",
                        value = String.format(Locale.US, "K%.2f", totalPlatformFees),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (directoryShops.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = FounderPalette.Surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, FounderPalette.Border, RoundedCornerShape(18.dp)),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Registered Print Shops (${directoryShops.size})",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = FounderPalette.TextPrimary,
                            )
                            directoryShops.take(8).forEach { shop ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = shop.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = FounderPalette.TextPrimary,
                                        )
                                        Text(
                                            text = "${shop.shopCode} · ${shop.location.ifBlank { "Location not set" }}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = FounderPalette.TextMuted,
                                        )
                                    }
                                    Text(
                                        text = shop.status.uppercase(Locale.US),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = FounderPalette.Accent,
                                    )
                                }
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FounderPalette.Surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FounderPalette.Border, RoundedCornerShape(18.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Rounded.Storefront, contentDescription = null, tint = FounderPalette.Accent)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Configured Shop",
                                style = MaterialTheme.typography.labelSmall,
                                color = FounderPalette.TextMuted,
                            )
                            Text(
                                text = activeShopLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = FounderPalette.TextPrimary,
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenShopOwner,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, FounderPalette.Accent.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = FounderPalette.Accent),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("founder_open_shop_button"),
                        ) {
                            Text("Open Shop")
                        }
                    }
                }

                // Editable Platform Config card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FounderPalette.Surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FounderPalette.Border, RoundedCornerShape(22.dp)),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Text(
                            text = "Platform Economics & Policies",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = FounderPalette.TextPrimary,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = commissionInput,
                                onValueChange = { commissionInput = it },
                                label = { Text("Commission (%)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("founder_commission_input"),
                            )
                            OutlinedTextField(
                                value = flatFeeInput,
                                onValueChange = { flatFeeInput = it },
                                label = { Text("Flat Fee (ZMW)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("founder_flat_fee_input"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = retentionInput,
                                onValueChange = { retentionInput = it.filter(Char::isDigit) },
                                label = { Text("File Keep (hrs)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("founder_retention_input"),
                            )
                            OutlinedTextField(
                                value = disputeInput,
                                onValueChange = { disputeInput = it.filter(Char::isDigit) },
                                label = { Text("Dispute Window (hrs)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                colors = fieldColors,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("founder_dispute_input"),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Auto-accept in-shop orders",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = FounderPalette.TextPrimary,
                                )
                                Text(
                                    text = "Walk-in Wi-Fi uploads enter the queue immediately.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FounderPalette.TextMuted,
                                )
                            }
                            Switch(
                                checked = autoAcceptInShop,
                                onCheckedChange = { autoAcceptInShop = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = FounderPalette.OnAccent,
                                    checkedTrackColor = FounderPalette.Accent,
                                    uncheckedBorderColor = FounderPalette.Border,
                                ),
                                modifier = Modifier.testTag("founder_auto_accept_switch"),
                            )
                        }

                        Button(
                            onClick = {
                                val updated = PlatformConfigEntity(
                                    id = 1,
                                    defaultCommissionPercent = commissionInput.toDoubleOrNull()?.coerceIn(0.0, 100.0)
                                        ?: state.platformConfig.defaultCommissionPercent,
                                    flatServiceFeeZmw = flatFeeInput.toDoubleOrNull()?.coerceAtLeast(0.0)
                                        ?: state.platformConfig.flatServiceFeeZmw,
                                    fileRetentionHours = retentionInput.toIntOrNull()?.coerceIn(1, 720)
                                        ?: state.platformConfig.fileRetentionHours,
                                    disputeWindowHours = disputeInput.toIntOrNull()?.coerceIn(1, 168)
                                        ?: state.platformConfig.disputeWindowHours,
                                    autoAcceptInShop = autoAcceptInShop,
                                )
                                onSaveConfig(updated) {
                                    scope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar("Platform rules saved.")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FounderPalette.Accent,
                                contentColor = FounderPalette.OnAccent,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("founder_save_config_button"),
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save Platform Rules", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Security / architecture reminder
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = FounderPalette.AccentSoft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, FounderPalette.Accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = FounderPalette.Accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "These numbers reflect this device's local database. For multi-shop, cross-device founder analytics, enforce admin privileges server-side with Firebase custom claims and Firestore rules.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FounderPalette.TextPrimary.copy(alpha = 0.9f),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FounderMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = FounderPalette.Surface,
        modifier = modifier.border(
            width = 1.dp,
            color = if (accent) FounderPalette.Accent.copy(alpha = 0.45f) else FounderPalette.Border,
            shape = RoundedCornerShape(18.dp),
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = FounderPalette.TextMuted,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = if (accent) FounderPalette.Accent else FounderPalette.TextPrimary,
            )
        }
    }
}

private fun formatEditableNumber(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.US, "%.2f", value)
}
