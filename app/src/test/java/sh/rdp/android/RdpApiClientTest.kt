package sh.rdp.android

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import sh.rdp.android.data.api.RdpApiClient
import sh.rdp.android.data.api.RdpApiException
import sh.rdp.android.data.model.MetricTimeframe
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

class RdpApiClientTest {

    private data class StubResponse(
        val status: Int,
        val body: String,
        val contentType: String = "application/json"
    )

    private lateinit var serverSocket: ServerSocket
    private lateinit var acceptThread: Thread
    private lateinit var baseUrl: String
    private val routes = ConcurrentHashMap<String, StubResponse>()
    private val recordedRequests = CopyOnWriteArrayList<String>()

    @Before
    fun setUp() {
        routes.clear()
        recordedRequests.clear()
        serverSocket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        baseUrl = "http://127.0.0.1:${serverSocket.localPort}/api/v1"
        acceptThread = Thread {
            while (!serverSocket.isClosed) {
                val socket = try {
                    serverSocket.accept()
                } catch (_: Exception) {
                    break
                }
                socket.use { client ->
                    client.soTimeout = 5_000
                    val reader = BufferedReader(InputStreamReader(client.getInputStream(), StandardCharsets.UTF_8))
                    val requestLine = reader.readLine() ?: return@use
                    val parts = requestLine.split(" ")
                    val method = parts.getOrNull(0).orEmpty()
                    val fullTarget = parts.getOrNull(1).orEmpty()
                    val pathOnly = fullTarget.substringBefore("?")

                    var contentLength = 0
                    while (true) {
                        val header = reader.readLine() ?: break
                        if (header.isEmpty()) break
                        if (header.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = header.substringAfter(":").trim().toIntOrNull() ?: 0
                        }
                    }
                    if (contentLength > 0) {
                        val buf = CharArray(contentLength)
                        var read = 0
                        while (read < contentLength) {
                            val n = reader.read(buf, read, contentLength - read)
                            if (n <= 0) break
                            read += n
                        }
                    }

                    recordedRequests.add("$method $fullTarget")
                    val stub = routes[pathOnly] ?: StubResponse(404, """{"message":"Not Found"}""")
                    val bodyBytes = stub.body.toByteArray(StandardCharsets.UTF_8)
                    val reason = when (stub.status) {
                        200 -> "OK"
                        404 -> "Not Found"
                        422 -> "Unprocessable Entity"
                        else -> "Status"
                    }
                    val headers = buildString {
                        append("HTTP/1.1 ${stub.status} $reason\r\n")
                        append("Content-Type: ${stub.contentType}\r\n")
                        append("Content-Length: ${bodyBytes.size}\r\n")
                        append("Connection: close\r\n")
                        append("\r\n")
                    }
                    val out = client.getOutputStream()
                    out.write(headers.toByteArray(StandardCharsets.US_ASCII))
                    out.write(bodyBytes)
                    out.flush()
                }
            }
        }.apply {
            isDaemon = true
            start()
        }
    }

    @After
    fun tearDown() {
        runCatching { serverSocket.close() }
        runCatching { acceptThread.join(1_000) }
    }

    private fun respond(path: String, status: Int, body: String, contentType: String = "application/json") {
        routes[path] = StubResponse(status, body, contentType)
    }

    @Test
    fun getUpgradeOptionsUsesPrimaryUpgradeOptionsEndpointAndParsesPrices() = runBlocking {
        respond(
            "/api/v1/servers/42/upgrade-options",
            200,
            """
            {
              "data": {
                "can_upgrade": true,
                "current_plan_name": "Linux-10",
                "plans": [
                  {
                    "id": 18,
                    "name": "Linux-40",
                    "vcpu": 4,
                    "ram_mb": 8192,
                    "disk_gb": 80,
                    "monthly_price": "18.90",
                    "upgrade_cost": "100"
                  }
                ]
              }
            }
            """.trimIndent()
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)
        val opts = api.getUpgradeOptions("42")

        assertTrue(opts.canUpgrade)
        assertEquals("Linux-10", opts.currentPlanName)
        assertEquals(1, opts.plans.size)
        assertEquals("18.90", opts.plans[0].monthlyPriceEur)
        assertEquals("100.00", opts.plans[0].upgradeCostEur)
        assertEquals(listOf("GET /api/v1/servers/42/upgrade-options"), recordedRequests.toList())
    }

    @Test
    fun getServerGraphsScalesSeriesConsistentlyAndUsesBytesPerSecForLowTraffic() = runBlocking {
        respond(
            "/api/v1/servers/42/graphs",
            200,
            """
            {
              "data": [
                {"time": "2026-11-20T10:00:00Z", "cpu": 0.25, "mem": 512, "maxmem": 1024, "netin": 400, "netout": 200},
                {"time": "2026-11-20T10:05:00Z", "cpu": 1.0, "mem": 768, "maxmem": 1024, "netin": 800, "netout": 300}
              ]
            }
            """.trimIndent()
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)
        val graphs = api.getServerGraphs("42", MetricTimeframe.HOUR_1)

        // Series-level fraction scaling: 0.25 -> 25%, 1.0 -> 100%
        assertEquals(2, graphs.cpu.size)
        assertEquals(25f, graphs.cpu[0].value, 0.01f)
        assertEquals(100f, graphs.cpu[1].value, 0.01f)

        // Memory ratio: 512/1024 -> 50%, 768/1024 -> 75%
        assertEquals(50f, graphs.memory[0].value, 0.01f)
        assertEquals(75f, graphs.memory[1].value, 0.01f)

        // Low network traffic (< 1024 B/s) must use B/s, NOT MB/s
        assertEquals("B/s", graphs.netUnit)
        assertEquals(400f, graphs.netIn[0].value, 0.01f)
        assertEquals(800f, graphs.netIn[1].value, 0.01f)

        // Should stop after the first valid 200 response (no extra fallback requests)
        assertEquals(1, recordedRequests.size)
    }

    @Test
    fun getServerRejectsStatusOnlyResponseInsteadOfReturningWipedObject() = runBlocking {
        respond("/api/v1/servers/42", 200, """{"status": true}""")
        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)

        try {
            api.getServer("42")
            fail("Expected RdpApiException when server payload has no server object")
        } catch (e: RdpApiException) {
            assertTrue(e.message.isNotBlank())
        }
    }

    @Test
    fun apiParsesLaravelValidationErrorsAndRejectsInvalidApiKeyAndHtml() = runBlocking {
        respond(
            "/api/v1/servers/42/hostname",
            422,
            """{"message":"The given data was invalid.","errors":{"hostname":["Hostname format is invalid."]}}"""
        )
        respond(
            "/api/v1/billing/balance",
            200,
            """<html><body>Captive Portal</body></html>""",
            contentType = "text/html"
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)

        try {
            api.updateServerHostname("42", "bad host")
            fail("Expected 422 RdpApiException")
        } catch (e: RdpApiException) {
            assertEquals(422, e.statusCode)
            assertEquals("Hostname format is invalid.", e.message)
        }

        try {
            api.getBalance()
            fail("Expected RdpApiException on HTML response")
        } catch (e: RdpApiException) {
            assertTrue(e.message.contains("HTML", ignoreCase = true))
        }

        val badKeyApi = RdpApiClient(apiKeyProvider = { "bad\nkey" }, baseUrl = baseUrl)
        try {
            badKeyApi.getServers()
            fail("Expected 400 RdpApiException for control characters in API key")
        } catch (e: RdpApiException) {
            assertEquals(400, e.statusCode)
        }
    }

    @Test
    fun getFirewallDefaultsCanDisableToFalseAndSanitizesUnsafeDownloadUrls() = runBlocking {
        respond(
            "/api/v1/servers/42/firewall",
            200,
            """{"data":{"enabled":true,"rules":[{"pos":1,"type":"in","action":"ACCEPT","proto":"tcp","dport":"22"}]}}"""
        )
        respond(
            "/api/v1/servers/42/backups",
            200,
            """
            {
              "data": {
                "enabled": true,
                "slots": {"free": 1, "paid": 0, "total": 1, "max_paid": 5},
                "backups": [
                  {"id": "b1", "status": "completed", "download_url": "javascript:alert(1)"},
                  {"id": "b2", "status": "completed", "download_url": "https://cdn.rdp.sh/export.vmdk"}
                ]
              }
            }
            """.trimIndent()
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)
        val fw = api.getFirewall("42")
        assertFalse("canDisable should default to false when omitted", fw.canDisable)

        val backups = api.getBackups("42")
        assertEquals(2, backups.backups.size)
        assertNull("Non-HTTPS download_url must be rejected", backups.backups[0].downloadUrl)
        assertEquals("https://cdn.rdp.sh/export.vmdk", backups.backups[1].downloadUrl)
    }
}
