package com.example.server

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LocalHttpServerTest {

    private fun findFreePort(): Int = ServerSocket(0).use { it.localPort }

    @Test
    fun `serves home page, ping, status, post message, and 404`() {
        val port = findFreePort()
        val requests = mutableListOf<String>()
        val messages = mutableListOf<Pair<String, String>>()

        val server = LocalHttpServer(
            port = port,
            deviceName = "Test Phone",
            onRequestLogged = { method, path, _, code ->
                requests.add("$method $path $code")
            },
            onMessageReceived = { sender, message, _ ->
                messages.add(sender to message)
            },
            statusProvider = { Triple(12L, requests.size, messages.size) },
            onServerError = { error(it) },
        )

        server.start()
        try {
            // 1. GET /
            val homeConn = URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection
            assertEquals(200, homeConn.responseCode)
            val html = homeConn.inputStream.bufferedReader().readText()
            assertTrue(html.contains("Print Easy"))
            assertTrue(html.contains("FastPrint Campus"))
            homeConn.disconnect()

            // 1a. Device detection for Phone, Tablet, and Laptop/Desktop
            val phoneConn = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)")
            }
            assertEquals(200, phoneConn.responseCode)
            val phoneHtml = phoneConn.inputStream.bufferedReader().readText()
            assertTrue(phoneHtml.contains("data-device=\"phone\""))
            phoneConn.disconnect()

            val tabletConn = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X)")
            }
            assertEquals(200, tabletConn.responseCode)
            val tabletHtml = tabletConn.inputStream.bufferedReader().readText()
            assertTrue(tabletHtml.contains("data-device=\"tablet\""))
            tabletConn.disconnect()

            val desktopConn = (URL("http://127.0.0.1:$port/").openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            }
            assertEquals(200, desktopConn.responseCode)
            val desktopHtml = desktopConn.inputStream.bufferedReader().readText()
            assertTrue(desktopHtml.contains("data-device=\"desktop\""))
            desktopConn.disconnect()

            // 1b. GET /counter
            val counterConn = URL("http://127.0.0.1:$port/counter").openConnection() as HttpURLConnection
            assertEquals(200, counterConn.responseCode)
            val counterHtml = counterConn.inputStream.bufferedReader().readText()
            assertTrue(counterHtml.contains("Counter Queue"))
            counterConn.disconnect()

            // 1c. GET /order/1234
            val trackConn = URL("http://127.0.0.1:$port/order/1234").openConnection() as HttpURLConnection
            assertEquals(200, trackConn.responseCode)
            val trackHtml = trackConn.inputStream.bufferedReader().readText()
            assertTrue(trackHtml.contains("Live Print Tracker"))
            assertTrue(trackHtml.contains("1234"))
            trackConn.disconnect()

            // 2. GET /api/ping
            val pingConn = URL("http://127.0.0.1:$port/api/ping").openConnection() as HttpURLConnection
            assertEquals(200, pingConn.responseCode)
            val pingBody = pingConn.inputStream.bufferedReader().readText()
            assertTrue(pingBody.contains("\"status\":\"ok\""))
            pingConn.disconnect()

            // 3. POST /api/message
            val postConn = (URL("http://127.0.0.1:$port/api/message").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
            val payload = """{"sender":"Laptop","message":"Hello Print Easy!"}"""
            postConn.outputStream.use { it.write(payload.toByteArray(StandardCharsets.UTF_8)) }
            assertEquals(200, postConn.responseCode)
            assertEquals(1, messages.size)
            assertEquals("Laptop", messages[0].first)
            assertEquals("Hello Print Easy!", messages[0].second)
            postConn.disconnect()

            // 4. GET /api/status
            val statusConn = URL("http://127.0.0.1:$port/api/status").openConnection() as HttpURLConnection
            assertEquals(200, statusConn.responseCode)
            val statusBody = statusConn.inputStream.bufferedReader().readText()
            assertTrue(statusBody.contains("\"online\":true"))
            assertTrue(statusBody.contains("\"messageCount\":1"))
            statusConn.disconnect()

            // 5. GET /does-not-exist -> 404
            val notFoundConn = URL("http://127.0.0.1:$port/does-not-exist").openConnection() as HttpURLConnection
            assertEquals(404, notFoundConn.responseCode)
            notFoundConn.disconnect()
        } finally {
            server.stop()
        }
    }
}
