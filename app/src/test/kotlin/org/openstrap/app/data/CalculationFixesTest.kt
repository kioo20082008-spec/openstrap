package org.openstrap.app.data

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.openstrap.app.data.db.ActivityMinute
import org.openstrap.app.data.db.AppWorkout
import org.openstrap.app.data.db.HeartRateSample
import org.openstrap.app.data.db.SleepSession
import org.openstrap.app.testing.ZoneRule
import org.openstrap.app.testing.inMemoryDb
import org.openstrap.app.testing.profile
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CalculationFixesTest {
    @get:Rule val zoneRule = ZoneRule(ZoneOffset.UTC)

    private val db = inMemoryDb()
    private val dao = db.healthDao()
    private val day = LocalDate.of(2025, 11, 10)

    @After fun close() = db.close()

    private fun at(d: LocalDate, zone: ZoneId = ZoneOffset.UTC) = Days.start(d, zone)

    @Test fun `an older day's load is not scored as the previous day's`() {
        val loads = listOf(at(day.minusDays(3)) to 10f, at(day.minusDays(2)) to 20f)
        assertEquals(emptyList<Float>(), RecoveryEngine.loadsForReadiness(loads, at(day), ZoneOffset.UTC))
        assertEquals(listOf(10f, 20f), RecoveryEngine.loadsForReadiness(loads, at(day.minusDays(1)), ZoneOffset.UTC))
    }

    @Test fun `a clock change keeps the days before it in the workout's trend`() {
        val zone = ZoneId.of("Europe/London")
        // Clocks go back on 26 October 2025.
        val last = LocalDate.of(2025, 10, 28)
        val loads = listOf(at(last.minusDays(4), zone) + 3600 * 12 to 30f, at(last, zone) + 3600 to 5f)
        assertEquals(listOf(30f, 0f, 0f, 0f, 5f), dailyTotals(loads, last, 5, zone))
    }

    @Test fun `sleep before midnight that ends tomorrow burns as sleep`() = runBlocking {
        val bed = at(day) + 23 * 3600
        dao.insertSleepSessions(listOf(SleepSession(bed, bed + 8 * 3600, DayKey.of(day.plusDays(1)), nap = false)))
        dao.insertActivity((0 until 60).map { ActivityMinute(bed + it * 60L, 0, 0, 1, 55) })
        val e = checkNotNull(RecoveryEngine(dao).calories(day, profile(birthYear = 1990), 60f, 180f, null, ZoneOffset.UTC, bed + 86_400))
        assertEquals(0f, e.activeKcal, 0.01f)
    }

    @Test fun `without the strap's resting HR the nights give it`() = runBlocking {
        val bed = at(day) - 3600
        dao.insertSleepSessions(listOf(SleepSession(bed, bed + 8 * 3600, DayKey.of(day), nap = false)))
        dao.insertHeartRate((0 until 480).map { HeartRateSample(bed + it * 60L, 48) })
        assertEquals(mapOf(at(day) to 48f), RecoveryEngine(dao).nightlyRestingHr(day, ZoneOffset.UTC))
    }

    @Test fun `strength logged on the phone counts towards Habit Age`() = runBlocking {
        val sunday = LocalDate.of(2025, 11, 30)
        // Six weeks of nights and worn days, as much as the early estimate needs.
        for (k in 1..43) {
            val wake = at(sunday.minusDays(k - 1L))
            dao.insertSleepSessions(
                listOf(SleepSession(wake - 3600, wake + 7 * 3600, DayKey.of(sunday.minusDays(k - 1L)), nap = false, lightMinutes = 480)),
            )
            val from = at(sunday.minusDays(k.toLong()))
            dao.insertActivity((0 until 1440).map { ActivityMinute(from + it * 60L, if (it % 3 == 0) 25 else 0, 0, 0, 55 + it % 9) })
        }
        val lift = at(sunday.minusDays(3)) + 18 * 3600
        dao.upsertAppWorkout(AppWorkout(lift, lift + 3600, 52))
        val result = checkNotNull(HealthspanEngine(dao).compute(sunday, profile(birthYear = 1986), ZoneOffset.UTC).result)
        assertTrue(result.terms.first { it.habit == Healthspan.Habit.Strength }.value!! > 0f)
    }
}
