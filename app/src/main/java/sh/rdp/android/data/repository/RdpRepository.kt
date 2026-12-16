package sh.rdp.android.data.repository

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import sh.rdp.android.data.api.RdpApiClient
import sh.rdp.android.data.model.BackupOverview
import sh.rdp.android.data.model.DistroOption
import sh.rdp.android.data.model.DnsRecord
import sh.rdp.android.data.model.Domain
import sh.rdp.android.data.model.FirewallRule
import sh.rdp.android.data.model.FirewallState
import sh.rdp.android.data.model.Invoice
import sh.rdp.android.data.model.IpChangeOptions
import sh.rdp.android.data.model.Ipv6EnableResult
import sh.rdp.android.data.model.MetricTimeframe
import sh.rdp.android.data.model.RegionChangeOptions
import sh.rdp.android.data.model.Server
import sh.rdp.android.data.model.ServerGraphs
import sh.rdp.android.data.model.Ticket
import sh.rdp.android.data.model.UpgradeOptions
import sh.rdp.android.data.model.UpgradePlanOption
import sh.rdp.android.data.storage.SecurePrefs

class RdpRepository(
    val prefs: SecurePrefs,
    private val api: RdpApiClient = RdpApiClient(apiKeyProvider = { prefs.apiKey }),
    private val demo: DemoDataProvider = DemoDataProvider()
) {
    @Volatile
    private var cachedPlans: Map<Int, UpgradePlanOption> = emptyMap()

    val isDemo: Boolean
        get() = prefs.isDemoMode

    suspend fun verifyAndSaveApiKey(key: String) {
        val trimmed = key.trim()
        api.verifyApiKey(trimmed)
        prefs.saveApiKey(trimmed)
        cachedPlans = emptyMap()
        demo.reset()
    }

    fun enableDemoMode() {
        cachedPlans = emptyMap()
        demo.reset()
        prefs.isDemoMode = true
    }

    fun resetDemo() {
        demo.reset()
    }

    fun signOut() {
        cachedPlans = emptyMap()
        prefs.clearAuth()
        demo.reset()
    }

    private suspend fun getPlansMap(): Map<Int, UpgradePlanOption> {
        val existing = cachedPlans
        if (existing.isNotEmpty()) return existing
        val fetched = try {
            api.getPlans().associateBy { it.id }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyMap()
        }
        if (fetched.isNotEmpty()) cachedPlans = fetched
        return fetched
    }

    private fun enrichWithPlan(server: Server, plans: Map<Int, UpgradePlanOption>): Server {
        val plan = server.planId?.let { plans[it] } ?: return server
        return server.copy(
            planName = server.planName.ifBlank { plan.name },
            vcpu = server.vcpu ?: plan.vcpu,
            ramMb = server.ramMb ?: plan.ramMb,
            diskGb = server.diskGb ?: plan.diskGb,
            monthlyPriceEur = server.monthlyPriceEur ?: plan.monthlyPriceEur
        )
    }

    private suspend fun tryRefreshServer(id: String): Server? {
        return try {
            getServer(id)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun getServers(): List<Server> {
        if (isDemo) return demo.getServers()
        return coroutineScope {
            val serversDef = async { api.getServers() }
            val plansDef = async { getPlansMap() }
            val servers = serversDef.await()
            val plans = plansDef.await()
            servers.map { enrichWithPlan(it, plans) }
        }
    }

    suspend fun getServer(id: String): Server {
        if (isDemo) return demo.getServer(id)
        return coroutineScope {
            val serverDef = async { api.getServer(id) }
            val plansDef = async { getPlansMap() }
            val ipv6Def = async {
                try {
                    api.getIpv6(id)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    null
                }
            }
            val rawServer = serverDef.await()
            val enriched = enrichWithPlan(rawServer, plansDef.await())
            val ipv6 = ipv6Def.await()
            if (enriched.ipv6Address.isNullOrBlank() && !ipv6.isNullOrBlank()) {
                enriched.copy(ipv6Address = ipv6)
            } else {
                enriched
            }
        }
    }

    suspend fun powerServer(id: String, state: String): Server? {
        return if (isDemo) {
            demo.powerServer(id, state)
        } else {
            api.powerServer(id, state)
            tryRefreshServer(id)
        }
    }

    suspend fun getServerGraphs(id: String, timeframe: MetricTimeframe): ServerGraphs =
        if (isDemo) demo.getServerGraphs(id, timeframe) else api.getServerGraphs(id, timeframe)

    suspend fun updateServerHostname(id: String, hostname: String): Server {
        return if (isDemo) demo.updateHostname(id, hostname) else {
            api.updateServerHostname(id, hostname)
            api.getServer(id)
        }
    }

    suspend fun updateServerRdns(id: String, rdns: String): Server {
        return if (isDemo) demo.updateRdns(id, rdns) else {
            api.updateServerRdns(id, rdns)
            api.getServer(id)
        }
    }

    suspend fun renewServer(id: String): Boolean =
        if (isDemo) true else api.renewServer(id)

    suspend fun resetServerPassword(id: String): String? =
        if (isDemo) demo.resetServerPassword(id) else api.resetServerPassword(id)

    // ---- REINSTALL, UPGRADE, MOVE, IP CHANGE, IPv6 ----

    suspend fun getDistros(): List<DistroOption> =
        if (isDemo) demo.getDistros() else api.getDistros()

    suspend fun reinstallServer(id: String, distroId: Int): Server? {
        return if (isDemo) demo.reinstallServer(id, distroId) else {
            api.reinstallServer(id, distroId)
            tryRefreshServer(id)
        }
    }

    suspend fun getUpgradeOptions(id: String): UpgradeOptions =
        if (isDemo) demo.getUpgradeOptions(id) else api.getUpgradeOptions(id)

    suspend fun upgradeServer(id: String, planId: Int): Server? {
        return if (isDemo) demo.upgradeServer(id, planId) else {
            api.upgradeServer(id, planId)
            tryRefreshServer(id)
        }
    }

    suspend fun getRegionChangeOptions(id: String): RegionChangeOptions =
        if (isDemo) demo.getRegionChangeOptions(id) else api.getRegionChangeOptions(id)

    suspend fun requestRegionChange(
        id: String,
        regionId: Int,
        method: String,
        distroId: Int? = null,
        sshKeyId: Int? = null
    ): Server? {
        return if (isDemo) demo.requestRegionChange(id, regionId, method) else {
            api.requestRegionChange(id, regionId, method, distroId, sshKeyId)
            tryRefreshServer(id)
        }
    }

    suspend fun getIpChangeOptions(id: String): IpChangeOptions =
        if (isDemo) demo.getIpChangeOptions(id) else api.getIpChangeOptions(id)

    suspend fun requestIpChange(id: String, subnet: String?): Server? {
        return if (isDemo) demo.requestIpChange(id, subnet) else {
            api.requestIpChange(id, subnet)
            tryRefreshServer(id)
        }
    }

    suspend fun enableIpv6(id: String): Ipv6EnableResult {
        return if (isDemo) {
            val srv = demo.enableIpv6(id)
            Ipv6EnableResult(server = srv, ipv6Address = srv.ipv6Address)
        } else {
            val addr = api.enableIpv6(id)
            val refreshed = tryRefreshServer(id)
            Ipv6EnableResult(
                server = refreshed,
                ipv6Address = refreshed?.ipv6Address ?: addr
            )
        }
    }

    // ---- FIREWALL ----

    suspend fun getFirewall(serverId: String): FirewallState =
        if (isDemo) demo.getFirewall(serverId) else api.getFirewall(serverId)

    suspend fun toggleFirewall(serverId: String, enable: Boolean): FirewallState {
        return if (isDemo) demo.toggleFirewall(serverId, enable) else {
            api.toggleFirewall(serverId, enable)
            api.getFirewall(serverId)
        }
    }

    suspend fun resetFirewall(serverId: String): FirewallState {
        return if (isDemo) demo.resetFirewall(serverId) else {
            api.resetFirewall(serverId)
            api.getFirewall(serverId)
        }
    }

    suspend fun createFirewallRule(serverId: String, rule: FirewallRule): FirewallState {
        return if (isDemo) demo.createFirewallRule(serverId, rule) else {
            api.createFirewallRule(serverId, rule)
            api.getFirewall(serverId)
        }
    }

    suspend fun deleteFirewallRule(serverId: String, pos: Int): FirewallState {
        return if (isDemo) demo.deleteFirewallRule(serverId, pos) else {
            api.deleteFirewallRule(serverId, pos)
            api.getFirewall(serverId)
        }
    }

    // ---- BACKUPS ----

    suspend fun getBackups(serverId: String): BackupOverview =
        if (isDemo) demo.getBackups(serverId) else api.getBackups(serverId)

    suspend fun enableBackups(serverId: String): BackupOverview {
        return if (isDemo) demo.enableBackups(serverId) else {
            api.enableBackups(serverId)
            api.getBackups(serverId)
        }
    }

    suspend fun disableBackups(serverId: String): BackupOverview {
        return if (isDemo) demo.disableBackups(serverId) else {
            api.disableBackups(serverId)
            api.getBackups(serverId)
        }
    }

    suspend fun updateBackupSchedule(serverId: String, hourUtc: Int, retention: Int): BackupOverview {
        return if (isDemo) demo.updateBackupSchedule(serverId, hourUtc, retention) else {
            api.updateBackupSchedule(serverId, hourUtc, retention)
            api.getBackups(serverId)
        }
    }

    suspend fun createManualBackup(serverId: String): BackupOverview {
        return if (isDemo) demo.createManualBackup(serverId) else {
            api.createManualBackup(serverId)
            api.getBackups(serverId)
        }
    }

    suspend fun restoreBackup(serverId: String, backupId: String): Boolean {
        return if (isDemo) true else api.restoreBackup(serverId, backupId)
    }

    suspend fun downloadBackup(serverId: String, backupId: String): String? {
        return if (isDemo) "https://rdp.sh/dashboard/servers/$serverId" else api.downloadBackup(serverId, backupId)
    }

    suspend fun deleteBackup(serverId: String, backupId: String): BackupOverview {
        return if (isDemo) demo.deleteBackup(serverId, backupId) else {
            api.deleteBackup(serverId, backupId)
            api.getBackups(serverId)
        }
    }

    suspend fun addBackupSlot(serverId: String): BackupOverview {
        return if (isDemo) demo.addBackupSlot(serverId) else {
            api.addBackupSlot(serverId)
            api.getBackups(serverId)
        }
    }

    suspend fun removeBackupSlot(serverId: String): BackupOverview {
        return if (isDemo) demo.removeBackupSlot(serverId) else {
            api.removeBackupSlot(serverId)
            api.getBackups(serverId)
        }
    }

    // ---- DOMAINS & DNS ----

    suspend fun getDomains(): List<Domain> =
        if (isDemo) demo.getDomains() else api.getDomains()

    suspend fun getDomain(id: String): Domain =
        if (isDemo) demo.getDomain(id) else api.getDomain(id)

    suspend fun updateDomainSettings(
        domain: Domain,
        autoRenew: Boolean,
        whoisPrivacy: Boolean,
        lockStatus: Boolean
    ): Domain {
        val target = domain.id.ifBlank { domain.domainName }
        return if (isDemo) {
            demo.updateDomainSettings(target, autoRenew, whoisPrivacy, lockStatus)
        } else {
            api.updateDomainSettings(target, autoRenew, whoisPrivacy, lockStatus)
                ?: domain.copy(autoRenew = autoRenew, whoisPrivacy = whoisPrivacy, lockStatus = lockStatus)
        }
    }

    suspend fun updateDomainNameservers(domain: Domain, nameservers: List<String>): Domain {
        val target = domain.id.ifBlank { domain.domainName }
        return if (isDemo) {
            demo.updateNameservers(target, nameservers)
        } else {
            api.updateDomainNameservers(target, nameservers)
            domain.copy(
                nameservers = nameservers,
                useRdpNameservers = nameservers.any { it.contains("rdp.sh", ignoreCase = true) }
            )
        }
    }

    suspend fun renewDomain(domain: Domain): Boolean {
        val target = domain.id.ifBlank { domain.domainName }
        return if (isDemo) true else api.renewDomain(target)
    }

    suspend fun getDomainAuthCode(domain: Domain): String {
        val target = domain.id.ifBlank { domain.domainName }
        return if (isDemo) "EPP-ACME-${(100000..999999).random()}" else api.getDomainAuthCode(target)
    }

    suspend fun getDnsRecords(domainId: String): List<DnsRecord> =
        if (isDemo) demo.getDnsRecords(domainId) else api.getDnsRecords(domainId)

    suspend fun createDnsRecord(domainId: String, record: DnsRecord): DnsRecord =
        if (isDemo) demo.addDnsRecord(domainId, record) else api.createDnsRecord(domainId, record)

    suspend fun updateDnsRecord(domainId: String, recordId: String, record: DnsRecord): DnsRecord =
        if (isDemo) demo.updateDnsRecord(domainId, recordId, record) else api.updateDnsRecord(domainId, recordId, record)

    suspend fun deleteDnsRecord(domainId: String, recordId: String) {
        if (isDemo) demo.deleteDnsRecord(domainId, recordId) else api.deleteDnsRecord(domainId, recordId)
    }

    // ---- TICKETS ----

    suspend fun getTickets(): List<Ticket> =
        if (isDemo) demo.getTickets() else api.getTickets()

    suspend fun getTicket(id: String): Ticket =
        if (isDemo) demo.getTicket(id) else api.getTicket(id)

    suspend fun createTicket(
        title: String,
        message: String,
        priority: String,
        serverId: String?
    ): Ticket = if (isDemo) {
        demo.createTicket(title, message, priority, serverId)
    } else {
        api.createTicket(title, message, priority, serverId)
    }

    suspend fun replyTicket(id: String, message: String): Ticket {
        return if (isDemo) {
            demo.replyTicket(id, message)
        } else {
            api.replyTicket(id, message)
            api.getTicket(id)
        }
    }

    suspend fun closeTicket(id: String): Ticket {
        return if (isDemo) {
            demo.closeTicket(id)
        } else {
            api.closeTicket(id)
            api.getTicket(id)
        }
    }

    // ---- BILLING ----

    suspend fun getBalance(): String =
        if (isDemo) demo.getBalance() else api.getBalance()

    suspend fun getInvoices(): List<Invoice> =
        if (isDemo) demo.getInvoices() else api.getInvoices()
}
