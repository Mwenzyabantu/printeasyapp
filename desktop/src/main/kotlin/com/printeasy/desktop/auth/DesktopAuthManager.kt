package com.printeasy.desktop.auth

import com.printeasy.desktop.copilot.DesktopRole
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.awt.Desktop
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Properties
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

data class DesktopUserSession(
    val userId: String,
    val displayName: String,
    val email: String,
    val role: DesktopRole,
    val authProvider: String, // "google" | "local"
    val signedInAtMs: Long = System.currentTimeMillis(),
)

/**
 * Desktop authentication & session manager.
 *
 * Google Sign-In uses real OAuth 2.0 Authorization Code Flow with PKCE on a local
 * loopback port (http://127.0.0.1:<port>/callback) opening the user's system browser.
 * Zero secrets are hardcoded — provide GOOGLE_DESKTOP_CLIENT_ID (and optional
 * GOOGLE_DESKTOP_CLIENT_SECRET) via environment variables or ~/.printeasy/auth.properties.
 */
object DesktopAuthManager {
    private val json = Json { ignoreUnknownKeys = true }

    private val configDir: File by lazy {
        File(System.getProperty("user.home"), ".printeasy").apply { if (!exists()) mkdirs() }
    }
    private val sessionFile: File by lazy { File(configDir, "session.properties") }
    private val authConfigFile: File by lazy { File(configDir, "auth.properties") }

    fun loadSession(): DesktopUserSession? {
        if (!sessionFile.exists()) return null
        return runCatching {
            val props = Properties()
            sessionFile.inputStream().use { props.load(it) }
            val email = props.getProperty("email")?.trim().orEmpty()
            val name = props.getProperty("displayName")?.trim().orEmpty()
            val roleName = props.getProperty("role")?.trim().orEmpty()
            val role = runCatching { DesktopRole.valueOf(roleName) }.getOrNull() ?: return null
            if (email.isEmpty() || name.isEmpty()) return null
            DesktopUserSession(
                userId = props.getProperty("userId").orEmpty().ifBlank { email },
                displayName = name,
                email = email,
                role = role,
                authProvider = props.getProperty("provider").orEmpty().ifBlank { "local" },
                signedInAtMs = props.getProperty("signedInAtMs")?.toLongOrNull() ?: System.currentTimeMillis(),
            )
        }.getOrNull()
    }

    fun saveSession(session: DesktopUserSession) {
        runCatching {
            val props = Properties().apply {
                setProperty("userId", session.userId)
                setProperty("displayName", session.displayName)
                setProperty("email", session.email)
                setProperty("role", session.role.name)
                setProperty("provider", session.authProvider)
                setProperty("signedInAtMs", session.signedInAtMs.toString())
            }
            sessionFile.outputStream().use { props.store(it, "Print Easy Desktop Session") }
        }
    }

    fun signOut() {
        runCatching { if (sessionFile.exists()) sessionFile.delete() }
    }

    fun authConfigPath(): String = authConfigFile.absolutePath

    private fun readAuthSetting(key: String): String {
        val env = System.getenv(key)?.trim().orEmpty()
        if (env.isNotEmpty() && !env.startsWith("YOUR_")) return env
        if (authConfigFile.exists()) {
            val props = Properties()
            runCatching { authConfigFile.inputStream().use { props.load(it) } }
            val fromFile = props.getProperty(key)?.trim().orEmpty()
            if (fromFile.isNotEmpty() && !fromFile.startsWith("YOUR_")) return fromFile
        }
        return ""
    }

    fun isGoogleOAuthConfigured(): Boolean = readAuthSetting("GOOGLE_DESKTOP_CLIENT_ID").isNotEmpty()

    /**
     * Performs a real OAuth 2.0 + PKCE Google Sign-In using the system browser.
     * Returns failure with a clear setup message if GOOGLE_DESKTOP_CLIENT_ID is not set.
     */
    suspend fun signInWithGoogle(selectedRole: DesktopRole): Result<DesktopUserSession> = withContext(Dispatchers.IO) {
        runCatching {
            val clientId = readAuthSetting("GOOGLE_DESKTOP_CLIENT_ID")
            val clientSecret = readAuthSetting("GOOGLE_DESKTOP_CLIENT_SECRET")
            if (clientId.isEmpty()) {
                error(
                    "Google Sign-In needs your OAuth Desktop Client ID. Add GOOGLE_DESKTOP_CLIENT_ID=... to ${authConfigFile.absolutePath} (or env var), then click Continue with Google again.",
                )
            }

            val codeVerifier = generateCodeVerifier()
            val codeChallenge = generateCodeChallenge(codeVerifier)
            val state = generateRandomUrlSafe(18)

            val codeFuture = CompletableFuture<Result<String>>()
            val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
            val port = server.address.port
            val redirectUri = "http://127.0.0.1:$port/callback"

            server.createContext("/callback") { exchange ->
                val rawQuery = exchange.requestURI.rawQuery.orEmpty()
                val params = parseQueryParams(rawQuery)
                val returnedState = params["state"]
                val error = params["error"]
                val code = params["code"]

                val html: String
                if (error != null) {
                    codeFuture.complete(Result.failure(IllegalStateException("Google sign-in was cancelled ($error).")))
                    html = "<html><body style='font-family:system-ui;text-align:center;padding:60px'><h2>Sign-in cancelled</h2><p>You can close this window and return to Print Easy.</p></body></html>"
                } else if (returnedState != state || code.isNullOrBlank()) {
                    codeFuture.complete(Result.failure(IllegalStateException("Security check failed (state mismatch).")))
                    html = "<html><body style='font-family:system-ui;text-align:center;padding:60px'><h2>Sign-in failed</h2><p>Please close this tab and try again in Print Easy.</p></body></html>"
                } else {
                    codeFuture.complete(Result.success(code))
                    html = "<html><body style='font-family:system-ui;text-align:center;padding:60px'><h2>Signed in to Print Easy</h2><p>You can close this browser tab and return to the desktop app.</p></body></html>"
                }
                val bytes = html.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.add("Content-Type", "text/html; charset=utf-8")
                exchange.sendResponseHeaders(200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()

            try {
                val authUrl = buildString {
                    append("https://accounts.google.com/o/oauth2/v2/auth")
                    append("?client_id=").append(enc(clientId))
                    append("&redirect_uri=").append(enc(redirectUri))
                    append("&response_type=code")
                    append("&scope=").append(enc("openid email profile"))
                    append("&code_challenge=").append(enc(codeChallenge))
                    append("&code_challenge_method=S256")
                    append("&state=").append(enc(state))
                    append("&prompt=select_account")
                }
                if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                    Desktop.getDesktop().browse(URI(authUrl))
                } else {
                    error("Could not open browser automatically. Open this link manually:\n$authUrl")
                }

                val authCode = codeFuture.get(180, TimeUnit.SECONDS).getOrThrow()

                val formBody = buildString {
                    append("code=").append(enc(authCode))
                    append("&client_id=").append(enc(clientId))
                    if (clientSecret.isNotEmpty()) {
                        append("&client_secret=").append(enc(clientSecret))
                    }
                    append("&redirect_uri=").append(enc(redirectUri))
                    append("&grant_type=authorization_code")
                    append("&code_verifier=").append(enc(codeVerifier))
                }
                val tokenResp = httpPostForm("https://oauth2.googleapis.com/token", formBody)
                val tokenJson = json.parseToJsonElement(tokenResp).jsonObject
                val accessToken = tokenJson["access_token"]?.jsonPrimitive?.content
                    ?: error("Google did not return an access token.")

                val userInfoResp = httpGetBearer("https://www.googleapis.com/oauth2/v3/userinfo", accessToken)
                val profile = json.parseToJsonElement(userInfoResp).jsonObject
                val sub = profile["sub"]?.jsonPrimitive?.content.orEmpty()
                val email = profile["email"]?.jsonPrimitive?.content
                    ?: error("Google account email not available.")
                val displayName = profile["name"]?.jsonPrimitive?.content
                    ?.takeIf { it.isNotBlank() }
                    ?: email.substringBefore('@')

                val session = DesktopUserSession(
                    userId = sub.ifBlank { email },
                    displayName = displayName,
                    email = email,
                    role = selectedRole,
                    authProvider = "google",
                )
                saveSession(session)
                session
            } finally {
                server.stop(0)
            }
        }
    }

    /**
     * Local profile sign-in persisted to disk so counter staff / owners / customers
     * can work offline or before registering a Desktop Google OAuth client ID.
     */
    fun signInLocal(displayName: String, email: String, role: DesktopRole): DesktopUserSession {
        val cleanName = displayName.trim().ifBlank { email.trim().substringBefore('@').ifBlank { role.label } }
        val cleanEmail = email.trim()
        val session = DesktopUserSession(
            userId = "local_${cleanEmail.lowercase()}",
            displayName = cleanName,
            email = cleanEmail,
            role = role,
            authProvider = "local",
        )
        saveSession(session)
        return session
    }

    private fun httpPostForm(urlStr: String, body: String): String {
        val conn = URI(urlStr).toURL().openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.doOutput = true
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.outputStream.use { it.write(body.toByteArray(StandardCharsets.UTF_8)) }
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (conn.responseCode !in 200..299) error("Token exchange failed (${conn.responseCode}): $text")
        return text
    }

    private fun httpGetBearer(urlStr: String, token: String): String {
        val conn = URI(urlStr).toURL().openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Authorization", "Bearer $token")
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (conn.responseCode !in 200..299) error("Profile fetch failed (${conn.responseCode}): $text")
        return text
    }

    private fun parseQueryParams(query: String): Map<String, String> =
        query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null
            else URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8) to
                URLDecoder.decode(pair.substring(idx + 1), StandardCharsets.UTF_8)
        }.toMap()

    private fun generateCodeVerifier(): String = generateRandomUrlSafe(32)

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(StandardCharsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)
}
