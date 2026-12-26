package com.example.roman24hclock.provider

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.LongTextComplicationData
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.example.roman24hclock.solar.CoordinateFormatter
import com.example.roman24hclock.solar.Coordinates
import com.example.roman24hclock.solar.SolarCalculator
import com.example.roman24hclock.solar.SolarState
import com.example.roman24hclock.solar.SolarUnavailableReason
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SolarComplicationService : SuspendingComplicationDataSourceService() {

    private val locationRepository by lazy { LocationRepository.getInstance(applicationContext) }
    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    @Volatile
    private var cachedStateKey: SolarCacheKey? = null

    @Volatile
    private var cachedState: SolarState? = null

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        Log.d(TAG, "onComplicationRequest for instanceId=${request.complicationInstanceId}, type=${request.complicationType}")

        val hasPermission = locationRepository.hasLocationPermission()
        val coordinates = if (hasPermission) locationRepository.getLocation() else null

        if (request.complicationType == ComplicationType.LONG_TEXT) {
            if (!hasPermission || coordinates == null) {
                Log.w(TAG, "type=LONG_TEXT, status=UNAVAILABLE (no permission or no valid coordinates)")
                return NoDataComplicationData() // Silent blank for LONG_TEXT when unavailable
            }

            val formatted = CoordinateFormatter.format(coordinates)
            Log.d(TAG, "type=LONG_TEXT, status=OK")
            val tapIntent = PendingIntent.getActivity(
                this,
                0,
                Intent(this, PermissionActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            return LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder(formatted.longitudeText).build(),
                contentDescription = PlainComplicationText.Builder("Geographic Coordinates").build()
            )
                .setTitle(PlainComplicationText.Builder(formatted.latitudeText).build())
                .setTapAction(tapIntent)
                .build()
        }

        // RANGED_VALUE flow
        if (!hasPermission) {
            Log.w(TAG, "Location permission not granted, returning PERMISSION_DENIED complication")
            return buildUnavailableData(SolarUnavailableReason.PERMISSION_DENIED)
        }

        if (coordinates == null) {
            Log.w(TAG, "Location repository returned null coordinates, returning LOCATION_UNAVAILABLE complication")
            return buildUnavailableData(SolarUnavailableReason.LOCATION_UNAVAILABLE)
        }

        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val bucket = bucketCoordinates(coordinates)
        val key = SolarCacheKey(bucket, today, zone)

        val state = if (cachedStateKey == key && cachedState != null) {
            Log.d(TAG, "Reusing in-memory SolarState: cacheHit=true, date=$today, zone=${zone.id}, stateType=${cachedState!!::class.simpleName}")
            cachedState!!
        } else {
            val calculated = SolarCalculator.calculate(coordinates, today, zone)
            cachedStateKey = key
            cachedState = calculated
            Log.d(TAG, "Calculated new SolarState: cacheHit=false, date=$today, zone=${zone.id}, stateType=${calculated::class.simpleName}")
            calculated
        }

        return mapSolarStateToComplicationData(state)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        val spCoords = Coordinates(-23.584001, -46.642150) // Fixed São Paulo coordinates ONLY for preview data

        if (type == ComplicationType.LONG_TEXT) {
            val formatted = CoordinateFormatter.format(spCoords)
            return LongTextComplicationData.Builder(
                text = PlainComplicationText.Builder(formatted.longitudeText).build(),
                contentDescription = PlainComplicationText.Builder("Geographic Coordinates").build()
            )
                .setTitle(PlainComplicationText.Builder(formatted.latitudeText).build())
                .build()
        }

        if (type != ComplicationType.RANGED_VALUE) {
            return null
        }

        val previewDate = LocalDate.of(2026, 12, 25)
        val state = SolarCalculator.calculate(spCoords, previewDate, ZoneId.of("America/Sao_Paulo"))
        return mapSolarStateToComplicationData(state)
    }

    private fun bucketCoordinates(coords: Coordinates): String {
        val latBucket = Math.round(coords.latitude * 100.0) / 100.0
        val lonBucket = Math.round(coords.longitude * 100.0) / 100.0
        return "$latBucket,$lonBucket"
    }

    private fun mapSolarStateToComplicationData(state: SolarState): ComplicationData {
        val tapIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, PermissionActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return when (state) {
            is SolarState.Normal -> {
                val sunriseStr = state.sunrise.toLocalTime().format(timeFormatter)
                val sunsetStr = state.sunset.toLocalTime().format(timeFormatter)
                val minAngle = state.geometry.nightStartAngleDeg
                val maxAngle = state.geometry.nightEndAngleDeg
                val midValue = (minAngle + maxAngle) / 2f

                RangedValueComplicationData.Builder(
                    value = midValue,
                    min = minAngle,
                    max = maxAngle,
                    contentDescription = PlainComplicationText.Builder("Solar Night Arc").build()
                )
                    .setTitle(PlainComplicationText.Builder(sunriseStr).build())
                    .setText(PlainComplicationText.Builder(sunsetStr).build())
                    .setTapAction(tapIntent)
                    .build()
            }

            is SolarState.SingleEvent -> {
                val timeStr = state.eventTime.toLocalTime().format(timeFormatter)
                val typeStr = if (state.isSunrise) "SR" else "SS"
                RangedValueComplicationData.Builder(
                    value = 0f,
                    min = 0f,
                    max = 360f,
                    contentDescription = PlainComplicationText.Builder("Solar Single Event").build()
                )
                    .setTitle(PlainComplicationText.Builder(timeStr).build())
                    .setText(PlainComplicationText.Builder(typeStr).build())
                    .setTapAction(tapIntent)
                    .build()
            }

            is SolarState.PolarDay -> {
                RangedValueComplicationData.Builder(
                    value = 0f,
                    min = 0f,
                    max = 0.01f,
                    contentDescription = PlainComplicationText.Builder("Polar Day").build()
                )
                    .setTitle(PlainComplicationText.Builder("--:--").build())
                    .setText(PlainComplicationText.Builder("24h").build())
                    .setTapAction(tapIntent)
                    .build()
            }

            is SolarState.PolarNight -> {
                RangedValueComplicationData.Builder(
                    value = 180f,
                    min = 0f,
                    max = 360f,
                    contentDescription = PlainComplicationText.Builder("Polar Night").build()
                )
                    .setTitle(PlainComplicationText.Builder("--:--").build())
                    .setText(PlainComplicationText.Builder("0h").build())
                    .setTapAction(tapIntent)
                    .build()
            }

            is SolarState.Unavailable -> {
                buildUnavailableData(state.reason)
            }
        }
    }

    private fun buildUnavailableData(reason: SolarUnavailableReason): ComplicationData {
        val tapIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, PermissionActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val placeholderData = RangedValueComplicationData.Builder(
            value = 0f,
            min = 0f,
            max = 360f,
            contentDescription = PlainComplicationText.Builder("Solar Unavailable").build()
        )
            .setTitle(PlainComplicationText.Builder("--:--").build())
            .setText(PlainComplicationText.Builder(if (reason == SolarUnavailableReason.PERMISSION_DENIED) "Perm" else "--").build())
            .setTapAction(tapIntent)
            .build()

        return NoDataComplicationData(placeholder = placeholderData)
    }

    private data class SolarCacheKey(
        val coordinatesBucket: String,
        val date: LocalDate,
        val zoneId: ZoneId
    )

    companion object {
        private const val TAG = "SolarComplication"
    }
}
