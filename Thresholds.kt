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

private fun hm(m: Int) = if (m >= 60) "${m / 60}h" + (if (m % 60 > 0) " ${m % 60}m" else "") else "${m}m"
private fun at(m: Int) = "%d:%02d".format(m / 60, m % 60)

@Composable
fun AppPicker(all: List<AppInfo>, chosen: Set<String>, change: (Set<String>) -> Unit) {
    val c = LocalContext.current
    var search by remember { mutableStateOf("") }
    OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search apps (${chosen.size} selected)") }, singleLine = true)
    LazyColumn(Modifier.fillMaxWidth().height(260.dp)) {
        items(all.filter { it.name.contains(search, true) }.sortedByDescending { it.pkg in chosen }, key = { it.pkg }) { app ->
            val on = app.pkg in chosen
            Row(Modifier.fillMaxWidth().clickable { change(if (on) chosen - app.pkg else chosen + app.pkg) }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically) {
                AppIcon(c, app.pkg)
                Text(app.name, Modifier.weight(1f).padding(start = 12.dp))
                Checkbox(on, null)
            }
        }
    }
}

@Composable
private fun AppRows(all: List<AppInfo>, apps: Set<String>, modifier: Modifier) {
    val c = LocalContext.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if ("*" in apps) Text("Every app")
        apps.filter { it != "*" }.take(3).forEach { pkg ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(c, pkg)
                Text(all.firstOrNull { it.pkg == pkg }?.name ?: pkg, Modifier.padding(start = 10.dp), maxLines = 1)
            }
        }
        if (apps.size > 3) Text("+${apps.size - 3} more", color = Dim, fontSize = 13.sp)
    }
}

@Composable
fun Thresholds(refresh: Int) {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var version by remember { mutableIntStateOf(0) }
    var rule by remember { mutableStateOf<Rule?>(null) }
    var schedule by remember { mutableStateOf<Schedule?>(null) }
    var all by remember { mutableStateOf(listOf<AppInfo>()) }
    var used by remember { mutableStateOf(mapOf<String, Long>()) }
    LaunchedEffect(refresh) { all = apps(c).filter { lockable(c, it.pkg) }; used = usageToday(c) }
    val rules = remember(version, refresh) { store.rules() }
    val schedules = remember(version, refresh) { store.schedules() }
    val newRule = Rule(0, emptySet(), 30, false, 0)
    val locked = rulesLocked(store)
    LaunchedEffect(locked) { if (locked) { rule = null; schedule = null } }

    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Title("Limits") }
            if (!locked) RoundButton(Icons.Rounded.Add, "New limit") { rule = newRule }
        }
        if (locked) LockNotice(store)
        Label("Limits · ${rules.size}")
        Panel {
            rules.forEach { r ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !locked) { rule = r }, verticalAlignment = Alignment.CenterVertically) {
                    AppRows(all, r.apps, Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(hm(r.minutes), fontFamily = Serif, fontSize = 24.sp)
                        Text("${if (r.shared) "shared" else "per app"} · ${DAY_NAMES[r.days]}", color = Dim, fontSize = 12.sp)
                        val spent = r.apps.map { (used[it] ?: 0L) / 60_000 }
                        val reached = if (r.shared) (if (spent.sum() >= r.minutes) r.apps.size else 0) else spent.count { it >= r.minutes }
                        if (reached > 0) Text(if (r.apps.size == 1 || r.shared) "Limit reached" else "$reached of ${r.apps.size} reached", color = look.second, fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = Cream.copy(alpha = .08f))
            }
            TextButton({ rule = newRule }, enabled = !locked) { Text("+ New limit") }
        }
        Label("Schedules · ${schedules.size}")
        Panel(1) {
            schedules.forEach { s ->
                Row(Modifier.fillMaxWidth().clickable(enabled = !locked) { schedule = s }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontFamily = Serif, fontSize = 20.sp)
                        Text(if ("*" in s.apps) "Every app" else "${s.apps.size} apps", color = Dim, fontSize = 13.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${at(s.start)} to ${at(s.end)}")
                        Text(DAY_NAMES[s.days], color = Dim, fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = Cream.copy(alpha = .08f))
            }
            listOf(Triple("Mornings", 6 * 60, 9 * 60), Triple("Work", 9 * 60, 17 * 60), Triple("Wind down", 22 * 60, 7 * 60)).forEach { (n, a, b) ->
                TextButton({ schedule = Schedule(0, n, emptySet(), a, b, 0) }, enabled = !locked) { Text("+ $n") }
            }
        }
        Panel(2) {
            Heading("Hard lock")
            Text("For days when you don't trust yourself at all.", color = Dim)
        }
        LockControls(c, store, all)
    }

    rule?.let { r ->
        var chosen by remember(r.id) { mutableStateOf(r.apps) }
        var minutes by remember(r.id) { mutableFloatStateOf(r.minutes.toFloat()) }
        var shared by remember(r.id) { mutableStateOf(r.shared) }
        var days by remember(r.id) { mutableIntStateOf(r.days) }
        AlertDialog(onDismissRequest = { rule = null },
            title = { Text(if (r.id == 0L) "New limit" else "Edit limit", fontFamily = Serif) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppPicker(all, chosen) { chosen = it }
                    Text("${hm(minutes.toInt())} a day")
                    Slider(minutes, { minutes = it }, valueRange = 5f..240f)
                    Segmented(listOf("Per app", "Shared"), if (shared) 1 else 0) { shared = it == 1 }
                    Segmented(DAY_NAMES, days) { days = it }
                }
            },
            confirmButton = {
                TextButton({
                    val saved = Rule(if (r.id == 0L) System.currentTimeMillis() else r.id, chosen, minutes.toInt(), shared, days)
                    store.saveRules(store.rules().filter { it.id != r.id } + saved); rule = null; version++
                }, enabled = chosen.isNotEmpty()) { Text("Save") }
            },
            dismissButton = {
                TextButton({ if (r.id != 0L) store.saveRules(store.rules().filter { it.id != r.id }); rule = null; version++ }) { Text(if (r.id == 0L) "Cancel" else "Delete") }
            })
    }

    schedule?.let { s ->
        var name by remember(s) { mutableStateOf(s.name) }
        var chosen by remember(s) { mutableStateOf(s.apps) }
        var start by remember(s) { mutableFloatStateOf(s.start / 30f) }
        var end by remember(s) { mutableFloatStateOf(s.end / 30f) }
        var days by remember(s) { mutableIntStateOf(s.days) }
        AlertDialog(onDismissRequest = { schedule = null },
            title = { Text("Schedule", fontFamily = Serif) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it.take(30) }, label = { Text("Name") }, singleLine = true)
                    Text("From ${at(start.toInt() * 30)}")
                    Slider(start, { start = it }, valueRange = 0f..47f)
                    Text("Until ${at(end.toInt() * 30)}")
                    Slider(end, { end = it }, valueRange = 0f..47f)
                    Segmented(DAY_NAMES, days) { days = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Every app", Modifier.weight(1f))
                        Switch("*" in chosen, { chosen = if (it) setOf("*") else emptySet() })
                    }
                    if ("*" !in chosen) AppPicker(all, chosen) { chosen = it }
                }
            },
            confirmButton = {
                TextButton({
                    val saved = Schedule(if (s.id == 0L) System.currentTimeMillis() else s.id, name.ifBlank { "Schedule" }, chosen,
                        start.toInt() * 30, end.toInt() * 30, days)
                    store.saveSchedules(store.schedules().filter { it.id != s.id } + saved); schedule = null; version++
                }, enabled = chosen.isNotEmpty() && start.toInt() != end.toInt()) { Text("Save") }
            },
            dismissButton = {
                TextButton({ if (s.id != 0L) store.saveSchedules(store.schedules().filter { it.id != s.id }); schedule = null; version++ }) { Text(if (s.id == 0L) "Cancel" else "Delete") }
            })
    }
}
