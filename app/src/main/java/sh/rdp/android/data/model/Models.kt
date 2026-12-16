package sh.rdp.android.data.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

data class InstallationInfo(
    val status: String = "",
    val step: String = "",
    val message: String = "",
    val startedAt: String? = null,
    val completedAt: String? = null,
    val error: String? = null
)

data class Server(
    val id: String,
    val hostname: String,
    val node: String,
    val rdns: String = "",
    val distro: String = "",
    val status: String,
    val planId: Int? = null,
    val planName: String = "",
    val vcpu: Int? = null,
    val ramMb: Int? = null,
    val diskGb: Int? = null,
    val monthlyPriceEur: String? = null,
    val locationName: String = "",
    val software: String? = null,
    val softwareUrl: String? = null,
    val ipv6Address: String? = null,
    val createdAt: String = "",
    val ipAddress: String = "",
    val expiryDate: String = "",
    val username: String? = null,
    val password: String? = null,
    val installation: InstallationInfo? = null
) {
    val normalizedStatus: String
        get() = status.trim().lowercase(Locale.US)

    val isRunning: Boolean
        get() = normalizedStatus in setOf("running", "online", "active", "started")

    val isStopped: Boolean
        get() = normalizedStatus in setOf("stopped", "offline", "halted", "powered_off", "suspended")

    val isInstalling: Boolean
        get() = normalizedStatus in setOf("installing", "provisioning", "pending", "reinstalling", "migrating") ||
            installation?.status?.equals("in_progress", ignoreCase = true) == true

    val displayStatus: String
        get() = when {
            isRunning -> "Running"
            isInstalling -> "Installing"
            isStopped -> "Stopped"
            else -> status.replaceFirstChar { it.uppercase() }
        }

    val shortHostname: String
        get() = hostname.substringBefore(".")

    val countryFlag: String
        get() = RegionFormatting.flagForCode(locationName.ifBlank { node })

    val formattedLocation: String
        get() = locationName.ifBlank { RegionFormatting.locationNameForNode(node) }

    val formattedPlanSummary: String
        get() {
            val parts = mutableListOf<String>()
            if (planName.isNotBlank()) parts.add(planName)
            vcpu?.let { parts.add("$it vCPU") }
            ramMb?.let { mb ->
                val ramText = if (mb >= 1024 && mb % 1024 == 0) "${mb / 1024} GB" else "$mb MB"
                parts.add(ramText)
            }
            diskGb?.let { parts.add("$it GB NVMe") }
            monthlyPriceEur?.takeIf { it.isNotBlank() }?.let {
                parts.add(MoneyFormatting.formatCurrency(it, currency = "EUR", suffix = "/mo"))
            }
            return if (parts.isNotEmpty()) {
                parts.joinToString(" · ")
            } else if (planId != null) {
                "Plan #$planId"
            } else {
                "Standard Cloud VPS"
            }
        }

    val installedDateShort: String?
        get() {
            val raw = installation?.completedAt ?: createdAt
            return DateFormatting.formatShortMonthDay(raw)
        }

    val isWindows: Boolean
        get() = distro.contains("windows", ignoreCase = true)

    override fun toString(): String {
        val redactedPassword = if (password.isNullOrEmpty()) "null" else "***"
        return "Server(id=$id, hostname=$hostname, node=$node, rdns=$rdns, distro=$distro, " +
            "status=$status, planId=$planId, planName=$planName, vcpu=$vcpu, ramMb=$ramMb, " +
            "diskGb=$diskGb, monthlyPriceEur=$monthlyPriceEur, locationName=$locationName, " +
            "software=$software, softwareUrl=$softwareUrl, ipv6Address=$ipv6Address, " +
            "createdAt=$createdAt, ipAddress=$ipAddress, expiryDate=$expiryDate, " +
            "username=$username, password=$redactedPassword, installation=$installation)"
    }
}

data class Ipv6EnableResult(
    val server: Server?,
    val ipv6Address: String?
)

enum class MetricTimeframe(
    val apiValue: String,
    val altApiValue: String,
    val label: String,
    val subtitle: String
) {
    HOUR_1("hour", "1h", "1H", "Last Hour"),
    HOURS_24("day", "24h", "24H", "Last 24 Hours"),
    DAYS_7("week", "7d", "7D", "Last 7 Days"),
    DAYS_30("month", "30d", "30D", "Last 30 Days")
}

enum class MetricKind(val label: String, val unit: String, val maxScale: Float?) {
    CPU("CPU", "%", 100f),
    MEMORY("Memory", "%", 100f),
    NET_IN("Net In", "MB/s", null),
    NET_OUT("Net Out", "MB/s", null)
}

data class MetricPoint(
    val timestamp: Long,
    val value: Float
)

data class ServerGraphs(
    val timeframe: MetricTimeframe,
    val cpu: List<MetricPoint>,
    val memory: List<MetricPoint>,
    val netIn: List<MetricPoint>,
    val netOut: List<MetricPoint>,
    val netUnit: String = "MB/s",
    val diagnosticHint: String? = null
) {
    val hasAnyData: Boolean
        get() = cpu.isNotEmpty() || memory.isNotEmpty() || netIn.isNotEmpty() || netOut.isNotEmpty()

    fun seriesFor(kind: MetricKind): List<MetricPoint> = when (kind) {
        MetricKind.CPU -> cpu
        MetricKind.MEMORY -> memory
        MetricKind.NET_IN -> netIn
        MetricKind.NET_OUT -> netOut
    }

    fun unitFor(kind: MetricKind): String = when (kind) {
        MetricKind.NET_IN, MetricKind.NET_OUT -> netUnit
        else -> kind.unit
    }
}

// ---- FIREWALL ----

data class FirewallRule(
    val pos: Int,
    val type: String = "in", // "in" or "out"
    val action: String = "ACCEPT", // "ACCEPT" or "DROP"
    val proto: String = "tcp",
    val dport: String = "",
    val sport: String = "",
    val source: String = "",
    val dest: String = "",
    val comment: String = "",
    val enabled: Boolean = true,
    val syncError: String? = null
)

data class FirewallState(
    val enabled: Boolean = true,
    val canDisable: Boolean = false,
    val syncError: String? = null,
    val rules: List<FirewallRule> = emptyList()
)

// ---- BACKUPS ----

data class ServerBackup(
    val id: String,
    val status: String = "completed",
    val sizeBytes: Long? = null,
    val sizeLabel: String = "",
    val createdAt: String = "",
    val type: String = "scheduled",
    val downloadUrl: String? = null,
    val downloadExpiresAt: String? = null
) {
    val displaySize: String
        get() = sizeLabel.ifBlank { sizeBytes?.let { MoneyFormatting.formatBytes(it) } ?: "—" }

    val isReady: Boolean
        get() = status.lowercase(Locale.US) in setOf("completed", "ready", "finished", "done", "available")
}

data class BackupOverview(
    val enabled: Boolean = false,
    val freeSlots: Int = 1,
    val paidSlots: Int = 0,
    val totalSlots: Int = 1,
    val maxPaidSlots: Int = 5,
    val scheduleHourUtc: Int = 3,
    val retention: Int = 1,
    val slotPriceEur: String? = null,
    val backups: List<ServerBackup> = emptyList()
)

// ---- REGION MOVE, IP CHANGE, UPGRADE, REINSTALL ----

data class RegionOption(
    val id: Int,
    val name: String,
    val code: String = "",
    val country: String = "",
    val inStock: Boolean = true,
    val ipv6Supported: Boolean = true,
    val priceEur: String? = null,
    val isCurrent: Boolean = false
) {
    val flag: String
        get() = RegionFormatting.flagForCode("$code $name $country")
}

data class RegionChangeOptions(
    val canChange: Boolean = true,
    val unavailableReason: String? = null,
    val priceEur: String? = null,
    val regions: List<RegionOption> = emptyList(),
    val activeStatus: String? = null,
    val activeProgress: Int? = null
)

data class SubnetOption(
    val subnet: String,
    val availableIps: Int? = null,
    val isCurrent: Boolean = false
)

data class IpChangeOptions(
    val canChange: Boolean = true,
    val unavailableReason: String? = null,
    val currentIp: String = "",
    val priceEur: String? = null,
    val subnets: List<SubnetOption> = emptyList(),
    val activeStatus: String? = null
)

data class UpgradePlanOption(
    val id: Int,
    val name: String,
    val vcpu: Int? = null,
    val ramMb: Int? = null,
    val diskGb: Int? = null,
    val monthlyPriceEur: String? = null,
    val upgradeCostEur: String? = null,
    val isCurrent: Boolean = false
) {
    val specsSummary: String
        get() {
            val parts = mutableListOf<String>()
            vcpu?.let { parts.add("$it vCPU") }
            ramMb?.let { mb ->
                parts.add(if (mb >= 1024 && mb % 1024 == 0) "${mb / 1024} GB RAM" else "$mb MB RAM")
            }
            diskGb?.let { parts.add("$it GB NVMe") }
            return parts.joinToString(" · ")
        }
}

data class UpgradeOptions(
    val canUpgrade: Boolean = true,
    val unavailableReason: String? = null,
    val currentPlanName: String? = null,
    val plans: List<UpgradePlanOption> = emptyList()
)

data class DistroOption(
    val id: Int,
    val name: String,
    val family: String = "",
    val isWindows: Boolean = false
)

// ---- DOMAINS ----

data class Domain(
    val id: String,
    val domainName: String,
    val status: String,
    val provider: String = "Openprovider",
    val autoRenew: Boolean = false,
    val whoisPrivacy: Boolean = false,
    val lockStatus: Boolean = false,
    val useRdpNameservers: Boolean = true,
    val nameservers: List<String> = emptyList(),
    val registrationDate: String = "",
    val expiryDate: String = "",
    val daysUntilExpiry: Int? = null,
    val isExpiringSoon: Boolean = false,
    val dnsRecordsCount: Int = 0,
    val createdAt: String = ""
) {
    val isActive: Boolean
        get() = status.equals("active", ignoreCase = true)

    val computedDaysLeft: Int?
        get() = daysUntilExpiry ?: DateFormatting.daysUntil(expiryDate)

    val displayStatus: String
        get() = status.replaceFirstChar { it.uppercase() }
}

data class DnsRecord(
    val id: String,
    val name: String,
    val type: String,
    val value: String,
    val ttl: Int = 3600,
    val priority: Int? = null
)

// ---- TICKETS ----

data class TicketMessage(
    val id: String,
    val author: String,
    val isSupport: Boolean,
    val isOpening: Boolean = false,
    val body: String,
    val createdAt: String
)

data class Ticket(
    val id: String,
    val title: String,
    val status: String,
    val priority: String = "normal",
    val serverId: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val messages: List<TicketMessage> = emptyList()
) {
    val normalizedStatus: String
        get() = status.trim().lowercase(Locale.US)

    val isClosed: Boolean
        get() = normalizedStatus == "closed"

    val isAnswered: Boolean
        get() = normalizedStatus in setOf("answered", "replied", "staff_reply")

    val displayStatus: String
        get() = when (normalizedStatus) {
            "open" -> "Open"
            "answered", "replied", "staff_reply" -> "Answered"
            "closed" -> "Closed"
            else -> status.replaceFirstChar { it.uppercase() }
        }

    val displayPriority: String
        get() = priority.trim().replaceFirstChar { it.uppercase() }
}

// ---- BILLING ----

data class Invoice(
    val id: String,
    val invoiceNumber: String,
    val status: String,
    val amount: String,
    val tax: String = "0.00",
    val currency: String = "EUR",
    val dueDate: String = "",
    val createdAt: String = ""
)

// ---- FORMATTERS ----

object MoneyFormatting {

    private val WHITESPACE_REGEX = Regex("[\\s\\u00A0\\u202F]+")
    private val CURRENCY_TOKEN_REGEX = Regex("(EUR|USD|GBP|[€$£])", RegexOption.IGNORE_CASE)
    private val SINGLE_COMMA_THOUSANDS_REGEX = Regex("^[+-]?\\d{1,3},\\d{3}$")
    private val PURE_INTEGER_REGEX = Regex("^[+-]?\\d+$")

    private fun cleanRaw(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val stripped = raw
            .replace(CURRENCY_TOKEN_REGEX, "")
            .replace(WHITESPACE_REGEX, "")
            .trim()
        return stripped.takeIf { it.isNotEmpty() }
    }

    private fun parseDecimal(raw: String?): BigDecimal? {
        val cleaned = cleanRaw(raw) ?: return null
        val dotCount = cleaned.count { it == '.' }
        val commaCount = cleaned.count { it == ',' }

        val normalized = when {
            dotCount > 0 && commaCount > 0 -> {
                val lastDot = cleaned.lastIndexOf('.')
                val lastComma = cleaned.lastIndexOf(',')
                if (lastDot > lastComma) {
                    // US/UK style: "1,234.50"
                    if (dotCount > 1) return null
                    cleaned.replace(",", "")
                } else {
                    // EU style: "1.234,50"
                    if (commaCount > 1) return null
                    cleaned.replace(".", "").replace(",", ".")
                }
            }
            commaCount > 1 -> {
                // Grouped thousands: "1,234,567"
                cleaned.replace(",", "")
            }
            commaCount == 1 -> {
                if (SINGLE_COMMA_THOUSANDS_REGEX.matches(cleaned)) {
                    // Ambiguous "1,000" -> thousands separator
                    cleaned.replace(",", "")
                } else {
                    // EU decimal: "3,60"
                    cleaned.replace(",", ".")
                }
            }
            dotCount > 1 -> {
                // Grouped thousands: "1.234.567"
                cleaned.replace(".", "")
            }
            else -> cleaned
        }

        return runCatching { BigDecimal(normalized) }.getOrNull()
    }

    private fun BigDecimal.toMoneyString(): String {
        val scaled = this.setScale(2, RoundingMode.HALF_UP)
        val zeroNormalized = if (scaled.compareTo(BigDecimal.ZERO) == 0) {
            BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        } else {
            scaled
        }
        return zeroNormalized.toPlainString()
    }

    /**
     * Parses a monetary value known to be denominated in minor units (cents),
     * e.g. `"4300"` -> `"43.00"`, `"250.0"` -> `"2.50"`, `"-250"` -> `"-2.50"`.
     * Returns `null` if [raw] is blank or unparseable.
     */
    fun fromCents(raw: String?): String? {
        val bd = parseDecimal(raw) ?: return null
        return bd.movePointLeft(2).toMoneyString()
    }

    /**
     * Parses a monetary value known to be denominated in major units (EUR),
     * e.g. `"100"` -> `"100.00"`, `"1,234.50"` -> `"1234.50"`, `"1.234,50"` -> `"1234.50"`,
     * `"1,000"` -> `"1000.00"`, `"€3.60"` -> `"3.60"`.
     * Returns `null` if [raw] is blank or unparseable.
     */
    fun fromEur(raw: String?): String? {
        val bd = parseDecimal(raw) ?: return null
        return bd.toMoneyString()
    }

    /**
     * Legacy compatibility formatter: when [assumeCentsIfInteger] is `true`, pure integer
     * strings without decimal or grouping separators are treated as cents; otherwise EUR.
     * Prefer explicit [fromCents] or [fromEur] when the API unit is known.
     */
    fun formatEurAmount(raw: String?, assumeCentsIfInteger: Boolean = true): String {
        val cleaned = cleanRaw(raw) ?: return "0.00"
        return if (assumeCentsIfInteger && PURE_INTEGER_REGEX.matches(cleaned)) {
            fromCents(cleaned) ?: "0.00"
        } else {
            fromEur(cleaned) ?: "0.00"
        }
    }

    /**
     * Formats an already-formatted numeric amount string with currency symbol and proper
     * leading negative sign (e.g. `"-5.00"` -> `"-€5.00"`).
     */
    fun formatCurrency(amount: String?, currency: String = "EUR", suffix: String = ""): String {
        val value = amount?.trim()?.takeIf { it.isNotBlank() } ?: "0.00"
        val isNegative = value.startsWith("-")
        val absVal = value.removePrefix("-").removePrefix("+")
        val sign = if (isNegative) "-" else ""
        return when (currency.uppercase(Locale.US)) {
            "EUR" -> "$sign€$absVal$suffix"
            "USD" -> "$sign\$$absVal$suffix"
            "GBP" -> "$sign£$absVal$suffix"
            else -> "$sign$absVal ${currency.uppercase(Locale.US)}$suffix"
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}

object RegionFormatting {
    fun flagForCode(raw: String): String {
        val n = raw.lowercase(Locale.US)
        return when {
            n.contains("ams") || n.contains("netherlands") || n.contains("amsterdam") || n.startsWith("nl") || n.contains("-nl") -> "\uD83C\uDDF3\uD83C\uDDF1"
            n.contains("fra") || n.contains("dus") || n.contains("nbg") || n.contains("germany") || n.contains("frankfurt") || n.startsWith("de") || n.contains("-de") -> "\uD83C\uDDE9\uD83C\uDDEA"
            n.contains("nyc") || n.contains("mia") || n.contains("lax") || n.contains("dal") || n.contains("ash") || n.contains("united states") || n.contains("usa") || n.contains("new york") || n.startsWith("us") || n.contains("-us") -> "\uD83C\uDDFA\uD83C\uDDF8"
            n.contains("waw") || n.contains("poland") || n.contains("warsaw") || n.startsWith("pl") || n.contains("-pl") -> "\uD83C\uDDF5\uD83C\uDDF1"
            n.contains("par") || n.contains("france") || n.contains("paris") || n.startsWith("fr") || n.contains("-fr") -> "\uD83C\uDDEB\uD83C\uDDF7"
            n.contains("lon") || n.contains("united kingdom") || n.contains("london") || n.startsWith("uk") || n.startsWith("gb") -> "\uD83C\uDDEC\uD83C\uDDE7"
            n.contains("zrh") || n.contains("switzerland") || n.contains("zurich") || n.startsWith("ch") -> "\uD83C\uDDE8\uD83C\uDDED"
            n.contains("hel") || n.contains("finland") || n.contains("helsinki") || n.startsWith("fi") -> "\uD83C\uDDEB\uD83C\uDDEE"
            n.contains("sin") || n.contains("singapore") || n.startsWith("sg") -> "\uD83C\uDDF8\uD83C\uDDEC"
            n.contains("tyo") || n.contains("japan") || n.contains("tokyo") || n.startsWith("jp") -> "\uD83C\uDDEF\uD83C\uDDF5"
            n.contains("buc") || n.contains("romania") || n.startsWith("ro") -> "\uD83C\uDDF7\uD83C\uDDF4"
            n.contains("sto") || n.contains("sweden") || n.startsWith("se") -> "\uD83C\uDDF8\uD83C\uDDEA"
            n.contains("vie") || n.contains("austria") || n.contains("vienna") || n.startsWith("at") -> "\uD83C\uDDE6\uD83C\uDDF9"
            n.contains("mad") || n.contains("spain") || n.startsWith("es") -> "\uD83C\uDDEA\uD83C\uDDF8"
            else -> "\uD83C\uDF10"
        }
    }

    fun locationNameForNode(node: String): String {
        val n = node.lowercase(Locale.US)
        return when {
            n.contains("ams") || n.startsWith("nl") -> "Amsterdam, Netherlands"
            n.contains("fra") || n.startsWith("de") -> "Frankfurt, Germany"
            n.contains("nyc") -> "New York, USA"
            n.contains("mia") -> "Miami, USA"
            n.contains("lax") -> "Los Angeles, USA"
            n.contains("dal") -> "Dallas, USA"
            n.contains("ash") -> "Ashburn, USA"
            n.contains("waw") || n.startsWith("pl") -> "Warsaw, Poland"
            n.contains("par") || n.startsWith("fr") -> "Paris, France"
            n.contains("lon") || n.startsWith("uk") || n.startsWith("gb") -> "London, United Kingdom"
            n.contains("zrh") || n.startsWith("ch") -> "Zurich, Switzerland"
            n.contains("hel") || n.startsWith("fi") -> "Helsinki, Finland"
            n.contains("sin") || n.startsWith("sg") -> "Singapore"
            n.contains("tyo") || n.startsWith("jp") -> "Tokyo, Japan"
            n.contains("sto") || n.startsWith("se") -> "Stockholm, Sweden"
            n.contains("vie") || n.startsWith("at") -> "Vienna, Austria"
            else -> node.uppercase(Locale.US).ifBlank { "Unknown" }
        }
    }
}

object DateFormatting {
    private val dayMonthYearFmt = DateTimeFormatter.ofPattern("d. MMM yyyy", Locale.ENGLISH)
    private val shortMonthDayFmt = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    private val dayMonthTimeFmt = DateTimeFormatter.ofPattern("d. MMM 'at' HH:mm", Locale.ENGLISH)
    private val sqlDateTimeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)
    private val sqlDateTimeMillisFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
    private val isoLocalDateTimeFmt = DateTimeFormatter.ISO_LOCAL_DATE_TIME

    private fun parseInstant(raw: String?): Instant? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        return runCatching { Instant.parse(trimmed) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(trimmed).toInstant() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(trimmed, sqlDateTimeFmt).toInstant(ZoneOffset.UTC) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(trimmed, sqlDateTimeMillisFmt).toInstant(ZoneOffset.UTC) }.getOrNull()
            ?: runCatching { LocalDateTime.parse(trimmed, isoLocalDateTimeFmt).toInstant(ZoneOffset.UTC) }.getOrNull()
            ?: runCatching {
                if (trimmed.length >= 10) {
                    LocalDate.parse(trimmed.take(10)).atStartOfDay(ZoneId.systemDefault()).toInstant()
                } else null
            }.getOrNull()
    }

    fun formatDate(raw: String?): String {
        val instant = parseInstant(raw) ?: return raw?.take(10).orEmpty().ifBlank { "—" }
        return dayMonthYearFmt.format(instant.atZone(ZoneId.systemDefault()))
    }

    fun formatShortMonthDay(raw: String?): String? {
        val instant = parseInstant(raw) ?: return null
        return shortMonthDayFmt.format(instant.atZone(ZoneId.systemDefault()))
    }

    fun formatDateTime(raw: String?): String {
        val instant = parseInstant(raw) ?: return raw.orEmpty().ifBlank { "—" }
        return dayMonthTimeFmt.format(instant.atZone(ZoneId.systemDefault()))
    }

    fun daysUntil(raw: String?): Int? {
        val instant = parseInstant(raw) ?: return null
        val today = LocalDate.now()
        val target = instant.atZone(ZoneId.systemDefault()).toLocalDate()
        return ChronoUnit.DAYS.between(today, target).toInt()
    }
}
