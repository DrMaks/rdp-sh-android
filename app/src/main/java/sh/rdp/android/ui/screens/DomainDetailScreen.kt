package sh.rdp.android.ui.screens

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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.DnsRecord
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.components.DetailLoadingFallback
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.GroupedLazyItem
import sh.rdp.android.ui.components.HairlineSeparator
import sh.rdp.android.ui.components.IosConfirmDialog
import sh.rdp.android.ui.components.IosDetailTopBar
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.IosToggleSwitch
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.components.copyToClipboard
import sh.rdp.android.ui.theme.MonoTextStyle
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DomainDetailScreen(
    state: RdpUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleAutoRenew: (Boolean) -> Unit,
    onToggleWhoisPrivacy: (Boolean) -> Unit,
    onToggleTransferLock: (Boolean) -> Unit,
    onUpdateNameservers: (List<String>) -> Unit,
    onSaveDnsRecord: (existingId: String?, name: String, type: String, value: String, ttl: Int, priority: Int?) -> Unit,
    onDeleteDnsRecord: (String) -> Unit,
    onFetchAuthCode: () -> Unit,
    onDismissAuthCode: () -> Unit,
    onRenewDomain: () -> Unit,
    onCopyToast: (String) -> Unit
) {
    val domain = state.activeDomain
    if (domain == null) {
        DetailLoadingFallback(
            title = "Domain",
            isLoading = state.isLoadingDomainDetail,
            errorMessage = state.domainDetailError,
            onBack = onBack,
            onRefresh = onRefresh
        )
        return
    }

    val context = LocalContext.current
    var showEditNsDialog by remember { mutableStateOf(false) }
    var editingDnsRecord by remember { mutableStateOf<DnsRecord?>(null) }
    var showAddDnsDialog by remember { mutableStateOf(false) }
    var deletingDnsRecord by remember { mutableStateOf<DnsRecord?>(null) }
    var showRenewConfirm by remember { mutableStateOf(false) }

    val (statusTint, statusBg) = if (domain.isActive) {
        RdpColors.EmeraldGreen to RdpColors.EmeraldBg
    } else {
        RdpColors.AmberGold to RdpColors.AmberBg
    }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        IosDetailTopBar(
            title = domain.domainName,
            onBack = onBack,
            onRefresh = onRefresh,
            isRefreshing = state.isLoadingDomainDetail || state.isDomainActionBusy
        )

        if (state.isDomainActionBusy) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = RdpColors.CobaltBlueBright,
                trackColor = Color.Transparent
            )
        }

        PullToRefreshBox(
            isRefreshing = state.isLoadingDomainDetail,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = navBottom + 28.dp)
            ) {
                if (!state.domainDetailError.isNullOrBlank()) {
                    item(key = "domain_error") {
                        ErrorBannerCard(
                            message = state.domainDetailError,
                            modifier = Modifier.padding(bottom = 16.dp),
                            onRetry = onRefresh
                        )
                    }
                }

                // Hero Domain Card
                item(key = "hero") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IosSquircleIcon(
                                    icon = Icons.Rounded.Language,
                                    tint = RdpColors.EmeraldGreen,
                                    backgroundColor = RdpColors.EmeraldBg,
                                    size = 44.dp,
                                    iconSize = 22.dp,
                                    cornerRadius = 12.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = domain.domainName,
                                        color = RdpColors.TextPrimary,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${domain.provider.uppercase()} · #${domain.id}",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                StatusPill(
                                    text = domain.displayStatus,
                                    textColor = statusTint,
                                    backgroundColor = statusBg
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HairlineSeparator()
                            Spacer(modifier = Modifier.height(12.dp))

                            val daysText = domain.computedDaysLeft?.let { " · $it days remaining." } ?: "."
                            Text(
                                text = "Expires ${DateFormatting.formatDate(domain.expiryDate)}$daysText",
                                color = RdpColors.TextSecondary,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                }

                // Metadata Card
                item(key = "metadata") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    ) {
                        DetailInfoRow(
                            icon = Icons.Rounded.Badge,
                            tint = RdpColors.CobaltBlueBright,
                            bg = RdpColors.CobaltBlueBg,
                            label = "Provider",
                            value = domain.provider
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.CalendarMonth,
                            tint = RdpColors.EmeraldGreen,
                            bg = RdpColors.EmeraldBg,
                            label = "Registered",
                            value = DateFormatting.formatDate(domain.registrationDate)
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.EventBusy,
                            tint = RdpColors.RoseRed,
                            bg = RdpColors.RoseBg,
                            label = "Expires",
                            value = DateFormatting.formatDate(domain.expiryDate)
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.Schedule,
                            tint = RdpColors.AmberGold,
                            bg = RdpColors.AmberBg,
                            label = "Days left",
                            value = domain.computedDaysLeft?.toString() ?: "—"
                        )
                    }
                }

                // SETTINGS Section with iOS toggles
                item(key = "settings") {
                    Column(
                        modifier = Modifier.padding(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(title = "Settings")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            DomainSwitchRow(
                                title = "Auto-renew",
                                subtitle = "Automatically renew before expiry",
                                checked = domain.autoRenew,
                                enabled = !state.isDomainActionBusy,
                                onCheckedChange = onToggleAutoRenew
                            )
                            HairlineSeparator(startIndent = 16.dp)
                            DomainSwitchRow(
                                title = "WHOIS privacy",
                                subtitle = "Hide registrant details from public WHOIS",
                                checked = domain.whoisPrivacy,
                                enabled = !state.isDomainActionBusy,
                                onCheckedChange = onToggleWhoisPrivacy
                            )
                            HairlineSeparator(startIndent = 16.dp)
                            DomainSwitchRow(
                                title = "Transfer lock",
                                subtitle = "Prevent unauthorized domain transfers",
                                checked = domain.lockStatus,
                                enabled = !state.isDomainActionBusy,
                                onCheckedChange = onToggleTransferLock
                            )
                        }
                    }
                }

                // NAMESERVERS Section
                item(key = "nameservers") {
                    Column(
                        modifier = Modifier.padding(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(
                            title = "Nameservers",
                            trailing = {
                                if (domain.useRdpNameservers) {
                                    StatusPill(
                                        text = "RDP.sh",
                                        textColor = RdpColors.CobaltBlueBright,
                                        backgroundColor = RdpColors.CobaltBlueBg,
                                        showDot = false
                                    )
                                }
                            }
                        )

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (domain.useRdpNameservers) {
                                        "Served by RDP.sh — the DNS records below are live for this domain."
                                    } else {
                                        "Custom external nameservers configured for this domain."
                                    },
                                    color = RdpColors.TextSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp
                                )

                                val nsList = domain.nameservers.ifEmpty { listOf("ns1.rdp.sh", "ns2.rdp.sh") }
                                nsList.forEach { ns ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 40.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable(role = Role.Button) {
                                                copyToClipboard(context, "Nameserver", ns)
                                                onCopyToast("Copied $ns")
                                            }
                                            .padding(vertical = 6.dp, horizontal = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(RdpColors.EmeraldGreen)
                                        )
                                        Text(
                                            text = ns,
                                            color = RdpColors.TextPrimary,
                                            fontSize = 14.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy nameserver",
                                            tint = RdpColors.TextTertiary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }

                            HairlineSeparator()

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(enabled = !state.isDomainActionBusy, role = Role.Button) {
                                        showEditNsDialog = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    tint = RdpColors.CobaltBlueBright,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = "Edit nameservers",
                                    color = RdpColors.CobaltBlueBright,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // DNS RECORDS Header
                item(key = "dns_header") {
                    SectionHeader(
                        title = "DNS Records",
                        subtitle = "${state.dnsRecords.size} ${if (state.dnsRecords.size == 1) "record" else "records"}",
                        modifier = Modifier.padding(bottom = 10.dp),
                        trailing = {
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !state.isDomainActionBusy, role = Role.Button) {
                                        showAddDnsDialog = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = RdpColors.CobaltBlueBright,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Add",
                                    color = RdpColors.CobaltBlueBright,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    )
                }

                if (!state.dnsError.isNullOrBlank()) {
                    item(key = "dns_error") {
                        ErrorBannerCard(
                            message = state.dnsError,
                            modifier = Modifier.padding(bottom = 12.dp),
                            onRetry = onRefresh
                        )
                    }
                }

                if (state.dnsRecords.isEmpty()) {
                    if (state.dnsError.isNullOrBlank()) {
                        item(key = "dns_empty") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 18.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No DNS records yet. Tap + Add to create one.",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = state.dnsRecords,
                        key = { idx, rec -> "${rec.id}_$idx" }
                    ) { idx, rec ->
                        GroupedLazyItem(
                            index = idx,
                            totalCount = state.dnsRecords.size,
                            dividerStartIndent = 16.dp,
                            modifier = Modifier.padding(
                                bottom = if (idx == state.dnsRecords.lastIndex) 18.dp else 0.dp
                            )
                        ) {
                            DnsRecordRow(
                                record = rec,
                                enabled = !state.isDomainActionBusy,
                                onEdit = { editingDnsRecord = rec },
                                onCopy = {
                                    copyToClipboard(context, "DNS Record", rec.value)
                                    onCopyToast("Copied ${rec.value}")
                                },
                                onDelete = {
                                    if (state.confirmDangerActions) {
                                        deletingDnsRecord = rec
                                    } else {
                                        onDeleteDnsRecord(rec.id)
                                    }
                                }
                            )
                        }
                    }
                }

                // Additional Domain Actions (Renew & EPP Auth Code)
                item(key = "domain_actions") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Domain Actions")
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            DetailInfoRow(
                                icon = Icons.Rounded.Autorenew,
                                tint = RdpColors.EmeraldGreen,
                                bg = RdpColors.EmeraldBg,
                                label = "Renew Domain",
                                value = "+1 Year",
                                enabled = !state.isDomainActionBusy,
                                onClick = { showRenewConfirm = true }
                            )
                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.Key,
                                tint = RdpColors.AmberGold,
                                bg = RdpColors.AmberBg,
                                label = "Transfer Auth Code (EPP)",
                                value = "Reveal",
                                enabled = !state.isDomainActionBusy,
                                onClick = onFetchAuthCode
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRenewConfirm) {
        IosConfirmDialog(
            title = "Renew ${domain.domainName}?",
            message = "Extends domain registration by 1 year. The renewal fee will be deducted from your account balance.",
            confirmText = "Renew (+1 Year)",
            isDestructive = false,
            onConfirm = {
                showRenewConfirm = false
                onRenewDomain()
            },
            onDismiss = { showRenewConfirm = false }
        )
    }

    if (showEditNsDialog) {
        EditNameserversDialog(
            initial = domain.nameservers.ifEmpty { listOf("ns1.rdp.sh", "ns2.rdp.sh") },
            onSave = { updated ->
                showEditNsDialog = false
                onUpdateNameservers(updated)
            },
            onDismiss = { showEditNsDialog = false }
        )
    }

    if (showAddDnsDialog || editingDnsRecord != null) {
        DnsRecordEditorDialog(
            initial = editingDnsRecord,
            onSave = { name, type, value, ttl, prio ->
                val id = editingDnsRecord?.id
                showAddDnsDialog = false
                editingDnsRecord = null
                onSaveDnsRecord(id, name, type, value, ttl, prio)
            },
            onDismiss = {
                showAddDnsDialog = false
                editingDnsRecord = null
            }
        )
    }

    deletingDnsRecord?.let { rec ->
        IosConfirmDialog(
            title = "Delete ${rec.type} Record?",
            message = "Remove ${rec.name} → ${rec.value} from ${domain.domainName}?",
            confirmText = "Delete",
            isDestructive = true,
            onConfirm = {
                deletingDnsRecord = null
                onDeleteDnsRecord(rec.id)
            },
            onDismiss = { deletingDnsRecord = null }
        )
    }

    state.authCodeDialogText?.let { code ->
        AlertDialog(
            onDismissRequest = onDismissAuthCode,
            containerColor = RdpColors.DialogSurface,
            titleContentColor = RdpColors.TextPrimary,
            shape = RoundedCornerShape(22.dp),
            title = { Text("EPP Transfer Auth Code", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Use this authorization code to transfer ${domain.domainName} to another registrar.",
                        color = RdpColors.TextSecondary,
                        fontSize = 13.5.sp
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RdpColors.DialogSurfaceDeep)
                            .border(1.dp, RdpColors.CardBorderStrong, RoundedCornerShape(12.dp))
                            .padding(14.dp)
                    ) {
                        SelectionContainer {
                            Text(
                                text = code,
                                color = RdpColors.EmeraldGreen,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyToClipboard(context, "EPP Auth Code", code, isSensitive = true)
                    onCopyToast("Auth code copied")
                    onDismissAuthCode()
                }) {
                    Text("Copy", color = RdpColors.CobaltBlueBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissAuthCode) {
                    Text("Close", color = RdpColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun DomainSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = RdpColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = RdpColors.TextSecondary,
                fontSize = 12.5.sp
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        IosToggleSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

@Composable
private fun DnsRecordRow(
    record: DnsRecord,
    enabled: Boolean,
    onEdit: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val badgeColor = when (record.type.uppercase()) {
        "A", "AAAA" -> RdpColors.CobaltBlueBright
        "CNAME" -> RdpColors.EmeraldGreen
        "MX" -> RdpColors.SupportPurple
        "TXT" -> RdpColors.AmberGold
        else -> RdpColors.TextPrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onEdit)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.18f))
                        .border(0.6.dp, badgeColor.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = record.type,
                        color = badgeColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                Text(
                    text = record.name,
                    color = RdpColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            Text(
                text = record.value,
                style = MonoTextStyle.copy(fontSize = 12.sp),
                color = RdpColors.TextPrimary.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val meta = buildString {
                append("TTL ${record.ttl}s")
                record.priority?.let { append(" · Priority $it") }
            }
            Text(
                text = meta,
                color = RdpColors.TextTertiary,
                fontSize = 11.5.sp
            )
        }

        Box {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = enabled, role = Role.Button) { menuExpanded = true },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .border(1.dp, RdpColors.CardBorderStrong, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Record actions",
                        tint = if (enabled) RdpColors.TextSecondary else RdpColors.TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = RdpColors.DropdownSurface
            ) {
                DropdownMenuItem(
                    text = { Text("Edit Record", color = RdpColors.TextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Copy Value", color = RdpColors.TextPrimary) },
                    onClick = {
                        menuExpanded = false
                        onCopy()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = RdpColors.RoseRed) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun EditNameserversDialog(
    initial: List<String>,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var ns1 by remember { mutableStateOf(initial.getOrElse(0) { "ns1.rdp.sh" }) }
    var ns2 by remember { mutableStateOf(initial.getOrElse(1) { "ns2.rdp.sh" }) }
    var ns3 by remember { mutableStateOf(initial.getOrElse(2) { "" }) }
    val validNameservers = listOf(ns1, ns2, ns3).map { it.trim() }.filter { it.isNotEmpty() }
    val canSave = validNameservers.size >= 2

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Edit Nameservers", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NsField("Nameserver 1", ns1) { ns1 = it }
                NsField("Nameserver 2", ns2) { ns2 = it }
                NsField("Nameserver 3 (optional)", ns3) { ns3 = it }
                TextButton(
                    onClick = {
                        ns1 = "ns1.rdp.sh"
                        ns2 = "ns2.rdp.sh"
                        ns3 = ""
                    }
                ) {
                    Text("Reset to RDP.sh defaults", color = RdpColors.CobaltBlueBright, fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = { onSave(validNameservers) }
            ) {
                Text(
                    text = "Save",
                    color = if (canSave) RdpColors.CobaltBlueBright else RdpColors.TextTertiary,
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
private fun NsField(label: String, value: String, onValueChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, color = RdpColors.TextSecondary, fontSize = 12.sp) },
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = RdpColors.CobaltBlue,
            unfocusedBorderColor = RdpColors.CardBorderStrong,
            focusedTextColor = RdpColors.TextPrimary,
            unfocusedTextColor = RdpColors.TextPrimary
        )
    )
}

@Composable
private fun DnsRecordEditorDialog(
    initial: DnsRecord?,
    onSave: (name: String, type: String, value: String, ttl: Int, priority: Int?) -> Unit,
    onDismiss: () -> Unit
) {
    val types = listOf("A", "AAAA", "CNAME", "MX", "TXT", "NS", "SRV")
    var type by remember { mutableStateOf(initial?.type ?: "A") }
    var name by remember { mutableStateOf(initial?.name ?: "@") }
    var value by remember { mutableStateOf(initial?.value ?: "") }
    var ttl by remember { mutableStateOf((initial?.ttl ?: 3600).toString()) }
    var priority by remember { mutableStateOf(initial?.priority?.toString() ?: "") }
    val canSave = value.trim().isNotEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(
                text = if (initial == null) "Add DNS Record" else "Edit DNS Record",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    types.forEach { t ->
                        val active = type == t
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = active, role = Role.RadioButton) { type = t }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = t,
                                color = if (active) Color.White else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                NsField("Name (@ or subdomain)", name) { name = it }
                NsField("Value / Target", value) { value = it }
                OutlinedTextField(
                    value = ttl,
                    onValueChange = { ttl = it.filter { ch -> ch.isDigit() } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("TTL (seconds)", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RdpColors.CobaltBlue,
                        unfocusedBorderColor = RdpColors.CardBorderStrong,
                        focusedTextColor = RdpColors.TextPrimary,
                        unfocusedTextColor = RdpColors.TextPrimary
                    )
                )
                if (type == "MX" || type == "SRV") {
                    OutlinedTextField(
                        value = priority,
                        onValueChange = { priority = it.filter { ch -> ch.isDigit() } },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Priority", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RdpColors.CobaltBlue,
                            unfocusedBorderColor = RdpColors.CardBorderStrong,
                            focusedTextColor = RdpColors.TextPrimary,
                            unfocusedTextColor = RdpColors.TextPrimary
                        )
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        name.trim().ifBlank { "@" },
                        type,
                        value.trim(),
                        ttl.toIntOrNull() ?: 3600,
                        priority.toIntOrNull()
                    )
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
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RdpColors.TextSecondary)
            }
        }
    )
}
