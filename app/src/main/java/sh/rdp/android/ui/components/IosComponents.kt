package sh.rdp.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.ui.theme.RdpColors
import kotlin.math.roundToInt

/**
 * Ambient atmospheric obsidian backdrop that smoothly crossfades the top aura glow
 * between screens (Ocean Blue on Home, Cyan Teal on Servers, Violet on Tickets, Emerald on Domains).
 */
@Composable
fun AmbientBackdrop(
    glowLeft: Color,
    glowRight: Color,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val animatedLeft by animateColorAsState(
        targetValue = glowLeft,
        animationSpec = tween(durationMillis = 520),
        label = "glowLeft"
    )
    val animatedRight by animateColorAsState(
        targetValue = glowRight,
        animationSpec = tween(durationMillis = 520),
        label = "glowRight"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(RdpColors.ObsidianBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Left upper radial aura
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedLeft.copy(alpha = 0.62f),
                        animatedLeft.copy(alpha = 0.18f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.04f),
                    radius = size.width * 1.15f
                )
            )
            // Right upper radial aura
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedRight.copy(alpha = 0.48f),
                        animatedRight.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.92f, size.height * 0.10f),
                    radius = size.width * 0.95f
                )
            )
        }
        content()
    }
}

/**
 * Dark glassmorphic card matching iOS grouped containers with subtle specular border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    backgroundColor: Color = RdpColors.CardSurface,
    borderColor: Color = RdpColors.CardBorder,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "cardScale"
    )

    Surface(
        modifier = modifier
            .scale(scale)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick
                    )
                } else Modifier
            ),
        shape = RoundedCornerShape(cornerRadius),
        color = backgroundColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(content = content)
    }
}

@Composable
fun HairlineSeparator(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.6.dp,
        color = RdpColors.HairlineDivider
    )
}

/**
 * Rounded-square tinted icon container matching iOS overview/list/detail icons.
 */
@Composable
fun IosSquircleIcon(
    icon: ImageVector,
    tint: Color,
    backgroundColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    iconSize: Dp = 18.dp,
    cornerRadius: Dp = 10.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(backgroundColor)
            .border(0.8.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Status capsule badge with glowing status dot ("• Running", "• Stopped", "• Active", "• Answered").
 */
@Composable
fun StatusPill(
    text: String,
    textColor: Color,
    backgroundColor: Color,
    showDot: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(backgroundColor)
            .border(0.7.dp, textColor.copy(alpha = 0.24f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(textColor)
            )
        }
        Text(
            text = text,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = RdpColors.SectionLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = RdpColors.TextTertiary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        trailing?.invoke()
    }
}

@Composable
fun ChevronRight(tint: Color = RdpColors.TextTertiary) {
    Icon(
        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(18.dp)
    )
}

/**
 * Authentic iOS Cupertino-style animated toggle switch with cobalt-blue active track and haptic feedback.
 */
@Composable
fun IosToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val trackColor by animateColorAsState(
        targetValue = if (checked) RdpColors.CobaltBlue else Color(0xFF2D3342),
        animationSpec = tween(220),
        label = "switchTrack"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 22.dp else 2.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "switchThumb"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = { next ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(50.dp)
                .height(30.dp)
                .clip(CircleShape)
                .background(trackColor.copy(alpha = if (enabled) 1f else 0.45f)),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset(thumbOffset.roundToPx(), 0) }
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        }
    }
}

/**
 * Official RDP.sh minimalist cloud + 3 vertical bars brand mark rendered sharply in Canvas.
 */
@Composable
fun RdpCloudLogo(
    modifier: Modifier = Modifier,
    color: Color = Color.White
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sx = w / 108f
        val sy = h / 108f
        // Center artwork bounding box X[9.75..97.25] (cx=53.5), Y[5.75..90.0] (cy=47.875) into 108x108
        val dx = 0.5f * sx
        val dy = 6.125f * sy

        val cloudPath = Path().apply {
            moveTo(29f * sx + dx, 76f * sy + dy)
            cubicTo(19f * sx + dx, 73f * sy + dy, 14f * sx + dx, 64f * sy + dy, 15f * sx + dx, 54f * sy + dy)
            cubicTo(16f * sx + dx, 45f * sy + dy, 21f * sx + dx, 39f * sy + dy, 28f * sx + dx, 36f * sy + dy)
            cubicTo(26f * sx + dx, 22f * sy + dy, 36f * sx + dx, 11f * sy + dy, 50f * sx + dx, 11f * sy + dy)
            cubicTo(61f * sx + dx, 11f * sy + dy, 71f * sx + dx, 18f * sy + dy, 74f * sx + dx, 28f * sy + dy)
            cubicTo(84f * sx + dx, 30f * sy + dy, 92f * sx + dx, 39f * sy + dy, 92f * sx + dx, 50f * sy + dy)
            cubicTo(92f * sx + dx, 61f * sy + dy, 86f * sx + dx, 70f * sy + dy, 77f * sx + dx, 74f * sy + dy)
        }
        drawPath(
            path = cloudPath,
            color = color,
            style = Stroke(
                width = 10.5f * sx,
                cap = StrokeCap.Butt,
                join = StrokeJoin.Round
            )
        )

        drawRoundRect(
            color = color,
            topLeft = Offset(31f * sx + dx, 59f * sy + dy),
            size = Size(11f * sx, 24f * sy),
            cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(48.5f * sx + dx, 66f * sy + dy),
            size = Size(11f * sx, 24f * sy),
            cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy)
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(66f * sx + dx, 59f * sy + dy),
            size = Size(11f * sx, 24f * sy),
            cornerRadius = CornerRadius(1.2f * sx, 1.2f * sy)
        )
    }
}

/**
 * Centered iOS navigation header bar with Back chevron and optional refresh/trailing button.
 */
@Composable
fun IosDetailTopBar(
    title: String,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    isRefreshing: Boolean = false
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBack()
                }
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0x24FFFFFF))
                    .border(0.8.dp, Color(0x1EFFFFFF), CircleShape)
                    .padding(start = 6.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = RdpColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Back",
                    color = RdpColors.TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        Text(
            text = title,
            color = RdpColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
        )

        if (onRefresh != null) {
            val rotation = if (isRefreshing) {
                val transition = rememberInfiniteTransition(label = "refreshSpin")
                transition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 900, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "refreshAngle"
                ).value
            } else {
                0f
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(enabled = !isRefreshing, role = Role.Button) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onRefresh()
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0x20FFFFFF))
                        .border(0.8.dp, Color(0x1EFFFFFF), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = if (isRefreshing) "Refreshing" else "Refresh",
                        tint = if (isRefreshing) RdpColors.CobaltBlueBright else RdpColors.TextPrimary,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = rotation }
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.width(48.dp))
        }
    }
}

enum class RdpTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SERVERS("Servers", Icons.Rounded.Dns),
    TICKETS("Tickets", Icons.Rounded.Forum),
    DOMAINS("Domains", Icons.Rounded.Language),
    SETTINGS("Settings", Icons.Rounded.Settings)
}

/**
 * Floating iOS 26 Liquid Glass Pill Bottom Dock with spring-animated sliding active pill,
 * matching 03-servers.png bottom bar.
 */
@Composable
fun LiquidGlassBottomBar(
    selectedTab: RdpTab,
    onSelectTab: (RdpTab) -> Unit,
    openTicketsCount: Int = 0,
    modifier: Modifier = Modifier
) {
    val tabs = RdpTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var innerWidthPx by remember { mutableIntStateOf(0) }
    val itemWidthPx = if (innerWidthPx > 0) innerWidthPx.toFloat() / tabs.size else 0f
    val itemWidthDp = with(density) { itemWidthPx.toDp() }
    val animatedIndex by animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "dockIndicator"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 66.dp)
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(34.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xE6222834),
                            RdpColors.DockBg
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            RdpColors.DockBorderTop,
                            Color(0x0DFFFFFF)
                        )
                    ),
                    shape = RoundedCornerShape(34.dp)
                )
                .padding(horizontal = 6.dp, vertical = 5.dp)
                .onSizeChanged { innerWidthPx = it.width }
        ) {
            // Sliding translucent highlight capsule behind active tab
            if (innerWidthPx > 0) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset((animatedIndex * itemWidthPx).roundToInt(), 0) }
                        .width(itemWidthDp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(28.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0x403B82F6),
                                    RdpColors.DockActivePill
                                )
                            )
                        )
                        .border(
                            width = 0.8.dp,
                            color = Color(0x3860A5FA),
                            shape = RoundedCornerShape(28.dp)
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .selectableGroup(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val active = tab == selectedTab
                    val tint by animateColorAsState(
                        targetValue = if (active) RdpColors.CobaltBlueBright else Color(0xFFD5DCE8),
                        animationSpec = tween(220),
                        label = "tabTint"
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (active) 1.04f else 1f,
                        animationSpec = spring(stiffness = Spring.StiffnessMedium),
                        label = "tabScale"
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .scale(scale)
                            .selectable(
                                selected = active,
                                role = Role.Tab,
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    if (!active) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectTab(tab)
                                    }
                                }
                            )
                            .padding(horizontal = 2.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(22.dp)
                            )
                            if (tab == RdpTab.TICKETS && openTicketsCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .offset(x = 5.dp, y = (-2).dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(RdpColors.CobaltBlue)
                                        .border(1.dp, RdpColors.ObsidianBg, CircleShape)
                                        .semantics { contentDescription = "$openTicketsCount open" }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            color = tint,
                            fontSize = 10.5.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun IosConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    isDestructive: Boolean = true,
    enabled: Boolean = true,
    isBusy: Boolean = false,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val canConfirm = enabled && !isBusy
    val baseConfirmColor = if (isDestructive) RdpColors.RoseRed else RdpColors.CobaltBlueBright
    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        containerColor = RdpColors.DialogSurface,
        titleContentColor = RdpColors.TextPrimary,
        textContentColor = RdpColors.TextSecondary,
        shape = RoundedCornerShape(22.dp),
        title = {
            Text(text = title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Text(text = message, fontSize = 14.sp, lineHeight = 20.sp)
        },
        confirmButton = {
            TextButton(enabled = canConfirm, onClick = onConfirm) {
                if (isBusy) {
                    CircularProgressIndicator(
                        color = baseConfirmColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = confirmText,
                        color = baseConfirmColor.copy(alpha = if (canConfirm) 1f else 0.38f),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isBusy, onClick = onDismiss) {
                Text(
                    text = "Cancel",
                    color = RdpColors.TextSecondary.copy(alpha = if (!isBusy) 1f else 0.38f)
                )
            }
        }
    )
}

/**
 * Reusable inline dark-glass error banner with optional Retry action.
 */
@Composable
fun ErrorBannerCard(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null
) {
    GlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 16.dp,
        backgroundColor = RdpColors.DangerZoneBg,
        borderColor = RdpColors.DangerButtonBorder
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = RdpColors.RoseRed,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = message,
                color = RdpColors.RoseRed,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                modifier = Modifier.weight(1f)
            )
            if (onRetry != null) {
                TextButton(onClick = onRetry) {
                    Text(
                        text = "Retry",
                        color = RdpColors.CobaltBlueBright,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

/**
 * Fallback view for detail screens when the active entity is still loading or failed to load
 * (e.g., deep link from ticket or process-death restoration), ensuring users always have a Back button.
 */
@Composable
fun DetailLoadingFallback(
    title: String,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        IosDetailTopBar(
            title = title,
            onBack = onBack,
            onRefresh = onRefresh,
            isRefreshing = isLoading
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = RdpColors.CobaltBlue)
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = errorMessage ?: "Unable to load details.",
                        color = RdpColors.TextSecondary,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                    TextButton(onClick = onRefresh) {
                        Text(
                            text = "Retry",
                            color = RdpColors.CobaltBlueBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Computes top/middle/bottom/single rounded shapes so LazyColumn `itemsIndexed`
 * renders with the authentic iOS grouped-card look while preserving full lazy recycling.
 */
fun groupedCardShape(index: Int, totalCount: Int, radius: Dp = 18.dp): RoundedCornerShape {
    return when {
        totalCount <= 1 -> RoundedCornerShape(radius)
        index == 0 -> RoundedCornerShape(topStart = radius, topEnd = radius)
        index == totalCount - 1 -> RoundedCornerShape(bottomStart = radius, bottomEnd = radius)
        else -> RoundedCornerShape(0.dp)
    }
}

/**
 * Lazy-friendly iOS grouped card row container with seamless perimeter border and hairline divider.
 */
@Composable
fun GroupedLazyItem(
    index: Int,
    totalCount: Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    dividerStartIndent: Dp = 64.dp,
    backgroundColor: Color = RdpColors.CardSurface,
    borderColor: Color = RdpColors.CardBorder,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = groupedCardShape(index, totalCount, cornerRadius)
    val isFirst = index == 0
    val isLast = index == totalCount - 1
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(backgroundColor)
            .drawBehind {
                val stroke = 1.dp.toPx()
                val r = cornerRadius.toPx()
                if (isFirst && isLast) {
                    drawRoundRect(
                        color = borderColor,
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = stroke)
                    )
                } else {
                    // Left & right side borders
                    val topY = if (isFirst) r else 0f
                    val botY = if (isLast) size.height - r else size.height
                    drawLine(borderColor, Offset(stroke / 2f, topY), Offset(stroke / 2f, botY), stroke)
                    drawLine(borderColor, Offset(size.width - stroke / 2f, topY), Offset(size.width - stroke / 2f, botY), stroke)
                    if (isFirst) {
                        val path = Path().apply {
                            moveTo(stroke / 2f, r)
                            quadraticTo(stroke / 2f, stroke / 2f, r, stroke / 2f)
                            lineTo(size.width - r, stroke / 2f)
                            quadraticTo(size.width - stroke / 2f, stroke / 2f, size.width - stroke / 2f, r)
                        }
                        drawPath(path, borderColor, style = Stroke(width = stroke))
                    }
                    if (isLast) {
                        val path = Path().apply {
                            moveTo(stroke / 2f, size.height - r)
                            quadraticTo(stroke / 2f, size.height - stroke / 2f, r, size.height - stroke / 2f)
                            lineTo(size.width - r, size.height - stroke / 2f)
                            quadraticTo(size.width - stroke / 2f, size.height - stroke / 2f, size.width - stroke / 2f, size.height - r)
                        }
                        drawPath(path, borderColor, style = Stroke(width = stroke))
                    }
                }
            }
    ) {
        content()
        if (!isLast) {
            HairlineSeparator(startIndent = dividerStartIndent)
        }
    }
}
