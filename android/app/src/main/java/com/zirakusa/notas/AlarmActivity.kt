package com.zirakusa.notas

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.zirakusa.familia.Languages
import com.zirakusa.notas.ui.screens.AlarmScreen
import com.zirakusa.notas.ui.theme.NotesTheme

/**
 * «Estilo: alarma»: the reminder over the lock screen with the phone's alarm sound and vibration, until «Posponer
 * 10 min», «Hecho» or «Cerrar». Opened only by the reminder's notification (full-screen intent).
 */
class AlarmActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(Languages.wrap(newBase))

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val kind = intent.getStringExtra(AlarmReminders.EXTRA_KIND).orEmpty()
        val id = intent.getLongExtra(AlarmReminders.EXTRA_ID, 0)
        val text = intent.getStringExtra(AlarmReminders.EXTRA_TEXT).orEmpty()
        ring()
        setContent {
            NotesTheme {
                AlarmScreen(text, onSnooze = { send(AlarmReminders.SNOOZE, kind, id, text) }, onDone = { send(AlarmReminders.DONE, kind, id, text) },
                    onClose = { send(AlarmReminders.DISMISS, kind, id, text) })
            }
        }
    }

    private fun send(action: String, kind: String, id: Long, text: String) {
        sendBroadcast(Intent(this, ReminderReceiver::class.java).setAction(action).putExtra(AlarmReminders.EXTRA_KIND, kind)
            .putExtra(AlarmReminders.EXTRA_ID, id).putExtra(AlarmReminders.EXTRA_TEXT, text))
        finish()
    }

    private fun ring() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = runCatching { RingtoneManager.getRingtone(this, uri) }.getOrNull()?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            if (Build.VERSION.SDK_INT >= 28) isLooping = true
            runCatching { play() }
        }
        vibrator = getSystemService(Vibrator::class.java)?.takeIf { it.hasVibrator() }?.apply {
            vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0))
        }
        // It never rings for more than a minute: then it goes quiet and stays on screen.
        window.decorView.postDelayed({ ringtone?.stop(); vibrator?.cancel() }, RING_MS)
    }

    override fun onDestroy() {
        ringtone?.stop(); vibrator?.cancel()
        super.onDestroy()
    }

    private companion object { const val RING_MS = 60_000L }
}
