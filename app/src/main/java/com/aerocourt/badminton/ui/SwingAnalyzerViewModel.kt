package com.aerocourt.badminton.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aerocourt.badminton.audio.CoachVoiceFeedback
import com.aerocourt.badminton.engine.SwingBiomechanicsEngine
import com.aerocourt.badminton.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.*

data class UiState(
    val engineStatus: String = "正在初始化骨骼视觉引擎...",
    val isFrontCamera: Boolean = false, // Default to higher-FPS rear main/wide camera on phone!
    val voiceEnabled: Boolean = true,
    val strokeType: StrokeType = StrokeType.SMASH,
    val handPref: HandPreference = HandPreference.AUTO,
    val userHeightCm: Float = 175f,
    val racketLengthCm: Float = 67.5f,
    val triggerSpeedKmh: Float = 30f,
    val phase: SwingPhase = SwingPhase.IDLE,
    val fps: Int = 30,
    val currentFrame: FrameTelemetry? = null,
    val trail: List<TrailPoint> = emptyList(),
    val swings: List<SwingRecord> = emptyList(),
    val fastestSwing: SwingRecord? = null,
    val selectedSwing: SwingRecord? = null,
    val transientHint: String? = null,
    val isSimulating: Boolean = false
)

class SwingAnalyzerViewModel(application: Application) : AndroidViewModel(application) {
    private val engine = SwingBiomechanicsEngine()
    private val voice = CoachVoiceFeedback(application)
    private var simJob: Job? = null

    private val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    fun updateEngineStatus(status: String) {
        _uiState.update { it.copy(engineStatus = status) }
    }

    fun toggleCameraLens() {
        val now = System.currentTimeMillis()
        engine.reset(resetScale = true, warmupMs = 1500L, nowMs = now)
        _uiState.update {
            it.copy(
                isFrontCamera = !it.isFrontCamera,
                trail = emptyList(),
                currentFrame = null,
                transientHint = "已切换摄像头，正在重新锁定人体比例尺..."
            )
        }
    }

    fun toggleVoice() {
        _uiState.update { it.copy(voiceEnabled = !it.voiceEnabled) }
    }

    fun setStrokeType(type: StrokeType) {
        _uiState.update { it.copy(strokeType = type) }
    }

    fun setHandPref(pref: HandPreference) {
        _uiState.update { it.copy(handPref = pref) }
    }

    fun setHeightCm(h: Float) {
        engine.triggerRecalibration(System.currentTimeMillis())
        _uiState.update { it.copy(userHeightCm = h.coerceIn(120f, 225f)) }
    }

    fun recalibrate() {
        engine.triggerRecalibration(System.currentTimeMillis())
        _uiState.update { it.copy(transientHint = "✅ 已重新触发空间比例尺标定，请自然站立 1 秒") }
    }

    fun selectSwing(record: SwingRecord) {
        _uiState.update { it.copy(selectedSwing = record) }
    }

    fun clearHistory() {
        _uiState.update { it.copy(swings = emptyList(), fastestSwing = null, selectedSwing = null) }
    }

    fun onLivePoseDetected(
        lm2D: List<Point2D>,
        world3D: List<Point3D>?,
        timestampMs: Long,
        aspectRatioWH: Float
    ) {
        if (_uiState.value.isSimulating) return
        processFrameInternal(lm2D, world3D, timestampMs, aspectRatioWH, isSimulated = false)
    }

    private fun processFrameInternal(
        lm2D: List<Point2D>,
        world3D: List<Point3D>?,
        timestampMs: Long,
        aspectRatioWH: Float,
        isSimulated: Boolean
    ) {
        val st = _uiState.value
        val out = engine.processPoseFrame(
            raw2D = lm2D,
            raw3D = world3D,
            timestampMs = timestampMs,
            aspectRatioWH = aspectRatioWH,
            userHeightCm = st.userHeightCm,
            racketLengthCm = st.racketLengthCm,
            triggerSpeedKmh = st.triggerSpeedKmh,
            strokeType = st.strokeType,
            handPref = st.handPref,
            isSimulated = isSimulated
        ) ?: return

        val updatedTrail = (st.trail + if (!out.telemetry.isGlitch) {
            listOf(TrailPoint(out.telemetry.tipNorm.x, out.telemetry.tipNorm.y, out.telemetry.racketSpeedKmh, timestampMs))
        } else emptyList()).filter { timestampMs - it.timestampMs < 620L }

        val newSwing = out.completedSwing
        if (newSwing != null) {
            val isNewMax = st.fastestSwing == null || newSwing.peakSpeedKmh > st.fastestSwing.peakSpeedKmh
            voice.announceSwing(newSwing, isNewMax, st.voiceEnabled)
            _uiState.update { cur ->
                cur.copy(
                    phase = out.phase,
                    fps = engine.measuredFps.roundToInt(),
                    currentFrame = out.telemetry,
                    trail = updatedTrail,
                    swings = listOf(newSwing) + cur.swings,
                    fastestSwing = if (isNewMax) newSwing else cur.fastestSwing,
                    selectedSwing = newSwing,
                    transientHint = out.transientHint
                )
            }
        } else {
            _uiState.update { cur ->
                cur.copy(
                    phase = out.phase,
                    fps = engine.measuredFps.roundToInt(),
                    currentFrame = out.telemetry,
                    trail = updatedTrail,
                    transientHint = out.transientHint ?: cur.transientHint
                )
            }
        }
    }

    // Built-in Physics Archetype Simulator (works even on Emulator or without camera!)
    fun runBuiltInDemo(preset: String) {
        simJob?.cancel()
        simJob = viewModelScope.launch {
            _uiState.update { it.copy(isSimulating = true, trail = emptyList(), transientHint = "正在运行 AI 标准/业余挥拍仿真...") }
            var simClockMs = System.currentTimeMillis()
            engine.reset(resetScale = true, warmupMs = 0L, nowMs = simClockMs)

            val totalSteps = 64
            for (step in 0..totalSteps) {
                simClockMs += 16L
                val progress = step / totalSteps.toFloat()
                val lm = generateSimLandmarks(preset, progress, _uiState.value.userHeightCm)
                processFrameInternal(lm, null, simClockMs, aspectRatioWH = 9f / 16f, isSimulated = true)
                delay(16L)
            }
            _uiState.update { it.copy(isSimulating = false, transientHint = "仿真演示完成，可查看下方 100 分诊断报告") }
        }
    }

    private fun generateSimLandmarks(preset: String, progress: Float, heightCm: Float): List<Point2D> {
        val aspect = 9f / 16f
        val heightM = heightCm / 100f
        val ppm = 0.62f / heightM
        val hipCenterX = 0.48f * aspect
        val hipCenterY = 0.68f
        val torsoLen = 0.288f * heightM * ppm
        val upperLen = 0.186f * heightM * ppm
        val foreLen = 0.146f * heightM * ppm

        val maxTurn = if (preset == "pro") 62f else if (preset == "club") 30f else 6f
        val startSh = if (preset == "amateur") 85f else 110f
        val prepSh = if (preset == "pro") 196f else if (preset == "club") 184f else 58f
        val impSh = if (preset == "pro") 292f else if (preset == "club") 294f else -8f
        val folSh = if (preset == "pro") 498f else if (preset == "club") 446f else -2f
        val prepEl = if (preset == "pro") 68f else if (preset == "club") 98f else 126f
        val impEl = if (preset == "pro") 173f else if (preset == "club") 152f else 118f
        val folEl = if (preset == "pro") 215f else if (preset == "club") 188f else 114f
        val tPrep = 0.35f
        val tImp = if (preset == "pro") 0.47f else 0.51f
        val wPrep = if (preset == "pro") -1.05f else if (preset == "club") -0.70f else -0.22f
        val wImp = if (preset == "pro") 0.58f else if (preset == "club") 0.32f else 0.14f

        val turnDeg: Float
        val upperDeg: Float
        val elDeg: Float
        val wristSnap: Float

        if (progress <= tPrep) {
            val u = sin((progress / tPrep) * (PI.toFloat() / 2f))
            turnDeg = -maxTurn * u
            upperDeg = startSh + (prepSh - startSh) * u
            elDeg = 148f + (prepEl - 148f) * u
            wristSnap = wPrep * u
        } else if (progress <= tImp) {
            val u = (progress - tPrep) / (tImp - tPrep)
            val acc = u.pow(if (preset == "pro") 1.82f else 1.45f)
            turnDeg = -maxTurn + maxTurn * 1.15f * acc
            upperDeg = prepSh + (impSh - prepSh) * acc
            elDeg = prepEl + (impEl - prepEl) * u.pow(0.78f)
            wristSnap = wPrep + (wImp - wPrep) * u.pow(if (preset == "pro") 2.1f else 1.35f)
        } else {
            val u = ((progress - tImp) / 0.38f).coerceIn(0f, 1f)
            val dec = 1f - (1f - u).pow(1.55f)
            turnDeg = maxTurn * 0.15f + maxTurn * 0.40f * dec
            upperDeg = impSh + (folSh - impSh) * dec
            elDeg = impEl + (folEl - impEl) * dec
            wristSnap = wImp + 0.10f * dec
        }

        val neckX = hipCenterX
        val neckY = hipCenterY - torsoLen
        val nose = Point2D(neckX / aspect, neckY - 0.11f * heightM * ppm)
        val halfSh = 0.118f * heightM * ppm
        val projHalf = halfSh * max(0.24f, cos(turnDeg * PI.toFloat() / 180f))

        val domSX = neckX + projHalf * 0.65f; val domSY = neckY + 0.01f
        val nonSX = neckX - projHalf * 0.95f; val nonSY = neckY + 0.012f
        val uRad = upperDeg * PI.toFloat() / 180f
        val domEX = domSX + cos(uRad) * upperLen
        val domEY = domSY + sin(uRad) * upperLen

        val backAng = atan2(domSY - domEY, domSX - domEX)
        val foreAng = backAng + (elDeg * PI.toFloat() / 180f)
        val domWX = domEX + cos(foreAng) * foreLen
        val domWY = domEY + sin(foreAng) * foreLen
        val rAng = foreAng + wristSnap
        val domIX = domWX + cos(rAng) * (0.048f * heightM * ppm)
        val domIY = domWY + sin(rAng) * (0.048f * heightM * ppm)

        val out = MutableList(33) { Point2D(0.5f, 0.5f, 0.98f) }
        out[0] = nose
        out[12] = Point2D(domSX / aspect, domSY)
        out[14] = Point2D(domEX / aspect, domEY)
        out[16] = Point2D(domWX / aspect, domWY)
        out[20] = Point2D(domIX / aspect, domIY)
        out[11] = Point2D(nonSX / aspect, nonSY)
        out[13] = Point2D((nonSX - 0.04f) / aspect, nonSY + upperLen * 0.8f)
        out[15] = Point2D((nonSX - 0.06f) / aspect, nonSY + upperLen * 1.4f)
        out[24] = Point2D((hipCenterX + halfSh * 0.6f) / aspect, hipCenterY)
        out[23] = Point2D((hipCenterX - halfSh * 0.6f) / aspect, hipCenterY)
        return out
    }

    fun shareCsvReport(context: Context) {
        val list = _uiState.value.swings
        if (list.isEmpty()) return
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "AeroCourt_Swing_Report.csv")
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("拍序,时间,技术类型,拍头峰值速度(km/h),理论球速(km/h),手腕速度(km/h),鞭打增益,总分(100分),等级,架拍(20),发力链(20),高点伸展(25),闪动爆发(20),随挥稳定(15),诊断建议")
        for (sw in list.reversed()) {
            val scores = sw.breakdown.joinToString(",") { it.score.toString() }
            val advice = (if (sw.issues.isEmpty()) "动作标准" else sw.issues.joinToString("；")).replace("\"", "\"\"")
            sb.appendLine("${sw.id},${sw.timeStr},${sw.strokeType.displayName},${sw.peakSpeedKmh},${sw.estShuttleKmh},${sw.wristSpeedKmh},${sw.whipGain},${sw.totalScore},${sw.gradeLetter},$scores,\"$advice\"")
        }
        file.writeText(sb.toString(), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "导出羽毛球挥拍测速与评分报告"))
    }

    override fun onCleared() {
        super.onCleared()
        voice.shutdown()
    }
}
