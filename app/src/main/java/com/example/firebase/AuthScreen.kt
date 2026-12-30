package com.example.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.compose.material3.AlertDialog
import com.example.R
import com.example.data.AppRole
import com.example.data.RoleStore
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object FounderPalette {
    val BgTop = Color(0xFF0E131D)
    val BgBottom = Color(0xFF090C12)
    val Surface = Color(0xFF161D2B)
    val SurfaceRaised = Color(0xFF1E2738)
    val Border = Color(0xFF2D3952)
    val Accent = Color(0xFFF59E0B)
    val AccentSoft = Color(0x33F59E0B)
    val OnAccent = Color(0xFF1C1302)
    val TextPrimary = Color(0xFFF3F6FC)
    val TextMuted = Color(0xFF9AA8C1)
    val ErrorBg = Color(0xFF42191E)
    val ErrorText = Color(0xFFFFB4B4)
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

suspend fun signOutGoogleAndFirebase(context: Context) {
    withContext(NonCancellable) {
        try {
            FirebaseAuth.getInstance().signOut()
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (_: Exception) {
        }
    }
}

private const val REQUIRED_TAPS_BEFORE_HOLD = 6 // Strictly more than 5 taps
private const val TAP_CHAIN_WINDOW_MS = 650L
private const val TAP_MAX_DURATION_MS = 450L
private const val COUNTDOWN_TOTAL_STEPS = 5
private const val COUNTDOWN_STEP_MS = 600L
private const val COUNTDOWN_REVEAL_DELAY_MS = 140L

@Composable
fun AuthScreen(
    onSignedIn: (uid: String, role: AppRole, startBusinessSetup: Boolean) -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { FirebaseAuth.getInstance() }
    val webClientId = remember(context) {
        val id = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (id != 0) context.getString(id) else ""
    }

    var selectedMode by remember { mutableStateOf(AppRole.CUSTOMER) }
    var loading by remember { mutableStateOf(false) }
    var silentChecked by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Prompt shown when a user signs in under Shop portal without an existing owner account
    var pendingShopSignupUid by remember { mutableStateOf<String?>(null) }
    var pendingShopSignupEmail by remember { mutableStateOf<String?>(null) }
    var showStaffJoinDialog by remember { mutableStateOf(false) }
    var staffSearchQuery by remember { mutableStateOf("") }
    var staffAllShops by remember { mutableStateOf<List<PublicShopDirectoryItem>>(emptyList()) }
    var staffMyRequests by remember { mutableStateOf<List<StaffJoinRequestDto>>(emptyList()) }
    var staffLoading by remember { mutableStateOf(false) }
    var staffStatusMessage by remember { mutableStateOf<String?>(null) }
    var pendingFounderSignupUid by remember { mutableStateOf<String?>(null) }
    var pendingFounderSignupEmail by remember { mutableStateOf<String?>(null) }
    var founderSignUpRequested by remember { mutableStateOf(false) }

    val syncRepo = remember(context) { FirestoreSyncRepository(context.applicationContext) }
    val platformCloud = remember(context) { PlatformCloudRepository(context.applicationContext) }

    // Hidden developer-style unlock state (no visible mention in normal modes)
    var countdownValue by remember { mutableIntStateOf(0) }
    var showUnlockBanner by remember { mutableStateOf(false) }
    var enteringConsole by remember { mutableStateOf(false) }
    var holdJob by remember { mutableStateOf<Job?>(null) }

    val isFounderMode = selectedMode == AppRole.FOUNDER

    BackHandler(enabled = selectedMode != AppRole.CUSTOMER && !loading) {
        selectedMode = AppRole.CUSTOMER
        founderSignUpRequested = false
        errorMessage = null
    }

    suspend fun completeFirebaseSignIn(idToken: String, role: AppRole) {
        val cred = GoogleAuthProvider.getCredential(idToken, null)
        // Save intended role BEFORE signing in so listeners always observe the right destination
        if (role != AppRole.FOUNDER) {
            RoleStore.save(context, role)
        }
        val result = auth.signInWithCredential(cred).await()
        val user = result.user ?: throw IllegalStateException("Could not load Google account.")

        when (role) {
            AppRole.CUSTOMER -> {
                RoleStore.save(context, AppRole.CUSTOMER)
                onSignedIn(user.uid, AppRole.CUSTOMER, false)
            }
            AppRole.SHOP_OWNER, AppRole.SHOP_STAFF -> {
                val hasShop = syncRepo.hasShopOwnerAccount(user.uid)
                if (hasShop && role != AppRole.SHOP_STAFF) {
                    RoleStore.save(context, AppRole.SHOP_OWNER)
                    onSignedIn(user.uid, AppRole.SHOP_OWNER, false)
                } else {
                    // Check if this user has an approved staff membership
                    val myReqs = platformCloud.fetchMyStaffRequests().getOrDefault(emptyList())
                    staffMyRequests = myReqs
                    val approved = myReqs.firstOrNull { it.status == "approved" }
                    if (approved != null) {
                        RoleStore.saveStaffShop(context, approved.shopId, approved.shopName, approved.shopCode)
                        RoleStore.save(context, AppRole.SHOP_STAFF)
                        onSignedIn(user.uid, AppRole.SHOP_STAFF, false)
                    } else {
                        pendingShopSignupUid = user.uid
                        pendingShopSignupEmail = user.email ?: "this Google account"
                    }
                }
            }
            AppRole.FOUNDER -> {
                val isPrimary = RoleStore.isAuthorizedFounder(user.email)
                val isApprovedAdmin = if (isPrimary) true else platformCloud.isApprovedPlatformAdmin(user.uid)
                if (!isPrimary && !isApprovedAdmin) {
                    val existingReq = platformCloud.fetchMyFounderRequest().getOrNull()
                    if (existingReq?.status == "rejected") {
                        signOutGoogleAndFirebase(context)
                        RoleStore.clear(context)
                        throw SecurityException(
                            "The founder has rejected your request to join the founder's team." +
                                (if (existingReq.reviewNote.isNotBlank()) " Note: ${existingReq.reviewNote}" else ""),
                        )
                    }
                    if (existingReq == null) {
                        val submitted = platformCloud.submitFounderJoinRequest(
                            reason = "Requested Founder Console access from PrintEasy Android app.",
                        ).getOrNull()
                        val alertEmail = com.example.domain.EmailTemplateBuilder.founderJoinRequestAlert(
                            primaryFounderEmail = RoleStore.AUTHORIZED_FOUNDER_EMAIL,
                            applicantName = user.displayName ?: user.email?.substringBefore("@").orEmpty(),
                            applicantEmail = user.email.orEmpty(),
                            applicantUid = user.uid,
                            reason = submitted?.reason.orEmpty(),
                        )
                        com.example.domain.EmailTemplateBuilder.openEmailDraft(context, alertEmail)
                    }
                    signOutGoogleAndFirebase(context)
                    RoleStore.clear(context)
                    throw SecurityException(
                        "Your request to join the founder's team has been sent to the primary founder for approval. You will be notified once reviewed.",
                    )
                }
                val prefs = context.getSharedPreferences("print_easy_role_prefs", Context.MODE_PRIVATE)
                val founderRegistered = prefs.getBoolean("founder_account_registered_${user.uid}", false)
                if (founderRegistered || founderSignUpRequested) {
                    prefs.edit().putBoolean("founder_account_registered_${user.uid}", true).apply()
                    RoleStore.setApprovedFounderSession(context, true)
                    RoleStore.save(context, AppRole.FOUNDER)
                    onSignedIn(user.uid, AppRole.FOUNDER, false)
                } else {
                    pendingFounderSignupUid = user.uid
                    pendingFounderSignupEmail = user.email ?: "this Google account"
                }
            }
        }
    }

    // Resume an already-active Firebase session only (do not silently auto-sign-in after sign-out,
    // so switching between Customer, Shop Owner, and Founder always respects the selected mode).
    LaunchedEffect(Unit) {
        if (silentChecked) return@LaunchedEffect
        silentChecked = true
        val existing = auth.currentUser
        if (existing != null) {
            val savedRole = RoleStore.load(context)
            val isFounderAllowed = RoleStore.isAuthorizedFounder(existing.email) || RoleStore.isApprovedFounderSession(context)
            val resolvedRole = if (savedRole == AppRole.FOUNDER && !isFounderAllowed) {
                AppRole.CUSTOMER
            } else {
                savedRole
            }
            onSignedIn(existing.uid, resolvedRole, false)
        }
    }

    // Dialog: Signed into Shop portal — choose Owner Sign-Up OR Staff Member Join Request
    if (pendingShopSignupUid != null && !showStaffJoinDialog) {
        AlertDialog(
            onDismissRequest = {
                scope.launch {
                    signOutGoogleAndFirebase(context)
                    RoleStore.clear(context)
                }
                pendingShopSignupUid = null
                pendingShopSignupEmail = null
            },
            title = { Text("Continue as Owner or Staff") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Signed in as ${pendingShopSignupEmail.orEmpty()}. Choose how you want to continue in the Shop portal:",
                    )
                    val pendingReq = staffMyRequests.firstOrNull { it.status == "pending" }
                    if (pendingReq != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Pending request: ${pendingReq.shopName} (waiting for the shop owner to accept).",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    Button(
                        onClick = {
                            val uid = pendingShopSignupUid ?: return@Button
                            pendingShopSignupUid = null
                            pendingShopSignupEmail = null
                            RoleStore.save(context, AppRole.SHOP_OWNER)
                            onSignedIn(uid, AppRole.SHOP_OWNER, true)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("confirm_shop_owner_signup_button"),
                    ) {
                        Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Sign up as Shop Owner")
                    }
                    OutlinedButton(
                        onClick = {
                            staffStatusMessage = null
                            staffSearchQuery = ""
                            showStaffJoinDialog = true
                            scope.launch {
                                staffLoading = true
                                staffAllShops = syncRepo.fetchPublicShops().getOrDefault(emptyList())
                                staffMyRequests = platformCloud.fetchMyStaffRequests().getOrDefault(emptyList())
                                staffLoading = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("join_as_staff_button"),
                    ) {
                        Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("Log in as Staff Member")
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            signOutGoogleAndFirebase(context)
                            RoleStore.clear(context)
                        }
                        pendingShopSignupUid = null
                        pendingShopSignupEmail = null
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    // Dialog: Fuzzy shop search for Staff Members to request owner approval
    if (showStaffJoinDialog) {
        val matches = remember(staffAllShops, staffSearchQuery) {
            PlatformCloudRepository.findMatchingShops(staffAllShops, staffSearchQuery)
        }
        AlertDialog(
            onDismissRequest = { showStaffJoinDialog = false },
            title = { Text("Find Your Shop") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        "Type your shop's name (partial or slightly misspelled names still match), pick it from the list, and send a request to the shop owner.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = staffSearchQuery,
                        onValueChange = { staffSearchQuery = it; staffStatusMessage = null },
                        label = { Text("Shop Name or Code") },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("staff_shop_search_input"),
                    )
                    if (staffLoading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Text("Searching shops…", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (staffSearchQuery.trim().length >= 2 && matches.isEmpty()) {
                        Text("No matching shop found. Try a shorter word or the shop code.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    } else {
                        matches.forEach { shop ->
                            val alreadyRequested = staffMyRequests.any { it.shopId == shop.id && it.status == "pending" }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(shop.name, fontWeight = FontWeight.Bold)
                                    Text("${shop.landmarkDirections.ifBlank { shop.location }} · #${shop.shopCode}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Button(
                                        enabled = !alreadyRequested,
                                        onClick = {
                                            scope.launch {
                                                platformCloud.submitStaffJoinRequest(shop)
                                                    .onSuccess {
                                                        staffMyRequests = platformCloud.fetchMyStaffRequests().getOrDefault(emptyList())
                                                        staffStatusMessage = "Request sent to ${shop.name}! The shop owner will receive a notification to accept or reject."
                                                    }
                                                    .onFailure {
                                                        staffStatusMessage = "Could not send request: ${it.message}"
                                                    }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (alreadyRequested) "Request Pending" else "Request to Join")
                                    }
                                }
                            }
                        }
                    }
                    staffStatusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStaffJoinDialog = false }) { Text("Done") }
            },
        )
    }

    // Dialog: Authorized Founder account not registered on this device yet → prompt to Sign up as Founder
    if (pendingFounderSignupUid != null) {
        AlertDialog(
            onDismissRequest = {
                scope.launch {
                    signOutGoogleAndFirebase(context)
                    RoleStore.clear(context)
                }
                pendingFounderSignupUid = null
                pendingFounderSignupEmail = null
            },
            title = { Text("Sign up as Founder") },
            text = {
                Text(
                    "Your Google account (${pendingFounderSignupEmail.orEmpty()}) is authorized, but no Founder account profile has been created yet. Create your Founder account now?",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val uid = pendingFounderSignupUid ?: return@Button
                        context.getSharedPreferences("print_easy_role_prefs", Context.MODE_PRIVATE)
                            .edit()
                            .putBoolean("founder_account_registered_$uid", true)
                            .apply()
                        pendingFounderSignupUid = null
                        pendingFounderSignupEmail = null
                        RoleStore.save(context, AppRole.FOUNDER)
                        onSignedIn(uid, AppRole.FOUNDER, false)
                    },
                    modifier = Modifier.testTag("confirm_founder_signup_button"),
                ) {
                    Text("Sign up as Founder")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            signOutGoogleAndFirebase(context)
                            RoleStore.clear(context)
                        }
                        pendingFounderSignupUid = null
                        pendingFounderSignupEmail = null
                    },
                ) {
                    Text("Cancel")
                }
            },
        )
    }

    fun launchInteractiveSignIn(role: AppRole) {
        if (loading) return
        if (activity == null) {
            errorMessage = "Please reopen the app and try signing in again."
            return
        }
        if (webClientId.isBlank()) {
            errorMessage = "Google Sign-In configuration is missing."
            return
        }
        loading = true
        errorMessage = null
        scope.launch {
            try {
                val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
                val req = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val response = credentialManager.getCredential(activity, req)
                val cred = response.credential
                if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    completeFirebaseSignIn(googleCred.idToken, role)
                } else {
                    errorMessage = "Unexpected sign-in response. Please try again."
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: GetCredentialCancellationException) {
                errorMessage = "Sign-in cancelled."
            } catch (_: NoCredentialException) {
                errorMessage = "No Google account found on this device. Add one in Settings and try again."
            } catch (se: SecurityException) {
                errorMessage = se.message ?: "Unauthorized account."
            } catch (e: GetCredentialException) {
                errorMessage = e.localizedMessage ?: "Google Sign-In failed. Please try again."
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Sign-in failed. Check your connection."
            } finally {
                loading = false
            }
        }
    }

    val cs = MaterialTheme.colorScheme
    val topBg by animateColorAsState(
        targetValue = if (isFounderMode) FounderPalette.BgTop else cs.primaryContainer.copy(alpha = 0.58f),
        animationSpec = tween(320),
        label = "authTopBg",
    )
    val bottomBg by animateColorAsState(
        targetValue = if (isFounderMode) FounderPalette.BgBottom else cs.background,
        animationSpec = tween(320),
        label = "authBottomBg",
    )

    val countdownProgress by animateFloatAsState(
        targetValue = if (enteringConsole) {
            1f
        } else if (countdownValue in 1..COUNTDOWN_TOTAL_STEPS) {
            (COUNTDOWN_TOTAL_STEPS - countdownValue + 1).toFloat() / COUNTDOWN_TOTAL_STEPS.toFloat()
        } else {
            0f
        },
        animationSpec = tween(durationMillis = 480),
        label = "countdownProgress",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(topBg, bottomBg, bottomBg),
                ),
            )
            .safeDrawingPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Brand lockup: printer icon next to "Print Easy" wordmark
            // Double-tap and press-and-hold "Print Easy" (~3s) triggers the hidden countdown
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(vertical = 4.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (isFounderMode) FounderPalette.Accent else cs.primary,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isFounderMode) Icons.Rounded.AdminPanelSettings else Icons.Rounded.Print,
                        contentDescription = stringResource(R.string.app_name),
                        tint = if (isFounderMode) FounderPalette.OnAccent else cs.onPrimary,
                        modifier = Modifier.size(30.dp),
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .pointerInput(selectedMode) {
                            if (selectedMode == AppRole.FOUNDER) return@pointerInput
                            awaitEachGesture {
                                // Require at least 6 rapid taps (strictly more than 5), then a long press
                                var tapCount = 0
                                while (tapCount < REQUIRED_TAPS_BEFORE_HOLD) {
                                    val down = if (tapCount == 0) {
                                        awaitFirstDown(requireUnconsumed = false)
                                    } else {
                                        withTimeoutOrNull(TAP_CHAIN_WINDOW_MS) {
                                            awaitFirstDown(requireUnconsumed = false)
                                        } ?: return@awaitEachGesture
                                    }
                                    if (!down.pressed) return@awaitEachGesture
                                    val up = withTimeoutOrNull(TAP_MAX_DURATION_MS) {
                                        waitForUpOrCancellation()
                                    } ?: return@awaitEachGesture
                                    if (up.pressed) return@awaitEachGesture
                                    tapCount++
                                }

                                // After 6+ taps, wait for the press-and-hold within the tap window
                                val holdDown = withTimeoutOrNull(TAP_CHAIN_WINDOW_MS) {
                                    awaitFirstDown(requireUnconsumed = false)
                                } ?: return@awaitEachGesture

                                if (holdDown.pressed) {
                                    holdJob?.cancel()
                                    holdJob = scope.launch {
                                        delay(COUNTDOWN_REVEAL_DELAY_MS)
                                        enteringConsole = false
                                        showUnlockBanner = true
                                        for (tick in COUNTDOWN_TOTAL_STEPS downTo 1) {
                                            countdownValue = tick
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            delay(COUNTDOWN_STEP_MS)
                                        }
                                        countdownValue = 0
                                        enteringConsole = true
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        delay(950L)
                                        showUnlockBanner = false
                                        enteringConsole = false
                                        errorMessage = null
                                        selectedMode = AppRole.FOUNDER
                                    }
                                    waitForUpOrCancellation()
                                    if (!enteringConsole) {
                                        holdJob?.cancel()
                                        holdJob = null
                                        showUnlockBanner = false
                                        countdownValue = 0
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp)
                        .testTag("brand_wordmark"),
                ) {
                    Text(
                        text = "Print Easy",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                        ),
                        color = if (isFounderMode) FounderPalette.TextPrimary else cs.onBackground,
                    )
                }
            }

            AnimatedContent(
                targetState = selectedMode,
                transitionSpec = {
                    (fadeIn(tween(240)) + scaleIn(initialScale = 0.97f, animationSpec = spring(stiffness = Spring.StiffnessMediumLow)))
                        .togetherWith(fadeOut(tween(180)) + scaleOut(targetScale = 0.97f))
                },
                label = "authModeContent",
            ) { mode ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    when (mode) {
                        AppRole.CUSTOMER -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Print Without the Wait",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = cs.onBackground,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Send documents straight to a print shop counter, track your pickup code, and pay your way.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cs.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    FeatureBullet(
                                        icon = Icons.Rounded.QrCodeScanner,
                                        label = "Scan a shop QR or upload over Wi-Fi",
                                        founderStyle = false,
                                    )
                                    FeatureBullet(
                                        icon = Icons.Rounded.TrackChanges,
                                        label = "Track live progress with your 4-digit code",
                                        founderStyle = false,
                                    )
                                    FeatureBullet(
                                        icon = Icons.Rounded.Payments,
                                        label = "Pay Cash, MTN MoMo, or Airtel Money",
                                        founderStyle = false,
                                    )
                                }
                            }
                        }

                        AppRole.SHOP_OWNER, AppRole.SHOP_STAFF -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "Shop Portal",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = cs.primary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Sign in with Google as a shop owner or approved staff member to manage jobs and counter Wi-Fi.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cs.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    FeatureBullet(
                                        icon = Icons.Rounded.QrCode2,
                                        label = "Counter QR & offline Wi-Fi uploads",
                                        founderStyle = false,
                                    )
                                    FeatureBullet(
                                        icon = Icons.Rounded.CloudDone,
                                        label = "Automatic cloud sync for your shop",
                                        founderStyle = false,
                                    )
                                    FeatureBullet(
                                        icon = Icons.Rounded.VerifiedUser,
                                        label = "Private owner-only account protection",
                                        founderStyle = false,
                                    )
                                }
                            }
                        }

                        AppRole.FOUNDER -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = FounderPalette.AccentSoft,
                                    modifier = Modifier.border(1.dp, FounderPalette.Accent.copy(alpha = 0.45f), CircleShape),
                                ) {
                                    Text(
                                        text = "RESTRICTED ACCESS",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.2.sp,
                                        ),
                                        color = FounderPalette.Accent,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Founder's Console",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = FounderPalette.TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = "Verify with the authorized founder Google account to configure platform rules and monitor activity.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = FounderPalette.TextMuted,
                                    textAlign = TextAlign.Center,
                                )
                            }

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
                                    FeatureBullet(
                                        icon = Icons.Rounded.Shield,
                                        label = "Google-verified founder access only",
                                        founderStyle = true,
                                    )
                                    FeatureBullet(
                                        icon = Icons.Rounded.AdminPanelSettings,
                                        label = "Platform commission & retention rules",
                                        founderStyle = true,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isFounderMode) FounderPalette.ErrorBg else cs.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = if (isFounderMode) FounderPalette.ErrorText else cs.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Button(
                    onClick = { launchInteractiveSignIn(selectedMode) },
                    enabled = !loading,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isFounderMode) FounderPalette.Accent else cs.primary,
                        contentColor = if (isFounderMode) FounderPalette.OnAccent else cs.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag(
                            when (selectedMode) {
                                AppRole.CUSTOMER -> "login_to_print_button"
                                AppRole.SHOP_OWNER, AppRole.SHOP_STAFF -> "shop_owner_sign_in_button"
                                AppRole.FOUNDER -> "founder_sign_in_button"
                            },
                        ),
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            color = if (isFounderMode) FounderPalette.OnAccent else cs.onPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Text(
                            text = when (selectedMode) {
                                AppRole.CUSTOMER -> "Log In to Print"
                                AppRole.SHOP_OWNER, AppRole.SHOP_STAFF -> "Continue with Google"
                                AppRole.FOUNDER -> "Sign in with Google"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                when (selectedMode) {
                    AppRole.CUSTOMER -> {
                        TextButton(
                            onClick = { launchInteractiveSignIn(AppRole.CUSTOMER) },
                            enabled = !loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("login_as_customer_link"),
                        ) {
                            Text(
                                text = "Log in as Customer",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = cs.primary,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth(0.55f),
                        ) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = cs.outlineVariant.copy(alpha = 0.6f),
                            )
                            Text(
                                text = "or",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                            HorizontalDivider(
                                modifier = Modifier.weight(1f),
                                color = cs.outlineVariant.copy(alpha = 0.6f),
                            )
                        }

                        TextButton(
                            onClick = {
                                errorMessage = null
                                selectedMode = AppRole.SHOP_OWNER
                            },
                            enabled = !loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("login_as_shop_owner_link"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = "Log in as Shop",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }

                    AppRole.SHOP_OWNER, AppRole.SHOP_STAFF -> {
                        TextButton(
                            onClick = {
                                errorMessage = null
                                selectedMode = AppRole.CUSTOMER
                            },
                            enabled = !loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("back_to_customer_link"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "Back to Customer Sign-In",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = cs.primary,
                            )
                        }
                    }

                    AppRole.FOUNDER -> {
                        TextButton(
                            onClick = {
                                errorMessage = null
                                founderSignUpRequested = true
                                launchInteractiveSignIn(AppRole.FOUNDER)
                            },
                            enabled = !loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("founder_signup_link"),
                        ) {
                            Text(
                                text = "New founder? Sign up with Google",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = FounderPalette.Accent,
                            )
                        }
                        TextButton(
                            onClick = {
                                errorMessage = null
                                founderSignUpRequested = false
                                selectedMode = AppRole.CUSTOMER
                            },
                            enabled = !loading,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("exit_founder_login_link"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = null,
                                tint = FounderPalette.TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.size(6.dp))
                            Text(
                                text = "Exit Founder Login",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = FounderPalette.TextMuted,
                            )
                        }
                    }
                }
            }
        }

        // Floating developer-mode-style countdown banner
        AnimatedVisibility(
            visible = showUnlockBanner,
            enter = slideInVertically(initialOffsetY = { it / 2 }) + fadeIn(tween(180)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }) + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 18.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = FounderPalette.SurfaceRaised,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .border(
                        width = 1.dp,
                        color = FounderPalette.Accent.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .testTag("founder_countdown_toast"),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = if (enteringConsole) {
                            "Entering Founder's Console…"
                        } else {
                            "Keep holding… $countdownValue"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (enteringConsole) FounderPalette.Accent else FounderPalette.TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    LinearProgressIndicator(
                        progress = { countdownProgress },
                        color = FounderPalette.Accent,
                        trackColor = FounderPalette.Border,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeatureBullet(
    icon: ImageVector,
    label: String,
    founderStyle: Boolean,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (founderStyle) FounderPalette.AccentSoft else cs.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (founderStyle) FounderPalette.Accent else cs.primary,
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (founderStyle) FounderPalette.TextPrimary else cs.onSurface,
        )
    }
}
