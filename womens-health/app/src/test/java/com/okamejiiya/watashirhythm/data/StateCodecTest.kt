package com.okamejiiya.watashirhythm.data

import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.DayLog
import com.okamejiiya.watashirhythm.domain.Flow
import com.okamejiiya.watashirhythm.domain.HomeCard
import com.okamejiiya.watashirhythm.domain.QuickInput
import com.okamejiiya.watashirhythm.domain.StartTab
import com.okamejiiya.watashirhythm.domain.LhResult
import com.okamejiiya.watashirhythm.domain.Mode
import com.okamejiiya.watashirhythm.domain.Period
import com.okamejiiya.watashirhythm.domain.Profile
import com.okamejiiya.watashirhythm.domain.Symptom
import org.junit.Assert.assertEquals
import org.junit.Test

class StateCodecTest {
    @Test fun roundTrip() {
        val s = AppState(
            Profile(onboarded = true, birthYear = 1995, heightCm = 158.5, typicalCycle = 30, mode = Mode.TTC, goalWeightKg = 50.0, appLock = true,
                fixedCycle = 30, declinedSuggestion = 33, startTab = StartTab.BODY,
                homeCards = listOf(HomeCard.CYCLE, HomeCard.QUICK), quickButtons = listOf(QuickInput.BBT, QuickInput.LH)),
            listOf(Period(100, 104), Period(130, null)),
            mapOf(
                101L to DayLog(101, flow = Flow.HEAVY, symptoms = setOf(Symptom.CRAMPS, Symptom.FATIGUE), mood = 2),
                115L to DayLog(115, bbtC = 36.72, lh = LhResult.PEAK, weightKg = 52.3, pillTaken = false, note = "メモ"),
            ),
        )
        assertEquals(s, StateCodec.decode(StateCodec.encode(s)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOtherFiles() {
        StateCodec.decode("""{"app":"other"}""")
    }
}
