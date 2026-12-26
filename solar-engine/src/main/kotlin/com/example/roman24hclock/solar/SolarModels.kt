package com.example.roman24hclock.solar

import java.time.LocalDate
import java.time.ZonedDateTime

data class Coordinates(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90 degrees." }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180 degrees." }
    }
}

data class SolarGeometry(
    val sunriseAngleDeg: Float,
    val sunsetAngleDeg: Float,
    val nightStartAngleDeg: Float,
    val nightEndAngleDeg: Float
)

enum class SolarUnavailableReason {
    PERMISSION_DENIED,
    LOCATION_UNAVAILABLE,
    CALCULATION_ERROR
}

sealed interface SolarState {
    /**
     * Standard day with a paired sunrise and sunset inside the civil local window.
     * Note: daylightMinutes is calculated as Duration.between(sunrise, sunset).toMinutes().
     */
    data class Normal(
        val sunrise: ZonedDateTime,
        val sunset: ZonedDateTime,
        val daylightMinutes: Long,
        val geometry: SolarGeometry
    ) : SolarState

    /**
     * Day with a single solar event (only a sunrise or only a sunset) inside the civil local window.
     */
    data class SingleEvent(
        val date: LocalDate,
        val eventTime: ZonedDateTime,
        val isSunrise: Boolean
    ) : SolarState

    data class PolarDay(val date: LocalDate) : SolarState
    data class PolarNight(val date: LocalDate) : SolarState
    data class Unavailable(val reason: SolarUnavailableReason) : SolarState
}
