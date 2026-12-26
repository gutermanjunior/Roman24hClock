package com.example.roman24hclock.solar

import kotlin.math.abs
import kotlin.math.round

data class FormattedCoordinates(val latitudeText: String, val longitudeText: String)

object CoordinateFormatter {

    /**
     * Formats latitude and longitude into degrees and arcminutes.
     * Uses precise rounding of total minutes to avoid bugs like "23° 60' S".
     * E.g., Coordinates(-23.584001, -46.642150) -> "24° 00' S", "46° 39' W" (assuming ° and ′ symbols).
     */
    fun format(coordinates: Coordinates): FormattedCoordinates {
        return FormattedCoordinates(
            latitudeText = formatCoordinate(coordinates.latitude, isLatitude = true),
            longitudeText = formatCoordinate(coordinates.longitude, isLatitude = false)
        )
    }

    private fun formatCoordinate(value: Double, isLatitude: Boolean): String {
        val totalMinutes = round(abs(value) * 60.0).toInt()
        val degrees = totalMinutes / 60
        val minutes = totalMinutes % 60

        val hemisphere = if (isLatitude) {
            if (value >= 0.0) "N" else "S"
        } else {
            if (value >= 0.0) "E" else "W"
        }

        return String.format("%d\u00B0 %02d\u2032 %s", degrees, minutes, hemisphere)
    }
}
