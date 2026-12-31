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
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import java.time.LocalDate

data class AppInfo(val pkg: String, val name: String)

fun usageAllowed(c: Context) = c.getSystemService(AppOpsManager::class.java)
    .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED

fun gateOn(c: Context) = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
    ?.contains("${c.packageName}/") == true

fun apps(c: Context): List<AppInfo> {
    val pm = c.packageManager
    val skip = setOf(c.packageName, "com.android.settings", c.getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage)
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { AppInfo(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }.filter { it.pkg !in skip }.sortedBy { it.name.lowercase() }
}

/** Saves daily totals, because Android forgets detailed usage after a few days. */
fun recordUsage(c: Context, daysBack: Int) {
    if (!usageAllowed(c)) return
    val store = Store(c)
    val names = apps(c).map { it.pkg }.toSet()
    (daysBack downTo 0).forEach { ago ->
        val use = if (ago == 0) usageToday(c) else usageBetween(c, dayStart(ago.toLong()), dayStart(ago - 1L))
        val total = use.filterKeys { it in names }.values.sum()
        if (total > 0) store.record(LocalDate.now().minusDays(ago.toLong()), total)
    }
}

fun time(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }

@Composable
fun AppIcon(c: Context, pkg: String) {
    val image = remember(pkg) {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        runCatching { c.packageManager.getApplicationIcon(pkg).apply { setBounds(0, 0, 96, 96); draw(android.graphics.Canvas(b)) } }
        b.asImageBitmap()
    }
    Image(image, null, Modifier.size(32.dp))
}

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

@Composable
fun Dial(label: String, unit: String, start: Int, range: IntRange, enabled: Boolean = true, save: (Int) -> Unit) {
    var v by remember { mutableFloatStateOf(start.toFloat()) }
    Text("$label: ${v.toInt()}$unit")
    Slider(v, { v = it; save(it.toInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(), enabled = enabled)
}

@Composable
fun Words(label: String, start: String, save: (String) -> Unit) {
    var v by remember { mutableStateOf(start) }
    OutlinedTextField(v, { v = it; save(it) }, Modifier.fillMaxWidth(), label = { Text(label) })
}

// Screens 0 to 3 are the tabs; the rest open on top of them.
private const val SESSION = 4
private const val HABITS = 5
private const val STREAK = 6
private const val SETTINGS = 7

class MainActivity : ComponentActivity() {
    private var refresh by mutableIntStateOf(0)
    override fun onResume() { super.onResume(); refresh++ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var screen by remember { mutableIntStateOf(0) }
            val store = remember { Store(this) }
            BackHandler(screen != 0) { screen = 0 }
            AppTheme {
                AnimatedContent(screen, Modifier.fillMaxSize().safeDrawingPadding(), label = "screen", transitionSpec = {
                    (slideInVertically { it / 16 } + fadeIn(tween(350))) togetherWith fadeOut(tween(150))
                }) { s ->
                    when (s) {
                        0 -> Today(refresh) { screen = it }
                        1 -> Thresholds(refresh)
                        2 -> Insights(refresh)
                        3 -> Gatekeeper()
                        SESSION -> FocusSession()
                        HABITS -> Habits()
                        STREAK -> Streak()
                        else -> SettingsPage()
                    }
                }
                val on = remember(screen, refresh) { store.session() != null }
                NavBar(listOf("Home" to Icons.Rounded.WbTwilight, "Limits" to Icons.Rounded.Apps,
                    "Stats" to Icons.Rounded.Insights, "Guard" to Icons.Rounded.Shield),
                    screen, Modifier.align(Alignment.BottomCenter).navigationBarsPadding(), { screen = SESSION }, on || screen == SESSION) { screen = it }
                SessionCheers()
            }
        }
    }
}

private val QUOTES = listOf(
    "Keep some of today for yourself." to "Start with one small thing you meant to do.",
    "Slow is still forward." to "Put the phone down and take three breaths.",
    "Your attention is yours." to "Spend it on something you'd be glad to remember.",
    "Begin before you feel ready." to "Ten minutes is enough to get going.",
    "Do the hard thing first." to "The rest of the day gets lighter.",
    "Boredom is not an emergency." to "Let it sit for a minute.",
    "Small and daily beats big and someday." to "Pick the version you can do today.",
    "You don't need more motivation." to "You need the first two minutes.",
    "Rest on purpose." to "Scrolling is not the same as resting.",
    "Close the tab in your head." to "Write it down and return to one thing.",
    "Missed yesterday?" to "Today is still unused.",
    "Make the good thing easy." to "Put the book where the phone was.",
    "Finish something." to "One done task beats five started ones.",
    "Sleep is part of the work." to "Tonight's choice is tomorrow's focus.",
    "Nobody is keeping score but you." to "Make it an honest one.",
    "Look up." to "Someone near you would like your attention.",
    "Practice is quiet." to "Results are loud later.",
    "Say no to one thing." to "That is a yes to something else.",
    "The feed has no end." to "You have to make one.")

@Composable
fun Today(refresh: Int, go: (Int) -> Unit) {
    val c = LocalContext.current
    val store = remember { Store(c) }
    var total by remember { mutableLongStateOf(store.history()[LocalDate.now().toString()] ?: 0L) }
    var used by remember { mutableStateOf(mapOf<String, Long>()) }
    LaunchedEffect(refresh) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            recordUsage(c, 6)
            used = usageToday(c)
        }
        total = store.history()[LocalDate.now().toString()] ?: 0L
    }
    Page {
        Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.MoreHoriz, "Settings") { go(SETTINGS) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Wordmark()
                Text(LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d")), color = Dim, fontSize = 13.sp)
            }
            RoundButton(Icons.Rounded.HourglassBottom, "Focus session") { go(SESSION) }
        }
        val limits = store.limits()
        val allowed = store.rules().filter { r -> r.apps.any { it in limits } }.sumOf { r -> r.minutes * (if (r.shared) 1 else r.apps.size) }
        val spent = limits.keys.sumOf { used[it] ?: 0L } / 60_000
        val share = if (allowed > 0) spent.toFloat() / allowed else total / (store.goalHours * 3_600_000f)
        Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            UsageDial(share, time(total), "${(share * 100).toInt()}% of ${if (allowed > 0) "daily limits" else "your daily budget"}")
        }
        if (!usageAllowed(c) || !gateOn(c)) Panel {
            Heading("Two switches to turn on")
            if (!usageAllowed(c)) Button({ c.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text("Allow usage access") }
            if (!gateOn(c)) Button({ c.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) { Text("Turn on the gate") }
            Text("Blocked by Android? Settings > Apps > COPE > menu > Allow restricted settings.", color = Dim, fontSize = 13.sp)
        }
        val quote = QUOTES[LocalDate.now().dayOfYear % QUOTES.size]
        Panel {
            Heading(quote.first)
            Text(quote.second, color = Dim)
        }
        OneThing(store)
        QuestPanel(store)
        Panel(2) {
            Label("Daily dose")
            Heading(jokeToday())
        }
        var rated by remember { mutableIntStateOf(0) }
        val pending = remember(rated, refresh) { store.toRate() }
        pending.firstOrNull()?.takeIf { !store.rulesLocked() }?.let { e ->
            Panel(1) {
                Label("Teach ${store.keeperName} · ${pending.size} left")
                Text("${e.getString("app")}: \"${e.getString("reason")}\"")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ store.rate(e.getLong("id"), true); rated++ }) { Text("Was needed") }
                    OutlinedButton({ store.rate(e.getLong("id"), false); rated++ }) { Text("Excuse") }
                }
            }
        }
        val habits = store.habits()
        val done = habits.count { it.doneOn(LocalDate.now()) }
        Panel(2, onClick = { go(HABITS) }) {
            Heading("Habits")
            Text(if (habits.isEmpty()) "Add your first habit." else if (done == habits.size) praise(store.strictness) else "$done of ${habits.size} done today", color = Dim)
        }
        Panel(3, onClick = { go(STREAK) }) {
            Heading("Streak")
            Text("${store.days()} days clean", color = Dim)
        }
    }
}

@Composable
fun OneThing(store: Store) {
    Panel {
        Label("The one thing today")
        Heading(store.oneThing.ifBlank { "Not set yet." })
        Text("Change it in Settings.", color = Dim, fontSize = 13.sp)
    }
}

@Composable
fun SettingsPage() {
    val c = LocalContext.current
    val store = remember { Store(c) }
    val open = !rulesLocked(store)
    Page {
        Title("Settings")
        RuleLockPanel(store)
        Panel {
            Heading("Look")
            Segmented(MODES, if (appearance == 1) 0 else 1) { appearance = it + 1; store.mode = it + 1 }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Moving scenery", Modifier.weight(1f))
                Switch(Motion, { Motion = it; store.motion = it })
            }
        }
        Panel {
            Heading("The one thing today")
            Words("If only one thing gets done, it is...", store.oneThing) { store.oneThing = it.take(80) }
            Text("Shown on your home screen and at the gate.", color = Dim, fontSize = 13.sp)
        }
        Panel(1) {
            Heading("Passes")
            Dial("Longest pass", " min", store.maxMinutes, 1..60, open) { store.maxMinutes = it }
            Dial("Passes per app per day", "", store.maxPasses, 0..10, open) { store.maxPasses = it }
            Dial("Breathing pause", " s", store.breathe, 0..30, open) { store.breathe = it }
            Dial("Override length (0 = never)", " min", store.overrideMinutes, 0..10, open) { store.overrideMinutes = it }
            Dial("Overrides per app per day", "", store.overridesPerDay, 1..5, open) { store.overridesPerDay = it }
            Dial("Daily screen budget", " h", store.goalHours, 1..12, open) { store.goalHours = it }
        }
    }
}
