package com.example.roman24hclock.provider

import com.example.roman24hclock.solar.Coordinates

data class LocationSnapshot(
    val coordinates: Coordinates,
    val accuracyMeters: Float?,
    val providerSource: String,
    val fixEpochMs: Long,
    val elapsedRealtimeNanos: Long,
    val bootCount: Int,
    val readEpochMs: Long
)
