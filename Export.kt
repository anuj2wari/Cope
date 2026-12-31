package com.focusgate

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDate
import java.time.ZoneId
import kotlin.concurrent.thread

private fun gather(c: Context, reasons: Boolean, withStreak: Boolean): ReportData {
    recordUsage(c, 6)
    val store = Store(c)
    val today = LocalDate.now()
    val dates = (29 downTo 0).map { today.minusDays(it.toLong()) }
    val history = store.history()
    val (hours, perApp) = if (usageAllowed(c)) lastWeek(c) else LongArray(24) to emptyMap<String, Long>()
    val names = apps(c).associate { it.pkg to it.name }
    // Start at the first recorded day, so a new install isn't shown as a month of gaps.
    val days = dates.dropWhile { history[it.toString()] == null }.ifEmpty { listOf(today) }
        .map { DayUse(it.toString(), history[it.toString()] ?: 0L, it.dayOfWeek.value >= 6) }
    val habits = store.habits().map { h ->
        val born = java.time.Instant.ofEpochMilli(h.id).atZone(ZoneId.systemDefault()).toLocalDate()
        val span = dates.filter { !it.isBefore(born) }
        HabitLine(h.name, span.count { h.doneOn(it) }, span.size.coerceAtLeast(1))
    }
    val checkIns = store.logs().map { CheckIn(it.getString("date"), it.getString("app"), it.getString("reason"), it.getBoolean("allow"), it.optBoolean("override")) }
    return ReportData(today.toString(), store.goalHours, days,
        perApp.entries.sortedByDescending { it.value }.take(8).map { (names[it.key] ?: it.key) to it.value },
        hours, habits, store.sessions(), checkIns, reasons, if (withStreak) store.days() to store.best() else null)
}

@Composable
fun ExportPanel() {
    val c = LocalContext.current.applicationContext
    var reasons by remember { mutableStateOf(false) }
    var streak by remember { mutableStateOf(false) }
    fun save(uri: Uri?, build: (ReportData) -> String) {
        if (uri == null) return
        val r = reasons
        val s = streak
        thread {
            val ok = runCatching { c.contentResolver.openOutputStream(uri)!!.use { it.write(build(gather(c, r, s)).toByteArray()) } }.isSuccess
            Handler(Looper.getMainLooper()).post { Toast.makeText(c, if (ok) "Saved." else "Couldn't save the file.", Toast.LENGTH_SHORT).show() }
        }
    }
    val html = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { save(it, ::reportHtml) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { save(it, ::reportCsv) }
    Panel {
        Heading("Export my data")
        Text("A report with charts and advice, or a CSV for your own analysis.", color = Dim)
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Include the reasons I typed", Modifier.weight(1f)); Switch(reasons, { reasons = it }) }
        Row(verticalAlignment = Alignment.CenterVertically) { Text("Include my streak", Modifier.weight(1f)); Switch(streak, { streak = it }) }
        Button({ html.launch("cope-report-${LocalDate.now()}.html") }, Modifier.fillMaxWidth()) { Text("Save report") }
        OutlinedButton({ csv.launch("cope-data-${LocalDate.now()}.csv") }, Modifier.fillMaxWidth()) { Text("Save CSV") }
    }
}
