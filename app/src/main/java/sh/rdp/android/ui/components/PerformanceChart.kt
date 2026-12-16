package sh.rdp.android.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import sh.rdp.android.data.model.MetricKind
import sh.rdp.android.data.model.MetricPoint
import sh.rdp.android.ui.theme.RdpColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val Y_AXIS_RESERVE_DP = 52.dp
private val TIME_FMT_SHORT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val TIME_FMT_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val TIME_FMT_TOOLTIP_DAY = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

private fun normalizeEpochSeconds(raw: Long): Long? {
    if (raw <= 1_000_000_000L) return null
    return if (raw > 10_000_000_000L) raw / 1000L else raw
}

private fun formatAxisTimestamp(raw: Long, spanSeconds: Long): String? {
    val sec = normalizeEpochSeconds(raw) ?: return null
    val zdt = Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault())
    return if (spanSeconds > 86_400L * 2) TIME_FMT_DAY.format(zdt) else TIME_FMT_SHORT.format(zdt)
}

private fun formatTooltipTimestamp(raw: Long, spanSeconds: Long): String? {
    val sec = normalizeEpochSeconds(raw) ?: return null
    val zdt = Instant.ofEpochSecond(sec).atZone(ZoneId.systemDefault())
    return if (spanSeconds > 86_400L) TIME_FMT_TOOLTIP_DAY.format(zdt) else TIME_FMT_SHORT.format(zdt)
}

/**
 * Largest-Triangle-Three-Buckets (LTTB) downsampling for dense time-series (e.g. 1440-point 24H/7D RRD data).
 * Preserves exact first/last points, real sample timestamps, and visual spikes while keeping rendering smooth.
 */
private fun downsampleLttb(points: List<MetricPoint>, threshold: Int = 120): List<MetricPoint> {
    if (threshold < 3 || points.size <= threshold) return points
    val sampled = ArrayList<MetricPoint>(threshold)
    sampled.add(points.first())

    val bucketSize = (points.size - 2).toDouble() / (threshold - 2)
    var a = 0

    for (i in 0 until threshold - 2) {
        val nextStart = ((i + 1) * bucketSize).toInt() + 1
        val nextEnd = (((i + 2) * bucketSize).toInt() + 1).coerceAtMost(points.size)
        var avgX = 0.0
        var avgY = 0.0
        val avgCount = (nextEnd - nextStart).coerceAtLeast(1)
        for (j in nextStart until nextEnd) {
            avgX += j.toDouble()
            avgY += points[j].value.toDouble()
        }
        avgX /= avgCount
        avgY /= avgCount

        val rangeOffs = (i * bucketSize).toInt() + 1
        val rangeTo = (((i + 1) * bucketSize).toInt() + 1).coerceAtMost(points.size - 1)
        val pointAX = a.toDouble()
        val pointAY = points[a].value.toDouble()

        var maxArea = -1.0
        var maxAreaIdx = rangeOffs
        for (j in rangeOffs until rangeTo) {
            val area = abs(
                (pointAX - avgX) * (points[j].value.toDouble() - pointAY) -
                    (pointAX - j.toDouble()) * (avgY - pointAY)
            )
            if (area > maxArea) {
                maxArea = area
                maxAreaIdx = j
            }
        }
        sampled.add(points[maxAreaIdx])
        a = maxAreaIdx
    }

    sampled.add(points.last())
    return sampled
}

/**
 * Smooth cubic-bezier live performance area chart matching iOS dark-glass aesthetic:
 * dedicated right-aligned Y-axis label column, dashed grid, glowing blue stroke,
 * gradient area fill, X-axis timestamps, single-point rendering, and unified touch scrubbing
 * that yields vertical drags to parent LazyColumn.
 */
@Composable
fun PerformanceAreaChart(
    points: List<MetricPoint>,
    metricKind: MetricKind,
    modifier: Modifier = Modifier,
    unitOverride: String? = null,
    errorMessage: String? = null,
    onRetry: (() -> Unit)? = null,
    lineColor: Color = RdpColors.CobaltBlueBright
) {
    val unit = unitOverride ?: metricKind.unit
    val reveal = remember(points, metricKind) { Animatable(0f) }
    var scrubbedIndex by remember(points, metricKind) { mutableStateOf<Int?>(null) }

    LaunchedEffect(points, metricKind) {
        reveal.snapTo(0f)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )
    }

    if (points.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(190.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = errorMessage ?: "No metrics available for this period",
                    color = RdpColors.TextTertiary,
                    fontSize = 13.sp
                )
                if (onRetry != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    TextButton(onClick = onRetry) {
                        Text(
                            text = "Retry",
                            color = RdpColors.CobaltBlueBright,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
        return
    }

    val (avg, peak, maxVal) = remember(points, metricKind) {
        var sum = 0.0
        var max = Float.NEGATIVE_INFINITY
        for (pt in points) {
            sum += pt.value
            if (pt.value > max) max = pt.value
        }
        val avgVal = sum / points.size
        val peakVal = if (max.isFinite()) max else 0f
        val scale = metricKind.maxScale ?: (peakVal * 1.25f).coerceAtLeast(1f)
        Triple(avgVal, peakVal, scale)
    }

    val displayPoints = remember(points) {
        downsampleLttb(points, threshold = 120)
    }

    val spanSeconds = remember(displayPoints) {
        val first = normalizeEpochSeconds(displayPoints.first().timestamp)
        val last = normalizeEpochSeconds(displayPoints.last().timestamp)
        if (first != null && last != null) abs(last - first) else 0L
    }

    val xAxisLabels = remember(displayPoints, spanSeconds) {
        val firstLbl = formatAxisTimestamp(displayPoints.first().timestamp, spanSeconds)
        val lastLbl = formatAxisTimestamp(displayPoints.last().timestamp, spanSeconds)
        if (firstLbl == null || lastLbl == null) {
            null
        } else if (displayPoints.size >= 3) {
            val midLbl = formatAxisTimestamp(displayPoints[displayPoints.size / 2].timestamp, spanSeconds) ?: ""
            listOf(firstLbl, midLbl, lastLbl)
        } else if (displayPoints.size == 2) {
            listOf(firstLbl, lastLbl)
        } else {
            listOf(firstLbl)
        }
    }

    val yTicks = listOf(1.0f, 0.75f, 0.50f, 0.25f)
    val activePoint = scrubbedIndex?.let { displayPoints.getOrNull(it) } ?: points.last()

    val chartA11yDescription = remember(metricKind, unit, activePoint, avg, peak) {
        val cur = if (unit == "%") String.format(Locale.US, "%.1f percent", activePoint.value)
        else String.format(Locale.US, "%.1f %s", activePoint.value, unit)
        val avgText = if (unit == "%") String.format(Locale.US, "%.0f percent", avg)
        else String.format(Locale.US, "%.1f %s", avg, unit)
        val peakText = if (unit == "%") String.format(Locale.US, "%.0f percent", peak)
        else String.format(Locale.US, "%.1f %s", peak, unit)
        "${metricKind.label} performance chart. Current $cur, average $avgText, peak $peakText."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = chartA11yDescription }
    ) {
        // Live scrubbed or latest stat header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val formattedActive = if (unit == "%") {
                String.format(Locale.US, "%.1f%%", activePoint.value)
            } else {
                String.format(Locale.US, "%.1f %s", activePoint.value, unit)
            }
            Text(
                text = formattedActive,
                color = RdpColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1,
                softWrap = false
            )
            Spacer(modifier = Modifier.width(8.dp))
            val avgText = if (unit == "%") {
                String.format(Locale.US, "Avg %.1f%% · Peak %.1f%%", avg, peak)
            } else {
                String.format(Locale.US, "Avg %.1f · Peak %.1f %s", avg, peak, unit)
            }
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(
                    text = avgText,
                    color = RdpColors.TextTertiary,
                    fontSize = 11.5.sp,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(185.dp)
                .pointerInput(displayPoints) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var totalDx = 0f
                        var totalDy = 0f
                        var isHorizontalScrub = false

                        fun indexForX(x: Float): Int {
                            val rightPadPx = Y_AXIS_RESERVE_DP.toPx()
                            val plotW = (size.width - rightPadPx).coerceAtLeast(1f)
                            val clampedX = x.coerceIn(0f, plotW)
                            return if (displayPoints.size <= 1) {
                                0
                            } else {
                                ((clampedX / plotW) * (displayPoints.size - 1))
                                    .roundToInt()
                                    .coerceIn(0, displayPoints.lastIndex)
                            }
                        }

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (!isHorizontalScrub && abs(totalDx) < touchSlop && abs(totalDy) < touchSlop) {
                                    val tappedIdx = indexForX(change.position.x)
                                    scrubbedIndex = if (scrubbedIndex == tappedIdx) null else tappedIdx
                                } else {
                                    scrubbedIndex = null
                                }
                                break
                            }

                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y

                            if (!isHorizontalScrub) {
                                if (abs(totalDy) > touchSlop && abs(totalDy) > abs(totalDx)) {
                                    // Yield vertical gesture to parent LazyColumn without flashing scrub state
                                    break
                                }
                                if (abs(totalDx) > touchSlop && abs(totalDx) >= abs(totalDy)) {
                                    isHorizontalScrub = true
                                    change.consume()
                                    scrubbedIndex = indexForX(change.position.x)
                                }
                            } else {
                                change.consume()
                                scrubbedIndex = indexForX(change.position.x)
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val topPad = 12.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val rightPad = Y_AXIS_RESERVE_DP.toPx()
                val chartWidth = (size.width - rightPad).coerceAtLeast(1f)
                val chartHeight = (size.height - topPad - bottomPad).coerceAtLeast(1f)

                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                yTicks.forEach { frac ->
                    val y = topPad + chartHeight * (1f - frac)
                    drawLine(
                        color = Color(0x16FFFFFF),
                        start = Offset(0f, y),
                        end = Offset(chartWidth, y),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                // Subtle bottom baseline
                drawLine(
                    color = Color(0x14FFFFFF),
                    start = Offset(0f, size.height - bottomPad),
                    end = Offset(chartWidth, size.height - bottomPad),
                    strokeWidth = 1.dp.toPx()
                )

                // Vertical subtle gridlines
                for (i in 1..3) {
                    val x = chartWidth * (i / 4f)
                    drawLine(
                        color = Color(0x0EFFFFFF),
                        start = Offset(x, topPad),
                        end = Offset(x, size.height - bottomPad),
                        strokeWidth = 1.dp.toPx(),
                        pathEffect = dashEffect
                    )
                }

                val coords = displayPoints.mapIndexed { idx, pt ->
                    val x = if (displayPoints.size <= 1) {
                        chartWidth / 2f
                    } else {
                        (idx.toFloat() / (displayPoints.size - 1)) * chartWidth
                    }
                    val norm = (pt.value / maxVal).coerceIn(0f, 1f) * reveal.value
                    val y = topPad + chartHeight * (1f - norm)
                    Offset(x, y)
                }

                if (coords.size == 1) {
                    val p = coords.first()
                    // Subtle flat guide line + glowing dot for single sample
                    drawLine(
                        color = lineColor.copy(alpha = 0.45f),
                        start = Offset(0f, p.y),
                        end = Offset(chartWidth, p.y),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashEffect
                    )
                    drawCircle(
                        color = lineColor.copy(alpha = 0.28f),
                        radius = 10.dp.toPx(),
                        center = p
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 4.8.dp.toPx(),
                        center = p
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 2.2.dp.toPx(),
                        center = p
                    )
                } else if (coords.size > 1) {
                    val strokePath = Path()
                    val fillPath = Path()

                    strokePath.moveTo(coords.first().x, coords.first().y)
                    fillPath.moveTo(coords.first().x, size.height - bottomPad)
                    fillPath.lineTo(coords.first().x, coords.first().y)

                    for (i in 1 until coords.size) {
                        val prev = coords[i - 1]
                        val curr = coords[i]
                        val midX = (prev.x + curr.x) / 2f
                        strokePath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                        fillPath.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                    }
                    fillPath.lineTo(coords.last().x, size.height - bottomPad)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                lineColor.copy(alpha = 0.34f),
                                lineColor.copy(alpha = 0.08f),
                                Color.Transparent
                            ),
                            startY = topPad,
                            endY = size.height - bottomPad
                        )
                    )

                    // Outer soft glow
                    drawPath(
                        path = strokePath,
                        color = lineColor.copy(alpha = 0.28f),
                        style = Stroke(
                            width = 5.5.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    // Main crisp line
                    drawPath(
                        path = strokePath,
                        color = lineColor,
                        style = Stroke(
                            width = 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }

                // Interactive scrub marker
                scrubbedIndex?.let { idx ->
                    val p = coords.getOrNull(idx)
                    if (p != null) {
                        drawLine(
                            color = Color(0x66FFFFFF),
                            start = Offset(p.x, topPad),
                            end = Offset(p.x, size.height - bottomPad),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawCircle(
                            color = lineColor.copy(alpha = 0.3f),
                            radius = 10.dp.toPx(),
                            center = p
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 4.5.dp.toPx(),
                            center = p
                        )
                    }
                }
            }

            // Dedicated right-aligned Y-axis label column (does not overlap plotted curve)
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(Y_AXIS_RESERVE_DP)
                    .fillMaxHeight()
                    .padding(top = 4.dp, bottom = 10.dp, end = 2.dp),
                horizontalAlignment = Alignment.End
            ) {
                yTicks.forEach { frac ->
                    val v = maxVal * frac
                    val label = when {
                        unit == "%" -> String.format(Locale.US, "%.0f%%", v)
                        maxVal >= 100f -> String.format(Locale.US, "%.0f", v)
                        else -> String.format(Locale.US, "%.1f", v)
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.TopEnd
                    ) {
                        Text(
                            text = label,
                            color = RdpColors.TextSecondary.copy(alpha = 0.85f),
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            scrubbedIndex?.let { idx ->
                val scrubOnLeft = displayPoints.size > 1 && idx < displayPoints.size / 2
                val timePart = formatTooltipTimestamp(activePoint.timestamp, spanSeconds)
                val valuePart = if (unit == "%") {
                    String.format(Locale.US, "%.1f%%", activePoint.value)
                } else {
                    String.format(Locale.US, "%.1f %s", activePoint.value, unit)
                }
                val tooltipText = if (timePart != null) "$timePart · $valuePart" else "${metricKind.label}: $valuePart"

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = Y_AXIS_RESERVE_DP + 4.dp, top = 2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(if (scrubOnLeft) Alignment.TopEnd else Alignment.TopStart)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xDD181E2B))
                            .border(0.8.dp, RdpColors.CardBorderStrong, RoundedCornerShape(8.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = tooltipText,
                            color = RdpColors.TextPrimary,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        if (xAxisLabels != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = Y_AXIS_RESERVE_DP),
                horizontalArrangement = if (xAxisLabels.size == 1) Arrangement.Center else Arrangement.SpaceBetween
            ) {
                xAxisLabels.forEach { lbl ->
                    Text(
                        text = lbl,
                        color = RdpColors.TextTertiary,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
