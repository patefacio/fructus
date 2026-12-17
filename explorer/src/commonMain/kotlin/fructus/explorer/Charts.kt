package fructus.explorer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.zIndex
import plusauri.ui.ChartTipCopyLatchMs
import plusauri.ui.ClosingJudgeMinPx
import plusauri.ui.HoverCardSizes
import plusauri.ui.TooltipCardResize
import androidx.compose.ui.unit.DpSize
import plusauri.ui.TipGap
import plusauri.ui.TipPlacement
import plusauri.ui.TooltipCard
import plusauri.ui.isClosingOn
import plusauri.ui.tipCardOffset
import plusauri.ui.tipFrozenFill
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow

/** Two hues that stay distinct for most color vision, plus a neutral for reference lines. */
object Palette {
    val a = Color(0xFF2F6DB5)
    val b = Color(0xFFD07A1F)
    val c = Color(0xFF5B8C3A)
    val reference = Color(0xFF8A8A8A)
    val negative = Color(0xFFB8453A)
    val grid = Color(0x1F000000)

    /** One color per holding, in order, for charts and bars that show a mix. */
    val holdings = listOf(a, b, c, Color(0xFF8E5BA8), Color(0xFF2A9D8F), Color(0xFF8C6D46), Color(0xFFC4577E), Color(0xFF5A6E8C), Color(0xFFA89A2E))
    fun holding(i: Int): Color = holdings[i % holdings.size]
}

/** A line to draw: x values (years, or a share in percent) and y values. */
class Line(val label: String, val color: Color, val points: List<Pair<Double, Double>>, val dashed: Boolean = false, val dotsOnly: Boolean = false)

/**
 * A point that names itself on hover: a card with [title] and [detail] opens beside the pointer.
 * [detail] is worked out only when the card opens, so a chart of thousands of points stays cheap.
 * When several are near the pointer, the highest [priority] wins, then the nearest, so a named dot
 * wins over the cloud under it.
 */
class HoverPoint(val x: Double, val y: Double, val title: String, val detail: () -> TipBody, val accent: Color? = null, val priority: Int = 0)

/** Where the last drawing put its axes, so the pointer can be matched to a point between frames. */
private class ChartMapping {
    var toX: (Double) -> Float = { 0f }
    var toY: (Double) -> Float = { 0f }

    fun nearest(points: List<HoverPoint>, at: Offset, radius: Float): HoverPoint? =
        points.mapNotNull { p ->
            val dx = toX(p.x) - at.x
            val dy = toY(p.y) - at.y
            val d = dx * dx + dy * dy
            if (d <= radius * radius) p to d else null
        }.minWithOrNull(compareByDescending<Pair<HoverPoint, Float>> { it.first.priority }.thenBy { it.second })?.first

    /** The point whose x is nearest the pointer's, wherever the pointer is up or down: a year on a line or bar chart. */
    fun nearestAlong(points: List<HoverPoint>, at: Offset, reach: Float): HoverPoint? =
        points.minByOrNull { abs(toX(it.x) - at.x) }?.takeIf { abs(toX(it.x) - at.x) <= reach }
}

/** One point to mark and name on the chart, such as a portfolio on a frontier. */
class Dot(val label: String, val x: Double, val y: Double, val color: Color, val large: Boolean = false, val labelAbove: Boolean = false)

/** A horizontal line across the chart, such as SAFEMAX, labeled at its right end. */
class Rule(val label: String, val y: Double, val color: Color = Palette.reference)

/**
 * A line or bar chart with axes, drawn on a Canvas. `formatY` writes the axis labels, `logY` draws
 * the y axis on a log scale (for growth over a century), and `bars` draws the first line as bars.
 */
@Composable
fun Chart(
    lines: List<Line>,
    formatY: (Double) -> String,
    modifier: Modifier = Modifier,
    rules: List<Rule> = emptyList(),
    logY: Boolean = false,
    bars: Boolean = false,
    zeroLine: Boolean = false,
    formatX: (Double) -> String = { it.toInt().toString() },
    marker: Double? = null,
    dots: List<Dot> = emptyList(),
    hover: List<HoverPoint> = emptyList(),
    /** The [HoverCardSizes] slot a reader's resize of this chart's card is remembered in. */
    hoverSizeKey: String = "fructus:chart",
    /**
     * Match the pointer to the point at the nearest x, wherever it is up or down, and mark it with
     * a hairline: one card per year on a line or bar chart, instead of one per dot.
     */
    hoverAlong: Boolean = false,
    /** The plot's height; taller for a chart whose cards carry many rows. */
    height: androidx.compose.ui.unit.Dp = 260.dp,
) {
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 11.sp, color = Color(0xFF555555))
    val mapping = remember { ChartMapping() }
    val scope = rememberCoroutineScope()
    val tip = remember { ChartHover(scope) }
    val points by rememberUpdatedState(hover)
    val radius = with(LocalDensity.current) { 10.dp.toPx() }
    val reach = with(LocalDensity.current) { 24.dp.toPx() }
    val hovered = tip.target
    Column(modifier) {
      // Above the legend, so a card that runs past the chart's foot is not drawn under it.
      Box(
        Modifier.fillMaxWidth().height(height).zIndex(1f).then(
            if (hover.isEmpty()) Modifier else Modifier.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val at = e.changes.firstOrNull()?.position
                        if (e.type == PointerEventType.Exit || at == null) tip.exit() else tip.move(at, if (hoverAlong) mapping.nearestAlong(points, at, reach) else mapping.nearest(points, at, radius))
                    }
                }
            },
        ),
      ) {
        Canvas(Modifier.matchParentSize()) {
            val all = lines.flatMap { it.points } + dots.map { it.x to it.y }
            if (all.isEmpty()) return@Canvas
            val tx = { y: Double -> if (logY) ln(y) else y }
            var yMin = (all.map { it.second } + rules.map { it.y }).minOf { tx(it) }
            var yMax = (all.map { it.second } + rules.map { it.y }).maxOf { tx(it) }
            if (zeroLine || bars) { yMin = minOf(yMin, 0.0); yMax = maxOf(yMax, 0.0) }
            if (yMax - yMin < 1e-9) { yMax += 1.0; yMin -= 1.0 }
            val pad = (yMax - yMin) * 0.06
            yMin -= pad; yMax += pad
            val xMin = all.minOf { it.first }
            val xMax = all.maxOf { it.first }.let { if (it == xMin) xMin + 1 else it }
            val left = 56.dp.toPx()
            val right = 12.dp.toPx()
            val top = 8.dp.toPx()
            val bottom = 22.dp.toPx()
            val w = size.width - left - right
            val h = size.height - top - bottom
            val slot = if (bars) w / ((xMax - xMin) + 1).toFloat() else 0f
            fun x(v: Double) = left + slot / 2 + ((v - xMin) / (xMax - xMin)).toFloat() * (w - slot)
            fun y(v: Double) = top + ((yMax - tx(v)) / (yMax - yMin)).toFloat() * h
            mapping.toX = ::x
            mapping.toY = ::y

            // Grid and y labels.
            for (tick in ticks(yMin, yMax, logY)) {
                val py = top + ((yMax - tx(tick)) / (yMax - yMin)).toFloat() * h
                drawLine(Palette.grid, Offset(left, py), Offset(left + w, py))
                label(measurer, formatY(tick), labelStyle, Offset(left - 6.dp.toPx(), py), alignRight = true)
            }
            // X labels.
            for (tick in ticks(xMin, xMax, false)) {
                val px = x(tick)
                label(measurer, formatX(tick), labelStyle, Offset(px, top + h + 4.dp.toPx()), center = true)
            }
            if (zeroLine && !logY) drawLine(Palette.reference, Offset(left, y(0.0)), Offset(left + w, y(0.0)))
            marker?.let { m ->
                drawLine(Palette.reference, Offset(x(m), top), Offset(x(m), top + h), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f)))
            }

            lines.forEachIndexed { index, line ->
                if (line.dotsOnly) {
                    drawPoints(line.points.map { (px, py) -> Offset(x(px), y(py)) }, PointMode.Points, line.color, strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
                } else if (bars && index == 0) {
                    val barWidth = (slot * 0.75f).coerceAtLeast(1f)
                    for ((px, py) in line.points) {
                        val yTop = y(maxOf(py, 0.0))
                        val yBottom = y(minOf(py, 0.0))
                        drawRect(if (py < 0) Palette.negative else line.color, Offset(x(px) - barWidth / 2, yTop), Size(barWidth, yBottom - yTop))
                    }
                } else {
                    val path = Path()
                    line.points.forEachIndexed { i, (px, py) -> if (i == 0) path.moveTo(x(px), y(py)) else path.lineTo(x(px), y(py)) }
                    drawPath(path, line.color, style = Stroke(width = 2.dp.toPx(), pathEffect = if (line.dashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) else null))
                    if (line.points.size <= 12) line.points.forEach { (px, py) -> drawCircle(line.color, 3.dp.toPx(), Offset(x(px), y(py))) }
                }
            }
            for (dot in dots) {
                val at = Offset(x(dot.x), y(dot.y))
                val r = (if (dot.large) 6.dp else 4.5.dp).toPx()
                drawCircle(Color.White, r + 1.5.dp.toPx(), at)
                drawCircle(dot.color, r, at)
                if (dot.label.isNotEmpty()) {
                    val layout = measurer.measure(dot.label, labelStyle.copy(color = dot.color, fontWeight = if (dot.large) FontWeight.SemiBold else null))
                    // To the right of the dot, unless that would run off the chart.
                    val dx = if (at.x + r + 4.dp.toPx() + layout.size.width > left + w) -(r + 4.dp.toPx() + layout.size.width) else r + 4.dp.toPx()
                    // Above and to the left, for a dot whose neighbor's label sits to its right.
                    val topLeft = if (dot.labelAbove) Offset((at.x - layout.size.width - r).coerceAtLeast(left + 2.dp.toPx()), at.y - layout.size.height - r)
                    else Offset(at.x + dx, at.y - layout.size.height / 2f)
                    drawRect(Color(0xD9FFFFFF), topLeft - Offset(2.dp.toPx(), 0f), Size(layout.size.width + 4.dp.toPx(), layout.size.height.toFloat()))
                    drawText(layout, topLeft = topLeft)
                }
            }
            for (rule in rules) {
                val py = y(rule.y)
                drawLine(rule.color, Offset(left, py), Offset(left + w, py), strokeWidth = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 4f)))
                // The label sits in a box of the background color, so it reads over bars.
                val layout = measurer.measure(rule.label, labelStyle.copy(color = rule.color))
                val at = Offset(left + w - layout.size.width - 8.dp.toPx(), py - layout.size.height - 4.dp.toPx())
                drawRect(Color(0xF2FFFFFF), at - Offset(3.dp.toPx(), 1.dp.toPx()), Size(layout.size.width + 6.dp.toPx(), layout.size.height + 2.dp.toPx()))
                drawText(layout, topLeft = at)
            }
            hovered?.let { hp ->
                if (hoverAlong) drawLine(Color(0x55222222), Offset(x(hp.x), top), Offset(x(hp.x), top + h))
                drawCircle(Color(0xFF222222), 7.dp.toPx(), Offset(x(hp.x), y(hp.y)), style = Stroke(width = 1.5.dp.toPx()))
            }
        }
        val at = tip.pointer
        if (hovered != null && at != null) HoverCard(hovered, at, tip, hoverSizeKey)
      }
        if (lines.size > 1 || lines.any { it.label.isNotEmpty() }) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 56.dp)) {
                for (line in lines.filter { it.label.isNotEmpty() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(width = 14.dp, height = if (line.dotsOnly) 6.dp else 3.dp).background(line.color))
                        Spacer(Modifier.width(6.dp))
                        Text(line.label, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/**
 * The kit's protocol for a card drawn over a canvas (see [ChartTipCopyLatchMs]). The card follows
 * the pointer from point to point. Held on one point for the latch time, it latches: it stops
 * following, repaints in the frozen fill, and stays while the pointer travels toward it
 * ([isClosingOn]), so the reader can reach it, select its text or press copy. A move away from it
 * releases it and the hover carries on from wherever the pointer is.
 */
private class ChartHover(private val scope: CoroutineScope) {
    /** Where the card is placed from: the pointer, frozen while latched. */
    var pointer by mutableStateOf<Offset?>(null)
        private set
    var target by mutableStateOf<HoverPoint?>(null)
        private set
    var latched by mutableStateOf(false)
        private set

    /** The pointer is on the card: the resize grip shows only then (or during a drag). */
    var overCard by mutableStateOf(false)
        private set

    /** A resize drag is under way: the card holds still and open until it ends. */
    var resizing by mutableStateOf(false)

    /** Where a resized card is pinned, so it grows from its corner instead of sliding as it grows. */
    var pinned by mutableStateOf<IntOffset?>(null)

    /** The card's rectangle in the chart's pixels, and the chart's size, as last placed. */
    var card: Rect? = null
    var bounds: IntSize = IntSize.Zero
    private var judgeFrom: Offset? = null
    private var dwell: Job? = null

    fun move(at: Offset, found: HoverPoint?) {
        if (resizing) return
        overCard = card?.contains(at) == true
        if (latched) {
            val c = card
            val from = judgeFrom ?: at
            val moved = (at - from).getDistance()
            if (c != null && (c.contains(at) || moved < ClosingJudgeMinPx || isClosingOn(from, at, c))) {
                if (moved >= ClosingJudgeMinPx) judgeFrom = at
                return
            }
            latched = false
            pinned = null
        }
        pointer = at
        if (found !== target) {
            target = found
            dwell?.cancel()
            if (found != null) dwell = scope.launch {
                delay(ChartTipCopyLatchMs)
                judgeFrom = pointer
                latched = true
            }
        }
    }

    fun exit() {
        if (resizing) return
        dwell?.cancel()
        overCard = false
        pinned = null
        latched = false
        target = null
        pointer = null
        card = null
    }
}

/**
 * The hovered point's card, placed as the kit places a canvas card that follows the pointer, and
 * resizable as the kit's [plusauri.ui.HoverDetailPopup] cards are: once latched, a grip on the
 * bottom-right corner shows while the pointer is on the card. The size is kept per chart in
 * [HoverCardSizes], so the next card opens at it, and is capped at the room left in the chart.
 */
@Composable
private fun BoxScope.HoverCard(p: HoverPoint, at: Offset, tip: ChartHover, sizeKey: String) {
    val density = LocalDensity.current
    val resize = TooltipCardResize(
        size = HoverCardSizes[sizeKey],
        showGrip = tip.latched && (tip.overCard || tip.resizing),
        maxSize = with(density) {
            val corner = tip.pinned ?: tip.card?.let { IntOffset(it.left.toInt(), it.top.toInt()) } ?: IntOffset.Zero
            DpSize((tip.bounds.width - corner.x).toDp() - 4.dp, (tip.bounds.height - corner.y).toDp() - 4.dp)
        },
        onResizing = { on ->
            if (on && tip.pinned == null) tip.pinned = tip.card?.let { IntOffset(it.left.toInt(), it.top.toInt()) }
            tip.resizing = on
        },
        onResize = { HoverCardSizes[sizeKey] = it },
    )
    Layout(
        content = {
            TooltipCard(
                frosted = true,
                frostedTint = if (tip.latched) tipFrozenFill(Color.White) else null,
                frostedAlpha = if (tip.latched) 1f else null,
                maxWidth = 340.dp,
                selectable = true,
                resize = resize,
            ) { ChartTipBody(p.title, remember(p) { p.detail() }, accent = p.accent) }
        },
        modifier = Modifier.matchParentSize(),
    ) { measurables, constraints ->
        val card = measurables.first().measure(Constraints())
        layout(constraints.maxWidth, constraints.maxHeight) {
            val bounds = IntSize(constraints.maxWidth, constraints.maxHeight)
            tip.bounds = bounds
            val offset = tip.pinned
                ?: tipCardOffset(TipPlacement.FollowsPointer, IntRect(IntOffset.Zero, bounds), at, IntSize(card.width, card.height), bounds, TipGap.roundToPx(), edgePadPx = 4)
            tip.card = Rect(offset.x.toFloat(), offset.y.toFloat(), (offset.x + card.width).toFloat(), (offset.y + card.height).toFloat())
            card.place(offset.x, offset.y)
        }
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset, alignRight: Boolean = false, center: Boolean = false) {
    val layout = measurer.measure(text, style)
    val dx = when {
        alignRight -> -layout.size.width.toFloat()
        center -> -layout.size.width / 2f
        else -> 0f
    }
    val dy = if (center) 0f else -layout.size.height / 2f
    drawText(layout, topLeft = Offset(at.x + dx, at.y + dy))
}

/** Round tick values between `lo` and `hi`; on a log scale, 1-2-5 steps of the underlying values. */
private fun ticks(lo: Double, hi: Double, log: Boolean): List<Double> {
    if (log) {
        val out = mutableListOf<Double>()
        var decade = 10.0.pow(floor(lo / ln(10.0)))
        while (ln(decade) <= hi) {
            for (m in listOf(1.0, 2.0, 5.0)) {
                val v = decade * m
                if (ln(v) in lo..hi) out += v
            }
            decade *= 10
        }
        return out
    }
    val span = hi - lo
    val raw = span / 5
    val magnitude = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= raw }
    val out = mutableListOf<Double>()
    var v = kotlin.math.ceil(lo / step) * step
    while (v <= hi + 1e-12) {
        out += if (abs(v) < step * 1e-9) 0.0 else v
        v += step
    }
    return out
}
