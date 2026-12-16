package sh.rdp.android.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.ServerFilter
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.GroupedLazyItem
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServersScreen(
    state: RdpUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (ServerFilter) -> Unit,
    onOpenServer: (String) -> Unit
) {
    val onlineCount = remember(state.servers) { state.servers.count { it.isRunning } }
    val offlineCount = remember(state.servers) { state.servers.count { it.isStopped } }
    val installingCount = remember(state.servers) { state.servers.count { it.isInstalling } }
    val totalCount = state.servers.size

    val filtered = remember(state.servers, state.serverFilter, state.serverSearch) {
        val q = state.serverSearch.trim()
        state.servers.filter { srv ->
            val matchesFilter = when (state.serverFilter) {
                ServerFilter.ALL -> true
                ServerFilter.RUNNING -> srv.isRunning
                ServerFilter.STOPPED -> srv.isStopped
                ServerFilter.INSTALLING -> srv.isInstalling
            }
            val matchesQuery = q.isEmpty() ||
                srv.hostname.contains(q, ignoreCase = true) ||
                srv.ipAddress.contains(q, ignoreCase = true) ||
                srv.node.contains(q, ignoreCase = true) ||
                srv.distro.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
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
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = navBottom + 96.dp)
        ) {
            // Title + Search Bar
            item(key = "header") {
                Column(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Servers",
                        style = MaterialTheme.typography.displaySmall,
                        color = RdpColors.TextPrimary
                    )
                    IosSearchBar(
                        query = state.serverSearch,
                        placeholder = "Search servers",
                        onQueryChange = onSearchChange
                    )
                }
            }

            if (!bannerError.isNullOrBlank()) {
                item(key = "error") {
                    ErrorBannerCard(
                        message = bannerError,
                        modifier = Modifier.padding(bottom = 16.dp),
                        onRetry = onRefresh
                    )
                }
            }

            // 3 Summary Metric Cards: Online / Offline / Total
            item(key = "kpi") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryKpiCard(
                        icon = Icons.Rounded.Bolt,
                        tint = RdpColors.EmeraldGreen,
                        count = onlineCount,
                        label = "Online",
                        selected = state.serverFilter == ServerFilter.RUNNING,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.serverFilter == ServerFilter.RUNNING) ServerFilter.ALL else ServerFilter.RUNNING
                            )
                        }
                    )
                    SummaryKpiCard(
                        icon = Icons.Rounded.DarkMode,
                        tint = RdpColors.RoseRed,
                        count = offlineCount,
                        label = "Offline",
                        selected = state.serverFilter == ServerFilter.STOPPED,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.serverFilter == ServerFilter.STOPPED) ServerFilter.ALL else ServerFilter.STOPPED
                            )
                        }
                    )
                    SummaryKpiCard(
                        icon = Icons.Rounded.Dns,
                        tint = RdpColors.CobaltBlueBright,
                        count = totalCount,
                        label = "Total",
                        selected = state.serverFilter == ServerFilter.ALL,
                        modifier = Modifier.weight(1f),
                        onClick = { onFilterChange(ServerFilter.ALL) }
                    )
                }
            }

            // Filter Pills with Embedded Counts
            item(key = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterCountPill(
                        icon = Icons.Rounded.GridView,
                        label = "All",
                        count = totalCount,
                        selected = state.serverFilter == ServerFilter.ALL,
                        onClick = { onFilterChange(ServerFilter.ALL) }
                    )
                    FilterCountPill(
                        icon = Icons.Rounded.Bolt,
                        label = "Running",
                        count = onlineCount,
                        selected = state.serverFilter == ServerFilter.RUNNING,
                        onClick = { onFilterChange(ServerFilter.RUNNING) }
                    )
                    FilterCountPill(
                        icon = Icons.Rounded.DarkMode,
                        label = "Stopped",
                        count = offlineCount,
                        selected = state.serverFilter == ServerFilter.STOPPED,
                        onClick = { onFilterChange(ServerFilter.STOPPED) }
                    )
                    if (installingCount > 0) {
                        FilterCountPill(
                            icon = Icons.Rounded.HourglassTop,
                            label = "Installing",
                            count = installingCount,
                            selected = state.serverFilter == ServerFilter.INSTALLING,
                            onClick = { onFilterChange(ServerFilter.INSTALLING) }
                        )
                    }
                }
            }

            // INSTANCES Header
            item(key = "instances_header") {
                SectionHeader(
                    title = "Instances",
                    subtitle = "${filtered.size} ${if (filtered.size == 1) "server" else "servers"}",
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            if (state.isLoading && state.servers.isEmpty()) {
                item(key = "loading") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = RdpColors.CobaltBlue,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            } else if (filtered.isEmpty()) {
                item(key = "empty") {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (state.servers.isEmpty()) "No servers provisioned yet" else "No servers match your filter",
                                color = RdpColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filtered,
                    key = { _, srv -> srv.id }
                ) { idx, server ->
                    GroupedLazyItem(
                        index = idx,
                        totalCount = filtered.size,
                        dividerStartIndent = 64.dp
                    ) {
                        ServerListRow(
                            server = server,
                            showFlag = true,
                            onClick = { onOpenServer(server.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IosSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(RdpColors.SearchBarBg.copy(alpha = 0.85f))
            .border(0.8.dp, RdpColors.CardBorder, CircleShape)
            .padding(start = 14.dp, end = if (query.isNotEmpty()) 2.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = RdpColors.TextSecondary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = placeholder,
                    color = RdpColors.TextSecondary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                textStyle = TextStyle(
                    color = RdpColors.TextPrimary,
                    fontSize = 15.sp
                ),
                cursorBrush = SolidColor(RdpColors.CobaltBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { onQueryChange("") },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear search",
                    tint = RdpColors.TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun SummaryKpiCard(
    icon: ImageVector,
    tint: Color,
    count: Int,
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val border by animateColorAsState(
        targetValue = if (selected) tint.copy(alpha = 0.45f) else RdpColors.CardBorder,
        animationSpec = tween(220),
        label = "kpiBorder"
    )
    GlassCard(
        modifier = modifier.then(
            if (onClick != null) {
                Modifier.semantics { this.selected = selected }
            } else Modifier
        ),
        cornerRadius = 16.dp,
        borderColor = border,
        onClick = onClick
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = count.toString(),
                color = RdpColors.TextPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                color = RdpColors.TextSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FilterCountPill(
    icon: ImageVector?,
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (selected) RdpColors.CobaltBlue else Color(0xFF1A1F2B),
        animationSpec = tween(200),
        label = "pillBg"
    )
    val badgeBg = if (selected) Color(0x3DFFFFFF) else Color(0xFF282F3E)

    Row(
        modifier = Modifier
            .heightIn(min = 38.dp)
            .clip(CircleShape)
            .background(bg)
            .border(
                0.8.dp,
                if (selected) Color(0x4DFFFFFF) else RdpColors.CardBorder,
                CircleShape
            )
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else RdpColors.TextPrimary,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            color = if (selected) Color.White else RdpColors.TextPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(badgeBg)
                .padding(horizontal = 6.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = count.toString(),
                color = if (selected) Color.White else RdpColors.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
