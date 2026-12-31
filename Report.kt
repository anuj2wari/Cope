package com.focusgate

/** The exported report. No Android code, so it can be run and checked on its own. */
data class DayUse(val date: String, val ms: Long, val weekend: Boolean)
data class HabitLine(val name: String, val done: Int, val possible: Int)
data class CheckIn(val date: String, val app: String, val reason: String, val allow: Boolean, val override: Boolean)
data class ReportData(
    val made: String, val budgetHours: Int, val days: List<DayUse>, val apps: List<Pair<String, Long>>,
    val hours: LongArray, val habits: List<HabitLine>, val focus: List<Pair<String, Long>>,
    val checkIns: List<CheckIn>, val includeReasons: Boolean,
    /** Null when the user leaves the streak out. */
    val streak: Pair<Long, Long>?)

data class Advice(val title: String, val fact: String, val action: String)

private fun span(ms: Long): String { val m = ms / 60_000; return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m" }
private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
private fun clock(h: Int) = "${if (h % 12 == 0) 12 else h % 12} ${if (h < 12) "AM" else "PM"}"

fun average(days: List<DayUse>) = days.filter { it.ms > 0 }.let { k -> if (k.isEmpty()) 0L else k.sumOf { it.ms } / k.size }

fun advice(d: ReportData): List<Advice> {
    val out = mutableListOf<Advice>()
    val known = d.days.filter { it.ms > 0 }
    if (known.size < 3) return listOf(Advice("Not enough data yet", "Only ${known.size} day(s) recorded.", "Keep the app running for a few days, then export again."))
    val budget = d.budgetHours * 3_600_000L
    val avg = average(d.days)
    val over = known.count { it.ms > budget }
    if (avg > budget) out += Advice("Screen time is over budget", "${span(avg)} a day against ${d.budgetHours}h. $over of ${known.size} days went over.",
        "Aim for ${span(avg - minOf(avg - budget, 30 * 60_000L))} a day next week, one small step at a time.")
    val recent = known.takeLast(7)
    val earlier = known.dropLast(7).takeLast(7)
    if (earlier.size >= 3) {
        val diff = recent.sumOf { it.ms } / recent.size - earlier.sumOf { it.ms } / earlier.size
        if (diff > 15 * 60_000) out += Advice("Usage is climbing", "${span(diff)} more per day than the week before.", "Lower one limit today, before it becomes the new normal.")
    }
    val total = d.hours.sum()
    if (total > 0) {
        val night = listOf(22, 23, 0, 1, 2, 3, 4).sumOf { d.hours[it] }
        if (night * 100 / total >= 15) out += Advice("Late nights", "${night * 100 / total}% of this week's screen time was between 10 PM and 5 AM.",
            "Add a wind-down schedule from 10 PM and charge the phone away from the bed.")
        val peak = d.hours.indices.maxByOrNull { d.hours[it] }!!
        out += Advice("Your weakest hour", "The phone pulls hardest around ${clock(peak)}.", "Start a 25 minute focus session just before then.")
    }
    val appTotal = d.apps.sumOf { it.second }
    d.apps.firstOrNull()?.let { (name, ms) ->
        if (appTotal > 0 && ms * 100 / appTotal >= 35) out += Advice("One app dominates", "$name took ${ms * 100 / appTotal}% of the time in your top apps.", "Give $name its own daily limit.")
    }
    val we = known.filter { it.weekend }
    val wd = known.filter { !it.weekend }
    if (we.isNotEmpty() && wd.isNotEmpty()) {
        val diff = we.sumOf { it.ms } / we.size - wd.sumOf { it.ms } / wd.size
        if (diff > 45 * 60_000) out += Advice("Weekends slip", "${span(diff)} more per day on weekends.", "Plan one thing outside the phone for Saturday morning.")
    }
    d.habits.filter { it.possible >= 3 && it.done * 2 < it.possible }.take(2).forEach {
        out += Advice("Habit slipping: ${it.name}", "Done ${it.done} of ${it.possible} days.", "Shrink it to two minutes and tie it to something you already do.")
    }
    val focused = d.focus.filter { f -> recent.any { it.date == f.first } }.sumOf { it.second }
    if (focused < 100 * 60_000L) out += Advice("Little focused time", "${span(focused)} of focus sessions in the last 7 recorded days.", "Do one 25 minute session a day, at the same time.")
    val pushed = d.checkIns.count { it.override }
    if (pushed >= 3) out += Advice("Overriding the gate", "You insisted past a refusal $pushed times.", "Set override length to 0 in Settings for a week.")
    if (out.none { it.title != "Your weakest hour" }) out += Advice("You're doing well", "Nothing major stands out in this data.", "Keep the same limits and check again next week.")
    return out
}

private fun bars(labels: List<String>, values: List<Long>, line: Long?, every: Int): String {
    val max = maxOf(values.maxOrNull() ?: 0L, line ?: 0L, 1L)
    val w = 640.0 / values.size.coerceAtLeast(1)
    val s = StringBuilder("<svg viewBox='0 0 640 200' role='img'>")
    values.forEachIndexed { i, v ->
        val h = 160.0 * v / max
        val color = if (line != null && v > line) "#e8a33d" else "#6f9e6a"
        s.append("<rect x='${i * w + w * .15}' y='${170 - h}' width='${w * .7}' height='$h' rx='3' fill='$color'><title>${esc(labels[i])}: ${span(v)}</title></rect>")
        if (i % every == 0) s.append("<text x='${i * w + w / 2}' y='188' text-anchor='middle'>${esc(labels[i])}</text>")
    }
    line?.let { val y = 170 - 160.0 * it / max; s.append("<line x1='0' x2='640' y1='$y' y2='$y' stroke='#888' stroke-dasharray='6 5'/>") }
    return s.append("<text x='0' y='9'>${span(max)}</text></svg>").toString()
}

private fun rows(items: List<Triple<String, String, Double>>) = items.joinToString("") { (name, value, share) ->
    "<div class='row'><span>${esc(name)}</span><span>${esc(value)}</span><div class='track'><div style='width:${(share.coerceIn(0.0, 1.0) * 100).toInt()}%'></div></div></div>"
}

private fun card(title: String, body: String) = "<section><h2>$title</h2>$body</section>"

fun reportHtml(d: ReportData): String {
    val budget = d.budgetHours * 3_600_000L
    val known = d.days.filter { it.ms > 0 }
    val refused = d.checkIns.count { !it.allow }
    val h = StringBuilder("""<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>COPE report</title><style>
:root{color-scheme:light dark}body{font:15px/1.5 system-ui,sans-serif;max-width:680px;margin:0 auto;padding:16px}
section{border:1px solid #8884;border-radius:14px;padding:14px;margin:14px 0;break-inside:avoid}h2{font-size:17px;margin:0 0 10px}
svg{width:100%;height:auto}svg text{font-size:18px;fill:currentColor;opacity:.7}.row{display:grid;grid-template-columns:1fr auto;gap:2px 8px;margin:8px 0;overflow-wrap:anywhere}
.track{grid-column:1/-1;height:8px;background:#8883;border-radius:4px}.track div{height:8px;background:#6f9e6a;border-radius:4px}
.stats{display:flex;gap:8px;flex-wrap:wrap}.stats div{flex:1;min-width:120px;border:1px solid #8884;border-radius:12px;padding:10px}.stats b{display:block;font-size:22px}small{opacity:.7}</style></head><body>
<h1>COPE report</h1><small>Made on ${esc(d.made)}. Created on the phone; nothing was uploaded.</small>""")
    h.append("<section class='stats'><div><b>${span(average(d.days))}</b>daily average</div><div><b>${known.count { it.ms <= budget }} of ${known.size}</b>days within budget</div>")
    h.append("<div><b>${span(d.focus.sumOf { it.second })}</b>focused, all time</div><div><b>$refused</b>requests refused</div></section>")
    h.append(card("What to improve", advice(d).joinToString("") { "<p><b>${esc(it.title)}</b><br>${esc(it.fact)}<br>→ ${esc(it.action)}</p>" }))
    h.append(card("Daily screen time, last ${d.days.size} days", bars(d.days.map { it.date.takeLast(2) }, d.days.map { it.ms }, budget, if (d.days.size > 14) 3 else 1) +
        "<small>Dashed line: your ${d.budgetHours}h budget. Amber bars went over. Empty days have no record.</small>"))
    if (d.apps.isNotEmpty()) { val top = d.apps.first().second.coerceAtLeast(1)
        h.append(card("Top apps, last 7 days", rows(d.apps.map { Triple(it.first, span(it.second), it.second.toDouble() / top) }))) }
    if (d.hours.sum() > 0) h.append(card("Hour of day, last 7 days", bars((0..23).map { "$it" }, d.hours.toList(), null, 3)))
    if (d.habits.isNotEmpty()) h.append(card("Habits", rows(d.habits.map { Triple(it.name, "${it.done} of ${it.possible} days", it.done.toDouble() / it.possible.coerceAtLeast(1)) })))
    d.streak?.let { (now, best) -> h.append(card("Streak", "<p>$now days now. Best: $best days.</p>")) }
    if (d.includeReasons && d.checkIns.isNotEmpty()) h.append(card("Recent check-ins", d.checkIns.take(30).joinToString("") {
        "<p>${esc(it.date)} · ${esc(it.app)} · ${if (it.override) "overrode" else if (it.allow) "allowed" else "refused"}<br><small>${esc(it.reason)}</small></p>" }))
    return h.append("</body></html>").toString()
}

private fun cell(s: String): String {
    // A leading = + - @ would run as a formula in a spreadsheet.
    val safe = if (s.isNotEmpty() && s[0] in "=+-@") "'$s" else s
    return "\"" + safe.replace("\"", "\"\"") + "\""
}

/** One tidy table: type, date, name, value. Easy to load into pandas. */
fun reportCsv(d: ReportData): String {
    val s = StringBuilder("type,date,name,value\n")
    fun add(type: String, date: String, name: String, value: String) { s.append("$type,$date,${cell(name)},${cell(value)}\n") }
    d.days.filter { it.ms > 0 }.forEach { add("screen_minutes", it.date, "all", "${it.ms / 60_000}") }
    d.apps.forEach { add("app_minutes_7d", "", it.first, "${it.second / 60_000}") }
    d.hours.forEachIndexed { h, ms -> add("hour_minutes_7d", "", "$h", "${ms / 60_000}") }
    d.habits.forEach { add("habit_days_done", "", it.name, "${it.done}") }
    d.focus.forEach { add("focus_minutes", it.first, "session", "${it.second / 60_000}") }
    d.checkIns.forEach { add("check_in", it.date, it.app, if (it.override) "override" else if (it.allow) "allow" else "deny") }
    if (d.includeReasons) d.checkIns.forEach { add("reason", it.date, it.app, it.reason) }
    return s.toString()
}
