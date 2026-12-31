package com.focusgate

import android.app.DatePickerDialog
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

private val MILESTONES = listOf(1, 3, 7, 14, 30, 60, 90, 180, 365)

@Composable
fun Streak() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var version by remember { mutableIntStateOf(0) }
    var asking by remember { mutableStateOf(false) }
    var urge by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    Page {
        val days = remember(version) { store.days() }
        val best = remember(version) { store.best() }
        val next = MILESTONES.firstOrNull { it > days } ?: (days.toInt() / 365 + 1) * 365
        Title("Streak", "One day at a time. Boring advice, works anyway.")
        Ring(days.toFloat() / next, "$days", if (days == 1L) "day clean" else "days clean", Sage)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("best", "${best}d", Modifier.weight(1f))
            Stat("clean days", "${remember(version) { store.cleanPercent() }}%", Modifier.weight(1f))
            Stat("urges beaten", "${remember(version) { store.urgesBeaten }}", Modifier.weight(1f))
        }
        Button({ urge = true }, Modifier.fillMaxWidth().height(54.dp)) { Text("I have an urge. Help.") }
        OutlinedButton({ asking = true }, Modifier.fillMaxWidth()) { Text("I relapsed, reset") }
        Panel(1) {
            Text("Last 5 weeks", fontSize = 18.sp)
            val today = LocalDate.now()
            remember(version) { (34L downTo 0L).map { store.cleanOn(today.minusDays(it)) } }.chunked(7).forEach { week ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    week.forEach { clean ->
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(8.dp))
                            .background(when (clean) { true -> Sage; false -> Coral; null -> Cream.copy(.08f) }))
                    }
                }
            }
        }
        Panel(2) {
            Text("Milestones", fontSize = 18.sp)
            MILESTONES.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { m ->
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (best >= m) Coral else Cream.copy(.08f)).padding(14.dp),
                            contentAlignment = Alignment.Center) { Text("${m}d", color = if (best >= m) Ink else Dim, fontSize = 18.sp) }
                    }
                }
            }
        }
        TextButton({
            val d = store.startDate()
            DatePickerDialog(c, { _, y, m, day -> store.setStart(LocalDate.of(y, m + 1, day)); version++ },
                d.year, d.monthValue - 1, d.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
        }) { Text("Change start date") }
        remember(version) { store.relapses().reversed() }.forEach { r ->
            Panel {
                Text("${r.date} · after ${r.streak} clean days")
                if (r.note.isNotEmpty()) Text(r.note, color = Dim)
            }
        }
    }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Reset the counter?") },
        text = { Column { Text("One slip doesn't erase your progress. What led to it?"); OutlinedTextField(note, { note = it }, label = { Text("Note (optional)") }) } },
        confirmButton = { TextButton({ store.relapse(note.trim()); note = ""; asking = false; version++ }) { Text("Reset") } },
        dismissButton = { TextButton({ asking = false }) { Text("Cancel") } })
    if (urge) {
        val breath by rememberInfiniteTransition(label = "urge").animateFloat(.5f, 1f,
            infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breath")
        AlertDialog(
            onDismissRequest = { urge = false },
            title = { Text("Ride it out") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(180.dp).graphicsLayer { scaleX = breath; scaleY = breath }.clip(CircleShape).background(Sage.copy(.7f)))
                    Text("Breathe in as it grows, out as it shrinks. Urges pass. Then stand up, drink water, leave the room.")
                }
            },
            confirmButton = { TextButton({ store.urgesBeaten++; urge = false; version++ }) { Text("I beat it") } },
            dismissButton = { TextButton({ urge = false }) { Text("Close") } })
    }
}
