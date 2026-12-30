package com.example.data

import android.content.Context

enum class SupplyReminderFrequency(val key: String, val label: String, val intervalDays: Int) {
    DAILY("daily", "Daily (closing time)", 1),
    WEEKLY("weekly", "Weekly", 7),
    MONTHLY("monthly", "Monthly", 30);

    companion object {
        fun fromKey(key: String?): SupplyReminderFrequency = entries.firstOrNull { it.key == key } ?: DAILY
    }
}

/**
 * Stores configurable Supply Stock-Check reminder settings (ON/OFF, frequency, closing hour)
 * and tracks the last time stock was reviewed so reminders fire only when due.
 */
object SupplyReminderStore {
    private const val PREFS = "print_easy_supply_reminders"
    private const val KEY_ENABLED = "reminder_enabled"
    private const val KEY_FREQ = "reminder_freq"
    private const val KEY_CLOSE_HOUR = "closing_hour_24"
    private const val KEY_LAST_CHECK = "last_check_millis"
    private const val KEY_DISMISSED_DAY = "dismissed_day_key"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun frequency(context: Context): SupplyReminderFrequency =
        SupplyReminderFrequency.fromKey(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_FREQ, "daily"))

    fun setFrequency(context: Context, freq: SupplyReminderFrequency) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_FREQ, freq.key).apply()
    }

    fun closingHour(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_CLOSE_HOUR, 17).coerceIn(0, 23)

    fun setClosingHour(context: Context, hour: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_CLOSE_HOUR, hour.coerceIn(0, 23)).apply()
    }

    fun markCheckedNow(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .apply()
    }

    fun dismissForToday(context: Context) {
        val dayKey = System.currentTimeMillis() / 86_400_000L
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_DISMISSED_DAY, dayKey)
            .apply()
    }

    fun isDueNow(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_ENABLED, true)) return false
        val dayKey = nowMillis / 86_400_000L
        if (prefs.getLong(KEY_DISMISSED_DAY, -1L) == dayKey) return false
        val freq = SupplyReminderFrequency.fromKey(prefs.getString(KEY_FREQ, "daily"))
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (last == 0L) return true
        val elapsedMs = nowMillis - last
        val thresholdMs = freq.intervalDays * 86_400_000L
        return elapsedMs >= thresholdMs
    }
}

data class SupplyValidationResult(
    val isLikelyReal: Boolean,
    val detectedCategory: String,
    val message: String,
)

/**
 * Checks whether a supply name looks like a real print/office consumable rather than fake text or gibberish.
 */
object SupplyValidator {
    private val KNOWN_KEYWORDS = mapOf(
        "paper" to listOf("paper", "a4", "a3", "a5", "ream", "sheet", "bond", "card", "cardstock", "glossy", "matte", "photo paper", "sticker", "label", "vinyl", "envelope", "newsprint", "parchment", "letterhead", "gsm", "manila", "board"),
        "toner" to listOf("toner", "ink", "cartridge", "drum", "cyan", "magenta", "yellow", "black ink", "refill", "powder", "ribbon", "developer", "fuser", "maintenance box"),
        "binding" to listOf("spiral", "comb", "coil", "binding", "wire", "cover", "pvc", "clear cover", "leatherette", "spine", "ring", "hardcover", "glue", "thermal bind"),
        "lamination" to listOf("laminat", "pouch", "film", "sleeve", "matte film", "gloss film", "thermal pouch"),
        "finishing" to listOf("staple", "stapler", "punch", "clip", "pin", "folder", "sleeve", "file", "tape", "cutter", "blade", "scissors", "trimmer", "rubber band", "packing", "box", "bag", "marker", "pen"),
        "wide_format" to listOf("banner", "flex", "canvas", "roll", "plotter", "tarpaulin", "mesh", "transfer", "sublimation", "heat press"),
    )

    fun validate(rawName: String): SupplyValidationResult {
        val clean = rawName.trim()
        val lower = clean.lowercase()
        if (clean.length < 3 || lower.none { it.isLetter() }) {
            return SupplyValidationResult(false, "other", "Please enter a real print shop supply name (at least 3 letters).")
        }
        // Reject repeated-char gibberish like "aaaa" or "xxxx123"
        val distinctLetters = lower.filter { it.isLetter() }.toSet().size
        if (distinctLetters <= 1 || (clean.length >= 5 && distinctLetters <= 2)) {
            return SupplyValidationResult(false, "other", "\"$clean\" looks like placeholder text. Enter a real supply like A4 Paper 80gsm or Black Toner.")
        }
        // Reject obvious non-print items
        val nonShop = listOf("banana", "pizza", "burger", "car", "iphone", "shoes", "shirt", "chicken", "bread", "tv", "sofa", "beer", "cake")
        if (nonShop.any { lower == it || lower.startsWith("$it ") || lower.endsWith(" $it") }) {
            return SupplyValidationResult(false, "other", "\"$clean\" doesn't look like a print shop supply. Double-check the item name.")
        }
        // Match real print supply categories
        KNOWN_KEYWORDS.forEach { (category, words) ->
            if (words.any { lower.contains(it) }) {
                return SupplyValidationResult(true, category, "Recognized as a $category supply.")
            }
        }
        // Reject obvious consonant-mash gibberish (no vowels at all in longer words)
        val hasVowel = lower.any { it in "aeiou" }
        if (!hasVowel && clean.length >= 5) {
            return SupplyValidationResult(false, "other", "\"$clean\" doesn't look like a real supply name. Check spelling (e.g. Toner, A4 Paper, Spirals).")
        }
        return SupplyValidationResult(
            isLikelyReal = false,
            detectedCategory = "other",
            message = "\"$clean\" isn't in our common print-supply list. Tap Add Anyway if it's a specialty consumable for your shop.",
        )
    }
}
