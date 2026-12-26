package com.example.roman24hclock.solar

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object SolarCalculator {
    private const val SUN_ALTITUDE_GEOMETRIC_DEG = -0.8333

    /**
     * Calculates [SolarState] for given [coordinates], [date], and [zoneId].
     * Evaluates solar altitude over the local civil window [date.atStartOfDay(zoneId), date.plusDays(1).atStartOfDay(zoneId)).
     * Avoids date leakage across extreme timezones and explicitly handles single-event and polar days.
     */
    fun calculate(coordinates: Coordinates, date: LocalDate, zoneId: ZoneId): SolarState {
        try {
            val windowStart = date.atStartOfDay(zoneId).toInstant()
            val windowEnd = date.plusDays(1).atStartOfDay(zoneId).toInstant()

            // Extended search range (+/- 6 hours) to catch crossings near window boundaries
            val searchStart = windowStart.minusSeconds(6 * 3600L)
            val searchEnd = windowEnd.plusSeconds(6 * 3600L)

            val stepSeconds = 900L // 15-minute grid
            val crossings = mutableListOf<SolarCrossing>()

            var current = searchStart
            var fCurrent = getSolarAltitudeDeg(current, coordinates) - SUN_ALTITUDE_GEOMETRIC_DEG

            while (current.isBefore(searchEnd)) {
                val next = current.plusSeconds(stepSeconds)
                val fNext = getSolarAltitudeDeg(next, coordinates) - SUN_ALTITUDE_GEOMETRIC_DEG

                if (fCurrent * fNext <= 0.0) {
                    // Refine root via bisection down to 1 second precision
                    var low = current.toEpochMilli()
                    var high = next.toEpochMilli()
                    var fLow = fCurrent

                    while (high - low > 1000L) {
                        val mid = (low + high) / 2
                        val midInstant = Instant.ofEpochMilli(mid)
                        val fMid = getSolarAltitudeDeg(midInstant, coordinates) - SUN_ALTITUDE_GEOMETRIC_DEG
                        if (fLow * fMid <= 0.0) {
                            high = mid
                        } else {
                            low = mid
                            fLow = fMid
                        }
                    }

                    val rootEpochMs = (low + high) / 2
                    val rootInstant = Instant.ofEpochMilli(rootEpochMs)
                    val isSunrise = fCurrent < 0.0 || (fCurrent == 0.0 && fNext > 0.0)

                    if (crossings.isEmpty() || abs(crossings.last().instant.toEpochMilli() - rootEpochMs) > 60_000L) {
                        crossings.add(SolarCrossing(rootInstant, isSunrise))
                    }
                }

                current = next
                fCurrent = fNext
            }

            // Filter crossings that fall strictly inside the local civil window [windowStart, windowEnd)
            val windowCrossings = crossings.filter {
                !it.instant.isBefore(windowStart) && it.instant.isBefore(windowEnd)
            }

            val sunrises = windowCrossings.filter { it.isSunrise }
            val sunsets = windowCrossings.filter { !it.isSunrise }

            if (sunrises.isNotEmpty() && sunsets.isNotEmpty()) {
                val sortedCrossings = windowCrossings.sortedBy { it.instant }
                val sunrise = sunrises.first().instant.atZone(zoneId)
                val sunset = sunsets.first().instant.atZone(zoneId)
                val daylightMinutes = calculateIlluminatedMinutes(windowStart, windowEnd, sortedCrossings, coordinates)
                val geometry = SolarGeometryMapper.mapToGeometry(sunrise.toLocalTime(), sunset.toLocalTime())

                return SolarState.Normal(
                    sunrise = sunrise,
                    sunset = sunset,
                    daylightMinutes = daylightMinutes,
                    geometry = geometry
                )
            }

            if (windowCrossings.size == 1) {
                val single = windowCrossings.first()
                return SolarState.SingleEvent(
                    date = date,
                    eventTime = single.instant.atZone(zoneId),
                    isSunrise = single.isSunrise
                )
            }

            // No event in this window -> Check solar altitude at civil noon
            val civilNoonInstant = date.atTime(12, 0).atZone(zoneId).toInstant()
            val altNoon = getSolarAltitudeDeg(civilNoonInstant, coordinates)

            return if (altNoon > SUN_ALTITUDE_GEOMETRIC_DEG) {
                SolarState.PolarDay(date)
            } else {
                SolarState.PolarNight(date)
            }
        } catch (_: Exception) {
            return SolarState.Unavailable(SolarUnavailableReason.CALCULATION_ERROR)
        }
    }

    private fun calculateIlluminatedMinutes(
        windowStart: Instant,
        windowEnd: Instant,
        sortedCrossings: List<SolarCrossing>,
        coordinates: Coordinates
    ): Long {
        var isDay = getSolarAltitudeDeg(windowStart, coordinates) > SUN_ALTITUDE_GEOMETRIC_DEG
        var cursor = windowStart
        var totalIlluminatedMs = 0L

        for (crossing in sortedCrossings) {
            if (isDay) {
                totalIlluminatedMs += Duration.between(cursor, crossing.instant).toMillis()
            }
            cursor = crossing.instant
            isDay = crossing.isSunrise
        }

        if (isDay) {
            totalIlluminatedMs += Duration.between(cursor, windowEnd).toMillis()
        }

        return TimeUnit.MILLISECONDS.toMinutes(totalIlluminatedMs)
    }

    private fun getSolarAltitudeDeg(instant: Instant, coordinates: Coordinates): Double {
        val epochSecond = instant.epochSecond
        val nano = instant.nano
        val jd = 2440587.5 + (epochSecond + nano / 1e9) / 86400.0
        val t = (jd - 2451545.0) / 36525.0

        // Geometric Mean Longitude of Sun (degrees)
        var l0 = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360.0
        if (l0 < 0) l0 += 360.0

        // Geometric Mean Anomaly of Sun (degrees)
        val m = 357.52911 + t * (35999.05029 - 0.0001537 * t)
        val mRad = Math.toRadians(m)

        // Eccentricity of Earth's Orbit
        val e = 0.016708634 - t * (0.000042037 + 0.0000001267 * t)

        // Sun Equation of Center (degrees)
        val c = sin(mRad) * (1.914602 - t * (0.004817 + 0.000014 * t)) +
                sin(2.0 * mRad) * (0.019993 - 0.000101 * t) +
                sin(3.0 * mRad) * 0.000289

        // Sun True Longitude & Apparent Longitude (degrees)
        val sunTrueLong = l0 + c
        val omega = 125.04 - 1934.136 * t
        val omegaRad = Math.toRadians(omega)
        val lambda = sunTrueLong - 0.00569 - 0.00478 * sin(omegaRad)
        val lambdaRad = Math.toRadians(lambda)

        // Mean & Corrected Obliquity of Ecliptic (degrees)
        val eps0 = 23.439291 - t * (0.013004167 + t * (0.0000001639 - 0.0000005036 * t))
        val eps = eps0 + 0.00256 * cos(omegaRad)
        val epsRad = Math.toRadians(eps)

        // Sun Declination (degrees)
        val sinDec = sin(epsRad) * sin(lambdaRad)
        val decRad = asin(sinDec.coerceIn(-1.0, 1.0))

        // Equation of Time (minutes)
        val y = tan(epsRad / 2.0) * tan(epsRad / 2.0)
        val l0Rad = Math.toRadians(l0)
        val eqTime = 4.0 * Math.toDegrees(
            y * sin(2.0 * l0Rad) -
                    2.0 * e * sin(mRad) +
                    4.0 * e * y * sin(mRad) * cos(2.0 * l0Rad) -
                    0.5 * y * y * sin(4.0 * l0Rad) -
                    1.25 * e * e * sin(2.0 * mRad)
        )

        // UTC minutes of day for this instant
        val utcZdt = instant.atZone(ZoneOffset.UTC)
        val utcMinutesOfDay = utcZdt.hour * 60.0 + utcZdt.minute + utcZdt.second / 60.0 + utcZdt.nano / 60_000_000_000.0

        // Solar Noon UTC in minutes
        val solarNoonUtcMinutes = 720.0 - (4.0 * coordinates.longitude) - eqTime

        // Local Hour Angle H (degrees)
        var hDeg = (utcMinutesOfDay - solarNoonUtcMinutes) * 0.25
        hDeg = (hDeg + 180.0) % 360.0
        if (hDeg < 0) hDeg += 360.0
        hDeg -= 180.0
        val hRad = Math.toRadians(hDeg)

        // Altitude alpha (degrees)
        val latRad = Math.toRadians(coordinates.latitude)
        val sinAlt = sin(latRad) * sin(decRad) + cos(latRad) * cos(decRad) * cos(hRad)
        val altRad = asin(sinAlt.coerceIn(-1.0, 1.0))

        return Math.toDegrees(altRad)
    }

    private data class SolarCrossing(val instant: Instant, val isSunrise: Boolean)
}
