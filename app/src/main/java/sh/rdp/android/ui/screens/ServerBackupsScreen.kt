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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import sh.rdp.android.data.model.ServerBackup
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
import sh.rdp.android.ui.components.openSafeHttpsUrl
import sh.rdp.android.ui.theme.RdpColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ServerBackupsScreen(
    state: RdpUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onUpdateSchedule: (hourUtc: Int, retention: Int) -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: (String) -> Unit,
    onDownloadBackup: (String) -> Unit,
    onDeleteBackup: (String) -> Unit,
    onAddSlot: () -> Unit,
    onRemoveSlot: () -> Unit,
    onDismissDownloadUrl: () -> Unit,
    onCopyToast: (String) -> Unit
) {
    val server = state.activeServer
    val overview = state.backupOverview

    if (server == null && overview == null) {
        DetailLoadingFallback(
            title = "Backups",
            isLoading = state.isLoadingBackups || state.isLoadingServerDetail,
            errorMessage = state.backupError ?: state.serverDetailError,
            onBack = onBack,
            onRefresh = onRefresh
        )
        return
    }

    val titleHost = server?.shortHostname?.takeIf { it.isNotBlank() }
    val context = LocalContext.current

    var showDisableConfirm by remember { mutableStateOf(false) }
    var showAddSlotConfirm by remember { mutableStateOf(false) }
    var showRemoveSlotConfirm by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var restoringBackup by remember { mutableStateOf<ServerBackup?>(null) }
    var deletingBackup by remember { mutableStateOf<ServerBackup?>(null) }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(modifier = Modifier.fillMaxSize()) {
        IosDetailTopBar(
            title = if (titleHost != null) "Backups · $titleHost" else "Backups",
            onBack = onBack,
            onRefresh = onRefresh,
            isRefreshing = state.isLoadingBackups || state.isBackupBusy
        )

        if (state.isLoadingBackups && overview == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = RdpColors.CobaltBlue)
            }
            return
        }

        PullToRefreshBox(
            isRefreshing = state.isLoadingBackups,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = navBottom + 28.dp)
            ) {
                if (!state.backupError.isNullOrBlank()) {
                    item(key = "error") {
                        ErrorBannerCard(
                            message = state.backupError,
                            modifier = Modifier.padding(bottom = 18.dp),
                            onRetry = onRefresh
                        )
                    }
                }

                if (overview != null) {
                    // Automated backups toggle + slots summary
                    item(key = "summary") {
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
                                    icon = Icons.Rounded.Backup,
                                    tint = if (overview.enabled) RdpColors.EmeraldGreen else RdpColors.TextSecondary,
                                    backgroundColor = if (overview.enabled) RdpColors.EmeraldBg else RdpColors.MutedBadgeBg,
                                    size = 40.dp,
                                    iconSize = 20.dp,
                                    cornerRadius = 11.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Automated Backups",
                                        color = RdpColors.TextPrimary,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (overview.enabled) {
                                            "Daily at ${String.format(Locale.US, "%02d:00", overview.scheduleHourUtc)} UTC · Keep ${overview.retention}"
                                        } else {
                                            "1 free backup slot included with server"
                                        },
                                        color = RdpColors.TextSecondary,
                                        fontSize = 12.5.sp
                                    )
                                }
                                IosToggleSwitch(
                                    checked = overview.enabled,
                                    enabled = !state.isBackupBusy,
                                    onCheckedChange = { enable ->
                                        if (!enable && state.confirmDangerActions) {
                                            showDisableConfirm = true
                                        } else {
                                            onToggleEnabled(enable)
                                        }
                                    }
                                )
                            }

                            HairlineSeparator(startIndent = 16.dp)

                            // Slots row
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Backup Slots",
                                            color = RdpColors.TextPrimary,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                        Text(
                                            text = "${overview.backups.size}/${overview.totalSlots} used (${overview.freeSlots} free, ${overview.paidSlots} paid)",
                                            color = RdpColors.TextSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                                if (overview.paidSlots < overview.maxPaidSlots || overview.paidSlots > 0) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (overview.paidSlots < overview.maxPaidSlots) {
                                            val priceSuffix = overview.slotPriceEur?.let { " (€$it/mo)" }.orEmpty()
                                            ActionPillButton(
                                                label = "+ Slot$priceSuffix",
                                                enabled = !state.isBackupBusy,
                                                onClick = { showAddSlotConfirm = true }
                                            )
                                        }
                                        if (overview.paidSlots > 0) {
                                            ActionPillButton(
                                                label = "− Remove Paid Slot",
                                                enabled = !state.isBackupBusy,
                                                onClick = { showRemoveSlotConfirm = true }
                                            )
                                        }
                                    }
                                }
                            }

                            if (overview.enabled) {
                                HairlineSeparator(startIndent = 16.dp)
                                DetailInfoRow(
                                    icon = Icons.Rounded.Schedule,
                                    tint = RdpColors.CobaltBlueBright,
                                    bg = RdpColors.CobaltBlueBg,
                                    label = "Schedule & Retention",
                                    value = "${String.format(Locale.US, "%02d:00", overview.scheduleHourUtc)} UTC · ${overview.retention}",
                                    isMono = true,
                                    enabled = !state.isBackupBusy,
                                    onClick = { showScheduleDialog = true }
                                )
                            }
                        }
                    }

                    // Manual Snapshot action button
                    item(key = "create_manual") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 18.dp)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (!state.isBackupBusy) RdpColors.CobaltBlue
                                    else RdpColors.CobaltBlue.copy(alpha = 0.5f)
                                )
                                .clickable(enabled = !state.isBackupBusy, role = Role.Button) {
                                    onCreateBackup()
                                }
                                .padding(vertical = 14.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isBackupBusy) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Create Manual Backup Now",
                                        color = Color.White,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Backups Header
                    item(key = "backups_header") {
                        SectionHeader(
                            title = "Stored Backups",
                            subtitle = "${overview.backups.size} ${if (overview.backups.size == 1) "backup" else "backups"}",
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    if (overview.backups.isEmpty()) {
                        item(key = "empty_backups") {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(26.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (overview.enabled) "No backups created yet."
                                        else "Enable automated backups or create a manual snapshot above.",
                                        color = RdpColors.TextSecondary,
                                        fontSize = 13.5.sp
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = overview.backups,
                            key = { idx, bk -> "${bk.id}_$idx" }
                        ) { idx, bk ->
                            GroupedLazyItem(
                                index = idx,
                                totalCount = overview.backups.size,
                                dividerStartIndent = 64.dp
                            ) {
                                BackupRow(
                                    backup = bk,
                                    enabled = !state.isBackupBusy,
                                    onRestore = { restoringBackup = bk },
                                    onDownload = {
                                        val existingUrl = bk.downloadUrl
                                        if (!existingUrl.isNullOrBlank()) {
                                            if (!openSafeHttpsUrl(context, existingUrl)) {
                                                onCopyToast("Blocked unsafe or invalid download URL")
                                            }
                                        } else {
                                            onDownloadBackup(bk.id)
                                        }
                                    },
                                    onDelete = {
                                        if (state.confirmDangerActions) {
                                            deletingBackup = bk
                                        } else {
                                            onDeleteBackup(bk.id)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDisableConfirm) {
        IosConfirmDialog(
            title = "Disable Backups?",
            message = "Disabling backups permanently deletes all stored backups for ${titleHost ?: "this server"}.",
            confirmText = "Disable & Delete",
            isDestructive = true,
            onConfirm = {
                showDisableConfirm = false
                onToggleEnabled(false)
            },
            onDismiss = { showDisableConfirm = false }
        )
    }

    if (showAddSlotConfirm && overview != null) {
        val priceNote = overview.slotPriceEur?.let { " This adds €${it}/month to your billing." } ?: ""
        IosConfirmDialog(
            title = "Add Paid Backup Slot?",
            message = "Provision 1 additional backup slot for ${titleHost ?: "this server"}.$priceNote",
            confirmText = "Add Slot",
            isDestructive = false,
            onConfirm = {
                showAddSlotConfirm = false
                onAddSlot()
            },
            onDismiss = { showAddSlotConfirm = false }
        )
    }

    if (showRemoveSlotConfirm) {
        IosConfirmDialog(
            title = "Remove Paid Backup Slot?",
            message = "Remove 1 paid backup slot from ${titleHost ?: "this server"}? If stored backups exceed the new limit, the oldest snapshot may be deleted.",
            confirmText = "Remove Slot",
            isDestructive = true,
            onConfirm = {
                showRemoveSlotConfirm = false
                onRemoveSlot()
            },
            onDismiss = { showRemoveSlotConfirm = false }
        )
    }

    if (showScheduleDialog && overview != null) {
        BackupScheduleDialog(
            initialHour = overview.scheduleHourUtc,
            initialRetention = overview.retention,
            maxRetention = overview.totalSlots.coerceAtLeast(1),
            onSave = { hour, retention ->
                showScheduleDialog = false
                onUpdateSchedule(hour, retention)
            },
            onDismiss = { showScheduleDialog = false }
        )
    }

    restoringBackup?.let { bk ->
        IosConfirmDialog(
            title = "Restore Backup #${bk.id}?",
            message = "This overwrites the current server disk with the snapshot from ${DateFormatting.formatDateTime(bk.createdAt)}.",
            confirmText = "Restore",
            isDestructive = true,
            onConfirm = {
                restoringBackup = null
                onRestoreBackup(bk.id)
            },
            onDismiss = { restoringBackup = null }
        )
    }

    deletingBackup?.let { bk ->
        IosConfirmDialog(
            title = "Delete Backup #${bk.id}?",
            message = "Permanently remove this backup snapshot (${bk.displaySize})?",
            confirmText = "Delete",
            isDestructive = true,
            onConfirm = {
                deletingBackup = null
                onDeleteBackup(bk.id)
            },
            onDismiss = { deletingBackup = null }
        )
    }

    state.backupDownloadUrl?.let { url ->
        AlertDialog(
            onDismissRequest = onDismissDownloadUrl,
            containerColor = RdpColors.DialogSurface,
            titleContentColor = RdpColors.TextPrimary,
            textContentColor = RdpColors.TextSecondary,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Backup Download Ready", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Temporary VMDK export link (valid for 24 hours):",
                        fontSize = 13.sp,
                        color = RdpColors.TextSecondary
                    )
                    SelectionContainer {
                        Text(
                            text = url,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                            color = RdpColors.TextPrimary
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onDismissDownloadUrl()
                    if (!openSafeHttpsUrl(context, url)) {
                        onCopyToast("Blocked unsafe or invalid download URL")
                    }
                }) {
                    Text("Open Link", color = RdpColors.CobaltBlueBright, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    copyToClipboard(context, "Backup Download URL", url, isSensitive = true)
                    onCopyToast("Download URL copied")
                    onDismissDownloadUrl()
                }) {
                    Text("Copy URL", color = RdpColors.TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun BackupRow(
    backup: ServerBackup,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val (tint, bg) = if (backup.isReady) {
        RdpColors.EmeraldGreen to RdpColors.EmeraldBg
    } else {
        RdpColors.AmberGold to RdpColors.AmberBg
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 6.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosSquircleIcon(
            icon = Icons.Rounded.History,
            tint = tint,
            backgroundColor = bg,
            size = 38.dp,
            iconSize = 19.dp,
            cornerRadius = 10.dp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = DateFormatting.formatDateTime(backup.createdAt),
                    color = RdpColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                StatusPill(
                    text = backup.type.replaceFirstChar { it.uppercase() },
                    textColor = RdpColors.CobaltBlueBright,
                    backgroundColor = RdpColors.CobaltBlueBg,
                    showDot = false
                )
            }
            Text(
                text = "#${backup.id} · ${backup.displaySize} · ${backup.status.replaceFirstChar { it.uppercase() }}",
                color = RdpColors.TextSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
                        contentDescription = "Backup actions",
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
                    text = { Text("Restore Server", color = RdpColors.TextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.Restore, null, tint = RdpColors.AmberGold, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onRestore()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Download VMDK", color = RdpColors.TextPrimary) },
                    leadingIcon = { Icon(Icons.Rounded.CloudDownload, null, tint = RdpColors.CobaltBlueBright, modifier = Modifier.size(18.dp)) },
                    onClick = {
                        menuExpanded = false
                        onDownload()
                    }
                )
                DropdownMenuItem(
                    text = { Text("Delete Backup", color = RdpColors.RoseRed) },
                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = RdpColors.RoseRed, modifier = Modifier.size(18.dp)) },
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
private fun BackupScheduleDialog(
    initialHour: Int,
    initialRetention: Int,
    maxRetention: Int,
    onSave: (hourUtc: Int, retention: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var hour by remember { mutableIntStateOf(initialHour) }
    var retention by remember { mutableIntStateOf(initialRetention.coerceIn(1, maxRetention)) }
    val hourChoices = listOf(0, 2, 3, 4, 6, 9, 12, 15, 18, 21)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        shape = RoundedCornerShape(22.dp),
        title = { Text("Backup Schedule", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("DAILY TIME (UTC)", color = RdpColors.TextTertiary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    hourChoices.forEach { h ->
                        val active = hour == h
                        Box(
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = active, role = Role.RadioButton) { hour = h }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:00", h),
                                color = if (active) Color.White else RdpColors.TextSecondary,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                Text("RETENTION (MAX BACKUPS TO KEEP)", color = RdpColors.TextTertiary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (1..maxRetention).forEach { r ->
                        val active = retention == r
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) RdpColors.CobaltBlue else RdpColors.ChipSurface)
                                .selectable(selected = active, role = Role.RadioButton) { retention = r }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = r.toString(),
                                color = if (active) Color.White else RdpColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(hour, retention) }) {
                Text("Save", color = RdpColors.CobaltBlueBright, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RdpColors.TextSecondary)
            }
        }
    )
}
