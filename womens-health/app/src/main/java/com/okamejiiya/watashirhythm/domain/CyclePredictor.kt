package com.okamejiiya.watashirhythm.domain

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Period and fertile-window prediction that learns from the user's own records.
 *
 * Evidence used (see the spec's references):
 * - Population prior: cycle 29.3 ± 5.2 days, luteal phase 12.4 ± 2.4 days (Bull et al. 2019, 600k cycles).
 * - Fertile window: the 5 days before ovulation and ovulation day (Wilcox et al. 1995); we show one more day after.
 * - BBT rises after ovulation; "3 over 6": three readings above the highest of the 6 before, the third at least 0.2 °C higher.
 * - Normal limits (FIGO 2018): cycle 24–38 days, period ≤ 8 days, variation ≤ 7–9 days depending on age.
 */
object CyclePredictor {
    const val PRIOR_LUTEAL = 12.4
    private const val PRIOR_CYCLE_SD = 5.2
    /** How many "virtual cycles" the user's stated usual length counts for before real data take over. */
    private const val PRIOR_WEIGHT = 2.0
    private const val MAX_CYCLES = 6

    data class CycleStat(val start: Long, val length: Int, val ovulation: Long?, val ovulationConfirmed: Boolean)

    enum class Phase { PERIOD, FOLLICULAR, FERTILE, LUTEAL, LATE }

    enum class Notice {
        /** Three cycles in a row shorter than 24 days. */
        SHORT_CYCLES,
        /** Three cycles in a row longer than 38 days. */
        LONG_CYCLES,
        /** The latest period lasted more than 8 days. */
        LONG_PERIOD,
        /** Difference between longest and shortest recent cycle is above the FIGO limit for her age. */
        IRREGULAR,
        /** No period for 90 days or more. */
        NO_PERIOD_90,
        /** High-temperature phase has lasted 18 days or more: time to consider a pregnancy test. */
        LONG_HIGH_PHASE,
    }

    data class Prediction(
        val today: Long,
        /** Start of the current cycle (latest period), null when nothing is recorded yet. */
        val cycleStart: Long?,
        val cycleDay: Int?,
        val nextPeriod: Long?,
        /** Plus/minus days around [nextPeriod]. */
        val range: Int,
        val ovulation: Long?,
        val ovulationConfirmed: Boolean,
        val fertileStart: Long?,
        val fertileEnd: Long?,
        /** Days with the highest chance of pregnancy (2 days before ovulation to ovulation day). */
        val peakStart: Long?,
        val peakEnd: Long?,
        val phase: Phase?,
        val meanCycle: Double,
        /** Average of the user's own recent cycles only (no prior), null until there is at least one. */
        val observedMean: Double?,
        /** True when the user fixed the cycle length; predictions then use it as is. */
        val fixed: Boolean,
        val cycleSd: Double,
        val lutealMean: Double,
        val lutealLearned: Int,
        val cyclesUsed: Int,
        val history: List<CycleStat>,
        val notices: Set<Notice>,
        /** Upcoming predicted periods (start days), for the calendar. */
        val futurePeriods: List<Long>,
    ) {
        fun isFertile(day: Long): Boolean = fertileStart != null && fertileEnd != null && day in fertileStart..fertileEnd
        fun isPeak(day: Long): Boolean = peakStart != null && peakEnd != null && day in peakStart..peakEnd
    }

    /** Ovulation detected from basal body temperature with the "3 over 6" rule, inside [from, until). */
    fun detectOvulationByBbt(logs: Map<Long, DayLog>, from: Long, until: Long): Long? {
        val readings = (from until until).mapNotNull { d ->
            logs[d]?.takeIf { it.bbtC != null && !it.bbtDisturbed }?.let { d to it.bbtC!! }
        }
        if (readings.size < 9) return null
        for (i in 6..readings.size - 3) {
            val coverline = readings.subList(i - 6, i).maxOf { it.second }
            val a = readings[i].second
            val b = readings[i + 1].second
            val c = readings[i + 2].second
            if (a > coverline && b > coverline && c >= coverline + 0.2 - 1e-9) {
                // The shift shows on the first high day; ovulation is taken as the day before it.
                return readings[i].first - 1
            }
        }
        return null
    }

    /** LH peak: ovulation usually follows within 24–36 hours, so the day after the first positive/peak test. */
    fun ovulationByLh(logs: Map<Long, DayLog>, from: Long, until: Long): Long? =
        (from until until).firstOrNull { d -> logs[d]?.lh.let { it == LhResult.POSITIVE || it == LhResult.PEAK } }?.plus(1)

    fun predict(state: AppState, today: Long, age: Int? = null): Prediction {
        val p = state.profile
        val typicalPeriod = p.typicalPeriod
        val periods = state.periods.filter { it.start <= today }.sortedBy { it.start }
        val starts = periods.map { it.start }

        // Completed cycles (start to next start). Very short/long gaps are probably missed records.
        val history = starts.zipWithNext().mapNotNull { (a, b) ->
            val len = (b - a).toInt()
            if (len < 15 || len > 90) return@mapNotNull null
            val bbt = detectOvulationByBbt(state.logs, a, b)
            val lh = if (bbt == null) ovulationByLh(state.logs, a, b) else null
            CycleStat(a, len, bbt ?: lh, bbt != null || lh != null)
        }

        // Exclude obvious outliers (twice the median), then weight newer cycles more.
        val median = history.map { it.length }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        val usable = history.filter { median == null || it.length < median * 2 }.takeLast(MAX_CYCLES)
        val prior = (p.typicalCycle ?: 28).toDouble()
        var wSum = PRIOR_WEIGHT
        var xSum = prior * PRIOR_WEIGHT
        usable.forEachIndexed { i, c ->
            val w = 1.0 + i // oldest 1, newest n
            wSum += w; xSum += w * c.length
        }
        val learnedMean = xSum / wSum
        val observedMean = if (usable.isEmpty()) null else
            usable.mapIndexed { i, c -> (1.0 + i) * c.length }.sum() / usable.indices.sumOf { 1.0 + it }
        val fixed = p.fixedCycle
        val mean = fixed?.toDouble() ?: learnedMean
        val sd = if (usable.size >= 3) {
            val m = usable.map { it.length }.average()
            sqrt(usable.sumOf { (it.length - m) * (it.length - m) } / (usable.size - 1))
        } else PRIOR_CYCLE_SD

        val luteals = history.filter { it.ovulationConfirmed && it.ovulation != null }
            .map { (it.start + it.length - it.ovulation!!).toDouble() }
            .filter { it in 7.0..17.0 }
            .takeLast(MAX_CYCLES)
        val luteal = if (luteals.isEmpty()) PRIOR_LUTEAL else (PRIOR_LUTEAL + luteals.sum()) / (1 + luteals.size)

        val current = periods.lastOrNull()
        val notices = mutableSetOf<Notice>()
        if (current == null) {
            return Prediction(today, null, null, null, 5, null, false, null, null, null, null, null,
                mean, observedMean, fixed != null, sd, luteal, luteals.size, usable.size, history, notices, emptyList())
        }
        val cycleStart = current.start
        val cycleDay = (today - cycleStart).toInt() + 1

        // Ovulation in the current cycle: confirmed by BBT, else LH, else estimated.
        val bbtOv = detectOvulationByBbt(state.logs, cycleStart, today + 1)
        val lhOv = if (bbtOv == null) ovulationByLh(state.logs, cycleStart, today + 1) else null
        val confirmedOv = bbtOv ?: lhOv
        val baseRange = when {
            usable.isEmpty() -> 5
            usable.size < 3 -> 4
            else -> sd.roundToInt().coerceIn(2, 7)
        }
        val nextPeriod: Long
        val range: Int
        val ovulation: Long
        if (fixed == null && confirmedOv != null && confirmedOv >= cycleStart) {
            nextPeriod = confirmedOv + luteal.roundToInt()
            range = if (luteals.size >= 2) 2 else 3
            ovulation = confirmedOv
        } else {
            nextPeriod = cycleStart + mean.roundToInt()
            range = baseRange
            // Egg-white mucus means ovulation is near: if seen recently, move the estimate to the day after.
            val mucusDay = (maxOf(cycleStart, today - 2)..today).lastOrNull { state.logs[it]?.mucus == Mucus.EGG_WHITE }
            val estimate = nextPeriod - luteal.roundToInt()
            ovulation = when {
                confirmedOv != null && confirmedOv >= cycleStart -> confirmedOv
                mucusDay != null && mucusDay + 1 < estimate -> mucusDay + 1
                else -> estimate
            }
        }
        // Widen the fertile window by the uncertainty when ovulation is not confirmed.
        val widen = if (confirmedOv != null) 0 else range
        val fertileStart = maxOf(cycleStart, ovulation - 5 - widen)
        val fertileEnd = ovulation + 1 + if (confirmedOv != null) 0 else widen

        val inPeriod = current.contains(today, typicalPeriod, today)
        val phase = when {
            inPeriod -> Phase.PERIOD
            today in fertileStart..fertileEnd -> Phase.FERTILE
            today > nextPeriod + range -> Phase.LATE
            today > fertileEnd -> Phase.LUTEAL
            else -> Phase.FOLLICULAR
        }

        // Notices based on general criteria (never a diagnosis).
        val last3 = history.takeLast(3)
        if (last3.size == 3 && last3.all { it.length < 24 }) notices += Notice.SHORT_CYCLES
        if (last3.size == 3 && last3.all { it.length > 38 }) notices += Notice.LONG_CYCLES
        val lastFinished = periods.lastOrNull { it.end != null }
        if (lastFinished != null && lastFinished.end!! - lastFinished.start + 1 > 8) notices += Notice.LONG_PERIOD
        val recent = history.filter { it.start >= today - 365 }
        if (recent.size >= 3) {
            val limit = if (age != null && age in 26..41) 7 else 9
            if (recent.maxOf { it.length } - recent.minOf { it.length } > limit) notices += Notice.IRREGULAR
        }
        if (p.mode != Mode.PREGNANT && p.mode != Mode.POSTPARTUM && today - cycleStart >= 90) notices += Notice.NO_PERIOD_90
        if (bbtOv != null && today - bbtOv >= 18) notices += Notice.LONG_HIGH_PHASE

        val future = (1..6).map { cycleStart + (mean * it).roundToInt() }.let { list ->
            // When ovulation is confirmed the first one moves; later ones keep the average spacing from it.
            if (fixed == null && confirmedOv != null) list.mapIndexed { i, d -> if (i == 0) nextPeriod else nextPeriod + (d - list[0]) } else list
        }

        return Prediction(
            today = today,
            cycleStart = cycleStart,
            cycleDay = cycleDay,
            nextPeriod = nextPeriod,
            range = range,
            ovulation = ovulation,
            ovulationConfirmed = confirmedOv != null,
            fertileStart = fertileStart,
            fertileEnd = fertileEnd,
            peakStart = ovulation - 2,
            peakEnd = ovulation,
            phase = phase,
            meanCycle = mean,
            observedMean = observedMean,
            fixed = fixed != null,
            cycleSd = sd,
            lutealMean = luteal,
            lutealLearned = luteals.size,
            cyclesUsed = usable.size,
            history = history,
            notices = notices,
            futurePeriods = future,
        )
    }

    /**
     * With a fixed cycle, proposes a new length when at least three recent cycles average 2+ days away from it.
     * Never changes anything by itself; a declined value is not proposed again.
     */
    fun fixedCycleSuggestion(profile: Profile, p: Prediction): Int? {
        val fixed = profile.fixedCycle ?: return null
        val observed = p.observedMean ?: return null
        if (p.cyclesUsed < 3) return null
        val proposal = observed.roundToInt()
        if (abs(proposal - fixed) < 2 || proposal == profile.declinedSuggestion) return null
        return proposal
    }

    /** How far off the last prediction was, for "your period came N days earlier than predicted" feedback. */
    fun lastError(state: AppState): Int? {
        val starts = state.periods.map { it.start }.sorted()
        if (starts.size < 2) return null
        val before = state.copy(periods = state.periods.filter { it.start < starts.last() })
        val pred = predict(before, starts.last() - 1).nextPeriod ?: return null
        return (starts.last() - pred).toInt().takeIf { abs(it) <= 30 }
    }
}
