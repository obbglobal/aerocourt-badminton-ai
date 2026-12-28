package com.aerocourt.badminton.audio

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import com.aerocourt.badminton.model.AppLanguage
import com.aerocourt.badminton.model.SwingRecord
import java.util.Locale
import kotlin.math.roundToInt

class CoachVoiceFeedback(context: Context) {
    private var tts: TextToSpeech? = null
    private var ttsInitialized = false
    private var activeLocale: Locale? = null
    private val toneGen = try {
        ToneGenerator(AudioManager.STREAM_MUSIC, 80)
    } catch (_: Exception) {
        null
    }

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsInitialized = true
                tts?.setSpeechRate(1.08f)
            }
        }
    }

    fun announceSwing(record: SwingRecord, isNewRecord: Boolean, voiceEnabled: Boolean, lang: AppLanguage) {
        try {
            toneGen?.startTone(
                if (isNewRecord) ToneGenerator.TONE_PROP_BEEP2 else ToneGenerator.TONE_PROP_ACK,
                160
            )
        } catch (_: Exception) {}

        if (!voiceEnabled || !ttsInitialized) return
        val engine = tts ?: return

        val desiredLocale = if (lang == AppLanguage.ZH) Locale.SIMPLIFIED_CHINESE else Locale.US
        if (activeLocale != desiredLocale) {
            val res = engine.setLanguage(desiredLocale)
            if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                if (lang == AppLanguage.EN) engine.setLanguage(Locale.ENGLISH)
            }
            activeLocale = desiredLocale
        }

        val speech = if (lang == AppLanguage.ZH) {
            val prefix = if (isNewRecord && record.id > 1) "刷新最快纪录！" else ""
            val tip = record.issues.firstOrNull()?.zh?.substringBefore("，") ?: "动作非常标准"
            "${prefix}拍头速度 ${record.peakSpeedKmh.roundToInt()} 公里每小时，得分 ${record.totalScore} 分，$tip"
        } else {
            val prefix = if (isNewRecord && record.id > 1) "New personal best! " else ""
            val tip = record.issues.firstOrNull()?.en?.substringBefore(",") ?: "Great form"
            "${prefix}Racket speed ${record.peakSpeedKmh.roundToInt()} kilometers per hour, score ${record.totalScore}. $tip"
        }

        engine.speak(speech, TextToSpeech.QUEUE_FLUSH, null, "swing_${record.id}")
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        toneGen?.release()
    }
}
