package app.daytess.android

import app.daytess.ui.l
import app.daytess.ui.R as UiR

import app.daytess.api.*
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Random
import kotlin.math.*

/** Synthetic readings are generated per local date and never written to Gadgetbridge. */
internal fun demoHistory(through: LocalDate, travelEnd: LocalDate? = null,
                         now: ZonedDateTime = ZonedDateTime.now()): List<BandDay> {
    val today = now.toLocalDate()
    return (6 downTo 0).map { through.minusDays(it.toLong()) }
        .filter { it in today.minusYears(2).withDayOfYear(1)..today }
        .filterNot { it < today.minusDays(96) && ((it.monthValue == 2 && it.dayOfMonth == 17) || (it.monthValue == 9 && it.dayOfMonth == 4)) }
        .map { date ->
            val travelIndex = travelEnd?.let { java.time.temporal.ChronoUnit.DAYS.between(it.minusDays(4), date).toInt() }
                ?.takeIf { it in 0..4 }
            val travelSteps = travelIndex?.let { listOf(16240L, 22810L, 18450L, 25370L, 20680L)[it] }
            val travelSleep = travelIndex?.let { listOf(452L, 401L, 368L, 438L, 390L)[it] }
            val travelPulse = travelIndex?.let { listOf(61, 63, 65, 64, 62)[it] }
            val wellnessIndex = travelEnd?.let { java.time.temporal.ChronoUnit.DAYS.between(it.minusDays(11), date).toInt() }
                ?.takeIf { it in 0..6 }
            val random = Random(date.toEpochDay())
            // A stable, non-weekday signal gives the demo enough comparable history
            // to show sleep/activity and activity/stress associations through the real analysis.
            val activityLevel = Random(date.toEpochDay() * 1_000_003L + 17).nextInt(89)
            val start = date.atStartOfDay(now.zone)
            val end = if (date == today) now else date.plusDays(1).atStartOfDay(now.zone)
            val steps = mutableListOf<StepInterval>()
            val pulse = mutableListOf<Pulse>()
            val oxygen = mutableListOf<Measurement>()
            val stress = mutableListOf<Measurement>()
            val exercise = date.dayOfWeek.value in listOf(2, 4, 6)
            val exerciseStart = date.atTime(8, 0).atZone(now.zone)
            val exerciseEnd = exerciseStart.plusMinutes(32)
            var cursor = start
            while (cursor.isBefore(end)) {
                val stamp = cursor.toEpochSecond()
                val running = exercise && !cursor.isBefore(exerciseStart) && cursor.isBefore(exerciseEnd)
                val count = when {
                    running -> 640 + random.nextInt(140)
                    cursor.hour in listOf(8, 12, 17, 18) -> 65 + random.nextInt(110)
                    cursor.hour in 7..21 -> random.nextInt(43)
                    else -> 0
                }
                steps += StepInterval(stamp, count)
                val bpm = when {
                    running -> 125 + random.nextInt(28)
                    cursor.hour < 7 -> (travelPulse?.minus(4) ?: 51) + random.nextInt(10)
                    else -> 62 + count / 10 + random.nextInt(13)
                }
                pulse += Pulse(stamp, bpm)
                if (cursor.minute == 0) oxygen += Measurement(stamp, 96 + random.nextInt(4))
                if (cursor.minute % 15 == 0) stress += Measurement(stamp, if (cursor.hour < 7) 14 + random.nextInt(10)
                    else if (travelIndex != null || wellnessIndex != null) 22 + random.nextInt(29) +
                        if (wellnessIndex != null && wellnessIndex >= 2) 20 else 0
                    else 66 - activityLevel / 2 + random.nextInt(7) - 3)
                cursor = cursor.plusMinutes(5)
            }
            val sleepRandom = Random(date.toEpochDay() * 31)
            val wake = date.atTime(6, 40).atZone(now.zone).plusMinutes(sleepRandom.nextInt(51).toLong())
            val archival = date < today.minusDays(96)
            val archiveSleep = if (archival) (450 + 25 * cos((date.monthValue - 1) * PI / 6) + sleepRandom.nextInt(61) - 30).roundToLong() else null
            val asleep = travelSleep ?: archiveSleep ?: wellnessIndex?.let { listOf(452L, 401L, 398L, 405L, 410L, 402L, 420L)[it] }
                ?: (408L + activityLevel)
            val deep = asleep / 5
            val rem = asleep / 4
            val sleepStages = mutableListOf<StageInterval>()
            var stageCursor = wake.minusMinutes(asleep + 9).toInstant().toEpochMilli()
            fun portion(total: Long, index: Int, pieces: Int) = total * (index + 1) / pieces - total * index / pieces
            fun phase(kind: SleepPhase, minutes: Long) {
                if (minutes <= 0) return
                val until = stageCursor + minutes * 60_000
                sleepStages += StageInterval(stageCursor, until, kind == SleepPhase.AWAKE, kind)
                stageCursor = until
            }
            repeat(4) { cycle ->
                phase(SleepPhase.LIGHT, portion(asleep - deep - rem, cycle * 2, 8))
                phase(SleepPhase.DEEP, portion(deep, cycle, 4))
                phase(SleepPhase.LIGHT, portion(asleep - deep - rem, cycle * 2 + 1, 8))
                phase(SleepPhase.REM, portion(rem, cycle, 4))
                phase(SleepPhase.AWAKE, portion(9, cycle, 4))
            }
            val nights = if (wake.isAfter(end)) emptyList() else listOf(Night(
                wake.minusMinutes(asleep + 9).toInstant().toEpochMilli(), wake.toInstant().toEpochMilli(),
                asleep, asleep - deep - rem, deep, rem, 9, sleepStages))
            val workouts = if (exercise && !exerciseEnd.isAfter(end)) listOf(Workout(
                exerciseStart.toInstant().toEpochMilli(), exerciseEnd.toInstant().toEpochMilli(),
                l(UiR.string.daytess_running), 4600.0, 290, pulse.filter { it.epochSeconds in exerciseStart.toEpochSecond() until exerciseEnd.toEpochSecond() }
                    .map { it.bpm }.average().toInt())) else emptyList()
            val originalHours = hourlySteps(steps, now.zone)
            val originalTotal = originalHours.sumOf { it.steps.toLong() }
            val archiveSteps = if (!archival) null else when {
                date.monthValue == 6 && date.dayOfMonth == 21 -> 42680L
                date.monthValue == 8 && date.dayOfMonth in 7..16 -> (22800 + random.nextInt(7000)).toLong()
                else -> (originalTotal * (.85 + .48 * sin((date.monthValue - 3) * PI / 6)) * (.9 + random.nextDouble() * .2)).roundToLong()
            }
            val targetSteps = travelSteps ?: archiveSteps ?: if (date < today) 4500L + activityLevel * 110 else null
            val hours = if (targetSteps != null && originalTotal > 0) {
                val scaled = originalHours.map { it.copy(steps = (it.steps.toLong() * targetSteps / originalTotal).toInt()) }.toMutableList()
                val last = scaled.indexOfLast { it.steps > 0 }
                if (last >= 0) scaled[last] = scaled[last].copy(steps = scaled[last].steps + (targetSteps - scaled.sumOf { it.steps.toLong() }).toInt())
                scaled
            } else originalHours
            val total = hours.sumOf { it.steps.toLong() }
            fun vitalityParts(on: LocalDate): List<Int> {
                val onTrip = travelEnd?.let { on in it.minusDays(4)..it } == true
                return listOf(if (onTrip) 8 else 3, if (onTrip) 12 else 5, if (on.dayOfWeek.value in listOf(2, 4, 6)) 12 else 2)
            }
            val vitality = vitalityParts(date)
            BandDay(date, total, hours, nights, pulse, kcal = (total * .043).toInt(),
                distanceKm = total * .00073, standing = hours.count { it.steps >= 100 },
                oxygen = oxygen, stress = stress, workouts = workouts, zoneId = now.zone.id,
                vitality = Vitality((0L..6L).sumOf { vitalityParts(date.minusDays(it)).sum() }, vitality[0], vitality[1], vitality[2]))
        }
}
