package com.example.roman24hclock.provider

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.example.roman24hclock.provider.RefreshGate.Event
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LocationRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION) return
        val app = context.applicationContext
        val deadline = SystemClock.elapsedRealtime() + RefreshGate.TOTAL_MS
        val repo = LocationRepository.getInstance(app)
        val ticket = repo.beginManual()
        Log.d(
            TAG,
            "tap cycle=${ticket.cycle} event=${ticket.event} owner=${ticket.owner} cooldownMs=${ticket.cooldownRemainingMs}"
        )
        if (ticket.event != Event.UPDATING) {
            WatchFeedbackDispatcher.send(app, ticket, ticket.event)
            if (ticket.event == Event.DENIED) update(app)
            return
        }
        WatchFeedbackDispatcher.send(app, ticket, Event.UPDATING)
        val pending = goAsync()
        work.launch {
            var event = Event.UNAVAILABLE
            try {
                val previous = repo.previousFix()
                update(app)
                val result = repo.manual(ticket, deadline - SystemClock.elapsedRealtime())
                event = if (repo.hasLocationPermission() && repo.hasBackgroundLocationPermission()) {
                    result.event(previous, System.currentTimeMillis())
                } else Event.DENIED
                Log.d(TAG, "cycle=${ticket.cycle} origin=${result.origin} result=$event")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "cycle=${ticket.cycle} failure=${e.javaClass.simpleName}")
            } finally {
                try {
                    repo.endManual(ticket, event)
                    WatchFeedbackDispatcher.send(app, ticket, event, terminal = true)
                    update(app)
                } finally {
                    pending.finish()
                }
            }
        }
    }

    private fun update(context: Context) {
        try {
            val component = ComponentName(context, SolarComplicationService::class.java)
            ComplicationDataSourceUpdateRequester.create(context, component).requestUpdateAll()
        } catch (e: RuntimeException) {
            Log.w(TAG, "update unavailable: ${e.javaClass.simpleName}")
        }
    }

    companion object {
        const val ACTION = "com.example.roman24hclock.provider.REFRESH_LOCATION"
        private const val TAG = "SolarRefresh"
        private val work = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }
}