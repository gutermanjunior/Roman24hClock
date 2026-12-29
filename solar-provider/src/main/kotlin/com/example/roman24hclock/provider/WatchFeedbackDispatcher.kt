package com.example.roman24hclock.provider

import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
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

    fun send(context: Context, ticket: Ticket, event: Event, terminal: Boolean = false) {
        if (event == Event.SILENT) return
        val app = context.applicationContext
        main.post {
            val gate = LocationRepository.getInstance(app).gate
            if (!gate.accepts(ticket.cycle, event)) return@post
            try {
                if (event == Event.UPDATING && ticket.owner) {
                    click(app)
                }
                val text = formatMessage(app, ticket, event) ?: return@post
                val notificationsEnabled = app.getSystemService(NotificationManager::class.java)
                    ?.areNotificationsEnabled() ?: true
                if (!notificationsEnabled) {
                    Log.w(
                        "SolarRefresh",
                        "notifications disabled for provider; Android may suppress background toast (cycle=${ticket.cycle} event=$event)"
                    )
                }
                toast?.cancel()
                toast = Toast.makeText(app, text, Toast.LENGTH_SHORT).also { it.show() }
                Log.d(
                    "SolarRefresh",
                    "toast requested cycle=${ticket.cycle} event=$event terminal=$terminal notificationsEnabled=$notificationsEnabled"
                )
            } catch (e: RuntimeException) {
                Log.w("SolarRefresh", "feedback unavailable: ${e.javaClass.simpleName}")
            }
        }
    }

    private fun formatMessage(context: Context, ticket: Ticket, event: Event): String? {
        val remainingSec = RefreshGate.remainingSeconds(ticket.cooldownRemainingMs)
        return when (event) {
            Event.UPDATING -> context.getString(R.string.location_busy)
            Event.IN_PROGRESS -> context.getString(R.string.refresh_pending)
            Event.UPDATED -> context.getString(R.string.refresh_updated)
            Event.UNCHANGED -> context.getString(R.string.refresh_same)
            Event.RECENT -> context.getString(R.string.refresh_recent)
            Event.UNAVAILABLE -> context.getString(R.string.refresh_failure)
            Event.TIMEOUT -> context.getString(R.string.refresh_timeout)
            Event.DENIED -> context.getString(R.string.refresh_denied)
            Event.DISABLED -> context.getString(R.string.refresh_disabled)
            Event.ALREADY_UPDATED -> if (remainingSec > 0) {
                context.getString(R.string.refresh_cooldown_seconds, remainingSec)
            } else {
                context.getString(R.string.refresh_cooldown)
            }
            Event.WAIT -> if (remainingSec > 0) {
                context.getString(R.string.refresh_wait_seconds, remainingSec)
            } else {
                context.getString(R.string.refresh_wait)
            }
            Event.SILENT -> null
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