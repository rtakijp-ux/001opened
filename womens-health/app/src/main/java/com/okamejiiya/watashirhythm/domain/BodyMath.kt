package com.okamejiiya.watashirhythm.domain

import kotlin.math.roundToInt

/** Weight, BMI and goal rules (spec 4.2). */
object BodyMath {
    const val LOW_BMI = 18.5
    /** WHO "severe thinness": goals below this can never be set, even with consent. */
    const val FLOOR_BMI = 16.0

    fun bmi(weightKg: Double, heightCm: Double): Double {
        val m = heightCm / 100.0
        return weightKg / (m * m)
    }

    fun weightForBmi(bmi: Double, heightCm: Double): Double {
        val m = heightCm / 100.0
        return bmi * m * m
    }

    fun round1(x: Double): Double = (x * 10).roundToInt() / 10.0

    enum class GoalCheck {
        OK,
        /** Below BMI 18.5: allowed only after the "not recommended / own responsibility" checkbox. */
        NEEDS_CONSENT,
        /** Below BMI 16: never allowed. */
        BLOCKED_FLOOR,
        /** Under 18: low-weight goals are not allowed. */
        BLOCKED_MINOR,
        /** Trying to conceive, pregnant or breastfeeding: low-weight goals are not allowed. */
        BLOCKED_MODE,
        /** Height is needed to judge the goal. */
        NEED_HEIGHT,
    }

    fun checkGoal(goalKg: Double, heightCm: Double?, age: Int?, mode: Mode): GoalCheck {
        if (heightCm == null || heightCm <= 0) return GoalCheck.NEED_HEIGHT
        val b = bmi(goalKg, heightCm)
        if (b >= LOW_BMI) return GoalCheck.OK
        if (b < FLOOR_BMI) return GoalCheck.BLOCKED_FLOOR
        if (age != null && age < 18) return GoalCheck.BLOCKED_MINOR
        if (mode == Mode.TTC || mode == Mode.PREGNANT || mode == Mode.POSTPARTUM) return GoalCheck.BLOCKED_MODE
        return GoalCheck.NEEDS_CONSENT
    }

    /** True when the saved goal is a low-weight goal (stricter pace, monthly re-confirmation). */
    fun isLowGoal(goalKg: Double?, heightCm: Double?): Boolean =
        goalKg != null && heightCm != null && heightCm > 0 && bmi(goalKg, heightCm) < LOW_BMI

    /** The consent for a low-weight goal is asked again every 30 days. */
    fun consentExpired(consentAtMillis: Long?, nowMillis: Long): Boolean =
        consentAtMillis == null || nowMillis - consentAtMillis > 30L * 24 * 60 * 60 * 1000

    /** Safe weekly loss: 1 % of body weight per week normally, 0.5 % with a low-weight goal. */
    fun maxWeeklyLossKg(currentKg: Double, lowGoal: Boolean): Double = currentKg * if (lowGoal) 0.005 else 0.01

    /** Fastest safe number of weeks to reach the goal (0 when already there). */
    fun weeksToGoal(currentKg: Double, goalKg: Double, lowGoal: Boolean): Int {
        if (currentKg <= goalKg) return 0
        var w = currentKg
        var weeks = 0
        while (w > goalKg && weeks < 520) {
            w -= maxWeeklyLossKg(w, lowGoal)
            weeks++
        }
        return weeks
    }

    /** 7-day trailing moving average of logged weights, one point per logged day. */
    fun movingAverage(points: List<Pair<Long, Double>>, window: Int = 7): List<Pair<Long, Double>> {
        val sorted = points.sortedBy { it.first }
        return sorted.map { (day, _) ->
            val inWindow = sorted.filter { it.first in (day - window + 1)..day }
            day to inWindow.map { it.second }.average()
        }
    }

    /** Recommended total weight gain in pregnancy by pre-pregnancy BMI (Japan Society of Obstetrics and Gynecology, 2021). */
    fun pregnancyGainRangeKg(prePregnancyBmi: Double): Pair<Double, Double>? = when {
        prePregnancyBmi < 18.5 -> 12.0 to 15.0
        prePregnancyBmi < 25.0 -> 10.0 to 13.0
        prePregnancyBmi < 30.0 -> 7.0 to 10.0
        else -> null // individual advice; about 5 kg as an upper guide
    }
}

/** Pregnancy dates (spec 3.5). */
object PregnancyMath {
    /** Naegele's rule (LMP + 280 days), corrected for cycles that are not 28 days long. */
    fun dueDate(lmp: Long, meanCycle: Double): Long = lmp + 280 + (meanCycle.roundToInt() - 28).coerceIn(-7, 14)

    /** Gestational age in completed weeks and days, counted back from the due date. */
    fun weeksAndDays(dueDate: Long, today: Long): Pair<Int, Int> {
        val daysPregnant = (280 - (dueDate - today)).toInt().coerceAtLeast(0)
        return daysPregnant / 7 to daysPregnant % 7
    }
}

fun ageOn(birthYear: Int?, year: Int): Int? = birthYear?.let { year - it }

/** Age that is never higher than the real one (birthday may not have come yet this year). Used for the under-18 rule. */
fun minAgeOn(birthYear: Int?, year: Int): Int? = birthYear?.let { year - it - 1 }
