package com.example.service

import android.content.Context
import android.speech.tts.TextToSpeech
import android.util.Log
import java.util.Locale

class VoiceGuidanceEngine(context: Context) : TextToSpeech.OnInitListener {
    private var tts: TextToSpeech? = TextToSpeech(context.applicationContext, this)
    private var isReady = false
    @Volatile
    var isEnabled: Boolean = true
    private var lastSpokenKey: String? = null
    private val spokenCameraKeys = LinkedHashSet<String>()
    @Volatile
    var cameraQuietMode: Boolean = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale.US)
            isReady = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED
            tts?.setSpeechRate(1.03f)
        } else {
            Log.w("VoiceGuidance", "TTS initialization failed with status=$status")
        }
    }

    fun speakTurnPrompt(dedupeKey: String, text: String) {
        if (!isEnabled || !isReady || text.isBlank()) return
        if (lastSpokenKey == dedupeKey) return
        lastSpokenKey = dedupeKey
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, dedupeKey)
    }

    /**
     * Speaks a progressive speed camera alert (1 km / 500 m / 200 m) with a subtle radar tone.
     * Respects both global voice toggle and the dedicated Camera Quiet Mode setting.
     */
    fun speakCameraAlert(
        dedupeKey: String,
        text: String,
        urgentTone: Boolean
    ) {
        if (!isEnabled || cameraQuietMode || text.isBlank()) return
        if (!spokenCameraKeys.add(dedupeKey)) return
        if (spokenCameraKeys.size > 60) {
            val first = spokenCameraKeys.firstOrNull()
            if (first != null) spokenCameraKeys.remove(first)
        }
        playRadarBeep(urgentTone)
        if (isReady) {
            tts?.speak(text, TextToSpeech.QUEUE_ADD, null, dedupeKey)
        }
    }

    private fun playRadarBeep(urgent: Boolean) {
        runCatching {
            val tone = if (urgent) {
                android.media.ToneGenerator.TONE_PROP_BEEP2
            } else {
                android.media.ToneGenerator.TONE_PROP_BEEP
            }
            val durationMs = if (urgent) 220 else 130
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 75)
            tg.startTone(tone, durationMs)
        }
    }

    fun speakImmediate(text: String) {
        if (!isEnabled || !isReady || text.isBlank()) return
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "immediate_${System.currentTimeMillis()}")
    }

    fun resetSession() {
        lastSpokenKey = null
        spokenCameraKeys.clear()
        tts?.stop()
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }
}
