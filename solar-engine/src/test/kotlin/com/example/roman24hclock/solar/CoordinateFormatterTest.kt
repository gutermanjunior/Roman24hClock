package com.example.roman24hclock.solar

import org.junit.Assert.assertEquals
import org.junit.Test

class CoordinateFormatterTest {

    @Test
    fun testSaoPaulo_SouthWest() {
        val coords = Coordinates(-23.584001, -46.642150)
        val formatted = CoordinateFormatter.format(coords)
        // Lat: 23 * 60 + 35.04 -> 1415 -> 23° 35'
        // Lon: 46 * 60 + 38.52 -> 2799 -> 46° 39'
        assertEquals("23\u00B0 35\u2032 S", formatted.latitudeText)
        assertEquals("46\u00B0 39\u2032 W", formatted.longitudeText)
    }

    @Test
    fun testTromso_NorthEast() {
        val coords = Coordinates(69.6492, 18.9553)
        val formatted = CoordinateFormatter.format(coords)
        // Lat: 69 * 60 + 38.952 -> 4179 -> 69° 39'
        // Lon: 18 * 60 + 57.318 -> 1137 -> 18° 57'
        assertEquals("69\u00B0 39\u2032 N", formatted.latitudeText)
        assertEquals("18\u00B0 57\u2032 E", formatted.longitudeText)
    }

    @Test
    fun testNewYork_NorthWest() {
        val coords = Coordinates(40.7128, -74.0060)
        val formatted = CoordinateFormatter.format(coords)
        // Lat: 40 * 60 + 42.768 -> 2443 -> 40° 43'
        // Lon: 74 * 60 + 0.36 -> 4440 -> 74° 00'
        assertEquals("40\u00B0 43\u2032 N", formatted.latitudeText)
        assertEquals("74\u00B0 00\u2032 W", formatted.longitudeText)
    }

    @Test
    fun testSydney_SouthEast() {
        val coords = Coordinates(-33.8688, 151.2093)
        val formatted = CoordinateFormatter.format(coords)
        // Lat: 33 * 60 + 52.128 -> 2032 -> 33° 52'
        // Lon: 151 * 60 + 12.558 -> 9073 -> 151° 13'
        assertEquals("33\u00B0 52\u2032 S", formatted.latitudeText)
        assertEquals("151\u00B0 13\u2032 E", formatted.longitudeText)
    }

    @Test
    fun testOrigin() {
        val coords = Coordinates(0.0, 0.0)
        val formatted = CoordinateFormatter.format(coords)
        assertEquals("0\u00B0 00\u2032 N", formatted.latitudeText)
        assertEquals("0\u00B0 00\u2032 E", formatted.longitudeText)
    }

    @Test
    fun testRoundingEdgeCase_Prevents60Minutes() {
        val coords = Coordinates(-23.999, -46.999)
        val formatted = CoordinateFormatter.format(coords)
        // Lat: 23.999 * 60 = 1439.94 -> rounds to 1440 minutes -> 1440 / 60 = 24°, 1440 % 60 = 0'
        assertEquals("24\u00B0 00\u2032 S", formatted.latitudeText)
        assertEquals("47\u00B0 00\u2032 W", formatted.longitudeText)
    }
}
