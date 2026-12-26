package com.blushstudio.draw.data

import android.content.Context
import java.time.LocalDate

/** Small settings that belong to her, not to a drawing. */
class AppPrefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("blush_prefs", Context.MODE_PRIVATE)

    var name: String
        get() = p.getString("name", "") ?: ""
        set(v) { p.edit().putString("name", v.trim().take(24)).apply() }

    var onboarded: Boolean
        get() = p.getBoolean("onboarded", false)
        set(v) { p.edit().putBoolean("onboarded", v).apply() }

    var reminderOn: Boolean
        get() = p.getBoolean("reminder", false)
        set(v) { p.edit().putBoolean("reminder", v).apply() }

    /** "en" or "tr". Until she picks one, it follows the phone: Turkish phones start in Turkish. */
    var lang: String
        get() = p.getString("lang", null) ?: if (java.util.Locale.getDefault().language == "tr") "tr" else "en"
        set(v) { p.edit().putString("lang", v).apply() }

    var leftHanded: Boolean
        get() = p.getBoolean("left", false)
        set(v) { p.edit().putBoolean("left", v).apply() }

    var reduceMotion: Boolean
        get() = p.getBoolean("reduce_motion", false)
        set(v) { p.edit().putBoolean("reduce_motion", v).apply() }

    /** "portrait", "landscape" or "auto"; null until she picks one (tablets then start upright). */
    var rotation: String?
        get() = p.getString("rotation", null)
        set(v) { p.edit().putString("rotation", v).apply() }

    /** 0 light, 1 dark, 2 follow the system. */
    var themeMode: Int
        get() = p.getInt("theme", 2)
        set(v) { p.edit().putInt("theme", v).apply() }

    var haptics: Boolean
        get() = p.getBoolean("haptics", true)
        set(v) { p.edit().putBoolean("haptics", v).apply() }

    /** Year of the very first launch, for "Drawing since". */
    val sinceYear: Int
        get() {
            if (!p.contains("since")) p.edit().putInt("since", LocalDate.now().year).apply()
            return p.getInt("since", LocalDate.now().year)
        }
}

/** Which days she drew on, and the streaks that come from it. A day counts once a stroke has been made. */
class Streak(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("blush_streak", Context.MODE_PRIVATE)

    fun days(): Set<Long> = (p.getStringSet("days", emptySet()) ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet()

    fun markToday() {
        val t = today()
        if (t in days()) return
        p.edit().putStringSet("days", (days() + t).map { it.toString() }.toSet()).apply()
    }

    fun drewToday() = today() in days()

    companion object {
        fun today(): Long = LocalDate.now().toEpochDay()

        /** Days in a row ending today, or ending yesterday while today is still waiting for its doodle. */
        fun current(days: Set<Long>, today: Long = today()): Int {
            var d = if (today in days) today else today - 1
            var n = 0
            while (d in days) { n++; d-- }
            return n
        }

        fun best(days: Set<Long>): Int {
            var best = 0
            var run = 0
            var prev = Long.MIN_VALUE
            for (d in days.sorted()) {
                run = if (d == prev + 1) run + 1 else 1
                best = maxOf(best, run)
                prev = d
            }
            return best
        }
    }
}

object Prompts {
    private val list = listOf(
        "A cozy cup of tea", "Your favorite flower", "A sleepy cat", "A tiny house in the woods", "Clouds shaped like animals",
        "A bow for your hair", "Something that makes you smile", "A rainy window", "Your dream bedroom", "A strawberry with a face",
        "A butterfly garden", "Moon and stars", "A bunch of balloons", "Your favorite snack", "A little mermaid",
        "A mirror portrait", "Two birds on a branch", "A bakery window", "A sunset by the sea", "A wild hairstyle",
        "A magical forest", "Your favorite outfit", "A fairy door", "A heart made of flowers", "A cup of hot chocolate",
        "A sleepy bear", "Hands holding something", "A cute ghost", "A summer picnic", "A cake with candles",
        "A lighthouse", "A dreamy sky", "A girl with big earrings", "A rabbit in a meadow", "Something purple",
        "A secret garden", "A pair of fancy shoes", "A star-shaped cookie", "A sleepy fox", "A symmetrical butterfly",
    )

    fun forDay(day: Long): String = list[Math.floorMod(day, list.size.toLong()).toInt()]
}

class Badge(val name: String, val hint: String, val unlocked: Boolean)

object Badges {
    fun all(days: Set<Long>, drawings: Int): List<Badge> {
        val best = Streak.best(days)
        return listOf(
            Badge("First doodle", "Draw on any day", days.isNotEmpty()),
            Badge("3-day streak", "Draw 3 days in a row", best >= 3),
            Badge("Week of art", "Draw 7 days in a row", best >= 7),
            Badge("10 drawings", "Fill your gallery", drawings >= 10),
            Badge("Month of art", "Draw 30 days in a row", best >= 30),
        )
    }
}
