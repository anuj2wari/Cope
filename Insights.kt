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

private data class AppUse(val name: String, val pkg: String, val ms: Long)

/** Foreground time over the last week, split by hour of day and by app. */
fun lastWeek(c: android.content.Context): Pair<LongArray, Map<String, Long>> {
    val names = apps(c).map { it.pkg }.toSet()
    val events = c.getSystemService(android.app.usage.UsageStatsManager::class.java).queryEvents(dayStart(6), System.currentTimeMillis())
    val e = android.app.usage.UsageEvents.Event()
    val hours = LongArray(24)
    val perApp = HashMap<String, Long>()
    var front: String? = null
    var since = 0L
    val zone = java.time.ZoneId.systemDefault()
    fun close(until: Long) {
        val pkg = front ?: return
        var from = since
        while (from < until) {
            val at = java.time.Instant.ofEpochMilli(from).atZone(zone)
            val nextHour = at.truncatedTo(java.time.temporal.ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
            val end = minOf(until, nextHour)
            hours[at.hour] += end - from
            perApp[pkg] = (perApp[pkg] ?: 0L) + end - from
            from = end
        }
        front = null
    }
    while (events.hasNextEvent()) {
        events.getNextEvent(e)
        if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED) {
            close(e.timeStamp)
            if (e.packageName in names) { front = e.packageName; since = e.timeStamp }
        } else if (e.eventType == android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED && e.packageName == front) close(e.timeStamp)
    }
    close(System.currentTimeMillis())
    return hours to perApp
}

private fun hourName(h: Int) = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"

@Composable
private fun Bar(label: String, value: String, share: Float, color: Color) {
    val w by animateFloatAsState(share.coerceIn(0f, 1f), tween(800), label = "row")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row { Text(label, Modifier.weight(1f), maxLines = 1); Text(value, color = Dim, fontSize = 13.sp) }
        Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Cream.copy(alpha = .1f))) {
            Box(Modifier.fillMaxWidth(w).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

@Composable
fun Insights(refresh: Int) {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var range by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var hours by remember { mutableStateOf(LongArray(24)) }
    var top by remember { mutableStateOf(listOf<AppUse>()) }
    LaunchedEffect(refresh) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            if (usageAllowed(c)) {
                val (h, perApp) = lastWeek(c)
                val names = apps(c).associate { it.pkg to it.name }
                hours = h
                top = perApp.entries.sortedByDescending { it.value }.take(5).map { AppUse(names[it.key] ?: it.key, it.key, it.value) }
            }
        }
    }
    val today = java.time.LocalDate.now()
    val days = if (range == 0) 7 else 30
    val history = remember(refresh) { store.history() }
    val log = remember(refresh) { store.logs() }
    val habits = remember(refresh) { store.habits() }
    val dates = (days - 1 downTo 0).map { today.minusDays(it.toLong()) }
    val values = dates.map { history[it.toString()] ?: 0L }
    val known = values.filter { it > 0 }
    val average = if (known.isEmpty()) 0L else known.sum() / known.size
    val before = (days until days * 2).mapNotNull { history[today.minusDays(it.toLong()).toString()] }
    val keys = dates.map { it.toString() }.toSet()
    val inRange = log.filter { it.getString("date") in keys }
    val refused = inRange.count { !it.getBoolean("allow") }
    val focused = remember(refresh, range) { store.sessions().filter { it.first in keys }.sumOf { it.second } }
    val budget = store.goalHours * 3_600_000L
    val over = known.count { it > budget }
    val peak = hours.indices.maxByOrNull { hours[it] } ?: 0
    val todayMs = history[today.toString()] ?: 0L

    Page {
        Title("Stats", "What happened, and what to do about it.")
        Segmented(listOf("Week", "Month"), range) { range = it; picked = null }

        Panel {
            Label("The short version")
            Heading(when {
                known.isEmpty() -> "Not enough data yet."
                average <= budget -> "You're within your budget on average."
                else -> "You're ${time(average - budget)} over budget on a typical day."
            })
            if (known.isNotEmpty()) {
                Text("Daily average ${time(average)} against a ${store.goalHours}h budget. $over of ${known.size} days went over.", color = Dim)
                Text("Today so far: ${time(todayMs)}.", color = Dim)
            }
            if (before.isNotEmpty() && known.isNotEmpty()) {
                val diff = average - before.sum() / before.size
                Text("${time(kotlin.math.abs(diff))} ${if (diff > 0) "more" else "less"} per day than the period before.", color = if (diff > 0) look.second else Sage)
            }
            if (hours[peak] > 0) Text("Next step: your phone pulls hardest around ${hourName(peak)}. Add a schedule there in Limits.", color = Coral)
        }

        Panel(1) {
            Heading("Daily screen time")
            val i = picked
            Text(if (i == null || i >= dates.size) "Tap a bar. Gold bars went over budget." else
                "${dates[i].format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM"))}: ${time(values[i])}", color = Dim, fontSize = 13.sp)
            val max = maxOf(values.maxOrNull() ?: 0L, budget)
            Box(Modifier.fillMaxWidth().height(140.dp)) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(if (range == 0) 8.dp else 2.dp)) {
                    values.forEachIndexed { n, v ->
                        val h by animateFloatAsState(v.toFloat() / max, tween(700), label = "bar")
                        Box(Modifier.weight(1f).fillMaxHeight().clickable { picked = n }, contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().height((134 * h + 4).dp).clip(RoundedCornerShape(6.dp))
                                .background((if (v > budget) look.second else Coral).copy(alpha = if (picked == null || picked == n) 1f else .4f)))
                        }
                    }
                }
                Canvas(Modifier.fillMaxSize()) {
                    val y = size.height * (1f - budget.toFloat() / max) + 2f
                    drawLine(Cream.copy(alpha = .6f), Offset(0f, y), Offset(size.width, y), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
                }
            }
            if (range == 0) Row { dates.forEach { Text(it.dayOfWeek.name.take(1), Modifier.weight(1f), color = Dim, fontSize = 12.sp, textAlign = TextAlign.Center) } }
            Text("Dashed line is your budget.", color = Dim, fontSize = 12.sp)
        }

        if (top.isNotEmpty()) Panel(2) {
            Heading("Where it went (last 7 days)")
            val total = hours.sum().coerceAtLeast(1L)
            top.forEach { Bar(it.name, "${time(it.ms)} · ${100 * it.ms / total}%", it.ms.toFloat() / top.first().ms, Coral) }
        }

        if (hours.sum() > 0) Panel(3) {
            Heading("When you reach for it (last 7 days)")
            listOf("Morning, 5 AM to 12" to (5..11), "Afternoon, 12 to 5" to (12..16), "Evening, 5 to 10" to (17..21)).map { (n, r) -> n to r.sumOf { hours[it] } }
                .plus("Night, 10 PM to 5" to listOf(22, 23, 0, 1, 2, 3, 4).sumOf { hours[it] })
                .forEach { (n, ms) -> Bar(n, time(ms), ms.toFloat() / hours.sum(), look.second) }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("check-ins", "${inRange.size}", Modifier.weight(1f))
            Stat("refused", "$refused", Modifier.weight(1f))
            Stat("focused", time(focused), Modifier.weight(1f))
        }

        if (habits.isNotEmpty()) Panel(4) {
            Heading("Habit consistency")
            habits.forEach { h ->
                val born = java.time.Instant.ofEpochMilli(h.id).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                val possible = dates.count { !it.isBefore(born) }.coerceAtLeast(1)
                val done = dates.count { h.doneOn(it) }
                Bar(h.name, "$done of $possible days", done.toFloat() / possible, Sage)
            }
        }
        ExportPanel()
        Text("Older days fill in as you keep using the app.", color = Dim, fontSize = 12.sp)
    }
}
