package app.tempotimer.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.tempotimer.MainActivity
import app.tempotimer.R
import app.tempotimer.model.Phase
import app.tempotimer.model.formatDuration
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Keeps the process alive (foreground service + partial wake lock) while a workout runs,
 * so the timer keeps going with the screen off, and turns [Cue]s into beeps and speech.
 */
class TimerService : Service() {
    private val scope = MainScope()
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var tones: ToneGenerator? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        ServiceCompat.startForeground(
            this, NOTIFICATION_ID, buildNotification(TimerEngine.state.value),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
        )

        wakeLock = (getSystemService(POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TempoTimer:workout")
            .apply { setReferenceCounted(false) }

        tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }.getOrNull()
        tts = TextToSpeech(this) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            if (ttsReady) {
                tts?.language = Locale.getDefault()
                tts?.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
            }
        }

        scope.launch { TimerEngine.cues.collect(::onCue) }

        // Refresh the notification once per displayed second / phase / pause change.
        scope.launch {
            TimerEngine.state
                .map { Triple(it.index, it.displaySeconds, it.running) to it }
                .distinctUntilChanged { a, b -> a.first == b.first }
                .collect { (_, s) ->
                    if (!s.active) {
                        stopSelf()
                    } else {
                        getSystemService(NotificationManager::class.java)
                            .notify(NOTIFICATION_ID, buildNotification(s))
                    }
                }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE -> TimerEngine.togglePause()
            ACTION_NEXT -> TimerEngine.next()
            // A (re)started workout: hold the CPU awake. Safety cap of 4 hours.
            else -> wakeLock?.acquire(4 * 60 * 60 * 1000L)
        }
        return START_NOT_STICKY
    }

    private fun onCue(cue: Cue) {
        val settings = TimerEngine.state.value.settings
        when (cue) {
            is Cue.Countdown -> if (settings.beeps) tones?.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            is Cue.PhaseStart -> {
                if (settings.beeps) tones?.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
                if (settings.voice) speak(cue.phase.label)
            }
            Cue.Finished -> {
                if (settings.beeps) tones?.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 600)
                if (settings.voice) speak("Workout complete")
                // Give the voice time to finish, then let go of the wake lock.
                scope.launch {
                    delay(3000)
                    releaseWakeLock()
                }
            }
        }
    }

    private fun speak(text: String) {
        if (ttsReady) tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, text)
    }

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Workout timer", NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun buildNotification(s: RunState): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val toggle = PendingIntent.getService(
            this, 1, Intent(this, TimerService::class.java).setAction(ACTION_TOGGLE), PendingIntent.FLAG_IMMUTABLE,
        )
        val next = PendingIntent.getService(
            this, 2, Intent(this, TimerService::class.java).setAction(ACTION_NEXT), PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (s.phase == Phase.FINISH) "Finished" else "${s.phase.label} • ${formatDuration(s.displaySeconds)}"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_timer)
            .setContentTitle(title)
            .setContentText(if (s.running) s.counter else "Paused • ${s.counter}")
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .apply {
                if (!s.finished) {
                    addAction(0, if (s.running) "Pause" else "Resume", toggle)
                    addAction(0, "Skip", next)
                }
            }
            .build()
    }

    private fun releaseWakeLock() {
        wakeLock?.takeIf { it.isHeld }?.release()
    }

    override fun onDestroy() {
        scope.cancel()
        releaseWakeLock()
        tts?.shutdown()
        tones?.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "workout"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_TOGGLE = "app.tempotimer.TOGGLE"
        private const val ACTION_NEXT = "app.tempotimer.NEXT"

        fun start(context: Context) {
            context.startForegroundService(Intent(context, TimerService::class.java))
        }
    }
}
