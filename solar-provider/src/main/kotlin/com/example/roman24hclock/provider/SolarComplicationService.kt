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
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.example.roman24hclock.solar.CoordinateFormatter
import com.example.roman24hclock.solar.Coordinates
import com.example.roman24hclock.solar.SolarCalculator
import com.example.roman24hclock.solar.SolarUnavailableReason
import com.example.roman24hclock.solar.SolarState
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SolarComplicationService : SuspendingComplicationDataSourceService() {

    private val locationRepository by lazy { LocationRepository.getInstance(applicationContext) }
    private val timeFormatter = DateTimeFormatter.ofPattern("H:mm")

    private var cachedSolar: Pair<SolarCacheKey, SolarState>? = null

    @Synchronized
    private fun solarState(coordinates: Coordinates): SolarState {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val key = SolarCacheKey(bucketCoordinates(coordinates), today, zone)
        cachedSolar?.let { if (it.first == key) return it.second }
        val state = SolarCalculator.calculate(coordinates, today, zone)
        cachedSolar = key to state
        return state
    }

    private fun text(id: Int) = PlainComplicationText.Builder(getString(id)).build()

    private fun refreshAction(): PendingIntent = PendingIntent.getBroadcast(
        this, 1002, Intent(this, LocationRefreshReceiver::class.java)
            .setAction(LocationRefreshReceiver.ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun coordinateData(coordinates: Coordinates?, busy: Boolean): ComplicationData {
        val position = coordinates?.let { CoordinateFormatter.format(it) }
        val title = when {
            busy -> text(R.string.location_label)
            position == null -> text(R.string.location_tap)
            else -> PlainComplicationText.Builder(position.latitudeText).build()
        }
        val body = when {
            busy -> text(R.string.location_progress)
            position == null -> text(R.string.location_retry)
            else -> PlainComplicationText.Builder(position.longitudeText).build()
        }
        return LongTextComplicationData.Builder(
            text = body,
            contentDescription = text(if (busy) R.string.location_busy else R.string.location_refresh)
        ).setTitle(title).setTapAction(refreshAction()).build()
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val type = request.complicationType
        // Slot 3 overlaps slot 2. Only one should supply actionable content at any time.
        if (type == ComplicationType.SHORT_TEXT) {
            if (locationRepository.hasLocationPermission() && locationRepository.hasBackgroundLocationPermission()) {
                return NoDataComplicationData()
            }
            return ShortTextComplicationData.Builder(
                text = text(R.string.location_setup),
                contentDescription = text(R.string.location_setup_desc)
            ).setTapAction(createPermissionTapAction()).build()
        }
        if (type != ComplicationType.RANGED_VALUE && type != ComplicationType.LONG_TEXT) {
            return NoDataComplicationData()
        }
        if (!locationRepository.hasLocationPermission()) return NoDataComplicationData()
        if (type == ComplicationType.LONG_TEXT && !locationRepository.hasBackgroundLocationPermission()) {
            // The explicit CONFIG. pill in slot 3 is the only action here.
            return NoDataComplicationData()
        }
        val coordinates = locationRepository.getLocation()
        if (!locationRepository.hasLocationPermission()) return NoDataComplicationData()
        if (type == ComplicationType.LONG_TEXT) {
            return coordinateData(coordinates, locationRepository.gate.refreshing())
        }
        // Slot 1 is passive even while the manual request is pending.
        return coordinates?.let { mapSolarStateToComplicationData(solarState(it)) }
            ?: NoDataComplicationData()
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
        val latBucket = Math.round(coords.latitude * RefreshGate.BUCKET_SCALE)
        val lonBucket = Math.round(coords.longitude * RefreshGate.BUCKET_SCALE)
        return "$latBucket,$lonBucket"
    }

    private fun mapSolarStateToComplicationData(state: SolarState): ComplicationData {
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
                    .build()
            }

            is SolarState.Unavailable -> {
                buildUnavailableData(state.reason)
            }
        }
    }

    private fun buildUnavailableData(reason: SolarUnavailableReason): ComplicationData {
        Log.w(TAG, "Solar data unavailable: reason=$reason")
        // Permission prompts belong exclusively to slot 3.
        // Slot 1 is a passive, full-screen visual layer and must never be tappable.
        return NoDataComplicationData()
    }

    private fun createPermissionTapAction(): PendingIntent {
        val intent = Intent(this, PermissionActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(
            this,
            PERMISSION_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private data class SolarCacheKey(
        val coordinatesBucket: String,
        val date: LocalDate,
        val zoneId: ZoneId
    )

    companion object {
        private const val TAG = "SolarComplication"
        private const val PERMISSION_REQUEST_CODE = 1003
    }
}
