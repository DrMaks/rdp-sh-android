package sh.rdp.android.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.BuildConfig
import sh.rdp.android.data.model.DateFormatting
import sh.rdp.android.data.model.MoneyFormatting
import sh.rdp.android.ui.RdpUiState
import sh.rdp.android.ui.components.ErrorBannerCard
import sh.rdp.android.ui.components.GlassCard
import sh.rdp.android.ui.components.HairlineSeparator
import sh.rdp.android.ui.components.IosConfirmDialog
import sh.rdp.android.ui.components.IosSquircleIcon
import sh.rdp.android.ui.components.IosToggleSwitch
import sh.rdp.android.ui.components.SectionHeader
import sh.rdp.android.ui.components.StatusPill
import sh.rdp.android.ui.components.openSafeHttpsUrl
import sh.rdp.android.ui.components.readClipboardText
import sh.rdp.android.ui.theme.RdpColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: RdpUiState,
    maskedApiKey: String,
    onRefresh: () -> Unit,
    onUpdateApiKey: (String) -> Unit,
    onClearAuthError: () -> Unit,
    onToggleDemoMode: () -> Unit,
    onSetHaptics: (Boolean) -> Unit,
    onSetConfirmDanger: (Boolean) -> Unit,
    onSetAutoRefresh: (Boolean) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var dialogOpenNonce by remember { mutableLongStateOf(state.apiKeyUpdatedNonce) }
    var newKeyInput by remember { mutableStateOf("") }
    var showNewKey by remember { mutableStateOf(false) }
    var showInvoices by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }

    // Close the Update API Key dialog automatically ONLY when verification succeeds
    LaunchedEffect(state.apiKeyUpdatedNonce) {
        if (showApiKeyDialog && state.apiKeyUpdatedNonce != dialogOpenNonce) {
            showApiKeyDialog = false
            newKeyInput = ""
            showNewKey = false
        }
    }

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    fun openApiKeyEditor() {
        newKeyInput = ""
        showNewKey = false
        dialogOpenNonce = state.apiKeyUpdatedNonce
        onClearAuthError()
        showApiKeyDialog = true
    }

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
            item {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.displaySmall,
                    color = RdpColors.TextPrimary
                )
            }

            if (!state.billingError.isNullOrBlank()) {
                item {
                    ErrorBannerCard(
                        message = state.billingError,
                        onRetry = onRefresh
                    )
                }
            }

            // ACCOUNT & BILLING Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Account & Billing")

                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IosSquircleIcon(
                                icon = Icons.Rounded.AccountBalanceWallet,
                                tint = RdpColors.EmeraldGreen,
                                backgroundColor = RdpColors.EmeraldBg,
                                size = 42.dp,
                                iconSize = 21.dp,
                                cornerRadius = 12.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Account Balance",
                                    color = RdpColors.TextSecondary,
                                    fontSize = 12.5.sp
                                )
                                Text(
                                    text = MoneyFormatting.formatCurrency(state.balance, "EUR"),
                                    color = RdpColors.TextPrimary,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusPill(
                                text = if (state.isDemoMode) "Demo Mode" else "Connected",
                                textColor = if (state.isDemoMode) RdpColors.AmberGold else RdpColors.EmeraldGreen,
                                backgroundColor = if (state.isDemoMode) RdpColors.AmberBg else RdpColors.EmeraldBg
                            )
                        }

                        HairlineSeparator(startIndent = 16.dp)

                        val chevronRotation by animateFloatAsState(
                            targetValue = if (showInvoices) 180f else 0f,
                            animationSpec = tween(200),
                            label = "invoicesChevron"
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { showInvoices = !showInvoices }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IosSquircleIcon(
                                icon = Icons.AutoMirrored.Rounded.ReceiptLong,
                                tint = RdpColors.CobaltBlueBright,
                                backgroundColor = RdpColors.CobaltBlueBg,
                                size = 32.dp,
                                iconSize = 16.dp,
                                cornerRadius = 8.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Billing Invoices",
                                color = RdpColors.TextSecondary,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${state.invoices.size} total",
                                color = RdpColors.TextPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (showInvoices) "Collapse invoices" else "Expand invoices",
                                tint = RdpColors.TextTertiary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer { rotationZ = chevronRotation }
                            )
                        }

                        AnimatedVisibility(visible = showInvoices) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RdpColors.DialogSurfaceDeep)
                            ) {
                                if (state.invoices.isEmpty()) {
                                    Text(
                                        text = "No invoices found",
                                        color = RdpColors.TextTertiary,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                } else {
                                    state.invoices.forEachIndexed { idx, inv ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = inv.invoiceNumber,
                                                    color = RdpColors.TextPrimary,
                                                    fontSize = 14.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = DateFormatting.formatDate(inv.createdAt),
                                                    color = RdpColors.TextTertiary,
                                                    fontSize = 12.sp
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = MoneyFormatting.formatCurrency(inv.amount, inv.currency),
                                                color = RdpColors.TextPrimary,
                                                fontSize = 14.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            val paid = inv.status.equals("paid", ignoreCase = true)
                                            StatusPill(
                                                text = inv.status.replaceFirstChar { it.uppercase() },
                                                textColor = if (paid) RdpColors.EmeraldGreen else RdpColors.AmberGold,
                                                backgroundColor = if (paid) RdpColors.EmeraldBg else RdpColors.AmberBg,
                                                showDot = false
                                            )
                                        }
                                        if (idx < state.invoices.lastIndex) {
                                            HairlineSeparator(startIndent = 16.dp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // API CONNECTION Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "API Authentication")
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        DetailInfoRow(
                            icon = Icons.Rounded.Key,
                            tint = RdpColors.CobaltBlueBright,
                            bg = RdpColors.CobaltBlueBg,
                            label = "API Key",
                            value = if (state.isDemoMode) "Demo" else maskedApiKey,
                            isMono = true,
                            onClick = { openApiKeyEditor() }
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.Science,
                            tint = RdpColors.AmberGold,
                            bg = RdpColors.AmberBg,
                            label = if (state.isDemoMode) "Connect Real API Key" else "Switch to Demo Mode",
                            value = if (state.isDemoMode) "Live" else "Demo",
                            onClick = {
                                if (state.isDemoMode) {
                                    openApiKeyEditor()
                                } else {
                                    onToggleDemoMode()
                                }
                            }
                        )
                    }
                }
            }

            // PREFERENCES Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Preferences")
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        SettingSwitchRow(
                            title = "Haptic feedback",
                            subtitle = "Subtle tactile response on tabs and controls",
                            checked = state.hapticsEnabled,
                            onCheckedChange = onSetHaptics
                        )
                        HairlineSeparator(startIndent = 16.dp)
                        SettingSwitchRow(
                            title = "Confirm dangerous actions",
                            subtitle = "Ask before stopping servers, closing tickets, or deleting DNS",
                            checked = state.confirmDangerActions,
                            onCheckedChange = onSetConfirmDanger
                        )
                        HairlineSeparator(startIndent = 16.dp)
                        SettingSwitchRow(
                            title = "Auto-refresh fleet",
                            subtitle = "Keep server states fresh when returning to app",
                            checked = state.autoRefreshEnabled,
                            onCheckedChange = onSetAutoRefresh
                        )
                    }
                }
            }

            // RESOURCES & ABOUT Section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Resources")
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        DetailInfoRow(
                            icon = Icons.Rounded.Language,
                            tint = RdpColors.SupportPurple,
                            bg = RdpColors.SupportPurpleBg,
                            label = "Web Dashboard",
                            value = "rdp.sh",
                            onClick = { openSafeHttpsUrl(context, "https://rdp.sh/dashboard") }
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.Description,
                            tint = RdpColors.CobaltBlueBright,
                            bg = RdpColors.CobaltBlueBg,
                            label = "API Documentation",
                            value = "v1 REST",
                            onClick = { openSafeHttpsUrl(context, "https://rdp.sh/docs") }
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.Shield,
                            tint = RdpColors.EmeraldGreen,
                            bg = RdpColors.EmeraldBg,
                            label = "Key Storage",
                            value = "AES-256"
                        )
                        HairlineSeparator(startIndent = 58.dp)
                        DetailInfoRow(
                            icon = Icons.Rounded.Code,
                            tint = RdpColors.TextSecondary,
                            bg = RdpColors.MutedBadgeBg,
                            label = "App Version",
                            value = "v${BuildConfig.VERSION_NAME}",
                            isMono = true
                        )
                    }
                }
            }

            // Sign Out Danger Button
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(RdpColors.DangerButtonBg)
                        .border(1.dp, RdpColors.DangerButtonBorder, RoundedCornerShape(14.dp))
                        .clickable(role = Role.Button) { showSignOutConfirm = true }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = RdpColors.RoseRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Sign Out",
                            color = RdpColors.RoseRed,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showApiKeyDialog) {
        val canConnect = newKeyInput.isNotBlank() && !state.isVerifyingAuth
        AlertDialog(
            onDismissRequest = {
                if (!state.isVerifyingAuth) {
                    onClearAuthError()
                    showApiKeyDialog = false
                }
            },
            containerColor = RdpColors.DialogSurface,
            titleContentColor = RdpColors.TextPrimary,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Update API Key", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Paste your RDP.sh API key from Dashboard → Settings → API.",
                        color = RdpColors.TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    OutlinedTextField(
                        value = newKeyInput,
                        onValueChange = {
                            newKeyInput = it
                            if (!state.authError.isNullOrBlank()) onClearAuthError()
                        },
                        enabled = !state.isVerifyingAuth,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("API secret key", color = RdpColors.TextTertiary) },
                        textStyle = TextStyle(
                            color = RdpColors.TextPrimary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp
                        ),
                        visualTransformation = if (showNewKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row {
                                IconButton(
                                    enabled = !state.isVerifyingAuth,
                                    onClick = {
                                        readClipboardText(context)?.let { pasted ->
                                            newKeyInput = pasted.trim()
                                            if (!state.authError.isNullOrBlank()) onClearAuthError()
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentPaste,
                                        contentDescription = "Paste API key",
                                        tint = RdpColors.TextSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = { showNewKey = !showNewKey }) {
                                    Icon(
                                        imageVector = if (showNewKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showNewKey) "Hide API key" else "Show API key",
                                        tint = RdpColors.TextSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                if (canConnect) onUpdateApiKey(newKeyInput.trim())
                            }
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RdpColors.CobaltBlue,
                            unfocusedBorderColor = RdpColors.CardBorderStrong,
                            focusedTextColor = RdpColors.TextPrimary,
                            unfocusedTextColor = RdpColors.TextPrimary
                        )
                    )
                    AnimatedVisibility(visible = !state.authError.isNullOrBlank()) {
                        Text(
                            text = state.authError.orEmpty(),
                            color = RdpColors.RoseRed,
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = canConnect,
                    onClick = { onUpdateApiKey(newKeyInput.trim()) }
                ) {
                    if (state.isVerifyingAuth) {
                        CircularProgressIndicator(
                            color = RdpColors.CobaltBlueBright,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "Connect",
                            color = if (canConnect) RdpColors.CobaltBlueBright else RdpColors.TextTertiary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.isVerifyingAuth,
                    onClick = {
                        onClearAuthError()
                        showApiKeyDialog = false
                    }
                ) {
                    Text(
                        text = "Cancel",
                        color = if (!state.isVerifyingAuth) RdpColors.TextSecondary else RdpColors.TextTertiary
                    )
                }
            }
        )
    }

    if (showSignOutConfirm) {
        IosConfirmDialog(
            title = "Sign Out?",
            message = "Your saved API key will be removed from this device.",
            confirmText = "Sign Out",
            isDestructive = true,
            onConfirm = {
                showSignOutConfirm = false
                onSignOut()
            },
            onDismiss = { showSignOutConfirm = false }
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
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
            onCheckedChange = onCheckedChange,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
