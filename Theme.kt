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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

data class Look(val name: String, val bg: Color, val card: Color, val text: Color, val dim: Color,
                val accent: Color, val second: Color, val onAccent: Color, val light: Boolean = false, val scenic: Boolean = false)

val LOOKS = listOf(
    Look("Light", Color(0xFFE9E4D6), Color(0xD9FBF8F0), Color(0xFF1F251F), Color(0xFF555D53), Color(0xFF34453A), Color(0xFFB07830), Color(0xFFF7F3E8), light = true),
    Look("Dark", Color(0xFF11140F), Color(0xD9161B17), Color(0xFFEDEBE0), Color(0xFFA6A899), Color(0xFFB9CDA0), Color(0xFFD6B36A), Color(0xFF151A10)))

val MODES = listOf("Light", "Dark")
var appearance by mutableIntStateOf(2)
var look by mutableStateOf(LOOKS[0])
var Motion by mutableStateOf(true)
val Ink: Color get() = look.onAccent
val Coral: Color get() = look.accent
val Cream: Color get() = look.text
val Dim: Color get() = look.dim
val Sage: Color get() = if (look.light) Color(0xFF3E7A52) else Color(0xFFA9C795)
val Serif = FontFamily.Serif

@Composable
fun AppTheme(content: @Composable BoxScope.() -> Unit) {
    val context = LocalContext.current
    remember { Store(context).also { it.migrate(); appearance = it.mode; Motion = it.motion } }
    look = LOOKS[if (appearance == 1) 0 else 1]
    val base = if (look.light) lightColorScheme() else darkColorScheme()
    MaterialTheme(colorScheme = base.copy(primary = look.accent, onPrimary = look.onAccent,
        secondaryContainer = look.accent.copy(alpha = .18f), onSecondaryContainer = look.text, background = look.bg, onBackground = look.text,
        surface = look.card, onSurface = look.text, onSurfaceVariant = look.dim, surfaceVariant = look.card,
        surfaceContainerHigh = look.bg, surfaceContainerHighest = look.text.copy(alpha = .1f), outline = look.text.copy(alpha = .22f))) {
        val touch = remember { Touch() }
        Box(Modifier.fillMaxSize().background(look.bg).touchable(touch)) {
            Scenery()
            TouchGlow(touch)
            CompositionLocalProvider(LocalContentColor provides look.text) { content() }
        }
    }
}

@Composable
fun Title(text: String, sub: String? = null) {
    Column(Modifier.padding(top = 22.dp, bottom = 4.dp)) {
        Text(text, fontFamily = Serif, fontSize = 38.sp, lineHeight = 44.sp)
        if (sub != null) Text(sub, color = Dim, fontSize = 14.sp)
    }
}

@Composable
fun Heading(text: String) = Text(text, fontFamily = Serif, fontSize = 21.sp, lineHeight = 27.sp)

@Composable
fun Label(text: String) = Text(text.uppercase(), color = Dim, fontSize = 12.sp, letterSpacing = 1.sp)

@Composable
fun Panel(order: Int = 0, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(420, delayMillis = order.coerceIn(0, 6) * 50)) }
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * 36f }
        .clip(shape).background(look.card).border(1.dp, look.text.copy(alpha = .08f), shape)
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .animateContentSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
fun Ring(progress: Float, big: String, small: String, color: Color = Coral) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(900), label = "ring")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp)) {
            val stroke = 10.dp.toPx()
            val box = Size(size.width - stroke, size.height - stroke)
            val at = Offset(stroke / 2, stroke / 2)
            drawArc(color.copy(alpha = .16f), 0f, 360f, false, at, box, style = Stroke(stroke))
            drawArc(color, -90f, 360f * p, false, at, box, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, fontFamily = Serif, fontSize = 48.sp)
            Text(small, color = Dim, fontSize = 14.sp)
        }
    }
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(look.card).padding(14.dp)) {
        Text(value, fontFamily = Serif, fontSize = 26.sp)
        Text(label, color = Dim, fontSize = 12.sp)
    }
}

@Composable
fun Segmented(items: List<String>, selected: Int, pick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(look.text.copy(alpha = .08f)).padding(4.dp)) {
        items.forEachIndexed { i, name ->
            Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (i == selected) look.card else Color.Transparent)
                .clickable { pick(i) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text(name, color = if (i == selected) Cream else Dim, fontSize = 13.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(46.dp).clip(CircleShape).background(look.card).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = Cream)
    }
}

/** Floating pill with four tabs and a separate round button for focus sessions. */
@Composable
fun NavBar(items: List<Pair<String, ImageVector>>, selected: Int, modifier: Modifier, session: () -> Unit, sessionOn: Boolean, pick: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).clip(CircleShape).background(look.card.copy(alpha = .97f)).border(1.dp, look.text.copy(alpha = .12f), CircleShape).padding(5.dp)) {
            items.forEachIndexed { i, (name, icon) ->
                val bg by animateColorAsState(if (i == selected) look.text.copy(alpha = .1f) else Color.Transparent, label = "tab")
                Column(Modifier.weight(1f).clip(CircleShape).background(bg).clickable { pick(i) }.padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, name, tint = if (i == selected) Coral else Cream)
                    Text(name, color = if (i == selected) Coral else Cream, fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Box(Modifier.size(58.dp).clip(CircleShape).background(if (sessionOn) Coral else look.card.copy(alpha = .97f))
            .border(1.dp, look.text.copy(alpha = .12f), CircleShape).clickable(onClick = session), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Timer, "Focus session", tint = if (sessionOn) Ink else Cream)
        }
    }
}
