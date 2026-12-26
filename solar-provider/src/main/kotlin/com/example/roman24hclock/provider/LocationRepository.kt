package com.example.roman24hclock.provider

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.roman24hclock.solar.Coordinates
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LastLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class LocationRepository private constructor(context: Context) {

    private val applicationContext = context.applicationContext

    private val fusedLocationClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(applicationContext)
    }

    private val sharedPrefs by lazy {
        applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val singleFlightMutex = Mutex()
    private var inFlightDeferred: Deferred<Coordinates?>? = null

    @Volatile
    private var backoffStep = 0

    @Volatile
    private var nextAllowedRequestEpochMs = 0L

    /**
     * Retrieves current device coordinates via a low-power cascade with process-wide single-flight deduplication:
     * 1. Permission check
     * 2. Comfortable cache check (< 2h when forceRefresh=false)
     * 3. Backoff check
     * 4. Single-flight acquisition (Active cascade if forceRefresh=true, passive low-power if forceRefresh=false)
     * 5. Fallback to valid saved cache (< 24h)
     *
     * Privacy: Logs NEVER contain raw latitude or longitude coordinates.
     */
    suspend fun getLocation(forceRefresh: Boolean = false): Coordinates? {
        if (!hasLocationPermission()) {
            Log.w(TAG, "ACCESS_COARSE_LOCATION not granted, returning null")
            return null
        }

        // Single-flight deduplication across the process
        var deferredToAwait: Deferred<Coordinates?>? = null
        var isLeader = false

        singleFlightMutex.withLock {
            if (inFlightDeferred?.isActive == true) {
                Log.d(TAG, "Reusing in-flight location acquisition request (single-flight)")
                deferredToAwait = inFlightDeferred
            } else {
                val newDeferred = CompletableDeferred<Coordinates?>()
                inFlightDeferred = newDeferred
                deferredToAwait = newDeferred
                isLeader = true
            }
        }

        if (!isLeader) {
            return deferredToAwait?.await()
        }

        val leaderDeferred = deferredToAwait as CompletableDeferred<Coordinates?>

        try {
            val result = executeLocationCascade(forceRefresh)
            leaderDeferred.complete(result)
            return result
        } catch (e: CancellationException) {
            leaderDeferred.cancel(e)
            throw e
        } catch (e: Throwable) {
            leaderDeferred.completeExceptionally(e)
            throw e
        } finally {
            singleFlightMutex.withLock {
                if (inFlightDeferred === leaderDeferred) {
                    inFlightDeferred = null
                }
            }
        }
    }

    private suspend fun executeLocationCascade(forceRefresh: Boolean): Coordinates? {
        val now = System.currentTimeMillis()

        if (forceRefresh) {
            Log.d(TAG, "Executing active location cascade (forceRefresh=true)")

            // 1. Active: Fused getCurrentLocation (30s max update age, 6s max duration)
            val cts = CancellationTokenSource()
            try {
                val currentLocReq = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_BALANCED_POWER_ACCURACY)
                    .setGranularity(Granularity.GRANULARITY_COARSE)
                    .setMaxUpdateAgeMillis(TimeUnit.SECONDS.toMillis(30))
                    .setDurationMillis(6_000L)
                    .build()

                val currentLocation = fusedLocationClient.getCurrentLocation(currentLocReq, cts.token).await()
                if (currentLocation != null) {
                    val coords = tryAcceptAcquisition(currentLocation, "fused_current_active")
                    if (coords != null) return coords
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "FusedLocationProviderClient.getCurrentLocation (active forceRefresh) failed", e)
            } finally {
                cts.cancel()
            }

            // 2. Active: Native LocationManager.FUSED_PROVIDER
            try {
                val locationManager = applicationContext.getSystemService(LocationManager::class.java)
                val nativeLastLoc = locationManager?.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
                if (nativeLastLoc != null) {
                    val coords = tryAcceptAcquisition(nativeLastLoc, "location_manager_fused")
                    if (coords != null) return coords
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "LocationManager.FUSED_PROVIDER (forceRefresh) failed", e)
            }

            // 3. Active: Fused getLastLocation (6h max update age)
            try {
                val lastLocReq = LastLocationRequest.Builder()
                    .setGranularity(Granularity.GRANULARITY_COARSE)
                    .setMaxUpdateAgeMillis(TimeUnit.HOURS.toMillis(6))
                    .build()

                val lastLocation = fusedLocationClient.getLastLocation(lastLocReq).await()
                if (lastLocation != null) {
                    val coords = tryAcceptAcquisition(lastLocation, "fused_last")
                    if (coords != null) return coords
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "FusedLocationProviderClient.getLastLocation (forceRefresh) failed", e)
            }

            // All active providers failed -> Update backoff
            onAcquisitionFailure()

            // 4. Fallback to valid saved cache (< 24h)
            val saved = getSavedSnapshot()
            if (saved != null && LocationPolicyEngine.isValid(saved.fixEpochMs, System.currentTimeMillis())) {
                val ageMin = LocationPolicyEngine.calculateFixAgeMs(saved.fixEpochMs, System.currentTimeMillis()) / 60_000L
                Log.d(TAG, "Fallback to valid saved cache after active forceRefresh failure: age=${ageMin}min")
                return saved.coordinates
            }

            Log.w(TAG, "Active forceRefresh failed and no valid saved cache available (<24h old)")
            return null
        } else {
            Log.d(TAG, "Executing passive location cascade (forceRefresh=false)")

            // 1. Comfortable cache check (< 2h)
            val cachedSnapshot = getSavedSnapshot()
            if (cachedSnapshot != null && LocationPolicyEngine.isComfortable(cachedSnapshot.fixEpochMs, now)) {
                val ageMin = LocationPolicyEngine.calculateFixAgeMs(cachedSnapshot.fixEpochMs, now) / 60_000L
                val accStr = cachedSnapshot.accuracyMeters?.let { "~${Math.round(it)}m" } ?: "N/A"
                Log.d(TAG, "Comfortable cached location reused: source=${cachedSnapshot.providerSource}, acc=$accStr, age=${ageMin}min")
                return cachedSnapshot.coordinates
            }

            // 2. Backoff check
            if (now < nextAllowedRequestEpochMs) {
                val waitSec = (nextAllowedRequestEpochMs - now) / 1000L
                Log.d(TAG, "In backoff window (next request allowed in ${waitSec}s). Checking valid saved cache...")
                val saved = getSavedSnapshot()
                if (saved != null && LocationPolicyEngine.isValid(saved.fixEpochMs, now)) {
                    val ageMin = LocationPolicyEngine.calculateFixAgeMs(saved.fixEpochMs, now) / 60_000L
                    Log.d(TAG, "Reusing valid saved cache during backoff: age=${ageMin}min")
                    return saved.coordinates
                }
                return null
            }

            // 3. Play Services getLastLocation
            try {
                val lastLocReq = LastLocationRequest.Builder()
                    .setGranularity(Granularity.GRANULARITY_COARSE)
                    .setMaxUpdateAgeMillis(TimeUnit.HOURS.toMillis(6))
                    .build()

                val lastLocation = fusedLocationClient.getLastLocation(lastLocReq).await()
                if (lastLocation != null) {
                    val coords = tryAcceptAcquisition(lastLocation, "fused_last")
                    if (coords != null) return coords
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "FusedLocationProviderClient.getLastLocation failed", e)
            }

            // 4. Native LocationManager.FUSED_PROVIDER
            try {
                val locationManager = applicationContext.getSystemService(LocationManager::class.java)
                val nativeLastLoc = locationManager?.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
                if (nativeLastLoc != null) {
                    val coords = tryAcceptAcquisition(nativeLastLoc, "location_manager_fused")
                    if (coords != null) return coords
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "LocationManager.FUSED_PROVIDER getLastKnownLocation failed", e)
            }

            // 5. Play Services getCurrentLocation (LOW_POWER, COARSE, max 6s duration)
            val cts = CancellationTokenSource()
            try {
                val currentLocReq = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_LOW_POWER)
                    .setGranularity(Granularity.GRANULARITY_COARSE)
                    .setMaxUpdateAgeMillis(TimeUnit.HOURS.toMillis(2))
                    .setDurationMillis(6_000L)
                    .build()

                val currentLocation = fusedLocationClient.getCurrentLocation(currentLocReq, cts.token).await()
                if (currentLocation != null) {
                    val coords = tryAcceptAcquisition(currentLocation, "fused_current_passive")
                    if (coords != null) return coords
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "FusedLocationProviderClient.getCurrentLocation failed", e)
            } finally {
                cts.cancel()
            }

            // Passive cascade failed -> Update backoff
            onAcquisitionFailure()

            // 6. Fallback to valid saved cache (< 24h)
            val saved = getSavedSnapshot()
            if (saved != null && LocationPolicyEngine.isValid(saved.fixEpochMs, System.currentTimeMillis())) {
                val ageMin = LocationPolicyEngine.calculateFixAgeMs(saved.fixEpochMs, System.currentTimeMillis()) / 60_000L
                Log.d(TAG, "Fallback to valid saved cache after failure: source=${saved.providerSource}, age=${ageMin}min")
                return saved.coordinates
            }

            Log.w(TAG, "All location providers failed and no valid saved cache available (<24h old)")
            return null
        }
    }

    private fun tryAcceptAcquisition(location: Location, providerLabel: String): Coordinates? {
        val nowEpochMs = System.currentTimeMillis()
        val fixEpochMs = if (location.time > 0L) location.time else nowEpochMs
        if (!LocationPolicyEngine.isValid(fixEpochMs, nowEpochMs)) {
            val ageMin = LocationPolicyEngine.calculateFixAgeMs(fixEpochMs, nowEpochMs) / 60_000L
            Log.d(TAG, "Discarding stale/invalid fix from $providerLabel: age=${ageMin}min")
            return null
        }

        backoffStep = 0
        nextAllowedRequestEpochMs = 0L

        val elapsedNanos = if (Build.VERSION.SDK_INT >= 17) location.elapsedRealtimeNanos else 0L
        val bootCount = getBootCount()
        val acc = if (location.hasAccuracy()) location.accuracy else null

        val snapshot = LocationSnapshot(
            coordinates = Coordinates(location.latitude, location.longitude),
            accuracyMeters = acc,
            providerSource = providerLabel,
            fixEpochMs = fixEpochMs,
            elapsedRealtimeNanos = elapsedNanos,
            bootCount = bootCount,
            readEpochMs = nowEpochMs
        )

        saveCache(snapshot)

        val ageMin = LocationPolicyEngine.calculateFixAgeMs(fixEpochMs, nowEpochMs) / 60_000L
        val accStr = acc?.let { "~${Math.round(it)}m" } ?: "N/A"
        Log.d(TAG, "Acquired fresh location: source=$providerLabel, acc=$accStr, fixAge=${ageMin}min")

        return snapshot.coordinates
    }

    private fun onAcquisitionFailure() {
        val delayMs = LocationPolicyEngine.getBackoffDelayMs(backoffStep)
        nextAllowedRequestEpochMs = System.currentTimeMillis() + delayMs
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

    fun clearCache() {
        sharedPrefs.edit().clear().apply()
        backoffStep = 0
        nextAllowedRequestEpochMs = 0L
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
