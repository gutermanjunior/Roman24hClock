package com.example.roman24hclock.solar

import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object SolarCalculator {
    private const val SUN_ALTITUDE_GEOMETRIC_DEG = -0.8333

    /**
     * Calculates [SolarState] for given [coordinates], [date], and [zoneId].
     * Uses standard astronomical sunrise/sunset algorithm with geometric solar center altitude = -0.833°.
     * Explicitly returns [SolarState.PolarDay] or [SolarState.PolarNight] when no sunrise/sunset occurs.
     */
    fun calculate(coordinates: Coordinates, date: LocalDate, zoneId: ZoneId): SolarState {
        try {
            val lat = coordinates.latitude
            val lon = coordinates.longitude

            // Julian Day at 12:00 UTC for the given LocalDate
            val epochDay = date.toEpochDay()
            val jd12 = epochDay + 2440587.5 + 0.5
            val t = (jd12 - 2451545.0) / 36525.0

            // Geometric Mean Longitude of the Sun (degrees)
            var l0 = (280.46646 + t * (36000.76983 + t * 0.0003032)) % 360.0
            if (l0 < 0) l0 += 360.0

            // Geometric Mean Anomaly of the Sun (degrees)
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

            // Mean & Corrected Obliquity of the Ecliptic (degrees)
            val eps0 = 23.439291 - t * (0.013004167 + t * (0.0000001639 - 0.0000005036 * t))
            val eps = eps0 + 0.00256 * cos(omegaRad)
            val epsRad = Math.toRadians(eps)

            // Sun Declination (degrees)
            val sinDec = sin(epsRad) * sin(lambdaRad)
            val decRad = asin(sinDec)

            // Hour Angle H0 calculation (degrees)
            val latRad = Math.toRadians(lat)
            val h0Rad = Math.toRadians(SUN_ALTITUDE_GEOMETRIC_DEG)

            val cosH0 = (sin(h0Rad) - sin(latRad) * sin(decRad)) / (cos(latRad) * cos(decRad))

            // Check polar day / polar night conditions
            if (cosH0 < -1.0) {
                return SolarState.PolarDay(date)
            }
            if (cosH0 > 1.0) {
                return SolarState.PolarNight(date)
            }

            val h0Deg = Math.toDegrees(acos(cosH0))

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

            // Solar Noon UTC in minutes from midnight
            val solarNoonUtcMinutes = 720.0 - (4.0 * lon) - eqTime

            val sunriseUtcMinutes = solarNoonUtcMinutes - (4.0 * h0Deg)
            val sunsetUtcMinutes = solarNoonUtcMinutes + (4.0 * h0Deg)

            val dayStartUtc = date.atStartOfDay(ZoneOffset.UTC)

            val sunriseInstant = dayStartUtc.plusSeconds((sunriseUtcMinutes * 60.0).toLong()).toInstant()
            val sunsetInstant = dayStartUtc.plusSeconds((sunsetUtcMinutes * 60.0).toLong()).toInstant()

            val sunriseZdt = sunriseInstant.atZone(zoneId)
            val sunsetZdt = sunsetInstant.atZone(zoneId)

            val daylightMinutes = Duration.between(sunriseZdt, sunsetZdt).toMinutes()
            val geometry = SolarGeometryMapper.mapToGeometry(sunriseZdt.toLocalTime(), sunsetZdt.toLocalTime())

            return SolarState.Normal(
                sunrise = sunriseZdt,
                sunset = sunsetZdt,
                daylightMinutes = daylightMinutes,
                geometry = geometry
            )
        } catch (_: Exception) {
            return SolarState.Unavailable(SolarUnavailableReason.CALCULATION_ERROR)
        }
    }
}
