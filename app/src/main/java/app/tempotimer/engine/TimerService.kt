package app.tempotimer.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.tempotimer.MainActivity
import app.tempotimer.R
import app.tempotimer.model.CuePlan
import app.tempotimer.model.CuePlanner
import app.tempotimer.model.Sound
import app.tempotimer.model.StartSound
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.formatDuration
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the process alive (foreground service + partial wake lock) while a workout runs,
 * so the timer keeps going with the screen off, and turns [Cue]s into beeps and speech.
 */
class TimerService : Service() {
    private val scope = MainScope()
    private lateinit var sound: SoundPlayer
    private lateinit var haptics: Haptics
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

        sound = SoundPlayer(this)
        haptics = Haptics(this)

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
        val s = TimerEngine.state.value.settings
        when (cue) {
            is Cue.Countdown -> {
                sound.duckOthers = s.duckMusic
                if (s.beeps) sound.beep(SoundPlayer.Beep.TICK, s.beepVolume)
                CuePlanner.countdown(s).haptic?.let(haptics::play)
            }
            is Cue.PhaseStart -> play(CuePlanner.phaseStart(cue.interval, cue.previous, cue.next, s), s)
            is Cue.RepPartStart -> play(CuePlanner.repPart(cue.part, s), s)
            is Cue.Finished -> {
                play(CuePlanner.finished(cue.endedWork, s), s)
                // Give the voice time to finish, then let go of the wake lock.
                scope.launch {
                    delay(3000)
                    releaseWakeLock()
                }
            }
        }
    }

    private fun startClip(s: TimerSettings) =
        if (s.startSound == StartSound.VOICE) SoundPlayer.Clip.START_VOICE else SoundPlayer.Clip.START

    private fun play(plan: CuePlan, s: TimerSettings) {
        sound.duckOthers = s.duckMusic
        plan.haptic?.let(haptics::play)
        when (plan.sound) {
            Sound.START -> sound.playClip(startClip(s), s.beepVolume)
            Sound.STOP -> sound.playClip(SoundPlayer.Clip.STOP, s.beepVolume)
            Sound.PHASE -> sound.beep(SoundPlayer.Beep.PHASE, s.beepVolume)
            Sound.DONE -> sound.beep(SoundPlayer.Beep.DONE, s.beepVolume)
            Sound.REP_UP -> sound.playClip(SoundPlayer.Clip.REP_UP, s.beepVolume)
            Sound.REP_DOWN -> sound.playClip(SoundPlayer.Clip.REP_DOWN, s.beepVolume)
            Sound.REP_HOLD -> sound.playClip(SoundPlayer.Clip.REP_HOLD, s.beepVolume)
            null -> {}
        }
        val text = plan.speech ?: return sound.cancelPendingSpeech()
        val delayMs = if (plan.afterStart) sound.clipLengthMs(startClip(s)) + 100 else 0
        sound.speak(text, s.voiceVolume, delayMs)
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
        val title = if (s.finished) "Finished" else "${s.shown?.title} • ${formatDuration(s.displaySeconds)}"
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
        sound.release()
        haptics.cancel()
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
