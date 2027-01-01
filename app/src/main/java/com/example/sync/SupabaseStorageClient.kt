package com.example.sync

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CloudStoredFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val mimeType: String,
    val updatedAt: String,
    val publicUrl: String,
)

/**
 * Zero-dependency Supabase Storage REST client for Android.
 * Reads credentials strictly from BuildConfig (populated via AI Studio Secrets panel / .env).
 * Keeps cloud file sync completely off paid Firebase Storage.
 */
object SupabaseStorageClient {
    private fun cleanUrl(raw: String?): String = raw?.trim().orEmpty().trimEnd('/')

    private fun baseUrl(): String = cleanUrl(BuildConfig.SUPABASE_URL)
    private fun anonKey(): String = BuildConfig.SUPABASE_ANON_KEY.trim()
    private fun bucket(): String = BuildConfig.SUPABASE_BUCKET.trim().ifBlank { "printeasy-files" }

    fun isConfigured(): Boolean {
        val url = baseUrl()
        val key = anonKey()
        return url.startsWith("https://") &&
            !url.contains("YOUR_SUPABASE", ignoreCase = true) &&
            key.isNotBlank() &&
            !key.contains("YOUR_SUPABASE", ignoreCase = true)
    }

    fun publicObjectUrl(objectPath: String): String {
        val safePath = objectPath.trimStart('/').split("/").joinToString("/") {
            URLEncoder.encode(it, "UTF-8").replace("+", "%20")
        }
        return "${baseUrl()}/storage/v1/object/public/${bucket()}/$safePath"
    }

    suspend fun uploadFile(
        file: File,
        remotePath: String = file.name,
        contentType: String = "application/octet-stream",
    ): Result<CloudStoredFile> = withContext(Dispatchers.IO) {
        runCatching {
            require(isConfigured()) { "Supabase Storage is not configured yet. Add SUPABASE_URL and SUPABASE_ANON_KEY in AI Studio Secrets." }
            require(file.exists() && file.isFile) { "File not found: ${file.name}" }
            val cleanPath = remotePath.trimStart('/').replace("\\", "/")
            val encodedPath = cleanPath.split("/").joinToString("/") {
                URLEncoder.encode(it, "UTF-8").replace("+", "%20")
            }
            val endpoint = URL("${baseUrl()}/storage/v1/object/${bucket()}/$encodedPath")
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("Authorization", "Bearer ${anonKey()}")
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Content-Type", contentType)
                setRequestProperty("x-upsert", "true")
            }
            file.inputStream().use { input ->
                conn.outputStream.use { output -> input.copyTo(output) }
            }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            check(code in 200..299) { "Supabase upload failed (HTTP $code): $body" }
            CloudStoredFile(
                name = cleanPath.substringAfterLast('/'),
                path = cleanPath,
                sizeBytes = file.length(),
                mimeType = contentType,
                updatedAt = "",
                publicUrl = publicObjectUrl(cleanPath),
            )
        }
    }

    suspend fun listFiles(prefix: String = ""): Result<List<CloudStoredFile>> = withContext(Dispatchers.IO) {
        runCatching {
            require(isConfigured()) { "Supabase Storage is not configured yet." }
            val endpoint = URL("${baseUrl()}/storage/v1/object/list/${bucket()}")
            val payload = JSONObject().apply {
                put("prefix", prefix.trim('/'))
                put("limit", 100)
                put("offset", 0)
                put("sortBy", JSONObject().apply {
                    put("column", "updated_at")
                    put("order", "desc")
                })
            }.toString()
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer ${anonKey()}")
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            check(code in 200..299) { "Supabase list failed (HTTP $code): $body" }
            val arr = JSONArray(body)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").ifBlank { continue }
                    val meta = obj.optJSONObject("metadata")
                    val path = if (prefix.isBlank()) name else "${prefix.trim('/')}/$name"
                    add(
                        CloudStoredFile(
                            name = name,
                            path = path,
                            sizeBytes = meta?.optLong("size", 0L) ?: 0L,
                            mimeType = meta?.optString("mimetype").orEmpty(),
                            updatedAt = obj.optString("updated_at"),
                            publicUrl = publicObjectUrl(path),
                        ),
                    )
                }
            }
        }
    }

    suspend fun deleteFile(objectPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            require(isConfigured()) { "Supabase Storage is not configured yet." }
            val cleanPath = objectPath.trimStart('/')
            val endpoint = URL("${baseUrl()}/storage/v1/object/${bucket()}")
            val payload = JSONObject().put("prefixes", JSONArray().put(cleanPath)).toString()
            val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                doOutput = true
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Authorization", "Bearer ${anonKey()}")
                setRequestProperty("apikey", anonKey())
                setRequestProperty("Content-Type", "application/json")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            check(code in 200..299) { "Supabase delete failed (HTTP $code): $body" }
        }
    }
}
