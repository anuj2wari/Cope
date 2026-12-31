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

@Composable
fun FocusSession() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var session by remember { mutableStateOf(store.session()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var all by remember { mutableStateOf(listOf<AppInfo>()) }
    LaunchedEffect(Unit) { all = apps(c).filter { lockable(c, it.pkg) } }
    LaunchedEffect(Unit) { while (true) { delay(500); now = System.currentTimeMillis(); if (session != null) session = store.session() } }

    var mode by remember { mutableIntStateOf(0) }
    var focus by remember { mutableFloatStateOf(45f) }
    var rest by remember { mutableFloatStateOf(5f) }
    var rounds by remember { mutableFloatStateOf(4f) }
    var chosen by remember { mutableStateOf(setOf("*")) }
    var version by remember { mutableIntStateOf(0) }
    var ending by remember { mutableStateOf(false) }
    val presets = remember(version) { store.presets() }

    val current = session
    val scene = if (current == null) 0 else if (current.pausedAt == 0L && phase(current, now).focusing) 1 else 2
    DisposableEffect(scene) { mood = scene; onDispose { mood = 0 } }

    Page {
        val s = session
        if (s != null) {
            val p = phase(s, now)
            Title("Session", if (s.rounds > 1) "${if (p.focusing) "Focus" else "Break"} · round ${p.round} of ${s.rounds}" else "Regular · ${s.focus}m")
            Spacer(Modifier.height(40.dp))
            Text(clock(p.left), Modifier.fillMaxWidth(), fontFamily = Serif, fontSize = 84.sp, lineHeight = 92.sp, textAlign = TextAlign.Center)
            val ends = java.time.LocalTime.now().plusSeconds(p.left / 1000).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))
            Text(if (s.pausedAt > 0) "paused" else "left · ends $ends", Modifier.fillMaxWidth(), color = Dim, textAlign = TextAlign.Center)
            LinearProgressIndicator({ 1f - p.left.toFloat() / p.length }, Modifier.fillMaxWidth().padding(horizontal = 50.dp))
            Spacer(Modifier.height(60.dp))
            Text(if ("*" in s.apps) "Every app is paused" else "${s.apps.size} apps selected", Modifier.fillMaxWidth(), color = Dim, textAlign = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton({
                    val t = System.currentTimeMillis()
                    val next = if (s.pausedAt > 0) s.copy(pausedAt = 0, pausedTotal = s.pausedTotal + t - s.pausedAt) else s.copy(pausedAt = t)
                    store.saveSession(next); session = next
                }, Modifier.height(56.dp)) { Text(if (s.pausedAt > 0) "Resume" else "Pause") }
                Button({ ending = true }, Modifier.weight(1f).height(56.dp)) { Text("End early") }
            }
        } else {
            Title("Session", "Pick a length. The chosen apps stay shut until it ends.")
            Segmented(listOf("Regular", "Pomodoro"), mode) { mode = it; focus = if (it == 1) 25f else 45f }
            Panel {
                Text("${focus.toInt()}m", Modifier.fillMaxWidth(), fontFamily = Serif, fontSize = 72.sp, lineHeight = 80.sp, textAlign = TextAlign.Center)
                Slider(focus, { focus = it }, valueRange = 5f..180f)
                if (mode == 1) {
                    Text("Break ${rest.toInt()}m")
                    Slider(rest, { rest = it }, valueRange = 1f..30f)
                    Text("${rounds.toInt()} rounds")
                    Slider(rounds, { rounds = it }, valueRange = 2f..8f, steps = 5)
                }
                TextButton({
                    val preset = Triple(focus.toInt(), if (mode == 1) rest.toInt() else 0, if (mode == 1) rounds.toInt() else 1)
                    store.savePresets((store.presets().filter { it != preset } + preset).takeLast(5)); version++
                }) { Text("Save as preset") }
                presets.forEach { (f, r, n) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AssistChip({ mode = if (n > 1) 1 else 0; focus = f.toFloat(); if (n > 1) { rest = r.toFloat(); rounds = n.toFloat() } },
                            { Text(if (n > 1) "${f}m / ${r}m × $n" else "${f}m") })
                        TextButton({ store.savePresets(store.presets().filter { it != Triple(f, r, n) }); version++ }) { Text("Remove", color = Dim) }
                    }
                }
            }
            Panel(1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Every app", Modifier.weight(1f))
                    Switch("*" in chosen, { chosen = if (it) setOf("*") else emptySet() })
                }
                if ("*" !in chosen) AppPicker(all, chosen) { chosen = it }
            }
            Button({
                val next = Session(chosen, focus.toInt(), if (mode == 1) rest.toInt() else 0, if (mode == 1) rounds.toInt() else 1, System.currentTimeMillis())
                store.saveSession(next); now = next.start; session = next
            }, Modifier.fillMaxWidth().height(58.dp), enabled = chosen.isNotEmpty()) { Text("Start session", fontSize = 17.sp) }
        }
    }
    if (ending) AlertDialog(onDismissRequest = { ending = false }, title = { Text("End it now?") },
        text = { Text("You said you'd stay. The minutes you did still count.") },
        confirmButton = { TextButton({ session?.let { store.finish(it) }; session = null; ending = false }) { Text("End session") } },
        dismissButton = { TextButton({ ending = false }) { Text("Keep going") } })
}
