package sh.rdp.android.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowCircleDown
import androidx.compose.material.icons.rounded.ArrowCircleUp
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.DistroOption
import sh.rdp.android.data.model.IpChangeOptions
import sh.rdp.android.data.model.MetricKind
import sh.rdp.android.data.model.MetricTimeframe
import sh.rdp.android.data.model.RegionChangeOptions
import sh.rdp.android.data.model.UpgradeOptions
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.components.ChevronRight
import sh.rdp.android.ui.components.DetailLoadingFallback
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.HairlineSeparator
import sh.rdp.android.ui.components.IosConfirmDialog
import sh.rdp.android.ui.components.IosDetailTopBar
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.PerformanceAreaChart
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.components.copyToClipboard
import sh.rdp.android.ui.components.openSafeHttpsUrl
import sh.rdp.android.ui.theme.MonoTextStyle
import sh.rdp.android.ui.theme.RdpColors

private val SAFE_HOST_REGEX = Regex("^[A-Za-z0-9.:\\-]{1,253}$")
private val SAFE_USERNAME_REGEX = Regex("^[A-Za-z0-9._-]{1,64}$")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerDetailScreen(
    state: RdpUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onPowerAction: (String) -> Unit,
    onSelectTimeframe: (MetricTimeframe) -> Unit,
    onSelectMetric: (MetricKind) -> Unit,
    onRetryGraphs: () -> Unit,
    onCopyToast: (String) -> Unit,
    onRenameHostname: (String) -> Unit,
    onUpdateRdns: (String) -> Unit,
    onResetPassword: () -> Unit,
    onRenewServer: () -> Unit,
    onLoadDistros: () -> Unit,
    onReinstallServer: (Int) -> Unit,
    onLoadUpgradeOptions: () -> Unit,
    onUpgradeServer: (Int) -> Unit,
    onLoadRegionChangeOptions: () -> Unit,
    onMoveServer: (regionId: Int, method: String, distroId: Int?) -> Unit,
    onLoadIpChangeOptions: () -> Unit,
    onChangeIp: (String?) -> Unit,
    onEnableIpv6: () -> Unit,
    onOpenBackups: () -> Unit,
    onOpenFirewall: () -> Unit
) {
    val server = state.activeServer
    if (server == null) {
        DetailLoadingFallback(
            title = "Server",
            isLoading = state.isLoadingServerDetail,
            errorMessage = state.serverDetailError,
            onBack = onBack,
            onRefresh = onRefresh
        )
        return
    }

    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current

    var showStopConfirm by remember { mutableStateOf(false) }
    var showRestartConfirm by remember { mutableStateOf(false) }
    var showRenewConfirm by remember { mutableStateOf(false) }
    var showResetPwdConfirm by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var editingField by remember { mutableStateOf<String?>(null) } // "hostname" or "rdns"
    var editInput by remember { mutableStateOf("") }

    var showReinstallDialog by remember { mutableStateOf(false) }
    var showUpgradeDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showIpChangeDialog by remember { mutableStateOf(false) }

    val (statusTint, statusBg) = when {
        server.isRunning -> RdpColors.EmeraldGreen to RdpColors.EmeraldBg
        server.isInstalling -> RdpColors.AmberGold to RdpColors.AmberBg
        else -> RdpColors.RoseRed to RdpColors.RoseBg
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        IosDetailTopBar(
            title = server.shortHostname,
            onBack = onBack,
            onRefresh = onRefresh,
            isRefreshing = state.isLoadingServerDetail || state.isServerActionBusy
        )

        if (state.isServerActionBusy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = RdpColors.CobaltBlueBright,
                trackColor = Color.Transparent
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isLoadingServerDetail,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 28.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (!state.serverDetailError.isNullOrBlank()) {
                    item {
                        ErrorBannerCard(
                            message = state.serverDetailError,
                            onRetry = onRefresh
                        )
                    }
                }

                // Hero Status Card
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IosSquircleIcon(
                                    icon = Icons.Rounded.Dns,
                                    tint = RdpColors.CobaltBlueBright,
                                    backgroundColor = RdpColors.CobaltBlueBg,
                                    size = 44.dp,
                                    iconSize = 22.dp,
                                    cornerRadius = 12.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = server.hostname,
                                        color = RdpColors.TextPrimary,
                                        fontSize = if (server.hostname.length > 20) 15.5.sp else 17.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${server.countryFlag} ${server.node.uppercase()} · #${server.id}",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(
                                    text = server.displayStatus,
                                    textColor = statusTint,
                                    backgroundColor = statusBg
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HairlineSeparator()
                            Spacer(modifier = Modifier.height(12.dp))

                            val statusDescription = when {
                                server.isInstalling -> server.installation?.message?.ifBlank {
                                    "Provisioning OS and network interfaces..."
                                } ?: "Provisioning in progress..."
                                server.isRunning -> "Online. Live performance metrics are shown below."
                                else -> "Offline. Tap Start to power the server on."
                            }
                            Text(
                                text = statusDescription,
                                color = RdpColors.TextSecondary,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }

                // POWER CONTROLS Card (with DANGER ZONE)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Power Controls")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    val canStart = !server.isRunning && !state.isPowerBusy && !state.isServerActionBusy
                                    val startBg = if (canStart) Color(0xFF132E24) else RdpColors.ItemSurface
                                    val startBorder = if (canStart) RdpColors.EmeraldGreen.copy(alpha = 0.45f) else RdpColors.CardBorder
                                    val startText = if (canStart) RdpColors.EmeraldGreen else RdpColors.TextTertiary

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 64.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(startBg)
                                            .border(1.dp, startBorder, RoundedCornerShape(14.dp))
                                            .clickable(enabled = canStart, role = Role.Button) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onPowerAction("start")
                                            }
                                            .padding(vertical = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = startText,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = "Start",
                                            color = startText,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }

                                    val canRestart = !state.isPowerBusy && !state.isServerActionBusy && !server.isInstalling
                                    val restartColor = if (canRestart) RdpColors.AmberGold else RdpColors.AmberGold.copy(alpha = 0.42f)
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 64.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (canRestart) RdpColors.AmberCardBg else RdpColors.ItemSurface)
                                            .border(
                                                1.dp,
                                                if (canRestart) RdpColors.AmberCardBorder else RdpColors.CardBorder,
                                                RoundedCornerShape(14.dp)
                                            )
                                            .clickable(enabled = canRestart, role = Role.Button) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                if (state.confirmDangerActions) {
                                                    showRestartConfirm = true
                                                } else {
                                                    onPowerAction("restart")
                                                }
                                            }
                                            .padding(vertical = 16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            tint = restartColor,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Text(
                                            text = "Restart",
                                            color = restartColor,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RdpColors.DangerZoneBg)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = RdpColors.RoseRed,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "DANGER ZONE",
                                        color = RdpColors.RoseRed,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                                Text(
                                    text = "Powers the server off. It stays offline until you start it again.",
                                    color = RdpColors.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val canStop = !server.isStopped && !state.isPowerBusy && !state.isServerActionBusy
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(if (canStop) RdpColors.DangerButtonBg else Color(0xFF281920))
                                        .border(
                                            1.dp,
                                            if (canStop) RdpColors.DangerButtonBorder else RdpColors.CardBorder,
                                            RoundedCornerShape(13.dp)
                                        )
                                        .clickable(enabled = canStop, role = Role.Button) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (state.confirmDangerActions) {
                                                showStopConfirm = true
                                            } else {
                                                onPowerAction("stop")
                                            }
                                        }
                                        .padding(vertical = 13.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (state.isPowerBusy) {
                                        CircularProgressIndicator(
                                            color = RdpColors.RoseRed,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Stop,
                                                contentDescription = null,
                                                tint = if (canStop) RdpColors.RoseRed else RdpColors.RoseRed.copy(alpha = 0.45f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Stop",
                                                color = if (canStop) RdpColors.RoseRed else RdpColors.RoseRed.copy(alpha = 0.45f),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // PERFORMANCE Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(
                            title = "Performance",
                            subtitle = state.selectedTimeframe.subtitle
                        )

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricTimeframe.entries.forEach { tf ->
                                        val selected = state.selectedTimeframe == tf
                                        val bg by animateColorAsState(
                                            targetValue = if (selected) RdpColors.CobaltBlue else Color(0xFF212633),
                                            animationSpec = tween(200),
                                            label = "tfBg"
                                        )
                                        Box(
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .clip(CircleShape)
                                                .background(bg)
                                                .selectable(selected = selected, role = Role.Tab) {
                                                    onSelectTimeframe(tf)
                                                }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = tf.label,
                                                color = if (selected) Color.White else RdpColors.TextSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MetricKind.entries.forEach { kind ->
                                        val selected = state.selectedMetric == kind
                                        val metricIcon = when (kind) {
                                            MetricKind.CPU -> Icons.Rounded.Memory
                                            MetricKind.MEMORY -> Icons.Rounded.Storage
                                            MetricKind.NET_IN -> Icons.Rounded.ArrowCircleDown
                                            MetricKind.NET_OUT -> Icons.Rounded.ArrowCircleUp
                                        }
                                        Row(
                                            modifier = Modifier
                                                .heightIn(min = 38.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) RdpColors.CobaltBlueBg else Color(0xFF1A1F2B))
                                                .border(
                                                    1.dp,
                                                    if (selected) RdpColors.CobaltBlueBorder else RdpColors.CardBorder,
                                                    CircleShape
                                                )
                                                .selectable(selected = selected, role = Role.Tab) {
                                                    onSelectMetric(kind)
                                                }
                                                .padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = metricIcon,
                                                contentDescription = null,
                                                tint = if (selected) RdpColors.CobaltBlueBright else RdpColors.TextSecondary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = kind.label,
                                                color = if (selected) RdpColors.CobaltBlueBright else RdpColors.TextSecondary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }

                                if (state.isLoadingGraphs) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(190.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        CircularProgressIndicator(
                                            color = RdpColors.CobaltBlue,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                } else {
                                    val series = state.serverGraphs?.seriesFor(state.selectedMetric).orEmpty()
                                    val unit = state.serverGraphs?.unitFor(state.selectedMetric) ?: state.selectedMetric.unit
                                    PerformanceAreaChart(
                                        points = series,
                                        metricKind = state.selectedMetric,
                                        unitOverride = unit,
                                        errorMessage = state.graphsError ?: state.serverGraphs?.diagnosticHint,
                                        onRetry = onRetryGraphs
                                    )
                                }
                            }
                        }
                    }
                }

                // CONFIGURATION Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Configuration")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            val osSubtitle = buildString {
                                append(server.distro.ifBlank { "Linux" })
                                server.installedDateShort?.let { append(" · installed $it") }
                            }
                            ConfigActionRow(
                                title = "Operating system",
                                subtitle = osSubtitle,
                                actionLabel = "Reinstall...",
                                enabled = !state.isServerActionBusy,
                                onAction = {
                                    onLoadDistros()
                                    showReinstallDialog = true
                                }
                            )
                            HairlineSeparator(startIndent = 16.dp)
                            ConfigActionRow(
                                title = "Plan",
                                subtitle = server.formattedPlanSummary,
                                actionLabel = "Upgrade...",
                                enabled = !state.isServerActionBusy,
                                onAction = {
                                    onLoadUpgradeOptions()
                                    showUpgradeDialog = true
                                }
                            )
                            HairlineSeparator(startIndent = 16.dp)
                            ConfigActionRow(
                                title = "Location",
                                subtitle = "${server.countryFlag} ${server.formattedLocation}",
                                actionLabel = "Move...",
                                enabled = !state.isServerActionBusy,
                                onAction = {
                                    onLoadRegionChangeOptions()
                                    showMoveDialog = true
                                }
                            )
                            HairlineSeparator(startIndent = 16.dp)
                            val softwareSubtitle = if (!server.software.isNullOrBlank()) {
                                "${server.software} · installed with the server"
                            } else {
                                "Manage installed apps & web console"
                            }
                            ConfigActionRow(
                                title = "Software",
                                subtitle = softwareSubtitle,
                                actionLabel = "Open",
                                enabled = true,
                                onAction = {
                                    val targetUrl = server.softwareUrl
                                        ?: "https://rdp.sh/dashboard/servers/${server.id}"
                                    if (!openSafeHttpsUrl(context, targetUrl)) {
                                        onCopyToast("Blocked unsafe or invalid URL")
                                    }
                                }
                            )
                        }
                    }
                }

                // PROTECTION & BACKUPS Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Protection & Backups")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            NavigationActionRow(
                                icon = Icons.Rounded.Backup,
                                tint = RdpColors.CobaltBlueBright,
                                bg = RdpColors.CobaltBlueBg,
                                title = "Backups",
                                subtitle = "Snapshots, schedules, slots & restore",
                                onClick = onOpenBackups
                            )
                            HairlineSeparator(startIndent = 64.dp)
                            NavigationActionRow(
                                icon = Icons.Rounded.Security,
                                tint = RdpColors.EmeraldGreen,
                                bg = RdpColors.EmeraldBg,
                                title = "Firewall",
                                subtitle = "Inbound & outbound port rules",
                                onClick = onOpenFirewall
                            )
                        }
                    }
                }

                // NETWORK & DETAILS Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Network & Details")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            // IPv4 row with Copy + Change IP button
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        copyToClipboard(context, "IPv4 Address", server.ipAddress)
                                        onCopyToast("IP copied: ${server.ipAddress}")
                                    }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IosSquircleIcon(
                                    icon = Icons.Rounded.Public,
                                    tint = RdpColors.CobaltBlueBright,
                                    backgroundColor = RdpColors.CobaltBlueBg,
                                    size = 32.dp,
                                    iconSize = 16.dp,
                                    cornerRadius = 8.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "IPv4 Address",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 12.sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = server.ipAddress,
                                            color = RdpColors.TextPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy IP",
                                            tint = RdpColors.TextTertiary,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                ActionPillButton(
                                    label = "Change IP...",
                                    enabled = !state.isServerActionBusy,
                                    onClick = {
                                        onLoadIpChangeOptions()
                                        showIpChangeDialog = true
                                    }
                                )
                            }

                            HairlineSeparator(startIndent = 58.dp)

                            // IPv6 row
                            if (!server.ipv6Address.isNullOrBlank()) {
                                DetailInfoRow(
                                    icon = Icons.Rounded.SwapHoriz,
                                    tint = RdpColors.SupportPurple,
                                    bg = RdpColors.SupportPurpleBg,
                                    label = "IPv6",
                                    value = server.ipv6Address,
                                    isMono = true,
                                    valueMaxLines = 2,
                                    trailingIcon = Icons.Rounded.ContentCopy,
                                    onClick = {
                                        copyToClipboard(context, "IPv6 Address", server.ipv6Address)
                                        onCopyToast("IPv6 copied")
                                    }
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IosSquircleIcon(
                                        icon = Icons.Rounded.SwapHoriz,
                                        tint = RdpColors.SupportPurple,
                                        backgroundColor = RdpColors.SupportPurpleBg,
                                        size = 32.dp,
                                        iconSize = 16.dp,
                                        cornerRadius = 8.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "IPv6",
                                            color = RdpColors.TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "Not enabled",
                                            color = RdpColors.TextTertiary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    ActionPillButton(
                                        label = "Enable",
                                        enabled = !state.isServerActionBusy,
                                        onClick = onEnableIpv6
                                    )
                                }
                            }

                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.Edit,
                                tint = RdpColors.CobaltBlueBright,
                                bg = RdpColors.CobaltBlueBg,
                                label = "rDNS",
                                value = server.rdns.ifBlank { "Not set" },
                                isMono = true,
                                valueMaxLines = 2,
                                enabled = !state.isServerActionBusy,
                                onClick = {
                                    editingField = "rdns"
                                    editInput = server.rdns
                                }
                            )
                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.CalendarMonth,
                                tint = RdpColors.AmberGold,
                                bg = RdpColors.AmberBg,
                                label = "Expires",
                                value = DateFormatting.formatDate(server.expiryDate)
                            )
                        }
                    }
                }

                // CREDENTIALS & QUICK CONNECT Section
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Access & Actions")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            if (!server.username.isNullOrBlank()) {
                                DetailInfoRow(
                                    icon = Icons.Rounded.Person,
                                    tint = RdpColors.CobaltBlueBright,
                                    bg = RdpColors.CobaltBlueBg,
                                    label = "Username",
                                    value = server.username,
                                    isMono = true,
                                    trailingIcon = Icons.Rounded.ContentCopy,
                                    onClick = {
                                        copyToClipboard(context, "Username", server.username)
                                        onCopyToast("Username copied")
                                    }
                                )
                                HairlineSeparator(startIndent = 58.dp)
                            }

                            if (!server.password.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            copyToClipboard(
                                                context = context,
                                                label = "Server Password",
                                                text = server.password,
                                                isSensitive = true
                                            )
                                            onCopyToast("Password copied")
                                        }
                                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IosSquircleIcon(
                                        icon = Icons.Rounded.Key,
                                        tint = RdpColors.AmberGold,
                                        backgroundColor = RdpColors.AmberBg,
                                        size = 32.dp,
                                        iconSize = 16.dp,
                                        cornerRadius = 8.dp
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = "Password",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = if (showPassword) server.password else "••••••••••••",
                                        style = MonoTextStyle,
                                        color = RdpColors.TextPrimary,
                                        textAlign = TextAlign.End,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy password",
                                        tint = RdpColors.TextTertiary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    IconButton(
                                        onClick = { showPassword = !showPassword },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password",
                                            tint = RdpColors.TextSecondary,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                HairlineSeparator(startIndent = 58.dp)
                            }

                            DetailInfoRow(
                                icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                tint = RdpColors.EmeraldGreen,
                                bg = RdpColors.EmeraldBg,
                                label = if (server.isWindows) "Connect via RDP" else "Connect via SSH",
                                value = server.ipAddress,
                                isMono = true,
                                onClick = {
                                    val safeHost = server.ipAddress.trim()
                                    val safeUser = (server.username?.trim()?.ifBlank { null } ?: "root")
                                    if (!SAFE_HOST_REGEX.matches(safeHost) || (!server.isWindows && !SAFE_USERNAME_REGEX.matches(safeUser))) {
                                        onCopyToast("Invalid server address or username")
                                        return@DetailInfoRow
                                    }
                                    val uri = if (server.isWindows) {
                                        Uri.parse("rdp://full%20address=s:$safeHost:3389")
                                    } else {
                                        Uri.parse("ssh://$safeUser@$safeHost")
                                    }
                                    val launched = runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                    }.isSuccess
                                    if (!launched) {
                                        val cmd = if (server.isWindows) safeHost else "ssh $safeUser@$safeHost"
                                        copyToClipboard(context, "Connection Command", cmd)
                                        onCopyToast("No RDP/SSH app installed — copied: $cmd")
                                    }
                                }
                            )
                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.Edit,
                                tint = RdpColors.CobaltBlueBright,
                                bg = RdpColors.CobaltBlueBg,
                                label = "Rename Hostname",
                                value = "Edit",
                                enabled = !state.isServerActionBusy,
                                onClick = {
                                    editingField = "hostname"
                                    editInput = server.hostname
                                }
                            )
                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.Autorenew,
                                tint = RdpColors.SupportPurple,
                                bg = RdpColors.SupportPurpleBg,
                                label = "Renew Subscription",
                                value = "Extend",
                                enabled = !state.isServerActionBusy,
                                onClick = { showRenewConfirm = true }
                            )
                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.Key,
                                tint = RdpColors.RoseRed,
                                bg = RdpColors.RoseBg,
                                label = "Reset Root / Admin Password",
                                value = "Reset",
                                enabled = !state.isServerActionBusy,
                                onClick = { showResetPwdConfirm = true }
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- DIALOGS ----

    if (showRestartConfirm) {
        IosConfirmDialog(
            title = "Restart ${server.shortHostname}?",
            message = "This will reboot the server and briefly interrupt active connections.",
            confirmText = "Restart Server",
            isDestructive = true,
            onConfirm = {
                showRestartConfirm = false
                onPowerAction("restart")
            },
            onDismiss = { showRestartConfirm = false }
        )
    }

    if (showStopConfirm) {
        IosConfirmDialog(
            title = "Stop ${server.shortHostname}?",
            message = "This will power off the server. It stays offline until you start it again.",
            confirmText = "Stop Server",
            isDestructive = true,
            onConfirm = {
                showStopConfirm = false
                onPowerAction("stop")
            },
            onDismiss = { showStopConfirm = false }
        )
    }

    if (showRenewConfirm) {
        val priceNote = server.monthlyPriceEur?.takeIf { it.isNotBlank() }?.let { " (€$it/month)" }.orEmpty()
        IosConfirmDialog(
            title = "Renew ${server.shortHostname}?",
            message = "Extends your server subscription by 1 billing period$priceNote. The renewal fee will be deducted from your account balance.",
            confirmText = "Renew Server",
            isDestructive = false,
            onConfirm = {
                showRenewConfirm = false
                onRenewServer()
            },
            onDismiss = { showRenewConfirm = false }
        )
    }

    if (showResetPwdConfirm) {
        IosConfirmDialog(
            title = "Reset Password?",
            message = "Generates a new Administrator/root password for ${server.hostname}.",
            confirmText = "Reset Password",
            isDestructive = true,
            onConfirm = {
                showResetPwdConfirm = false
                onResetPassword()
            },
            onDismiss = { showResetPwdConfirm = false }
        )
    }

    if (editingField != null) {
        val isHostname = editingField == "hostname"
        val canSave = editInput.trim().isNotEmpty()
        AlertDialog(
            onDismissRequest = { editingField = null },
            containerColor = RdpColors.DialogSurface,
            titleContentColor = RdpColors.TextPrimary,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = if (isHostname) "Rename Hostname" else "Update Reverse DNS",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = editInput,
                        onValueChange = { editInput = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = {
                            Text(
                                text = if (isHostname) "edge-01.acme.dev" else "ptr.example.com",
                                color = RdpColors.TextTertiary
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RdpColors.CobaltBlue,
                            unfocusedBorderColor = RdpColors.CardBorderStrong,
                            focusedTextColor = RdpColors.TextPrimary,
                            unfocusedTextColor = RdpColors.TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canSave,
                    onClick = {
                        val v = editInput.trim()
                        editingField = null
                        if (isHostname) onRenameHostname(v) else onUpdateRdns(v)
                    }
                ) {
                    Text(
                        text = "Save",
                        color = if (canSave) RdpColors.CobaltBlueBright else RdpColors.TextTertiary,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { editingField = null }) {
                    Text("Cancel", color = RdpColors.TextSecondary)
                }
            }
        )
    }

    if (showReinstallDialog) {
        ReinstallOsDialog(
            distros = state.distros,
            isLoading = state.isLoadingDistros,
            onConfirm = { distroId ->
                showReinstallDialog = false
                onReinstallServer(distroId)
            },
            onDismiss = { showReinstallDialog = false }
        )
    }

    if (showUpgradeDialog) {
        UpgradePlanDialog(
            options = state.upgradeOptions,
            isLoading = state.isLoadingUpgrade,
            onConfirm = { planId ->
                showUpgradeDialog = false
                onUpgradeServer(planId)
            },
            onDismiss = { showUpgradeDialog = false }
        )
    }

    if (showMoveDialog) {
        MoveServerDialog(
            options = state.regionChangeOptions,
            isLoading = state.isLoadingRegionChange,
            distros = state.distros,
            isLoadingDistros = state.isLoadingDistros,
            onLoadDistros = onLoadDistros,
            onConfirm = { regionId, method, distroId ->
                showMoveDialog = false
                onMoveServer(regionId, method, distroId)
            },
            onDismiss = { showMoveDialog = false }
        )
    }

    if (showIpChangeDialog) {
        ChangeIpDialog(
            options = state.ipChangeOptions,
            isLoading = state.isLoadingIpChange,
            onConfirm = { subnet ->
                showIpChangeDialog = false
                onChangeIp(subnet)
            },
            onDismiss = { showIpChangeDialog = false }
        )
    }
}

@Composable
private fun ConfigActionRow(
    title: String,
    subtitle: String,
    actionLabel: String,
    enabled: Boolean = true,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onAction)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = title,
                color = RdpColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = RdpColors.TextSecondary,
                fontSize = 12.5.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        ActionPillButton(label = actionLabel, enabled = enabled, onClick = onAction)
    }
}

@Composable
fun ActionPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (enabled) RdpColors.ActionButtonBg else RdpColors.ActionButtonBg.copy(alpha = 0.5f))
            .border(0.8.dp, Color(0x28FFFFFF), RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) RdpColors.TextPrimary else RdpColors.TextTertiary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun NavigationActionRow(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosSquircleIcon(
            icon = icon,
            tint = tint,
            backgroundColor = bg,
            size = 38.dp,
            iconSize = 19.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RdpColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                color = RdpColors.TextSecondary,
                fontSize = 12.5.sp
            )
        }
        ChevronRight()
    }
}

@Composable
private fun ReinstallOsDialog(
    distros: List<DistroOption>,
    isLoading: Boolean,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedId by remember(distros) { mutableStateOf(distros.firstOrNull()?.id) }
    var confirmedWipe by remember { mutableStateOf(false) }
    val canConfirm = selectedId != null && !isLoading

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Reinstall Operating System", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Warning: Reinstalling permanently erases all data on this server and issues a new password.",
                    color = RdpColors.RoseRed,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
                if (isLoading) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RdpColors.CobaltBlue, modifier = Modifier.size(24.dp))
                    }
                } else if (distros.isEmpty()) {
                    Text("No OS images available.", color = RdpColors.TextSecondary, fontSize = 13.sp)
                } else {
                    distros.forEach { d ->
                        val active = selectedId == d.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) RdpColors.CobaltBlueBg else RdpColors.ItemSurface)
                                .border(
                                    1.dp,
                                    if (active) RdpColors.CobaltBlueBorder else RdpColors.CardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .selectable(selected = active, role = Role.RadioButton) {
                                    if (selectedId != d.id) {
                                        selectedId = d.id
                                        confirmedWipe = false
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = d.name,
                                color = if (active) RdpColors.CobaltBlueBright else RdpColors.TextPrimary,
                                fontSize = 13.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                            if (d.isWindows) {
                                StatusPill("Win", RdpColors.CobaltBlueBright, RdpColors.CobaltBlueBg, showDot = false)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = {
                    if (!confirmedWipe) {
                        confirmedWipe = true
                    } else {
                        selectedId?.let(onConfirm)
                    }
                }
            ) {
                Text(
                    text = if (confirmedWipe) "Confirm Wipe & Reinstall" else "Reinstall",
                    color = if (canConfirm) RdpColors.RoseRed else RdpColors.TextTertiary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RdpColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun UpgradePlanDialog(
    options: UpgradeOptions?,
    isLoading: Boolean,
    onConfirm: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedPlanId by remember(options) { mutableStateOf(options?.plans?.firstOrNull { !it.isCurrent }?.id) }
    val canConfirm = selectedPlanId != null && !isLoading && options?.canUpgrade == true

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Upgrade Plan", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading || options == null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RdpColors.CobaltBlue, modifier = Modifier.size(24.dp))
                    }
                } else if (!options.canUpgrade || options.plans.isEmpty()) {
                    Text(
                        text = options.unavailableReason ?: "No higher plans available for upgrade.",
                        color = RdpColors.TextSecondary,
                        fontSize = 13.5.sp
                    )
                } else {
                    Text(
                        text = "Your files, server ID, and IP address remain unchanged. Prorated cost is deducted from balance.",
                        color = RdpColors.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                    options.plans.forEach { plan ->
                        val active = selectedPlanId == plan.id
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) RdpColors.CobaltBlueBg else RdpColors.ItemSurface)
                                .border(
                                    1.dp,
                                    if (active) RdpColors.CobaltBlueBorder else RdpColors.CardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .selectable(
                                    selected = active,
                                    enabled = !plan.isCurrent,
                                    role = Role.RadioButton
                                ) { selectedPlanId = plan.id }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = plan.name,
                                    color = RdpColors.TextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                plan.monthlyPriceEur?.let {
                                    Text(
                                        text = "€$it/mo",
                                        color = RdpColors.EmeraldGreen,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (plan.specsSummary.isNotBlank()) {
                                Text(
                                    text = plan.specsSummary,
                                    color = RdpColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            plan.upgradeCostEur?.let {
                                Text(
                                    text = "Due now: €$it",
                                    color = RdpColors.AmberGold,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { selectedPlanId?.let(onConfirm) }
            ) {
                Text(
                    text = "Upgrade",
                    color = if (canConfirm) RdpColors.CobaltBlueBright else RdpColors.TextTertiary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RdpColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun MoveServerDialog(
    options: RegionChangeOptions?,
    isLoading: Boolean,
    distros: List<DistroOption>,
    isLoadingDistros: Boolean,
    onLoadDistros: () -> Unit,
    onConfirm: (regionId: Int, method: String, distroId: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedRegionId by remember(options) {
        mutableStateOf(options?.regions?.firstOrNull { it.inStock && !it.isCurrent }?.id)
    }
    var method by remember { mutableStateOf("transfer") } // "transfer" or "fresh"
    var selectedDistroId by remember(distros) { mutableStateOf(distros.firstOrNull()?.id) }
    var confirmedFreshWipe by remember { mutableStateOf(false) }

    LaunchedEffect(method) {
        if (method == "fresh") {
            onLoadDistros()
        } else {
            confirmedFreshWipe = false
        }
    }

    val freshReady = method != "fresh" || (!isLoadingDistros && (distros.isEmpty() || selectedDistroId != null))
    val canConfirm = selectedRegionId != null && !isLoading && options?.canChange == true && freshReady

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Move Server Location", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isLoading || options == null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RdpColors.CobaltBlue, modifier = Modifier.size(24.dp))
                    }
                } else if (!options.canChange || options.regions.isEmpty()) {
                    Text(
                        text = options.unavailableReason ?: "Region transfer is currently unavailable for this server.",
                        color = RdpColors.TextSecondary,
                        fontSize = 13.5.sp
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("transfer" to "Keep Data", "fresh" to "Fresh Install").forEach { (key, label) ->
                            val active = method == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                    .selectable(selected = active, role = Role.RadioButton) {
                                        if (method != key) {
                                            method = key
                                            confirmedFreshWipe = false
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) Color.White else RdpColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Text(
                        text = if (method == "transfer") {
                            "Copies your disk to the target region (15–60 min) and assigns a new IP."
                        } else {
                            "Warning: Fresh install permanently erases all existing data and deploys a new OS in the target region."
                        },
                        color = if (method == "fresh") RdpColors.RoseRed else RdpColors.TextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                    options.priceEur?.let {
                        Text(
                            text = "Migration fee: €$it (deducted from balance)",
                            color = RdpColors.AmberGold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Text(
                        text = "TARGET REGION",
                        color = RdpColors.TextTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    options.regions.forEach { reg ->
                        val selectable = reg.inStock && !reg.isCurrent
                        val active = selectedRegionId == reg.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (active) RdpColors.CobaltBlueBg else RdpColors.ItemSurface)
                                .border(
                                    1.dp,
                                    if (active) RdpColors.CobaltBlueBorder else RdpColors.CardBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .selectable(
                                    selected = active,
                                    enabled = selectable,
                                    role = Role.RadioButton
                                ) {
                                    selectedRegionId = reg.id
                                    confirmedFreshWipe = false
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = reg.flag, fontSize = 16.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = reg.name,
                                    color = if (selectable) RdpColors.TextPrimary else RdpColors.TextTertiary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (reg.isCurrent) {
                                    Text("Current location", color = RdpColors.CobaltBlueBright, fontSize = 11.sp)
                                } else if (!reg.inStock) {
                                    Text("Out of stock", color = RdpColors.RoseRed, fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    if (method == "fresh") {
                        Text(
                            text = "OPERATING SYSTEM",
                            color = RdpColors.TextTertiary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (isLoadingDistros) {
                            Box(modifier = Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = RdpColors.CobaltBlue, modifier = Modifier.size(20.dp))
                            }
                        } else if (distros.isEmpty()) {
                            Text("Default OS image will be installed.", color = RdpColors.TextSecondary, fontSize = 12.sp)
                        } else {
                            distros.forEach { d ->
                                val active = selectedDistroId == d.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) RdpColors.CobaltBlueBg else RdpColors.ItemSurface)
                                        .border(
                                            1.dp,
                                            if (active) RdpColors.CobaltBlueBorder else RdpColors.CardBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .selectable(selected = active, role = Role.RadioButton) {
                                            selectedDistroId = d.id
                                            confirmedFreshWipe = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = d.name,
                                        color = if (active) RdpColors.CobaltBlueBright else RdpColors.TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = {
                    val regId = selectedRegionId ?: return@TextButton
                    if (method == "fresh" && !confirmedFreshWipe) {
                        confirmedFreshWipe = true
                    } else {
                        onConfirm(regId, method, if (method == "fresh") selectedDistroId else null)
                    }
                }
            ) {
                val label = when {
                    method == "fresh" && confirmedFreshWipe -> "Confirm Wipe & Move"
                    method == "fresh" -> "Wipe & Move"
                    else -> "Move Server"
                }
                val tint = if (!canConfirm) {
                    RdpColors.TextTertiary
                } else if (method == "fresh") {
                    RdpColors.RoseRed
                } else {
                    RdpColors.CobaltBlueBright
                }
                Text(label, color = tint, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RdpColors.TextSecondary)
            }
        }
    )
}

@Composable
private fun ChangeIpDialog(
    options: IpChangeOptions?,
    isLoading: Boolean,
    onConfirm: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedSubnet by remember(options) {
        mutableStateOf(options?.subnets?.firstOrNull { !it.isCurrent }?.subnet ?: options?.subnets?.firstOrNull()?.subnet)
    }
    val canConfirm = !isLoading && options?.canChange == true

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Change IPv4 Address", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading || options == null) {
                    Box(modifier = Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = RdpColors.CobaltBlue, modifier = Modifier.size(24.dp))
                    }
                } else if (!options.canChange) {
                    Text(
                        text = options.unavailableReason ?: "IP address change is currently unavailable.",
                        color = RdpColors.TextSecondary,
                        fontSize = 13.5.sp
                    )
                } else {
                    Text(
                        text = "Assigns a new IPv4 address from an available /24 subnet in the same datacenter.",
                        color = RdpColors.TextSecondary,
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp
                    )
                    options.priceEur?.let {
                        Text(
                            text = "One-time fee: €$it (deducted from balance)",
                            color = RdpColors.AmberGold,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    if (options.subnets.isEmpty()) {
                        Text(
                            text = "An available IP will be allocated automatically.",
                            color = RdpColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    } else {
                        options.subnets.forEach { sub ->
                            val active = selectedSubnet == sub.subnet
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (active) RdpColors.CobaltBlueBg else RdpColors.ItemSurface)
                                    .border(
                                        1.dp,
                                        if (active) RdpColors.CobaltBlueBorder else RdpColors.CardBorder,
                                        RoundedCornerShape(12.dp)
                                    )
                                    .selectable(selected = active, role = Role.RadioButton) {
                                        selectedSubnet = sub.subnet
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = sub.subnet,
                                        color = RdpColors.TextPrimary,
                                        fontSize = 13.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    val meta = buildString {
                                        sub.availableIps?.let { append("$it free IPs") }
                                        if (sub.isCurrent) {
                                            if (isNotEmpty()) append(" · ")
                                            append("Current subnet")
                                        }
                                    }
                                    if (meta.isNotBlank()) {
                                        Text(meta, color = RdpColors.TextSecondary, fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canConfirm,
                onClick = { onConfirm(selectedSubnet) }
            ) {
                Text(
                    text = "Change IP",
                    color = if (canConfirm) RdpColors.CobaltBlueBright else RdpColors.TextTertiary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RdpColors.TextSecondary)
            }
        }
    )
}

@Composable
fun DetailInfoRow(
    icon: ImageVector,
    tint: Color,
    bg: Color,
    label: String,
    value: String,
    isMono: Boolean = false,
    trailingIcon: ImageVector? = null,
    showChevron: Boolean? = null,
    enabled: Boolean = true,
    valueMaxLines: Int = 1,
    onClick: (() -> Unit)? = null
) {
    val resolvedShowChevron = showChevron ?: (onClick != null && trailingIcon == null)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick)
                else Modifier
            )
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosSquircleIcon(
            icon = icon,
            tint = tint,
            backgroundColor = bg,
            size = 32.dp,
            iconSize = 16.dp,
            cornerRadius = 8.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = label,
            color = if (enabled) RdpColors.TextSecondary else RdpColors.TextTertiary,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = if (enabled) RdpColors.TextPrimary else RdpColors.TextTertiary,
            fontSize = if (isMono) 12.5.sp else 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = if (isMono) FontFamily.Monospace else FontFamily.SansSerif,
            textAlign = TextAlign.End,
            maxLines = valueMaxLines,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = RdpColors.TextTertiary,
                modifier = Modifier.size(15.dp)
            )
        } else if (resolvedShowChevron) {
            Spacer(modifier = Modifier.width(4.dp))
            ChevronRight()
        }
    }
}
