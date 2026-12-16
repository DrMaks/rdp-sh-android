package sh.rdp.android.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.Server
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.ServerFilter
import sh.rdp.android.ui.components.ChevronRight
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.HairlineSeparator
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.RdpCloudLogo
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.components.openSafeHttpsUrl
import sh.rdp.android.ui.theme.MonoTextStyle
import sh.rdp.android.ui.theme.RdpColors
import java.time.LocalTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: RdpUiState,
    onRefresh: () -> Unit,
    onOpenServer: (String) -> Unit,
    onSeeAllServers: (ServerFilter) -> Unit,
    onOpenTickets: () -> Unit
) {
    val context = LocalContext.current
    val totalCount = state.servers.size
    val runningCount = remember(state.servers) { state.servers.count { it.isRunning } }
    val stoppedCount = remember(state.servers) { state.servers.count { it.isStopped } }
    val onlineRatio = if (totalCount > 0) runningCount.toFloat() / totalCount.toFloat() else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = onlineRatio,
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "fleetProgress"
    )

    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bannerError = state.serversError ?: state.errorMessage

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = navBottom + 96.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top Large Title + Greeting + Brand Badge
            item {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Overview",
                        style = MaterialTheme.typography.displaySmall,
                        color = RdpColors.TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = greeting,
                                color = RdpColors.TextPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (state.isDemoMode) "Demo fleet · Manage your servers with ease"
                                else "Manage your servers with ease",
                                color = RdpColors.TextSecondary,
                                fontSize = 12.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            RdpCloudLogo(modifier = Modifier.size(22.dp))
                            Text(
                                text = "rdp.sh",
                                color = RdpColors.TextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.3).sp,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            if (!bannerError.isNullOrBlank()) {
                item {
                    ErrorBannerCard(
                        message = bannerError,
                        onRetry = onRefresh
                    )
                }
            }

            // "Your fleet" Hero Card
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
                                size = 40.dp,
                                iconSize = 20.dp,
                                cornerRadius = 12.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Your fleet",
                                    color = RdpColors.TextPrimary,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (state.isLoading && totalCount == 0) {
                                        "Loading fleet..."
                                    } else {
                                        "$totalCount ${if (totalCount == 1) "server" else "servers"}"
                                    },
                                    color = RdpColors.TextSecondary,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (state.isLoading && totalCount == 0) {
                                CircularProgressIndicator(
                                    color = RdpColors.CobaltBlueBright,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                val pillColor = when {
                                    totalCount > 0 && runningCount == totalCount -> RdpColors.EmeraldGreen
                                    runningCount > 0 -> RdpColors.AmberGold
                                    else -> RdpColors.RoseRed
                                }
                                val pillBg = when {
                                    totalCount > 0 && runningCount == totalCount -> RdpColors.EmeraldBg
                                    runningCount > 0 -> RdpColors.AmberBg
                                    else -> RdpColors.RoseBg
                                }
                                StatusPill(
                                    text = "$runningCount/$totalCount online",
                                    textColor = pillColor,
                                    backgroundColor = pillBg
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Animated Emerald Fleet Health Progress Bar
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(RdpColors.ActionButtonBg)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(animatedProgress.coerceIn(0f, 1f))
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(RdpColors.EmeraldProgress, RdpColors.EmeraldGreen)
                                        )
                                    )
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // 3 Metric Sub-cards: Total / Running / Stopped
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FleetStatTile(
                                icon = Icons.Rounded.Layers,
                                iconTint = RdpColors.CobaltBlueBright,
                                value = totalCount.toString(),
                                label = "Total",
                                modifier = Modifier.weight(1f),
                                onClick = { onSeeAllServers(ServerFilter.ALL) }
                            )
                            FleetStatTile(
                                icon = Icons.Rounded.Bolt,
                                iconTint = RdpColors.EmeraldGreen,
                                value = runningCount.toString(),
                                label = "Running",
                                modifier = Modifier.weight(1f),
                                onClick = { onSeeAllServers(ServerFilter.RUNNING) }
                            )
                            FleetStatTile(
                                icon = Icons.Rounded.DarkMode,
                                iconTint = RdpColors.RoseRed,
                                value = stoppedCount.toString(),
                                label = "Stopped",
                                modifier = Modifier.weight(1f),
                                onClick = { onSeeAllServers(ServerFilter.STOPPED) }
                            )
                        }
                    }
                }
            }

            // YOUR SERVERS Section (top 4 servers + "See all >")
            item {
                val preview = remember(state.servers) { state.servers.take(4) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "Your Servers",
                        subtitle = when {
                            state.isLoading && totalCount == 0 -> "Syncing instances..."
                            totalCount > 0 -> "Showing ${preview.size} of $totalCount"
                            else -> "No servers provisioned yet"
                        },
                        trailing = {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(role = Role.Button) { onSeeAllServers(ServerFilter.ALL) }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "See all",
                                    color = RdpColors.CobaltBlueBright,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                                ChevronRight(tint = RdpColors.CobaltBlueBright)
                            }
                        }
                    )

                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        if (state.isLoading && preview.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(
                                    color = RdpColors.CobaltBlue,
                                    strokeWidth = 2.2.dp,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        } else if (preview.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Pull down to refresh your fleet",
                                    color = RdpColors.TextSecondary,
                                    fontSize = 13.5.sp
                                )
                            }
                        } else {
                            preview.forEachIndexed { idx, server ->
                                ServerListRow(
                                    server = server,
                                    showFlag = false,
                                    onClick = { onOpenServer(server.id) }
                                )
                                if (idx < preview.lastIndex) {
                                    HairlineSeparator(startIndent = 64.dp)
                                }
                            }
                        }
                    }
                }
            }

            // QUICK ACTIONS Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Quick Actions")
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        QuickActionRow(
                            icon = Icons.Rounded.Refresh,
                            tint = RdpColors.CobaltBlueBright,
                            bg = RdpColors.CobaltBlueBg,
                            title = "Refresh Servers",
                            subtitle = "Update server status",
                            onClick = onRefresh
                        )
                        HairlineSeparator(startIndent = 64.dp)
                        QuickActionRow(
                            icon = Icons.Rounded.Language,
                            tint = RdpColors.SupportPurple,
                            bg = RdpColors.SupportPurpleBg,
                            title = "Open Dashboard",
                            subtitle = "View in browser",
                            onClick = { openSafeHttpsUrl(context, "https://rdp.sh/dashboard") }
                        )
                        HairlineSeparator(startIndent = 64.dp)
                        QuickActionRow(
                            icon = Icons.AutoMirrored.Rounded.HelpOutline,
                            tint = RdpColors.AmberGold,
                            bg = RdpColors.AmberBg,
                            title = "Get Support",
                            subtitle = "Contact RDP.sh support",
                            onClick = onOpenTickets
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FleetStatTile(
    icon: ImageVector,
    iconTint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(RdpColors.CardSubSurface)
            .border(0.8.dp, RdpColors.CardBorder, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            color = RdpColors.TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = RdpColors.TextSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ServerListRow(
    server: Server,
    showFlag: Boolean,
    onClick: () -> Unit
) {
    val (tint, bg) = when {
        server.isRunning -> RdpColors.EmeraldGreen to RdpColors.EmeraldBg
        server.isInstalling -> RdpColors.AmberGold to RdpColors.AmberBg
        else -> RdpColors.RoseRed to RdpColors.RoseBg
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosSquircleIcon(
            icon = Icons.Rounded.Dns,
            tint = tint,
            backgroundColor = bg,
            size = 38.dp,
            iconSize = 18.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = server.shortHostname,
                    color = RdpColors.TextPrimary,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showFlag) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = server.countryFlag, fontSize = 14.sp)
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = server.ipAddress,
                style = MonoTextStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        StatusPill(
            text = server.displayStatus,
            textColor = tint,
            backgroundColor = bg
        )
        Spacer(modifier = Modifier.width(6.dp))
        ChevronRight()
    }
}

@Composable
private fun QuickActionRow(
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
            iconSize = 18.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RdpColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = RdpColors.TextSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ChevronRight()
    }
}
