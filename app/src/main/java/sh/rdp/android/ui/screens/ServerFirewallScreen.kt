package sh.rdp.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.FirewallRule
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.components.DetailLoadingFallback
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.GroupedLazyItem
import sh.rdp.android.ui.components.IosConfirmDialog
import sh.rdp.android.ui.components.IosDetailTopBar
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.IosToggleSwitch
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerFirewallScreen(
    state: RdpUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onAddRule: (FirewallRule) -> Unit,
    onDeleteRule: (Int) -> Unit,
    onResetFirewall: () -> Unit
) {
    val server = state.activeServer
    val fw = state.firewallState

    if (server == null && fw == null) {
        DetailLoadingFallback(
            title = "Firewall",
            isLoading = state.isLoadingFirewall || state.isLoadingServerDetail,
            errorMessage = state.firewallError ?: state.serverDetailError,
            onBack = onBack,
            onRefresh = onRefresh
        )
        return
    }

    val titleHost = server?.shortHostname?.takeIf { it.isNotBlank() }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showDisableConfirm by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var deletingRule by remember { mutableStateOf<FirewallRule?>(null) }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        IosDetailTopBar(
            title = if (titleHost != null) "Firewall · $titleHost" else "Firewall",
            onBack = onBack,
            onRefresh = onRefresh,
            isRefreshing = state.isLoadingFirewall || state.isFirewallBusy
        )

        if (state.isLoadingFirewall && fw == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = RdpColors.CobaltBlue)
            }
            return
        }

        PullToRefreshBox(
            isRefreshing = state.isLoadingFirewall,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 28.dp)
            ) {
                val topError = state.firewallError ?: fw?.syncError
                if (!topError.isNullOrBlank()) {
                    item(key = "error") {
                        ErrorBannerCard(
                            message = topError,
                            modifier = Modifier.padding(bottom = 18.dp),
                            onRetry = onRefresh
                        )
                    }
                }

                if (fw != null) {
                    // Master Firewall Toggle Card
                    item(key = "master_toggle") {
                        GlassCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IosSquircleIcon(
                                    icon = Icons.Rounded.Security,
                                    tint = if (fw.enabled) RdpColors.EmeraldGreen else RdpColors.AmberGold,
                                    backgroundColor = if (fw.enabled) RdpColors.EmeraldBg else RdpColors.AmberBg,
                                    size = 40.dp,
                                    iconSize = 20.dp,
                                    cornerRadius = 11.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Cloud Firewall",
                                        color = RdpColors.TextPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (fw.enabled) "Active · ${fw.rules.size} configured rules" else "Disabled",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 12.5.sp
                                    )
                                }
                                IosToggleSwitch(
                                    checked = fw.enabled,
                                    enabled = !state.isFirewallBusy && (fw.canDisable || !fw.enabled),
                                    onCheckedChange = { enable ->
                                        if (!enable && state.confirmDangerActions) {
                                            showDisableConfirm = true
                                        } else {
                                            onToggleEnabled(enable)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Firewall Rules Header
                    item(key = "rules_header") {
                        SectionHeader(
                            title = "Firewall Rules",
                            subtitle = "${fw.rules.size} ${if (fw.rules.size == 1) "rule" else "rules"}",
                            modifier = Modifier.padding(bottom = 10.dp),
                            trailing = {
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !state.isFirewallBusy, role = Role.Button) {
                                            showAddRuleDialog = true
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
                                        text = "Add Rule",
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

                    if (fw.rules.isEmpty()) {
                        item(key = "empty_rules") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 18.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(26.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "No custom rules yet. Tap + Add Rule to allow or block ports.",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = fw.rules,
                            key = { idx, rule -> "${rule.pos}_${rule.type}_${rule.proto}_${rule.dport}_$idx" }
                        ) { idx, rule ->
                            GroupedLazyItem(
                                index = idx,
                                totalCount = fw.rules.size,
                                dividerStartIndent = 16.dp,
                                modifier = Modifier.padding(
                                    bottom = if (idx == fw.rules.lastIndex) 18.dp else 0.dp
                                )
                            ) {
                                FirewallRuleRow(
                                    rule = rule,
                                    enabled = !state.isFirewallBusy,
                                    onDelete = {
                                        if (state.confirmDangerActions) {
                                            deletingRule = rule
                                        } else {
                                            onDeleteRule(rule.pos)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    // Reset Firewall Button
                    item(key = "reset_firewall") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(RdpColors.DangerButtonBg)
                                .border(1.dp, RdpColors.DangerButtonBorder, RoundedCornerShape(14.dp))
                                .clickable(enabled = !state.isFirewallBusy, role = Role.Button) {
                                    showResetConfirm = true
                                }
                                .padding(vertical = 13.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    tint = RdpColors.RoseRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Reset Firewall to Defaults",
                                    color = RdpColors.RoseRed,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        AddFirewallRuleDialog(
            onSave = { rule ->
                showAddRuleDialog = false
                onAddRule(rule)
            },
            onDismiss = { showAddRuleDialog = false }
        )
    }

    if (showDisableConfirm) {
        IosConfirmDialog(
            title = "Disable Cloud Firewall?",
            message = "Disabling the firewall exposes all open ports on ${titleHost ?: "this server"} to the internet.",
            confirmText = "Disable Firewall",
            isDestructive = true,
            onConfirm = {
                showDisableConfirm = false
                onToggleEnabled(false)
            },
            onDismiss = { showDisableConfirm = false }
        )
    }

    if (showResetConfirm) {
        IosConfirmDialog(
            title = "Reset Firewall?",
            message = "Restores default RDP.sh firewall rules on ${titleHost ?: "this server"}. Custom rules will be removed.",
            confirmText = "Reset",
            isDestructive = true,
            onConfirm = {
                showResetConfirm = false
                onResetFirewall()
            },
            onDismiss = { showResetConfirm = false }
        )
    }

    deletingRule?.let { rule ->
        IosConfirmDialog(
            title = "Delete Firewall Rule #${rule.pos}?",
            message = "Remove ${rule.action} ${rule.type.uppercase()} ${rule.proto.uppercase()} ${rule.dport.ifBlank { "any" }}?",
            confirmText = "Delete",
            isDestructive = true,
            onConfirm = {
                deletingRule = null
                onDeleteRule(rule.pos)
            },
            onDismiss = { deletingRule = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FirewallRuleRow(
    rule: FirewallRule,
    enabled: Boolean,
    onDelete: () -> Unit
) {
    val isAccept = rule.action.equals("ACCEPT", ignoreCase = true)
    val actionColor = if (isAccept) RdpColors.EmeraldGreen else RdpColors.RoseRed
    val actionBg = if (isAccept) RdpColors.EmeraldBg else RdpColors.RoseBg

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                StatusPill(
                    text = rule.action.uppercase(),
                    textColor = actionColor,
                    backgroundColor = actionBg,
                    showDot = false,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                StatusPill(
                    text = rule.type.uppercase(),
                    textColor = RdpColors.CobaltBlueBright,
                    backgroundColor = RdpColors.CobaltBlueBg,
                    showDot = false,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                Text(
                    text = buildString {
                        append(rule.proto.uppercase().ifBlank { "ANY" })
                        if (rule.dport.isNotBlank()) append(" :${rule.dport}")
                    },
                    color = RdpColors.TextPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
            val meta = buildString {
                if (rule.source.isNotBlank() && rule.source != "any") append("From ${rule.source} · ")
                if (rule.comment.isNotBlank()) append(rule.comment) else append("Rule #${rule.pos}")
            }
            Text(
                text = meta,
                color = RdpColors.TextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!rule.syncError.isNullOrBlank()) {
                Text(
                    text = rule.syncError,
                    color = RdpColors.RoseRed,
                    fontSize = 11.5.sp
                )
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onDelete),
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
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete rule #${rule.pos}",
                    tint = if (enabled) RdpColors.RoseRed else RdpColors.TextTertiary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun AddFirewallRuleDialog(
    onSave: (FirewallRule) -> Unit,
    onDismiss: () -> Unit
) {
    var direction by remember { mutableStateOf("in") }
    var action by remember { mutableStateOf("ACCEPT") }
    var proto by remember { mutableStateOf("tcp") }
    var dport by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }

    val portRegex = remember { Regex("^\\d{1,5}(:\\d{1,5})?$") }
    val trimmedPort = dport.trim()
    val canSave = proto == "icmp" || (trimmedPort.isNotEmpty() && portRegex.matches(trimmedPort))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Add Firewall Rule", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Quick Presets
                Text("QUICK PRESETS", color = RdpColors.TextTertiary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        Triple("SSH 22", "tcp", "22"),
                        Triple("HTTP 80", "tcp", "80"),
                        Triple("HTTPS 443", "tcp", "443"),
                        Triple("RDP 3389", "tcp", "3389"),
                        Triple("WireGuard", "udp", "51820")
                    ).forEach { (label, p, port) ->
                        Box(
                            modifier = Modifier
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RdpColors.ChipSurface)
                                .clickable(role = Role.Button) {
                                    direction = "in"
                                    action = "ACCEPT"
                                    proto = p
                                    dport = port
                                    comment = "Allow $label"
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = RdpColors.CobaltBlueBright,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Direction
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("in" to "Inbound", "out" to "Outbound").forEach { (k, label) ->
                        val active = direction == k
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = active, role = Role.RadioButton) { direction = k }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (active) Color.White else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Action
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("ACCEPT", "DROP").forEach { act ->
                        val active = action == act
                        val activeColor = if (act == "ACCEPT") RdpColors.EmeraldGreen else RdpColors.RoseRed
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) activeColor.copy(alpha = 0.24f) else RdpColors.ChipSurface)
                                .border(1.dp, if (active) activeColor else Color.Transparent, RoundedCornerShape(8.dp))
                                .selectable(selected = active, role = Role.RadioButton) { action = act }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = act,
                                color = if (active) activeColor else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                // Protocol
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("tcp", "udp", "icmp").forEach { p ->
                        val active = proto == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = active, role = Role.RadioButton) { proto = p }
                                .padding(vertical = 7.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.uppercase(),
                                color = if (active) Color.White else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (proto != "icmp") {
                    OutlinedTextField(
                        value = dport,
                        onValueChange = { dport = it },
                        singleLine = true,
                        isError = trimmedPort.isNotEmpty() && !portRegex.matches(trimmedPort),
                        label = { Text("Port(s) e.g. 443 or 8000:8100", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RdpColors.CobaltBlue,
                            unfocusedBorderColor = RdpColors.CardBorderStrong,
                            errorBorderColor = RdpColors.RoseRed,
                            focusedTextColor = RdpColors.TextPrimary,
                            unfocusedTextColor = RdpColors.TextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    singleLine = true,
                    label = { Text("Source IP/CIDR (optional)", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RdpColors.CobaltBlue,
                        unfocusedBorderColor = RdpColors.CardBorderStrong,
                        focusedTextColor = RdpColors.TextPrimary,
                        unfocusedTextColor = RdpColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it },
                    singleLine = true,
                    label = { Text("Comment (optional)", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RdpColors.CobaltBlue,
                        unfocusedBorderColor = RdpColors.CardBorderStrong,
                        focusedTextColor = RdpColors.TextPrimary,
                        unfocusedTextColor = RdpColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = canSave,
                onClick = {
                    onSave(
                        FirewallRule(
                            pos = 0,
                            type = direction,
                            action = action,
                            proto = proto,
                            dport = if (proto == "icmp") "" else trimmedPort,
                            source = source.trim(),
                            comment = comment.trim(),
                            enabled = true
                        )
                    )
                }
            ) {
                Text(
                    text = "Add Rule",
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
