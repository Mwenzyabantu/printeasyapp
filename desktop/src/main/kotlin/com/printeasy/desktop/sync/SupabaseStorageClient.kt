package com.printeasy.desktop.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.util.Properties

data class DesktopCloudFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val mimeType: String,
    val updatedAt: String,
    val publicUrl: String,
)

/**
 * Zero-dependency Supabase Storage REST client for Print Easy Desktop.
 * Loads config from environment variables (SUPABASE_URL, SUPABASE_ANON_KEY, SUPABASE_BUCKET)
 * or ~/.printeasy/supabase.properties — never hardcoded in source control.
 */
object SupabaseStorageClient {
    private val json = Json { ignoreUnknownKeys = true }

    private fun propsFile(): File {
        val dir = File(System.getProperty("user.home"), ".printeasy")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, "supabase.properties")
    }

    private fun loadConfig(): Triple<String, String, String> {
        val fileProps = Properties()
        val f = propsFile()
        if (f.exists()) runCatching { f.inputStream().use { fileProps.load(it) } }
        val url = (System.getenv("SUPABASE_URL") ?: fileProps.getProperty("SUPABASE_URL").orEmpty()).trim().trimEnd('/')
        val key = (System.getenv("SUPABASE_ANON_KEY") ?: fileProps.getProperty("SUPABASE_ANON_KEY").orEmpty()).trim()
        val bucket = (System.getenv("SUPABASE_BUCKET") ?: fileProps.getProperty("SUPABASE_BUCKET").orEmpty())
            .trim().ifBlank { "printeasy-files" }
        return Triple(url, key, bucket)
    }

    fun isConfigured(): Boolean {
        val (url, key, _) = loadConfig()
        return url.startsWith("https://") &&
            !url.contains("YOUR_SUPABASE", ignoreCase = true) &&
            key.isNotBlank() &&
            !key.contains("YOUR_SUPABASE", ignoreCase = true)
    }

    fun publicObjectUrl(objectPath: String): String {
        val (url, _, bucket) = loadConfig()
        val safePath = objectPath.trimStart('/').split("/").joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        return "$url/storage/v1/object/public/$bucket/$safePath"
    }

    suspend fun uploadFile(file: File, remotePath: String = file.name, contentType: String = "application/octet-stream"): Result<DesktopCloudFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val (url, key, bucket) = loadConfig()
                require(isConfigured()) { "Supabase Storage is not configured. Set SUPABASE_URL and SUPABASE_ANON_KEY in env or ~/.printeasy/supabase.properties." }
                require(file.exists() && file.isFile) { "File not found: ${file.name}" }
                val cleanPath = remotePath.trimStart('/').replace("\\", "/")
                val encodedPath = cleanPath.split("/").joinToString("/") {
                    URLEncoder.encode(it, "UTF-8").replace("+", "%20")
                }
                val conn = (URI("$url/storage/v1/object/$bucket/$encodedPath").toURL().openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 15_000
                    readTimeout = 60_000
                    setRequestProperty("Authorization", "Bearer $key")
                    setRequestProperty("apikey", key)
                    setRequestProperty("Content-Type", contentType)
                    setRequestProperty("x-upsert", "true")
                }
                file.inputStream().use { input -> conn.outputStream.use { output -> input.copyTo(output) } }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                conn.disconnect()
                check(code in 200..299) { "Supabase upload failed (HTTP $code): $body" }
                DesktopCloudFile(
                    name = cleanPath.substringAfterLast('/'),
                    path = cleanPath,
                    sizeBytes = file.length(),
                    mimeType = contentType,
                    updatedAt = "",
                    publicUrl = publicObjectUrl(cleanPath),
                )
            }
        }

    suspend fun listFiles(prefix: String = ""): Result<List<DesktopCloudFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val (url, key, bucket) = loadConfig()
            require(isConfigured()) { "Supabase Storage is not configured." }
            val payload = buildJsonObject {
                put("prefix", prefix.trim('/'))
                put("limit", 100)
                put("offset", 0)
            }.toString()
            val conn = (URI("$url/storage/v1/object/list/$bucket").toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer $key")
                setRequestProperty("apikey", key)
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            check(code in 200..299) { "Supabase list failed (HTTP $code): $body" }
            val arr = json.decodeFromString<JsonArray>(body)
            arr.mapNotNull { el ->
                val obj = el.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content.orEmpty()
                if (name.isBlank()) return@mapNotNull null
                val meta = obj["metadata"]?.jsonObject
                val path = if (prefix.isBlank()) name else "${prefix.trim('/')}/$name"
                DesktopCloudFile(
                    name = name,
                    path = path,
                    sizeBytes = meta?.get("size")?.jsonPrimitive?.longOrNull ?: 0L,
                    mimeType = meta?.get("mimetype")?.jsonPrimitive?.content.orEmpty(),
                    updatedAt = obj["updated_at"]?.jsonPrimitive?.content.orEmpty(),
                    publicUrl = publicObjectUrl(path),
                )
            }
        }
    }
}
