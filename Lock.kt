package com.focusgate

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Apps that must always open, so a lock can never strand you. */
fun neverLock(c: Context): Set<String> {
    val pm = c.packageManager
    val homes = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0).map { it.activityInfo.packageName }
    val dialer = c.getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage
    return (homes + listOfNotNull(dialer) + c.packageName + "com.android.settings" + "com.android.phone").toSet()
}

fun lockable(c: Context, pkg: String) = pkg !in neverLock(c) && !pkg.contains("clock", true) && pm(c, pkg)

private fun pm(c: Context, pkg: String) = c.packageManager.getLaunchIntentForPackage(pkg) != null

fun clock(ms: Long): String {
    val s = (ms + 999) / 1000
    val tail = "${(s / 60 % 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
    return if (s >= 3600) "${s / 3600}:$tail" else tail
}

@Composable
fun ColumnScope.LockControls(c: Context, store: Store, all: List<AppInfo>) {
    var minutes by remember { mutableFloatStateOf(25f) }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    var search by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var version by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }
    val locks = remember(version) { store.locks() }
    val apps = all.filter { lockable(c, it.pkg) }

    val active = locks.filterValues { it > now }
    if (active.isNotEmpty()) Panel {
        Heading("Locked right now")
        active.forEach { (pkg, until) ->
            Row {
                Text(if (pkg == "*") "Every app" else apps.firstOrNull { it.pkg == pkg }?.name ?: pkg, Modifier.weight(1f))
                Text(clock(until - now), color = Coral, fontSize = 18.sp)
            }
        }
        Text("No unlock button. That is the point.", color = Dim, fontSize = 13.sp)
    }
    Panel(1) {
        val m = minutes.toInt()
        Heading("Lock for ${if (m >= 60) "${m / 60}h ${m % 60}m" else "$m minutes"}")
        Slider(minutes, { minutes = it }, valueRange = 5f..720f)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(25, 60, 120, 480).forEach { preset ->
                FilterChip(m == preset, { minutes = preset.toFloat() }, { Text(if (preset < 60) "${preset}m" else "${preset / 60}h") })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Every app", Modifier.weight(1f))
            Switch("*" in chosen, { chosen = if (it) setOf("*") else emptySet() })
        }
        Button({ confirm = true }, Modifier.fillMaxWidth().height(52.dp), enabled = chosen.isNotEmpty()) {
            Text(if ("*" in chosen) "Lock every app" else "Lock ${chosen.size} selected")
        }
        Text("Phone, Settings, Clock and your home screen always stay open. The gate must be on.", color = Dim, fontSize = 12.sp)
    }
    if ("*" !in chosen) Panel(2) {
        Heading("Or pick apps")
        OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text("Search apps") }, singleLine = true)
        apps.filter { it.name.contains(search, true) }.sortedByDescending { it.pkg in chosen }.forEach { app ->
            key(app.pkg) {
                val on = app.pkg in chosen
                Row(Modifier.fillMaxWidth().clickable { chosen = if (on) chosen - app.pkg else chosen + app.pkg }, verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(c, app.pkg)
                    Text(app.name, Modifier.weight(1f).padding(start = 12.dp))
                    Checkbox(on, null)
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Lock for ${minutes.toInt()} minutes?") },
        text = { Text("You can't undo this until the time is up.") },
        confirmButton = { TextButton({ chosen.forEach { store.lock(it, minutes.toInt()) }; chosen = emptySet(); confirm = false; version++; now = System.currentTimeMillis() }) { Text("Lock it") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}
