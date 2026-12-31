package com.focusgate

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class Relapse(val date: String, val streak: Long, val note: String)

class Store(c: Context) {
    private val p = c.getSharedPreferences("gate", Context.MODE_PRIVATE)

    private fun int(k: String, d: Int) = p.getInt(k, d)
    private fun put(k: String, v: Int) = p.edit().putInt(k, v).apply()
    var theme: Int get() = int("theme", 0); set(v) = put("theme", v)
    var overrideMinutes: Int get() = int("ovMin", 3); set(v) = put("ovMin", v)
    var overridesPerDay: Int get() = int("ovMax", 2); set(v) = put("ovMax", v)
    var passMark: Int get() = int("pass", 55); set(v) = put("pass", v)
    var breathe: Int get() = int("breathe", 5); set(v) = put("breathe", v)
    var maxMinutes: Int get() = int("maxMin", 15); set(v) = put("maxMin", v)
    var maxPasses: Int get() = int("maxPass", 4); set(v) = put("maxPass", v)
    var goalHours: Int get() = int("goal", 4); set(v) = put("goal", v)
    var motion: Boolean get() = p.getBoolean("motion", true); set(v) = p.edit().putBoolean("motion", v).apply()
    var allowWords: String get() = p.getString("allowW", "") ?: ""; set(v) = p.edit().putString("allowW", v).apply()
    var denyWords: String get() = p.getString("denyW", "") ?: ""; set(v) = p.edit().putString("denyW", v).apply()
    var roast: String get() = p.getString("roast", "") ?: ""; set(v) = p.edit().putString("roast", v).apply()
    fun taught(): List<Pair<String, Boolean>> {
        val a = JSONArray(p.getString("taught", "[]")!!)
        return (0 until a.length()).map { a.getJSONObject(it) }.map { it.getString("text") to it.getBoolean("ok") }
    }
    fun teach(text: String, ok: Boolean) {
        val a = JSONArray(p.getString("taught", "[]")!!)
        a.put(JSONObject().put("text", text).put("ok", ok))
        while (a.length() > 200) a.remove(0)
        p.edit().putString("taught", a.toString()).apply()
    }
    var strictness: Int
        get() = p.getInt("strict", 1)
        set(v) { p.edit().putInt("strict", v).apply() }
    var bedtime: Boolean
        get() = p.getBoolean("bed", false)
        set(v) { p.edit().putBoolean("bed", v).apply() }
    var bedStart: Int
        get() = p.getInt("bedStart", 23)
        set(v) { p.edit().putInt("bedStart", v).apply() }
    var bedEnd: Int
        get() = p.getInt("bedEnd", 7)
        set(v) { p.edit().putInt("bedEnd", v).apply() }
    var focusUntil: Long
        get() = p.getLong("focus", 0L)
        set(v) { p.edit().putLong("focus", v).apply() }
    var urgesBeaten: Int
        get() = p.getInt("urges", 0)
        set(v) { p.edit().putInt("urges", v).apply() }
    fun sleeping(): Boolean {
        val h = java.time.LocalTime.now().hour
        if (!bedtime) return false
        return if (bedStart > bedEnd) h >= bedStart || h < bedEnd else h in bedStart until bedEnd
    }
    fun log(app: String, reason: String, allow: Boolean, features: Map<String, Double> = emptyMap(), override: Boolean = false) {
        val a = JSONArray(p.getString("log", "[]")!!)
        a.put(JSONObject().put("id", System.currentTimeMillis()).put("app", app).put("reason", reason).put("allow", allow)
            .put("override", override).put("f", JSONObject(features)).put("date", LocalDate.now().toString()))
        while (a.length() > 200) a.remove(0)
        p.edit().putString("log", a.toString()).apply()
    }
    fun weights(): Map<String, Double> {
        val o = JSONObject(p.getString("weights", "{}")!!)
        return o.keys().asSequence().associateWith { o.getDouble(it) }
    }
    fun rate(id: Long, good: Boolean) {
        val a = JSONArray(p.getString("log", "[]")!!)
        for (i in 0 until a.length()) {
            val e = a.getJSONObject(i)
            if (e.optLong("id") != id || e.has("good")) continue
            e.put("good", good)
            val f = e.optJSONObject("f") ?: JSONObject()
            val features = f.keys().asSequence().associateWith { f.getDouble(it) }
            p.edit().putString("weights", JSONObject(Brain.learn(weights(), features, good)).toString()).apply()
            teach(e.getString("reason"), good)
        }
        p.edit().putString("log", a.toString()).apply()
    }
    /** Passes can be rated 15 minutes later, refusals the next day, so you can't train your way in. */
    fun toRate() = logs().filter {
        it.has("id") && !it.has("good") && !it.optBoolean("override") && if (it.getBoolean("allow")) System.currentTimeMillis() - it.getLong("id") > 15 * 60_000
        else it.getString("date") != LocalDate.now().toString()
    }
    fun rated() = logs().count { it.has("good") }
    fun forget() = p.edit().remove("weights").remove("taught").apply()
    fun logs(): List<JSONObject> {
        val a = JSONArray(p.getString("log", "[]")!!)
        return (0 until a.length()).map { a.getJSONObject(it) }.reversed()
    }
    fun cleanOn(d: LocalDate): Boolean? =
        if (d.isBefore(date("first")) || d.isAfter(LocalDate.now())) null else relapses().none { it.date == d.toString() }

    fun locks(): Map<String, Long> {
        val o = JSONObject(p.getString("locks", "{}")!!)
        return o.keys().asSequence().associateWith { o.getLong(it) }
    }
    /** A lock can be extended but never shortened. */
    fun lock(pkg: String, minutes: Int) {
        val o = JSONObject(p.getString("locks", "{}")!!)
        o.put(pkg, maxOf(o.optLong(pkg), System.currentTimeMillis() + minutes * 60_000L))
        p.edit().putString("locks", o.toString()).apply()
    }
    fun lockedUntil(pkg: String) = locks().let { maxOf(it[pkg] ?: 0L, it["*"] ?: 0L) }

    fun habits(): List<Habit> {
        val a = JSONArray(p.getString("habits", "[]")!!)
        return (0 until a.length()).map { a.getJSONObject(it) }.map { o ->
            val d = o.getJSONArray("days")
            Habit(o.getLong("id"), o.getString("name"), (0 until d.length()).map { d.getString(it) }.toSet())
        }
    }
    private fun saveHabits(list: List<Habit>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("name", it.name).put("days", JSONArray(it.days.toList()))) }
        p.edit().putString("habits", a.toString()).apply()
    }
    fun addHabit(name: String) = saveHabits(habits() + Habit(System.currentTimeMillis(), name, emptySet()))
    fun removeHabit(id: Long) = saveHabits(habits().filter { it.id != id })
    fun toggleHabit(id: Long) {
        val today = LocalDate.now().toString()
        saveHabits(habits().map { if (it.id != id) it else it.copy(days = if (today in it.days) it.days - today else it.days + today) })
    }

    private fun array(k: String) = JSONArray(p.getString(k, "[]")!!).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun strings(o: JSONObject, k: String) = o.getJSONArray(k).let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
    private fun write(k: String, list: List<JSONObject>) = p.edit().putString(k, JSONArray(list).toString()).apply()

    /** Carries limits and bedtime over from earlier versions, once. */
    fun migrate() {
        if (p.getBoolean("v6", false)) return
        val old = JSONObject(p.getString("limits", "{}")!!)
        saveRules(rules() + old.keys().asSequence().toList().mapIndexed { i, k -> Rule(i + 1L, setOf(k), old.getInt(k), false, 0) })
        if (bedtime) saveSchedules(schedules() + Schedule(1, "Bedtime", old.keys().asSequence().toSet(), bedStart * 60, bedEnd * 60, 0))
        p.edit().putBoolean("v6", true).apply()
    }
    fun rules() = array("rules").map { Rule(it.getLong("id"), strings(it, "apps"), it.getInt("minutes"), it.getBoolean("shared"), it.getInt("days")) }
    fun saveRules(list: List<Rule>) = write("rules", list.map {
        JSONObject().put("id", it.id).put("apps", JSONArray(it.apps.toList())).put("minutes", it.minutes).put("shared", it.shared).put("days", it.days) })
    fun schedules() = array("schedules").map { Schedule(it.getLong("id"), it.getString("name"), strings(it, "apps"), it.getInt("start"), it.getInt("end"), it.getInt("days")) }
    fun saveSchedules(list: List<Schedule>) = write("schedules", list.map {
        JSONObject().put("id", it.id).put("name", it.name).put("apps", JSONArray(it.apps.toList())).put("start", it.start).put("end", it.end).put("days", it.days) })
    fun ruleFor(pkg: String): Rule? {
        val dow = LocalDate.now().dayOfWeek.value
        return rules().filter { pkg in it.apps && dayMatches(it.days, dow) }.minByOrNull { it.minutes }
    }
    fun limits(): Map<String, Int> {
        val dow = LocalDate.now().dayOfWeek.value
        return rules().filter { dayMatches(it.days, dow) }.flatMap { r -> r.apps.map { it to r.minutes } }
            .groupBy({ it.first }, { it.second }).mapValues { e -> e.value.minOf { it } }
    }
    fun scheduledNow(pkg: String): Schedule? {
        val now = java.time.LocalDateTime.now()
        return schedules().firstOrNull { ("*" in it.apps || pkg in it.apps) && inWindow(it, now.dayOfWeek.value, now.hour * 60 + now.minute) }
    }

    fun session(): Session? {
        val o = p.getString("session", null)?.let { JSONObject(it) } ?: return null
        val s = Session(strings(o, "apps"), o.getInt("focus"), o.getInt("rest"), o.getInt("rounds"), o.getLong("start"), o.getLong("pausedAt"), o.getLong("pausedTotal"))
        if (phase(s, System.currentTimeMillis()).done) { finish(s); return null }
        return s
    }
    fun saveSession(s: Session) = p.edit().putString("session", JSONObject().put("apps", JSONArray(s.apps.toList())).put("focus", s.focus)
        .put("rest", s.rest).put("rounds", s.rounds).put("start", s.start).put("pausedAt", s.pausedAt).put("pausedTotal", s.pausedTotal).toString()).apply()
    fun finish(s: Session) {
        val ph = phase(s, System.currentTimeMillis())
        val day = java.time.Instant.ofEpochMilli(s.start).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        write("sessions", (array("sessions") + JSONObject().put("date", day).put("ms", ph.focused).put("full", ph.done)).takeLast(300))
        p.edit().remove("session").putBoolean("cheer", ph.done || p.getBoolean("cheer", false)).apply()
    }
    /** (date, focused milliseconds) for every session that ended. */
    fun sessions() = array("sessions").map { it.getString("date") to it.getLong("ms") }
    fun presets() = array("presets").map { Triple(it.getInt("focus"), it.getInt("rest"), it.getInt("rounds")) }
    fun savePresets(list: List<Triple<Int, Int, Int>>) = write("presets", list.map { JSONObject().put("focus", it.first).put("rest", it.second).put("rounds", it.third) })

    fun history(): Map<String, Long> {
        val o = JSONObject(p.getString("history", "{}")!!)
        return o.keys().asSequence().associateWith { o.getLong(it) }
    }
    fun record(day: LocalDate, ms: Long) {
        val o = JSONObject(p.getString("history", "{}")!!)
        if (ms <= o.optLong(day.toString())) return
        o.put(day.toString(), ms)
        p.edit().putString("history", o.toString()).apply()
    }

    var mode: Int get() = int("mode", 2); set(v) = put("mode", v)
    /** Today's priority. It expires at midnight. */
    var oneThing: String
        get() = if (p.getString("oneDay", "") == LocalDate.now().toString()) p.getString("one", "") ?: "" else ""
        set(v) = p.edit().putString("one", v).putString("oneDay", LocalDate.now().toString()).apply()
    /** While this is in the future, rules cannot be changed. It can be extended, never shortened. */
    var rulesLockedUntil: Long
        get() = p.getLong("rulesLock", 0L)
        set(v) { p.edit().putLong("rulesLock", maxOf(v, rulesLockedUntil)).apply() }
    fun rulesLocked() = System.currentTimeMillis() < rulesLockedUntil
    var lastRound: String get() = p.getString("lastRound", "") ?: ""; set(v) = p.edit().putString("lastRound", v).apply()
    /** True once after a session runs to its end. */
    fun takeCheer(): Boolean = p.getBoolean("cheer", false).also { if (it) p.edit().remove("cheer").apply() }
    fun nextHype(): Int = int("hype", 0).also { put("hype", it + 1) }

    private fun questStats(): Map<String, Pair<Int, Int>> {
        val o = JSONObject(p.getString("questStats", "{}")!!)
        return o.keys().asSequence().associateWith { val a = o.getJSONArray(it); a.getInt(0) to a.getInt(1) }
    }
    private fun count(cat: String, done: Int, skipped: Int) {
        val o = JSONObject(p.getString("questStats", "{}")!!)
        val (d, s) = questStats()[cat] ?: (0 to 0)
        o.put(cat, JSONArray().put((d + done).coerceAtLeast(0)).put(s + skipped))
        p.edit().putString("questStats", o.toString()).apply()
    }
    private fun saveQuests(list: List<Quest>) {
        write("quests", list.map { JSONObject().put("text", it.text).put("cat", it.cat).put("level", it.level).put("why", it.why).put("done", it.done) })
        p.edit().putString("questDay", LocalDate.now().toString()).apply()
    }
    private fun storedQuests() = array("quests").map { Quest(it.getString("text"), it.getString("cat"), it.getInt("level"), it.getString("why"), it.getBoolean("done")) }
    /** Today's tasks. Unfinished ones from the last day count as skipped, which teaches the coach. */
    fun quests(): List<Quest> {
        val stored = storedQuests()
        if (p.getString("questDay", "") == LocalDate.now().toString()) return stored
        stored.filter { !it.done }.forEach { count(it.cat, 0, 1) }
        val fresh = Coach.daily(habits().map { it.name }, questStats(), LocalDate.now().toEpochDay(), stored.map { it.text }.toSet())
        saveQuests(fresh)
        return fresh
    }
    fun toggleQuest(i: Int) {
        val list = quests().toMutableList()
        val q = list.getOrNull(i) ?: return
        list[i] = q.copy(done = !q.done)
        count(q.cat, if (q.done) -1 else 1, 0)
        saveQuests(list)
    }
    fun swapQuest(i: Int) {
        val list = quests().toMutableList()
        val q = list.getOrNull(i) ?: return
        count(q.cat, 0, 1)
        val others = Coach.CATS.filter { c -> list.none { it.cat == c } }
        list[i] = Coach.make(others.random(), questStats(), "Swapped in for you", System.currentTimeMillis(), list.map { it.text }.toSet())
        saveQuests(list)
    }

    var useAI: Boolean get() = p.getBoolean("useAI", true); set(v) = p.edit().putBoolean("useAI", v).apply()
    var keeperName: String get() = p.getString("keeper", "Porter") ?: "Porter"; set(v) = p.edit().putString("keeper", v).apply()
    var persona: Int get() = int("persona", 3); set(v) = put("persona", v)
    var strictLevel: Int get() = int("level", 3); set(v) = put("level", v)
    var swearing: Boolean get() = p.getBoolean("swear", false); set(v) = p.edit().putBoolean("swear", v).apply()

    fun grantUntil(pkg: String) = p.getLong("grant_$pkg", 0L)
    fun grant(pkg: String, minutes: Int) { p.edit().putLong("grant_$pkg", System.currentTimeMillis() + minutes * 60_000L).apply() }

    private fun date(key: String): LocalDate {
        val s = p.getString(key, null) ?: LocalDate.now().toString().also { p.edit().putString(key, it).apply() }
        return LocalDate.parse(s)
    }
    fun startDate() = date("start")
    fun setStart(d: LocalDate) { p.edit().putString("start", d.toString()).putString("first", minOf(d, date("first")).toString()).apply() }
    fun days() = ChronoUnit.DAYS.between(startDate(), LocalDate.now()).coerceAtLeast(0)
    fun relapses(): List<Relapse> {
        val a = JSONArray(p.getString("relapses", "[]")!!)
        return (0 until a.length()).map { a.getJSONObject(it) }.map { Relapse(it.getString("date"), it.getLong("streak"), it.getString("note")) }
    }
    fun relapse(note: String) {
        date("first")
        val a = JSONArray(p.getString("relapses", "[]")!!)
        a.put(JSONObject().put("date", LocalDate.now().toString()).put("streak", days()).put("note", note))
        p.edit().putString("relapses", a.toString()).putString("start", LocalDate.now().toString()).apply()
    }
    fun best() = maxOf(days(), relapses().maxOfOrNull { it.streak } ?: 0)
    fun cleanPercent(): Int {
        val total = ChronoUnit.DAYS.between(date("first"), LocalDate.now()) + 1
        val bad = relapses().map { it.date }.distinct().size
        return (100 * (total - bad).coerceAtLeast(0) / total.coerceAtLeast(1)).toInt()
    }
}

fun dayStart(daysAgo: Long) = LocalDate.now().minusDays(daysAgo).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** Milliseconds each app has been on screen since midnight. */
fun usageToday(c: Context) = usageBetween(c, dayStart(0), System.currentTimeMillis())

fun unlocksToday(c: Context): Int {
    val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(dayStart(0), System.currentTimeMillis())
    val e = UsageEvents.Event()
    var n = 0
    while (events.hasNextEvent()) {
        events.getNextEvent(e)
        if (e.eventType == UsageEvents.Event.KEYGUARD_HIDDEN) n++
    }
    return n
}

fun usageBetween(c: Context, from: Long, now: Long): Map<String, Long> {
    val manager = c.getSystemService(UsageStatsManager::class.java)
    val events = manager.queryEvents(from, now)
    val e = UsageEvents.Event()
    val open = HashMap<String, MutableSet<String>>()
    val since = HashMap<String, Long>()
    val total = HashMap<String, Long>()
    while (events.hasNextEvent()) {
        events.getNextEvent(e)
        val pkg = e.packageName
        val cls = e.className ?: ""
        when (e.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED -> {
                val set = open.getOrPut(pkg) { mutableSetOf() }
                if (set.isEmpty()) since[pkg] = e.timeStamp
                set.add(cls)
            }
            UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> {
                val set = open[pkg] ?: continue
                if (set.remove(cls) && set.isEmpty()) total[pkg] = (total[pkg] ?: 0) + e.timeStamp - since[pkg]!!
            }
        }
    }
    open.filter { it.value.isNotEmpty() }.keys.forEach { total[it] = (total[it] ?: 0) + now - since[it]!! }
    return total
}
