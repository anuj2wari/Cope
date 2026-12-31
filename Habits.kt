package com.focusgate

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

data class Habit(val id: Long, val name: String, val days: Set<String>) {
    fun doneOn(d: LocalDate) = d.toString() in days
    fun streak(): Int {
        var d = LocalDate.now()
        if (!doneOn(d)) d = d.minusDays(1)
        var n = 0
        while (doneOn(d)) { n++; d = d.minusDays(1) }
        return n
    }
    /** Full days missed since the last check-in (or since it was created). */
    fun missed(): Long {
        val last = days.maxOrNull()?.let { LocalDate.parse(it) }
            ?: java.time.Instant.ofEpochMilli(id).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return (LocalDate.now().toEpochDay() - last.toEpochDay() - 1).coerceAtLeast(0)
    }
}

// Each list is ordered Gentle, Sarcastic, Brutal.
private val PRAISE = listOf(
    listOf("Beautiful work. You showed up.", "That's one more promise kept.", "Proud of you. Keep going."),
    listOf("Look at you, being a functional human.", "Done already? Who replaced you?", "Excellent. Your excuses are devastated."),
    listOf("Good. That's the minimum. Again tomorrow.", "Finally. Now don't ruin it.", "One win. Stack another."))
private val NAG = listOf(
    listOf("A small step today still counts.", "Start with two minutes."),
    listOf("This habit is starting to think you moved away.", "Still waiting. No rush, only your whole future."),
    listOf("Stop negotiating and do it.", "You wrote this goal. Then you hid from it. Get up."))

fun praise(tone: Int) = PRAISE[tone].random()
fun nag(habit: Habit, tone: Int): String = when {
    habit.missed() >= 2 -> NAG[tone][habit.id.mod(2)] + " ${habit.missed()} days missed."
    habit.streak() > 0 -> "${habit.streak()} day streak. Protect it."
    else -> "Today is a good day to start."
}

@Composable
fun Habits() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    val buzz = LocalHapticFeedback.current
    var version by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var doomed by remember { mutableStateOf<Habit?>(null) }
    var cheer by remember { mutableStateOf<String?>(null) }
    val habits = remember(version) { store.habits() }
    val today = LocalDate.now()
    val done = habits.count { it.doneOn(today) }
    Box(Modifier.fillMaxSize()) {
        Page {
            Title("Habits", if (habits.isEmpty()) "Add one. Make it small enough to do daily." else "$done of ${habits.size} done today")
            if (habits.isNotEmpty()) Ring(done.toFloat() / habits.size, "${100 * done / habits.size}%", "today", Sage)
            habits.forEachIndexed { i, h ->
                val ticked = h.doneOn(today)
                key(h.id) {
                    Panel(i) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val pop by animateFloatAsState(if (ticked) 1f else .86f, spring(dampingRatio = .35f), label = "pop")
                            Box(Modifier.size(46.dp).graphicsLayer { scaleX = pop; scaleY = pop }.clip(CircleShape)
                                .background(if (ticked) Sage else Cream.copy(.1f))
                                .clickable {
                                    store.toggleHabit(h.id)
                                    version++
                                    if (!ticked) {
                                        buzz.performHapticFeedback(HapticFeedbackType.LongPress)
                                        cheer = if (done + 1 == habits.size) "Clean sweep. Every habit done today." else praise(store.strictness)
                                    }
                                }, contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Check, "Mark done", tint = if (ticked) look.bg else Dim)
                            }
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Heading(h.name)
                                Text(if (ticked) "Done. ${h.streak()} day streak." else nag(h, store.strictness),
                                    color = if (!ticked && h.missed() >= 2) Coral else Dim, fontSize = 13.sp)
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (6L downTo 0L).forEach { ago ->
                                Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp))
                                    .background(if (h.doneOn(today.minusDays(ago))) Sage else Cream.copy(.1f)))
                            }
                        }
                        TextButton({ doomed = h }) { Text("Remove", color = Dim) }
                    }
                }
            }
            Panel {
                OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("New habit") }, singleLine = true)
                Button({ store.addHabit(name.trim()); name = ""; version++ }, Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { Text("Add habit") }
            }
        }
        cheer?.let { Celebration(it) { cheer = null } }
    }
    doomed?.let { h ->
        AlertDialog(onDismissRequest = { doomed = null }, title = { Text("Remove ${h.name}?") }, text = { Text("Its history goes with it.") },
            confirmButton = { TextButton({ store.removeHabit(h.id); doomed = null; version++ }) { Text("Remove") } },
            dismissButton = { TextButton({ doomed = null }) { Text("Keep") } })
    }
}

@Composable
fun Celebration(message: String, millis: Int = 2400, close: () -> Unit) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(millis, easing = LinearEasing)); close() }
    val bits = remember { val r = java.util.Random(); List(140) { floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat(), r.nextFloat()) } }
    val colors = listOf(Coral, Sage, look.second, Color(0xFFFFC857), Color(0xFFFF6F91))
    Box(Modifier.fillMaxSize().background(look.bg.copy(.86f)).clickable(onClick = close), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val p = t.value
            bits.forEachIndexed { i, b ->
                // Burst from the middle, then fall under gravity.
                val x = size.width / 2 + (b[0] - .5f) * size.width * 1.5f * p
                val y = size.height * .45f - b[1] * size.height * .9f * p + size.height * 1.2f * p * p
                rotate(b[2] * 360f + p * 720f * (b[3] - .5f), Offset(x, y)) {
                    drawRect(colors[i % colors.size], Offset(x, y), Size(10f + b[2] * 14f, 8f + b[3] * 8f))
                }
            }
        }
        val grow by animateFloatAsState(if (t.value > .02f) 1f else .3f, spring(dampingRatio = .4f), label = "grow")
        Text(message, Modifier.padding(32.dp).graphicsLayer { scaleX = grow; scaleY = grow },
            fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
    }
}
