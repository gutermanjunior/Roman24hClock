package com.example.roman24hclock.solar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class SolarCalculatorTest {

    @Test
    fun testAngularConvention() {
        assertEquals(180f, SolarGeometryMapper.timeToAngleDeg(LocalTime.of(0, 0)), 0.01f)
        assertEquals(270f, SolarGeometryMapper.timeToAngleDeg(LocalTime.of(6, 0)), 0.01f)
        assertEquals(0f, SolarGeometryMapper.timeToAngleDeg(LocalTime.of(12, 0)), 0.01f)
        assertEquals(90f, SolarGeometryMapper.timeToAngleDeg(LocalTime.of(18, 0)), 0.01f)
    }

    @Test
    fun testNightAngleInvariant() {
        val geometry = SolarGeometryMapper.mapToGeometry(LocalTime.of(6, 0), LocalTime.of(18, 0))
        assertTrue("nightStartAngleDeg <= nightEndAngleDeg", geometry.nightStartAngleDeg <= geometry.nightEndAngleDeg)

        val geometryLate = SolarGeometryMapper.mapToGeometry(LocalTime.of(0, 30), LocalTime.of(1, 0))
        assertTrue("nightStartAngleDeg <= nightEndAngleDeg when crossing midnight", geometryLate.nightStartAngleDeg <= geometryLate.nightEndAngleDeg)
    }

    @Test
    fun testSaoPauloDec25() {
        val spCoords = Coordinates(-23.584001, -46.642150)
        val zoneId = ZoneId.of("America/Sao_Paulo")
        val state = SolarCalculator.calculate(spCoords, LocalDate.of(2026, 12, 25), zoneId)

        assertTrue(state is SolarState.Normal)
        val normal = state as SolarState.Normal

        val sunrise = normal.sunrise.toLocalTime()
        val sunset = normal.sunset.toLocalTime()

        // ~05:20 BRT sunrise (+/- 2 min tolerance: 05:19..05:21)
        assertEquals(5, sunrise.hour)
        assertTrue("Sunrise minute in 19..21 (actual=${sunrise.minute})", sunrise.minute in 19..21)

        // ~18:55 BRT sunset (+/- 2 min tolerance: 18:53..18:56)
        assertEquals(18, sunset.hour)
        assertTrue("Sunset minute in 53..56 (actual=${sunset.minute})", sunset.minute in 53..56)
    }

    @Test
    fun testSaoPauloJun21() {
        val spCoords = Coordinates(-23.584001, -46.642150)
        val zoneId = ZoneId.of("America/Sao_Paulo")
        val state = SolarCalculator.calculate(spCoords, LocalDate.of(2026, 6, 21), zoneId)

        assertTrue(state is SolarState.Normal)
        val normal = state as SolarState.Normal

        val sunrise = normal.sunrise.toLocalTime()
        val sunset = normal.sunset.toLocalTime()

        // ~06:48 BRT sunrise (+/- 2 min tolerance: 06:47..06:49)
        assertEquals(6, sunrise.hour)
        assertTrue("Sunrise minute in 47..49 (actual=${sunrise.minute})", sunrise.minute in 47..49)

        // ~17:28 BRT sunset (+/- 2 min tolerance: 17:27..17:29)
        assertEquals(17, sunset.hour)
        assertTrue("Sunset minute in 27..29 (actual=${sunset.minute})", sunset.minute in 27..29)
    }

    @Test
    fun testOsloDec25() {
        val osloCoords = Coordinates(59.9139, 10.7522)
        val zoneId = ZoneId.of("Europe/Oslo")
        val state = SolarCalculator.calculate(osloCoords, LocalDate.of(2026, 12, 25), zoneId)

        assertTrue(state is SolarState.Normal)
        val normal = state as SolarState.Normal

        val sunrise = normal.sunrise.toLocalTime()
        val sunset = normal.sunset.toLocalTime()

        // ~09:19 CET sunrise (+/- 2 min tolerance: 09:18..09:21)
        assertEquals(9, sunrise.hour)
        assertTrue("Sunrise minute in 18..21 (actual=${sunrise.minute})", sunrise.minute in 18..21)

        // ~15:14 CET sunset (+/- 2 min tolerance: 15:13..15:16)
        assertEquals(15, sunset.hour)
        assertTrue("Sunset minute in 13..16 (actual=${sunset.minute})", sunset.minute in 13..16)
    }

    @Test
    fun testOsloDstTransition() {
        val osloCoords = Coordinates(59.9139, 10.7522)
        val zoneId = ZoneId.of("Europe/Oslo")

        // 2026-03-28 is CET (UTC+1), DST shift occurs on Sunday 2026-03-29 to CEST (UTC+2)
        val stateBefore = SolarCalculator.calculate(osloCoords, LocalDate.of(2026, 3, 28), zoneId)
        val stateAfter = SolarCalculator.calculate(osloCoords, LocalDate.of(2026, 3, 30), zoneId)

        assertTrue(stateBefore is SolarState.Normal)
        assertTrue(stateAfter is SolarState.Normal)

        val before = stateBefore as SolarState.Normal
        val after = stateAfter as SolarState.Normal

        // Civil time sunrise jumps by 1 hour (from ~05:59 CET to ~06:56 CEST)
        val sunriseHourDiff = after.sunrise.hour - before.sunrise.hour
        assertEquals("Sunrise civil hour jumps by 1 hour due to DST", 1, sunriseHourDiff) // Both are 6h, but minutes jump from ~05 to ~59!

        // Let's verify minute jump: March 28 is ~06:05 CET, March 30 is ~06:59 CEST (~54 min jump)
        val civilSunriseMinutesBefore = before.sunrise.hour * 60 + before.sunrise.minute
        val civilSunriseMinutesAfter = after.sunrise.hour * 60 + after.sunrise.minute
        val sunriseJumpMinutes = civilSunriseMinutesAfter - civilSunriseMinutesBefore
        assertTrue("Civil sunrise time jumps by ~54 minutes across DST transition", sunriseJumpMinutes in 50..60)

        // Daylight duration increases smoothly by ~9 minutes over 2 days without DST disruption
        val daylightDiff = after.daylightMinutes - before.daylightMinutes
        assertTrue("Daylight duration increases smoothly over 2 days (actual=$daylightDiff)", daylightDiff in 6..12)
    }

    @Test
    fun testTromsoPolarNightAndDay() {
        val tromsoCoords = Coordinates(69.6492, 18.9553)
        val zoneId = ZoneId.of("Europe/Oslo")

        // 25/12/2026 -> PolarNight
        val winterState = SolarCalculator.calculate(tromsoCoords, LocalDate.of(2026, 12, 25), zoneId)
        assertTrue("Tromso on Dec 25 must be PolarNight", winterState is SolarState.PolarNight)

        // 21/06/2026 -> PolarDay
        val summerState = SolarCalculator.calculate(tromsoCoords, LocalDate.of(2026, 6, 21), zoneId)
        assertTrue("Tromso on Jun 21 must be PolarDay", summerState is SolarState.PolarDay)
    }
}
