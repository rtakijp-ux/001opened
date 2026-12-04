package com.okamejiiya.kotsukotsu.data

import com.okamejiiya.kotsukotsu.domain.ALL_DAYS
import com.okamejiiya.kotsukotsu.domain.AppState
import com.okamejiiya.kotsukotsu.domain.Entry
import com.okamejiiya.kotsukotsu.domain.Goal
import com.okamejiiya.kotsukotsu.domain.GoalType
import com.okamejiiya.kotsukotsu.domain.Habit
import com.okamejiiya.kotsukotsu.domain.HabitSuggest
import com.okamejiiya.kotsukotsu.domain.Pause
import org.json.JSONArray
import org.json.JSONObject

/** JSON format of state.json and backups. v1 (older app) stored done days only; v2 adds goals, notes and pauses. */
object StateCodec {
    const val APP_ID = "kotsukotsu"
    const val VERSION = 2

    class NotOurFileException : Exception("このアプリのバックアップではありません")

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
        put("reminder", h.reminderMinutes ?: JSONObject.NULL)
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
        )
    }

    private fun decodeHabit(o: JSONObject, index: Int): Habit {
        val name = o.optString("name").ifBlank { "習慣${index + 1}" }
        val days = o.optJSONArray("days")?.let { a -> (0 until a.length()).map { a.getInt(it) }.filter { it in 1..7 }.toSet() }
            ?.ifEmpty { ALL_DAYS } ?: ALL_DAYS
        val reminderKey = if (o.has("reminder")) "reminder" else "reminderMinutes"
        val reminder = if (o.isNull(reminderKey) || !o.has(reminderKey)) null else o.optInt(reminderKey, -1).takeIf { it in 0 until 24 * 60 }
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
                entries[e.getLong("d")] = Entry(e.optInt("v", 1), e.optString("n"))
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
            reminderMinutes = reminder,
            createdDay = createdDay,
            goal = goal,
            entries = entries,
            pauses = pauses,
        )
    }
}
