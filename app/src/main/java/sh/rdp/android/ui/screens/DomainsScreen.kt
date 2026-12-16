package sh.rdp.android.ui.screens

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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.Domain
import sh.rdp.android.ui.DomainFilter
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.components.ChevronRight
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.GroupedLazyItem
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DomainsScreen(
    state: RdpUiState,
    onRefresh: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (DomainFilter) -> Unit,
    onOpenDomain: (String) -> Unit
) {
    val activeCount = remember(state.domains) { state.domains.count { it.isActive } }
    val expiringCount = remember(state.domains) {
        state.domains.count { it.isExpiringSoon || (it.computedDaysLeft ?: 999) <= 30 }
    }
    val totalCount = state.domains.size

    val filtered = remember(state.domains, state.domainFilter, state.domainSearch) {
        val q = state.domainSearch.trim()
        state.domains.filter { d ->
            val matchesFilter = when (state.domainFilter) {
                DomainFilter.ALL -> true
                DomainFilter.ACTIVE -> d.isActive
                DomainFilter.EXPIRING -> d.isExpiringSoon || (d.computedDaysLeft ?: 999) <= 30
            }
            val matchesQuery = q.isEmpty() ||
                d.domainName.contains(q, ignoreCase = true) ||
                d.provider.contains(q, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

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
            item(key = "header") {
                Column(
                    modifier = Modifier.padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Domains",
                        style = MaterialTheme.typography.displaySmall,
                        color = RdpColors.TextPrimary
                    )
                    IosSearchBar(
                        query = state.domainSearch,
                        placeholder = "Search domains",
                        onQueryChange = onSearchChange
                    )
                }
            }

            if (!state.domainsError.isNullOrBlank()) {
                item(key = "error") {
                    ErrorBannerCard(
                        message = state.domainsError,
                        modifier = Modifier.padding(bottom = 16.dp),
                        onRetry = onRefresh
                    )
                }
            }

            item(key = "kpi") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SummaryKpiCard(
                        icon = Icons.Rounded.CheckCircle,
                        tint = RdpColors.EmeraldGreen,
                        count = activeCount,
                        label = "Active",
                        selected = state.domainFilter == DomainFilter.ACTIVE,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.domainFilter == DomainFilter.ACTIVE) DomainFilter.ALL else DomainFilter.ACTIVE
                            )
                        }
                    )
                    SummaryKpiCard(
                        icon = Icons.Rounded.Schedule,
                        tint = RdpColors.AmberGold,
                        count = expiringCount,
                        label = "Expiring",
                        selected = state.domainFilter == DomainFilter.EXPIRING,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.domainFilter == DomainFilter.EXPIRING) DomainFilter.ALL else DomainFilter.EXPIRING
                            )
                        }
                    )
                    SummaryKpiCard(
                        icon = Icons.Rounded.Language,
                        tint = RdpColors.CobaltBlueBright,
                        count = totalCount,
                        label = "Total",
                        selected = state.domainFilter == DomainFilter.ALL,
                        modifier = Modifier.weight(1f),
                        onClick = { onFilterChange(DomainFilter.ALL) }
                    )
                }
            }

            item(key = "filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterCountPill(
                        icon = null,
                        label = "All",
                        count = totalCount,
                        selected = state.domainFilter == DomainFilter.ALL,
                        onClick = { onFilterChange(DomainFilter.ALL) }
                    )
                    FilterCountPill(
                        icon = null,
                        label = "Active",
                        count = activeCount,
                        selected = state.domainFilter == DomainFilter.ACTIVE,
                        onClick = { onFilterChange(DomainFilter.ACTIVE) }
                    )
                    FilterCountPill(
                        icon = null,
                        label = "Expiring",
                        count = expiringCount,
                        selected = state.domainFilter == DomainFilter.EXPIRING,
                        onClick = { onFilterChange(DomainFilter.EXPIRING) }
                    )
                }
            }

            item(key = "domains_header") {
                SectionHeader(
                    title = "Registered Domains",
                    subtitle = "${filtered.size} ${if (filtered.size == 1) "domain" else "domains"}",
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            if (state.isLoading && state.domains.isEmpty()) {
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
                                text = if (state.domains.isEmpty()) "No registered domains found" else "No domains match your filter",
                                color = RdpColors.TextSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filtered,
                    key = { _, d -> d.id.ifBlank { d.domainName } }
                ) { idx, domain ->
                    GroupedLazyItem(
                        index = idx,
                        totalCount = filtered.size,
                        dividerStartIndent = 64.dp
                    ) {
                        DomainListRow(
                            domain = domain,
                            onClick = { onOpenDomain(domain.id.ifBlank { domain.domainName }) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DomainListRow(
    domain: Domain,
    onClick: () -> Unit
) {
    val (tint, bg) = if (domain.isActive) {
        RdpColors.EmeraldGreen to RdpColors.EmeraldBg
    } else {
        RdpColors.AmberGold to RdpColors.AmberBg
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosSquircleIcon(
            icon = Icons.Rounded.Language,
            tint = tint,
            backgroundColor = bg,
            size = 38.dp,
            iconSize = 19.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = domain.domainName,
                color = RdpColors.TextPrimary,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Expires ${DateFormatting.formatDate(domain.expiryDate)} · ${domain.dnsRecordsCount} records",
                color = RdpColors.TextSecondary,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        StatusPill(
            text = domain.displayStatus,
            textColor = tint,
            backgroundColor = bg
        )
        Spacer(modifier = Modifier.width(6.dp))
        ChevronRight()
    }
}
