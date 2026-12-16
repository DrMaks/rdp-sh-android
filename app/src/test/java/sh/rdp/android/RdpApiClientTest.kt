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
    fun getUpgradeOptionsUsesOfficialUpgradesEndpointAndParsesNestedUpgradePriceAndGbRam() = runBlocking {
        respond(
            "/api/v1/servers/42/upgrades",
            200,
            """
            {
              "status": true,
              "available": true,
              "plans": [
                {
                  "id": 22,
                  "title": "Linux-40-6C-10M",
                  "cores": 6,
                  "memory": 10,
                  "storage": 40,
                  "price": 20,
                  "upgrade_price": {
                    "amount": 11.9,
                    "net": 10,
                    "vat_rate": 19,
                    "currency": "EUR"
                  }
                }
              ],
              "unavailable_reason": null,
              "current_plan": {
                "id": 1,
                "cores": 2,
                "price": 10,
                "title": "RDP-40-2C-6M",
                "memory": 6,
                "storage": 40
              }
            }
            """.trimIndent()
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)
        val opts = api.getUpgradeOptions("42")

        assertTrue(opts.canUpgrade)
        assertEquals("RDP-40-2C-6M", opts.currentPlanName)
        assertEquals(1, opts.plans.size)
        assertEquals("Linux-40-6C-10M", opts.plans[0].name)
        assertEquals(6, opts.plans[0].vcpu)
        assertEquals(10240, opts.plans[0].ramMb)
        assertEquals(40, opts.plans[0].diskGb)
        assertEquals("20.00", opts.plans[0].monthlyPriceEur)
        assertEquals("11.90", opts.plans[0].upgradeCostEur)
        assertEquals(listOf("GET /api/v1/servers/42/upgrades"), recordedRequests.toList())
    }

    @Test
    fun getServerGraphsUsesOfficialPathTimeframeAndScalesSeries() = runBlocking {
        respond(
            "/api/v1/servers/42/graphs/hour",
            200,
            """
            {
              "status": true,
              "metrics": ["cpu", "mem", "netin", "netout"],
              "timeframe": "hour",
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

        // Official path endpoint hit on first try with no extra requests
        assertEquals(listOf("GET /api/v1/servers/42/graphs/hour"), recordedRequests.toList())
    }

    @Test
    fun getServerGraphsParsesColumnarArraysNamedSeriesAndTimestampMaps() = runBlocking {
        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)

        // Format A: columnar array of arrays keyed by `metrics` header
        respond(
            "/api/v1/servers/10/graphs/hour",
            200,
            """
            {
              "status": true,
              "metrics": ["cpu", "mem", "netin", "netout"],
              "timeframe": "hour",
              "data": [
                [1734340000, 0.2, 40, 2048, 1024],
                [1734340060, 0.5, 45, 4096, 2048]
              ]
            }
            """.trimIndent()
        )
        val col = api.getServerGraphs("10", MetricTimeframe.HOUR_1)
        assertEquals(20f, col.cpu[0].value, 0.01f)
        assertEquals(45f, col.memory[1].value, 0.01f)
        assertEquals("KB/s", col.netUnit)
        assertEquals(2f, col.netIn[0].value, 0.01f)

        // Format B: array of named series objects
        respond(
            "/api/v1/servers/11/graphs/day",
            200,
            """
            {
              "status": true,
              "data": [
                {"metric": "cpu", "points": [[1734340000, 14.5], [1734343600, 22.0]]},
                {"metric": "mem", "points": [[1734340000, 61.0], [1734343600, 63.0]]}
              ]
            }
            """.trimIndent()
        )
        val named = api.getServerGraphs("11", MetricTimeframe.HOURS_24)
        assertEquals(14.5f, named.cpu[0].value, 0.01f)
        assertEquals(63f, named.memory[1].value, 0.01f)

        // Format C: object keyed by metric -> timestamp map
        respond(
            "/api/v1/servers/12/graphs/week",
            200,
            """
            {
              "status": true,
              "data": {
                "cpu": {"1734340000": 0.15, "1734343600": 0.35},
                "mem": {"1734340000": 50, "1734343600": 55}
              }
            }
            """.trimIndent()
        )
        val mapped = api.getServerGraphs("12", MetricTimeframe.DAYS_7)
        assertEquals(15f, mapped.cpu[0].value, 0.01f)
        assertEquals(55f, mapped.memory[1].value, 0.01f)

        // Format D: empty array reports diagnostic hint
        respond(
            "/api/v1/servers/13/graphs/month",
            200,
            """{"status": true, "metrics": ["cpu"], "timeframe": "month", "data": []}"""
        )
        val empty = api.getServerGraphs("13", MetricTimeframe.DAYS_30)
        assertFalse(empty.hasAnyData)
        assertTrue(empty.diagnosticHint?.contains("No metrics returned", ignoreCase = true) == true)
    }

    @Test
    fun getServerGraphsParsesRealRdpShTupleFormatAndIdleCpu() = runBlocking {
        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)

        // Exact production RDP.sh payload: data is [[epochMillis, rrdMetricsObject], ...]
        respond(
            "/api/v1/servers/55/graphs/day",
            200,
            """
            {
              "status": true,
              "metrics": ["cpu", "mem", "netin", "netout"],
              "timeframe": "day",
              "data": [
                [
                  1797328380000,
                  {
                    "mem": 675225600,
                    "maxcpu": 1,
                    "maxmem": 1073741824,
                    "time": 1797328380,
                    "netout": 113263.045,
                    "netin": 138483.318333333,
                    "cpu": 6.677978288531341
                  }
                ],
                [
                  1797334800000,
                  {
                    "mem": 710534553.6,
                    "maxcpu": 1,
                    "maxmem": 1073741824,
                    "time": 1797334800,
                    "netout": 6271024.90333333,
                    "netin": 2596411.415,
                    "cpu": 15.8890775914838
                  }
                ]
              ]
            }
            """.trimIndent()
        )
        val day = api.getServerGraphs("55", MetricTimeframe.HOURS_24)
        assertEquals(2, day.cpu.size)
        assertEquals(1797328380L, day.cpu[0].timestamp)
        assertEquals(6.678f, day.cpu[0].value, 0.01f)
        assertEquals(15.889f, day.cpu[1].value, 0.01f)

        assertEquals(2, day.memory.size)
        assertEquals(62.885f, day.memory[0].value, 0.05f)
        assertEquals(66.174f, day.memory[1].value, 0.05f)

        assertEquals("MB/s", day.netUnit)
        assertEquals(2, day.netIn.size)
        assertEquals(2, day.netOut.size)
        assertEquals(2.476f, day.netIn[1].value, 0.02f)
        assertEquals(5.980f, day.netOut[1].value, 0.02f)

        // Idle server (< 1% CPU) in tuple format must NOT be inflated by 100x
        respond(
            "/api/v1/servers/56/graphs/hour",
            200,
            """
            {
              "status": true,
              "metrics": ["cpu", "mem", "netin", "netout"],
              "timeframe": "hour",
              "data": [
                [1797328380000, {"cpu": 0.45, "mem": 268435456, "maxmem": 1073741824, "netin": 20480, "netout": 10240}],
                [1797328440000, {"cpu": 0.62, "mem": 268435456, "maxmem": 1073741824, "netin": 30720, "netout": 15360}]
              ]
            }
            """.trimIndent()
        )
        val idle = api.getServerGraphs("56", MetricTimeframe.HOUR_1)
        assertEquals(0.45f, idle.cpu[0].value, 0.01f)
        assertEquals(0.62f, idle.cpu[1].value, 0.01f)
        assertEquals(25.0f, idle.memory[0].value, 0.01f)
        assertEquals("KB/s", idle.netUnit)
        assertEquals(20.0f, idle.netIn[0].value, 0.01f)
        assertEquals(10.0f, idle.netOut[0].value, 0.01f)
    }

    @Test
    fun getDistrosPlansRegionIpChangesAndIpv6ParseOfficialSchemas() = runBlocking {
        respond("/api/v1/distros", 200, """[{"id":12,"description":"Ubuntu 24.04 LTS"},{"id":99,"description":"Windows Server 2025"}]""")
        respond("/api/v1/plans", 200, """[{"id":1,"cores":2,"price":10,"title":"RDP-40-2C-6M","memory":6,"storage":40}]""")
        respond(
            "/api/v1/servers/42/region-changes",
            200,
            """
            {
              "status": true,
              "available": true,
              "price": {"amount": 2.5, "net": 2.1, "vat_rate": 19, "currency": "EUR", "free": false},
              "current_region": {"id": 1, "region": "nl-ams", "location": "Amsterdam, Netherlands"},
              "regions": [
                {"id": 1, "region": "nl-ams", "location": "Amsterdam, Netherlands", "in_stock": true, "ipv6": true},
                {"id": 2, "region": "de-fra", "location": "Frankfurt, Germany", "in_stock": true, "ipv6": true}
              ]
            }
            """.trimIndent()
        )
        respond(
            "/api/v1/servers/42/ip-changes",
            200,
            """
            {
              "status": true,
              "available": true,
              "price": {"amount": 2.5, "currency": "EUR"},
              "current_ip": "185.242.76.14",
              "subnets": [{"subnet": "185.242.77.0/24", "free": 14, "current": false}]
            }
            """.trimIndent()
        )
        respond(
            "/api/v1/servers/42/ipv6",
            200,
            """{"status": true, "enabled": true, "ipv6": {"address": "2a0b:4140:2::42", "prefix": 64}}"""
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)

        val distros = api.getDistros()
        assertEquals(2, distros.size)
        assertEquals("Ubuntu 24.04 LTS", distros[0].name)
        assertTrue(distros[1].isWindows)

        val plans = api.getPlans()
        assertEquals(1, plans.size)
        assertEquals("RDP-40-2C-6M", plans[0].name)
        assertEquals(6144, plans[0].ramMb)
        assertEquals("10.00", plans[0].monthlyPriceEur)

        val regions = api.getRegionChangeOptions("42")
        assertEquals("2.50", regions.priceEur)
        assertEquals(2, regions.regions.size)
        assertTrue(regions.regions[0].isCurrent)
        assertEquals("Frankfurt, Germany", regions.regions[1].name)

        val ips = api.getIpChangeOptions("42")
        assertEquals("2.50", ips.priceEur)
        assertEquals(14, ips.subnets[0].availableIps)

        assertEquals("2a0b:4140:2::42", api.getIpv6("42"))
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

    @Test
    fun getTicketParsesOfficialCommentsCommentStaffAndUserSchema() = runBlocking {
        respond(
            "/api/v1/tickets/77",
            200,
            """
            {
              "id": 77,
              "title": "Native Android App for RDP.sh",
              "message": "Built an open-source Android client.",
              "status": "open",
              "priority": "normal",
              "server_id": 123,
              "created_at": "2026-12-16T10:00:00.000000Z",
              "updated_at": "2026-12-16T11:30:00.000000Z",
              "comments": [
                {
                  "id": 10,
                  "comment": "Thanks for sharing! Our team will review it.",
                  "user": { "id": 1, "name": "RDP.sh Support" },
                  "staff": true,
                  "created_at": "2026-12-16T11:00:00.000000Z"
                },
                {
                  "id": 11,
                  "comment": "Awesome, let me know if you need anything!",
                  "user": { "id": 55, "name": "Maks" },
                  "staff": false,
                  "created_at": "2026-12-16T11:30:00.000000Z"
                }
              ]
            }
            """.trimIndent()
        )

        val api = RdpApiClient(apiKeyProvider = { "test-api-key-123456" }, baseUrl = baseUrl)
        val ticket = api.getTicket("77")

        assertEquals("77", ticket.id)
        assertEquals(3, ticket.messages.size)

        // Opening message
        assertTrue(ticket.messages[0].isOpening)
        assertFalse(ticket.messages[0].isSupport)
        assertEquals("Built an open-source Android client.", ticket.messages[0].body)

        // Staff reply from `comments[].comment`, `comments[].staff`, `comments[].user.name`
        assertFalse(ticket.messages[1].isOpening)
        assertTrue(ticket.messages[1].isSupport)
        assertEquals("RDP.sh Support", ticket.messages[1].author)
        assertEquals("Thanks for sharing! Our team will review it.", ticket.messages[1].body)

        // Follow-up user reply
        assertFalse(ticket.messages[2].isOpening)
        assertFalse(ticket.messages[2].isSupport)
        assertEquals("Maks", ticket.messages[2].author)
        assertEquals("Awesome, let me know if you need anything!", ticket.messages[2].body)
    }
}
