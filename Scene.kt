package com.focusgate

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

/** 0 is everyday, 1 is a focus session (rain), 2 is a break (petals). */
var mood by mutableIntStateOf(0)

/** Seconds since the scene appeared. Read it only while drawing, so nothing else redraws. */
@Composable
private fun sceneTime(): State<Float> {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Motion) {
        if (Motion) {
            val start = withFrameNanos { it } - (t.floatValue * 1e9).toLong()
            while (true) withFrameNanos { t.floatValue = (it - start) / 1e9f }
        }
    }
    return t
}

@Composable
fun Scenery() {
    val time = sceneTime()
    val dots = remember { val r = java.util.Random(11); List(90) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    Canvas(Modifier.fillMaxSize()) {
        val t = time.value
        val w = size.width
        val h = size.height
        val night = !look.light
        val black = look.name == "Black"
        val sky = when {
            black -> listOf(Color.Black, Color.Black, Color(0xFF05070D))
            night -> listOf(Color(0xFF0A1024), Color(0xFF182235), Color(0xFF233029))
            else -> listOf(Color(0xFFA5C3DF), Color(0xFFF3E7D2), Color(0xFFF4D6A8))
        }
        drawRect(Brush.verticalGradient(sky))
        val orb = Offset(w * .76f, h * .13f + kotlin.math.sin(t * .25f) * 14f)
        drawCircle(Brush.radialGradient(listOf(if (night) Color(0x55BFD0FF) else Color(0xAAFFF0C4), Color.Transparent), orb, w * .35f), w * .35f, orb)
        drawCircle(if (night) Color(0xFFE8ECF5) else Color(0xFFFFE6AE), w * .06f, orb)

        if (night) {
            dots.forEach { (x, y, z) ->
                val glow = .2f + .7f * kotlin.math.abs(kotlin.math.sin(t * (.5f + z) + x * 20f))
                drawCircle(Color.White.copy(alpha = glow), 1f + z * 2.5f, Offset(x * w, y * h * .6f))
            }
            // A shooting star every nine seconds.
            val p = (t % 9f) / 1.2f
            if (p < 1f) {
                val head = Offset(w * (.15f + .6f * p), h * (.08f + .14f * p))
                drawLine(Color.White.copy(alpha = 1f - p), Offset(head.x - w * .09f, head.y - h * .021f), head, 3f, StrokeCap.Round)
            }
        }
        // Clouds drift across and wrap around.
        repeat(4) { i ->
            val x = ((t * (14f + i * 7f) + i * w * .41f) % (w * 1.6f)) - w * .3f
            val y = h * (.09f + i * .085f)
            val cloud = Color.White.copy(alpha = if (night) .06f else .55f)
            drawOval(cloud, Offset(x, y), Size(w * .34f, h * .022f))
            drawOval(cloud, Offset(x + w * .07f, y - h * .012f), Size(w * .18f, h * .030f))
        }
        val hills = when {
            black -> listOf(Color(0x22304A66), Color(0x33233A4F), Color(0x55182A38))
            night -> listOf(Color(0x884A5578), Color(0xBB2C3D48), Color(0xEE18271F))
            else -> listOf(Color(0x88B3A5C2), Color(0xAA9DAE9A), Color(0xDD728A6B))
        }
        hills.forEachIndexed { i, color ->
            val base = h * (.66f + i * .11f)
            val path = Path()
            path.moveTo(0f, h)
            var x = 0f
            while (x <= w + 20f) {
                val u = x / w + t * (.012f + i * .014f)
                val y = base - (kotlin.math.sin(u * (6f + i) + i * 2f) * .04f + kotlin.math.sin(u * 15f + i) * .012f) * h
                path.lineTo(x, y)
                x += 20f
            }
            path.lineTo(w, h)
            path.close()
            drawPath(path, color)
        }
        if (night) dots.take(18).forEach { (x, y, z) ->
            val at = Offset(x * w + kotlin.math.sin(t * (.4f + z) + y * 9f) * 50f, h * (.66f + y * .3f) + kotlin.math.cos(t * (.5f + z) + x * 7f) * 36f)
            val glow = kotlin.math.abs(kotlin.math.sin(t * 1.3f + z * 12f))
            drawCircle(Color(0xFFE9F59A).copy(alpha = .25f * glow), 12f, at)
            drawCircle(Color(0xFFF4FFC2).copy(alpha = glow), 3f, at)
        } else repeat(5) { i ->
            // Birds flapping across the sky.
            val x = ((t * 46f + i * 57f) % (w * 1.5f)) - w * .2f
            val y = h * (.2f + (i % 3) * .018f) + kotlin.math.sin(t + i) * 9f
            val wing = kotlin.math.sin(t * 7f + i) * 8f
            val ink = Color(0xAA2F3A34)
            drawLine(ink, Offset(x - 16f, y - wing), Offset(x, y), 3f, StrokeCap.Round)
            drawLine(ink, Offset(x, y), Offset(x + 16f, y - wing), 3f, StrokeCap.Round)
        }
        if (mood == 1) dots.forEach { (x, y, z) ->
            val at = Offset(x * w, (y * h + t * (520f + z * 600f)) % h)
            drawLine((if (night) Color(0xFFAFC8FF) else Color(0xFF4F6D8F)).copy(alpha = .18f + z * .25f), at, Offset(at.x - 7f, at.y + 28f + z * 30f), 2.5f)
        }
        if (mood == 2) dots.take(36).forEach { (x, y, z) ->
            val at = Offset((x * w + t * (30f + z * 40f)) % w, (y * h + t * (50f + z * 60f)) % h)
            drawOval(Color(0xFFFFB7C5).copy(alpha = .75f), at, Size(14f + z * 10f, 8f + kotlin.math.abs(kotlin.math.sin(t * 2f + x * 9f)) * 8f))
        }
    }
}

private const val BURST = 1_200_000_000L

internal class Ripple(val at: Offset) {
    var start = 0L
    val seed = (at.x * 31 + at.y * 17).toInt()
}

/** Where the screen is being touched. */
class Touch {
    internal var finger by mutableStateOf<Offset?>(null)
    internal val ripples = mutableStateListOf<Ripple>()
    internal var now by mutableLongStateOf(0L)
    private var last = Offset.Zero

    internal fun burst(at: Offset) {
        last = at
        ripples.add(Ripple(at))
        if (ripples.size > 8) ripples.removeAt(0)
    }
    internal fun drag(at: Offset, step: Float) { if ((at - last).getDistance() > step) burst(at) }
}

/** Watches touches without consuming them, so buttons and scrolling work as before. */
fun Modifier.touchable(touch: Touch) = pointerInput(touch) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                if (Motion) {
                    if (it.changedToDownIgnoreConsumed()) touch.burst(it.position)
                    else if (it.pressed) touch.drag(it.position, 90.dp.toPx())
                }
                touch.finger = if (it.pressed && Motion) it.position else null
            }
        }
    }
}

private fun star(at: Offset, r: Float): Path = Path().apply {
    // Four points with pinched sides.
    moveTo(at.x, at.y - r)
    quadraticBezierTo(at.x, at.y, at.x + r, at.y)
    quadraticBezierTo(at.x, at.y, at.x, at.y + r)
    quadraticBezierTo(at.x, at.y, at.x - r, at.y)
    quadraticBezierTo(at.x, at.y, at.x, at.y - r)
    close()
}

private val PETALS = listOf(Color(0xFFF28DA6), Color(0xFFFFB7C5), Color(0xFFF6A55C), Color(0xFFFFFFFF))

/** Night: a burst of stars. Day: blossom petals that scatter and drift down. */
@Composable
fun TouchGlow(touch: Touch) {
    val busy = touch.ripples.isNotEmpty()
    LaunchedEffect(busy) {
        while (touch.ripples.isNotEmpty()) withFrameNanos { frame ->
            touch.now = frame
            touch.ripples.forEach { if (it.start == 0L) it.start = frame }
            touch.ripples.removeAll { frame - it.start > BURST }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val day = look.light
        val glow = if (day) Color(0xFFFFD27A) else Color(0xFFBFD0FF)
        touch.finger?.let { drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = .4f), Color.Transparent), it, 80.dp.toPx()), 80.dp.toPx(), it) }
        touch.ripples.forEach { b ->
            if (b.start == 0L) return@forEach
            val p = ((touch.now - b.start).toFloat() / BURST).coerceIn(0f, 1f)
            val out = 1f - (1f - p) * (1f - p)
            val fade = 1f - p * p
            val r = java.util.Random(b.seed.toLong())
            repeat(12) { i ->
                val angle = i * 0.5236f + r.nextFloat()
                val reach = (30f + r.nextFloat() * 70f).dp.toPx() * out
                val x = b.at.x + kotlin.math.cos(angle) * reach
                var y = b.at.y + kotlin.math.sin(angle) * reach
                val size = (4f + r.nextFloat() * 6f).dp.toPx()
                if (day) {
                    y += p * p * 70.dp.toPx()
                    val color = PETALS[r.nextInt(PETALS.size)]
                    rotate(angle * 57.3f + p * 260f, Offset(x, y)) {
                        drawOval(color.copy(alpha = fade), Offset(x - size, y - size * .5f), Size(size * 2f, size))
                    }
                } else {
                    val twinkle = .6f + .4f * kotlin.math.abs(kotlin.math.sin(p * 14f + i))
                    drawPath(star(Offset(x, y), size * 1.3f * (1f - p * .5f)), Color(0xFFFFF6D6).copy(alpha = fade * twinkle))
                }
            }
        }
    }
}
