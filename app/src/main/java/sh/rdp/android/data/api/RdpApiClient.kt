package sh.rdp.android.data.api

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import sh.rdp.android.BuildConfig
import sh.rdp.android.data.model.BackupOverview
import sh.rdp.android.data.model.DistroOption
import sh.rdp.android.data.model.DnsRecord
import sh.rdp.android.data.model.Domain
import sh.rdp.android.data.model.FirewallRule
import sh.rdp.android.data.model.FirewallState
import sh.rdp.android.data.model.InstallationInfo
import sh.rdp.android.data.model.Invoice
import sh.rdp.android.data.model.IpChangeOptions
import sh.rdp.android.data.model.MetricPoint
import sh.rdp.android.data.model.MetricTimeframe
import sh.rdp.android.data.model.MoneyFormatting
import sh.rdp.android.data.model.RegionChangeOptions
import sh.rdp.android.data.model.RegionOption
import sh.rdp.android.data.model.Server
import sh.rdp.android.data.model.ServerBackup
import sh.rdp.android.data.model.ServerGraphs
import sh.rdp.android.data.model.SubnetOption
import sh.rdp.android.data.model.Ticket
import sh.rdp.android.data.model.TicketMessage
import sh.rdp.android.data.model.UpgradeOptions
import sh.rdp.android.data.model.UpgradePlanOption
import java.io.IOException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class RdpApiException(
    val statusCode: Int,
    override val message: String
) : IOException(message)

class RdpApiClient(
    private val apiKeyProvider: () -> String?,
    private val baseUrl: String = BASE_URL
) {
    private val json = Json {
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun sanitizeApiKey(rawKey: String): String {
        val trimmed = rawKey.trim()
        val withoutBearer = if (trimmed.startsWith("Bearer ", ignoreCase = true)) {
            trimmed.substring(7).trim()
        } else {
            trimmed
        }
        if (withoutBearer.isEmpty()) {
            throw RdpApiException(401, "API key is missing. Configure your key in Settings.")
        }
        if (withoutBearer.any { it.code !in 0x21..0x7E }) {
            throw RdpApiException(400, "API key contains invalid characters or whitespace. Check your key in Settings.")
        }
        return withoutBearer
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
        cont.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) {
                if (cont.isActive) {
                    cont.resume(response) { _, res, _ -> res.close() }
                } else {
                    response.close()
                }
            }

            override fun onFailure(call: Call, e: IOException) {
                if (cont.isCancelled) return
                cont.resumeWithException(e)
            }
        })
    }

    private fun readBoundedBody(response: Response): String {
        val body = response.body ?: return ""
        val contentLength = body.contentLength()
        if (contentLength > MAX_RESPONSE_BYTES) {
            throw RdpApiException(413, "Server response exceeded maximum allowed size.")
        }
        val source = body.source()
        if (source.request(MAX_RESPONSE_BYTES + 1)) {
            throw RdpApiException(413, "Server response exceeded maximum allowed size.")
        }
        return body.string()
    }

    private fun extractErrorMessage(raw: String): String? {
        if (raw.isBlank()) return null
        val obj = runCatching { json.parseToJsonElement(raw).asObjOrNull() }.getOrNull() ?: return null

        // Check Laravel-style validation errors map: {"message": "...", "errors": {"field": ["..."]}}
        val errorsObj = obj["errors"]?.asObjOrNull()
        val firstValidationError = errorsObj?.values?.firstNotNullOfOrNull { el ->
            when (el) {
                is JsonArray -> el.firstNotNullOfOrNull { item ->
                    (item as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                }
                is JsonPrimitive -> el.content.takeIf { it.isNotBlank() }
                else -> null
            }
        }
        if (!firstValidationError.isNullOrBlank()) return firstValidationError

        val nestedErrorMsg = obj["error"]?.asObjOrNull()?.let { errObj ->
            errObj.str("message") ?: errObj.str("detail")
        }
        return obj.str("message") ?: nestedErrorMsg ?: obj.str("error") ?: obj.str("detail")
    }

    private suspend fun execute(
        method: String,
        pathSegments: List<String>,
        queryParams: Map<String, String> = emptyMap(),
        body: JsonElement? = null,
        overrideKey: String? = null
    ): JsonElement {
        val rawKey = overrideKey ?: apiKeyProvider()
            ?: throw RdpApiException(401, "API key is missing. Configure your key in Settings.")
        val key = sanitizeApiKey(rawKey)

        val urlBuilder = baseUrl.toHttpUrl().newBuilder()
        pathSegments.forEach { seg -> urlBuilder.addPathSegment(seg) }
        queryParams.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }

        val builder = Request.Builder()
            .url(urlBuilder.build())
            .header("Authorization", key)
            .header("Accept", "application/json")
            .header("User-Agent", "RDP.sh-Android/${BuildConfig.VERSION_NAME}")

        val requestBody = body?.toString()?.toRequestBody(jsonMediaType)
        when (method.uppercase(Locale.US)) {
            "GET" -> builder.get()
            "POST" -> builder.post(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "PUT" -> builder.put(requestBody ?: "{}".toRequestBody(jsonMediaType))
            "DELETE" -> if (requestBody != null) builder.delete(requestBody) else builder.delete()
            else -> builder.method(method.uppercase(Locale.US), requestBody)
        }

        val response = client.newCall(builder.build()).await()
        return withContext(Dispatchers.IO) {
            response.use { res ->
                val raw = readBoundedBody(res)
                if (!res.isSuccessful) {
                    val parsedMsg = extractErrorMessage(raw)
                    val errMsg = parsedMsg?.takeIf { it.isNotBlank() } ?: when (res.code) {
                        401 -> "Invalid or revoked API key (401)."
                        403 -> "Access denied. Check your API key IP whitelist or permissions (403)."
                        404 -> "Resource not found (404)."
                        405 -> "Action not supported by API endpoint (405)."
                        422 -> "Validation error (422)."
                        429 -> "Rate limit exceeded. Please wait a moment (429)."
                        else -> "HTTP ${res.code}: ${res.message.ifBlank { "Request failed" }}"
                    }
                    throw RdpApiException(res.code, errMsg)
                }
                if (raw.isBlank()) {
                    JsonObject(emptyMap())
                } else {
                    try {
                        json.parseToJsonElement(raw)
                    } catch (_: SerializationException) {
                        val trimmed = raw.trimStart()
                        val detail = if (trimmed.startsWith("<")) {
                            "Unexpected HTML response from server. Check your connection or captive portal."
                        } else {
                            "Malformed JSON response from server."
                        }
                        throw RdpApiException(res.code, detail)
                    }
                }
            }
        }
    }

    private suspend inline fun <T> withNotFoundFallback(
        primary: () -> T,
        fallback: () -> T
    ): T {
        return try {
            primary()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: RdpApiException) {
            if (e.statusCode == 404 || e.statusCode == 405) fallback() else throw e
        }
    }

    private fun checkStatusFlag(root: JsonElement, fallbackMessage: String) {
        val obj = root.asObjOrNull() ?: return
        val statusFlag = obj.bool("status") ?: obj.bool("success")
        if (statusFlag == false) {
            val msg = obj.str("message") ?: obj.str("error") ?: fallbackMessage
            throw RdpApiException(400, msg)
        }
    }

    private fun sanitizeHttpsUrl(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val parsed = trimmed.toHttpUrlOrNull() ?: return null
        return if (parsed.isHttps && parsed.host.isNotBlank()) parsed.toString() else null
    }

    private fun parseMoneyField(
        obj: JsonObject,
        centsKeys: List<String>,
        eurKeys: List<String>
    ): String? {
        for (key in centsKeys) {
            val raw = obj.str(key)
            if (raw != null) return MoneyFormatting.fromCents(raw)
        }
        for (key in eurKeys) {
            val raw = obj.str(key)
            if (raw != null) return MoneyFormatting.fromEur(raw)
        }
        return null
    }

    suspend fun verifyApiKey(key: String): Boolean {
        execute("GET", listOf("servers"), overrideKey = key)
        return true
    }

    // ---- SERVERS ----

    suspend fun getServers(): List<Server> {
        val root = execute("GET", listOf("servers"))
        val arr = root.extractArray("servers", "data")
        return arr.mapNotNull { it.asObjOrNull()?.toServer() }
    }

    suspend fun getServer(serverId: String): Server {
        val root = execute("GET", listOf("servers", serverId))
        val obj = root.extractObject("server", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("id", "uuid", "hostname", "ip_address", "ip") }
            ?: throw RdpApiException(500, "Unexpected server payload")
        return obj.toServer() ?: throw RdpApiException(500, "Unexpected server payload")
    }

    suspend fun powerServer(serverId: String, state: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "power", state))
        checkStatusFlag(root, "Server power action failed.")
        return true
    }

    /**
     * Fetches server graphs from the official path `GET /servers/{server}/graphs/{timeframe}`
     * (`hour`, `day`, `week`, `month`), falling back to legacy query formats only on 404/405.
     */
    suspend fun getServerGraphs(serverId: String, timeframe: MetricTimeframe): ServerGraphs {
        val pathAttempts: List<Pair<List<String>, Map<String, String>>> = listOf(
            listOf("servers", serverId, "graphs", timeframe.apiValue) to emptyMap(),
            listOf("servers", serverId, "graphs") to mapOf("timeframe" to timeframe.apiValue),
            listOf("servers", serverId, "graphs") to mapOf("timeframe" to timeframe.altApiValue),
            listOf("servers", serverId, "graphs") to emptyMap()
        )
        var lastError: RdpApiException? = null
        for ((segments, params) in pathAttempts) {
            try {
                val root = execute("GET", segments, queryParams = params)
                return parseServerGraphs(root, timeframe)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: RdpApiException) {
                if (e.statusCode in setOf(400, 404, 405, 422)) {
                    lastError = e
                } else {
                    throw e
                }
            }
        }
        throw (lastError ?: RdpApiException(404, "No graph data available"))
    }

    suspend fun renewServer(serverId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "renew"))
        checkStatusFlag(root, "Server renewal failed.")
        return true
    }

    suspend fun resetServerPassword(serverId: String): String? {
        val root = execute("POST", listOf("servers", serverId, "reset-password"))
        checkStatusFlag(root, "Password reset failed.")
        val obj = root.extractObject("data", fallbackToRoot = true)
        return obj?.str("password") ?: obj?.str("new_password")
    }

    suspend fun updateServerHostname(serverId: String, hostname: String): Boolean {
        val payload = buildJsonObject { put("hostname", hostname.trim()) }
        val root = execute("PUT", listOf("servers", serverId, "hostname"), body = payload)
        checkStatusFlag(root, "Failed to update hostname.")
        return true
    }

    suspend fun updateServerRdns(serverId: String, rdns: String): Boolean {
        val payload = buildJsonObject { put("rdns", rdns.trim()) }
        val root = execute("PUT", listOf("servers", serverId, "rdns"), body = payload)
        checkStatusFlag(root, "Failed to update rDNS.")
        return true
    }

    // ---- PLANS, DISTROS & REINSTALL ----

    suspend fun getPlans(): List<UpgradePlanOption> {
        val root = execute("GET", listOf("plans"))
        val arr = root.extractArray("plans", "data")
        return arr.mapNotNull { el ->
            val p = el.asObjOrNull() ?: return@mapNotNull null
            val id = p.intVal("id") ?: p.intVal("plan_id") ?: return@mapNotNull null
            val name = p.str("title") ?: p.str("name") ?: p.str("slug") ?: "Plan #$id"
            val monthlyEur = parseMoneyField(
                p,
                centsKeys = listOf("monthly_price_cents", "price_cents"),
                eurKeys = listOf("price", "monthly_price", "price_monthly")
            )
            val ramMb = p.intVal("ram_mb")
                ?: p.intVal("memory")?.let { if (it in 1..256) it * 1024 else it }
                ?: p.intVal("ram")?.let { if (it in 1..256) it * 1024 else it }
            UpgradePlanOption(
                id = id,
                name = name,
                vcpu = p.intVal("cores") ?: p.intVal("vcpu") ?: p.intVal("cpu"),
                ramMb = ramMb,
                diskGb = p.intVal("storage") ?: p.intVal("disk_gb") ?: p.intVal("disk"),
                monthlyPriceEur = monthlyEur
            )
        }
    }

    suspend fun getDistros(): List<DistroOption> {
        val root = execute("GET", listOf("distros"))
        val arr = root.extractArray("distros", "data", "operating_systems")
        return arr.mapNotNull { el ->
            val obj = el.asObjOrNull() ?: return@mapNotNull null
            val id = obj.intVal("id") ?: return@mapNotNull null
            val name = obj.str("description") ?: obj.str("name") ?: obj.str("label") ?: obj.str("title") ?: "OS #$id"
            val family = obj.str("family") ?: obj.str("type") ?: obj.str("os_type").orEmpty()
            val isWin = family.contains("win", ignoreCase = true) || name.contains("windows", ignoreCase = true)
            DistroOption(id = id, name = name, family = family, isWindows = isWin)
        }
    }

    suspend fun reinstallServer(serverId: String, distroId: Int): Boolean {
        val payload = buildJsonObject { put("distro_id", distroId) }
        val root = execute("POST", listOf("servers", serverId, "reinstall"), body = payload)
        checkStatusFlag(root, "Server reinstall failed.")
        return true
    }

    // ---- UPGRADE ----

    suspend fun getUpgradeOptions(serverId: String): UpgradeOptions {
        val root = withNotFoundFallback(
            primary = { execute("GET", listOf("servers", serverId, "upgrades")) },
            fallback = {
                withNotFoundFallback(
                    primary = { execute("GET", listOf("servers", serverId, "upgrade-options")) },
                    fallback = { execute("GET", listOf("servers", serverId, "upgrade")) }
                )
            }
        )
        val obj = root.extractObject("data", fallbackToRoot = true) ?: JsonObject(emptyMap())
        val canUpgrade = obj.bool("available") ?: obj.bool("can_upgrade") ?: obj.bool("eligible") ?: true
        val reason = obj.str("unavailable_reason") ?: obj.str("reason")
        val currentPlanObj = obj["current_plan"]?.asObjOrNull()
        val currentPlan = currentPlanObj?.str("title") ?: currentPlanObj?.str("name") ?: obj.str("current_plan_name")

        val arr = obj.extractArray("plans", "upgrades", "options", "available_plans", "data")
        val plans = arr.mapNotNull { el ->
            val p = el.asObjOrNull() ?: return@mapNotNull null
            val id = p.intVal("id") ?: p.intVal("plan_id") ?: return@mapNotNull null
            val name = p.str("title") ?: p.str("name") ?: p.str("slug") ?: "Plan #$id"
            val monthlyEur = parseMoneyField(
                p,
                centsKeys = listOf("monthly_price_cents", "price_cents"),
                eurKeys = listOf("price", "monthly_price", "price_monthly")
            )
            val nestedUpgradePrice = p["upgrade_price"]?.asObjOrNull()?.let { up ->
                parseMoneyField(
                    up,
                    centsKeys = listOf("amount_cents"),
                    eurKeys = listOf("amount", "net")
                )
            }
            val upgradeCostEur = nestedUpgradePrice ?: parseMoneyField(
                p,
                centsKeys = listOf("upgrade_cost_cents", "cost_cents", "prorated_price_cents"),
                eurKeys = listOf("upgrade_cost", "cost", "prorated_price", "amount_due")
            )
            val ramMb = p.intVal("ram_mb")
                ?: p.intVal("memory")?.let { if (it in 1..256) it * 1024 else it }
                ?: p.intVal("ram")?.let { if (it in 1..256) it * 1024 else it }
            UpgradePlanOption(
                id = id,
                name = name,
                vcpu = p.intVal("cores") ?: p.intVal("vcpu") ?: p.intVal("cpu"),
                ramMb = ramMb,
                diskGb = p.intVal("storage") ?: p.intVal("disk_gb") ?: p.intVal("disk"),
                monthlyPriceEur = monthlyEur,
                upgradeCostEur = upgradeCostEur,
                isCurrent = p.bool("is_current") ?: false
            )
        }
        return UpgradeOptions(
            canUpgrade = canUpgrade,
            unavailableReason = reason,
            currentPlanName = currentPlan,
            plans = plans
        )
    }

    suspend fun upgradeServer(serverId: String, planId: Int): Boolean {
        val payload = buildJsonObject { put("plan_id", planId) }
        val root = withNotFoundFallback(
            primary = { execute("POST", listOf("servers", serverId, "upgrades"), body = payload) },
            fallback = { execute("POST", listOf("servers", serverId, "upgrade"), body = payload) }
        )
        checkStatusFlag(root, "Server upgrade failed.")
        return true
    }

    // ---- REGION CHANGE (MOVE SERVER) ----

    suspend fun getRegionChangeOptions(serverId: String): RegionChangeOptions {
        val root = withNotFoundFallback(
            primary = { execute("GET", listOf("servers", serverId, "region-changes")) },
            fallback = { execute("GET", listOf("servers", serverId, "region-change-options")) }
        )
        val obj = root.extractObject("data", fallbackToRoot = true) ?: JsonObject(emptyMap())
        val canChange = obj.bool("available") ?: obj.bool("can_change") ?: obj.bool("eligible") ?: true
        val reason = obj.str("unavailable_reason") ?: obj.str("reason")
        val nestedPriceEur = obj["price"]?.asObjOrNull()?.let { pObj ->
            if (pObj.bool("free") == true) "0.00"
            else parseMoneyField(pObj, centsKeys = listOf("amount_cents"), eurKeys = listOf("amount", "net"))
        }
        val basePriceEur = nestedPriceEur ?: parseMoneyField(
            obj,
            centsKeys = listOf("price_cents", "fee_cents"),
            eurKeys = listOf("price", "fee")
        )
        val currentRegionId = obj["current_region"]?.asObjOrNull()?.intVal("id")
        val activeObj = obj["latest_region_change"]?.asObjOrNull()
            ?: obj["active"]?.asObjOrNull()
            ?: obj["region_change"]?.asObjOrNull()

        val arr = obj.extractArray("regions", "locations", "options", "available_regions", "data")
        val regions = arr.mapNotNull { el ->
            val r = el.asObjOrNull() ?: return@mapNotNull null
            val id = r.intVal("id") ?: r.intVal("region_id") ?: return@mapNotNull null
            val name = r.str("location") ?: r.str("name") ?: r.str("city") ?: r.str("region") ?: r.str("code") ?: "Region #$id"
            val code = r.str("region") ?: r.str("code") ?: r.str("slug") ?: r.str("country_code").orEmpty()
            val country = r.str("country").orEmpty()
            val regionPriceEur = parseMoneyField(
                r,
                centsKeys = listOf("price_cents", "fee_cents"),
                eurKeys = listOf("price", "fee")
            ) ?: basePriceEur
            RegionOption(
                id = id,
                name = name,
                code = code,
                country = country,
                inStock = r.bool("in_stock") ?: r.bool("available") ?: true,
                ipv6Supported = r.bool("ipv6") ?: r.bool("ipv6_supported") ?: true,
                priceEur = regionPriceEur,
                isCurrent = r.bool("is_current") ?: r.bool("current") ?: (currentRegionId != null && id == currentRegionId)
            )
        }
        return RegionChangeOptions(
            canChange = canChange,
            unavailableReason = reason,
            priceEur = basePriceEur,
            regions = regions,
            activeStatus = activeObj?.str("status"),
            activeProgress = activeObj?.intVal("progress")
        )
    }

    suspend fun requestRegionChange(
        serverId: String,
        regionId: Int,
        method: String,
        distroId: Int? = null,
        sshKeyId: Int? = null
    ): Boolean {
        val payload = buildJsonObject {
            put("region_id", regionId)
            put("mode", method)
            distroId?.let { put("distro_id", it) }
            sshKeyId?.let { put("ssh_key_id", it) }
        }
        val root = execute("POST", listOf("servers", serverId, "region-changes"), body = payload)
        checkStatusFlag(root, "Region migration request failed.")
        return true
    }

    // ---- IP CHANGE & IPv6 ----

    suspend fun getIpChangeOptions(serverId: String): IpChangeOptions {
        val root = withNotFoundFallback(
            primary = { execute("GET", listOf("servers", serverId, "ip-changes")) },
            fallback = { execute("GET", listOf("servers", serverId, "ip-change-options")) }
        )
        val obj = root.extractObject("data", fallbackToRoot = true) ?: JsonObject(emptyMap())
        val canChange = obj.bool("available") ?: obj.bool("can_change") ?: obj.bool("eligible") ?: true
        val reason = obj.str("unavailable_reason") ?: obj.str("reason")
        val nestedPriceEur = obj["price"]?.asObjOrNull()?.let { pObj ->
            parseMoneyField(pObj, centsKeys = listOf("amount_cents"), eurKeys = listOf("amount", "net"))
        }
        val priceEur = nestedPriceEur ?: parseMoneyField(
            obj,
            centsKeys = listOf("price_cents", "fee_cents"),
            eurKeys = listOf("price", "fee")
        )
        val currentIp = obj.str("current_ip") ?: obj.str("ip_address").orEmpty()
        val activeObj = obj["latest_ip_change"]?.asObjOrNull()
            ?: obj["active"]?.asObjOrNull()
            ?: obj["ip_change"]?.asObjOrNull()

        val arr = obj.extractArray("subnets", "available_subnets", "options", "data")
        val subnets = arr.mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> SubnetOption(subnet = el.content)
                is JsonObject -> {
                    val cidr = el.str("subnet") ?: el.str("cidr") ?: el.str("network") ?: return@mapNotNull null
                    SubnetOption(
                        subnet = cidr,
                        availableIps = el.intVal("free") ?: el.intVal("available") ?: el.intVal("free_ips") ?: el.intVal("available_ips"),
                        isCurrent = el.bool("current") ?: el.bool("is_current") ?: false
                    )
                }
                else -> null
            }
        }
        return IpChangeOptions(
            canChange = canChange,
            unavailableReason = reason,
            currentIp = currentIp,
            priceEur = priceEur,
            subnets = subnets,
            activeStatus = activeObj?.str("status")
        )
    }

    suspend fun requestIpChange(serverId: String, subnet: String?): Boolean {
        val payload = buildJsonObject {
            subnet?.takeIf { it.isNotBlank() }?.let { put("subnet", it.trim()) }
        }
        val root = execute("POST", listOf("servers", serverId, "ip-changes"), body = payload)
        checkStatusFlag(root, "IP change request failed.")
        return true
    }

    suspend fun getIpv6(serverId: String): String? {
        val root = execute("GET", listOf("servers", serverId, "ipv6"))
        val obj = root.extractObject("data", fallbackToRoot = true) ?: return null
        val ipv6Obj = obj["ipv6"]?.asObjOrNull()
        return ipv6Obj?.str("address") ?: obj.str("ipv6") ?: obj.str("address") ?: obj.str("ipv6_address")
    }

    suspend fun enableIpv6(serverId: String): String? {
        val root = execute("POST", listOf("servers", serverId, "ipv6"))
        checkStatusFlag(root, "Failed to enable IPv6.")
        val obj = root.extractObject("data", fallbackToRoot = true)
        val ipv6Obj = obj?.get("ipv6")?.asObjOrNull()
        return ipv6Obj?.str("address") ?: obj?.str("ipv6") ?: obj?.str("address") ?: obj?.str("ipv6_address")
    }

    // ---- FIREWALL ----

    suspend fun getFirewall(serverId: String): FirewallState {
        val root = execute("GET", listOf("servers", serverId, "firewall"))
        val obj = root.extractObject("firewall", "data", fallbackToRoot = true) ?: JsonObject(emptyMap())
        val optionsObj = obj["options"]?.asObjOrNull()
        val enabled = obj.bool("enabled") ?: obj.bool("enable")
            ?: optionsObj?.bool("enable") ?: optionsObj?.bool("enabled") ?: true
        val canDisable = obj.bool("can_disable") ?: obj.bool("whitelisted") ?: false
        val syncError = obj.str("sync_error")

        val rulesArr = obj.extractArray("rules", "items", "data")
        val rules = rulesArr.mapIndexedNotNull { idx, el ->
            val r = el.asObjOrNull() ?: return@mapIndexedNotNull null
            FirewallRule(
                pos = r.intVal("pos") ?: r.intVal("id") ?: idx,
                type = (r.str("type") ?: r.str("direction") ?: "in").lowercase(Locale.US),
                action = (r.str("action") ?: "ACCEPT").uppercase(Locale.US),
                proto = (r.str("proto") ?: r.str("protocol") ?: "tcp").lowercase(Locale.US),
                dport = r.str("dport") ?: r.str("port").orEmpty(),
                sport = r.str("sport").orEmpty(),
                source = r.str("source").orEmpty(),
                dest = r.str("dest").orEmpty(),
                comment = r.str("comment").orEmpty(),
                enabled = r.bool("enable") ?: r.bool("enabled") ?: true,
                syncError = r.str("sync_error")
            )
        }
        return FirewallState(
            enabled = enabled,
            canDisable = canDisable,
            syncError = syncError,
            rules = rules
        )
    }

    suspend fun toggleFirewall(serverId: String, enable: Boolean): Boolean {
        val payload = buildJsonObject { put("enable", enable) }
        val root = execute("POST", listOf("servers", serverId, "firewall", "toggle"), body = payload)
        checkStatusFlag(root, "Failed to toggle firewall.")
        return true
    }

    suspend fun resetFirewall(serverId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "firewall", "reset"))
        checkStatusFlag(root, "Failed to reset firewall.")
        return true
    }

    suspend fun createFirewallRule(serverId: String, rule: FirewallRule): Boolean {
        val payload = buildJsonObject {
            put("type", rule.type.lowercase(Locale.US))
            put("action", rule.action.uppercase(Locale.US))
            if (rule.proto.isNotBlank()) put("proto", rule.proto.lowercase(Locale.US))
            if (rule.dport.isNotBlank()) put("dport", rule.dport.trim())
            if (rule.sport.isNotBlank()) put("sport", rule.sport.trim())
            if (rule.source.isNotBlank()) put("source", rule.source.trim())
            if (rule.dest.isNotBlank()) put("dest", rule.dest.trim())
            if (rule.comment.isNotBlank()) put("comment", rule.comment.trim())
            put("enable", rule.enabled)
        }
        val root = withNotFoundFallback(
            primary = { execute("POST", listOf("servers", serverId, "firewall"), body = payload) },
            fallback = { execute("POST", listOf("servers", serverId, "firewall", "rules"), body = payload) }
        )
        checkStatusFlag(root, "Failed to create firewall rule.")
        return true
    }

    suspend fun deleteFirewallRule(serverId: String, pos: Int): Boolean {
        val root = withNotFoundFallback(
            primary = { execute("DELETE", listOf("servers", serverId, "firewall", pos.toString())) },
            fallback = { execute("DELETE", listOf("servers", serverId, "firewall", "rules", pos.toString())) }
        )
        checkStatusFlag(root, "Failed to delete firewall rule.")
        return true
    }

    // ---- BACKUPS ----

    suspend fun getBackups(serverId: String): BackupOverview {
        val root = execute("GET", listOf("servers", serverId, "backups"))
        val obj = root.extractObject("data", fallbackToRoot = true) ?: JsonObject(emptyMap())
        val slotsObj = obj["slots"]?.asObjOrNull()
        val schedObj = obj["schedule"]?.asObjOrNull()

        val enabled = obj.bool("enabled") ?: obj.bool("backups_enabled") ?: false
        val freeSlots = (slotsObj?.intVal("free") ?: obj.intVal("free_slots") ?: 1).coerceAtLeast(0)
        val paidSlots = (slotsObj?.intVal("paid") ?: slotsObj?.intVal("paid_used") ?: obj.intVal("paid_slots") ?: 0).coerceAtLeast(0)
        val totalSlots = (slotsObj?.intVal("total") ?: (freeSlots + paidSlots)).coerceAtLeast(0)
        val maxPaid = (slotsObj?.intVal("paid_total") ?: slotsObj?.intVal("max_paid") ?: 5).coerceAtLeast(0)
        val hour = schedObj?.intVal("hour") ?: obj.intVal("schedule_hour") ?: 3
        val retention = schedObj?.intVal("retention") ?: obj.intVal("retention") ?: totalSlots.coerceAtLeast(1)
        val slotPriceEur = obj["paid_slots_price"]?.asObjOrNull()?.let { p ->
            parseMoneyField(
                p,
                centsKeys = listOf("monthly_amount_cents"),
                eurKeys = listOf("monthly_amount", "monthly_net", "prorated_amount")
            )
        } ?: slotsObj?.let {
            parseMoneyField(
                it,
                centsKeys = listOf("price_cents", "monthly_price_cents"),
                eurKeys = listOf("price", "monthly_price")
            )
        } ?: parseMoneyField(
            obj,
            centsKeys = listOf("slot_price_cents"),
            eurKeys = listOf("slot_price")
        )

        val downloadsMap = mutableMapOf<String, Pair<String, String?>>()
        val dlArr = obj.extractArray("downloads")
        dlArr.forEach { el ->
            val d = el.asObjOrNull() ?: return@forEach
            val bId = d.str("backup_id") ?: d.str("id") ?: return@forEach
            val url = sanitizeHttpsUrl(d.str("url") ?: d.str("download_url")) ?: return@forEach
            downloadsMap[bId] = url to d.str("expires_at")
        }

        val arr = obj.extractArray("backups", "items", "snapshots", "data")
        val backups = arr.mapNotNull { el ->
            val b = el.asObjOrNull() ?: return@mapNotNull null
            val id = b.str("id") ?: b.str("backup_id") ?: return@mapNotNull null
            val dl = downloadsMap[id]
            val sizeBytes = (b["size_bytes"] as? JsonPrimitive)?.longOrNull
                ?: (b["size_bytes"] as? JsonPrimitive)?.doubleOrNull?.toLong()
                ?: (b["size"] as? JsonPrimitive)?.longOrNull
                ?: (b["size"] as? JsonPrimitive)?.doubleOrNull?.toLong()
            ServerBackup(
                id = id,
                status = b.str("status") ?: "completed",
                sizeBytes = sizeBytes,
                sizeLabel = b.str("size_human") ?: b.str("size_formatted").orEmpty(),
                createdAt = b.str("created_at") ?: b.str("completed_at").orEmpty(),
                type = b.str("type") ?: b.str("trigger") ?: "scheduled",
                downloadUrl = sanitizeHttpsUrl(b.str("download_url")) ?: dl?.first,
                downloadExpiresAt = b.str("download_expires_at") ?: dl?.second
            )
        }

        return BackupOverview(
            enabled = enabled,
            freeSlots = freeSlots,
            paidSlots = paidSlots,
            totalSlots = totalSlots,
            maxPaidSlots = maxPaid,
            scheduleHourUtc = hour.coerceIn(0, 23),
            retention = retention.coerceAtLeast(1),
            slotPriceEur = slotPriceEur,
            backups = backups
        )
    }

    suspend fun enableBackups(serverId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "backups", "enable"))
        checkStatusFlag(root, "Failed to enable backups.")
        return true
    }

    suspend fun disableBackups(serverId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "backups", "disable"))
        checkStatusFlag(root, "Failed to disable backups.")
        return true
    }

    suspend fun updateBackupSchedule(
        serverId: String,
        hourUtc: Int,
        retention: Int,
        frequency: String = "daily",
        weekday: Int? = null
    ): Boolean {
        val payload = buildJsonObject {
            put("frequency", frequency)
            put("hour", hourUtc.coerceIn(0, 23))
            put("retention", retention.coerceAtLeast(1))
            if (frequency == "weekly") {
                put("weekday", (weekday ?: 0).coerceIn(0, 6))
            }
        }
        val root = execute("PUT", listOf("servers", serverId, "backups", "schedule"), body = payload)
        checkStatusFlag(root, "Failed to update backup schedule.")
        return true
    }

    suspend fun createManualBackup(serverId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "backups"))
        checkStatusFlag(root, "Failed to start manual backup.")
        return true
    }

    suspend fun restoreBackup(serverId: String, backupId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "backups", backupId, "restore"))
        checkStatusFlag(root, "Failed to restore backup.")
        return true
    }

    suspend fun downloadBackup(serverId: String, backupId: String): String? {
        val root = execute("POST", listOf("servers", serverId, "backups", backupId, "download"))
        checkStatusFlag(root, "Failed to prepare backup download.")
        val obj = root.extractObject("download", "data", fallbackToRoot = true)
        return sanitizeHttpsUrl(obj?.str("url") ?: obj?.str("download_url"))
    }

    suspend fun deleteBackup(serverId: String, backupId: String): Boolean {
        val root = execute("DELETE", listOf("servers", serverId, "backups", backupId))
        checkStatusFlag(root, "Failed to delete backup.")
        return true
    }

    suspend fun addBackupSlot(serverId: String): Boolean {
        val root = execute("POST", listOf("servers", serverId, "backups", "slots"))
        checkStatusFlag(root, "Failed to add backup slot.")
        return true
    }

    suspend fun removeBackupSlot(serverId: String): Boolean {
        val root = execute("DELETE", listOf("servers", serverId, "backups", "slots"))
        checkStatusFlag(root, "Failed to remove backup slot.")
        return true
    }

    // ---- DOMAINS & DNS ----

    suspend fun getDomains(): List<Domain> {
        val root = execute("GET", listOf("domains"))
        val arr = root.extractArray("domains", "data")
        return arr.mapNotNull { it.asObjOrNull()?.toDomain() }
    }

    suspend fun getDomain(domainIdOrName: String): Domain {
        val root = execute("GET", listOf("domains", domainIdOrName))
        val obj = root.extractObject("domain", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("domain_name", "name", "domain") }
            ?: throw RdpApiException(500, "Unexpected domain payload")
        return obj.toDomain() ?: throw RdpApiException(500, "Unexpected domain payload")
    }

    suspend fun updateDomainSettings(
        domainIdOrName: String,
        autoRenew: Boolean,
        whoisPrivacy: Boolean,
        lockStatus: Boolean
    ): Domain? {
        val payload = buildJsonObject {
            put("auto_renew", autoRenew)
            put("whois_privacy", whoisPrivacy)
            put("lock_status", lockStatus)
        }
        val root = execute("PUT", listOf("domains", domainIdOrName, "settings"), body = payload)
        checkStatusFlag(root, "Failed to update domain settings.")
        val obj = root.extractObject("domain", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("domain_name", "auto_renew", "whois_privacy") }
        return obj?.toDomain()
    }

    suspend fun updateDomainNameservers(
        domainIdOrName: String,
        nameservers: List<String>
    ): Boolean {
        val payload = buildJsonObject {
            put("nameservers", buildJsonArray {
                nameservers.forEach { add(JsonPrimitive(it.trim())) }
            })
        }
        val root = execute("PUT", listOf("domains", domainIdOrName, "nameservers"), body = payload)
        checkStatusFlag(root, "Failed to update nameservers.")
        return true
    }

    suspend fun renewDomain(domainIdOrName: String): Boolean {
        val root = execute("POST", listOf("domains", domainIdOrName, "renew"))
        checkStatusFlag(root, "Failed to renew domain.")
        return true
    }

    suspend fun getDomainAuthCode(domainIdOrName: String): String {
        val root = execute("GET", listOf("domains", domainIdOrName, "auth-code"))
        val obj = root.extractObject("data", fallbackToRoot = true)
        return obj?.str("auth_code") ?: obj?.str("epp_code") ?: obj?.str("code") ?: "Unavailable"
    }

    suspend fun getDnsRecords(domainIdOrName: String): List<DnsRecord> {
        val root = execute("GET", listOf("domains", domainIdOrName, "dns"))
        val arr = root.extractArray("records", "dns_records", "dns", "data")
        return arr.mapNotNull { it.asObjOrNull()?.toDnsRecord() }
    }

    suspend fun createDnsRecord(domainIdOrName: String, record: DnsRecord): DnsRecord {
        val payload = buildJsonObject {
            put("name", record.name.trim())
            put("type", record.type.uppercase(Locale.US))
            put("value", record.value.trim())
            put("ttl", record.ttl)
            record.priority?.let { put("priority", it) }
        }
        val root = execute("POST", listOf("domains", domainIdOrName, "dns"), body = payload)
        checkStatusFlag(root, "Failed to create DNS record.")
        val obj = root.extractObject("record", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("type", "value", "content") }
        return obj?.toDnsRecord() ?: record
    }

    suspend fun updateDnsRecord(domainIdOrName: String, recordId: String, record: DnsRecord): DnsRecord {
        val payload = buildJsonObject {
            put("name", record.name.trim())
            put("type", record.type.uppercase(Locale.US))
            put("value", record.value.trim())
            put("ttl", record.ttl)
            record.priority?.let { put("priority", it) }
        }
        val root = execute("PUT", listOf("domains", domainIdOrName, "dns", recordId), body = payload)
        checkStatusFlag(root, "Failed to update DNS record.")
        val obj = root.extractObject("record", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("type", "value", "content") }
        return obj?.toDnsRecord() ?: record.copy(id = recordId)
    }

    suspend fun deleteDnsRecord(domainIdOrName: String, recordId: String): Boolean {
        val root = execute("DELETE", listOf("domains", domainIdOrName, "dns", recordId))
        checkStatusFlag(root, "Failed to delete DNS record.")
        return true
    }

    // ---- TICKETS ----

    suspend fun getTickets(): List<Ticket> {
        val root = execute("GET", listOf("tickets"))
        val arr = root.extractArray("tickets", "data")
        return arr.mapNotNull { it.asObjOrNull()?.toTicket() }
    }

    suspend fun getTicket(ticketId: String): Ticket {
        val root = execute("GET", listOf("tickets", ticketId))
        val obj = root.extractObject("ticket", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("id", "title", "subject", "comments", "messages", "replies") }
            ?: throw RdpApiException(500, "Unexpected ticket payload")
        return obj.toTicket() ?: throw RdpApiException(500, "Unexpected ticket payload")
    }

    suspend fun createTicket(
        title: String,
        message: String,
        priority: String,
        serverId: String?
    ): Ticket {
        val payload = buildJsonObject {
            put("title", title.trim())
            put("subject", title.trim())
            put("message", message.trim())
            put("priority", priority.lowercase(Locale.US))
            serverId?.takeIf { it.isNotBlank() }?.let {
                it.toIntOrNull()?.let { num -> put("server_id", num) } ?: put("server_id", it)
            }
        }
        val root = execute("POST", listOf("tickets"), body = payload)
        checkStatusFlag(root, "Failed to create ticket.")
        val obj = root.extractObject("ticket", "data")
            ?: root.asObjOrNull()?.takeIf { it.hasAnyKey("title", "subject") }
        return obj?.toTicket() ?: Ticket(
            id = root.asObjOrNull()?.str("id") ?: "new",
            title = title.trim(),
            status = "open",
            priority = priority.lowercase(Locale.US),
            serverId = serverId
        )
    }

    suspend fun replyTicket(ticketId: String, message: String): Boolean {
        val payload = buildJsonObject { put("message", message.trim()) }
        val root = execute("POST", listOf("tickets", ticketId, "reply"), body = payload)
        checkStatusFlag(root, "Failed to send ticket reply.")
        return true
    }

    suspend fun closeTicket(ticketId: String): Boolean {
        val root = execute("POST", listOf("tickets", ticketId, "close"))
        checkStatusFlag(root, "Failed to close ticket.")
        return true
    }

    // ---- BILLING ----

    suspend fun getBalance(): String {
        val root = withNotFoundFallback(
            primary = { execute("GET", listOf("billing", "balance")) },
            fallback = { execute("GET", listOf("balance")) }
        )
        val obj = root.extractObject("data", fallbackToRoot = true)
        obj?.str("balance_cents")?.let { centsRaw ->
            MoneyFormatting.fromCents(centsRaw)?.let { return it }
        }
        val raw = obj?.str("balance") ?: return "0.00"
        // Per RDP.sh REST API v1 docs, GET /billing/balance returns integer cents (e.g. "4300").
        // If the backend returns an explicit decimal string (e.g. "142.50"), preserve it as EUR.
        val formatted = if (raw.contains('.') || raw.contains(',')) {
            MoneyFormatting.fromEur(raw)
        } else {
            MoneyFormatting.fromCents(raw)
        }
        return formatted ?: "0.00"
    }

    suspend fun getInvoices(): List<Invoice> {
        val root = withNotFoundFallback(
            primary = { execute("GET", listOf("billing", "get-invoices")) },
            fallback = {
                withNotFoundFallback(
                    primary = { execute("GET", listOf("billing", "invoices")) },
                    fallback = { execute("GET", listOf("invoices")) }
                )
            }
        )
        val arr = root.extractArray("invoices", "data")
        return arr.mapNotNull { it.asObjOrNull()?.toInvoice() }
    }

    // ---- RESILIENT JSON MAPPERS ----

    private fun JsonElement.asObjOrNull(): JsonObject? = this as? JsonObject

    private fun JsonObject.hasAnyKey(vararg keys: String): Boolean =
        keys.any { k -> this[k] != null && this[k] !is JsonNull }

    private fun JsonElement.extractArray(vararg keys: String): List<JsonElement> {
        if (this is JsonArray) return this
        if (this is JsonObject) {
            for (k in keys) {
                val child = this[k]
                if (child is JsonArray) return child
                if (child is JsonObject) {
                    val nested = child["data"] ?: child["items"] ?: child["rrd"]
                    if (nested is JsonArray) return nested
                }
            }
        }
        return emptyList()
    }

    private fun JsonElement.extractObject(
        vararg keys: String,
        fallbackToRoot: Boolean = false
    ): JsonObject? {
        if (this !is JsonObject) return null
        for (k in keys) {
            val child = this[k]
            if (child is JsonObject) return child
        }
        return if (fallbackToRoot) this else null
    }

    private fun JsonObject.str(key: String): String? {
        val el = this[key] ?: return null
        if (el is JsonNull) return null
        return (el as? JsonPrimitive)?.content
    }

    private fun JsonObject.intVal(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull ?: str(key)?.toIntOrNull()

    private fun JsonObject.bool(key: String): Boolean? {
        val p = this[key] as? JsonPrimitive ?: return null
        return p.booleanOrNull ?: when (p.content.lowercase(Locale.US)) {
            "1", "true", "yes" -> true
            "0", "false", "no" -> false
            else -> null
        }
    }

    private fun JsonObject.toServer(): Server? {
        val id = str("id")?.takeIf { it.isNotBlank() }
            ?: str("uuid")?.takeIf { it.isNotBlank() }
            ?: return null

        val instObj = this["installation"]?.asObjOrNull()
        val inst = instObj?.let {
            InstallationInfo(
                status = it.str("status").orEmpty(),
                step = it.str("step").orEmpty(),
                message = it.str("message").orEmpty(),
                startedAt = it.str("started_at"),
                completedAt = it.str("completed_at"),
                error = it.str("error")
            )
        }
        val planObj = this["plan"]?.asObjOrNull()
        val regionObj = this["region"]?.asObjOrNull() ?: this["location"]?.asObjOrNull()
        val softwareObj = this["software"]?.asObjOrNull() ?: this["app"]?.asObjOrNull()

        val planName = planObj?.str("name") ?: str("plan_name").orEmpty()
        val vcpu = planObj?.intVal("vcpu") ?: planObj?.intVal("cores") ?: intVal("vcpu") ?: intVal("cores")
        val ramMb = planObj?.intVal("ram_mb")
            ?: planObj?.intVal("memory")
            ?: intVal("ram_mb")
            ?: intVal("memory")
            ?: (planObj?.intVal("ram") ?: intVal("ram"))?.let { if (it in 1..256) it * 1024 else it }
        val diskGb = planObj?.intVal("disk_gb") ?: planObj?.intVal("disk") ?: planObj?.intVal("storage")
            ?: intVal("disk_gb") ?: intVal("disk")
        val monthlyPriceEur = planObj?.let {
            parseMoneyField(
                it,
                centsKeys = listOf("price_cents", "monthly_price_cents"),
                eurKeys = listOf("price", "monthly_price")
            )
        } ?: parseMoneyField(
            this,
            centsKeys = listOf("price_cents", "monthly_price_cents"),
            eurKeys = listOf("price", "monthly_price")
        )
        val locationName = regionObj?.str("name") ?: regionObj?.str("city") ?: str("location_name").orEmpty()
        val softwareName = softwareObj?.str("name") ?: str("software") ?: str("app_name")
        val softwareUrl = sanitizeHttpsUrl(softwareObj?.str("url") ?: str("software_url"))

        return Server(
            id = id,
            hostname = str("hostname") ?: str("name") ?: "server-$id",
            node = str("node") ?: regionObj?.str("code") ?: str("region") ?: str("location") ?: "unknown",
            rdns = str("rdns").orEmpty(),
            distro = str("distro") ?: str("os") ?: "Linux",
            status = str("status") ?: "unknown",
            planId = intVal("plan_id") ?: planObj?.intVal("id"),
            planName = planName,
            vcpu = vcpu,
            ramMb = ramMb,
            diskGb = diskGb,
            monthlyPriceEur = monthlyPriceEur,
            locationName = locationName,
            software = softwareName?.takeIf { it.isNotBlank() },
            softwareUrl = softwareUrl,
            ipv6Address = str("ipv6") ?: str("ipv6_address"),
            createdAt = str("created_at").orEmpty(),
            ipAddress = str("ip_address") ?: str("ip") ?: "—",
            expiryDate = str("expiry_date") ?: str("expires_at").orEmpty(),
            username = str("username"),
            password = str("password"),
            installation = inst
        )
    }

    private fun JsonObject.toDomain(): Domain? {
        val domainName = str("domain_name") ?: str("name") ?: str("domain") ?: ""
        val id = str("id")?.takeIf { it.isNotBlank() } ?: domainName.takeIf { it.isNotBlank() } ?: return null
        val nsElement = this["nameservers"]
        val nsList: List<String> = when (nsElement) {
            is JsonArray -> nsElement.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.takeIf { s -> s.isNotBlank() } }
            is JsonPrimitive -> nsElement.content.split(",", "\n", " ").map { it.trim() }.filter { it.isNotBlank() }
            else -> emptyList()
        }
        return Domain(
            id = id,
            domainName = domainName.ifBlank { id },
            status = str("status") ?: "active",
            provider = str("provider") ?: "Openprovider",
            autoRenew = bool("auto_renew") ?: false,
            whoisPrivacy = bool("whois_privacy") ?: false,
            lockStatus = bool("lock_status") ?: bool("transfer_lock") ?: false,
            useRdpNameservers = bool("use_rdp_nameservers") ?: nsList.any { it.contains("rdp.sh", ignoreCase = true) },
            nameservers = nsList,
            registrationDate = str("registration_date") ?: str("registered_at") ?: str("created_at").orEmpty(),
            expiryDate = str("expiry_date") ?: str("expires_at").orEmpty(),
            daysUntilExpiry = intVal("days_until_expiry"),
            isExpiringSoon = bool("is_expiring_soon") ?: false,
            dnsRecordsCount = intVal("dns_records_count") ?: 0,
            createdAt = str("created_at").orEmpty()
        )
    }

    private fun JsonObject.toDnsRecord(): DnsRecord? {
        val type = (str("type") ?: return null).uppercase(Locale.US)
        val name = str("name") ?: "@"
        val value = str("value") ?: str("content") ?: ""
        val id = str("id")?.takeIf { it.isNotBlank() }
            ?: listOf(type, name, value).filter { it.isNotBlank() }.joinToString("_")
        return DnsRecord(
            id = id,
            name = name,
            type = type,
            value = value,
            ttl = intVal("ttl") ?: 3600,
            priority = intVal("priority")
        )
    }

    private fun JsonObject.toTicket(): Ticket? {
        val id = str("id")?.takeIf { it.isNotBlank() } ?: return null
        val parsedReplies = mutableListOf<TicketMessage>()
        val listEl = this["comments"] ?: this["messages"] ?: this["replies"]
        if (listEl is JsonArray) {
            listEl.forEachIndexed { idx, el ->
                val obj = el.asObjOrNull() ?: return@forEachIndexed
                val isStaff = obj.bool("staff")
                    ?: obj.bool("is_staff")
                    ?: obj.bool("is_support")
                    ?: obj.bool("is_admin")
                    ?: (obj.str("sender_type")?.lowercase(Locale.US) in setOf("staff", "support", "admin"))
                val userObj = obj["user"]?.asObjOrNull()
                val author = userObj?.str("name")?.takeIf { it.isNotBlank() }
                    ?: obj.str("author")
                    ?: obj.str("user_name")
                    ?: obj.str("sender")
                    ?: if (isStaff) "Support" else "You"
                val text = obj.str("comment")
                    ?: obj.str("message")
                    ?: obj.str("body")
                    ?: obj.str("content")
                    ?: ""
                if (text.isNotBlank()) {
                    parsedReplies.add(
                        TicketMessage(
                            id = obj.str("id") ?: "msg_$idx",
                            author = author,
                            isSupport = isStaff,
                            isOpening = false,
                            body = text,
                            createdAt = obj.str("created_at").orEmpty()
                        )
                    )
                }
            }
        }

        val msgs = mutableListOf<TicketMessage>()
        val openingMsg = (str("message") ?: str("body") ?: str("description"))?.trim()
        val firstReplyMatchesOpening = !openingMsg.isNullOrBlank() &&
            parsedReplies.firstOrNull()?.body?.trim() == openingMsg

        if (!openingMsg.isNullOrBlank() && !firstReplyMatchesOpening) {
            msgs.add(
                TicketMessage(
                    id = "opening",
                    author = "You",
                    isSupport = false,
                    isOpening = true,
                    body = openingMsg,
                    createdAt = str("created_at").orEmpty()
                )
            )
            msgs.addAll(parsedReplies)
        } else {
            parsedReplies.forEachIndexed { idx, msg ->
                msgs.add(if (idx == 0 && !msg.isSupport) msg.copy(isOpening = true) else msg)
            }
        }

        return Ticket(
            id = id,
            title = str("title") ?: str("subject") ?: "Support Ticket",
            status = str("status") ?: "open",
            priority = str("priority") ?: "normal",
            serverId = str("server_id"),
            createdAt = str("created_at").orEmpty(),
            updatedAt = str("updated_at") ?: str("created_at").orEmpty(),
            messages = msgs
        )
    }

    private fun JsonObject.toInvoice(): Invoice? {
        val id = str("id")?.takeIf { it.isNotBlank() }
            ?: str("invoice_number")?.takeIf { it.isNotBlank() }
            ?: str("number")?.takeIf { it.isNotBlank() }
            ?: return null
        val currency = str("currency")?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotBlank() } ?: "EUR"
        val amount = parseMoneyField(
            this,
            centsKeys = listOf("amount_cents", "total_cents"),
            eurKeys = listOf("amount", "total")
        ) ?: "0.00"
        val tax = parseMoneyField(
            this,
            centsKeys = listOf("tax_cents"),
            eurKeys = listOf("tax")
        ) ?: "0.00"
        return Invoice(
            id = id,
            invoiceNumber = str("invoice_number") ?: str("number") ?: "#$id",
            status = str("status") ?: "unknown",
            amount = amount,
            tax = tax,
            currency = currency,
            dueDate = str("due_date").orEmpty(),
            createdAt = str("created_at").orEmpty()
        )
    }

    private fun parseTimestamp(el: JsonElement?): Long? {
        val p = el as? JsonPrimitive ?: return null
        val numeric = p.longOrNull
            ?: p.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
        if (numeric != null) {
            return if (numeric > 10_000_000_000L) numeric / 1000L else numeric
        }
        val text = p.content.trim()
        if (text.isEmpty()) return null
        return runCatching { Instant.parse(text).epochSecond }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(text).toEpochSecond() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text, SQL_DATETIME_FMT).toEpochSecond(ZoneOffset.UTC) }.getOrNull()
    }

    /**
     * Normalizes a percentage series at the SERIES level (never per-point), so an idle
     * server returning `0.5%` in a 0..100% series is never inflated to `50%`.
     */
    private fun normalizePercentSeries(
        points: List<MetricPoint>,
        explicitlyPercent: Boolean
    ): List<MetricPoint> {
        if (points.isEmpty()) return emptyList()
        val isFractional = !explicitlyPercent &&
            points.all { it.value in 0f..1.0f } &&
            points.any { it.value > 0f && it.value < 1.0f }
        return points.map { pt ->
            val scaled = if (isFractional) pt.value * 100f else pt.value
            pt.copy(value = scaled.coerceIn(0f, 100f))
        }
    }

    private fun parseNumericElement(el: JsonElement?): Float? {
        if (el == null || el is JsonNull) return null
        return when (el) {
            is JsonPrimitive -> {
                el.floatOrNull?.takeIf { it.isFinite() }
                    ?: el.content.trim().removeSuffix("%").trim().toFloatOrNull()?.takeIf { it.isFinite() }
            }
            is JsonObject -> {
                el.num("value", "y", "usage", "percent", "val", "avg", "current", "max", "bytes")
            }
            else -> null
        }
    }

    private fun parseMetricName(raw: String): String? {
        val k = raw.trim().lowercase(Locale.US)
        return when {
            k in setOf("cpu", "cpu_usage", "cpu_percent", "cpuusage", "processor") -> "cpu"
            k in setOf("mem", "memory", "ram", "memused", "memory_usage", "mem_percent", "ram_usage") -> "mem"
            k in setOf("netin", "net_in", "network_in", "rx", "inbound", "incoming", "in", "bandwidth_in") -> "netin"
            k in setOf("netout", "net_out", "network_out", "tx", "outbound", "outgoing", "out", "bandwidth_out") -> "netout"
            else -> null
        }
    }

    private fun describeGraphShape(root: JsonElement): String {
        val rootObj = root.asObjOrNull() ?: return "No metrics (root=${root::class.simpleName})"
        val rootKeys = rootObj.keys.take(6).joinToString(",")
        val dataEl = rootObj["data"] ?: rootObj["graphs"]
        val dataDesc = when (dataEl) {
            null, is JsonNull -> "null"
            is JsonArray -> {
                val first = dataEl.firstOrNull()
                val firstDesc = when (first) {
                    null -> "empty"
                    is JsonObject -> "obj[${first.keys.take(6).joinToString(",")}]"
                    is JsonArray -> "arr[${first.size}]"
                    is JsonPrimitive -> "prim"
                }
                "arr[${dataEl.size}]($firstDesc)"
            }
            is JsonObject -> {
                val firstKey = dataEl.keys.firstOrNull()
                val firstVal = firstKey?.let { dataEl[it] }
                val valDesc = when (firstVal) {
                    is JsonArray -> "arr[${firstVal.size}]"
                    is JsonObject -> "obj[${firstVal.keys.take(4).joinToString(",")}]"
                    else -> firstVal?.let { it::class.simpleName } ?: "null"
                }
                "obj[${dataEl.keys.take(5).joinToString(",")}]($firstKey:$valDesc)"
            }
            else -> "prim"
        }
        return if (dataEl is JsonArray && dataEl.isEmpty()) {
            "No metrics returned by API for this period"
        } else {
            "Unrecognized graph format: root=[$rootKeys] data=$dataDesc"
        }
    }

    private fun parseServerGraphs(root: JsonElement, timeframe: MetricTimeframe): ServerGraphs {
        val rootObj = root.asObjOrNull()
        val declaredMetrics: List<String> = (rootObj?.get("metrics") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.lowercase(Locale.US) }
            .orEmpty()

        val obj = root.extractObject("data", "graphs", "stats", fallbackToRoot = true)
        val timestamps = obj?.extractTimestamps().orEmpty()
            .ifEmpty { rootObj?.extractTimestamps().orEmpty() }

        fun parseSeriesArray(
            arr: JsonArray,
            isPercent: Boolean,
            explicitPercentKey: Boolean,
            tsOverride: List<Long> = timestamps
        ): List<MetricPoint> {
            val confirmedPoints = mutableListOf<MetricPoint>()
            val rawPoints = mutableListOf<MetricPoint>()
            var hadRatioWithMax = false

            arr.forEachIndexed { idx, item ->
                val defaultTs = tsOverride.getOrNull(idx) ?: idx.toLong()
                when (item) {
                    is JsonPrimitive -> parseNumericElement(item)?.let { raw ->
                        rawPoints.add(MetricPoint(defaultTs, raw.coerceAtLeast(0f)))
                    }
                    is JsonArray -> {
                        if (item.size >= 2) {
                            val t = parseTimestamp(item[0]) ?: defaultTs
                            val raw = parseNumericElement(item[1])
                            if (raw != null) {
                                rawPoints.add(MetricPoint(t, raw.coerceAtLeast(0f)))
                            }
                        }
                    }
                    is JsonObject -> {
                        val raw = item.num("value", "y", "usage", "percent", "bytes", "val", "avg", "max", "cpu", "mem", "in", "out")
                            ?: return@forEachIndexed
                        if (!raw.isFinite()) return@forEachIndexed
                        val t = parseTimestamp(item["timestamp"])
                            ?: parseTimestamp(item["time"])
                            ?: parseTimestamp(item["t"])
                            ?: parseTimestamp(item["x"])
                            ?: parseTimestamp(item["date"])
                            ?: defaultTs
                        val maxRef = item.num("max", "maxmem", "total")
                        if (isPercent && maxRef != null && maxRef > 0f && raw > 100f) {
                            hadRatioWithMax = true
                            confirmedPoints.add(MetricPoint(t, ((raw / maxRef) * 100f).coerceIn(0f, 100f)))
                        } else if (!isPercent || raw <= 100f) {
                            rawPoints.add(MetricPoint(t, raw.coerceAtLeast(0f)))
                        }
                    }
                    else -> Unit
                }
            }

            if (!isPercent) return rawPoints
            return if (hadRatioWithMax && confirmedPoints.isNotEmpty()) {
                confirmedPoints
            } else {
                normalizePercentSeries(rawPoints, explicitPercentKey)
            }
        }

        fun parseSeriesElement(el: JsonElement?, isPercent: Boolean, explicitPercentKey: Boolean): List<MetricPoint> {
            return when (el) {
                is JsonArray -> parseSeriesArray(el, isPercent, explicitPercentKey)
                is JsonObject -> {
                    val innerTs = el.extractTimestamps().ifEmpty { timestamps }
                    val innerArr = (el["values"] ?: el["data"] ?: el["points"] ?: el["series"]) as? JsonArray
                    if (innerArr != null) {
                        parseSeriesArray(innerArr, isPercent, explicitPercentKey, innerTs)
                    } else {
                        // Timestamp-keyed map: {"1734340000": 0.12, ...}
                        val mapped = el.entries.mapNotNull { (k, v) ->
                            val t = parseTimestamp(JsonPrimitive(k)) ?: return@mapNotNull null
                            val num = parseNumericElement(v) ?: return@mapNotNull null
                            MetricPoint(t, num.coerceAtLeast(0f))
                        }.sortedBy { it.timestamp }
                        if (isPercent) normalizePercentSeries(mapped, explicitPercentKey) else mapped
                    }
                }
                else -> emptyList()
            }
        }

        fun parseRowObjects(
            rows: List<Pair<Long?, JsonObject>>,
            cpuAlreadyPercent: Boolean = false
        ): ServerGraphs? {
            val rawCpu = mutableListOf<MetricPoint>()
            var cpuExplicitPercent = cpuAlreadyPercent
            val confirmedMemPct = mutableListOf<MetricPoint>()
            val unscaledMem = mutableListOf<MetricPoint>()
            var memExplicitPercent = false
            val rawNetIn = mutableListOf<MetricPoint>()
            val rawNetOut = mutableListOf<MetricPoint>()

            rows.forEachIndexed { idx, (overrideTs, rowObj) ->
                val p = rowObj["values"]?.asObjOrNull() ?: rowObj["metrics"]?.asObjOrNull() ?: rowObj
                val ts = overrideTs
                    ?: parseTimestamp(rowObj["time"])
                    ?: parseTimestamp(rowObj["timestamp"])
                    ?: parseTimestamp(rowObj["t"])
                    ?: parseTimestamp(rowObj["date"])
                    ?: parseTimestamp(p["time"])
                    ?: parseTimestamp(p["timestamp"])
                    ?: idx.toLong()

                val cpuPair = p.numWithKey("cpu", "cpu_usage", "cpu_percent", "usage")
                if (cpuPair != null && cpuPair.second.isFinite()) {
                    if (cpuPair.first.contains("percent", ignoreCase = true)) cpuExplicitPercent = true
                    rawCpu.add(MetricPoint(ts, cpuPair.second.coerceAtLeast(0f)))
                }

                val memPair = p.numWithKey("mem", "memory", "memused", "ram", "memory_usage", "mem_percent")
                val maxMem = p.num("maxmem", "maxmemory", "memtotal", "total_memory")
                if (memPair != null && memPair.second.isFinite()) {
                    val memUsed = memPair.second
                    if (memPair.first.contains("percent", ignoreCase = true)) memExplicitPercent = true
                    when {
                        maxMem != null && maxMem > 0f -> {
                            confirmedMemPct.add(MetricPoint(ts, ((memUsed / maxMem) * 100f).coerceIn(0f, 100f)))
                        }
                        memUsed in 0f..100f -> {
                            unscaledMem.add(MetricPoint(ts, memUsed))
                        }
                    }
                }

                val ni = p.num("netin", "net_in", "network_in", "rx", "inbound", "incoming", "in")
                if (ni != null && ni.isFinite()) {
                    rawNetIn.add(MetricPoint(ts, ni.coerceAtLeast(0f)))
                }

                val no = p.num("netout", "net_out", "network_out", "tx", "outbound", "outgoing", "out")
                if (no != null && no.isFinite()) {
                    rawNetOut.add(MetricPoint(ts, no.coerceAtLeast(0f)))
                }
            }

            val cpu = normalizePercentSeries(rawCpu, cpuExplicitPercent).sortedBy { it.timestamp }
            val mem = (if (confirmedMemPct.isNotEmpty()) {
                confirmedMemPct
            } else {
                normalizePercentSeries(unscaledMem, memExplicitPercent)
            }).sortedBy { it.timestamp }
            val sortedIn = rawNetIn.sortedBy { it.timestamp }
            val sortedOut = rawNetOut.sortedBy { it.timestamp }

            if (cpu.isEmpty() && mem.isEmpty() && sortedIn.isEmpty() && sortedOut.isEmpty()) return null
            val (scaledIn, scaledOut, unit) = scaleNetworkSeries(sortedIn, sortedOut)
            return ServerGraphs(timeframe, cpu, mem, scaledIn, scaledOut, netUnit = unit)
        }

        // 1) Inspect top-level data/graphs array
        val dataArray = root.extractArray("data", "graphs", "points", "rrd", "rrddata", "stats")
            .ifEmpty { obj?.extractArray("data", "points", "rrd", "rrddata", "items").orEmpty() }

        if (dataArray.isNotEmpty()) {
            // 1a) Array of named series objects: [{ "metric"|"name"|"key": "cpu", "data"|"points"|"values": [...] }]
            val seriesObjects = dataArray.mapNotNull { it.asObjOrNull() }
            if (seriesObjects.any { it.hasAnyKey("metric", "name", "key", "type") && it.hasAnyKey("data", "points", "values", "series") }) {
                var cpu = emptyList<MetricPoint>()
                var mem = emptyList<MetricPoint>()
                var rawIn = emptyList<MetricPoint>()
                var rawOut = emptyList<MetricPoint>()
                seriesObjects.forEach { sObj ->
                    val rawName = sObj.str("metric") ?: sObj.str("name") ?: sObj.str("key") ?: sObj.str("type") ?: return@forEach
                    val bucket = parseMetricName(rawName) ?: return@forEach
                    val payloadEl = sObj["data"] ?: sObj["points"] ?: sObj["values"] ?: sObj["series"]
                    val isPct = bucket == "cpu" || bucket == "mem"
                    val pts = parseSeriesElement(payloadEl, isPct, rawName.contains("percent", ignoreCase = true))
                    when (bucket) {
                        "cpu" -> if (pts.isNotEmpty()) cpu = pts
                        "mem" -> if (pts.isNotEmpty()) mem = pts
                        "netin" -> if (pts.isNotEmpty()) rawIn = pts
                        "netout" -> if (pts.isNotEmpty()) rawOut = pts
                    }
                }
                if (cpu.isNotEmpty() || mem.isNotEmpty() || rawIn.isNotEmpty() || rawOut.isNotEmpty()) {
                    val (scaledIn, scaledOut, unit) = scaleNetworkSeries(rawIn, rawOut)
                    return ServerGraphs(timeframe, cpu, mem, scaledIn, scaledOut, netUnit = unit)
                }
            }

            // 1b) Row-oriented RRD objects: [{ "time": ..., "cpu": ..., "mem": ..., "netin": ..., "netout": ... }]
            if (seriesObjects.isNotEmpty()) {
                parseRowObjects(seriesObjects.map { null to it })?.let { return it }
            }

            // 1c) RDP.sh tuple array: [[timestampMs, {"time": ..., "cpu": ..., "mem": ..., "maxmem": ..., "netin": ..., "netout": ...}], ...]
            val nestedArrays = dataArray.mapNotNull { it as? JsonArray }
            if (nestedArrays.any { it.size >= 2 && it[1] is JsonObject }) {
                val tupleRows = nestedArrays.mapNotNull { tuple ->
                    val rowObj = tuple.getOrNull(1)?.asObjOrNull() ?: return@mapNotNull null
                    val ts = parseTimestamp(tuple.getOrNull(0))
                    ts to rowObj
                }
                parseRowObjects(tupleRows, cpuAlreadyPercent = true)?.let { return it }
            }

            // 1d) Columnar array-of-arrays using `metrics` header (e.g. [[ts, cpu, mem, netin, netout], ...])
            if (nestedArrays.isNotEmpty() && declaredMetrics.isNotEmpty()) {
                // Case i: data has one sub-array per declared metric (each sub-array is a series)
                if (nestedArrays.size == declaredMetrics.size && nestedArrays.any { sub -> sub.any { it is JsonArray || it is JsonObject } }) {
                    var cpu = emptyList<MetricPoint>()
                    var mem = emptyList<MetricPoint>()
                    var rawIn = emptyList<MetricPoint>()
                    var rawOut = emptyList<MetricPoint>()
                    declaredMetrics.forEachIndexed { idx, rawName ->
                        val bucket = parseMetricName(rawName) ?: return@forEachIndexed
                        val isPct = bucket == "cpu" || bucket == "mem"
                        val pts = parseSeriesArray(nestedArrays[idx], isPct, rawName.contains("percent", ignoreCase = true))
                        when (bucket) {
                            "cpu" -> cpu = pts
                            "mem" -> mem = pts
                            "netin" -> rawIn = pts
                            "netout" -> rawOut = pts
                        }
                    }
                    if (cpu.isNotEmpty() || mem.isNotEmpty() || rawIn.isNotEmpty() || rawOut.isNotEmpty()) {
                        val (scaledIn, scaledOut, unit) = scaleNetworkSeries(rawIn, rawOut)
                        return ServerGraphs(timeframe, cpu, mem, scaledIn, scaledOut, netUnit = unit)
                    }
                } else {
                    // Case ii: each sub-array is a numeric row: [ts, m0, m1, ...] or [m0, m1, ...]
                    val rawCpu = mutableListOf<MetricPoint>()
                    val rawMem = mutableListOf<MetricPoint>()
                    val rawIn = mutableListOf<MetricPoint>()
                    val rawOut = mutableListOf<MetricPoint>()
                    nestedArrays.forEachIndexed { idx, row ->
                        if (row.size != declaredMetrics.size && row.size != declaredMetrics.size + 1) {
                            return@forEachIndexed
                        }
                        val hasLeadingTs = row.size == declaredMetrics.size + 1
                        val ts = if (hasLeadingTs) parseTimestamp(row[0]) ?: idx.toLong() else idx.toLong()
                        val offset = if (hasLeadingTs) 1 else 0
                        declaredMetrics.forEachIndexed { mIdx, rawName ->
                            val value = parseNumericElement(row.getOrNull(mIdx + offset)) ?: return@forEachIndexed
                            when (parseMetricName(rawName)) {
                                "cpu" -> rawCpu.add(MetricPoint(ts, value.coerceAtLeast(0f)))
                                "mem" -> if (value in 0f..100f) rawMem.add(MetricPoint(ts, value))
                                "netin" -> rawIn.add(MetricPoint(ts, value.coerceAtLeast(0f)))
                                "netout" -> rawOut.add(MetricPoint(ts, value.coerceAtLeast(0f)))
                            }
                        }
                    }
                    val cpu = normalizePercentSeries(rawCpu, false)
                    val mem = normalizePercentSeries(rawMem, false)
                    if (cpu.isNotEmpty() || mem.isNotEmpty() || rawIn.isNotEmpty() || rawOut.isNotEmpty()) {
                        val (scaledIn, scaledOut, unit) = scaleNetworkSeries(rawIn, rawOut)
                        return ServerGraphs(timeframe, cpu, mem, scaledIn, scaledOut, netUnit = unit)
                    }
                }
            }
        }

        // 2) Timestamp-keyed object of row objects: { "1734340000": { "cpu": ..., "mem": ... } }
        if (obj != null && obj.values.any { it is JsonObject } && obj.keys.any { parseTimestamp(JsonPrimitive(it)) != null }) {
            val rows = obj.entries.mapNotNull { (k, v) ->
                val ts = parseTimestamp(JsonPrimitive(k)) ?: return@mapNotNull null
                val row = v.asObjOrNull() ?: return@mapNotNull null
                ts to row
            }.sortedBy { it.first }
            parseRowObjects(rows)?.let { return it }
        }

        // 3) Series-oriented object: { cpu: [...] | {...}, mem: [...], netin: [...], netout: [...], network: { incoming, outgoing } }
        fun extractSeries(container: JsonObject?, isPercent: Boolean, vararg keys: String): List<MetricPoint> {
            if (container == null) return emptyList()
            for (k in keys) {
                val el = container[k] ?: continue
                val pts = parseSeriesElement(el, isPercent, k.contains("percent", ignoreCase = true))
                if (pts.isNotEmpty()) return pts
            }
            return emptyList()
        }

        val netObj = obj?.get("network")?.asObjOrNull()
            ?: obj?.get("bandwidth")?.asObjOrNull()
            ?: obj?.get("net")?.asObjOrNull()

        val cpu = extractSeries(obj, true, "cpu", "cpu_usage", "cpu_percent")
        val mem = extractSeries(obj, true, "memory", "mem", "ram", "memory_usage", "mem_percent")
        val rawNetIn = extractSeries(obj, false, "net_in", "netin", "network_in", "inbound")
            .ifEmpty { extractSeries(netObj, false, "incoming", "inbound", "in", "rx", "net_in") }
        val rawNetOut = extractSeries(obj, false, "net_out", "netout", "network_out", "outbound")
            .ifEmpty { extractSeries(netObj, false, "outgoing", "outbound", "out", "tx", "net_out") }

        val (scaledIn, scaledOut, unit) = scaleNetworkSeries(rawNetIn, rawNetOut)
        val result = ServerGraphs(
            timeframe = timeframe,
            cpu = cpu,
            memory = mem,
            netIn = scaledIn,
            netOut = scaledOut,
            netUnit = unit
        )
        return if (result.hasAnyData) {
            result
        } else {
            result.copy(diagnosticHint = describeGraphShape(root))
        }
    }

    private fun scaleNetworkSeries(
        rawIn: List<MetricPoint>,
        rawOut: List<MetricPoint>
    ): Triple<List<MetricPoint>, List<MetricPoint>, String> {
        if (rawIn.isEmpty() && rawOut.isEmpty()) {
            return Triple(rawIn, rawOut, "MB/s")
        }
        val peak = (rawIn + rawOut).maxOfOrNull { it.value } ?: 0f
        return when {
            peak >= 1_048_576f -> {
                val div = 1024f * 1024f
                Triple(
                    rawIn.map { it.copy(value = it.value / div) },
                    rawOut.map { it.copy(value = it.value / div) },
                    "MB/s"
                )
            }
            peak >= 1_024f -> {
                Triple(
                    rawIn.map { it.copy(value = it.value / 1024f) },
                    rawOut.map { it.copy(value = it.value / 1024f) },
                    "KB/s"
                )
            }
            else -> Triple(rawIn, rawOut, "B/s")
        }
    }

    private fun JsonObject.numWithKey(vararg keys: String): Pair<String, Float>? {
        for (k in keys) {
            val el = this[k] ?: continue
            if (el is JsonNull) continue
            val v = (el as? JsonPrimitive)?.floatOrNull
            if (v != null) return k to v
        }
        return null
    }

    private fun JsonObject.num(vararg keys: String): Float? = numWithKey(*keys)?.second

    private fun JsonObject.extractTimestamps(): List<Long> {
        val arr = (this["timestamps"] ?: this["times"] ?: this["labels"]) as? JsonArray ?: return emptyList()
        return arr.mapIndexed { idx, el ->
            parseTimestamp(el) ?: idx.toLong()
        }
    }

    companion object {
        const val BASE_URL = "https://rdp.sh/api/v1"
        private const val MAX_RESPONSE_BYTES = 5L * 1024L * 1024L
        private val SQL_DATETIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
    }
}
