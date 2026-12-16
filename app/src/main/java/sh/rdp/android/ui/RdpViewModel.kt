package sh.rdp.android.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import sh.rdp.android.data.api.RdpApiException
import sh.rdp.android.data.model.BackupOverview
import sh.rdp.android.data.model.DistroOption
import sh.rdp.android.data.model.DnsRecord
import sh.rdp.android.data.model.Domain
import sh.rdp.android.data.model.FirewallRule
import sh.rdp.android.data.model.FirewallState
import sh.rdp.android.data.model.Invoice
import sh.rdp.android.data.model.IpChangeOptions
import sh.rdp.android.data.model.MetricKind
import sh.rdp.android.data.model.MetricTimeframe
import sh.rdp.android.data.model.RegionChangeOptions
import sh.rdp.android.data.model.Server
import sh.rdp.android.data.model.ServerGraphs
import sh.rdp.android.data.model.Ticket
import sh.rdp.android.data.model.UpgradeOptions
import sh.rdp.android.data.repository.RdpRepository
import sh.rdp.android.data.storage.SecurePrefs
import sh.rdp.android.ui.components.RdpTab
import java.util.Locale

enum class ServerFilter { ALL, RUNNING, STOPPED, INSTALLING }
enum class DomainFilter { ALL, ACTIVE, EXPIRING }
enum class TicketFilter { ALL, OPEN, ANSWERED, CLOSED }

data class ToastEvent(
    val id: Long,
    val message: String
)

data class TicketWebFallbackDraft(
    val title: String,
    val message: String,
    val reason: String
)

sealed interface DetailRoute {
    data class Server(val id: String) : DetailRoute
    data class ServerBackups(val id: String) : DetailRoute
    data class ServerFirewall(val id: String) : DetailRoute
    data class Domain(val id: String) : DetailRoute
    data class Ticket(val id: String) : DetailRoute

    fun encode(): String = when (this) {
        is Server -> "server:$id"
        is ServerBackups -> "backups:$id"
        is ServerFirewall -> "firewall:$id"
        is Domain -> "domain:$id"
        is Ticket -> "ticket:$id"
    }

    companion object {
        fun decode(raw: String): DetailRoute? {
            val sep = raw.indexOf(':')
            if (sep <= 0 || sep >= raw.lastIndex) return null
            val kind = raw.substring(0, sep)
            val id = raw.substring(sep + 1)
            if (id.isBlank()) return null
            return when (kind) {
                "server" -> Server(id)
                "backups" -> ServerBackups(id)
                "firewall" -> ServerFirewall(id)
                "domain" -> Domain(id)
                "ticket" -> Ticket(id)
                else -> null
            }
        }
    }
}

data class RdpUiState(
    val isAuthenticated: Boolean = false,
    val isDemoMode: Boolean = false,
    val isVerifyingAuth: Boolean = false,
    val authError: String? = null,
    val apiKeyUpdatedNonce: Long = 0L,

    // Navigation (persisted in SavedStateHandle)
    val selectedTab: RdpTab = RdpTab.HOME,
    val detailStack: List<DetailRoute> = emptyList(),
    val pendingNavigationEvent: DetailRoute? = null,

    // Global loading & error state
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val serversError: String? = null,
    val domainsError: String? = null,
    val ticketsError: String? = null,
    val billingError: String? = null,
    val toastEvent: ToastEvent? = null,

    // Fleet & Resources
    val servers: List<Server> = emptyList(),
    val domains: List<Domain> = emptyList(),
    val tickets: List<Ticket> = emptyList(),
    val balance: String = "0.00",
    val invoices: List<Invoice> = emptyList(),

    // Filters
    val serverSearch: String = "",
    val serverFilter: ServerFilter = ServerFilter.ALL,
    val domainSearch: String = "",
    val domainFilter: DomainFilter = DomainFilter.ALL,
    val ticketFilter: TicketFilter = TicketFilter.ALL,

    // Server Detail
    val activeServer: Server? = null,
    val isLoadingServerDetail: Boolean = false,
    val serverDetailError: String? = null,
    val isPowerBusy: Boolean = false,
    val selectedTimeframe: MetricTimeframe = MetricTimeframe.HOUR_1,
    val selectedMetric: MetricKind = MetricKind.CPU,
    val serverGraphs: ServerGraphs? = null,
    val isLoadingGraphs: Boolean = false,
    val graphsError: String? = null,

    // Server Advanced Options (Reinstall, Upgrade, Move, IP Change)
    val distros: List<DistroOption> = emptyList(),
    val isLoadingDistros: Boolean = false,
    val upgradeOptions: UpgradeOptions? = null,
    val isLoadingUpgrade: Boolean = false,
    val regionChangeOptions: RegionChangeOptions? = null,
    val isLoadingRegionChange: Boolean = false,
    val ipChangeOptions: IpChangeOptions? = null,
    val isLoadingIpChange: Boolean = false,
    val isServerActionBusy: Boolean = false,

    // Server Firewall
    val firewallState: FirewallState? = null,
    val isLoadingFirewall: Boolean = false,
    val isFirewallBusy: Boolean = false,
    val firewallError: String? = null,

    // Server Backups
    val backupOverview: BackupOverview? = null,
    val isLoadingBackups: Boolean = false,
    val isBackupBusy: Boolean = false,
    val backupError: String? = null,
    val backupDownloadUrl: String? = null,

    // Domain Detail
    val activeDomain: Domain? = null,
    val dnsRecords: List<DnsRecord> = emptyList(),
    val isLoadingDomainDetail: Boolean = false,
    val domainDetailError: String? = null,
    val dnsError: String? = null,
    val isDomainActionBusy: Boolean = false,
    val authCodeDialogText: String? = null,

    // Ticket Detail & Creation
    val activeTicket: Ticket? = null,
    val isLoadingTicketDetail: Boolean = false,
    val ticketDetailError: String? = null,
    val isSendingReply: Boolean = false,
    val replySentNonce: Long = 0L,
    val isCreatingTicket: Boolean = false,
    val ticketWebFallback: TicketWebFallbackDraft? = null,

    // Preferences
    val hapticsEnabled: Boolean = true,
    val confirmDangerActions: Boolean = true,
    val autoRefreshEnabled: Boolean = true
) {
    val activeDetail: DetailRoute?
        get() = detailStack.lastOrNull()

    val toastMessage: String?
        get() = toastEvent?.message
}

class RdpViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    val prefs = SecurePrefs(application)
    private val repo = RdpRepository(prefs)

    private var nextToastId: Long = 1L
    private var lastAutoRefreshMs: Long = 0L
    private var lastConfirmedDomain: Domain? = null

    // Tracked cancellable jobs to prevent races and post-signOut state resurrection
    private var authJob: Job? = null
    private var refreshJob: Job? = null
    private var serverDetailJob: Job? = null
    private var graphsJob: Job? = null
    private var domainDetailJob: Job? = null
    private var domainSettingsJob: Job? = null
    private var ticketDetailJob: Job? = null
    private var firewallJob: Job? = null
    private var backupsJob: Job? = null
    private var upgradeOptionsJob: Job? = null
    private var regionOptionsJob: Job? = null
    private var ipOptionsJob: Job? = null
    private var distrosJob: Job? = null
    private var powerActionJob: Job? = null
    private var serverActionJob: Job? = null
    private var firewallActionJob: Job? = null
    private var backupActionJob: Job? = null
    private var domainActionJob: Job? = null
    private var ticketActionJob: Job? = null

    private val _uiState: MutableStateFlow<RdpUiState>
    val uiState: StateFlow<RdpUiState>

    init {
        val restoredTab = savedStateHandle.get<String>(KEY_SELECTED_TAB)
            ?.let { name -> RdpTab.entries.firstOrNull { it.name == name } }
            ?: RdpTab.HOME
        val restoredStack = savedStateHandle.get<List<String>>(KEY_DETAIL_STACK)
            ?.mapNotNull { DetailRoute.decode(it) }
            ?: emptyList()

        var storageInitError: String? = null
        val isAuth = runCatching { prefs.isAuthenticated }.getOrElse { err ->
            storageInitError = err.message ?: "Unable to initialize encrypted credential storage."
            false
        }
        val isDemo = if (storageInitError == null) runCatching { prefs.isDemoMode }.getOrDefault(false) else false
        val haptics = if (storageInitError == null) runCatching { prefs.hapticsEnabled }.getOrDefault(true) else true
        val confirmDanger = if (storageInitError == null) runCatching { prefs.confirmDangerActions }.getOrDefault(true) else true
        val autoRefresh = if (storageInitError == null) runCatching { prefs.autoRefreshEnabled }.getOrDefault(true) else true

        val effectiveStack = if (isAuth) restoredStack else emptyList()
        val effectiveTab = if (isAuth) restoredTab else RdpTab.HOME

        _uiState = MutableStateFlow(
            RdpUiState(
                isAuthenticated = isAuth,
                isDemoMode = isDemo,
                authError = storageInitError,
                selectedTab = effectiveTab,
                detailStack = effectiveStack,
                hapticsEnabled = haptics,
                confirmDangerActions = confirmDanger,
                autoRefreshEnabled = autoRefresh
            )
        )
        uiState = _uiState.asStateFlow()

        if (isAuth) {
            refreshAll(showInitialLoader = true)
            effectiveStack.lastOrNull()?.let { ensureRouteLoaded(it) }
        }
    }

    private inline fun <T> runSuspendCatching(block: () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        }

    private fun newToast(message: String): ToastEvent = ToastEvent(id = nextToastId++, message = message)

    private fun cancelAllJobs(includeAuth: Boolean = true) {
        if (includeAuth) {
            authJob?.cancel()
            authJob = null
        }
        refreshJob?.cancel(); refreshJob = null
        serverDetailJob?.cancel(); serverDetailJob = null
        graphsJob?.cancel(); graphsJob = null
        domainDetailJob?.cancel(); domainDetailJob = null
        domainSettingsJob?.cancel(); domainSettingsJob = null
        lastConfirmedDomain = null
        ticketDetailJob?.cancel(); ticketDetailJob = null
        firewallJob?.cancel(); firewallJob = null
        backupsJob?.cancel(); backupsJob = null
        upgradeOptionsJob?.cancel(); upgradeOptionsJob = null
        regionOptionsJob?.cancel(); regionOptionsJob = null
        ipOptionsJob?.cancel(); ipOptionsJob = null
        distrosJob?.cancel(); distrosJob = null
        powerActionJob?.cancel(); powerActionJob = null
        serverActionJob?.cancel(); serverActionJob = null
        firewallActionJob?.cancel(); firewallActionJob = null
        backupActionJob?.cancel(); backupActionJob = null
        domainActionJob?.cancel(); domainActionJob = null
        ticketActionJob?.cancel(); ticketActionJob = null
    }

    private fun persistNav(tab: RdpTab, stack: List<DetailRoute>) {
        savedStateHandle[KEY_SELECTED_TAB] = tab.name
        savedStateHandle[KEY_DETAIL_STACK] = ArrayList(stack.map { it.encode() })
    }

    private fun resetSessionUiState(
        isAuthenticated: Boolean,
        isDemoMode: Boolean,
        selectedTab: RdpTab,
        toastMessage: String? = null,
        incrementApiKeyNonce: Boolean = false
    ) {
        persistNav(selectedTab, emptyList())
        _uiState.update { st ->
            RdpUiState(
                isAuthenticated = isAuthenticated,
                isDemoMode = isDemoMode,
                apiKeyUpdatedNonce = if (incrementApiKeyNonce) st.apiKeyUpdatedNonce + 1L else st.apiKeyUpdatedNonce,
                selectedTab = selectedTab,
                detailStack = emptyList(),
                toastEvent = toastMessage?.let { newToast(it) },
                hapticsEnabled = st.hapticsEnabled,
                confirmDangerActions = st.confirmDangerActions,
                autoRefreshEnabled = st.autoRefreshEnabled
            )
        }
    }

    fun maskedApiKey(): String = runCatching { prefs.maskedApiKey() }.getOrElse { "Unavailable" }

    fun clearToast(id: Long? = null) {
        _uiState.update { st ->
            if (id == null || st.toastEvent?.id == id) st.copy(toastEvent = null) else st
        }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastEvent = newToast(message)) }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun clearAuthCodeDialog() {
        _uiState.update { it.copy(authCodeDialogText = null) }
    }

    fun clearTicketWebFallback() {
        _uiState.update { it.copy(ticketWebFallback = null) }
    }

    fun clearBackupDownloadUrl() {
        _uiState.update { it.copy(backupDownloadUrl = null) }
    }

    fun consumeNavigationEvent() {
        _uiState.update { it.copy(pendingNavigationEvent = null) }
    }

    // ---- NAVIGATION ----

    fun navigateToTab(tab: RdpTab) {
        _uiState.update { st ->
            persistNav(tab, st.detailStack)
            st.copy(selectedTab = tab)
        }
    }

    fun pushDetail(route: DetailRoute) {
        val current = _uiState.value
        if (!current.isAuthenticated) return
        if (current.detailStack.lastOrNull() == route) {
            ensureRouteLoaded(route)
            return
        }
        val nextStack = current.detailStack + route
        persistNav(current.selectedTab, nextStack)
        _uiState.update { it.copy(detailStack = nextStack) }
        loadForRoute(route)
    }

    fun popDetail() {
        val current = _uiState.value
        if (current.detailStack.isEmpty()) return
        val nextStack = current.detailStack.dropLast(1)
        persistNav(current.selectedTab, nextStack)
        _uiState.update { it.copy(detailStack = nextStack) }
        nextStack.lastOrNull()?.let { ensureRouteLoaded(it) }
    }

    fun clearBackstack() {
        val tab = _uiState.value.selectedTab
        persistNav(tab, emptyList())
        _uiState.update { it.copy(detailStack = emptyList(), pendingNavigationEvent = null) }
    }

    private fun loadForRoute(route: DetailRoute) {
        when (route) {
            is DetailRoute.Server -> openServer(route.id)
            is DetailRoute.ServerBackups -> {
                if (_uiState.value.activeServer?.id != route.id) {
                    openServer(route.id, loadGraphs = false)
                }
                openBackups(route.id)
            }
            is DetailRoute.ServerFirewall -> {
                if (_uiState.value.activeServer?.id != route.id) {
                    openServer(route.id, loadGraphs = false)
                }
                openFirewall(route.id)
            }
            is DetailRoute.Domain -> openDomain(route.id)
            is DetailRoute.Ticket -> openTicket(route.id)
        }
    }

    private fun ensureRouteLoaded(route: DetailRoute) {
        val st = _uiState.value
        when (route) {
            is DetailRoute.Server -> {
                if (st.activeServer?.id != route.id) openServer(route.id)
            }
            is DetailRoute.ServerBackups -> {
                if (st.activeServer?.id != route.id) openServer(route.id, loadGraphs = false)
                if (st.backupOverview == null && !st.isLoadingBackups) openBackups(route.id)
            }
            is DetailRoute.ServerFirewall -> {
                if (st.activeServer?.id != route.id) openServer(route.id, loadGraphs = false)
                if (st.firewallState == null && !st.isLoadingFirewall) openFirewall(route.id)
            }
            is DetailRoute.Domain -> {
                val cur = st.activeDomain
                if (cur == null || (cur.id != route.id && cur.domainName != route.id)) {
                    openDomain(route.id)
                }
            }
            is DetailRoute.Ticket -> {
                if (st.activeTicket?.id != route.id) openTicket(route.id)
            }
        }
    }

    // ---- LIFECYCLE AUTO-REFRESH ----

    fun onAppResumed() {
        val st = _uiState.value
        if (!st.isAuthenticated || !st.autoRefreshEnabled) return
        val now = System.currentTimeMillis()
        if (now - lastAutoRefreshMs < AUTO_REFRESH_COOLDOWN_MS) return
        lastAutoRefreshMs = now

        when (val detail = st.activeDetail) {
            is DetailRoute.Server -> {
                refreshActiveServer(detail.id)
                refreshAll(showInitialLoader = false, isAutoRefresh = true)
            }
            is DetailRoute.ServerBackups -> openBackups(detail.id)
            is DetailRoute.ServerFirewall -> openFirewall(detail.id)
            is DetailRoute.Domain -> openDomain(detail.id)
            is DetailRoute.Ticket -> openTicket(detail.id)
            null -> refreshAll(showInitialLoader = false, isAutoRefresh = true)
        }
    }

    // ---- AUTH ----

    fun connectWithApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(authError = "Please enter your RDP.sh API key.") }
            return
        }
        val wasAuthenticated = _uiState.value.isAuthenticated
        val currentTab = _uiState.value.selectedTab
        authJob?.cancel()
        authJob = viewModelScope.launch {
            _uiState.update { it.copy(isVerifyingAuth = true, authError = null) }
            runSuspendCatching { repo.verifyAndSaveApiKey(trimmed) }
                .onSuccess {
                    cancelAllJobs(includeAuth = false)
                    resetSessionUiState(
                        isAuthenticated = true,
                        isDemoMode = false,
                        selectedTab = if (wasAuthenticated) currentTab else RdpTab.HOME,
                        toastMessage = "Connected to RDP.sh",
                        incrementApiKeyNonce = true
                    )
                    refreshAll(showInitialLoader = true)
                }
                .onFailure { err ->
                    val msg = err.message ?: "Failed to verify API key"
                    _uiState.update { st ->
                        st.copy(
                            isVerifyingAuth = false,
                            authError = msg,
                            toastEvent = if (wasAuthenticated) newToast(msg) else st.toastEvent
                        )
                    }
                }
        }
    }

    fun enterDemoMode() {
        cancelAllJobs(includeAuth = true)
        val wasAuthenticated = _uiState.value.isAuthenticated
        val targetTab = if (wasAuthenticated) _uiState.value.selectedTab else RdpTab.HOME
        runCatching { repo.enableDemoMode() }
            .onSuccess {
                resetSessionUiState(
                    isAuthenticated = true,
                    isDemoMode = true,
                    selectedTab = targetTab,
                    toastMessage = "Demo Mode enabled"
                )
                refreshAll(showInitialLoader = true)
            }
            .onFailure { err ->
                val msg = err.message ?: "Unable to enable Demo Mode"
                _uiState.update { it.copy(authError = msg, toastEvent = newToast(msg)) }
            }
    }

    fun updateApiKeyFromSettings(newKey: String) {
        connectWithApiKey(newKey)
    }

    fun signOut() {
        cancelAllJobs(includeAuth = true)
        runCatching { repo.signOut() }
        resetSessionUiState(
            isAuthenticated = false,
            isDemoMode = false,
            selectedTab = RdpTab.HOME,
            toastMessage = "Signed out"
        )
    }

    // ---- GLOBAL REFRESH ----

    fun refreshAll(showInitialLoader: Boolean = false, isAutoRefresh: Boolean = false) {
        if (!_uiState.value.isAuthenticated) return
        lastAutoRefreshMs = System.currentTimeMillis()
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = showInitialLoader && it.servers.isEmpty(),
                    isRefreshing = !showInitialLoader && !isAutoRefresh,
                    errorMessage = null,
                    serversError = null,
                    domainsError = null,
                    ticketsError = null,
                    billingError = null
                )
            }
            val serversDef = async { runSuspendCatching { repo.getServers() } }
            val domainsDef = async { runSuspendCatching { repo.getDomains() } }
            val ticketsDef = async { runSuspendCatching { repo.getTickets() } }
            val balanceDef = async { runSuspendCatching { repo.getBalance() } }
            val invoicesDef = async { runSuspendCatching { repo.getInvoices() } }

            val serversRes = serversDef.await()
            val domainsRes = domainsDef.await()
            val ticketsRes = ticketsDef.await()
            val balanceRes = balanceDef.await()
            val invoicesRes = invoicesDef.await()

            val srvErr = serversRes.exceptionOrNull()?.message
            val domErr = domainsRes.exceptionOrNull()?.message
            val tktErr = ticketsRes.exceptionOrNull()?.message
            val billErr = balanceRes.exceptionOrNull()?.message ?: invoicesRes.exceptionOrNull()?.message
            val firstErr = srvErr ?: domErr ?: tktErr ?: billErr

            _uiState.update { state ->
                if (!state.isAuthenticated) return@update state
                val nextServers = serversRes.getOrElse { state.servers }
                val nextDomains = domainsRes.getOrElse { state.domains }
                val nextTickets = ticketsRes.getOrElse { state.tickets }
                val refreshedActiveServer = state.activeServer?.let { active ->
                    nextServers.firstOrNull { it.id == active.id } ?: active
                }
                val showErrorToast = !showInitialLoader && !isAutoRefresh && firstErr != null && state.servers.isNotEmpty()
                state.copy(
                    isLoading = false,
                    isRefreshing = false,
                    servers = nextServers,
                    domains = nextDomains,
                    tickets = nextTickets,
                    balance = balanceRes.getOrElse { state.balance },
                    invoices = invoicesRes.getOrElse { state.invoices },
                    activeServer = refreshedActiveServer,
                    errorMessage = firstErr,
                    serversError = srvErr,
                    domainsError = domErr,
                    ticketsError = tktErr,
                    billingError = billErr,
                    toastEvent = if (showErrorToast) newToast(firstErr) else state.toastEvent
                )
            }
        }
    }

    // ---- FILTERS ----

    fun setServerSearch(query: String) {
        _uiState.update { it.copy(serverSearch = query) }
    }

    fun setServerFilter(filter: ServerFilter) {
        _uiState.update { it.copy(serverFilter = filter) }
    }

    fun setDomainSearch(query: String) {
        _uiState.update { it.copy(domainSearch = query) }
    }

    fun setDomainFilter(filter: DomainFilter) {
        _uiState.update { it.copy(domainFilter = filter) }
    }

    fun setTicketFilter(filter: TicketFilter) {
        _uiState.update { it.copy(ticketFilter = filter) }
    }

    // ---- SERVER DETAIL & POWER ----

    fun openServer(serverId: String, loadGraphs: Boolean = true) {
        serverDetailJob?.cancel()
        graphsJob?.cancel()
        upgradeOptionsJob?.cancel()
        regionOptionsJob?.cancel()
        ipOptionsJob?.cancel()

        val cached = _uiState.value.servers.firstOrNull { it.id == serverId }
            ?: _uiState.value.activeServer?.takeIf { it.id == serverId }

        _uiState.update {
            it.copy(
                activeServer = cached,
                isLoadingServerDetail = true,
                serverDetailError = null,
                isLoadingGraphs = loadGraphs,
                graphsError = null,
                selectedTimeframe = MetricTimeframe.HOUR_1,
                selectedMetric = MetricKind.CPU,
                serverGraphs = null,
                firewallState = null,
                firewallError = null,
                backupOverview = null,
                backupError = null,
                backupDownloadUrl = null,
                upgradeOptions = null,
                regionChangeOptions = null,
                ipChangeOptions = null
            )
        }

        serverDetailJob = viewModelScope.launch {
            val detailRes = runSuspendCatching { repo.getServer(serverId) }
            _uiState.update { state ->
                if (!state.isAuthenticated) return@update state
                val isStillTarget = state.activeServer?.id == serverId || state.detailStack.any {
                    (it is DetailRoute.Server && it.id == serverId) ||
                        (it is DetailRoute.ServerBackups && it.id == serverId) ||
                        (it is DetailRoute.ServerFirewall && it.id == serverId)
                }
                if (!isStillTarget) return@update state
                val fetched = detailRes.getOrNull()
                val merged = fetched ?: state.activeServer
                state.copy(
                    activeServer = merged,
                    servers = if (fetched != null) {
                        if (state.servers.any { it.id == fetched.id }) {
                            state.servers.map { if (it.id == fetched.id) fetched else it }
                        } else {
                            state.servers + fetched
                        }
                    } else state.servers,
                    serverDetailError = detailRes.exceptionOrNull()?.message,
                    isLoadingServerDetail = false
                )
            }
        }

        if (loadGraphs) {
            fetchGraphsForServer(serverId, MetricTimeframe.HOUR_1)
        }
    }

    fun refreshActiveServer(serverIdOverride: String? = null) {
        val id = serverIdOverride ?: _uiState.value.activeServer?.id ?: return
        val tf = _uiState.value.selectedTimeframe
        serverDetailJob?.cancel()
        graphsJob?.cancel()

        _uiState.update {
            it.copy(
                isLoadingServerDetail = true,
                serverDetailError = null,
                isLoadingGraphs = true,
                graphsError = null
            )
        }

        serverDetailJob = viewModelScope.launch {
            val detailDef = async { runSuspendCatching { repo.getServer(id) } }
            val graphsDef = async { runSuspendCatching { repo.getServerGraphs(id, tf) } }

            val detailRes = detailDef.await()
            val graphsRes = graphsDef.await()

            _uiState.update { state ->
                if (!state.isAuthenticated) return@update state
                val stillActive = state.activeServer?.id == id ||
                    (state.activeDetail as? DetailRoute.Server)?.id == id
                if (!stillActive) return@update state

                val fetched = detailRes.getOrNull()
                val merged = fetched ?: state.activeServer
                val tfMatches = state.selectedTimeframe == tf
                state.copy(
                    activeServer = merged,
                    servers = if (fetched != null) state.servers.map { if (it.id == fetched.id) fetched else it } else state.servers,
                    serverDetailError = detailRes.exceptionOrNull()?.message,
                    serverGraphs = if (tfMatches) (graphsRes.getOrNull() ?: state.serverGraphs) else state.serverGraphs,
                    graphsError = if (tfMatches) graphsRes.exceptionOrNull()?.message else state.graphsError,
                    isLoadingServerDetail = false,
                    isLoadingGraphs = if (tfMatches) false else state.isLoadingGraphs
                )
            }
        }
    }

    private fun fetchGraphsForServer(serverId: String, timeframe: MetricTimeframe) {
        graphsJob?.cancel()
        graphsJob = viewModelScope.launch {
            val graphsRes = runSuspendCatching { repo.getServerGraphs(serverId, timeframe) }
            _uiState.update { st ->
                if (!st.isAuthenticated) return@update st
                val sameServer = st.activeServer?.id == serverId ||
                    (st.activeDetail as? DetailRoute.Server)?.id == serverId
                if (!sameServer || st.selectedTimeframe != timeframe) return@update st
                st.copy(
                    serverGraphs = graphsRes.getOrNull(),
                    graphsError = graphsRes.exceptionOrNull()?.message,
                    isLoadingGraphs = false
                )
            }
        }
    }

    fun selectTimeframe(timeframe: MetricTimeframe) {
        val id = _uiState.value.activeServer?.id
            ?: (_uiState.value.activeDetail as? DetailRoute.Server)?.id
            ?: return
        _uiState.update { it.copy(selectedTimeframe = timeframe, isLoadingGraphs = true, graphsError = null) }
        fetchGraphsForServer(id, timeframe)
    }

    fun retryLoadGraphs() {
        selectTimeframe(_uiState.value.selectedTimeframe)
    }

    fun selectMetric(kind: MetricKind) {
        _uiState.update { it.copy(selectedMetric = kind) }
    }

    fun powerAction(stateAction: String) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isPowerBusy) return
        powerActionJob?.cancel()
        powerActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isPowerBusy = true) }
            runSuspendCatching { repo.powerServer(server.id, stateAction) }
                .onSuccess { updated ->
                    val fallbackStatus = when (stateAction.lowercase(Locale.US)) {
                        "stop", "shutdown" -> "stopped"
                        "start", "restart", "reboot" -> "running"
                        else -> server.status
                    }
                    val merged = updated ?: server.copy(status = fallbackStatus)
                    val verb = when (stateAction.lowercase(Locale.US)) {
                        "start" -> "started"
                        "stop", "shutdown" -> "stopped"
                        "restart", "reboot" -> "restarted"
                        else -> "updated"
                    }
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isPowerBusy = false,
                            activeServer = if (st.activeServer?.id == merged.id) merged else st.activeServer,
                            servers = st.servers.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast("${merged.shortHostname} $verb")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isPowerBusy = false,
                            toastEvent = newToast(err.message ?: "Power action failed")
                        )
                    }
                }
        }
    }

    fun renameServerHostname(newHostname: String) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy || newHostname.isBlank()) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.updateServerHostname(server.id, newHostname.trim()) }
                .onSuccess { updated ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == updated.id) updated else st.activeServer,
                            servers = st.servers.map { if (it.id == updated.id) updated else it },
                            toastEvent = newToast("Hostname updated")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to update hostname")
                        )
                    }
                }
        }
    }

    fun updateServerRdns(newRdns: String) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy || newRdns.isBlank()) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.updateServerRdns(server.id, newRdns.trim()) }
                .onSuccess { updated ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == updated.id) updated else st.activeServer,
                            servers = st.servers.map { if (it.id == updated.id) updated else it },
                            toastEvent = newToast("Reverse DNS updated")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to update rDNS")
                        )
                    }
                }
        }
    }

    fun resetServerPassword() {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.resetServerPassword(server.id) }
                .onSuccess { newPass ->
                    val updated = if (!newPass.isNullOrBlank()) server.copy(password = newPass) else server
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == updated.id) updated else st.activeServer,
                            servers = st.servers.map { if (it.id == updated.id) updated else it },
                            toastEvent = newToast(
                                if (!newPass.isNullOrBlank()) "Password reset successfully" else "Password reset requested"
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to reset password")
                        )
                    }
                }
        }
    }

    fun renewActiveServer() {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.renewServer(server.id) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast("Renewal submitted for ${server.shortHostname}")
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Renewal failed")
                        )
                    }
                }
        }
    }

    // ---- REINSTALL, UPGRADE, MOVE REGION, IP CHANGE, IPv6 ----

    fun loadDistros() {
        if (_uiState.value.distros.isNotEmpty() || _uiState.value.isLoadingDistros) return
        distrosJob?.cancel()
        distrosJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingDistros = true) }
            runSuspendCatching { repo.getDistros() }
                .onSuccess { list ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(distros = list, isLoadingDistros = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingDistros = false,
                            toastEvent = newToast(err.message ?: "Failed to load OS list")
                        )
                    }
                }
        }
    }

    fun reinstallActiveServer(distroId: Int) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.reinstallServer(server.id, distroId) }
                .onSuccess { updated ->
                    val merged = updated ?: server.copy(status = "installing")
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == merged.id) merged else st.activeServer,
                            servers = st.servers.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast("OS reinstall started")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Reinstall failed")
                        )
                    }
                }
        }
    }

    fun loadUpgradeOptions() {
        val server = _uiState.value.activeServer ?: return
        val serverId = server.id
        upgradeOptionsJob?.cancel()
        upgradeOptionsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingUpgrade = true, upgradeOptions = null) }
            runSuspendCatching { repo.getUpgradeOptions(serverId) }
                .onSuccess { opts ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeServer?.id != serverId) return@update st
                        st.copy(upgradeOptions = opts, isLoadingUpgrade = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeServer?.id != serverId) return@update st
                        st.copy(
                            isLoadingUpgrade = false,
                            upgradeOptions = UpgradeOptions(canUpgrade = false, unavailableReason = err.message)
                        )
                    }
                }
        }
    }

    fun upgradeActiveServer(planId: Int) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.upgradeServer(server.id, planId) }
                .onSuccess { updated ->
                    val merged = updated ?: server
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == merged.id) merged else st.activeServer,
                            servers = st.servers.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast("Server plan upgraded")
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Upgrade failed")
                        )
                    }
                }
        }
    }

    fun loadRegionChangeOptions() {
        val server = _uiState.value.activeServer ?: return
        val serverId = server.id
        regionOptionsJob?.cancel()
        regionOptionsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRegionChange = true, regionChangeOptions = null) }
            runSuspendCatching { repo.getRegionChangeOptions(serverId) }
                .onSuccess { opts ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeServer?.id != serverId) return@update st
                        st.copy(regionChangeOptions = opts, isLoadingRegionChange = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeServer?.id != serverId) return@update st
                        st.copy(
                            isLoadingRegionChange = false,
                            regionChangeOptions = RegionChangeOptions(canChange = false, unavailableReason = err.message)
                        )
                    }
                }
        }
    }

    fun moveActiveServer(regionId: Int, method: String, distroId: Int? = null, sshKeyId: Int? = null) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.requestRegionChange(server.id, regionId, method, distroId, sshKeyId) }
                .onSuccess { updated ->
                    val merged = updated ?: server.copy(status = "installing")
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == merged.id) merged else st.activeServer,
                            servers = st.servers.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast(
                                if (method == "transfer") "Server migration started" else "Fresh deploy in new region started"
                            )
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Region move failed")
                        )
                    }
                }
        }
    }

    fun loadIpChangeOptions() {
        val server = _uiState.value.activeServer ?: return
        val serverId = server.id
        ipOptionsJob?.cancel()
        ipOptionsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingIpChange = true, ipChangeOptions = null) }
            runSuspendCatching { repo.getIpChangeOptions(serverId) }
                .onSuccess { opts ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeServer?.id != serverId) return@update st
                        st.copy(ipChangeOptions = opts, isLoadingIpChange = false)
                    }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeServer?.id != serverId) return@update st
                        st.copy(
                            isLoadingIpChange = false,
                            ipChangeOptions = IpChangeOptions(
                                canChange = false,
                                unavailableReason = err.message,
                                currentIp = server.ipAddress
                            )
                        )
                    }
                }
        }
    }

    fun changeActiveServerIp(subnet: String?) {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.requestIpChange(server.id, subnet) }
                .onSuccess { updated ->
                    val merged = updated ?: server
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == merged.id) merged else st.activeServer,
                            servers = st.servers.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast("IP address change requested")
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "IP change failed")
                        )
                    }
                }
        }
    }

    fun enableActiveServerIpv6() {
        val state = _uiState.value
        val server = state.activeServer ?: return
        if (state.isServerActionBusy) return
        serverActionJob?.cancel()
        serverActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isServerActionBusy = true) }
            runSuspendCatching { repo.enableIpv6(server.id) }
                .onSuccess { result ->
                    val merged = result.server
                        ?: server.copy(ipv6Address = result.ipv6Address ?: server.ipv6Address)
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isServerActionBusy = false,
                            activeServer = if (st.activeServer?.id == merged.id) merged else st.activeServer,
                            servers = st.servers.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast("IPv6 enabled")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isServerActionBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to enable IPv6")
                        )
                    }
                }
        }
    }

    // ---- FIREWALL ----

    private fun isFirewallTarget(state: RdpUiState, serverId: String): Boolean =
        state.isAuthenticated &&
            ((state.activeDetail as? DetailRoute.ServerFirewall)?.id == serverId || state.activeServer?.id == serverId)

    fun openFirewall(serverId: String) {
        firewallJob?.cancel()
        _uiState.update { it.copy(isLoadingFirewall = true, firewallError = null) }
        firewallJob = viewModelScope.launch {
            runSuspendCatching { repo.getFirewall(serverId) }
                .onSuccess { fw ->
                    _uiState.update { st ->
                        if (!isFirewallTarget(st, serverId)) return@update st
                        st.copy(firewallState = fw, isLoadingFirewall = false, firewallError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        if (!isFirewallTarget(st, serverId)) return@update st
                        st.copy(
                            isLoadingFirewall = false,
                            firewallError = err.message ?: "Failed to load firewall"
                        )
                    }
                }
        }
    }

    fun toggleFirewall(serverId: String, enable: Boolean) {
        if (_uiState.value.isFirewallBusy) return
        firewallActionJob?.cancel()
        firewallActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isFirewallBusy = true) }
            runSuspendCatching { repo.toggleFirewall(serverId, enable) }
                .onSuccess { fw ->
                    _uiState.update { st ->
                        if (!isFirewallTarget(st, serverId)) return@update st.copy(isFirewallBusy = false)
                        st.copy(
                            firewallState = fw,
                            isFirewallBusy = false,
                            toastEvent = newToast(if (enable) "Firewall enabled" else "Firewall disabled")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFirewallBusy = false,
                            toastEvent = newToast(err.message ?: "Unable to toggle firewall")
                        )
                    }
                }
        }
    }

    fun addFirewallRule(serverId: String, rule: FirewallRule) {
        if (_uiState.value.isFirewallBusy) return
        firewallActionJob?.cancel()
        firewallActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isFirewallBusy = true) }
            runSuspendCatching { repo.createFirewallRule(serverId, rule) }
                .onSuccess { fw ->
                    _uiState.update { st ->
                        if (!isFirewallTarget(st, serverId)) return@update st.copy(isFirewallBusy = false)
                        st.copy(
                            firewallState = fw,
                            isFirewallBusy = false,
                            toastEvent = newToast("Firewall rule added")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFirewallBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to add rule")
                        )
                    }
                }
        }
    }

    fun deleteFirewallRule(serverId: String, pos: Int) {
        if (_uiState.value.isFirewallBusy) return
        firewallActionJob?.cancel()
        firewallActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isFirewallBusy = true) }
            runSuspendCatching { repo.deleteFirewallRule(serverId, pos) }
                .onSuccess { fw ->
                    _uiState.update { st ->
                        if (!isFirewallTarget(st, serverId)) return@update st.copy(isFirewallBusy = false)
                        st.copy(
                            firewallState = fw,
                            isFirewallBusy = false,
                            toastEvent = newToast("Firewall rule removed")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFirewallBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to delete rule")
                        )
                    }
                }
        }
    }

    fun resetFirewall(serverId: String) {
        if (_uiState.value.isFirewallBusy) return
        firewallActionJob?.cancel()
        firewallActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isFirewallBusy = true) }
            runSuspendCatching { repo.resetFirewall(serverId) }
                .onSuccess { fw ->
                    _uiState.update { st ->
                        if (!isFirewallTarget(st, serverId)) return@update st.copy(isFirewallBusy = false)
                        st.copy(
                            firewallState = fw,
                            isFirewallBusy = false,
                            toastEvent = newToast("Firewall reset to defaults")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFirewallBusy = false,
                            toastEvent = newToast(err.message ?: "Reset failed")
                        )
                    }
                }
        }
    }

    // ---- BACKUPS ----

    private fun isBackupTarget(state: RdpUiState, serverId: String): Boolean =
        state.isAuthenticated &&
            ((state.activeDetail as? DetailRoute.ServerBackups)?.id == serverId || state.activeServer?.id == serverId)

    fun openBackups(serverId: String) {
        backupsJob?.cancel()
        _uiState.update {
            it.copy(
                isLoadingBackups = true,
                backupError = null,
                backupDownloadUrl = null
            )
        }
        backupsJob = viewModelScope.launch {
            runSuspendCatching { repo.getBackups(serverId) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st
                        st.copy(backupOverview = ov, isLoadingBackups = false, backupError = null)
                    }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st
                        st.copy(
                            isLoadingBackups = false,
                            backupError = err.message ?: "Failed to load backups"
                        )
                    }
                }
        }
    }

    fun setBackupsEnabled(serverId: String, enable: Boolean) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { if (enable) repo.enableBackups(serverId) else repo.disableBackups(serverId) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            backupOverview = ov,
                            isBackupBusy = false,
                            toastEvent = newToast(
                                if (enable) "Automated backups enabled" else "Automated backups disabled"
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Backup toggle failed")
                        )
                    }
                }
        }
    }

    fun updateBackupSchedule(serverId: String, hourUtc: Int, retention: Int) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.updateBackupSchedule(serverId, hourUtc, retention) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            backupOverview = ov,
                            isBackupBusy = false,
                            toastEvent = newToast("Backup schedule saved")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Schedule update failed")
                        )
                    }
                }
        }
    }

    fun createManualBackup(serverId: String) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.createManualBackup(serverId) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            backupOverview = ov,
                            isBackupBusy = false,
                            toastEvent = newToast("Manual backup started")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Backup creation failed")
                        )
                    }
                }
        }
    }

    fun restoreBackup(serverId: String, backupId: String) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.restoreBackup(serverId, backupId) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast("Restore initiated from #$backupId")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Restore failed")
                        )
                    }
                }
        }
    }

    fun requestBackupDownload(serverId: String, backupId: String) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.downloadBackup(serverId, backupId) }
                .onSuccess { url ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            isBackupBusy = false,
                            backupDownloadUrl = url,
                            toastEvent = newToast(
                                if (url != null) "Download link ready"
                                else "Download preparation started — refresh shortly"
                            )
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Download request failed")
                        )
                    }
                }
        }
    }

    fun deleteBackup(serverId: String, backupId: String) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.deleteBackup(serverId, backupId) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            backupOverview = ov,
                            isBackupBusy = false,
                            toastEvent = newToast("Backup deleted")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Delete failed")
                        )
                    }
                }
        }
    }

    fun addBackupSlot(serverId: String) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.addBackupSlot(serverId) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            backupOverview = ov,
                            isBackupBusy = false,
                            toastEvent = newToast("Backup slot added")
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Unable to add slot")
                        )
                    }
                }
        }
    }

    fun removeBackupSlot(serverId: String) {
        if (_uiState.value.isBackupBusy) return
        backupActionJob?.cancel()
        backupActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            runSuspendCatching { repo.removeBackupSlot(serverId) }
                .onSuccess { ov ->
                    _uiState.update { st ->
                        if (!isBackupTarget(st, serverId)) return@update st.copy(isBackupBusy = false)
                        st.copy(
                            backupOverview = ov,
                            isBackupBusy = false,
                            toastEvent = newToast("Paid backup slot removed")
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            toastEvent = newToast(err.message ?: "Unable to remove slot")
                        )
                    }
                }
        }
    }

    // ---- DOMAIN & DNS ----

    private fun Domain.matchesKey(key: String): Boolean = id == key || domainName == key

    private fun isDomainTarget(state: RdpUiState, domKey: String): Boolean {
        if (!state.isAuthenticated) return false
        val routeId = (state.activeDetail as? DetailRoute.Domain)?.id
        val active = state.activeDomain
        return routeId == domKey || active?.matchesKey(domKey) == true
    }

    fun openDomain(domainId: String) {
        domainDetailJob?.cancel()
        domainSettingsJob?.cancel()
        lastConfirmedDomain = null

        val cached = _uiState.value.domains.firstOrNull { it.matchesKey(domainId) }
            ?: _uiState.value.activeDomain?.takeIf { it.matchesKey(domainId) }

        _uiState.update {
            it.copy(
                activeDomain = cached,
                dnsRecords = emptyList(),
                isLoadingDomainDetail = true,
                domainDetailError = null,
                dnsError = null,
                authCodeDialogText = null
            )
        }
        domainDetailJob = viewModelScope.launch {
            val domKey = cached?.id?.ifBlank { cached.domainName } ?: domainId
            val domDef = async { runSuspendCatching { repo.getDomain(domKey) } }
            val dnsDef = async { runSuspendCatching { repo.getDnsRecords(domKey) } }

            val domRes = domDef.await()
            val dnsRes = dnsDef.await()

            _uiState.update { st ->
                if (!isDomainTarget(st, domainId) && !isDomainTarget(st, domKey)) return@update st
                val domain = domRes.getOrNull() ?: cached
                val records = dnsRes.getOrElse { emptyList() }
                val synced = if (domain != null && dnsRes.isSuccess) {
                    domain.copy(dnsRecordsCount = records.size)
                } else {
                    domain
                }
                st.copy(
                    activeDomain = synced,
                    dnsRecords = records,
                    domains = if (synced != null) {
                        st.domains.map { if (it.id == synced.id) synced else it }
                    } else st.domains,
                    domainDetailError = domRes.exceptionOrNull()?.message,
                    dnsError = dnsRes.exceptionOrNull()?.message,
                    isLoadingDomainDetail = false
                )
            }
        }
    }

    fun toggleDomainSetting(
        autoRenew: Boolean? = null,
        whoisPrivacy: Boolean? = null,
        lockStatus: Boolean? = null
    ) {
        val current = _uiState.value.activeDomain ?: return
        val domKey = current.id.ifBlank { current.domainName }

        // Capture last server-confirmed snapshot before starting a burst of toggles
        if (domainSettingsJob?.isActive != true || lastConfirmedDomain?.id != current.id) {
            lastConfirmedDomain = current
        }

        val nextAuto = autoRenew ?: current.autoRenew
        val nextWhois = whoisPrivacy ?: current.whoisPrivacy
        val nextLock = lockStatus ?: current.lockStatus

        val optimistic = current.copy(
            autoRenew = nextAuto,
            whoisPrivacy = nextWhois,
            lockStatus = nextLock
        )
        _uiState.update { st ->
            st.copy(
                activeDomain = optimistic,
                domains = st.domains.map { if (it.id == optimistic.id) optimistic else it }
            )
        }

        val rollbackTarget = lastConfirmedDomain ?: current
        domainSettingsJob?.cancel()
        domainSettingsJob = viewModelScope.launch {
            runSuspendCatching { repo.updateDomainSettings(optimistic, nextAuto, nextWhois, nextLock) }
                .onSuccess { saved ->
                    lastConfirmedDomain = null
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        val merged = saved.copy(dnsRecordsCount = st.activeDomain?.dnsRecordsCount ?: saved.dnsRecordsCount)
                        st.copy(
                            activeDomain = if (st.activeDomain?.matchesKey(domKey) == true) merged else st.activeDomain,
                            domains = st.domains.map { if (it.id == merged.id) merged else it },
                            toastEvent = newToast("Domain settings saved")
                        )
                    }
                }
                .onFailure { err ->
                    lastConfirmedDomain = null
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            activeDomain = if (st.activeDomain?.matchesKey(domKey) == true) rollbackTarget else st.activeDomain,
                            domains = st.domains.map { if (it.id == rollbackTarget.id) rollbackTarget else it },
                            toastEvent = newToast(err.message ?: "Failed to save domain settings")
                        )
                    }
                }
        }
    }

    fun updateNameservers(nameservers: List<String>) {
        val state = _uiState.value
        val current = state.activeDomain ?: return
        if (state.isDomainActionBusy) return
        val cleaned = nameservers.map { it.trim() }.filter { it.isNotBlank() }
        if (cleaned.size < 2) {
            showToast("Enter at least 2 nameservers")
            return
        }
        domainActionJob?.cancel()
        domainActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isDomainActionBusy = true) }
            runSuspendCatching { repo.updateDomainNameservers(current, cleaned) }
                .onSuccess { updated ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isDomainActionBusy = false,
                            activeDomain = if (st.activeDomain?.id == updated.id) updated else st.activeDomain,
                            domains = st.domains.map { if (it.id == updated.id) updated else it },
                            toastEvent = newToast("Nameservers updated")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDomainActionBusy = false,
                            toastEvent = newToast(err.message ?: "Update failed")
                        )
                    }
                }
        }
    }

    fun saveDnsRecord(existingId: String?, name: String, type: String, value: String, ttl: Int, priority: Int?) {
        val state = _uiState.value
        val domain = state.activeDomain ?: return
        if (state.isDomainActionBusy) return
        val domKey = domain.id.ifBlank { domain.domainName }
        val payload = DnsRecord(
            id = existingId.orEmpty(),
            name = name.ifBlank { "@" },
            type = type.uppercase(Locale.US),
            value = value.trim(),
            ttl = ttl.coerceAtLeast(60),
            priority = priority
        )
        domainActionJob?.cancel()
        domainActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isDomainActionBusy = true) }
            val result = runSuspendCatching {
                if (existingId.isNullOrBlank()) {
                    repo.createDnsRecord(domKey, payload)
                } else {
                    repo.updateDnsRecord(domKey, existingId, payload)
                }
            }
            result.onSuccess { saved ->
                _uiState.update { st ->
                    if (!st.isAuthenticated || st.activeDomain?.id != domain.id) {
                        return@update st.copy(isDomainActionBusy = false)
                    }
                    val nextRecords = if (existingId.isNullOrBlank()) {
                        st.dnsRecords + saved
                    } else {
                        st.dnsRecords.map { if (it.id == existingId) saved else it }
                    }
                    val updatedDom = st.activeDomain.copy(dnsRecordsCount = nextRecords.size)
                    st.copy(
                        isDomainActionBusy = false,
                        dnsRecords = nextRecords,
                        dnsError = null,
                        activeDomain = updatedDom,
                        domains = st.domains.map { if (it.id == updatedDom.id) updatedDom else it },
                        toastEvent = newToast(
                            if (existingId.isNullOrBlank()) "DNS record added" else "DNS record updated"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isDomainActionBusy = false,
                        toastEvent = newToast(err.message ?: "DNS save failed")
                    )
                }
            }
        }
    }

    fun deleteDnsRecord(recordId: String) {
        val state = _uiState.value
        val domain = state.activeDomain ?: return
        if (state.isDomainActionBusy) return
        val domKey = domain.id.ifBlank { domain.domainName }
        domainActionJob?.cancel()
        domainActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isDomainActionBusy = true) }
            runSuspendCatching { repo.deleteDnsRecord(domKey, recordId) }
                .onSuccess {
                    _uiState.update { st ->
                        if (!st.isAuthenticated || st.activeDomain?.id != domain.id) {
                            return@update st.copy(isDomainActionBusy = false)
                        }
                        val next = st.dnsRecords.filterNot { it.id == recordId }
                        val updatedDom = st.activeDomain.copy(dnsRecordsCount = next.size)
                        st.copy(
                            isDomainActionBusy = false,
                            dnsRecords = next,
                            activeDomain = updatedDom,
                            domains = st.domains.map { if (it.id == updatedDom.id) updatedDom else it },
                            toastEvent = newToast("DNS record deleted")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDomainActionBusy = false,
                            toastEvent = newToast(err.message ?: "Failed to delete record")
                        )
                    }
                }
        }
    }

    fun fetchAuthCode() {
        val state = _uiState.value
        val domain = state.activeDomain ?: return
        if (state.isDomainActionBusy) return
        val domKey = domain.id.ifBlank { domain.domainName }
        domainActionJob?.cancel()
        domainActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isDomainActionBusy = true) }
            runSuspendCatching { repo.getDomainAuthCode(domain) }
                .onSuccess { code ->
                    _uiState.update { st ->
                        if (!isDomainTarget(st, domKey)) return@update st.copy(isDomainActionBusy = false)
                        st.copy(isDomainActionBusy = false, authCodeDialogText = code)
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDomainActionBusy = false,
                            toastEvent = newToast(err.message ?: "Unable to fetch EPP code")
                        )
                    }
                }
        }
    }

    fun renewActiveDomain() {
        val state = _uiState.value
        val domain = state.activeDomain ?: return
        if (state.isDomainActionBusy) return
        domainActionJob?.cancel()
        domainActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isDomainActionBusy = true) }
            runSuspendCatching { repo.renewDomain(domain) }
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            isDomainActionBusy = false,
                            toastEvent = newToast("Renewal submitted for ${domain.domainName}")
                        )
                    }
                    refreshAll(isAutoRefresh = true)
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isDomainActionBusy = false,
                            toastEvent = newToast(err.message ?: "Domain renewal failed")
                        )
                    }
                }
        }
    }

    // ---- TICKETS ----

    private fun isTicketTarget(state: RdpUiState, ticketId: String): Boolean =
        state.isAuthenticated &&
            ((state.activeDetail as? DetailRoute.Ticket)?.id == ticketId || state.activeTicket?.id == ticketId)

    fun openTicket(ticketId: String) {
        ticketDetailJob?.cancel()
        val cached = _uiState.value.tickets.firstOrNull { it.id == ticketId }
            ?: _uiState.value.activeTicket?.takeIf { it.id == ticketId }
        _uiState.update {
            it.copy(
                activeTicket = cached,
                isLoadingTicketDetail = true,
                ticketDetailError = null
            )
        }
        ticketDetailJob = viewModelScope.launch {
            runSuspendCatching { repo.getTicket(ticketId) }
                .onSuccess { full ->
                    _uiState.update { st ->
                        if (!isTicketTarget(st, ticketId)) return@update st
                        st.copy(
                            activeTicket = full,
                            tickets = if (st.tickets.any { it.id == full.id }) {
                                st.tickets.map { if (it.id == full.id) full else it }
                            } else {
                                listOf(full) + st.tickets
                            },
                            ticketDetailError = null,
                            isLoadingTicketDetail = false
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { st ->
                        if (!isTicketTarget(st, ticketId)) return@update st
                        st.copy(
                            isLoadingTicketDetail = false,
                            ticketDetailError = err.message ?: "Failed to load ticket"
                        )
                    }
                }
        }
    }

    fun createTicket(
        title: String,
        message: String,
        priority: String,
        serverId: String?
    ) {
        if (_uiState.value.isCreatingTicket) return
        val cleanTitle = title.trim()
        val cleanMsg = message.trim()
        if (cleanTitle.isBlank() || cleanMsg.isBlank()) {
            showToast("Enter subject and message")
            return
        }
        ticketActionJob?.cancel()
        ticketActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isCreatingTicket = true) }
            runSuspendCatching { repo.createTicket(cleanTitle, cleanMsg, priority, serverId) }
                .onSuccess { created ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        val shouldAutoOpen = st.activeDetail == null && st.selectedTab == RdpTab.TICKETS
                        st.copy(
                            isCreatingTicket = false,
                            activeTicket = created,
                            tickets = listOf(created) + st.tickets.filterNot { it.id == created.id },
                            pendingNavigationEvent = if (shouldAutoOpen) DetailRoute.Ticket(created.id) else st.pendingNavigationEvent,
                            toastEvent = newToast("Ticket #${created.id} created")
                        )
                    }
                }
                .onFailure { err ->
                    val apiErr = err as? RdpApiException
                    if (apiErr != null && (apiErr.statusCode == 404 || apiErr.statusCode == 405 || apiErr.statusCode == 403)) {
                        _uiState.update {
                            it.copy(
                                isCreatingTicket = false,
                                ticketWebFallback = TicketWebFallbackDraft(
                                    title = cleanTitle,
                                    message = cleanMsg,
                                    reason = "RDP.sh API v1 currently only allows viewing and replying to tickets. Open the web dashboard to submit your drafted ticket."
                                )
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(
                                isCreatingTicket = false,
                                toastEvent = newToast(err.message ?: "Failed to create ticket")
                            )
                        }
                    }
                }
        }
    }

    fun replyToActiveTicket(message: String) {
        val state = _uiState.value
        val ticket = state.activeTicket ?: return
        if (state.isSendingReply || message.isBlank() || ticket.isClosed) return
        ticketActionJob?.cancel()
        ticketActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isSendingReply = true) }
            runSuspendCatching { repo.replyTicket(ticket.id, message.trim()) }
                .onSuccess { updated ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isSendingReply = false,
                            replySentNonce = st.replySentNonce + 1L,
                            activeTicket = if (st.activeTicket?.id == updated.id) updated else st.activeTicket,
                            tickets = st.tickets.map { if (it.id == updated.id) updated else it },
                            toastEvent = newToast("Reply sent")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSendingReply = false,
                            toastEvent = newToast(err.message ?: "Failed to send reply")
                        )
                    }
                }
        }
    }

    fun closeActiveTicket() {
        val state = _uiState.value
        val ticket = state.activeTicket ?: return
        if (state.isSendingReply) return
        ticketActionJob?.cancel()
        ticketActionJob = viewModelScope.launch {
            _uiState.update { it.copy(isSendingReply = true) }
            runSuspendCatching { repo.closeTicket(ticket.id) }
                .onSuccess { updated ->
                    _uiState.update { st ->
                        if (!st.isAuthenticated) return@update st
                        st.copy(
                            isSendingReply = false,
                            activeTicket = if (st.activeTicket?.id == updated.id) updated else st.activeTicket,
                            tickets = st.tickets.map { if (it.id == updated.id) updated else it },
                            toastEvent = newToast("Ticket #${updated.id} closed")
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSendingReply = false,
                            toastEvent = newToast(err.message ?: "Failed to close ticket")
                        )
                    }
                }
        }
    }

    // ---- PREFERENCES ----

    fun setHapticsEnabled(enabled: Boolean) {
        runCatching { prefs.hapticsEnabled = enabled }
        _uiState.update { it.copy(hapticsEnabled = enabled) }
    }

    fun setConfirmDangerActions(enabled: Boolean) {
        runCatching { prefs.confirmDangerActions = enabled }
        _uiState.update { it.copy(confirmDangerActions = enabled) }
    }

    fun setAutoRefreshEnabled(enabled: Boolean) {
        runCatching { prefs.autoRefreshEnabled = enabled }
        _uiState.update { it.copy(autoRefreshEnabled = enabled) }
    }

    companion object {
        private const val KEY_SELECTED_TAB = "selected_tab"
        private const val KEY_DETAIL_STACK = "detail_stack"
        private const val AUTO_REFRESH_COOLDOWN_MS = 30_000L
    }
}
