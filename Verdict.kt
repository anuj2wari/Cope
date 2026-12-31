package com.focusgate

/** Reads the model's answer. No Android code, so it can be tested alone. */
data class AiVerdict(val allow: Boolean, val minutes: Int, val text: String)

fun parseVerdict(raw: String): AiVerdict? {
    val clean = raw.replace("*", "").trim()
    val m = Regex("^\\W*(ALLOW|DENY)\\b[ \\t:,-]*(\\d{1,3})?[ \\t]*(?:minutes?|mins?)?[ \\t.:,-]*", RegexOption.IGNORE_CASE).find(clean) ?: return null
    val allow = m.groupValues[1].equals("ALLOW", true)
    val reply = clean.substring(m.range.last + 1).trim().take(320)
    return AiVerdict(allow, if (allow) (m.groupValues[2].toIntOrNull() ?: 5).coerceAtLeast(1) else 0,
        reply.ifEmpty { if (allow) "Go on, then." else "Not this time." })
}
