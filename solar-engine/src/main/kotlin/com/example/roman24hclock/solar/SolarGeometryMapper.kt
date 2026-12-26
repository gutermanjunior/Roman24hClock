package com.example.roman24hclock.solar

import java.time.LocalTime

object SolarGeometryMapper {
    /**
     * Calculates the dial angle in degrees for a given time of day according to convention ER_R24_001:
     * theta(m) = ((m / 4.0) + 180.0) mod 360.0
     * 00:00 -> 180° (bottom, XXIV)
     * 06:00 -> 270° (left, VI)
     * 12:00 -> 0°   (top, XII)
     * 18:00 -> 90°  (right, XVIII)
     */
    fun timeToAngleDeg(time: LocalTime): Float {
        val minutesSinceMidnight = time.hour * 60.0 + time.minute + time.second / 60.0 + time.nano / 60_000_000_000.0
        val rawAngle = (minutesSinceMidnight / 4.0 + 180.0) % 360.0
        return rawAngle.toFloat()
    }

    /**
     * Maps sunrise and sunset times to a [SolarGeometry] instance.
     * Sets nightStartAngleDeg = sunsetAngleDeg and nightEndAngleDeg = sunriseAngleDeg,
     * normalizing nightEndAngleDeg += 360f if nightEndAngleDeg < nightStartAngleDeg,
     * guaranteeing nightStartAngleDeg <= nightEndAngleDeg.
     */
    fun mapToGeometry(sunriseTime: LocalTime, sunsetTime: LocalTime): SolarGeometry {
        val sunriseAngle = timeToAngleDeg(sunriseTime)
        val sunsetAngle = timeToAngleDeg(sunsetTime)
        val nightStart = sunsetAngle
        var nightEnd = sunriseAngle
        if (nightEnd < nightStart) {
            nightEnd += 360f
        }
        return SolarGeometry(
            sunriseAngleDeg = sunriseAngle,
            sunsetAngleDeg = sunsetAngle,
            nightStartAngleDeg = nightStart,
            nightEndAngleDeg = nightEnd
        )
    }
}
