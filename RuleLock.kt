package com.focusgate

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val LENGTHS = listOf("1 hour" to 60L, "1 day" to 1440L, "3 days" to 4320L, "1 week" to 10080L, "30 days" to 43200L)

private fun until(ms: Long): String = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM, h:mm a"))

/** Re-checks every second, so screens unfreeze by themselves when the lock ends. */
@Composable
fun rulesLocked(store: Store): Boolean {
    var locked by remember { mutableStateOf(store.rulesLocked()) }
    LaunchedEffect(Unit) { while (true) { locked = store.rulesLocked(); delay(1000) } }
    return locked
}

@Composable
fun LockNotice(store: Store) {
    Panel {
        Heading("Rules are locked")
        Text("Until ${until(store.rulesLockedUntil)}. No unlock button.", color = Dim)
    }
}

@Composable
fun RuleLockPanel(store: Store) {
    var pick by remember { mutableIntStateOf(1) }
    var confirm by remember { mutableStateOf(false) }
    var version by remember { mutableIntStateOf(0) }
    val locked = rulesLocked(store)
    val end = remember(version, locked) { store.rulesLockedUntil }
    Panel {
        Heading("Lock my rules")
        Text(if (locked) "Locked until ${until(end)}. You can extend it, not shorten it."
            else "Stops you loosening your own limits, passes and Guard settings.", color = Dim)
        LENGTHS.indices.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { i -> FilterChip(pick == i, { pick = i }, { Text(LENGTHS[i].first) }) }
            }
        }
        Button({ confirm = true }, Modifier.fillMaxWidth()) { Text("Lock for ${LENGTHS[pick].first}") }
        Text("This can't stop you turning the gate off in Android settings or removing the app.", color = Dim, fontSize = 12.sp)
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Lock rules for ${LENGTHS[pick].first}?") },
        text = { Text("You can't undo this until the time is up.") },
        confirmButton = { TextButton({ store.rulesLockedUntil = System.currentTimeMillis() + LENGTHS[pick].second * 60_000L; confirm = false; version++ }) { Text("Lock it") } },
        dismissButton = { TextButton({ confirm = false }) { Text("Cancel") } })
}
