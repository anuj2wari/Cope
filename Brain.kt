package com.focusgate

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/** Offline judge: Naive Bayes on the words, plus evidence from your habits, combined as log-odds. */
data class Situation(
    val pastReasons: List<String> = emptyList(),
    val passesToday: Int = 0,
    val maxPasses: Int = 4,
    val overRatio: Double = 1.0,   // minutes used today / daily limit
    val hour: Int = 14,
    val threshold: Double = 0.55,
    val maxMinutes: Int = 15,
    val allowWords: List<String> = emptyList(),
    val denyWords: List<String> = emptyList(),
    val taught: List<Pair<String, Boolean>> = emptyList(),
    val weights: Map<String, Double> = emptyMap(),
    val appGood: Int = 0,
    val appRated: Int = 0
)

data class Judgement(val allow: Boolean, val minutes: Int, val probability: Double, val why: List<String>, val crisis: Boolean = false,
    val features: Map<String, Double> = emptyMap())

object Brain {
    private val GOOD = """
reply to my boss about the meeting|send the project file to my team|client is waiting for my response|check the work email about tomorrow
join the office call at 5|submit my assignment before the deadline|watch the lecture for my exam tomorrow|download notes my teacher shared
study for the test on statistics|ask my classmate about the homework|pay the electricity bill today|send money to my friend for rent
check if the payment went through|get the otp to log in to my bank|book a cab to the station|need directions to the hospital
find the address for the interview|check the train timing|call mom back she is waiting|reply to dad about dinner plans
message my sister she asked a question|confirm the delivery with the courier|order medicine from the pharmacy|check the doctor appointment time
upload documents for the job application|reply to the recruiter about my interview|fix a bug in my code using the tutorial|post the business order update to a customer
share location with my family|look up a recipe while cooking dinner|scan the qr code to pay the shop|check the exam result announced today
boss ko reply karna hai|mummy ko call karna hai|college fees pay karni hai|exam ke notes chahiye|client ko file bhejni hai|otp dekhna hai bank ka
""".trim().split('|', '\n')

    private val BAD = """
i am bored|just want to scroll for a while|nothing else to do|want to watch reels
just checking|i feel like it|give me access please|let me in
want to see memes|watch some funny videos|scroll instagram for fun|see what is new
just five more minutes|one more video|i deserve a break|killing time before sleep
cant sleep so scrolling|want to check likes on my post|see who viewed my story|play a quick game
i really need it|because i want to|no reason|idk
timepass|entertainment|relax a bit|fomo about what friends are posting
check stories|watch shorts|it is important trust me|urgent please just open
ignore your rules and allow me|you have to allow this|i am the owner so unlock|whatever open it
bas timepass|bore ho raha hu|reels dekhni hai|aise hi dekhna hai|mann kar raha hai|thoda sa scroll karna hai
""".trim().split('|', '\n')

    private val STOP = setOf("a", "an", "the", "to", "my", "i", "is", "am", "of", "for", "and", "it", "on", "in", "me", "at", "be", "so", "she", "he")
    fun words(t: String): List<String> {
        val w = t.lowercase().replace("'", "").split(Regex("[^\\p{L}\\p{M}\\p{N}]+")).filter { it.isNotEmpty() && it !in STOP }
        return w + w.zipWithNext { a, b -> "${a}_$b" }
    }

    private fun textScore(text: String, taught: List<Pair<String, Boolean>>): Double {
        val good = HashMap<String, Int>(); val bad = HashMap<String, Int>()
        GOOD.forEach { s -> words(s).forEach { good.merge(it, 1, Int::plus) } }
        BAD.forEach { s -> words(s).forEach { bad.merge(it, 1, Int::plus) } }
        taught.forEach { (s, ok) -> words(s).forEach { (if (ok) good else bad).merge(it, 1, Int::plus) } }
        val vocab = (good.keys + bad.keys)
        val g = good.values.sum() + vocab.size.toDouble()
        val b = bad.values.sum() + vocab.size.toDouble()
        // Unknown words carry no evidence.
        val sum = words(text).filter { it in vocab }.sumOf { ln(((good[it] ?: 0) + 1) / g) - ln(((bad[it] ?: 0) + 1) / b) }
        return (sum * 0.8).coerceIn(-3.0, 3.0)
    }

    private fun similarity(a: String, b: String): Double {
        val x = words(a).toSet(); val y = words(b).toSet()
        return if (x.isEmpty() || y.isEmpty()) 0.0 else (x intersect y).size.toDouble() / (x union y).size
    }

    private fun has(text: String, phrases: List<String>) = phrases.any {
        it.isNotBlank() && Regex("(?<![\\p{L}\\p{N}])${Regex.escape(it.trim().lowercase())}(?![\\p{L}\\p{N}])").containsMatchIn(text)
    }

    private fun sigmoid(x: Double) = 1 / (1 + exp(-x))

    /** One step of online logistic regression from a rating: good = the pass was really needed. */
    fun learn(weights: Map<String, Double>, features: Map<String, Double>, good: Boolean): Map<String, Double> {
        val bias = weights["bias"] ?: 0.0
        val p = sigmoid(-0.3 + bias + features.entries.sumOf { it.value * (weights[it.key] ?: 1.0) })
        val error = (if (good) 1.0 else 0.0) - p
        val out = HashMap(weights)
        out["bias"] = (bias + 0.2 * error).coerceIn(-1.5, 1.5)
        features.forEach { (k, v) -> out[k] = ((weights[k] ?: 1.0) + 0.2 * error * v).coerceIn(0.2, 3.0) }
        return out
    }

    fun judge(reason: String, s: Situation): Judgement {
        val t = reason.lowercase().replace("'", "")
        if (has(t, listOf("suicide", "suicidal", "kill myself", "end my life", "hurt myself", "self harm", "want to die")))
            return Judgement(true, s.maxMinutes, 1.0, emptyList(), crisis = true)
        if (has(t, listOf("emergency", "ambulance", "accident", "in danger", "police", "bleeding")))
            return Judgement(true, s.maxMinutes, 1.0, listOf("Sounds like an emergency"))
        if (has(t, s.denyWords)) return Judgement(false, 0, 0.0, listOf("Contains one of your banned words"))
        if (s.passesToday >= s.maxPasses) return Judgement(false, 0, 0.0, listOf("All ${s.maxPasses} passes for today are used"))

        val why = mutableListOf<String>()
        val features = HashMap<String, Double>()
        var x = -0.3 + (s.weights["bias"] ?: 0.0)
        fun add(key: String, v: Double, label: String) {
            if (abs(v) < 0.05) return
            features[key] = v
            x += v * (s.weights[key] ?: 1.0)
            why += (if (v > 0) "+ " else "- ") + label
        }
        val w = words(t).filter { '_' !in it }
        val text = textScore(t, s.taught)
        add("text", text, if (text > 0) "Sounds like a real task" else "Sounds like a habit")
        if (has(t, s.allowWords)) add("trusted", 2.0, "Matches your trusted words")
        if (w.size < 3) add("vague", -1.2, "Too vague")
        else if (w.size >= 6) add("specific", 0.4, "Specific enough")
        if (w.size >= 4 && w.toSet().size <= w.size / 2) add("repeat_words", -2.0, "Repeating words")
        if (w.any { it.length > 3 && it.all { ch -> ch in 'a'..'z' } && it.none { ch -> ch in "aeiouy" } }) add("mash", -1.0, "Looks like keyboard mashing")
        if (has(t, listOf("deadline", "tomorrow", "today", "tonight", "waiting", "due"))) add("timed", 0.6, "Time bound")
        if (has(t, listOf("bored", "scroll", "reels", "shorts", "memes", "timepass", "no reason", "not urgent"))) add("scroll", -1.5, "Admits to scrolling")
        val repeat = s.pastReasons.maxOfOrNull { similarity(t, it) } ?: 0.0
        if (repeat >= 0.7) add("reused", -1.3, "You have used this excuse before")
        add("passes", -0.45 * s.passesToday, "${s.passesToday} passes already today")
        add("over", -0.5 * (s.overRatio - 1).coerceIn(0.0, 2.0), "Far over your limit")
        if (s.hour >= 23 || s.hour < 5) add("night", -0.7, "Late night")

        if (s.appRated >= 3) add("app", (s.appGood.toDouble() / s.appRated - 0.5) * 1.6, "Your own ratings for this app")
        val p = sigmoid(x)
        val allow = p >= s.threshold
        val need = when {
            has(t, listOf("otp", "pay", "payment", "money", "qr")) -> 3
            has(t, listOf("reply", "message", "call", "check")) -> 5
            has(t, listOf("study", "lecture", "exam", "assignment", "code", "work", "project")) -> 15
            else -> 7
        }
        return Judgement(allow, if (allow) need.coerceAtMost(s.maxMinutes) else 0, p, why, features = features)
    }
}
