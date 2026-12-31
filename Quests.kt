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
fun QuestPanel(store: Store) {
    var version by remember { mutableIntStateOf(0) }
    val quests = remember(version) { store.quests() }
    val buzz = androidx.compose.ui.platform.LocalHapticFeedback.current
    Panel(1) {
        Heading("Today's tasks for you")
        Text("${quests.count { it.done }} of ${quests.size} done · they adapt to what you finish", color = Dim, fontSize = 13.sp)
        quests.forEachIndexed { i, q ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(q.done, {
                    store.toggleQuest(i); version++
                    if (it) buzz.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                })
                Column(Modifier.weight(1f)) {
                    Text(q.text, color = if (q.done) Dim else Cream)
                    Text("${q.cat} · level ${q.level} · ${q.why}", color = Dim, fontSize = 12.sp)
                }
                if (!q.done) IconButton({ store.swapQuest(i); version++ }) { Icon(Icons.Rounded.Refresh, "Swap this task", tint = Dim) }
            }
        }
        if (quests.isNotEmpty() && quests.all { it.done }) Text(praise(store.strictness), color = Sage)
    }
}
