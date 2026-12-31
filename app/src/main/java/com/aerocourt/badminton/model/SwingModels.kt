package com.aerocourt.badminton.model

import android.content.res.Resources
import java.util.Locale

const val APP_VERSION_NAME = "3.0.0"
const val APP_VERSION_CODE = 4

enum class AppLanguage(val code: String, val badgeLabel: String) {
    ZH("zh", "中文"),
    EN("en", "EN");

    companion object {
        fun fromSystemLocale(locale: Locale? = null): AppLanguage {
            val target = locale ?: try {
                val list = Resources.getSystem().configuration.locales
                if (!list.isEmpty) list.get(0) else Locale.getDefault()
            } catch (_: Exception) {
                Locale.getDefault()
            }
            val lang = target.language.lowercase(Locale.ROOT)
            return if (lang.startsWith("zh")) ZH else EN
        }
    }
}

enum class LanguageMode(val prefValue: String) {
    AUTO("auto"),
    ZH("zh"),
    EN("en");

    companion object {
        fun fromPref(v: String?): LanguageMode = entries.firstOrNull { it.prefValue == v } ?: AUTO
    }
}

data class BilingualText(
    val zh: String,
    val en: String
) {
    fun get(lang: AppLanguage): String = if (lang == AppLanguage.ZH) zh else en
}

enum class StrokeType(val code: String, val label: BilingualText) {
    SMASH("smash", BilingualText("正手杀球", "Smash")),
    CLEAR("clear", BilingualText("正手高远球", "Clear")),
    DRIVE("drive", BilingualText("平抽快挡", "Flat Drive"));

    fun fullTitle(lang: AppLanguage): String = when (this) {
        SMASH -> if (lang == AppLanguage.ZH) "正手杀球" else "Forehand Smash"
        CLEAR -> if (lang == AppLanguage.ZH) "正手高远球" else "Forehand Clear"
        DRIVE -> if (lang == AppLanguage.ZH) "平抽快挡" else "Flat Drive"
    }
}

enum class ShuttleColorMode(val code: String, val label: BilingualText) {
    BOTH("both", BilingualText("🏸 白/黄球", "🏸 White/Yellow")),
    WHITE("white", BilingualText("⚪ 纯白球", "⚪ White")),
    YELLOW("yellow", BilingualText("🟡 荧光黄球", "🟡 Yellow"))
}

enum class HandPreference(val label: BilingualText) {
    AUTO(BilingualText("智能识别挥拍手", "Auto Arm")),
    RIGHT(BilingualText("固定右手", "Right Hand")),
    LEFT(BilingualText("固定左手", "Left Hand"))
}

enum class SwingPhase(val label: BilingualText) {
    WARMUP(BilingualText("⏳ 锁定人体比例尺...", "⏳ Locking Body Scale...")),
    IDLE(BilingualText("● 待命（挥拍击球测双速）", "● Ready (Swing & Hit Shuttle)")),
    SWINGING(BilingualText("⚡ 捕捉挥拍与出球中...", "⚡ Capturing Swing & Shuttle...")),
    FOLLOW_THROUGH(BilingualText("🎯 追踪弹道与随挥...", "🎯 Tracking Shuttle & Follow..."))
}

data class Point2D(
    val x: Float,
    val y: Float,
    val visibility: Float = 1f,
    val jumped: Boolean = false
)

data class Point3D(
    val x: Float,
    val y: Float,
    val z: Float,
    val visibility: Float = 1f
)

data class TrailPoint(
    val xNorm: Float,
    val yNorm: Float,
    val speedKmh: Float,
    val timestampMs: Long
)

data class ShuttleFlightSummary(
    val trackId: String,
    val v0Kmh: Float,
    val v0Ms: Float,
    val endKmh: Float,
    val launchDeg: Int,
    val startTsMs: Long,
    val lastTsMs: Long,
    val points: List<TrailPoint>
)

data class DimensionScore(
    val key: String,
    val name: BilingualText,
    val shortAxisLabel: BilingualText,
    val maxScore: Int,
    val score: Int,
    val metricsText: BilingualText,
    val explanation: BilingualText
)

data class CurveSample(
    val relativeMs: Int,
    val racketKmh: Float,
    val wristKmh: Float,
    val shuttleKmh: Float?,
    val isPeak: Boolean
)

data class SwingRecord(
    val id: Int,
    val timeStr: String,
    val dateStr: String,
    val strokeType: StrokeType,
    val peakSpeedKmh: Float,
    val peakSpeedMs: Float,
    val shuttleSpeedKmh: Float,
    val shuttleSpeedMs: Float,
    val shuttleEndKmh: Float,
    val shuttleMeasured: Boolean,
    val smashFactor: Float,
    val wristSpeedKmh: Float,
    val whipGain: Float,
    val peakAccelMs2: Int,
    val totalScore: Int,
    val gradeLetter: String,
    val gradeLabel: BilingualText,
    val breakdown: List<DimensionScore>,
    val issues: List<BilingualText>,
    val curvePoints: List<CurveSample>
)

data class FrameTelemetry(
    val timestampMs: Long,
    val dtS: Float,
    val imageAspectWH: Float,
    val isGlitch: Boolean,
    val clippedTop: Boolean,
    val isSimulated: Boolean,
    val resolvedArmRight: Boolean,
    val landmarks2D: List<Point2D>,
    val domS: Point2D,
    val domE: Point2D,
    val domW: Point2D,
    val domH: Point2D,
    val nonS: Point2D,
    val tipNorm: Point2D,
    val shoulderAxisX: Float,
    val shoulderAxisY: Float,
    val hasShoulderAxis: Boolean,
    val wlmDomWX: Float?,
    val wlmNonSX: Float?,
    val elbowDeg: Float,
    val shoulderDeg: Float,
    val shoulderAzimuthDeg: Float,
    val viewAngleDeg: Int,
    val shoulderSpanM: Float,
    val wristSpeedKmh: Float,
    val racketSpeedKmh: Float,
    val wristSpeedMs: Float,
    val racketSpeedMs: Float,
    val accelMs2: Float,
    val armLenNorm: Float,
    val bodyMidXNorm: Float,
    val bodyMidYNorm: Float
)

data class UpdateInfo(
    val latestVersion: String,
    val releaseTitle: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val releasePageUrl: String,
    val hasNewerVersion: Boolean
)
