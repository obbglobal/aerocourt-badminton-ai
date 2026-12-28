package com.aerocourt.badminton.model

enum class StrokeType(val code: String, val displayName: String) {
    SMASH("smash", "正手杀球"),
    CLEAR("clear", "正手高远球"),
    DRIVE("drive", "平抽快挡")
}

enum class HandPreference(val displayName: String) {
    AUTO("智能识别挥拍手"),
    RIGHT("固定右手"),
    LEFT("固定左手")
}

enum class SwingPhase(val label: String) {
    WARMUP("⏳ 正在锁定人体比例尺..."),
    IDLE("● 待命监测中（请做完整挥拍）"),
    SWINGING("⚡ 捕捉挥拍加速中..."),
    FOLLOW_THROUGH("🎯 捕捉随挥卸力...")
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

data class DimensionScore(
    val key: String,
    val name: String,
    val maxScore: Int,
    val score: Int,
    val metricsText: String,
    val explanation: String
)

data class CurveSample(
    val relativeMs: Int,
    val racketKmh: Float,
    val wristKmh: Float,
    val isPeak: Boolean
)

data class SwingRecord(
    val id: Int,
    val timeStr: String,
    val strokeType: StrokeType,
    val peakSpeedKmh: Float,
    val peakSpeedMs: Float,
    val estShuttleKmh: Int,
    val wristSpeedKmh: Float,
    val whipGain: Float,
    val peakAccelMs2: Int,
    val totalScore: Int,
    val gradeLetter: String,
    val gradeLabel: String,
    val breakdown: List<DimensionScore>,
    val issues: List<String>,
    val curvePoints: List<CurveSample>
)

data class FrameTelemetry(
    val timestampMs: Long,
    val dtS: Float,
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
