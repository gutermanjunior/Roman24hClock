package com.example.roman24hclock.provider

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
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
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class LocationRepository(private val context: Context) {

    private val fusedLocationClient: FusedLocationProviderClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    private val sharedPrefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Checks location permissions and retrieves current device coordinates via a low-power cascade:
     * 1. Fresh cache (< 2h)
     * 2. Play Services getLastLocation (COARSE, max 6h age)
     * 3. Android LocationManager.FUSED_PROVIDER
     * 4. Play Services getCurrentLocation (LOW_POWER, COARSE, 10s duration)
     * 5. Last saved real cache fallback
     *
     * Returns null if permission is missing or if no location sources return valid coordinates.
     * NEVER invents or falls back to fictitious coordinates.
     */
    suspend fun getLocation(forceRefresh: Boolean = false): Coordinates? {
        if (!hasLocationPermission()) {
            Log.w(TAG, "ACCESS_COARSE_LOCATION not granted, returning null")
            return null
        }

        // 1. Fresh cache check (< 2 hours) if forceRefresh is false
        if (!forceRefresh) {
            val cached = getSavedCacheIfFresh()
            if (cached != null) {
                Log.d(TAG, "Location obtained from fresh cache (<2h old): lat=${cached.latitude}, lon=${cached.longitude}")
                return cached
            }
        }

        // 2. Play Services getLastLocation
        try {
            val lastLocReq = LastLocationRequest.Builder()
                .setGranularity(Granularity.GRANULARITY_COARSE)
                .setMaxUpdateAgeMillis(TimeUnit.HOURS.toMillis(6))
                .build()

            val lastLocation = fusedLocationClient.getLastLocation(lastLocReq).await()
            if (lastLocation != null) {
                Log.d(TAG, "Location obtained from FusedLocationProviderClient.getLastLocation: lat=${lastLocation.latitude}, lon=${lastLocation.longitude}")
                saveCache(lastLocation.latitude, lastLocation.longitude)
                return Coordinates(lastLocation.latitude, lastLocation.longitude)
            }
        } catch (e: Exception) {
            Log.w(TAG, "FusedLocationProviderClient.getLastLocation failed", e)
        }

        // 3. Native LocationManager.FUSED_PROVIDER
        try {
            val locationManager = context.getSystemService(LocationManager::class.java)
            val nativeLastLoc = locationManager?.getLastKnownLocation(LocationManager.FUSED_PROVIDER)
            if (nativeLastLoc != null) {
                Log.d(TAG, "Location obtained from LocationManager.FUSED_PROVIDER: lat=${nativeLastLoc.latitude}, lon=${nativeLastLoc.longitude}")
                saveCache(nativeLastLoc.latitude, nativeLastLoc.longitude)
                return Coordinates(nativeLastLoc.latitude, nativeLastLoc.longitude)
            }
        } catch (e: Exception) {
            Log.w(TAG, "LocationManager.FUSED_PROVIDER getLastKnownLocation failed", e)
        }

        // 4. Play Services getCurrentLocation (LOW_POWER, COARSE, max 10s)
        try {
            val cts = CancellationTokenSource()
            val currentLocReq = CurrentLocationRequest.Builder()
                .setPriority(Priority.PRIORITY_LOW_POWER)
                .setGranularity(Granularity.GRANULARITY_COARSE)
                .setMaxUpdateAgeMillis(TimeUnit.HOURS.toMillis(2))
                .setDurationMillis(10_000L)
                .build()

            val currentLocation = fusedLocationClient.getCurrentLocation(currentLocReq, cts.token).await()
            if (currentLocation != null) {
                Log.d(TAG, "Location obtained from FusedLocationProviderClient.getCurrentLocation (LOW_POWER): lat=${currentLocation.latitude}, lon=${currentLocation.longitude}")
                saveCache(currentLocation.latitude, currentLocation.longitude)
                return Coordinates(currentLocation.latitude, currentLocation.longitude)
            }
        } catch (e: Exception) {
            Log.w(TAG, "FusedLocationProviderClient.getCurrentLocation failed", e)
        }

        // 5. Fallback to last saved real cache (regardless of age)
        val savedCache = getSavedCache()
        if (savedCache != null) {
            Log.d(TAG, "Location obtained from saved real cache fallback: lat=${savedCache.latitude}, lon=${savedCache.longitude}")
            return savedCache
        }

        Log.w(TAG, "All location sources failed and no saved real cache available")
        return null
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasBackgroundLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context, Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun saveCache(latitude: Double, longitude: Double) {
        sharedPrefs.edit()
            .putLong(KEY_LATITUDE_BITS, java.lang.Double.doubleToRawLongBits(latitude))
            .putLong(KEY_LONGITUDE_BITS, java.lang.Double.doubleToRawLongBits(longitude))
            .putLong(KEY_TIMESTAMP_MS, System.currentTimeMillis())
            .apply()
    }

    private fun getSavedCacheIfFresh(): Coordinates? {
        val timestamp = sharedPrefs.getLong(KEY_TIMESTAMP_MS, 0L)
        val now = System.currentTimeMillis()
        if (timestamp == 0L || (now - timestamp) > CACHE_VALIDITY_MS) {
            return null
        }
        return getSavedCache()
    }

    private fun getSavedCache(): Coordinates? {
        if (!sharedPrefs.contains(KEY_LATITUDE_BITS) || !sharedPrefs.contains(KEY_LONGITUDE_BITS)) {
            return null
        }
        val lat = java.lang.Double.longBitsToDouble(sharedPrefs.getLong(KEY_LATITUDE_BITS, 0L))
        val lon = java.lang.Double.longBitsToDouble(sharedPrefs.getLong(KEY_LONGITUDE_BITS, 0L))
        return Coordinates(lat, lon)
    }

    companion object {
        private const val TAG = "SolarLocationRepo"
        private const val PREFS_NAME = "solar_location_cache"
        private const val KEY_LATITUDE_BITS = "latitude_bits"
        private const val KEY_LONGITUDE_BITS = "longitude_bits"
        private const val KEY_TIMESTAMP_MS = "timestamp_ms"
        private val CACHE_VALIDITY_MS = TimeUnit.HOURS.toMillis(2)
    }
}
