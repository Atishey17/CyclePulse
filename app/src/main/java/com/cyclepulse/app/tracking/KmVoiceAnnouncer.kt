package com.cyclepulse.app.tracking

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Speaks the total distance covered and recent lap time aloud using Android TextToSpeech.
 */
class KmVoiceAnnouncer(
    context: Context,
    private val scope: CoroutineScope
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        try {
            tts = TextToSpeech(appContext, this).apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            }
        } catch (_: Exception) {
            tts = null
        }
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val langResult = tts?.setLanguage(Locale.getDefault())
            if (langResult == TextToSpeech.LANG_MISSING_DATA ||
                langResult == TextToSpeech.LANG_NOT_SUPPORTED
            ) {
                tts?.setLanguage(Locale.US)
            }
            tts?.setSpeechRate(0.95f)
            ttsReady = true
        }
    }

    fun announceKmCompleted(totalKm: Int, lapDurationSec: Double) {
        scope.launch(Dispatchers.Default) {
            if (ttsReady) {
                val message = buildAnnouncement(totalKm, lapDurationSec)
                tts?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "km_lap_$totalKm")
            }
        }
    }

    fun buildAnnouncement(totalKm: Int, lapDurationSec: Double): String {
        val kmWord = if (totalKm == 1) "kilometer" else "kilometers"
        val totalSeconds = lapDurationSec.toInt().coerceAtLeast(1)
        val mins = totalSeconds / 60
        val secs = totalSeconds % 60

        val lapText = when {
            mins == 0 -> {
                val sWord = if (secs == 1) "second" else "seconds"
                "$secs $sWord"
            }
            secs == 0 -> {
                val mWord = if (mins == 1) "minute" else "minutes"
                "$mins $mWord"
            }
            else -> {
                val mWord = if (mins == 1) "minute" else "minutes"
                val sWord = if (secs == 1) "second" else "seconds"
                "$mins $mWord and $secs $sWord"
            }
        }
        return "Total distance covered: $totalKm $kmWord, $lapText."
    }

    fun release() {
        try {
            tts?.stop()
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }
}
