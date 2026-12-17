package app.guitarlink.ui.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** A small indicator lamp. */
@Composable
fun Lamp(color: Color, lit: Boolean = true, modifier: Modifier = Modifier, diameter: Dp = 9.dp) {
    Canvas(modifier.size(diameter)) {
        val r = size.minDimension / 2
        if (lit) glow(color, center, r * 2.8f)
        drawCircle(if (lit) color else Palette.unlit, r)
        if (lit) drawCircle(Color.White.copy(alpha = 0.65f), r * 0.4f)
    }
}

/** The lit window's bezel: a frame sunk into the panel. */
private fun DrawScope.bezel() {
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFF353535), Color(0xFF4C4744))),
        cornerRadius = CornerRadius(5.dp.toPx()),
    )
    drawRoundRect(
        Brush.verticalGradient(listOf(Palette.edgeDark, Palette.edgeLight)),
        cornerRadius = CornerRadius(5.dp.toPx()),
        style = Stroke(1.dp.toPx()),
    )
}

/**
 * A backlit window that glows with the signal: dark when nothing is playing, full amber
 * when the guitar is, red when it clips. Readable from across the room by colour alone.
 *
 * @param light 0..1, how brightly it is lit.
 */
@Composable
fun AmberDisplay(title: String, detail: String?, light: Float, alarm: Boolean, modifier: Modifier = Modifier) {
    val l = light.coerceIn(0f, 1f)
    val dark = Color(0xFF33231A)
    val core = lerp(Color(0xFF4A3222), if (alarm) Color(0xFFFFE3D6) else Palette.amberCore, l)
    val mid = lerp(dark, if (alarm) Color(0xFFFF8A66) else Palette.amber, l)
    val edge = lerp(dark, if (alarm) Color(0xFFE2452B) else Palette.amberEdge, l)
    val deep = lerp(Color(0xFF241812), if (alarm) Color(0xFF8E1D10) else Palette.amberDeep, l)
    // Dark ink on a lit window, lit letters on a dark one.
    val ink = if (l > 0.4f) Palette.amberInk else Color(0xFFE7A868)
    Box(
        modifier
            .fillMaxWidth()
            .height(118.dp)
            .drawBehind {
                // What the window spills on the panel below it.
                glow(edge, Offset(center.x, size.height), minOf(size.width * 0.42f, size.height), l * 0.8f)
                bezel()
            }
            .padding(9.dp)
            .drawBehind {
                val r = CornerRadius(3.dp.toPx())
                drawRoundRect(Brush.verticalGradient(0f to edge, 0.5f to mid, 0.75f to edge, 1f to deep), cornerRadius = r)
                drawRoundRect(
                    Brush.radialGradient(
                        listOf(core, core.copy(alpha = 0.55f), Color.Transparent),
                        center,
                        size.width * (0.22f + 0.2f * l),
                    ),
                    cornerRadius = r,
                )
                drawRoundRect(Color.White.copy(alpha = 0.12f + 0.25f * l), cornerRadius = r, style = Stroke(1.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Printed(title, size = 33.sp, color = ink)
            detail?.let { Printed(it, size = 17.sp, color = ink) }
        }
    }
}

private const val METER_SEGMENTS = 30

/**
 * Peak meter in dBFS, -60 to 0, as a row of lamps: green to the right level for a guitar
 * (around -18), amber as it gets hot, red only at the top - and a clip lamp that stays
 * lit long enough to be seen.
 *
 * @param clipping null for a signal that cannot clip: no lamp.
 */
@Composable
fun LedMeter(db: Float, modifier: Modifier = Modifier, clipping: Boolean? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(Modifier.weight(1f).height(14.dp).well(4.dp).padding(3.dp)) {
            val step = size.width / METER_SEGMENTS
            for (i in 0 until METER_SEGMENTS) {
                val at = -60f + 60f * i / METER_SEGMENTS
                val color = when {
                    at >= -4f -> Palette.bad
                    at >= -12f -> Palette.warn
                    else -> Palette.good
                }
                drawRoundRect(
                    if (db > at) color else color.copy(alpha = 0.13f),
                    Offset(i * step, 0f),
                    Size(step - 1.5.dp.toPx(), size.height),
                    CornerRadius(1.dp.toPx()),
                )
            }
        }
        Printed(
            if (db <= -59.5f) "−∞ dB" else "${if (db < -0.5f) "−" else ""}${abs(db.roundToInt())} dB",
            Modifier.width(46.dp),
            align = TextAlign.End,
            caps = false,
        )
        clipping?.let { Lamp(Palette.bad, lit = it) }
    }
}

/**
 * The tuner's scope. Across the screen is -50 to +50 cents, and the dot is where the
 * string is. The trace behaves like a strobe tuner: it runs right when the string is
 * sharp, left when it is flat, and stands still when it is in tune.
 *
 * @param cents null when no note is heard: the trace goes flat.
 */
@Composable
fun TunerScope(
    note: String,
    octave: String,
    cents: Float?,
    inTune: Boolean,
    left: String,
    right: String,
    modifier: Modifier = Modifier,
) {
    val current by rememberUpdatedState(cents)
    var phase by remember { mutableFloatStateOf(0f) }
    if (cents != null) {
        LaunchedEffect(Unit) {
            var last = withFrameNanos { it }
            while (true) {
                withFrameNanos { now ->
                    val seconds = (now - last) / 1e9f
                    last = now
                    val c = current ?: 0f
                    // Half a turn a second at 10 cents; a hair's breadth off still creeps.
                    phase = (phase + c / 20f * seconds) % 1f
                }
            }
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .height(178.dp)
            .drawBehind { bezel() }
            .padding(9.dp)
            .drawBehind {
                drawRoundRect(
                    Brush.verticalGradient(0f to Palette.scopeTop, 0.5f to Palette.scopeMid, 1f to Palette.scopeBottom),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    Brush.horizontalGradient(listOf(Color(0x66000000), Color.Transparent, Color(0x66000000))),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) { drawTrace(cents, inTune, phase) }
        Printed(left, Modifier.align(Alignment.TopStart).padding(10.dp), color = Palette.scopeTrace, caps = false)
        Printed(right, Modifier.align(Alignment.TopEnd).padding(10.dp), color = Palette.scopeTrace, caps = false)
        Row(Modifier.align(Alignment.TopCenter).padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Printed(note, size = 72.sp, color = if (inTune) Color.White else Palette.scopeTrace)
            Printed(octave, Modifier.padding(start = 2.dp, bottom = 12.dp), size = 22.sp, color = Palette.scopeTrace)
        }
    }
}

private fun DrawScope.drawTrace(cents: Float?, inTune: Boolean, phase: Float) {
    val ticks = 40
    val margin = 8.dp.toPx()
    val width = size.width - margin * 2
    // The in-tune window, +-5 cents.
    drawRect(
        Palette.scopeTrace.copy(alpha = if (inTune) 0.32f else 0.10f),
        Offset(center.x - width * 0.05f, size.height * 0.56f),
        Size(width * 0.1f, size.height * 0.44f),
    )
    for (i in 0..ticks) {
        val x = margin + width * i / ticks
        val h = (if (i == ticks / 2) 13.dp else if (i % 4 == 0) 9.dp else 4.dp).toPx()
        drawLine(Palette.scopeTrace.copy(alpha = 0.75f), Offset(x, size.height), Offset(x, size.height - h), 1.dp.toPx())
    }

    val middle = size.height * 0.74f
    val swing = if (cents == null) 0f else size.height * 0.11f
    fun y(x: Float) = middle - swing * sin(2 * PI.toFloat() * ((x - margin) / width * 4f - phase))
    val trace = Path()
    val steps = 160
    for (i in 0..steps) {
        val x = size.width * i / steps
        if (i == 0) trace.moveTo(x, y(x)) else trace.lineTo(x, y(x))
    }
    drawPath(trace, Palette.scopeTrace.copy(alpha = 0.18f), style = Stroke(5.dp.toPx()))
    drawPath(trace, Palette.scopeTrace, style = Stroke(1.4.dp.toPx()))

    if (cents != null) {
        val x = margin + width * (cents.coerceIn(-50f, 50f) + 50f) / 100f
        val dot = Offset(x, y(x))
        glow(Palette.scopeTrace, dot, 18.dp.toPx(), 1.4f)
        drawCircle(Color(0xFFE9FFE9), 4.5.dp.toPx(), dot)
    }
}
