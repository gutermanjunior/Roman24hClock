package com.example.roman24hclock.provider

import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import android.widget.Toast
import com.example.roman24hclock.provider.RefreshGate.Event

internal object WatchFeedbackDispatcher {
    private val main = Handler(Looper.getMainLooper())
    private var toast: Toast? = null
    private var terminalAt: Long? = null
    private var terminalCycle = -1L

    fun send(context: Context, ticket: Ticket, event: Event, terminal: Boolean = false) {
        if (event == Event.SILENT) return
        val app = context.applicationContext
        main.post {
            val gate = LocationRepository.getInstance(app).gate
            if (!gate.accepts(ticket.cycle, event)) return@post
            val now = SystemClock.elapsedRealtime()
            if (!terminal && terminalCycle == ticket.cycle &&
                terminalAt?.let { now - it < RefreshGate.INFO_MS } == true) return@post
            try {
                if (event == Event.UPDATING) {
                    if (ticket.owner) click(app)
                    return@post
                }
                if (terminal) {
                    terminalCycle = ticket.cycle
                    terminalAt = now
                }
                val message = when (event) {
                    Event.IN_PROGRESS -> R.string.refresh_pending
                    Event.UPDATED -> R.string.refresh_updated
                    Event.UNCHANGED -> R.string.refresh_same
                    Event.RECENT -> R.string.refresh_recent
                    Event.UNAVAILABLE -> R.string.refresh_failure
                    Event.TIMEOUT -> R.string.refresh_timeout
                    Event.DENIED -> R.string.refresh_denied
                    Event.DISABLED -> R.string.refresh_disabled
                    Event.ALREADY_UPDATED -> R.string.refresh_cooldown
                    Event.WAIT -> R.string.refresh_wait
                    else -> return@post
                }
                toast?.cancel()
                toast = Toast.makeText(app, message, Toast.LENGTH_SHORT).also { it.show() }
                Log.d("SolarRefresh", "toast requested cycle=${ticket.cycle} event=$event")
            } catch (e: RuntimeException) {
                Log.w("SolarRefresh", "feedback unavailable: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun click(context: Context) {
        val filter = context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
        if (filter != NotificationManager.INTERRUPTION_FILTER_ALL) return
        val vibrator = context.getSystemService(VibratorManager::class.java)?.defaultVibrator ?: return
        if (!vibrator.hasVibrator()) return
        val effect = if (vibrator.areAllEffectsSupported(VibrationEffect.EFFECT_CLICK) ==
            Vibrator.VIBRATION_EFFECT_SUPPORT_NO) {
            VibrationEffect.createOneShot(RefreshGate.CLICK_MS, VibrationEffect.DEFAULT_AMPLITUDE)
        } else VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        vibrator.vibrate(effect, VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_TOUCH).build())
        Log.d("SolarRefresh", "haptic requested")
    }
}
