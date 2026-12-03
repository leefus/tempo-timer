package app.tempotimer.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.SoundPool
import android.media.ToneGenerator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.media.AudioFocusRequest
import android.os.SystemClock
import app.tempotimer.R
import app.tempotimer.model.StartSound
import java.util.Locale

/**
 * Beeps, recorded clips and speech, each with a volume (0..100, relative to the media volume).
 * Used by [TimerService] during a workout and by the settings screen for previews.
 */
class SoundPlayer(context: Context) {
    enum class Beep(val tone: Int, val ms: Int) {
        TICK(ToneGenerator.TONE_PROP_BEEP, 150),
        PHASE(ToneGenerator.TONE_PROP_BEEP2, 300),
        DONE(ToneGenerator.TONE_CDMA_CONFIRM, 600),
    }

    /** Bundled sounds in res/raw. Replace work_start with a recording (e.g. "Go!") to customise. */
    enum class Clip(val res: Int) {
        START(R.raw.work_start),
        START_VOICE(R.raw.work_start_voice),
        START_GO(R.raw.work_start_go),
        STOP(R.raw.work_stop),
        REP_UP(R.raw.rep_up),
        REP_DOWN(R.raw.rep_down),
        REP_HOLD(R.raw.rep_hold),
    }

    private val app = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var pendingSpeech: Runnable? = null

    /** When true, other apps' audio (music) is lowered while a cue plays. */
    var duckOthers: Boolean = true

    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    // --- Ducking -------------------------------------------------------------------------
    // We hold "transient, may duck" audio focus only while a cue is sounding. Android lowers
    // other apps' audio for that time and restores it when we let go.
    private val audioManager = app.getSystemService(AudioManager::class.java)
    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener { }
        .build()
    private var focusHeld = false
    private var focusUntil = 0L
    /** End of the latest beep/clip; speech ending must not cut a sound that's still playing. */
    private var soundUntil = 0L
    private val releaseFocus = Runnable {
        if (focusHeld) audioManager.abandonAudioFocusRequest(focusRequest)
        focusHeld = false
        focusUntil = 0L
        soundUntil = 0L
    }

    /** Duck others for at least [ms] from now (extends an existing hold). */
    private fun holdFocus(ms: Long, forSpeech: Boolean = false) {
        if (!duckOthers) return
        if (!forSpeech) soundUntil = maxOf(soundUntil, SystemClock.uptimeMillis() + ms)
        if (!focusHeld) {
            focusHeld = audioManager.requestAudioFocus(focusRequest) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
        focusUntil = maxOf(focusUntil, SystemClock.uptimeMillis() + ms)
        handler.removeCallbacks(releaseFocus)
        handler.postAtTime(releaseFocus, focusUntil)
    }

    /** Let the music come back shortly after speech ends (speech length isn't known up front). */
    private fun releaseFocusSoon() {
        handler.post {
            if (!focusHeld) return@post
            focusUntil = maxOf(SystemClock.uptimeMillis() + 250, soundUntil)
            handler.removeCallbacks(releaseFocus)
            handler.postAtTime(releaseFocus, focusUntil)
        }
    }

    // Clips are short and pre-decoded by SoundPool, so they play with almost no delay.
    private val pool = SoundPool.Builder().setMaxStreams(6).setAudioAttributes(attributes).build()
    private val clipIds = Clip.entries.associateWith { pool.load(app, it.res, 1) }
    private val loaded = mutableSetOf<Int>()
    private val clipLengths = Clip.entries.associateWith { measure(it.res) }

    private var tones: ToneGenerator? = null
    private var toneVolume = -1
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(app) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) configureTts()
    }

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded += id }
    }

    private fun configureTts() {
        tts.language = Locale.getDefault()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                releaseFocusSoon()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                releaseFocusSoon()
            }
        })
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
    }

    private fun measure(res: Int): Long = runCatching {
        app.resources.openRawResourceFd(res).use { fd ->
            MediaMetadataRetriever().run {
                try {
                    setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
                    extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L
                } finally {
                    release()
                }
            }
        }
    }.getOrDefault(500L)

    fun clipLengthMs(clip: Clip): Long = clipLengths[clip] ?: 0L

    fun playClip(clip: Clip, volume: Int) {
        val id = clipIds[clip] ?: return
        if (volume <= 0 || id !in loaded) return
        val v = volume / 100f
        holdFocus(clipLengthMs(clip) + 150)
        pool.play(id, v, v, 1, 0, 1f)
    }

    fun beep(beep: Beep, volume: Int) {
        if (volume <= 0) return
        // ToneGenerator's volume is fixed at creation, so rebuild it when the setting changes.
        if (volume != toneVolume) {
            tones?.release()
            tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, volume.coerceIn(1, 100)) }.getOrNull()
            toneVolume = volume
        }
        holdFocus(beep.ms + 150L)
        tones?.startTone(beep.tone, beep.ms)
    }

    /** Speaks [text], optionally after [delayMs] (e.g. once "Go" has finished). Replaces pending speech. */
    fun speak(text: String, volume: Int, delayMs: Long = 0) {
        cancelPendingSpeech()
        if (volume <= 0) return
        // Covers the wait plus the speech; onDone shortens it once the voice actually finishes.
        holdFocus(delayMs + MAX_SPEECH_MS, forSpeech = true)
        val job = Runnable {
            pendingSpeech = null
            if (ttsReady) {
                val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume / 100f) }
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, text)
            }
        }
        if (delayMs <= 0) job.run() else {
            pendingSpeech = job
            handler.postDelayed(job, delayMs)
        }
    }

    /** Drops speech still waiting for a clip to finish (e.g. the user skipped ahead). */
    fun cancelPendingSpeech() {
        pendingSpeech?.let(handler::removeCallbacks)
        pendingSpeech = null
    }

    fun release() {
        cancelPendingSpeech()
        handler.removeCallbacks(releaseFocus)
        releaseFocus.run()
        tones?.release()
        tones = null
        pool.release()
        tts.shutdown()
    }

    companion object {
        /** Upper bound for one spoken cue; normally released earlier by onDone. */
        private const val MAX_SPEECH_MS = 5000L

        /** Which clip plays when Work starts. */
        fun startClipFor(choice: StartSound): Clip = when (choice) {
            StartSound.BEEP -> Clip.START
            StartSound.GO -> Clip.START_GO
            StartSound.VOICE -> Clip.START_VOICE
        }
    }
}
