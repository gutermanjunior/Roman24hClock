package com.example.roman24hclock.provider

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.roman24hclock.solar.Coordinates
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LastLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class LocationRepository private constructor(context: Context) {

    private val applicationContext = context.applicationContext

    private val fusedLocationClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(applicationContext)
    }

    private val sharedPrefs by lazy {
        applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val acquisition = Acquisition()
    internal val gate get() = acquisition.gate
    private val cacheLock = Any()
    @Volatile private var saved: LocationSnapshot? = null
    @Volatile private var loaded = false
    @Volatile private var backoffStep = 0
    @Volatile private var nextAllowedMs = 0L

    private fun cached(): LocationSnapshot? {
        // Cold load on IO only. A running manual cycle always preloads this before notifying WFF.
        if (!loaded) synchronized(cacheLock) {
            if (!loaded) {
                saved = getSavedSnapshot()
                loaded = true
            }
        }
        return saved?.takeIf { LocationPolicyEngine.isValid(it.fixEpochMs, System.currentTimeMillis()) }
    }

    private fun getCachedCoordinates(): Coordinates? =
        if (hasLocationPermission()) cached()?.coordinates else null

    suspend fun getLocation(forceRefresh: Boolean = false): Coordinates? = withContext(Dispatchers.IO) {
        if (!hasLocationPermission()) return@withContext null
        val old = cached()
        // Check manual state and reserve the promise atomically. Never wait for a manual
        // acquisition when Wear requests the arc in response to requestUpdateAll().
        val ticket = synchronized(gate) {
            val now = SystemClock.elapsedRealtime()
            if (!forceRefresh && (gate.refreshing() || gate.renderOnly(now) || now < nextAllowedMs ||
                    (old != null && LocationPolicyEngine.isComfortable(old.fixEpochMs, System.currentTimeMillis())))) {
                null
            } else gate.automatic { CompletableDeferred<FixResult>() }
        } ?: return@withContext getCachedCoordinates()
        val result = acquisition.run(ticket, AUTO_TIMEOUT_MS) {
            cascade(if (forceRefresh) Mode.SETUP else Mode.AUTO)
        }
        if (ticket.owner && (result.origin == Origin.NO_FIX || result.origin == Origin.TIMEOUT)) {
            onAcquisitionFailure()
        }
        getCachedCoordinates()
    }

    internal fun previousFix(): LocationSnapshot? = if (hasLocationPermission()) cached() else null

    internal fun endManual(ticket: Ticket, result: RefreshGate.Event) {
        // Also release an owner that failed during preparation, before entering Acquisition.run.
        if (ticket.owner) {
            ticket.promise.complete(FixResult(Origin.CANCELLED))
            gate.release(ticket.promise)
        }
        gate.finish(ticket.cycle, SystemClock.elapsedRealtime(), result)
    }

    internal fun beginManual(): Ticket = gate.tap(
        SystemClock.elapsedRealtime(), hasLocationPermission() && hasBackgroundLocationPermission()
    ) { CompletableDeferred<FixResult>() }

    internal suspend fun manual(ticket: Ticket, budgetMs: Long): FixResult =
        acquisition.run(ticket, budgetMs) { cascade(Mode.MANUAL) }

    private enum class Mode { AUTO, SETUP, MANUAL }

    @SuppressLint("MissingPermission")
    private suspend fun cascade(mode: Mode): FixResult {
        val manual = mode == Mode.MANUAL
        val active = mode != Mode.AUTO
        val manager = applicationContext.getSystemService(LocationManager::class.java)
        if (!hasLocationPermission() || (manual && !hasBackgroundLocationPermission())) {
            return FixResult(Origin.DENIED)
        }
        if (manual && manager?.isLocationEnabled == false) return FixResult(Origin.DISABLED)
        Log.d(TAG, "acquisition start mode=$mode")
        val start = SystemClock.elapsedRealtimeNanos()
        val lastAge = if (manual) RefreshGate.RECENT_MS else LAST_AGE_MS
        val currentAge = if (active) RefreshGate.CURRENT_AGE_MS else LocationPolicyEngine.CACHE_COMFORTABLE_MS

        suspend fun current(): Location? = withLocationToken { token ->
            val request = CurrentLocationRequest.Builder()
                .setPriority(if (active) Priority.PRIORITY_BALANCED_POWER_ACCURACY else Priority.PRIORITY_LOW_POWER)
                .setGranularity(Granularity.GRANULARITY_COARSE)
                .setMaxUpdateAgeMillis(currentAge)
                .setDurationMillis(if (manual) RefreshGate.ACTIVE_MS else AUTO_ACTIVE_MS)
                .build()
            fusedLocationClient.getCurrentLocation(request, token).await()
        }

        suspend fun last(): Location? {
            val request = LastLocationRequest.Builder()
                .setGranularity(Granularity.GRANULARITY_COARSE)
                .setMaxUpdateAgeMillis(lastAge).build()
            return fusedLocationClient.getLastLocation(request).await()
        }

        val order = if (active) listOf("current", "native", "last") else listOf("last", "native", "current")
        for (source in order) {
            currentCoroutineContext().ensureActive()
            val location = try {
                when (source) {
                    "current" -> current()
                    "native" -> manager?.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
                    else -> last()
                }
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive() // Independently cancelled Task may fall back.
                null
            } catch (e: SecurityException) {
                return FixResult(Origin.DENIED)
            } catch (e: Exception) {
                Log.w(TAG, "source=$source error=${e.javaClass.simpleName}")
                null
            } ?: continue
            currentCoroutineContext().ensureActive()
            if (!hasLocationPermission() || (manual && !hasBackgroundLocationPermission())) {
                return FixResult(Origin.DENIED)
            }
            val now = System.currentTimeMillis()
            val elapsed = location.elapsedRealtimeNanos
            val maxAge = when {
                source == "current" -> currentAge
                source == "native" && !manual -> LocationPolicyEngine.CACHE_MAX_VALIDITY_MS
                else -> lastAge
            }
            if (!LocationPolicyEngine.acceptFix(location.time, now, elapsed,
                    SystemClock.elapsedRealtimeNanos(), maxAge)) continue
            if (location.latitude !in -90.0..90.0 || location.longitude !in -180.0..180.0) continue
            val snapshot = LocationSnapshot(
                Coordinates(location.latitude, location.longitude),
                if (location.hasAccuracy()) location.accuracy else null,
                source, location.time, elapsed, getBootCount(), now
            )
            currentCoroutineContext().ensureActive()
            val accepted = synchronized(cacheLock) {
                val old = cached()
                if (old != null && (old.fixEpochMs > snapshot.fixEpochMs ||
                        (old.bootCount == snapshot.bootCount && old.bootCount > 0 &&
                            old.elapsedRealtimeNanos > elapsed))) {
                    false
                } else {
                    if (old == null || old.fixEpochMs != snapshot.fixEpochMs || old.coordinates != snapshot.coordinates) {
                        saveCache(snapshot)
                        saved = snapshot
                    }
                    nextAllowedMs = 0L
                    backoffStep = 0
                    true
                }
            }
            if (accepted) {
                val fresh = source == "current" && elapsed > start
                val origin = if (fresh) Origin.NEW_FIX else Origin.RECENT_FIX
                Log.d(TAG, "mode=$mode source=$source result=$origin")
                return FixResult(origin, snapshot)
            }
        }
        return FixResult(Origin.NO_FIX)
    }

    private fun onAcquisitionFailure() {
        val delayMs = LocationPolicyEngine.getBackoffDelayMs(backoffStep)
        nextAllowedMs = SystemClock.elapsedRealtime() + delayMs
        Log.w(TAG, "Location acquisition failed. Backoff active for ${delayMs / 60_000L}min (step $backoffStep)")
        backoffStep = (backoffStep + 1).coerceAtMost(LocationPolicyEngine.BACKOFF_STEPS_MS.lastIndex)
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            applicationContext, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBackgroundLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            applicationContext, Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                applicationContext, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun clearCache() = synchronized(cacheLock) {
        saved = null
        loaded = true
        sharedPrefs.edit().clear().apply()
        backoffStep = 0
        nextAllowedMs = 0L
        Log.d(TAG, "Location cache and backoff state cleared")
    }

    private fun saveCache(snapshot: LocationSnapshot) {
        sharedPrefs.edit()
            .putLong(KEY_LATITUDE_BITS, java.lang.Double.doubleToRawLongBits(snapshot.coordinates.latitude))
            .putLong(KEY_LONGITUDE_BITS, java.lang.Double.doubleToRawLongBits(snapshot.coordinates.longitude))
            .putFloat(KEY_ACCURACY, snapshot.accuracyMeters ?: -1f)
            .putString(KEY_PROVIDER_SOURCE, snapshot.providerSource)
            .putLong(KEY_FIX_EPOCH_MS, snapshot.fixEpochMs)
            .putLong(KEY_ELAPSED_REALTIME_NANOS, snapshot.elapsedRealtimeNanos)
            .putInt(KEY_BOOT_COUNT, snapshot.bootCount)
            .putLong(KEY_READ_EPOCH_MS, snapshot.readEpochMs)
            .apply()
    }

    private fun getSavedSnapshot(): LocationSnapshot? {
        if (!sharedPrefs.contains(KEY_LATITUDE_BITS) || !sharedPrefs.contains(KEY_LONGITUDE_BITS)) {
            return null
        }
        val lat = java.lang.Double.longBitsToDouble(sharedPrefs.getLong(KEY_LATITUDE_BITS, 0L))
        val lon = java.lang.Double.longBitsToDouble(sharedPrefs.getLong(KEY_LONGITUDE_BITS, 0L))
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        val accRaw = sharedPrefs.getFloat(KEY_ACCURACY, -1f)
        val acc = if (accRaw >= 0f) accRaw else null
        val provider = sharedPrefs.getString(KEY_PROVIDER_SOURCE, "cached") ?: "cached"
        val fixEpoch = sharedPrefs.getLong(KEY_FIX_EPOCH_MS, 0L)
        val elapsedNanos = sharedPrefs.getLong(KEY_ELAPSED_REALTIME_NANOS, 0L)
        val bootCount = sharedPrefs.getInt(KEY_BOOT_COUNT, 0)
        val readEpoch = sharedPrefs.getLong(KEY_READ_EPOCH_MS, 0L)

        return LocationSnapshot(
            coordinates = Coordinates(lat, lon),
            accuracyMeters = acc,
            providerSource = provider,
            fixEpochMs = fixEpoch,
            elapsedRealtimeNanos = elapsedNanos,
            bootCount = bootCount,
            readEpochMs = readEpoch
        )
    }

    private fun getBootCount(): Int {
        return try {
            if (Build.VERSION.SDK_INT >= 17) {
                android.provider.Settings.Global.getInt(applicationContext.contentResolver, "boot_count")
            } else {
                0
            }
        } catch (_: Exception) {
            0
        }
    }

    companion object {
        private const val AUTO_ACTIVE_MS = 6_000L
        private const val AUTO_TIMEOUT_MS = 10_000L
        private val LAST_AGE_MS = TimeUnit.HOURS.toMillis(6)
        private const val TAG = "SolarLocationRepo"
        private const val PREFS_NAME = "solar_location_cache"
        private const val KEY_LATITUDE_BITS = "latitude_bits"
        private const val KEY_LONGITUDE_BITS = "longitude_bits"
        private const val KEY_ACCURACY = "accuracy"
        private const val KEY_PROVIDER_SOURCE = "provider_source"
        private const val KEY_FIX_EPOCH_MS = "fix_epoch_ms"
        private const val KEY_ELAPSED_REALTIME_NANOS = "elapsed_realtime_nanos"
        private const val KEY_BOOT_COUNT = "boot_count"
        private const val KEY_READ_EPOCH_MS = "read_epoch_ms"

        @Volatile
        private var INSTANCE: LocationRepository? = null

        fun getInstance(context: Context): LocationRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: LocationRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
