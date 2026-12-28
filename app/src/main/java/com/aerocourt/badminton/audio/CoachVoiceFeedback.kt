package com.aerocourt.badminton.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import com.aerocourt.badminton.model.SwingRecord
import java.util.Locale
import kotlin.math.roundToInt

class CoachVoiceFeedback(context: Context) {
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private val toneGen = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 80)
    } catch (_: Exception) {
        null
    }

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale.SIMPLIFIED_CHINESE)
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED
                tts?.setSpeechRate(1.12f)
            }
        }
    }

    fun announceSwing(record: SwingRecord, isNewRecord: Boolean, voiceEnabled: Boolean) {
        try {
            toneGen?.startTone(
                if (isNewRecord) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_ACK,
                160
            )
        } catch (_: Exception) {}

        if (!voiceEnabled || !ttsReady) return
        val prefix = if (isNewRecord && record.id > 1) "刷新最快纪录！" else ""
        val tip = record.issues.firstOrNull()?.substringBefore("，") ?: "动作非常标准"
        val speech = "${prefix}拍头速度 ${record.peakSpeedKmh.roundToInt()} 公里每小时，得分 ${record.totalScore} 分，$tip"
        tts?.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "swing_${record.id}")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        toneGen?.release()
    }
}
