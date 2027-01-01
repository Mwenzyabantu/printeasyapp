package com.printeasy.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropSquare
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Minimize
import androidx.compose.material.icons.rounded.Print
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.WindowScope
import com.printeasy.desktop.auth.DesktopAuthManager
import com.printeasy.desktop.auth.DesktopUserSession
import com.printeasy.desktop.copilot.DesktopRole
import kotlinx.coroutines.launch

/**
 * Serene, ChatGPT-minimalist login screen allowing real Google OAuth 2.0 Sign-In
 * (when GOOGLE_DESKTOP_CLIENT_ID is configured) or local email profile sign-in,
 * with explicit role selection (Customer, Shop Owner, Staff, Founder).
 */
@Composable
fun WindowScope.DesktopLoginScreen(
    logoBitmap: ImageBitmap?,
    isMaximized: Boolean,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit,
    onSignedIn: (DesktopUserSession) -> Unit,
) {
    val t = PrintEasyTheme.tokens
    val scope = rememberCoroutineScope()

    var selectedRole by remember { mutableStateOf(DesktopRole.SHOP_OWNER) }
    var loadingGoogle by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showEmailForm by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf("") }
    val googleReady = remember { DesktopAuthManager.isGoogleOAuthConfigured() }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = t.appCanvas,
        border = if (isMaximized) null else BorderStroke(1.dp, t.borderStrong.copy(alpha = 0.65f)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Minimal draggable title bar with caption controls only
            Row(
                modifier = Modifier.fillMaxWidth().height(40.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WindowDraggableArea(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onToggleMaximize() }) },
                ) {
                    Spacer(Modifier.fillMaxSize())
                }
                LoginCaptionButton(onClick = onMinimize, hoverColor = t.navHoverBg) {
                    Icon(Icons.Rounded.Minimize, contentDescription = "Minimize", tint = t.textSecondary, modifier = Modifier.size(14.dp))
                }
                LoginCaptionButton(onClick = onToggleMaximize, hoverColor = t.navHoverBg) {
                    Icon(
                        if (isMaximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare,
                        contentDescription = "Maximize",
                        tint = t.textSecondary,
                        modifier = Modifier.size(12.dp),
                    )
                }
                LoginCaptionButton(onClick = onClose, hoverColor = Color(0xFFE11D48), hoverTint = Color.White) { tint ->
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = tint ?: t.textSecondary, modifier = Modifier.size(15.dp))
                }
            }

            // Centered minimalist sign-in card
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.width(400.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // Brand header
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (logoBitmap != null) {
                            Image(
                                bitmap = logoBitmap,
                                contentDescription = "Print Easy logo",
                                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(48.dp).background(t.brand, RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }
                        Text(
                            "Welcome to Print Easy",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = t.textPrimary,
                        )
                        Text(
                            "Choose your role to continue.",
                            style = MaterialTheme.typography.bodySmall,
                            color = t.textMuted,
                            textAlign = TextAlign.Center,
                        )
                    }

                    // Role selector (clean 2x2 grid)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            RoleChoicePill("Shop Owner", "Counter & team", selectedRole == DesktopRole.SHOP_OWNER, Modifier.weight(1f)) {
                                selectedRole = DesktopRole.SHOP_OWNER
                            }
                            RoleChoicePill("Customer", "Print & track", selectedRole == DesktopRole.CUSTOMER, Modifier.weight(1f)) {
                                selectedRole = DesktopRole.CUSTOMER
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            RoleChoicePill("Staff", "Queue & studio", selectedRole == DesktopRole.STAFF, Modifier.weight(1f)) {
                                selectedRole = DesktopRole.STAFF
                            }
                            RoleChoicePill("Founder", "Platform overview", selectedRole == DesktopRole.FOUNDER, Modifier.weight(1f)) {
                                selectedRole = DesktopRole.FOUNDER
                            }
                        }
                    }

                    // Primary Google Sign-In button
                    Button(
                        onClick = {
                            errorMessage = null
                            loadingGoogle = true
                            scope.launch {
                                val res = DesktopAuthManager.signInWithGoogle(selectedRole)
                                loadingGoogle = false
                                res.onSuccess(onSignedIn)
                                    .onFailure {
                                        errorMessage = it.message ?: "Google sign-in failed."
                                        showEmailForm = true
                                    }
                            }
                        },
                        enabled = !loadingGoogle,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = t.textPrimary, contentColor = t.appCanvas),
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                    ) {
                        if (loadingGoogle) {
                            CircularProgressIndicator(modifier = Modifier.size(17.dp), strokeWidth = 2.dp, color = t.appCanvas)
                            Spacer(Modifier.width(10.dp))
                            Text("Waiting for browser…")
                        } else {
                            Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Continue with Google", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (!googleReady) {
                        Text(
                            "Google OAuth not configured yet — add GOOGLE_DESKTOP_CLIENT_ID to ~/.printeasy/auth.properties or sign in with email below.",
                            style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                            color = t.textMuted,
                            textAlign = TextAlign.Center,
                        )
                    }

                    errorMessage?.let { msg ->
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = t.warningSoft,
                            border = BorderStroke(1.dp, t.warning.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                msg,
                                style = MaterialTheme.typography.labelSmall.copy(lineHeight = 16.sp),
                                color = t.warning,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }

                    // Collapsible local email sign-in
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showEmailForm = !showEmailForm }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "Use email instead",
                                style = MaterialTheme.typography.labelMedium,
                                color = t.textSecondary,
                            )
                            Icon(
                                if (showEmailForm) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = t.textMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }

                        AnimatedVisibility(visible = showEmailForm) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                HorizontalDivider(color = t.hairline)
                                OutlinedTextField(
                                    value = nameInput,
                                    onValueChange = { nameInput = it },
                                    placeholder = { Text("Your name", style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = t.brand,
                                        unfocusedBorderColor = t.hairline,
                                        focusedContainerColor = t.cardBg,
                                        unfocusedContainerColor = t.cardBg,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    placeholder = { Text("Email address", style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = t.brand,
                                        unfocusedBorderColor = t.hairline,
                                        focusedContainerColor = t.cardBg,
                                        unfocusedContainerColor = t.cardBg,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                OutlinedButton(
                                    onClick = {
                                        val em = emailInput.trim()
                                        if (!em.contains("@")) {
                                            errorMessage = "Enter a valid email address."
                                            return@OutlinedButton
                                        }
                                        val session = DesktopAuthManager.signInLocal(
                                            displayName = nameInput,
                                            email = em,
                                            role = selectedRole,
                                        )
                                        onSignedIn(session)
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, t.hairline),
                                    modifier = Modifier.fillMaxWidth().height(44.dp),
                                ) {
                                    Text("Continue as ${selectedRole.label}", color = t.textPrimary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleChoicePill(
    title: String,
    subtitle: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val t = PrintEasyTheme.tokens
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) t.brandSoft else t.cardBg,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) t.brand else t.hairline),
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (selected) t.brand else t.textPrimary,
                maxLines = 1,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = t.textMuted,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun LoginCaptionButton(
    onClick: () -> Unit,
    hoverColor: Color,
    hoverTint: Color? = null,
    content: @Composable (Color?) -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    Box(
        modifier = Modifier
            .width(42.dp)
            .fillMaxHeight()
            .background(if (hovered) hoverColor else Color.Transparent)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        when (event.type) {
                            androidx.compose.ui.input.pointer.PointerEventType.Enter -> hovered = true
                            androidx.compose.ui.input.pointer.PointerEventType.Exit -> hovered = false
                            else -> Unit
                        }
                    }
                }
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(if (hovered) hoverTint else null)
    }
}
