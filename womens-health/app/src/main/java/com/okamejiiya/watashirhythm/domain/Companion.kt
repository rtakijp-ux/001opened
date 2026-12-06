package com.okamejiiya.watashirhythm.domain

import org.json.JSONObject

enum class CompanionMode { COACH, OTOME }
enum class Relationship { LOVER, FRIEND }

/** The moment the character is reacting to, in priority order (first match wins). */
enum class Situation(val key: String) {
    COMEBACK("comeback"), GOAL("goal"), PERIOD("period"), PMS("pms"), FERTILE_TTC("fertile_ttc"),
    WEIGHT_DOWN("weight_down"), WEIGHT_UP("weight_up"), LOGGED("logged"), MORNING("morning"), DAY("day"), NIGHT("night"),
}

/** Facial expression shown on the avatar. [key] is used in JSON tags like "[shy]" and in art file names. */
enum class Emotion(val key: String) {
    NEUTRAL("neutral"), SMILE("smile"), HAPPY("happy"), SHY("shy"), WORRIED("worried"),
    TEARY("teary"), SLEEPY("sleepy"), SMUG("smug");

    companion object {
        fun of(key: String?): Emotion? = entries.firstOrNull { it.key == key }
    }
}

/** A line to show and the face to show it with. */
data class Said(val text: String, val emotion: Emotion)

data class CharacterDef(
    val id: String,
    val mode: CompanionMode,
    val name: String,
    val type: String,
    val color: Long,
    val skin: Long,
    val hair: Long,
    /** 18+ only (sensual or harsh banter). */
    val adult: Boolean,
    /** Harsh/possessive types; paused during a low-BMI goal and in TTC, pregnancy and postpartum. */
    val strong: Boolean,
    val lines: Map<String, List<String>>,
    /** Per-character override of the face for a situation key, e.g. a tsundere looks SHY on "goal". */
    val emotions: Map<String, Emotion> = emptyMap(),
    /** Per-character phrasing of medical tips keyed by [Companion.Tip.key] (with optional _friend/_lover). */
    val tips: Map<String, String> = emptyMap(),
)

object Companion {
    const val DEFAULT_COACH = "mao"
    const val DEFAULT_OTOME = "hinata"

    fun parse(json: String): List<CharacterDef> {
        val arr = JSONObject(json).getJSONArray("characters")
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val lo = o.getJSONObject("lines")
            val lines = lo.keys().asSequence().associateWith { k ->
                val a = lo.getJSONArray(k); (0 until a.length()).map { a.getString(it) }
            }
            CharacterDef(
                id = o.getString("id"),
                mode = if (o.optString("mode") == "otome") CompanionMode.OTOME else CompanionMode.COACH,
                name = o.getString("name"),
                type = o.optString("type"),
                color = color(o.optString("color", "#B0476A")),
                skin = color(o.optString("skin", "#F2D3BE")),
                hair = color(o.optString("hair", "#3B2A1E")),
                adult = o.optBoolean("adult", false),
                strong = o.optBoolean("strong", false),
                lines = lines,
                emotions = o.optJSONObject("emotions")?.let { eo ->
                    eo.keys().asSequence().mapNotNull { k -> Emotion.of(eo.optString(k))?.let { k to it } }.toMap()
                } ?: emptyMap(),
                tips = o.optJSONObject("tips")?.let { to ->
                    to.keys().asSequence().associateWith { k -> to.optString(k) }.filterValues { it.isNotBlank() }
                } ?: emptyMap(),
            )
        }
    }

    private fun color(hex: String): Long = 0xFF000000L or hex.removePrefix("#").take(6).toLong(16)

    /** Why a character cannot be used right now, or null when it can. */
    enum class Block { AGE, CARE_PERIOD }

    fun block(def: CharacterDef, age: Int?, mode: Mode, lowGoal: Boolean): Block? = when {
        def.adult && (age == null || age < 18) -> Block.AGE
        def.strong && (lowGoal || mode == Mode.TTC || mode == Mode.PREGNANT || mode == Mode.POSTPARTUM) -> Block.CARE_PERIOD
        else -> null
    }

    /** The character actually shown: the chosen one, or the mode's gentle default while it is blocked. */
    fun active(all: List<CharacterDef>, profile: Profile, age: Int?, lowGoal: Boolean): Pair<CharacterDef?, Block?> {
        val chosen = all.firstOrNull { it.id == profile.characterId }
            ?: all.firstOrNull { it.id == if (profile.companionMode == CompanionMode.OTOME) DEFAULT_OTOME else DEFAULT_COACH }
            ?: return null to null
        val b = block(chosen, age, profile.mode, lowGoal) ?: return chosen to null
        val fallback = all.firstOrNull { it.id == (if (chosen.mode == CompanionMode.OTOME) DEFAULT_OTOME else DEFAULT_COACH) }
        return fallback to b
    }

    fun situation(state: AppState, p: CyclePredictor.Prediction, hour: Int): Situation {
        val today = p.today
        val logs = state.logs
        val lastLog = logs.keys.filter { it < today }.maxOrNull()
        if (!logs.containsKey(today) && lastLog != null && today - lastLog >= 3) return Situation.COMEBACK

        val weights = logs.values.mapNotNull { l -> l.weightKg?.let { l.day to it } }
        val avgNow = weights.filter { it.first in (today - 6)..today }.map { it.second }.takeIf { it.isNotEmpty() }?.average()
        val avgBefore = weights.filter { it.first in (today - 13)..(today - 7) }.map { it.second }.takeIf { it.isNotEmpty() }?.average()
        val goal = state.profile.goalWeightKg
        val weightGoalActive = goal != null && (state.profile.mode == Mode.NORMAL || state.profile.mode == Mode.AVOID)
        if (weightGoalActive && avgNow != null && avgNow <= goal!! + 0.05 && (avgBefore == null || avgBefore > goal)) return Situation.GOAL

        if (state.profile.mode != Mode.PREGNANT && state.profile.mode != Mode.POSTPARTUM) {
            when {
                p.phase == CyclePredictor.Phase.PERIOD -> return Situation.PERIOD
                state.profile.mode == Mode.TTC && p.phase == CyclePredictor.Phase.FERTILE -> return Situation.FERTILE_TTC
                p.phase == CyclePredictor.Phase.LUTEAL && p.nextPeriod != null && p.nextPeriod - today <= 7 -> return Situation.PMS
            }
        }
        if (weightGoalActive && avgNow != null && avgBefore != null) {
            if (avgNow - avgBefore <= -0.3) return Situation.WEIGHT_DOWN
            if (avgNow - avgBefore >= 0.5) return Situation.WEIGHT_UP
        }
        if (logs[today]?.isEmpty == false) return Situation.LOGGED
        return when {
            hour < 11 -> Situation.MORNING
            hour < 18 -> Situation.DAY
            else -> Situation.NIGHT
        }
    }

    /** Picks a line; "<key>_friend" / "<key>_lover" variants win when present. [seed] varies the choice. */
    fun line(def: CharacterDef, key: String, rel: Relationship, seed: Int, nickname: String, fallbackName: String = "あなた"): String {
        val relKey = key + if (rel == Relationship.FRIEND) "_friend" else "_lover"
        val pool = def.lines[relKey]?.takeIf { it.isNotEmpty() } ?: def.lines[key].orEmpty()
        if (pool.isEmpty()) return ""
        return fill(pool[Math.floorMod(seed, pool.size)], nickname, fallbackName)
    }

    /** Default face for each moment. */
    fun emotionFor(s: Situation): Emotion = when (s) {
        Situation.GOAL, Situation.WEIGHT_DOWN -> Emotion.HAPPY
        Situation.COMEBACK -> Emotion.TEARY
        Situation.PERIOD, Situation.PMS -> Emotion.WORRIED
        Situation.WEIGHT_UP, Situation.MORNING, Situation.LOGGED, Situation.FERTILE_TTC -> Emotion.SMILE
        Situation.NIGHT -> Emotion.SLEEPY
        Situation.DAY -> Emotion.NEUTRAL
    }

    private val TAG = Regex("""^\[([a-z]+)]\s*""")

    /**
     * Like [line], but also decides the face: a leading "[shy]"-style tag on the line wins,
     * then the character's own "emotions" map, then [emotionFor].
     */
    fun say(def: CharacterDef, s: Situation, rel: Relationship, seed: Int, nickname: String, fallbackName: String = "あなた"): Said {
        val raw = line(def, s.key, rel, seed, nickname, fallbackName)
        val m = TAG.find(raw)
        val tagged = m?.let { Emotion.of(it.groupValues[1]) }
        val text = if (m != null) raw.substring(m.range.last + 1) else raw
        return Said(text, tagged ?: def.emotions[s.key] ?: emotionFor(s))
    }

    /** Removes a leading emotion tag from a line (for advice intro/outro). */
    fun stripTag(text: String): String = TAG.find(text)?.let { text.substring(it.range.last + 1) } ?: text

    fun fill(text: String, nickname: String, fallbackName: String = "あなた"): String =
        text.replace("{name}", nickname.trim().ifBlank { fallbackName })

    /** Which short health tip goes with the moment. Pregnancy and postpartum always get their own tip. */
    enum class Tip(val key: String) {
        PERIOD_IRON("period_iron"),
        PMS("pms"),
        FOLATE("folate"),
        WEIGHT_UP("weight_up"),
        PROTEIN("protein"),
        SLEEP("sleep"),
        VEG_FIRST("veg_first"),
        AVOID("avoid"),
        PREGNANT("pregnant"),
        POSTPARTUM("postpartum"),
    }

    fun tip(s: Situation, mode: Mode): Tip = when {
        mode == Mode.PREGNANT -> Tip.PREGNANT
        mode == Mode.POSTPARTUM -> Tip.POSTPARTUM
        s == Situation.PERIOD -> Tip.PERIOD_IRON
        s == Situation.PMS -> Tip.PMS
        s == Situation.FERTILE_TTC || mode == Mode.TTC -> Tip.FOLATE
        s == Situation.WEIGHT_UP -> Tip.WEIGHT_UP
        s == Situation.WEIGHT_DOWN || s == Situation.GOAL -> Tip.PROTEIN
        s == Situation.NIGHT -> Tip.SLEEP
        mode == Mode.AVOID && s == Situation.MORNING -> Tip.AVOID
        else -> Tip.VEG_FIRST
    }

    /** Returns the character-voiced tip if defined in JSON, or null to fall back to strings.xml. */
    fun tipText(def: CharacterDef, tip: Tip, rel: Relationship): String? {
        val relKey = tip.key + if (rel == Relationship.FRIEND) "_friend" else "_lover"
        return def.tips[relKey]?.takeIf { it.isNotBlank() } ?: def.tips[tip.key]?.takeIf { it.isNotBlank() }
    }
}
