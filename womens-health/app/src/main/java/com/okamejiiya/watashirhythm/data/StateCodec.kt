package com.okamejiiya.watashirhythm.data

import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.CompanionMode
import com.okamejiiya.watashirhythm.domain.DayLog
import com.okamejiiya.watashirhythm.domain.Relationship
import com.okamejiiya.watashirhythm.domain.Flow
import com.okamejiiya.watashirhythm.domain.HomeCard
import com.okamejiiya.watashirhythm.domain.QuickInput
import com.okamejiiya.watashirhythm.domain.StartTab
import com.okamejiiya.watashirhythm.domain.LhResult
import com.okamejiiya.watashirhythm.domain.MainGoal
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.Mucus
import com.okamejiiya.watashirhythm.domain.Period
import com.okamejiiya.watashirhythm.domain.Profile
import com.okamejiiya.watashirhythm.domain.ReminderSettings
import com.okamejiiya.watashirhythm.domain.Spend
import com.okamejiiya.watashirhythm.domain.SpendKind
import com.okamejiiya.watashirhythm.domain.SexLog
import com.okamejiiya.watashirhythm.domain.Symptom
import org.json.JSONArray
import org.json.JSONObject

/** JSON form of the whole app state. Unknown enum names fall back to defaults so old/new versions can read each other. */
object StateCodec {
    private const val APP = "watashirhythm"
    private const val VERSION = 1

    fun encode(s: AppState): String {
        val root = JSONObject()
        root.put("app", APP)
        root.put("v", VERSION)
        val p = s.profile
        root.put("profile", JSONObject().apply {
            put("onboarded", p.onboarded)
            putOpt("birthYear", p.birthYear)
            putOpt("heightCm", p.heightCm)
            putOpt("typicalCycle", p.typicalCycle)
            put("typicalPeriod", p.typicalPeriod)
            put("mainGoal", p.mainGoal.name)
            put("mode", p.mode.name)
            putOpt("modeSince", p.modeSince)
            putOpt("dueDateOverride", p.dueDateOverride)
            putOpt("goalWeightKg", p.goalWeightKg)
            putOpt("lowGoalConsentAt", p.lowGoalConsentAt)
            put("appLock", p.appLock)
            put("healthConnect", p.healthConnect)
            putOpt("lastHealthSync", p.lastHealthSync)
            putOpt("fixedCycle", p.fixedCycle)
            putOpt("declinedSuggestion", p.declinedSuggestion)
            put("startTab", p.startTab.name)
            put("companionMode", p.companionMode.name)
            putOpt("characterId", p.characterId)
            put("relationship", p.relationship.name)
            put("nickname", p.nickname)
            put("homeCards", JSONArray(p.homeCards.map { it.name }))
            put("quickButtons", JSONArray(p.quickButtons.map { it.name }))
            put("homeCardsV", HomeCard.LAYOUT_VERSION)
            putOpt("startedOn", p.startedOn)
            val r = p.reminders
            put("reminders", JSONObject().apply {
                put("on", r.enabled); put("period", r.period); put("pms", r.pms); put("fertile", r.fertile)
                put("pregTest", r.pregTest); put("bbt", r.bbt); put("bbtMin", r.bbtMinute)
                put("pill", r.pill); put("pillMin", r.pillMinute); put("pillLate", r.pillLateMinutes)
                put("daily", r.dailyLog); put("dailyMin", r.dailyLogMinute); put("generalMin", r.generalMinute)
                put("discreet", r.discreet)
            })
            put("spends", JSONArray().apply {
                p.spends.forEach { put(JSONObject().put("d", it.day).put("k", it.kind.name).put("c", it.characterId)) }
            })
        })
        root.put("periods", JSONArray().apply {
            s.periods.forEach { put(JSONObject().put("s", it.start).putOpt("e", it.end)) }
        })
        root.put("logs", JSONArray().apply {
            s.logs.values.sortedBy { it.day }.forEach { l ->
                put(JSONObject().apply {
                    put("d", l.day)
                    if (l.flow != Flow.NONE) put("flow", l.flow.name)
                    putOpt("bbt", l.bbtC)
                    if (l.bbtDisturbed) put("bbtX", true)
                    if (l.mucus != Mucus.NONE) put("mucus", l.mucus.name)
                    if (l.lh != LhResult.NONE) put("lh", l.lh.name)
                    if (l.sex != SexLog.NONE) put("sex", l.sex.name)
                    if (l.symptoms.isNotEmpty()) put("sym", JSONArray(l.symptoms.map { it.name }.sorted()))
                    putOpt("mood", l.mood)
                    putOpt("w", l.weightKg)
                    putOpt("fat", l.bodyFatPct)
                    putOpt("pill", l.pillTaken)
                    putOpt("preg", l.pregnancyTest)
                    if (l.note.isNotBlank()) put("note", l.note)
                })
            }
        })
        return root.toString()
    }

    fun decode(text: String): AppState {
        val root = JSONObject(text)
        require(root.optString("app") == APP) { "not a WatashiRhythm file" }
        val pj = root.optJSONObject("profile") ?: JSONObject()
        val profile = Profile(
            onboarded = pj.optBoolean("onboarded", false),
            birthYear = pj.optIntOrNull("birthYear"),
            heightCm = pj.optDoubleOrNull("heightCm"),
            typicalCycle = pj.optIntOrNull("typicalCycle"),
            typicalPeriod = pj.optInt("typicalPeriod", 5),
            mainGoal = enumOr(pj.optString("mainGoal"), MainGoal.HEALTH),
            mode = enumOr(pj.optString("mode"), Mode.NORMAL),
            modeSince = pj.optLongOrNull("modeSince"),
            dueDateOverride = pj.optLongOrNull("dueDateOverride"),
            goalWeightKg = pj.optDoubleOrNull("goalWeightKg"),
            lowGoalConsentAt = pj.optLongOrNull("lowGoalConsentAt"),
            appLock = pj.optBoolean("appLock", false),
            healthConnect = pj.optBoolean("healthConnect", false),
            lastHealthSync = pj.optLongOrNull("lastHealthSync"),
            fixedCycle = pj.optIntOrNull("fixedCycle"),
            declinedSuggestion = pj.optIntOrNull("declinedSuggestion"),
            startTab = enumOr(pj.optString("startTab"), StartTab.HOME),
            companionMode = enumOr(pj.optString("companionMode"), CompanionMode.COACH),
            characterId = if (pj.has("characterId") && !pj.isNull("characterId")) pj.getString("characterId") else null,
            relationship = enumOr(pj.optString("relationship"), Relationship.LOVER),
            nickname = pj.optString("nickname", ""),
            homeCards = pj.optJSONArray("homeCards")?.let { a ->
                val saved = enumList<HomeCard>(a)
                val v = pj.optInt("homeCardsV", 1)
                saved + HomeCard.ADDED_IN.filter { (c, since) -> since > v && c !in saved }.keys
            } ?: HomeCard.DEFAULT,
            startedOn = pj.optLongOrNull("startedOn"),
            reminders = pj.optJSONObject("reminders")?.let { r ->
                val d = ReminderSettings()
                ReminderSettings(
                    enabled = r.optBoolean("on", d.enabled), period = r.optBoolean("period", d.period),
                    pms = r.optBoolean("pms", d.pms), fertile = r.optBoolean("fertile", d.fertile),
                    pregTest = r.optBoolean("pregTest", d.pregTest), bbt = r.optBoolean("bbt", d.bbt),
                    bbtMinute = r.optInt("bbtMin", d.bbtMinute), pill = r.optBoolean("pill", d.pill),
                    pillMinute = r.optInt("pillMin", d.pillMinute), pillLateMinutes = r.optInt("pillLate", d.pillLateMinutes),
                    dailyLog = r.optBoolean("daily", d.dailyLog), dailyLogMinute = r.optInt("dailyMin", d.dailyLogMinute),
                    generalMinute = r.optInt("generalMin", d.generalMinute), discreet = r.optBoolean("discreet", d.discreet),
                )
            } ?: ReminderSettings(),
            spends = pj.optJSONArray("spends")?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val o = a.getJSONObject(i)
                    runCatching { Spend(o.getLong("d"), SpendKind.valueOf(o.getString("k")), o.getString("c")) }.getOrNull()
                }
            } ?: emptyList(),
            quickButtons = pj.optJSONArray("quickButtons")?.let { a -> enumList<QuickInput>(a) } ?: QuickInput.DEFAULT,
        )
        val periods = buildList {
            val arr = root.optJSONArray("periods") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(Period(o.getLong("s"), o.optLongOrNull("e")))
            }
        }
        val logs = buildMap {
            val arr = root.optJSONArray("logs") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val sym = o.optJSONArray("sym")?.let { a ->
                    (0 until a.length()).mapNotNull { runCatching { Symptom.valueOf(a.getString(it)) }.getOrNull() }.toSet()
                } ?: emptySet()
                val l = DayLog(
                    day = o.getLong("d"),
                    flow = enumOr(o.optString("flow"), Flow.NONE),
                    bbtC = o.optDoubleOrNull("bbt"),
                    bbtDisturbed = o.optBoolean("bbtX", false),
                    mucus = enumOr(o.optString("mucus"), Mucus.NONE),
                    lh = enumOr(o.optString("lh"), LhResult.NONE),
                    sex = enumOr(o.optString("sex"), SexLog.NONE),
                    symptoms = sym,
                    mood = o.optIntOrNull("mood"),
                    weightKg = o.optDoubleOrNull("w"),
                    bodyFatPct = o.optDoubleOrNull("fat"),
                    pillTaken = if (o.has("pill")) o.getBoolean("pill") else null,
                    pregnancyTest = if (o.has("preg")) o.getBoolean("preg") else null,
                    note = o.optString("note", ""),
                )
                put(l.day, l)
            }
        }
        return AppState(profile, periods.sortedBy { it.start }, logs)
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
        if (name.isNullOrEmpty()) fallback else runCatching { enumValueOf<E>(name) }.getOrDefault(fallback)

    private inline fun <reified E : Enum<E>> enumList(a: JSONArray): List<E> =
        (0 until a.length()).mapNotNull { runCatching { enumValueOf<E>(a.getString(it)) }.getOrNull() }.distinct()

    private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONObject.optLongOrNull(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null
    private fun JSONObject.optDoubleOrNull(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null
}
