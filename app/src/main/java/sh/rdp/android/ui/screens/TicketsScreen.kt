package sh.rdp.android.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.MarkChatUnread
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.Server
import sh.rdp.android.data.model.Ticket
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.TicketFilter
import sh.rdp.android.ui.components.ChevronRight
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.GroupedLazyItem
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.components.copyToClipboard
import sh.rdp.android.ui.components.openSafeHttpsUrl
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketsScreen(
    state: RdpUiState,
    onRefresh: () -> Unit,
    onFilterChange: (TicketFilter) -> Unit,
    onOpenTicket: (String) -> Unit,
    onCreateTicket: (title: String, message: String, priority: String, serverId: String?) -> Unit,
    onDismissWebFallback: () -> Unit,
    onCopyToast: (String) -> Unit
) {
    val context = LocalContext.current
    var showCreateDialog by remember { mutableStateOf(false) }

    val allCount = state.tickets.size
    val openCount = remember(state.tickets) { state.tickets.count { !it.isClosed && !it.isAnswered } }
    val answeredCount = remember(state.tickets) { state.tickets.count { it.isAnswered } }
    val closedCount = remember(state.tickets) { state.tickets.count { it.isClosed } }

    val filtered = remember(state.tickets, state.ticketFilter) {
        state.tickets.filter { t ->
            when (state.ticketFilter) {
                TicketFilter.ALL -> true
                TicketFilter.OPEN -> !t.isClosed && !t.isAnswered
                TicketFilter.ANSWERED -> t.isAnswered
                TicketFilter.CLOSED -> t.isClosed
            }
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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tickets",
                        style = MaterialTheme.typography.displaySmall,
                        color = RdpColors.TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .clip(CircleShape)
                            .background(RdpColors.CobaltBlue)
                            .clickable(enabled = !state.isCreatingTicket, role = Role.Button) {
                                showCreateDialog = true
                            }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (state.isCreatingTicket) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Text(
                            text = "New",
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (!state.ticketsError.isNullOrBlank()) {
                item(key = "error") {
                    ErrorBannerCard(
                        message = state.ticketsError,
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
                        icon = Icons.Rounded.MarkChatUnread,
                        tint = RdpColors.CobaltBlueBright,
                        count = answeredCount,
                        label = "Answered",
                        selected = state.ticketFilter == TicketFilter.ANSWERED,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.ticketFilter == TicketFilter.ANSWERED) TicketFilter.ALL else TicketFilter.ANSWERED
                            )
                        }
                    )
                    SummaryKpiCard(
                        icon = Icons.Rounded.Forum,
                        tint = RdpColors.EmeraldGreen,
                        count = openCount,
                        label = "Open",
                        selected = state.ticketFilter == TicketFilter.OPEN,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.ticketFilter == TicketFilter.OPEN) TicketFilter.ALL else TicketFilter.OPEN
                            )
                        }
                    )
                    SummaryKpiCard(
                        icon = Icons.Rounded.CheckCircle,
                        tint = RdpColors.TextSecondary,
                        count = closedCount,
                        label = "Closed",
                        selected = state.ticketFilter == TicketFilter.CLOSED,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onFilterChange(
                                if (state.ticketFilter == TicketFilter.CLOSED) TicketFilter.ALL else TicketFilter.CLOSED
                            )
                        }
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
                        count = allCount,
                        selected = state.ticketFilter == TicketFilter.ALL,
                        onClick = { onFilterChange(TicketFilter.ALL) }
                    )
                    FilterCountPill(
                        icon = null,
                        label = "Answered",
                        count = answeredCount,
                        selected = state.ticketFilter == TicketFilter.ANSWERED,
                        onClick = { onFilterChange(TicketFilter.ANSWERED) }
                    )
                    FilterCountPill(
                        icon = null,
                        label = "Open",
                        count = openCount,
                        selected = state.ticketFilter == TicketFilter.OPEN,
                        onClick = { onFilterChange(TicketFilter.OPEN) }
                    )
                    FilterCountPill(
                        icon = null,
                        label = "Closed",
                        count = closedCount,
                        selected = state.ticketFilter == TicketFilter.CLOSED,
                        onClick = { onFilterChange(TicketFilter.CLOSED) }
                    )
                }
            }

            item(key = "tickets_header") {
                SectionHeader(
                    title = "Support Tickets",
                    subtitle = "${filtered.size} ${if (filtered.size == 1) "ticket" else "tickets"}",
                    modifier = Modifier.padding(bottom = 10.dp)
                )
            }

            if (state.isLoading && state.tickets.isEmpty()) {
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "No support tickets in this view",
                                color = RdpColors.TextSecondary,
                                fontSize = 14.sp
                            )
                            TextButton(onClick = { showCreateDialog = true }) {
                                Text(
                                    text = "+ Create Support Ticket",
                                    color = RdpColors.CobaltBlueBright,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(
                    items = filtered,
                    key = { _, ticket -> ticket.id }
                ) { idx, ticket ->
                    GroupedLazyItem(
                        index = idx,
                        totalCount = filtered.size,
                        dividerStartIndent = 64.dp
                    ) {
                        TicketListRow(
                            ticket = ticket,
                            onClick = { onOpenTicket(ticket.id) }
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateTicketDialog(
            servers = state.servers,
            onCreate = { title, message, priority, serverId ->
                showCreateDialog = false
                onCreateTicket(title, message, priority, serverId)
            },
            onDismiss = { showCreateDialog = false }
        )
    }

    state.ticketWebFallback?.let { draft ->
        AlertDialog(
            onDismissRequest = onDismissWebFallback,
            containerColor = RdpColors.DialogSurface,
            titleContentColor = RdpColors.TextPrimary,
            textContentColor = RdpColors.TextSecondary,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Submit on RDP.sh Web", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = draft.reason,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val combined = "Subject: ${draft.title}\n\n${draft.message}"
                    copyToClipboard(context, "Ticket Draft", combined)
                    onCopyToast("Ticket draft copied — opening dashboard")
                    onDismissWebFallback()
                    openSafeHttpsUrl(context, "https://rdp.sh/dashboard/tickets")
                }) {
                    Text("Copy & Open Web", color = RdpColors.CobaltBlueBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissWebFallback) {
                    Text("Cancel", color = RdpColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun CreateTicketDialog(
    servers: List<Server>,
    onCreate: (title: String, message: String, priority: String, serverId: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val priorities = listOf("low", "normal", "high", "emergency")
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("normal") }
    var selectedServerId by remember { mutableStateOf<String?>(null) }
    val canSubmit = title.isNotBlank() && message.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("New Support Ticket", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    label = { Text("Subject", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                    placeholder = { Text("Brief summary of the issue", color = RdpColors.TextTertiary) },
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RdpColors.CobaltBlue,
                        unfocusedBorderColor = RdpColors.CardBorderStrong,
                        focusedTextColor = RdpColors.TextPrimary,
                        unfocusedTextColor = RdpColors.TextPrimary
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "PRIORITY",
                    color = RdpColors.TextTertiary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    priorities.forEach { p ->
                        val active = priority == p
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = active, role = Role.RadioButton) { priority = p }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = p.replaceFirstChar { it.uppercase() },
                                color = if (active) Color.White else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (servers.isNotEmpty()) {
                    Text(
                        text = "RELATED SERVER (OPTIONAL)",
                        color = RdpColors.TextTertiary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val noneSelected = selectedServerId == null
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (noneSelected) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = noneSelected, role = Role.RadioButton) { selectedServerId = null }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "None",
                                color = if (noneSelected) Color.White else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        servers.forEach { srv ->
                            val active = selectedServerId == srv.id
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                    .selectable(selected = active, role = Role.RadioButton) { selectedServerId = srv.id }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = srv.shortHostname,
                                    color = if (active) Color.White else RdpColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    minLines = 3,
                    maxLines = 5,
                    label = { Text("Message", color = RdpColors.TextSecondary, fontSize = 12.sp) },
                    placeholder = { Text("Describe the issue in detail...", color = RdpColors.TextTertiary) },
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
                enabled = canSubmit,
                onClick = { onCreate(title.trim(), message.trim(), priority, selectedServerId) }
            ) {
                Text(
                    text = "Submit",
                    color = if (canSubmit) RdpColors.CobaltBlueBright else RdpColors.TextTertiary,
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
private fun TicketListRow(
    ticket: Ticket,
    onClick: () -> Unit
) {
    val (statusColor, statusBg) = ticketStatusStyle(ticket)
    val (prioColor, prioBg) = ticketPriorityStyle(ticket.priority)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosSquircleIcon(
            icon = Icons.Rounded.ConfirmationNumber,
            tint = statusColor,
            backgroundColor = statusBg,
            size = 38.dp,
            iconSize = 18.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "#${ticket.id}",
                    color = RdpColors.TextTertiary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    softWrap = false
                )
                Text(
                    text = "· ${DateFormatting.formatDateTime(ticket.updatedAt)}",
                    color = RdpColors.TextTertiary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = ticket.title,
                color = RdpColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(text = ticket.displayStatus, textColor = statusColor, backgroundColor = statusBg)
                StatusPill(
                    text = ticket.displayPriority,
                    textColor = prioColor,
                    backgroundColor = prioBg,
                    showDot = false
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        ChevronRight()
    }
}

fun ticketStatusStyle(ticket: Ticket) = when {
    ticket.isAnswered -> RdpColors.CobaltBlueBright to RdpColors.CobaltBlueBg
    ticket.isClosed -> RdpColors.TextSecondary to RdpColors.MutedBadgeBg
    else -> RdpColors.EmeraldGreen to RdpColors.EmeraldBg
}

fun ticketPriorityStyle(priority: String) = when (priority.lowercase()) {
    "emergency", "high", "urgent" -> RdpColors.RoseRed to RdpColors.RoseBg
    "low" -> RdpColors.TextSecondary to RdpColors.MutedBadgeBg
    else -> RdpColors.AmberGold to RdpColors.AmberBg
}
