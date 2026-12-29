package com.example.roman24hclock.provider

import android.Manifest
import android.app.Activity
import android.content.ComponentName
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

class PermissionActivity : Activity() {

    private val locationRepository by lazy { LocationRepository.getInstance(applicationContext) }
    private val activityScope = CoroutineScope(Dispatchers.Main + Job())
    private var fetchJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (!locationRepository.hasLocationPermission()) {
            Log.d(TAG, "Requesting ACCESS_COARSE_LOCATION (step 1)")
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION),
                REQ_COARSE
            )
        } else {
            onCoarsePermissionGranted()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQ_COARSE -> {
                if (locationRepository.hasLocationPermission()) {
                    Log.d(TAG, "ACCESS_COARSE_LOCATION granted")
                    onCoarsePermissionGranted()
                } else {
                    Log.w(TAG, "ACCESS_COARSE_LOCATION denied")
                    requestComplicationUpdateAndFinish()
                }
            }
            REQ_BACKGROUND -> {
                Log.d(TAG, "REQ_BACKGROUND finished")
                requestNotificationsOrFinish()
            }
            REQ_NOTIFICATIONS -> {
                Log.d(TAG, "REQ_NOTIFICATIONS finished granted=${locationRepository.hasNotificationPermission()}")
                requestComplicationUpdateAndFinish()
            }
        }
    }

    private fun onCoarsePermissionGranted() {
        fetchJob?.cancel()
        fetchJob = activityScope.launch {
            Log.d(TAG, "Fetching foreground location to populate cache...")
            withTimeoutOrNull(12.seconds) {
                locationRepository.getLocation(forceRefresh = true)
            }
            requestComplicationUpdate()

            if (!isFinishing && !isDestroyed) {
                if (!locationRepository.hasBackgroundLocationPermission()) {
                    Log.d(TAG, "Requesting ACCESS_BACKGROUND_LOCATION (step 2)")
                    ActivityCompat.requestPermissions(
                        this@PermissionActivity,
                        arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION),
                        REQ_BACKGROUND
                    )
                } else {
                    requestNotificationsOrFinish()
                }
            }
        }
    }

    private fun requestNotificationsOrFinish() {
        if (!isFinishing && !isDestroyed &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !locationRepository.hasNotificationPermission()
        ) {
            Log.d(TAG, "Requesting POST_NOTIFICATIONS for manual refresh toasts (step 3)")
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQ_NOTIFICATIONS
            )
        } else {
            requestComplicationUpdateAndFinish()
        }
    }

    private fun requestComplicationUpdate() {
        Log.d(TAG, "Requesting complication update all")
        val componentName = ComponentName(this, SolarComplicationService::class.java)
        ComplicationDataSourceUpdateRequester.create(this, componentName).requestUpdateAll()
    }

    private fun requestComplicationUpdateAndFinish() {
        requestComplicationUpdate()
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        fetchJob?.cancel()
        activityScope.cancel()
    }

    companion object {
        private const val TAG = "PermissionActivity"
        private const val REQ_COARSE = 1001
        private const val REQ_BACKGROUND = 1002
        private const val REQ_NOTIFICATIONS = 1003
    }
}