package sh.rdp.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.TicketMessage
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.components.DetailLoadingFallback
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.GroupedLazyItem
import sh.rdp.android.ui.components.HairlineSeparator
import sh.rdp.android.ui.components.IosConfirmDialog
import sh.rdp.android.ui.components.IosDetailTopBar
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TicketDetailScreen(
    state: RdpUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenServer: (String) -> Unit,
    onSendReply: (String) -> Unit,
    onCloseTicket: () -> Unit
) {
    val ticket = state.activeTicket
    if (ticket == null) {
        DetailLoadingFallback(
            title = "Ticket",
            isLoading = state.isLoadingTicketDetail,
            errorMessage = state.ticketDetailError,
            onBack = onBack,
            onRefresh = onRefresh
        )
        return
    }

    var replyText by remember { mutableStateOf("") }
    var lastHandledReplyNonce by remember { mutableLongStateOf(state.replySentNonce) }
    var showCloseConfirm by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    var prevMessageCount by remember(ticket.id) { mutableIntStateOf(ticket.messages.size) }

    // Clear draft ONLY after reply succeeds (preserves draft if network fails)
    LaunchedEffect(state.replySentNonce) {
        if (state.replySentNonce != lastHandledReplyNonce) {
            lastHandledReplyNonce = state.replySentNonce
            replyText = ""
        }
    }

    // Auto-scroll to bottom when new messages arrive
    LaunchedEffect(ticket.id, ticket.messages.size) {
        if (ticket.messages.size > prevMessageCount && listState.layoutInfo.totalItemsCount > 0) {
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount - 1)
        }
        prevMessageCount = ticket.messages.size
    }

    val (statusColor, statusBg) = ticketStatusStyle(ticket)
    val (prioColor, prioBg) = ticketPriorityStyle(ticket.priority)
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val linkedServerLabel = remember(ticket.serverId, state.servers) {
        val srvId = ticket.serverId ?: return@remember null
        val matched = state.servers.firstOrNull { it.id == srvId }
        if (matched != null) "${matched.shortHostname} (#$srvId)" else "#$srvId"
    }

    Column(modifier = Modifier.fillMaxSize()) {
        IosDetailTopBar(
            title = "Ticket #${ticket.id}",
            onBack = onBack,
            onRefresh = onRefresh,
            isRefreshing = state.isLoadingTicketDetail
        )

        PullToRefreshBox(
            isRefreshing = state.isLoadingTicketDetail,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 6.dp,
                    bottom = if (ticket.isClosed) navBottom + 28.dp else 24.dp
                )
            ) {
                if (!state.ticketDetailError.isNullOrBlank()) {
                    item(key = "error") {
                        ErrorBannerCard(
                            message = state.ticketDetailError,
                            modifier = Modifier.padding(bottom = 16.dp),
                            onRetry = onRefresh
                        )
                    }
                }

                // Ticket Header Card
                item(key = "ticket_header") {
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IosSquircleIcon(
                                    icon = Icons.Rounded.ConfirmationNumber,
                                    tint = RdpColors.CobaltBlueBright,
                                    backgroundColor = RdpColors.CobaltBlueBg,
                                    size = 38.dp,
                                    iconSize = 19.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = "TICKET",
                                        color = RdpColors.TextTertiary,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                    Text(
                                        text = "#${ticket.id}",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 13.5.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }

                            Text(
                                text = ticket.title,
                                color = RdpColors.TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 24.sp
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatusPill(
                                    text = ticket.displayStatus,
                                    textColor = statusColor,
                                    backgroundColor = statusBg
                                )
                                StatusPill(
                                    text = ticket.displayPriority,
                                    textColor = prioColor,
                                    backgroundColor = prioBg,
                                    showDot = false
                                )
                            }
                        }
                    }
                }

                // DETAILS Card
                item(key = "details") {
                    Column(
                        modifier = Modifier.padding(bottom = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SectionHeader(title = "Details")

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            if (!ticket.serverId.isNullOrBlank() && linkedServerLabel != null) {
                                DetailInfoRow(
                                    icon = Icons.Rounded.Dns,
                                    tint = RdpColors.CobaltBlueBright,
                                    bg = RdpColors.CobaltBlueBg,
                                    label = "Server",
                                    value = linkedServerLabel,
                                    isMono = true,
                                    onClick = { onOpenServer(ticket.serverId) }
                                )
                                HairlineSeparator(startIndent = 58.dp)
                            }
                            DetailInfoRow(
                                icon = Icons.Rounded.CalendarMonth,
                                tint = RdpColors.EmeraldGreen,
                                bg = RdpColors.EmeraldBg,
                                label = "Created",
                                value = DateFormatting.formatDateTime(ticket.createdAt)
                            )
                            HairlineSeparator(startIndent = 58.dp)
                            DetailInfoRow(
                                icon = Icons.Rounded.Schedule,
                                tint = RdpColors.AmberGold,
                                bg = RdpColors.AmberBg,
                                label = "Updated",
                                value = DateFormatting.formatDateTime(ticket.updatedAt)
                            )
                        }
                    }
                }

                // CONVERSATION Header
                item(key = "conversation_header") {
                    SectionHeader(
                        title = "Conversation",
                        subtitle = "${ticket.messages.size} ${if (ticket.messages.size == 1) "message" else "messages"}",
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                if (ticket.messages.isEmpty()) {
                    item(key = "empty_messages") {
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
                                    text = "No messages in this thread yet.",
                                    color = RdpColors.TextSecondary,
                                    fontSize = 13.5.sp
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(
                        items = ticket.messages,
                        key = { idx, msg -> "${msg.id}_$idx" }
                    ) { idx, msg ->
                        GroupedLazyItem(
                            index = idx,
                            totalCount = ticket.messages.size,
                            dividerStartIndent = 0.dp,
                            modifier = Modifier.padding(
                                bottom = if (idx == ticket.messages.lastIndex) 18.dp else 0.dp
                            )
                        ) {
                            ConversationMessageRow(message = msg)
                        }
                    }
                }

                // Close Ticket Button
                if (!ticket.isClosed) {
                    item(key = "close_ticket") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(RdpColors.DangerButtonBg)
                                .border(1.dp, RdpColors.DangerButtonBorder, RoundedCornerShape(14.dp))
                                .clickable(enabled = !state.isSendingReply, role = Role.Button) {
                                    if (state.confirmDangerActions) {
                                        showCloseConfirm = true
                                    } else {
                                        onCloseTicket()
                                    }
                                }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Cancel,
                                    contentDescription = null,
                                    tint = RdpColors.RoseRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Close Ticket",
                                    color = RdpColors.RoseRed,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Bottom Glass Reply Bar — union(navigationBars, ime) prevents double gap when IME opens
        if (!ticket.isClosed) {
            val canSend = replyText.isNotBlank() && !state.isSendingReply
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xE810131B))
                    .border(0.6.dp, RdpColors.CardBorder)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    modifier = Modifier.weight(1f),
                    enabled = !state.isSendingReply,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    placeholder = {
                        Text(
                            text = "Write a reply...",
                            color = RdpColors.TextTertiary,
                            fontSize = 14.sp
                        )
                    },
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = RdpColors.CobaltBlue,
                        unfocusedBorderColor = RdpColors.CardBorderStrong,
                        focusedContainerColor = RdpColors.DialogSurface,
                        unfocusedContainerColor = RdpColors.DialogSurface,
                        focusedTextColor = RdpColors.TextPrimary,
                        unfocusedTextColor = RdpColors.TextPrimary
                    )
                )

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (canSend) RdpColors.CobaltBlue else RdpColors.ActionButtonBg
                        )
                        .clickable(enabled = canSend, role = Role.Button) {
                            onSendReply(replyText.trim())
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isSendingReply) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send reply",
                            tint = if (canSend) Color.White else RdpColors.TextTertiary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }
    }

    if (showCloseConfirm) {
        IosConfirmDialog(
            title = "Close Ticket #${ticket.id}?",
            message = "Once closed, you won't be able to post additional replies to this ticket.",
            confirmText = "Close Ticket",
            isDestructive = true,
            onConfirm = {
                showCloseConfirm = false
                onCloseTicket()
            },
            onDismiss = { showCloseConfirm = false }
        )
    }
}

@Composable
private fun ConversationMessageRow(message: TicketMessage) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .background(if (message.isSupport) Color(0x148B5CF6) else Color.Transparent)
    ) {
        if (message.isSupport) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(RdpColors.SupportAccentBar)
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IosSquircleIcon(
                    icon = if (message.isSupport) Icons.Rounded.SupportAgent else Icons.Rounded.Person,
                    tint = if (message.isSupport) RdpColors.SupportPurple else RdpColors.CobaltBlueBright,
                    backgroundColor = if (message.isSupport) RdpColors.SupportPurpleBg else RdpColors.CobaltBlueBg,
                    size = 32.dp,
                    iconSize = 17.dp,
                    cornerRadius = 9.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Text(
                            text = message.author,
                            color = RdpColors.TextPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (message.isSupport) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(RdpColors.SupportPurpleBg)
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Support",
                                    color = RdpColors.SupportPurple,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        } else if (message.isOpening) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color(0xFF262C3B))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = "Opening",
                                    color = RdpColors.TextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                    Text(
                        text = DateFormatting.formatDateTime(message.createdAt),
                        color = RdpColors.TextTertiary,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SelectionContainer {
                Text(
                    text = message.body,
                    color = RdpColors.TextPrimary.copy(alpha = 0.92f),
                    fontSize = 14.sp,
                    lineHeight = 20.5.sp
                )
            }
        }
    }
}
