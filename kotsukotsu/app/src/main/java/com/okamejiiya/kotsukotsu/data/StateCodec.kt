package com.okamejiiya.kotsukotsu.data

import com.okamejiiya.kotsukotsu.domain.ALL_DAYS
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Avatar
import com.okamejiiya.kotsukotsu.domain.DarkMode
import com.okamejiiya.kotsukotsu.domain.MAX_DO_TIMES
import com.okamejiiya.kotsukotsu.domain.PraiseStyle
import com.okamejiiya.kotsukotsu.domain.ThemeColor
import com.okamejiiya.kotsukotsu.domain.Entry
import com.okamejiiya.kotsukotsu.domain.Bond
import com.okamejiiya.kotsukotsu.domain.Gift
import com.okamejiiya.kotsukotsu.domain.Goal
import com.okamejiiya.kotsukotsu.domain.Growth
import com.okamejiiya.kotsukotsu.domain.Keepsake
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitSuggest
import com.okamejiiya.kotsukotsu.domain.Pause
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON format of state.json and backups. v1 (older app) stored done days only; v2 added goals, notes and pauses;
 * v3 adds several "time to do it" notifications, the forgot-reminder, check times and the cheer/coach settings.
 */
object StateCodec {
    const val APP_ID = "kotsukotsu"
    const val VERSION = 3

    class NotOurFileException : Exception("Not a backup of this app")

    /** [forBackup] leaves out purchase/test flags: those belong to the device and Google Play, not to the file. */
    fun encode(state: AppState, forBackup: Boolean = false): String {
        val root = JSONObject()
        root.put("app", APP_ID)
        root.put("v", VERSION)
        if (!forBackup) {
            root.put("premium", state.premium)
            root.put("devPremium", state.devPremium)
            root.put("askReminderAfterAdd", state.askReminderAfterAdd)
        }
        root.put("dayStartHour", state.dayStartHour)
        root.put("praiseOn", state.praiseOn)
        root.put("confettiOn", state.confettiOn)
        root.put("praiseStyle", state.praiseStyle.name)
        root.put("avatar", state.avatar.name)
        root.put("theme", state.theme.name)
        root.put("darkMode", state.darkMode.name)
        root.put("streakShield", state.streakShield)
        root.put("coachGoal", state.coachGoal)
        root.put("growth", encodeGrowth(state.growth))
        val arr = JSONArray()
        for (h in state.habits) arr.put(encodeHabit(h))
        root.put("habits", arr)
        return root.toString(1)
    }

    private fun encodeHabit(h: Habit): JSONObject = JSONObject().apply {
        put("id", h.id)
        put("name", h.name)
        put("emoji", h.emoji)
        put("color", h.color)
        put("days", JSONArray(h.days.sorted()))
        put("doTimes", JSONArray(h.doTimes.sorted()))
        put("nudge", h.nudgeMinutes ?: JSONObject.NULL)
        put("created", h.createdDay)
        put("goal", JSONObject().apply {
            put("type", h.goal.type.name)
            put("target", h.goal.target)
            put("unit", h.goal.unit)
        })
        val entries = JSONArray()
        for ((day, e) in h.entries.toSortedMap()) {
            entries.put(JSONObject().apply {
                put("d", day)
                put("v", e.value)
                if (e.note.isNotBlank()) put("n", e.note)
                if (e.time != null) put("t", e.time)
            })
        }
        put("entries", entries)
        val pauses = JSONArray()
        for (p in h.pauses) pauses.put(JSONObject().apply {
            put("s", p.start)
            put("e", p.end ?: JSONObject.NULL)
        })
        put("pauses", pauses)
    }

    /** Throws [NotOurFileException] for files from other apps, and JSON errors for broken files. */
    fun decode(text: String): AppState {
        val root = JSONObject(text)
        if (root.optString("app") != APP_ID) throw NotOurFileException()
        val habits = mutableListOf<Habit>()
        val arr = root.optJSONArray("habits") ?: JSONArray()
        for (i in 0 until arr.length()) habits += decodeHabit(arr.getJSONObject(i), i)
        // Ids must be unique; repair duplicates from hand-edited files.
        val seen = HashSet<Long>()
        val fixed = habits.map { h -> if (seen.add(h.id)) h else h.copy(id = (seen.maxOrNull() ?: 0L) + 1).also { seen.add(it.id) } }
        return AppState(
            habits = fixed,
            premium = root.optBoolean("premium", false),
            devPremium = root.optBoolean("devPremium", false),
            dayStartHour = root.optInt("dayStartHour", 0).coerceIn(0, 5),
            askReminderAfterAdd = root.optBoolean("askReminderAfterAdd", true),
            praiseOn = root.optBoolean("praiseOn", true),
            confettiOn = root.optBoolean("confettiOn", true),
            praiseStyle = enumOr(root.optString("praiseStyle"), PraiseStyle.GENTLE),
            avatar = enumOr(root.optString("avatar"), Avatar.HINA),
            theme = enumOr(root.optString("theme"), ThemeColor.MATCHA),
            darkMode = enumOr(root.optString("darkMode"), DarkMode.SYSTEM),
            streakShield = root.optBoolean("streakShield", false),
            coachGoal = root.optString("coachGoal").take(300),
            growth = root.optJSONObject("growth")?.let { decodeGrowth(it) } ?: Growth(),
        )
    }

    private fun encodeGrowth(g: Growth): JSONObject = JSONObject().apply {
        put("inv", JSONObject().apply { g.inventory.forEach { (k, n) -> put(k.name, n) } })
        put("bonds", JSONObject().apply {
            g.bonds.forEach { (a, b) -> put(a.name, JSONObject().put("s", b.smart).put("h", b.heart).put("g", b.gifts)) }
        })
        put("album", JSONObject().apply { g.keepsakes.forEach { (k, a) -> put(k.name, a.name) } })
        put("seen", JSONArray(g.discovered.map { it.name }.sorted()))
        put("settled", g.settledDay)
        put("awarded", g.awardedDay)
        put("idle", g.idleDays)
    }

    private fun decodeGrowth(o: JSONObject): Growth {
        val inv = HashMap<Gift, Int>()
        o.optJSONObject("inv")?.let { j -> j.keys().forEach { k -> enumOrNull<Gift>(k)?.let { g -> j.optInt(k).takeIf { it > 0 }?.let { inv[g] = it.coerceAtMost(999) } } } }
        val bonds = HashMap<Avatar, Bond>()
        o.optJSONObject("bonds")?.let { j ->
            j.keys().forEach { k ->
                val a = enumOrNull<Avatar>(k) ?: return@forEach
                val b = j.optJSONObject(k) ?: return@forEach
                bonds[a] = Bond(b.optInt("s").coerceIn(0, 999), b.optInt("h").coerceIn(0, 999), b.optInt("g").coerceAtLeast(0))
            }
        }
        val album = HashMap<Keepsake, Avatar>()
        o.optJSONObject("album")?.let { j -> j.keys().forEach { k -> val ks = enumOrNull<Keepsake>(k); val a = enumOrNull<Avatar>(j.optString(k)); if (ks != null && a != null) album[ks] = a } }
        val seen = o.optJSONArray("seen")?.let { a -> (0 until a.length()).mapNotNull { enumOrNull<Gift>(a.optString(it)) }.toSet() } ?: emptySet()
        return Growth(inv, bonds, album, seen, o.optLong("settled", -1), o.optLong("awarded", -1), o.optInt("idle", 0).coerceAtLeast(0))
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
        runCatching { enumValueOf<E>(name) }.getOrDefault(default)

    private inline fun <reified E : Enum<E>> enumOrNull(name: String): E? = runCatching { enumValueOf<E>(name) }.getOrNull()

    private fun minutesOrNull(o: JSONObject, key: String): Int? =
        if (!o.has(key) || o.isNull(key)) null else o.optInt(key, -1).takeIf { it in 0 until 24 * 60 }

    private fun decodeHabit(o: JSONObject, index: Int): Habit {
        val name = o.optString("name").ifBlank { "Habit ${index + 1}" }
        val days = o.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.getInt(it) }.filter { it in 1..7 }.toSet() }
            ?.ifEmpty { ALL_DAYS } ?: ALL_DAYS
        // v1 "reminderMinutes" / v2 "reminder" were "only when not done" reminders → the forgot-reminder.
        val nudge = minutesOrNull(o, "nudge") ?: minutesOrNull(o, "reminder") ?: minutesOrNull(o, "reminderMinutes")
        val doTimes = o.optJSONArray("doTimes")?.let { a -> (0 until a.length()).map { a.optInt(it, -1) } }
            ?.filter { it in 0 until 24 * 60 }?.distinct()?.sorted()?.take(MAX_DO_TIMES) ?: emptyList()
        val created = when {
            o.has("created") -> o.getLong("created")
            o.has("createdDay") -> o.getLong("createdDay")
            else -> 0L
        }
        val goal = o.optJSONObject("goal")?.let { g ->
            val type = runCatching { GoalType.valueOf(g.optString("type")) }.getOrDefault(GoalType.CHECK)
            Goal(type, g.optInt("target", 1).coerceIn(1, 9999), g.optString("unit"))
        } ?: Goal()
        val entries = HashMap<Long, Entry>()
        o.optJSONArray("entries")?.let { a ->
            for (i in 0 until a.length()) {
                val e = a.getJSONObject(i)
                val t = if (e.has("t") && !e.isNull("t")) e.optInt("t", -1).takeIf { it in 0 until 24 * 60 } else null
                entries[e.getLong("d")] = Entry(e.optInt("v", 1), e.optString("n"), t)
            }
        }
        // v1: "done": [epochDay, …]
        o.optJSONArray("done")?.let { a ->
            for (i in 0 until a.length()) entries.putIfAbsent(a.getLong(i), Entry(1, ""))
        }
        val pauses = mutableListOf<Pause>()
        o.optJSONArray("pauses")?.let { a ->
            for (i in 0 until a.length()) {
                val p = a.getJSONObject(i)
                pauses += Pause(p.getLong("s"), if (p.isNull("e")) null else p.getLong("e"))
            }
        }
        val firstRecord = entries.keys.minOrNull()
        val createdDay = if (created == 0L && firstRecord != null) firstRecord else created
        return Habit(
            id = o.optLong("id", index + 1L),
            name = name,
            emoji = o.optString("emoji").ifBlank { HabitSuggest.emojiFor(name) },
            color = if (o.has("color")) o.getLong("color") and 0xFFFFFFFFL else HabitSuggest.colorFor(name),
            days = days,
            doTimes = doTimes,
            nudgeMinutes = nudge,
            createdDay = createdDay,
            goal = goal,
            entries = entries,
            pauses = pauses,
        )
    }
}
