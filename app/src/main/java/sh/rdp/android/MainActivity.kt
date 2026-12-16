package sh.rdp.android

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import sh.rdp.android.ui.DetailRoute
import sh.rdp.android.ui.RdpViewModel
import sh.rdp.android.ui.components.AmbientBackdrop
import sh.rdp.android.ui.components.LiquidGlassBottomBar
import sh.rdp.android.ui.components.NoOpHapticFeedback
import sh.rdp.android.ui.components.RdpTab
import sh.rdp.android.ui.screens.DomainDetailScreen
import sh.rdp.android.ui.screens.DomainsScreen
import sh.rdp.android.ui.screens.HomeScreen
import sh.rdp.android.ui.screens.LoginScreen
import sh.rdp.android.ui.screens.ServerBackupsScreen
import sh.rdp.android.ui.screens.ServerDetailScreen
import sh.rdp.android.ui.screens.ServerFirewallScreen
import sh.rdp.android.ui.screens.ServersScreen
import sh.rdp.android.ui.screens.SettingsScreen
import sh.rdp.android.ui.screens.TicketDetailScreen
import sh.rdp.android.ui.screens.TicketsScreen
import sh.rdp.android.ui.theme.RdpColors
import sh.rdp.android.ui.theme.RdpTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            RdpTheme {
                RdpApp()
            }
        }
    }
}

@Composable
fun RdpApp(vm: RdpViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    val platformHaptic = LocalHapticFeedback.current
    val effectiveHaptic = if (state.hapticsEnabled) platformHaptic else NoOpHapticFeedback

    // Auto-refresh on app resume when enabled (throttled in ViewModel)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.onAppResumed()
    }

    // Ensure navigation backstack is cleared if auth is ever revoked externally
    LaunchedEffect(state.isAuthenticated) {
        if (!state.isAuthenticated && state.detailStack.isNotEmpty()) {
            vm.clearBackstack()
        }
    }

    // Safe one-shot navigation from ViewModel (e.g., after ticket creation)
    LaunchedEffect(state.pendingNavigationEvent, state.isAuthenticated) {
        val target = state.pendingNavigationEvent
        if (target != null) {
            if (state.isAuthenticated) {
                vm.pushDetail(target)
            }
            vm.consumeNavigationEvent()
        }
    }

    // Auto-dismiss floating glass toast keyed on unique event ID
    LaunchedEffect(state.toastEvent?.id) {
        val currentToast = state.toastEvent
        if (currentToast != null) {
            delay(2600)
            vm.clearToast(currentToast.id)
        }
    }

    val openTicketsCount = remember(state.tickets) {
        state.tickets.count { !it.isClosed }
    }
    val maskedApiKey = remember(state.isDemoMode, state.apiKeyUpdatedNonce, state.isAuthenticated) {
        vm.maskedApiKey()
    }

    CompositionLocalProvider(LocalHapticFeedback provides effectiveHaptic) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!state.isAuthenticated) {
                LoginScreen(
                    isVerifying = state.isVerifyingAuth,
                    error = state.authError,
                    onConnect = vm::connectWithApiKey,
                    onDemoMode = vm::enterDemoMode
                )
            } else {
                val activeDetail = state.activeDetail

                BackHandler(enabled = state.detailStack.isNotEmpty() || state.selectedTab != RdpTab.HOME) {
                    if (state.detailStack.isNotEmpty()) {
                        vm.popDetail()
                    } else {
                        vm.navigateToTab(RdpTab.HOME)
                    }
                }

                // Dynamic ambient top aura color matching each official iOS screen
                val (glowLeft, glowRight) = when (activeDetail) {
                    is DetailRoute.Server,
                    is DetailRoute.ServerBackups,
                    is DetailRoute.ServerFirewall -> RdpColors.GlowServersLeft to RdpColors.GlowServersRight
                    is DetailRoute.Domain -> RdpColors.GlowDomainsLeft to RdpColors.GlowDomainsRight
                    is DetailRoute.Ticket -> RdpColors.GlowTicketsLeft to RdpColors.GlowTicketsRight
                    null -> when (state.selectedTab) {
                        RdpTab.HOME -> RdpColors.GlowHomeLeft to RdpColors.GlowHomeRight
                        RdpTab.SERVERS -> RdpColors.GlowServersLeft to RdpColors.GlowServersRight
                        RdpTab.TICKETS -> RdpColors.GlowTicketsLeft to RdpColors.GlowTicketsRight
                        RdpTab.DOMAINS -> RdpColors.GlowDomainsLeft to RdpColors.GlowDomainsRight
                        RdpTab.SETTINGS -> RdpColors.GlowSettingsLeft to RdpColors.GlowSettingsRight
                    }
                }

                AmbientBackdrop(glowLeft = glowLeft, glowRight = glowRight) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AnimatedContent(
                            targetState = state.detailStack,
                            contentKey = { it.lastOrNull() },
                            transitionSpec = {
                                val isPushing = targetState.size > initialState.size
                                val isPopping = targetState.size < initialState.size
                                if (isPushing) {
                                    (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(240))) togetherWith
                                        (slideOutHorizontally(tween(320, easing = FastOutSlowInEasing)) { -it / 4 } + fadeOut(tween(200)))
                                } else if (isPopping) {
                                    (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                                        (slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(200)))
                                } else {
                                    fadeIn(tween(240)) togetherWith fadeOut(tween(200))
                                }
                            },
                            label = "rootNavigation"
                        ) { stack ->
                            val detail = stack.lastOrNull()
                            if (detail == null) {
                                AnimatedContent(
                                    targetState = state.selectedTab,
                                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                                    label = "tabSwitch"
                                ) { tab ->
                                    when (tab) {
                                        RdpTab.HOME -> HomeScreen(
                                            state = state,
                                            onRefresh = { vm.refreshAll() },
                                            onOpenServer = { id -> vm.pushDetail(DetailRoute.Server(id)) },
                                            onSeeAllServers = { filter ->
                                                vm.setServerFilter(filter)
                                                vm.navigateToTab(RdpTab.SERVERS)
                                            },
                                            onOpenTickets = { vm.navigateToTab(RdpTab.TICKETS) }
                                        )

                                        RdpTab.SERVERS -> ServersScreen(
                                            state = state,
                                            onRefresh = { vm.refreshAll() },
                                            onSearchChange = vm::setServerSearch,
                                            onFilterChange = vm::setServerFilter,
                                            onOpenServer = { id -> vm.pushDetail(DetailRoute.Server(id)) }
                                        )

                                        RdpTab.TICKETS -> TicketsScreen(
                                            state = state,
                                            onRefresh = { vm.refreshAll() },
                                            onFilterChange = vm::setTicketFilter,
                                            onOpenTicket = { id -> vm.pushDetail(DetailRoute.Ticket(id)) },
                                            onCreateTicket = vm::createTicket,
                                            onDismissWebFallback = vm::clearTicketWebFallback,
                                            onCopyToast = vm::showToast
                                        )

                                        RdpTab.DOMAINS -> DomainsScreen(
                                            state = state,
                                            onRefresh = { vm.refreshAll() },
                                            onSearchChange = vm::setDomainSearch,
                                            onFilterChange = vm::setDomainFilter,
                                            onOpenDomain = { id -> vm.pushDetail(DetailRoute.Domain(id)) }
                                        )

                                        RdpTab.SETTINGS -> SettingsScreen(
                                            state = state,
                                            maskedApiKey = maskedApiKey,
                                            onRefresh = { vm.refreshAll() },
                                            onUpdateApiKey = vm::updateApiKeyFromSettings,
                                            onClearAuthError = vm::clearAuthError,
                                            onToggleDemoMode = vm::enterDemoMode,
                                            onSetHaptics = vm::setHapticsEnabled,
                                            onSetConfirmDanger = vm::setConfirmDangerActions,
                                            onSetAutoRefresh = vm::setAutoRefreshEnabled,
                                            onSignOut = vm::signOut
                                        )
                                    }
                                }
                            } else {
                                when (detail) {
                                    is DetailRoute.Server -> ServerDetailScreen(
                                        state = state,
                                        onBack = vm::popDetail,
                                        onRefresh = { vm.refreshActiveServer(detail.id) },
                                        onPowerAction = vm::powerAction,
                                        onSelectTimeframe = vm::selectTimeframe,
                                        onSelectMetric = vm::selectMetric,
                                        onRetryGraphs = vm::retryLoadGraphs,
                                        onCopyToast = vm::showToast,
                                        onRenameHostname = vm::renameServerHostname,
                                        onUpdateRdns = vm::updateServerRdns,
                                        onResetPassword = vm::resetServerPassword,
                                        onRenewServer = vm::renewActiveServer,
                                        onLoadDistros = vm::loadDistros,
                                        onReinstallServer = vm::reinstallActiveServer,
                                        onLoadUpgradeOptions = vm::loadUpgradeOptions,
                                        onUpgradeServer = vm::upgradeActiveServer,
                                        onLoadRegionChangeOptions = vm::loadRegionChangeOptions,
                                        onMoveServer = { regionId, method, distroId ->
                                            vm.moveActiveServer(regionId, method, distroId)
                                        },
                                        onLoadIpChangeOptions = vm::loadIpChangeOptions,
                                        onChangeIp = vm::changeActiveServerIp,
                                        onEnableIpv6 = vm::enableActiveServerIpv6,
                                        onOpenBackups = { vm.pushDetail(DetailRoute.ServerBackups(detail.id)) },
                                        onOpenFirewall = { vm.pushDetail(DetailRoute.ServerFirewall(detail.id)) }
                                    )

                                    is DetailRoute.ServerBackups -> ServerBackupsScreen(
                                        state = state,
                                        onBack = vm::popDetail,
                                        onRefresh = { vm.openBackups(detail.id) },
                                        onToggleEnabled = { vm.setBackupsEnabled(detail.id, it) },
                                        onUpdateSchedule = { hour, retention ->
                                            vm.updateBackupSchedule(detail.id, hour, retention)
                                        },
                                        onCreateBackup = { vm.createManualBackup(detail.id) },
                                        onRestoreBackup = { vm.restoreBackup(detail.id, it) },
                                        onDownloadBackup = { vm.requestBackupDownload(detail.id, it) },
                                        onDeleteBackup = { vm.deleteBackup(detail.id, it) },
                                        onAddSlot = { vm.addBackupSlot(detail.id) },
                                        onRemoveSlot = { vm.removeBackupSlot(detail.id) },
                                        onDismissDownloadUrl = vm::clearBackupDownloadUrl,
                                        onCopyToast = vm::showToast
                                    )

                                    is DetailRoute.ServerFirewall -> ServerFirewallScreen(
                                        state = state,
                                        onBack = vm::popDetail,
                                        onRefresh = { vm.openFirewall(detail.id) },
                                        onToggleEnabled = { vm.toggleFirewall(detail.id, it) },
                                        onAddRule = { vm.addFirewallRule(detail.id, it) },
                                        onDeleteRule = { vm.deleteFirewallRule(detail.id, it) },
                                        onResetFirewall = { vm.resetFirewall(detail.id) }
                                    )

                                    is DetailRoute.Domain -> DomainDetailScreen(
                                        state = state,
                                        onBack = vm::popDetail,
                                        onRefresh = { vm.openDomain(detail.id) },
                                        onToggleAutoRenew = { vm.toggleDomainSetting(autoRenew = it) },
                                        onToggleWhoisPrivacy = { vm.toggleDomainSetting(whoisPrivacy = it) },
                                        onToggleTransferLock = { vm.toggleDomainSetting(lockStatus = it) },
                                        onUpdateNameservers = vm::updateNameservers,
                                        onSaveDnsRecord = vm::saveDnsRecord,
                                        onDeleteDnsRecord = vm::deleteDnsRecord,
                                        onFetchAuthCode = vm::fetchAuthCode,
                                        onDismissAuthCode = vm::clearAuthCodeDialog,
                                        onRenewDomain = vm::renewActiveDomain,
                                        onCopyToast = vm::showToast
                                    )

                                    is DetailRoute.Ticket -> TicketDetailScreen(
                                        state = state,
                                        onBack = vm::popDetail,
                                        onRefresh = { vm.openTicket(detail.id) },
                                        onOpenServer = { srvId -> vm.pushDetail(DetailRoute.Server(srvId)) },
                                        onSendReply = vm::replyToActiveTicket,
                                        onCloseTicket = vm::closeActiveTicket
                                    )
                                }
                            }
                        }

                        // Floating Liquid Glass Bottom Pill Bar (hidden with smooth slide when viewing details)
                        AnimatedVisibility(
                            visible = activeDetail == null,
                            enter = slideInVertically(tween(280)) { it } + fadeIn(tween(220)),
                            exit = slideOutVertically(tween(240)) { it } + fadeOut(tween(180)),
                            modifier = Modifier.align(Alignment.BottomCenter)
                        ) {
                            LiquidGlassBottomBar(
                                selectedTab = state.selectedTab,
                                onSelectTab = vm::navigateToTab,
                                openTicketsCount = openTicketsCount
                            )
                        }
                    }
                }
            }

            // Floating Glass Toast Pill — rendered above both LoginScreen and authenticated UI
            val toastBottomPadding = if (state.isAuthenticated && state.activeDetail == null) 94.dp else 24.dp
            AnimatedVisibility(
                visible = !state.toastMessage.isNullOrBlank(),
                enter = slideInVertically(tween(260)) { it / 2 } + fadeIn(tween(200)),
                exit = fadeOut(tween(220)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(bottom = toastBottomPadding, start = 20.dp, end = 20.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0xF01C2332))
                        .border(1.dp, RdpColors.CardBorderStrong, RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                ) {
                    Text(
                        text = state.toastMessage.orEmpty(),
                        color = RdpColors.TextPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
