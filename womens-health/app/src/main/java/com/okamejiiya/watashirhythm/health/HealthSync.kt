package com.okamejiiya.watashirhythm.health

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.BasalBodyTemperatureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.CervicalMucusRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.IntermenstrualBleedingRecord
import androidx.health.connect.client.records.MenstruationFlowRecord
import androidx.health.connect.client.records.MenstruationPeriodRecord
import androidx.health.connect.client.records.OvulationTestRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SexualActivityRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import androidx.health.connect.client.units.Temperature
import com.okamejiiya.watashirhythm.domain.AppState
import com.okamejiiya.watashirhythm.domain.DayLog
import com.okamejiiya.watashirhythm.domain.Flow
import com.okamejiiya.watashirhythm.domain.LhResult
import com.okamejiiya.watashirhythm.domain.Mucus
import com.okamejiiya.watashirhythm.domain.Period
import com.okamejiiya.watashirhythm.domain.PeriodOps
import com.okamejiiya.watashirhythm.domain.SexLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.reflect.KClass

/**
 * Two-way sync with Health Connect. Records we write carry a clientRecordId per type and day, so writing again
 * updates instead of duplicating. When importing, records written by this app are skipped, and imported values
 * only fill fields the user has not entered herself.
 */
class HealthSync(private val context: Context) {

    enum class Availability { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

    fun availability(): Availability = when (HealthConnectClient.getSdkStatus(context)) {
        HealthConnectClient.SDK_AVAILABLE -> Availability.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Availability.NEEDS_UPDATE
        else -> Availability.UNAVAILABLE
    }

    private val client: HealthConnectClient by lazy { HealthConnectClient.getOrCreate(context) }

    suspend fun granted(): Set<String> = runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    private fun zone(): ZoneId = ZoneId.systemDefault()
    private fun at(day: Long, hour: Int = 7): Instant = LocalDate.ofEpochDay(day).atTime(LocalTime.of(hour, 0)).atZone(zone()).toInstant()
    private fun dayOf(i: Instant): Long = i.atZone(zone()).toLocalDate().toEpochDay()
    private fun offset(i: Instant) = zone().rules.getOffset(i)
    private fun meta(id: String) = Metadata.manualEntry(clientRecordId = id, clientRecordVersion = System.currentTimeMillis())

    private fun canWrite(g: Set<String>, t: KClass<out Record>) = HealthPermission.getWritePermission(t) in g
    private fun canRead(g: Set<String>, t: KClass<out Record>) = HealthPermission.getReadPermission(t) in g

    /** Writes (or removes) everything recorded for one day. */
    suspend fun exportDay(log: DayLog) {
        val g = granted()
        val d = log.day
        val t = at(d)
        val o = offset(t)
        suspend fun put(type: KClass<out Record>, key: String, record: Record?) {
            if (!canWrite(g, type)) return
            val id = "wr-$key-$d"
            runCatching {
                if (record != null) client.insertRecords(listOf(record))
                else client.deleteRecords(type, emptyList(), listOf(id))
            }.onFailure { Log.w(TAG, "export $key failed", it) }
        }
        put(WeightRecord::class, "weight", log.weightKg?.let { WeightRecord(time = t, zoneOffset = o, weight = Mass.kilograms(it), metadata = meta("wr-weight-$d")) })
        put(BodyFatRecord::class, "fat", log.bodyFatPct?.let { BodyFatRecord(time = t, zoneOffset = o, percentage = Percentage(it), metadata = meta("wr-fat-$d")) })
        put(BasalBodyTemperatureRecord::class, "bbt", log.bbtC?.let {
            BasalBodyTemperatureRecord(time = t, zoneOffset = o, temperature = Temperature.celsius(it), metadata = meta("wr-bbt-$d"))
        })
        put(MenstruationFlowRecord::class, "flow", flowCode(log.flow)?.let {
            MenstruationFlowRecord(time = t, zoneOffset = o, metadata = meta("wr-flow-$d"), flow = it)
        })
        put(IntermenstrualBleedingRecord::class, "spot", if (log.flow == Flow.SPOTTING) IntermenstrualBleedingRecord(time = t, zoneOffset = o, metadata = meta("wr-spot-$d")) else null)
        put(CervicalMucusRecord::class, "mucus", mucusCode(log.mucus)?.let {
            CervicalMucusRecord(time = t, zoneOffset = o, metadata = meta("wr-mucus-$d"), appearance = it)
        })
        put(OvulationTestRecord::class, "lh", lhCode(log.lh)?.let {
            OvulationTestRecord(time = t, zoneOffset = o, result = it, metadata = meta("wr-lh-$d"))
        })
        put(SexualActivityRecord::class, "sex", when (log.sex) {
            SexLog.NONE -> null
            SexLog.PROTECTED -> SexualActivityRecord(time = t, zoneOffset = o, metadata = meta("wr-sex-$d"), protectionUsed = SexualActivityRecord.PROTECTION_USED_PROTECTED)
            SexLog.UNPROTECTED -> SexualActivityRecord(time = t, zoneOffset = o, metadata = meta("wr-sex-$d"), protectionUsed = SexualActivityRecord.PROTECTION_USED_UNPROTECTED)
        })
    }

    /** Writes the period list of the last ~13 months and removes periods this app wrote earlier that no longer exist. */
    suspend fun exportPeriods(state: AppState, today: Long) {
        val g = granted()
        if (!canWrite(g, MenstruationPeriodRecord::class)) return
        val from = today - 400
        val periods = state.periods.filter { it.start >= from }
        val ids = periods.map { "wr-period-${it.start}" }.toSet()
        runCatching {
            if (canRead(g, MenstruationPeriodRecord::class)) {
                val mine = client.readRecords(ReadRecordsRequest(MenstruationPeriodRecord::class, TimeRangeFilter.after(at(from, 0)))).records
                    .filter { it.metadata.dataOrigin.packageName == context.packageName }
                val stale = mine.mapNotNull { it.metadata.clientRecordId }.filter { it !in ids }
                if (stale.isNotEmpty()) client.deleteRecords(MenstruationPeriodRecord::class, emptyList(), stale)
            }
            val records = periods.map { p ->
                val last = p.lastDay(state.profile.typicalPeriod, today)
                val s = at(p.start, 0)
                val e = at(last + 1, 0)
                MenstruationPeriodRecord(startTime = s, startZoneOffset = offset(s), endTime = e, endZoneOffset = offset(e), metadata = meta("wr-period-${p.start}"))
            }
            if (records.isNotEmpty()) client.insertRecords(records)
        }.onFailure { Log.w(TAG, "export periods failed", it) }
    }

    data class Imported(val state: AppState, val changedDays: Int, val stepsToday: Long?)

    /** Reads other apps' data from the last 120 days and fills in what the user has not entered. */
    suspend fun import(state: AppState, today: Long): Imported {
        val g = granted()
        val range = TimeRangeFilter.after(at(today - 120, 0))
        val logs = state.logs.toMutableMap()
        var periods = state.periods
        var height = state.profile.heightCm
        var changed = 0

        suspend fun <T : Record> read(type: KClass<T>): List<T> =
            if (!canRead(g, type)) emptyList()
            else runCatching { client.readRecords(ReadRecordsRequest(type, range)).records }
                .onFailure { Log.w(TAG, "read ${type.simpleName} failed", it) }.getOrDefault(emptyList())
                .filter { it.metadata.dataOrigin.packageName != context.packageName }

        fun fill(day: Long, change: (DayLog) -> DayLog) {
            val before = logs[day] ?: DayLog(day)
            val after = change(before)
            if (after != before) { logs[day] = after; changed++ }
        }

        read(WeightRecord::class).forEach { r -> fill(dayOf(r.time)) { if (it.weightKg == null) it.copy(weightKg = r.weight.inKilograms) else it } }
        read(BodyFatRecord::class).forEach { r -> fill(dayOf(r.time)) { if (it.bodyFatPct == null) it.copy(bodyFatPct = r.percentage.value) else it } }
        read(BasalBodyTemperatureRecord::class).forEach { r -> fill(dayOf(r.time)) { if (it.bbtC == null) it.copy(bbtC = r.temperature.inCelsius) else it } }
        read(MenstruationFlowRecord::class).forEach { r ->
            val f = when (r.flow) {
                MenstruationFlowRecord.FLOW_LIGHT -> Flow.LIGHT
                MenstruationFlowRecord.FLOW_HEAVY -> Flow.HEAVY
                else -> Flow.MEDIUM
            }
            fill(dayOf(r.time)) { if (it.flow == Flow.NONE) it.copy(flow = f) else it }
        }
        read(IntermenstrualBleedingRecord::class).forEach { r -> fill(dayOf(r.time)) { if (it.flow == Flow.NONE) it.copy(flow = Flow.SPOTTING) else it } }
        read(CervicalMucusRecord::class).forEach { r ->
            val m = when (r.appearance) {
                CervicalMucusRecord.APPEARANCE_DRY -> Mucus.DRY
                CervicalMucusRecord.APPEARANCE_STICKY -> Mucus.STICKY
                CervicalMucusRecord.APPEARANCE_CREAMY -> Mucus.CREAMY
                CervicalMucusRecord.APPEARANCE_WATERY -> Mucus.WATERY
                CervicalMucusRecord.APPEARANCE_EGG_WHITE -> Mucus.EGG_WHITE
                else -> null
            }
            if (m != null) fill(dayOf(r.time)) { if (it.mucus == Mucus.NONE) it.copy(mucus = m) else it }
        }
        read(OvulationTestRecord::class).forEach { r ->
            val l = when (r.result) {
                OvulationTestRecord.RESULT_POSITIVE -> LhResult.POSITIVE
                OvulationTestRecord.RESULT_HIGH -> LhResult.PEAK
                OvulationTestRecord.RESULT_NEGATIVE -> LhResult.NEGATIVE
                else -> null
            }
            if (l != null) fill(dayOf(r.time)) { if (it.lh == LhResult.NONE) it.copy(lh = l) else it }
        }
        read(SexualActivityRecord::class).forEach { r ->
            val s = if (r.protectionUsed == SexualActivityRecord.PROTECTION_USED_PROTECTED) SexLog.PROTECTED else SexLog.UNPROTECTED
            fill(dayOf(r.time)) { if (it.sex == SexLog.NONE) it.copy(sex = s) else it }
        }
        read(MenstruationPeriodRecord::class).forEach { r ->
            val s = dayOf(r.startTime)
            val e = (dayOf(r.endTime) - 1).coerceAtLeast(s)
            val overlaps = periods.any { p -> s <= p.lastDay(state.profile.typicalPeriod, today) + 1 && e >= p.start - 1 }
            if (!overlaps) { periods = PeriodOps.normalize(periods + Period(s, e), state.profile.typicalPeriod, today); changed++ }
        }
        if (height == null) {
            read(HeightRecord::class).maxByOrNull { it.time }?.let { height = it.height.inMeters * 100.0 }
        }
        val steps = if (canRead(g, StepsRecord::class)) runCatching {
            client.aggregate(
                AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(at(today, 0), at(today + 1, 0)))
            )[StepsRecord.COUNT_TOTAL]
        }.getOrNull() else null

        val next = state.copy(
            logs = logs,
            periods = periods,
            profile = state.profile.copy(heightCm = height, lastHealthSync = System.currentTimeMillis()),
        )
        return Imported(next, changed, steps)
    }

    private fun flowCode(f: Flow): Int? = when (f) {
        Flow.LIGHT -> MenstruationFlowRecord.FLOW_LIGHT
        Flow.MEDIUM -> MenstruationFlowRecord.FLOW_MEDIUM
        Flow.HEAVY, Flow.VERY_HEAVY -> MenstruationFlowRecord.FLOW_HEAVY
        else -> null
    }

    private fun mucusCode(m: Mucus): Int? = when (m) {
        Mucus.NONE -> null
        Mucus.DRY -> CervicalMucusRecord.APPEARANCE_DRY
        Mucus.STICKY -> CervicalMucusRecord.APPEARANCE_STICKY
        Mucus.CREAMY -> CervicalMucusRecord.APPEARANCE_CREAMY
        Mucus.WATERY -> CervicalMucusRecord.APPEARANCE_WATERY
        Mucus.EGG_WHITE -> CervicalMucusRecord.APPEARANCE_EGG_WHITE
    }

    private fun lhCode(l: LhResult): Int? = when (l) {
        LhResult.NONE -> null
        LhResult.NEGATIVE -> OvulationTestRecord.RESULT_NEGATIVE
        LhResult.POSITIVE -> OvulationTestRecord.RESULT_POSITIVE
        LhResult.PEAK -> OvulationTestRecord.RESULT_HIGH
    }

    companion object {
        private const val TAG = "HealthSync"

        private val RECORD_TYPES: List<KClass<out Record>> = listOf(
            WeightRecord::class, BodyFatRecord::class, HeightRecord::class, BasalBodyTemperatureRecord::class,
            MenstruationFlowRecord::class, MenstruationPeriodRecord::class, IntermenstrualBleedingRecord::class,
            CervicalMucusRecord::class, OvulationTestRecord::class, SexualActivityRecord::class,
        )

        /** Everything the app asks for. The user may grant only part of it; each type is checked before use. */
        val PERMISSIONS: Set<String> = buildSet {
            RECORD_TYPES.forEach { add(HealthPermission.getReadPermission(it)) }
            RECORD_TYPES.filter { it != HeightRecord::class }.forEach { add(HealthPermission.getWritePermission(it)) }
            add(HealthPermission.getReadPermission(StepsRecord::class))
        }
    }
}
