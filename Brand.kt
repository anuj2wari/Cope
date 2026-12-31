package com.focusgate

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private const val PIXELS = "M1,1h1.04v1.04h-1.04zM2,1h1.04v1.04h-1.04zM3,1h1.04v1.04h-1.04zM4,1h1.04v1.04h-1.04zM0,2h1.04v1.04h-1.04zM0,3h1.04v1.04h-1.04zM0,4h1.04v1.04h-1.04zM1,5h1.04v1.04h-1.04zM2,5h1.04v1.04h-1.04zM3,5h1.04v1.04h-1.04zM4,5h1.04v1.04h-1.04zM7,1h1.04v1.04h-1.04zM8,1h1.04v1.04h-1.04zM9,1h1.04v1.04h-1.04zM6,2h1.04v1.04h-1.04zM10,2h1.04v1.04h-1.04zM6,3h1.04v1.04h-1.04zM10,3h1.04v1.04h-1.04zM6,4h1.04v1.04h-1.04zM10,4h1.04v1.04h-1.04zM7,5h1.04v1.04h-1.04zM8,5h1.04v1.04h-1.04zM9,5h1.04v1.04h-1.04zM12,1h1.04v1.04h-1.04zM13,1h1.04v1.04h-1.04zM14,1h1.04v1.04h-1.04zM15,1h1.04v1.04h-1.04zM12,2h1.04v1.04h-1.04zM16,2h1.04v1.04h-1.04zM12,3h1.04v1.04h-1.04zM16,3h1.04v1.04h-1.04zM12,4h1.04v1.04h-1.04zM16,4h1.04v1.04h-1.04zM12,5h1.04v1.04h-1.04zM13,5h1.04v1.04h-1.04zM14,5h1.04v1.04h-1.04zM15,5h1.04v1.04h-1.04zM12,6h1.04v1.04h-1.04zM12,7h1.04v1.04h-1.04zM25,5h1.04v1.04h-1.04z"
private const val SCRIPT_E = "M19.0,4.1 C20.6,4.2 23.2,3.2 23.1,1.9 C23.0,0.7 21.2,0.8 20.1,1.8 C18.6,3.1 18.2,5.2 19.4,6.0 C20.6,6.8 22.6,6.1 23.9,4.7"

/** The COPE wordmark: pixel letters with a handwritten e, same shapes as the app icon. */
@Composable
fun Wordmark(width: Int = 96) {
    val pixels = remember { PathParser().parsePathString(PIXELS).toPath() }
    val script = remember { PathParser().parsePathString(SCRIPT_E).toPath() }
    val ink = look.text
    Canvas(Modifier.size(width.dp, (width * 9 / 26).dp)) {
        val unit = size.width / 26.6f
        scale(unit, unit, Offset.Zero) {
            translate(0f, -0.5f) {
                drawPath(pixels, ink)
                drawPath(script, ink, style = Stroke(0.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** Today's screen time on a fine tick dial. */
@Composable
fun UsageDial(share: Float, total: String, caption: String) {
    val fill by animateFloatAsState(share.coerceIn(0f, 1f), tween(1400, easing = FastOutSlowInEasing), label = "dial")
    val tint = if (share >= 1f) look.second else Coral
    val idle = look.text.copy(alpha = .14f)
    Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val ticks = 72
            repeat(ticks) { i ->
                val on = i < fill * ticks
                rotate(135f + i * 270f / (ticks - 1)) {
                    val r = size.width / 2
                    drawLine(if (on) tint else idle, Offset(center.x + r - 18.dp.toPx(), center.y),
                        Offset(center.x + r - (if (on) 2.dp else 8.dp).toPx(), center.y), 3.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("SCREEN TIME", color = Dim, fontSize = 11.sp, letterSpacing = 2.sp)
            Text(total, fontSize = 48.sp, lineHeight = 56.sp)
            Text(caption, color = Dim, fontSize = 13.sp)
        }
    }
}
