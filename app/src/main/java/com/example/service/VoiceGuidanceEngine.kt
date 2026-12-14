package com.example.service

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class VoiceSpeechRate(val label: String, val rate: Float) {
    CALM("Calm", 0.90f),
    NORMAL("Normal", 1.02f),
    CRISP("Crisp", 1.16f);

    companion object {
        fun fromRaw(raw: String?): VoiceSpeechRate =
            entries.firstOrNull { it.name == raw } ?: NORMAL
    }
}

enum class VoiceAlertKind {
    TURN,
    CAMERA,
    SYSTEM
}

data class VoiceAnnouncement(
    val id: String,
    val kind: VoiceAlertKind,
    val text: String,
    val isUrgent: Boolean = false,
    val timestampMillis: Long = System.currentTimeMillis()
)

class VoiceGuidanceEngine(context: Context) : TextToSpeech.OnInitListener {
    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var tts: TextToSpeech? = TextToSpeech(appContext, this)
    private var toneGenerator: ToneGenerator? = null
    private var focusRequest: AudioFocusRequest? = null

    @Volatile
    private var isReady = false

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    var cameraQuietMode: Boolean = false

    @Volatile
    var speechRate: VoiceSpeechRate = VoiceSpeechRate.NORMAL
        set(value) {
            field = value
            if (isReady) {
                runCatching { tts?.setSpeechRate(value.rate) }
            }
        }

    private var lastSpokenKey: String? = null
    private val spokenCameraKeys = LinkedHashSet<String>()
    private var pendingUtterance: Triple<String, String, VoiceAlertKind>? = null

    private val _activeAnnouncement = MutableStateFlow<VoiceAnnouncement?>(null)
    val activeAnnouncement: StateFlow<VoiceAnnouncement?> = _activeAnnouncement.asStateFlow()

    private val navAudioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.w(TAG, "TTS initialization failed with status=$status")
            isReady = false
            return
        }

        val engine = tts ?: return
        runCatching { engine.setAudioAttributes(navAudioAttributes) }

        val candidateLocales = listOf(
            Locale.getDefault(),
            Locale("en", "IN"),
            Locale.UK,
            Locale.US,
            Locale.ENGLISH
        )
        var localeBound = false
        for (locale in candidateLocales) {
            val res = runCatching { engine.setLanguage(locale) }.getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                localeBound = true
                break
            }
        }

        isReady = localeBound
        runCatching {
            engine.setSpeechRate(speechRate.rate)
            engine.setPitch(1.0f)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    abandonAudioFocus()
                }

                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) {
                    abandonAudioFocus()
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    abandonAudioFocus()
                }
            })
        }

        if (isReady) {
            val queued = pendingUtterance
            pendingUtterance = null
            if (queued != null && isEnabled) {
                dispatchSpeech(
                    utteranceId = queued.first,
                    text = queued.second,
                    kind = queued.third,
                    queueMode = TextToSpeech.QUEUE_FLUSH,
                    isUrgent = false
                )
            }
        }
    }

    /**
     * Announces an upcoming turn maneuver (e.g., 1 km, 500 m, 200 m, or immediate turn).
     */
    fun speakTurnPrompt(dedupeKey: String, text: String, forceRepeat: Boolean = false) {
        if (!isEnabled || text.isBlank()) return
        if (!forceRepeat && lastSpokenKey == dedupeKey) return
        lastSpokenKey = dedupeKey
        dispatchSpeech(
            utteranceId = dedupeKey,
            text = text,
            kind = VoiceAlertKind.TURN,
            queueMode = TextToSpeech.QUEUE_FLUSH,
            isUrgent = false
        )
    }

    /**
     * Announces a speed camera or enforcement warning (1 km / 500 m / 200 m + overspeed)
     * with a crisp radar chime. Urgent 200 m / overspeed warnings interrupt routine speech.
     */
    fun speakCameraAlert(
        dedupeKey: String,
        text: String,
        urgentTone: Boolean,
        forceRepeat: Boolean = false
    ) {
        if (!isEnabled || cameraQuietMode || text.isBlank()) return
        if (!forceRepeat && !spokenCameraKeys.add(dedupeKey)) return
        if (spokenCameraKeys.size > 80) {
            val first = spokenCameraKeys.firstOrNull()
            if (first != null) spokenCameraKeys.remove(first)
        }
        playRadarBeep(urgentTone)
        dispatchSpeech(
            utteranceId = dedupeKey,
            text = text,
            kind = VoiceAlertKind.CAMERA,
            queueMode = if (urgentTone) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD,
            isUrgent = urgentTone
        )
    }

    /**
     * Speaks a high-priority system/navigation notice (start nav, off-route, fatigue break).
     */
    fun speakImmediate(text: String, kind: VoiceAlertKind = VoiceAlertKind.SYSTEM) {
        if (!isEnabled || text.isBlank()) return
        dispatchSpeech(
            utteranceId = "immediate_${System.currentTimeMillis()}",
            text = text,
            kind = kind,
            queueMode = TextToSpeech.QUEUE_FLUSH,
            isUrgent = false
        )
    }

    /**
     * Plays a sample upcoming turn alert so the driver can verify TTS volume and speech rate.
     */
    fun playSampleTurnAlert() {
        val sample = "In 200 meters, keep right and take the flyover ramp toward Cyber Hub."
        dispatchSpeech(
            utteranceId = "sample_turn_${System.currentTimeMillis()}",
            text = sample,
            kind = VoiceAlertKind.TURN,
            queueMode = TextToSpeech.QUEUE_FLUSH,
            isUrgent = false,
            bypassMuteCheck = true
        )
    }

    /**
     * Plays a sample speed camera radar chime + warning voice prompt for Settings testing.
     */
    fun playSampleCameraWarning() {
        val sample = "Caution. Speed camera ahead in 200 meters, speed limit 60. Slow down."
        playRadarBeep(urgent = true)
        dispatchSpeech(
            utteranceId = "sample_camera_${System.currentTimeMillis()}",
            text = sample,
            kind = VoiceAlertKind.CAMERA,
            queueMode = TextToSpeech.QUEUE_FLUSH,
            isUrgent = true,
            bypassMuteCheck = true
        )
    }

    fun clearActiveAnnouncement() {
        _activeAnnouncement.value = null
    }

    private fun dispatchSpeech(
        utteranceId: String,
        text: String,
        kind: VoiceAlertKind,
        queueMode: Int,
        isUrgent: Boolean,
        bypassMuteCheck: Boolean = false
    ) {
        if (!bypassMuteCheck && !isEnabled) return
        _activeAnnouncement.value = VoiceAnnouncement(
            id = utteranceId,
            kind = kind,
            text = text,
            isUrgent = isUrgent,
            timestampMillis = System.currentTimeMillis()
        )
        if (!isReady) {
            pendingUtterance = Triple(utteranceId, text, kind)
            return
        }
        requestNavigationAudioFocus()
        runCatching {
            tts?.setSpeechRate(speechRate.rate)
            tts?.speak(text, queueMode, null, utteranceId)
        }.onFailure { err ->
            Log.w(TAG, "TTS speak failed: ${err.message}")
            abandonAudioFocus()
        }
    }

    private fun requestNavigationAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = focusRequest ?: AudioFocusRequest.Builder(
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
                    .setAudioAttributes(navAudioAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .setWillPauseWhenDucked(false)
                    .build()
                    .also { focusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(
                    null,
                    AudioManager.STREAM_MUSIC,
                    AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
                )
            }
        }
    }

    private fun abandonAudioFocus() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                focusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        }
    }

    private fun playRadarBeep(urgent: Boolean) {
        runCatching {
            val tg = toneGenerator ?: ToneGenerator(AudioManager.STREAM_MUSIC, 82).also {
                toneGenerator = it
            }
            val tone = if (urgent) {
                ToneGenerator.TONE_PROP_BEEP2
            } else {
                ToneGenerator.TONE_PROP_BEEP
            }
            val durationMs = if (urgent) 240 else 140
            tg.startTone(tone, durationMs)
        }
    }

    fun resetSession() {
        lastSpokenKey = null
        spokenCameraKeys.clear()
        pendingUtterance = null
        _activeAnnouncement.value = null
        runCatching { tts?.stop() }
        abandonAudioFocus()
    }

    fun shutdown() {
        resetSession()
        runCatching { toneGenerator?.release() }
        toneGenerator = null
        runCatching { tts?.shutdown() }
        tts = null
        isReady = false
    }

    companion object {
        private const val TAG = "VoiceGuidance"
    }
}
