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

/**
 * Contract for unified Slot 2 (LONG_TEXT):
 * - Setup state (missing coarse or background location permission): `title == ""` and
 *   `text == R.string.location_setup` ("CONFIG."), paired with PermissionActivity tapAction.
 * - Operational states (coordinates, busy, retry): `title` is always non-empty, paired with
 *   LocationRefreshReceiver broadcast tapAction.
 */
internal data class Slot2Payload(
    val title: String,
    val text: String,
    val isSetup: Boolean
)

internal fun resolveSlot2Payload(
    hasCoarsePermission: Boolean,
    hasBackgroundPermission: Boolean,
    coordinates: Coordinates?,
    busy: Boolean,
    setupText: String,
    busyTitle: String,
    busyText: String,
    retryTitle: String,
    retryText: String
): Slot2Payload {
    if (!hasCoarsePermission || !hasBackgroundPermission) {
        return Slot2Payload(title = "", text = setupText, isSetup = true)
    }
    if (busy) {
        return Slot2Payload(title = busyTitle, text = busyText, isSetup = false)
    }
    val position = coordinates?.let { CoordinateFormatter.format(it) }
    return if (position == null) {
        Slot2Payload(title = retryTitle, text = retryText, isSetup = false)
    } else {
        Slot2Payload(title = position.latitudeText, text = position.longitudeText, isSetup = false)
    }
}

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

    private fun buildSlot2Complication(
        hasCoarsePermission: Boolean,
        hasBackgroundPermission: Boolean,
        coordinates: Coordinates?,
        busy: Boolean
    ): ComplicationData {
        val payload = resolveSlot2Payload(
            hasCoarsePermission = hasCoarsePermission,
            hasBackgroundPermission = hasBackgroundPermission,
            coordinates = coordinates,
            busy = busy,
            setupText = getString(R.string.location_setup),
            busyTitle = getString(R.string.location_label),
            busyText = getString(R.string.location_progress),
            retryTitle = getString(R.string.location_tap),
            retryText = getString(R.string.location_retry)
        )
        val description = when {
            payload.isSetup -> text(R.string.location_setup_desc)
            busy -> text(R.string.location_busy)
            else -> text(R.string.location_refresh)
        }
        val tapAction = if (payload.isSetup) createPermissionTapAction() else refreshAction()
        return LongTextComplicationData.Builder(
            text = PlainComplicationText.Builder(payload.text).build(),
            contentDescription = description
        )
            .setTitle(PlainComplicationText.Builder(payload.title).build())
            .setTapAction(tapAction)
            .build()
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData {
        val type = request.complicationType
        if (type == ComplicationType.LONG_TEXT) {
            val coarseBefore = locationRepository.hasLocationPermission()
            val bgBefore = locationRepository.hasBackgroundLocationPermission()
            if (!coarseBefore || !bgBefore) {
                return buildSlot2Complication(coarseBefore, bgBefore, coordinates = null, busy = false)
            }
            val coordinates = locationRepository.getLocation()
            val coarseAfter = locationRepository.hasLocationPermission()
            val bgAfter = locationRepository.hasBackgroundLocationPermission()
            return buildSlot2Complication(
                hasCoarsePermission = coarseAfter,
                hasBackgroundPermission = bgAfter,
                coordinates = coordinates,
                busy = locationRepository.gate.refreshing()
            )
        }
        if (type != ComplicationType.RANGED_VALUE) {
            return NoDataComplicationData()
        }
        if (!locationRepository.hasLocationPermission()) return NoDataComplicationData()
        val coordinates = locationRepository.getLocation()
        if (!locationRepository.hasLocationPermission()) return NoDataComplicationData()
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