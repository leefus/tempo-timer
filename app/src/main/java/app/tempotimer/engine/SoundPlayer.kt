package app.tempotimer.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Bundle
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Beeps and speech, each with its own volume (0..100, relative to the media volume).
 * Used by [TimerService] during a workout and by the settings screen for previews.
 */
class SoundPlayer(context: Context) {
    enum class Beep(val tone: Int, val ms: Int) {
        TICK(ToneGenerator.TONE_PROP_BEEP, 150),
        PHASE(ToneGenerator.TONE_PROP_BEEP2, 300),
        DONE(ToneGenerator.TONE_CDMA_CONFIRM, 600),
    }

    private var tones: ToneGenerator? = null
    private var toneVolume = -1
    private var ttsReady = false
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) configureTts()
    }

    private fun configureTts() {
        tts.language = Locale.getDefault()
        tts.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build(),
        )
    }

    fun beep(beep: Beep, volume: Int) {
        if (volume <= 0) return
        // ToneGenerator's volume is fixed at creation, so rebuild it when the setting changes.
        if (volume != toneVolume) {
            tones?.release()
            tones = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, volume.coerceIn(1, 100)) }.getOrNull()
            toneVolume = volume
        }
        tones?.startTone(beep.tone, beep.ms)
    }

    fun speak(text: String, volume: Int) {
        if (!ttsReady || volume <= 0) return
        val params = Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume / 100f) }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, params, text)
    }

    fun release() {
        tones?.release()
        tones = null
        tts.shutdown()
    }
}
