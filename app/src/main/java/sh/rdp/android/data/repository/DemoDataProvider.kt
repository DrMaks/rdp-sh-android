package sh.rdp.android.data.repository

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import sh.rdp.android.data.api.RdpApiException
import sh.rdp.android.data.model.BackupOverview
import sh.rdp.android.data.model.DateFormatting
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
import java.time.Instant
import java.util.Locale
import kotlin.math.sin

class DemoDataProvider {

    private class DemoState(
        val servers: MutableList<Server>,
        val firewallByServer: MutableMap<String, FirewallState>,
        val backupsByServer: MutableMap<String, BackupOverview>,
        val domains: MutableList<Domain>,
        val dnsByDomain: MutableMap<String, MutableList<DnsRecord>>,
        val tickets: MutableList<Ticket>,
        val invoices: List<Invoice>,
        var balanceValue: String
    ) {
        companion object {
            fun initial(): DemoState {
                val acmeExpiry = "2027-04-12T00:00:00Z"
                val cloudOpsExpiry = "2027-01-10T00:00:00Z"
                val acmeDays = DateFormatting.daysUntil(acmeExpiry)
                val cloudOpsDays = DateFormatting.daysUntil(cloudOpsExpiry)

                return DemoState(
                    servers = mutableListOf(
                        Server(
                            id = "4821",
                            hostname = "edge-01.acme.dev",
                            node = "NL-AMS-03",
                            rdns = "edge-01.acme.dev",
                            distro = "Ubuntu 24.04",
                            status = "running",
                            planId = 12,
                            planName = "Linux-10-1C-1M",
                            vcpu = 1,
                            ramMb = 1024,
                            diskGb = 10,
                            monthlyPriceEur = "3.60",
                            locationName = "Amsterdam, Netherlands",
                            software = "Docker",
                            softwareUrl = "https://rdp.sh/dashboard/servers/4821",
                            ipv6Address = "2a0b:4140:2::14",
                            createdAt = "2026-11-05T10:20:00Z",
                            ipAddress = "185.242.76.14",
                            expiryDate = "2027-02-14T10:20:00Z",
                            username = "root",
                            password = "rDp!89#Edge01Secure"
                        ),
                        Server(
                            id = "4822",
                            hostname = "db-primary.acme.dev",
                            node = "DE-FRA-01",
                            rdns = "db-primary.acme.dev",
                            distro = "Debian 12 Bookworm",
                            status = "running",
                            planId = 18,
                            planName = "Linux-40-4C-8M",
                            vcpu = 4,
                            ramMb = 8192,
                            diskGb = 80,
                            monthlyPriceEur = "18.90",
                            locationName = "Frankfurt, Germany",
                            software = "PostgreSQL",
                            ipv6Address = "2a0b:4140:4::29",
                            createdAt = "2025-10-02T08:15:00Z",
                            ipAddress = "185.242.76.29",
                            expiryDate = "2027-03-02T08:15:00Z",
                            username = "root",
                            password = "Pg!DbPrimary9921"
                        ),
                        Server(
                            id = "4823",
                            hostname = "win-build",
                            node = "US-NYC-02",
                            rdns = "win-build.acme.dev",
                            distro = "Windows Server 2025",
                            status = "stopped",
                            planId = 24,
                            planName = "Win-60-4C-8M",
                            vcpu = 4,
                            ramMb = 8192,
                            diskGb = 60,
                            monthlyPriceEur = "24.00",
                            locationName = "New York, USA",
                            createdAt = "2025-11-11T14:40:00Z",
                            ipAddress = "91.208.184.77",
                            expiryDate = "2027-01-11T14:40:00Z",
                            username = "Administrator",
                            password = "Win2025#BuildRunner!"
                        ),
                        Server(
                            id = "4824",
                            hostname = "cache-eu.acme.dev",
                            node = "NL-AMS-01",
                            rdns = "cache-eu.acme.dev",
                            distro = "Ubuntu 24.04",
                            status = "running",
                            planId = 10,
                            planName = "Linux-20-2C-2M",
                            vcpu = 2,
                            ramMb = 2048,
                            diskGb = 20,
                            monthlyPriceEur = "6.50",
                            locationName = "Amsterdam, Netherlands",
                            software = "Docker",
                            createdAt = "2025-08-22T09:00:00Z",
                            ipAddress = "185.242.77.103",
                            expiryDate = "2027-02-22T09:00:00Z",
                            username = "root",
                            password = "Redis#CacheEu441"
                        ),
                        Server(
                            id = "4825",
                            hostname = "worker-03",
                            node = "PL-WAW-01",
                            rdns = "worker-03.acme.dev",
                            distro = "Ubuntu 24.04",
                            status = "installing",
                            planId = 12,
                            planName = "Linux-10-1C-1M",
                            vcpu = 1,
                            ramMb = 1024,
                            diskGb = 10,
                            monthlyPriceEur = "3.60",
                            locationName = "Warsaw, Poland",
                            createdAt = "2026-12-15T11:00:00Z",
                            ipAddress = "45.132.19.208",
                            expiryDate = "2027-01-15T11:00:00Z",
                            username = "root",
                            password = "Pending...",
                            installation = InstallationInfo(
                                status = "in_progress",
                                step = "configuring_network",
                                message = "Applying cloud-init and network configuration..."
                            )
                        ),
                        Server(
                            id = "4826",
                            hostname = "staging",
                            node = "FR-PAR-02",
                            rdns = "staging.acme.dev",
                            distro = "Windows Server 2022",
                            status = "stopped",
                            planId = 14,
                            planName = "Win-40-2C-4M",
                            vcpu = 2,
                            ramMb = 4096,
                            diskGb = 40,
                            monthlyPriceEur = "14.50",
                            locationName = "Paris, France",
                            createdAt = "2026-01-05T16:30:00Z",
                            ipAddress = "195.201.44.12",
                            expiryDate = "2027-01-05T16:30:00Z",
                            username = "Administrator",
                            password = "Stage#Win2022Pass"
                        )
                    ),
                    firewallByServer = mutableMapOf(
                        "4821" to FirewallState(
                            enabled = true,
                            canDisable = true,
                            rules = listOf(
                                FirewallRule(1, "in", "ACCEPT", "tcp", "22", comment = "Allow SSH"),
                                FirewallRule(2, "in", "ACCEPT", "tcp", "80,443", comment = "Allow HTTP/HTTPS"),
                                FirewallRule(3, "in", "ACCEPT", "icmp", comment = "Allow Ping")
                            )
                        )
                    ),
                    backupsByServer = mutableMapOf(
                        "4821" to BackupOverview(
                            enabled = true,
                            freeSlots = 1,
                            paidSlots = 1,
                            totalSlots = 2,
                            maxPaidSlots = 5,
                            scheduleHourUtc = 3,
                            retention = 2,
                            slotPriceEur = "1.50",
                            backups = listOf(
                                ServerBackup(
                                    id = "bk-9012",
                                    status = "completed",
                                    sizeBytes = 2_415_919_104L,
                                    createdAt = "2026-12-16T03:04:12Z",
                                    type = "scheduled"
                                ),
                                ServerBackup(
                                    id = "bk-8980",
                                    status = "completed",
                                    sizeBytes = 2_382_110_720L,
                                    createdAt = "2026-12-15T03:03:49Z",
                                    type = "manual"
                                )
                            )
                        )
                    ),
                    domains = mutableListOf(
                        Domain(
                            id = "901",
                            domainName = "acme.dev",
                            status = "active",
                            provider = "Openprovider",
                            autoRenew = true,
                            whoisPrivacy = true,
                            lockStatus = true,
                            useRdpNameservers = true,
                            nameservers = listOf("ns1.rdp.sh", "ns2.rdp.sh"),
                            registrationDate = "2024-08-12T00:00:00Z",
                            expiryDate = acmeExpiry,
                            daysUntilExpiry = acmeDays,
                            isExpiringSoon = acmeDays != null && acmeDays <= 30,
                            dnsRecordsCount = 7
                        ),
                        Domain(
                            id = "902",
                            domainName = "cloud-ops.io",
                            status = "active",
                            provider = "Openprovider",
                            autoRenew = true,
                            whoisPrivacy = true,
                            lockStatus = false,
                            useRdpNameservers = true,
                            nameservers = listOf("ns1.rdp.sh", "ns2.rdp.sh"),
                            registrationDate = "2025-01-10T00:00:00Z",
                            expiryDate = cloudOpsExpiry,
                            daysUntilExpiry = cloudOpsDays,
                            isExpiringSoon = cloudOpsDays != null && cloudOpsDays <= 30,
                            dnsRecordsCount = 4
                        )
                    ),
                    dnsByDomain = mutableMapOf(
                        "901" to mutableListOf(
                            DnsRecord("1", "@", "A", "185.242.76.14", 3600),
                            DnsRecord("2", "www", "CNAME", "acme.dev", 3600),
                            DnsRecord("3", "api", "A", "185.242.76.14", 300),
                            DnsRecord("4", "db", "A", "185.242.76.29", 3600),
                            DnsRecord("5", "@", "MX", "mail.acme.dev", 3600, priority = 10),
                            DnsRecord("6", "@", "TXT", "v=spf1 include:_spf.rdp.sh ~all", 3600),
                            DnsRecord("7", "edge", "AAAA", "2a0b:4140:2::14", 3600)
                        ),
                        "902" to mutableListOf(
                            DnsRecord("10", "@", "A", "185.242.77.103", 3600),
                            DnsRecord("11", "www", "CNAME", "cloud-ops.io", 3600),
                            DnsRecord("12", "status", "A", "185.242.76.14", 600),
                            DnsRecord("13", "@", "TXT", "v=spf1 -all", 3600)
                        )
                    ),
                    tickets = mutableListOf(
                        Ticket(
                            id = "18420",
                            title = "Network latency spike on nl-ams-03",
                            status = "answered",
                            priority = "emergency",
                            serverId = "4821",
                            createdAt = "2026-07-25T10:29:00Z",
                            updatedAt = "2026-07-25T15:29:00Z",
                            messages = listOf(
                                TicketMessage(
                                    id = "m1",
                                    author = "You",
                                    isSupport = false,
                                    isOpening = true,
                                    body = "Latency to our Amsterdam edge node has been climbing since early this morning. Average RTT went from 12 ms to 180 ms with roughly 4% packet loss.",
                                    createdAt = "2026-07-25T10:29:00Z"
                                ),
                                TicketMessage(
                                    id = "m2",
                                    author = "Marijn",
                                    isSupport = true,
                                    isOpening = false,
                                    body = "Thanks for the report — we've reproduced it. Traceroute stalls at the third hop inside our Amsterdam edge.",
                                    createdAt = "2026-07-25T12:29:00Z"
                                ),
                                TicketMessage(
                                    id = "m3",
                                    author = "Marijn",
                                    isSupport = true,
                                    isOpening = false,
                                    body = "Confirmed a faulty transit link in AMS and shifted traffic to our secondary carrier. Please re-test and let us know.",
                                    createdAt = "2026-07-25T15:29:00Z"
                                )
                            )
                        ),
                        Ticket(
                            id = "18394",
                            title = "IPv6 /64 subnet allocation for db-primary",
                            status = "open",
                            priority = "normal",
                            serverId = "4822",
                            createdAt = "2026-07-22T09:10:00Z",
                            updatedAt = "2026-07-22T09:10:00Z",
                            messages = listOf(
                                TicketMessage(
                                    id = "m10",
                                    author = "You",
                                    isSupport = false,
                                    isOpening = true,
                                    body = "Could you please assign an additional /64 IPv6 subnet to server #4822 in Frankfurt?",
                                    createdAt = "2026-07-22T09:10:00Z"
                                )
                            )
                        ),
                        Ticket(
                            id = "18211",
                            title = "Custom ISO mount request (Windows Server 2025)",
                            status = "closed",
                            priority = "low",
                            serverId = "4823",
                            createdAt = "2026-07-10T14:00:00Z",
                            updatedAt = "2026-07-10T16:45:00Z",
                            messages = listOf(
                                TicketMessage(
                                    id = "m20",
                                    author = "You",
                                    isSupport = false,
                                    isOpening = true,
                                    body = "Please attach the latest Windows Server 2025 Eval ISO to win-build.",
                                    createdAt = "2026-07-10T14:00:00Z"
                                ),
                                TicketMessage(
                                    id = "m21",
                                    author = "Lukas",
                                    isSupport = true,
                                    isOpening = false,
                                    body = "Mounted and verified in boot order. Closing ticket per your confirmation.",
                                    createdAt = "2026-07-10T16:45:00Z"
                                )
                            )
                        )
                    ),
                    invoices = listOf(
                        Invoice("5012", "INV-2026-0842", "paid", "49.00", "9.31", "EUR", "2026-12-01T00:00:00Z", "2026-12-01T00:00:00Z"),
                        Invoice("4988", "INV-2026-0791", "paid", "29.00", "5.51", "EUR", "2026-11-15T00:00:00Z", "2026-11-15T00:00:00Z"),
                        Invoice("4910", "INV-2026-0710", "paid", "14.99", "2.85", "EUR", "2026-11-01T00:00:00Z", "2026-11-01T00:00:00Z")
                    ),
                    balanceValue = "142.50"
                )
            }
        }
    }

    private val mutex = Mutex()

    @Volatile
    private var state: DemoState = DemoState.initial()

    private val distros = listOf(
        DistroOption(101, "Ubuntu 24.04 LTS", "Ubuntu", false),
        DistroOption(102, "Ubuntu 25.04", "Ubuntu", false),
        DistroOption(103, "Debian 12 Bookworm", "Debian", false),
        DistroOption(104, "Debian 13 Trixie", "Debian", false),
        DistroOption(105, "AlmaLinux 9", "RHEL", false),
        DistroOption(106, "Rocky Linux 9", "RHEL", false),
        DistroOption(201, "Windows Server 2025", "Windows", true),
        DistroOption(202, "Windows Server 2022", "Windows", true)
    )

    fun reset() {
        state = DemoState.initial()
    }

    private fun DemoState.requireServerIndex(id: String): Int {
        val idx = servers.indexOfFirst { it.id == id }
        if (idx < 0) throw RdpApiException(404, "Server #$id not found.")
        return idx
    }

    private fun DemoState.requireDomainIndex(id: String): Int {
        val idx = domains.indexOfFirst { it.id == id || it.domainName == id }
        if (idx < 0) throw RdpApiException(404, "Domain $id not found.")
        return idx
    }

    private fun DemoState.requireTicketIndex(id: String): Int {
        val idx = tickets.indexOfFirst { it.id == id }
        if (idx < 0) throw RdpApiException(404, "Ticket #$id not found.")
        return idx
    }

    suspend fun getServers(): List<Server> {
        delay(220)
        return mutex.withLock { state.servers.toList() }
    }

    suspend fun getServer(id: String): Server {
        delay(160)
        return mutex.withLock {
            val s = state
            s.servers[s.requireServerIndex(id)]
        }
    }

    suspend fun powerServer(id: String, powerState: String): Server {
        delay(450)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            val nextStatus = when (powerState.lowercase(Locale.US)) {
                "start", "restart", "reboot" -> "running"
                "stop", "shutdown" -> "stopped"
                else -> s.servers[idx].status
            }
            s.servers[idx] = s.servers[idx].copy(status = nextStatus)
            s.servers[idx]
        }
    }

    suspend fun resetServerPassword(id: String): String {
        delay(300)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            val nextPass = "NewPass!${(1000..9999).random()}Rdp"
            s.servers[idx] = s.servers[idx].copy(password = nextPass)
            nextPass
        }
    }

    suspend fun getServerGraphs(id: String, timeframe: MetricTimeframe): ServerGraphs {
        delay(180)
        val seed = (id.hashCode() + timeframe.ordinal * 31).toFloat()
        val count = 32
        val now = Instant.now().epochSecond
        val step = when (timeframe) {
            MetricTimeframe.HOUR_1 -> 120L
            MetricTimeframe.HOURS_24 -> 2700L
            MetricTimeframe.DAYS_7 -> 18900L
            MetricTimeframe.DAYS_30 -> 81000L
        }
        val cpu = List(count) { i ->
            val x = i.toFloat()
            val v = 32f + 18f * sin((x + seed) * 0.55f) + 11f * sin((x * 1.3f) + seed * 0.2f)
            MetricPoint(now - (count - i) * step, v.coerceIn(8f, 88f))
        }
        val mem = List(count) { i ->
            val x = i.toFloat()
            val v = 54f + 8f * sin((x + seed) * 0.25f) + 4f * sin(x * 0.8f)
            MetricPoint(now - (count - i) * step, v.coerceIn(22f, 92f))
        }
        val netIn = List(count) { i ->
            val x = i.toFloat()
            val v = 18f + 14f * sin((x + seed) * 0.45f) + 7f * sin(x * 1.1f)
            MetricPoint(now - (count - i) * step, v.coerceIn(1.2f, 64f))
        }
        val netOut = List(count) { i ->
            val x = i.toFloat()
            val v = 12f + 10f * sin((x + seed) * 0.5f + 1.1f) + 5f * sin(x * 1.4f)
            MetricPoint(now - (count - i) * step, v.coerceIn(0.8f, 48f))
        }
        return ServerGraphs(timeframe, cpu, mem, netIn, netOut, netUnit = "MB/s")
    }

    suspend fun updateHostname(id: String, hostname: String): Server {
        delay(250)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            s.servers[idx] = s.servers[idx].copy(hostname = hostname.trim())
            s.servers[idx]
        }
    }

    suspend fun updateRdns(id: String, rdns: String): Server {
        delay(250)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            s.servers[idx] = s.servers[idx].copy(rdns = rdns.trim())
            s.servers[idx]
        }
    }

    // ---- DEMO REINSTALL / UPGRADE / MOVE / IP ----

    suspend fun getDistros(): List<DistroOption> {
        delay(160)
        return distros
    }

    suspend fun reinstallServer(id: String, distroId: Int): Server {
        delay(350)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            val distro = distros.firstOrNull { it.id == distroId }
                ?: throw RdpApiException(404, "Distro #$distroId not found.")
            s.servers[idx] = s.servers[idx].copy(
                distro = distro.name,
                status = "running",
                createdAt = Instant.now().toString()
            )
            s.servers[idx]
        }
    }

    private fun buildUpgradePlans(): List<UpgradePlanOption> = listOf(
        UpgradePlanOption(10, "Linux-20-2C-2M", 2, 2048, 20, "6.50", "2.90"),
        UpgradePlanOption(18, "Linux-40-4C-8M", 4, 8192, 80, "18.90", "15.30"),
        UpgradePlanOption(26, "Linux-80-6C-16M", 6, 16384, 160, "34.00", "30.40")
    )

    suspend fun getUpgradeOptions(id: String): UpgradeOptions {
        delay(180)
        return mutex.withLock {
            val s = state
            val srv = s.servers[s.requireServerIndex(id)]
            UpgradeOptions(
                canUpgrade = true,
                currentPlanName = srv.planName,
                plans = buildUpgradePlans()
            )
        }
    }

    suspend fun upgradeServer(id: String, planId: Int): Server {
        delay(350)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            val plan = buildUpgradePlans().firstOrNull { it.id == planId }
                ?: throw RdpApiException(404, "Upgrade plan #$planId not found.")
            s.servers[idx] = s.servers[idx].copy(
                planId = plan.id,
                planName = plan.name,
                vcpu = plan.vcpu,
                ramMb = plan.ramMb,
                diskGb = plan.diskGb,
                monthlyPriceEur = plan.monthlyPriceEur
            )
            s.servers[idx]
        }
    }

    private fun buildRegions(currentLocation: String): List<RegionOption> = listOf(
        RegionOption(1, "Amsterdam, Netherlands", "NL-AMS", "Netherlands", true, true, "2.50", currentLocation.contains("Amsterdam", true)),
        RegionOption(2, "Frankfurt, Germany", "DE-FRA", "Germany", true, true, "2.50", currentLocation.contains("Frankfurt", true)),
        RegionOption(3, "New York, USA", "US-NYC", "USA", true, true, "2.50", currentLocation.contains("New York", true)),
        RegionOption(4, "Warsaw, Poland", "PL-WAW", "Poland", true, true, "2.50", currentLocation.contains("Warsaw", true)),
        RegionOption(5, "Paris, France", "FR-PAR", "France", false, true, "2.50", currentLocation.contains("Paris", true))
    )

    suspend fun getRegionChangeOptions(id: String): RegionChangeOptions {
        delay(180)
        return mutex.withLock {
            val s = state
            val srv = s.servers[s.requireServerIndex(id)]
            RegionChangeOptions(
                canChange = true,
                priceEur = "2.50",
                regions = buildRegions(srv.formattedLocation)
            )
        }
    }

    suspend fun requestRegionChange(id: String, regionId: Int, method: String): Server {
        delay(400)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            val region = buildRegions(s.servers[idx].formattedLocation).firstOrNull { it.id == regionId }
                ?: throw RdpApiException(404, "Region #$regionId not found.")
            s.servers[idx] = s.servers[idx].copy(
                node = "${region.code}-01",
                locationName = region.name,
                ipAddress = "185.242.${(70..95).random()}.${(10..240).random()}"
            )
            s.servers[idx]
        }
    }

    suspend fun getIpChangeOptions(id: String): IpChangeOptions {
        delay(180)
        return mutex.withLock {
            val s = state
            val srv = s.servers[s.requireServerIndex(id)]
            IpChangeOptions(
                canChange = true,
                currentIp = srv.ipAddress,
                priceEur = "2.50",
                subnets = listOf(
                    SubnetOption("185.242.76.0/24", 18, isCurrent = true),
                    SubnetOption("185.242.77.0/24", 42, isCurrent = false),
                    SubnetOption("91.208.184.0/24", 11, isCurrent = false)
                )
            )
        }
    }

    suspend fun requestIpChange(id: String, subnet: String?): Server {
        delay(350)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            val prefix = subnet?.substringBeforeLast(".") ?: "185.242.77"
            s.servers[idx] = s.servers[idx].copy(ipAddress = "$prefix.${(12..245).random()}")
            s.servers[idx]
        }
    }

    suspend fun enableIpv6(id: String): Server {
        delay(250)
        return mutex.withLock {
            val s = state
            val idx = s.requireServerIndex(id)
            s.servers[idx] = s.servers[idx].copy(ipv6Address = "2a0b:4140:2::${(10..99).random()}")
            s.servers[idx]
        }
    }

    // ---- DEMO FIREWALL ----

    private fun DemoState.getOrInitFirewall(serverId: String): FirewallState {
        return firewallByServer.getOrPut(serverId) {
            FirewallState(
                enabled = true,
                canDisable = true,
                rules = listOf(
                    FirewallRule(1, "in", "ACCEPT", "tcp", "22", comment = "Allow SSH"),
                    FirewallRule(2, "in", "ACCEPT", "tcp", "443", comment = "Allow HTTPS")
                )
            )
        }
    }

    suspend fun getFirewall(serverId: String): FirewallState {
        delay(180)
        return mutex.withLock { state.getOrInitFirewall(serverId) }
    }

    suspend fun toggleFirewall(serverId: String, enable: Boolean): FirewallState {
        delay(220)
        return mutex.withLock {
            val s = state
            val next = s.getOrInitFirewall(serverId).copy(enabled = enable)
            s.firewallByServer[serverId] = next
            next
        }
    }

    suspend fun resetFirewall(serverId: String): FirewallState {
        delay(260)
        return mutex.withLock {
            val s = state
            val next = FirewallState(
                enabled = true,
                canDisable = true,
                rules = listOf(
                    FirewallRule(1, "in", "ACCEPT", "tcp", "22", comment = "Default SSH")
                )
            )
            s.firewallByServer[serverId] = next
            next
        }
    }

    suspend fun createFirewallRule(serverId: String, rule: FirewallRule): FirewallState {
        delay(220)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitFirewall(serverId)
            val nextPos = (cur.rules.maxOfOrNull { it.pos } ?: 0) + 1
            val next = cur.copy(rules = cur.rules + rule.copy(pos = nextPos))
            s.firewallByServer[serverId] = next
            next
        }
    }

    suspend fun deleteFirewallRule(serverId: String, pos: Int): FirewallState {
        delay(200)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitFirewall(serverId)
            val next = cur.copy(rules = cur.rules.filterNot { it.pos == pos })
            s.firewallByServer[serverId] = next
            next
        }
    }

    // ---- DEMO BACKUPS ----

    private fun DemoState.getOrInitBackups(serverId: String): BackupOverview {
        return backupsByServer.getOrPut(serverId) {
            BackupOverview(
                enabled = false,
                freeSlots = 1,
                paidSlots = 0,
                totalSlots = 1,
                maxPaidSlots = 5,
                scheduleHourUtc = 3,
                retention = 1,
                slotPriceEur = "1.50",
                backups = emptyList()
            )
        }
    }

    suspend fun getBackups(serverId: String): BackupOverview {
        delay(180)
        return mutex.withLock { state.getOrInitBackups(serverId) }
    }

    suspend fun enableBackups(serverId: String): BackupOverview {
        delay(250)
        return mutex.withLock {
            val s = state
            val next = s.getOrInitBackups(serverId).copy(enabled = true)
            s.backupsByServer[serverId] = next
            next
        }
    }

    suspend fun disableBackups(serverId: String): BackupOverview {
        delay(250)
        return mutex.withLock {
            val s = state
            val next = s.getOrInitBackups(serverId).copy(enabled = false, backups = emptyList())
            s.backupsByServer[serverId] = next
            next
        }
    }

    suspend fun updateBackupSchedule(serverId: String, hourUtc: Int, retention: Int): BackupOverview {
        delay(220)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitBackups(serverId)
            val maxRet = cur.totalSlots.coerceAtLeast(1)
            val next = cur.copy(
                scheduleHourUtc = hourUtc.coerceIn(0, 23),
                retention = retention.coerceIn(1, maxRet)
            )
            s.backupsByServer[serverId] = next
            next
        }
    }

    suspend fun createManualBackup(serverId: String): BackupOverview {
        delay(350)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitBackups(serverId)
            val newBackup = ServerBackup(
                id = "bk-${(1000..9999).random()}",
                status = "completed",
                sizeBytes = 2_450_000_000L,
                createdAt = Instant.now().toString(),
                type = "manual"
            )
            val next = cur.copy(enabled = true, backups = listOf(newBackup) + cur.backups)
            s.backupsByServer[serverId] = next
            next
        }
    }

    suspend fun deleteBackup(serverId: String, backupId: String): BackupOverview {
        delay(220)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitBackups(serverId)
            val next = cur.copy(backups = cur.backups.filterNot { it.id == backupId })
            s.backupsByServer[serverId] = next
            next
        }
    }

    suspend fun addBackupSlot(serverId: String): BackupOverview {
        delay(250)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitBackups(serverId)
            val paid = (cur.paidSlots + 1).coerceAtMost(cur.maxPaidSlots)
            val next = cur.copy(paidSlots = paid, totalSlots = cur.freeSlots + paid)
            s.backupsByServer[serverId] = next
            next
        }
    }

    suspend fun removeBackupSlot(serverId: String): BackupOverview {
        delay(250)
        return mutex.withLock {
            val s = state
            val cur = s.getOrInitBackups(serverId)
            val paid = (cur.paidSlots - 1).coerceAtLeast(0)
            val total = cur.freeSlots + paid
            val next = cur.copy(
                paidSlots = paid,
                totalSlots = total,
                retention = cur.retention.coerceAtMost(total.coerceAtLeast(1))
            )
            s.backupsByServer[serverId] = next
            next
        }
    }

    // ---- DOMAINS & TICKETS & BILLING ----

    suspend fun getDomains(): List<Domain> {
        delay(200)
        return mutex.withLock {
            val s = state
            s.domains.map { d ->
                d.copy(dnsRecordsCount = s.dnsByDomain[d.id]?.size ?: d.dnsRecordsCount)
            }
        }
    }

    suspend fun getDomain(id: String): Domain {
        delay(150)
        return mutex.withLock {
            val s = state
            val d = s.domains[s.requireDomainIndex(id)]
            d.copy(dnsRecordsCount = s.dnsByDomain[d.id]?.size ?: d.dnsRecordsCount)
        }
    }

    suspend fun updateDomainSettings(
        id: String,
        autoRenew: Boolean,
        whoisPrivacy: Boolean,
        lockStatus: Boolean
    ): Domain {
        delay(200)
        return mutex.withLock {
            val s = state
            val idx = s.requireDomainIndex(id)
            s.domains[idx] = s.domains[idx].copy(
                autoRenew = autoRenew,
                whoisPrivacy = whoisPrivacy,
                lockStatus = lockStatus
            )
            s.domains[idx]
        }
    }

    suspend fun updateNameservers(id: String, ns: List<String>): Domain {
        delay(250)
        return mutex.withLock {
            val s = state
            val idx = s.requireDomainIndex(id)
            s.domains[idx] = s.domains[idx].copy(
                nameservers = ns,
                useRdpNameservers = ns.any { it.contains("rdp.sh", ignoreCase = true) }
            )
            s.domains[idx]
        }
    }

    suspend fun getDnsRecords(domainId: String): List<DnsRecord> {
        delay(160)
        return mutex.withLock { state.dnsByDomain[domainId]?.toList() ?: emptyList() }
    }

    suspend fun addDnsRecord(domainId: String, record: DnsRecord): DnsRecord {
        delay(220)
        return mutex.withLock {
            val list = state.dnsByDomain.getOrPut(domainId) { mutableListOf() }
            val created = record.copy(id = (System.currentTimeMillis() % 100000).toString())
            list.add(created)
            created
        }
    }

    suspend fun updateDnsRecord(domainId: String, recordId: String, record: DnsRecord): DnsRecord {
        delay(220)
        return mutex.withLock {
            val list = state.dnsByDomain.getOrPut(domainId) { mutableListOf() }
            val idx = list.indexOfFirst { it.id == recordId }
            val updated = record.copy(id = recordId)
            if (idx >= 0) list[idx] = updated else list.add(updated)
            updated
        }
    }

    suspend fun deleteDnsRecord(domainId: String, recordId: String) {
        delay(200)
        mutex.withLock {
            state.dnsByDomain[domainId]?.removeAll { it.id == recordId }
        }
    }

    suspend fun getTickets(): List<Ticket> {
        delay(200)
        return mutex.withLock { state.tickets.toList() }
    }

    suspend fun getTicket(id: String): Ticket {
        delay(150)
        return mutex.withLock {
            val s = state
            s.tickets[s.requireTicketIndex(id)]
        }
    }

    suspend fun createTicket(
        title: String,
        message: String,
        priority: String,
        serverId: String?
    ): Ticket {
        delay(280)
        return mutex.withLock {
            val s = state
            val nowIso = Instant.now().toString()
            val newId = (18500 + s.tickets.size + 1).toString()
            val created = Ticket(
                id = newId,
                title = title.trim(),
                status = "open",
                priority = priority.lowercase(Locale.US),
                serverId = serverId,
                createdAt = nowIso,
                updatedAt = nowIso,
                messages = listOf(
                    TicketMessage(
                        id = "open_$newId",
                        author = "You",
                        isSupport = false,
                        isOpening = true,
                        body = message.trim(),
                        createdAt = nowIso
                    )
                )
            )
            s.tickets.add(0, created)
            created
        }
    }

    suspend fun replyTicket(id: String, message: String): Ticket {
        delay(300)
        return mutex.withLock {
            val s = state
            val idx = s.requireTicketIndex(id)
            val nowIso = Instant.now().toString()
            val msg = TicketMessage(
                id = "u_${System.currentTimeMillis()}",
                author = "You",
                isSupport = false,
                isOpening = false,
                body = message.trim(),
                createdAt = nowIso
            )
            s.tickets[idx] = s.tickets[idx].copy(
                status = "open",
                updatedAt = nowIso,
                messages = s.tickets[idx].messages + msg
            )
            s.tickets[idx]
        }
    }

    suspend fun closeTicket(id: String): Ticket {
        delay(250)
        return mutex.withLock {
            val s = state
            val idx = s.requireTicketIndex(id)
            s.tickets[idx] = s.tickets[idx].copy(
                status = "closed",
                updatedAt = Instant.now().toString()
            )
            s.tickets[idx]
        }
    }

    suspend fun getBalance(): String {
        delay(140)
        return mutex.withLock { state.balanceValue }
    }

    suspend fun getInvoices(): List<Invoice> {
        delay(160)
        return mutex.withLock { state.invoices.toList() }
    }
}
