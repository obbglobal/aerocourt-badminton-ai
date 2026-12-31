package com.aerocourt.badminton.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aerocourt.badminton.audio.CoachVoiceFeedback
import com.aerocourt.badminton.engine.ShuttlecockTracker
import com.aerocourt.badminton.engine.SwingBiomechanicsEngine
import com.aerocourt.badminton.i18n.AppStrings
import com.aerocourt.badminton.model.*
import com.aerocourt.badminton.share.SocialPosterGenerator
import com.aerocourt.badminton.update.AppUpdateChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.*

data class UiState(
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val activeLanguage: AppLanguage = AppLanguage.fromSystemLocale(),
    val engineStatus: BilingualText = BilingualText("正在初始化 V3 球速与骨骼引擎...", "Initializing V3 Shuttle & Pose Engine..."),
    val isFrontCamera: Boolean = false,
    val cameraStageExpanded: Boolean = false,
    val voiceEnabled: Boolean = true,
    val strokeType: StrokeType = StrokeType.SMASH,
    val shuttleColorMode: ShuttleColorMode = ShuttleColorMode.BOTH,
    val handPref: HandPreference = HandPreference.AUTO,
    val userHeightCm: Float = 175f,
    val racketLengthCm: Float = 67.5f,
    val triggerSpeedKmh: Float = 30f,
    val phase: SwingPhase = SwingPhase.IDLE,
    val fps: Int = 30,
    val currentFrame: FrameTelemetry? = null,
    val liveShuttleKmh: Float = 0f,
    val trail: List<TrailPoint> = emptyList(),
    val shuttleTrail: List<TrailPoint> = emptyList(),
    val swings: List<SwingRecord> = emptyList(),
    val fastestSwing: SwingRecord? = null,
    val fastestShuttle: SwingRecord? = null,
    val standaloneMaxShuttleKmh: Float = 0f,
    val selectedSwing: SwingRecord? = null,
    val transientHint: BilingualText? = null,
    val isSimulating: Boolean = false,
    val posterPreviewBitmap: Bitmap? = null,
    val availableUpdate: UpdateInfo? = null,
    val showUpdateDialog: Boolean = false
)

class SwingAnalyzerViewModel(application: Application) : AndroidViewModel(application) {
    private val prefs = application.getSharedPreferences("aerocourt_prefs", Context.MODE_PRIVATE)
    private val engine = SwingBiomechanicsEngine()
    private val shuttleTracker = ShuttlecockTracker()
    private val voice = CoachVoiceFeedback(application)
    private var simJob: Job? = null

    private val initialMode = LanguageMode.fromPref(prefs.getString("lang_mode", LanguageMode.AUTO.prefValue))
    private val initialLang = resolveLanguage(initialMode, null)

    private val _uiState = MutableStateFlow(
        UiState(
            languageMode = initialMode,
            activeLanguage = initialLang
        )
    )
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    init {
        checkForAppUpdate(manual = false)
    }

    private fun resolveLanguage(mode: LanguageMode, systemLocale: Locale?): AppLanguage = when (mode) {
        LanguageMode.ZH -> AppLanguage.ZH
        LanguageMode.EN -> AppLanguage.EN
        LanguageMode.AUTO -> AppLanguage.fromSystemLocale(systemLocale)
    }

    fun onSystemLocaleChanged(systemLocale: Locale) {
        _uiState.update { cur ->
            if (cur.languageMode == LanguageMode.AUTO) {
                cur.copy(activeLanguage = AppLanguage.fromSystemLocale(systemLocale))
            } else cur
        }
    }

    fun setLanguageMode(mode: LanguageMode, currentSystemLocale: Locale? = null) {
        prefs.edit().putString("lang_mode", mode.prefValue).apply()
        val resolved = resolveLanguage(mode, currentSystemLocale)
        val msg = when (mode) {
            LanguageMode.ZH -> BilingualText("已切换为中文界面与中文语音播报", "Switched to Chinese")
            LanguageMode.EN -> BilingualText("Switched to English UI & Voice", "Switched to English UI & Voice")
            LanguageMode.AUTO -> BilingualText("已恢复跟随系统语言（中文）", "Following OS system language (English)")
        }
        _uiState.update { it.copy(languageMode = mode, activeLanguage = resolved, transientHint = msg) }
    }

    fun updateEngineStatus(status: BilingualText) {
        _uiState.update { it.copy(engineStatus = status) }
    }

    fun toggleCameraLens() {
        val now = System.currentTimeMillis()
        engine.reset(resetScale = true, warmupMs = 1500L, nowMs = now)
        shuttleTracker.reset()
        _uiState.update {
            it.copy(
                isFrontCamera = !it.isFrontCamera,
                trail = emptyList(),
                shuttleTrail = emptyList(),
                liveShuttleKmh = 0f,
                currentFrame = null,
                transientHint = BilingualText("已切换摄像头，正在重新锁定比例尺...", "Camera switched — re-locking scale...")
            )
        }
    }

    fun toggleCameraStageExpanded() {
        _uiState.update { it.copy(cameraStageExpanded = !it.cameraStageExpanded) }
    }

    fun toggleVoice() {
        _uiState.update { it.copy(voiceEnabled = !it.voiceEnabled) }
    }

    fun setStrokeType(type: StrokeType) {
        _uiState.update { it.copy(strokeType = type) }
    }

    fun cycleShuttleColorMode() {
        val next = when (_uiState.value.shuttleColorMode) {
            ShuttleColorMode.BOTH -> ShuttleColorMode.WHITE
            ShuttleColorMode.WHITE -> ShuttleColorMode.YELLOW
            ShuttleColorMode.YELLOW -> ShuttleColorMode.BOTH
        }
        _uiState.update { it.copy(shuttleColorMode = next) }
    }

    fun recalibrate() {
        engine.triggerRecalibration(System.currentTimeMillis())
        shuttleTracker.reset()
        _uiState.update {
            it.copy(
                transientHint = BilingualText(
                    "✅ 已重新触发空间比例尺标定，请自然站立 1 秒",
                    "✅ Scale recalibration started — stand naturally for 1s"
                )
            )
        }
    }

    fun selectSwing(record: SwingRecord) {
        _uiState.update { it.copy(selectedSwing = record) }
    }

    fun clearHistory() {
        _uiState.update {
            it.copy(
                swings = emptyList(),
                fastestSwing = null,
                fastestShuttle = null,
                standaloneMaxShuttleKmh = 0f,
                selectedSwing = null,
                shuttleTrail = emptyList(),
                posterPreviewBitmap = null
            )
        }
    }

    // Runs on background CameraX Analyzer thread for zero-jank 60fps optical shuttle tracking!
    fun onCameraBitmapFrame(uprightBitmap: Bitmap, timestampMs: Long) {
        val st = _uiState.value
        if (st.isSimulating) return
        val flight = shuttleTracker.processCameraBitmap(
            uprightBitmap = uprightBitmap,
            timestampMs = timestampMs,
            normUnitsPerMeter = engine.normUnitsPerMeter,
            poseTelemetry = st.currentFrame,
            colorMode = st.shuttleColorMode
        )
        if (flight != null) {
            _uiState.update { cur ->
                val newStandalone = if (flight.v0Kmh > cur.standaloneMaxShuttleKmh) flight.v0Kmh else cur.standaloneMaxShuttleKmh
                cur.copy(
                    liveShuttleKmh = flight.v0Kmh,
                    shuttleTrail = flight.points,
                    standaloneMaxShuttleKmh = newStandalone
                )
            }
        } else if (shuttleTracker.liveShuttleKmh == 0f && st.liveShuttleKmh != 0f) {
            _uiState.update { it.copy(liveShuttleKmh = 0f, shuttleTrail = emptyList()) }
        }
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
            latestOpticalShuttle = shuttleTracker.latestConfirmedFlight,
            isSimulated = isSimulated
        ) ?: return

        val updatedTrail = (st.trail + if (!out.telemetry.isGlitch) {
            listOf(TrailPoint(out.telemetry.tipNorm.x, out.telemetry.tipNorm.y, out.telemetry.racketSpeedKmh, timestampMs))
        } else emptyList()).filter { timestampMs - it.timestampMs < 620L }

        val newSwing = out.completedSwing
        if (newSwing != null) {
            val isNewMaxShuttle = st.fastestShuttle == null || newSwing.shuttleSpeedKmh > st.fastestShuttle.shuttleSpeedKmh
            val isNewMaxRacket = st.fastestSwing == null || newSwing.peakSpeedKmh > st.fastestSwing.peakSpeedKmh
            voice.announceSwing(newSwing, isNewMaxShuttle || isNewMaxRacket, st.voiceEnabled, st.activeLanguage)
            _uiState.update { cur ->
                cur.copy(
                    phase = out.phase,
                    fps = engine.measuredFps.roundToInt(),
                    currentFrame = out.telemetry,
                    liveShuttleKmh = newSwing.shuttleSpeedKmh,
                    trail = updatedTrail,
                    shuttleTrail = shuttleTracker.activeFlightTrail,
                    swings = listOf(newSwing) + cur.swings,
                    fastestSwing = if (isNewMaxRacket) newSwing else cur.fastestSwing,
                    fastestShuttle = if (isNewMaxShuttle) newSwing else cur.fastestShuttle,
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
                    liveShuttleKmh = shuttleTracker.liveShuttleKmh,
                    trail = updatedTrail,
                    shuttleTrail = shuttleTracker.activeFlightTrail.filter { timestampMs - it.timestampMs < 1300L },
                    transientHint = out.transientHint ?: cur.transientHint
                )
            }
        }
    }

    // V3 Built-in Swing + Ballistic Shuttlecock Simulator
    fun runBuiltInDemo(preset: String) {
        simJob?.cancel()
        simJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSimulating = true,
                    trail = emptyList(),
                    shuttleTrail = emptyList(),
                    transientHint = BilingualText(
                        "正在运行 V3 实弹羽毛球测速与骨骼仿真...",
                        "Running V3 ballistic shuttlecock + 3D swing simulation..."
                    )
                )
            }
            var simClockMs = System.currentTimeMillis()
            val startSimMs = simClockMs
            engine.reset(resetScale = true, warmupMs = 0L, nowMs = simClockMs)
            shuttleTracker.reset()

            val v0Kmh = when (preset) {
                "pro" -> 318.4f
                "club" -> 186.5f
                else -> 58.2f
            }
            val launchDeg = when (preset) {
                "pro" -> -13f
                "club" -> 15f
                else -> 4f
            }
            val tImpact = if (preset == "pro") 0.47f else 0.51f
            val simShuttlePts = mutableListOf<TrailPoint>()

            val totalSteps = 64
            for (step in 0..totalSteps) {
                simClockMs += 16L
                val progress = step / totalSteps.toFloat()
                val lm = generateSimLandmarks(preset, progress, _uiState.value.userHeightCm)

                if (progress >= tImpact) {
                    val dtFly = (progress - tImpact) * 1.04f
                    val v0Ms = v0Kmh / 3.6f
                    val distM = ln(1f + ShuttlecockTracker.SHUTTLE_DRAG_K * v0Ms * dtFly) / ShuttlecockTracker.SHUTTLE_DRAG_K
                    val rad = launchDeg * PI.toFloat() / 180f
                    val sx = (0.52f + cos(rad) * distM * 0.24f).coerceIn(0.04f, 0.96f)
                    val sy = (0.28f - sin(rad) * distM * 0.16f + 0.5f * 9.81f * dtFly * dtFly * 0.16f).coerceIn(0.05f, 0.94f)
                    val instV = (v0Ms / (1f + ShuttlecockTracker.SHUTTLE_DRAG_K * v0Ms * dtFly)) * 3.6f
                    simShuttlePts.add(TrailPoint(sx, sy, instV, simClockMs))

                    if (simShuttlePts.size >= 3) {
                        shuttleTracker.recordSimulatedFlight(
                            ShuttleFlightSummary(
                                trackId = "sim_$preset",
                                v0Kmh = v0Kmh,
                                v0Ms = (v0Ms * 10f).roundToInt() / 10f,
                                endKmh = (instV * 10f).roundToInt() / 10f,
                                launchDeg = launchDeg.roundToInt(),
                                startTsMs = startSimMs + 420L,
                                lastTsMs = simClockMs,
                                points = simShuttlePts.toList()
                            )
                        )
                    }
                }

                processFrameInternal(lm, null, simClockMs, aspectRatioWH = 9f / 16f, isSimulated = true)
                delay(16L)
            }
            _uiState.update {
                it.copy(
                    isSimulating = false,
                    transientHint = BilingualText(
                        "V3 实弹仿真完成！已测出羽毛球初速与挥拍评分",
                        "V3 Demo complete! Shuttle V₀ & 100-pt score locked"
                    )
                )
            }
        }
    }

    private fun generateSimLandmarks(preset: String, progress: Float, heightCm: Float): List<Point2D> {
        val aspect = 9f / 16f
        val heightM = heightCm / 100f
        val ppm = 0.62f / heightM
        val hipCenterX = 0.42f * aspect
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

    fun openSocialPosterPreview() {
        val st = _uiState.value
        val target = st.selectedSwing ?: st.fastestShuttle ?: st.fastestSwing
        if (target == null) {
            _uiState.update {
                it.copy(
                    transientHint = BilingualText(
                        AppStrings.noSwingToShareHint(AppLanguage.ZH),
                        AppStrings.noSwingToShareHint(AppLanguage.EN)
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                SocialPosterGenerator.renderTrainingPoster(
                    record = target,
                    fastestShuttle = st.fastestShuttle,
                    totalSessionSwings = st.swings.size,
                    lang = st.activeLanguage
                )
            }
            _uiState.update { it.copy(posterPreviewBitmap = bmp) }
        }
    }

    fun dismissPosterPreview() {
        _uiState.update { it.copy(posterPreviewBitmap = null) }
    }

    fun confirmSharePoster(context: Context) {
        val st = _uiState.value
        val target = st.selectedSwing ?: st.fastestShuttle ?: st.fastestSwing ?: return
        viewModelScope.launch {
            val bmp = st.posterPreviewBitmap ?: withContext(Dispatchers.Default) {
                SocialPosterGenerator.renderTrainingPoster(
                    record = target,
                    fastestShuttle = st.fastestShuttle,
                    totalSessionSwings = st.swings.size,
                    lang = st.activeLanguage
                )
            }
            SocialPosterGenerator.sharePosterToSocialMedia(context, bmp, target, st.activeLanguage)
        }
    }

    fun shareCsvReport(context: Context) {
        val st = _uiState.value
        val list = st.swings
        if (list.isEmpty()) return
        val lang = st.activeLanguage
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val file = File(dir, "AeroCourt_V3_Report.csv")
        val sb = StringBuilder("\uFEFF")
        if (lang == AppLanguage.ZH) {
            sb.appendLine("拍序,时间,技术类型,羽毛球球速(km/h),测速方式,传递效率(SmashFactor),拍头峰值速度(km/h),手腕速度(km/h),鞭打增益,总分(100分),等级,架拍(20),发力链(20),高点伸展(25),闪动爆发(20),随挥稳定(15),诊断建议")
        } else {
            sb.appendLine("Shot#,Time,Stroke,ShuttleSpeed(km/h),Method,SmashFactor,RacketSpeed(km/h),WristSpeed(km/h),WhipGain,Score(100),Grade,Prep(20),Chain(20),Impact(25),Snap(20),Follow(15),CoachAdvice")
        }
        for (sw in list.reversed()) {
            val scores = sw.breakdown.joinToString(",") { it.score.toString() }
            val modeTxt = when {
                sw.shuttleMeasured && lang == AppLanguage.ZH -> "光学实测"
                sw.shuttleMeasured -> "Optical"
                lang == AppLanguage.ZH -> "空挥推算"
                else -> "AeroEst"
            }
            val defaultOk = if (lang == AppLanguage.ZH) "动作标准" else "Pro Mechanics"
            val sep = if (lang == AppLanguage.ZH) "；" else "; "
            val advice = (if (sw.issues.isEmpty()) defaultOk else sw.issues.joinToString(sep) { it.get(lang) }).replace("\"", "\"\"")
            sb.appendLine("${sw.id},${sw.timeStr},${sw.strokeType.fullTitle(lang)},${sw.shuttleSpeedKmh},$modeTxt,${sw.smashFactor},${sw.peakSpeedKmh},${sw.wristSpeedKmh},${sw.whipGain},${sw.totalScore},${sw.gradeLetter},$scores,\"$advice\"")
        }
        file.writeText(sb.toString(), Charsets.UTF_8)

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val title = if (lang == AppLanguage.ZH) "导出羽毛球球速与挥拍报告" else "Export AeroCourt V3 CSV Report"
        context.startActivity(Intent.createChooser(intent, title))
    }

    fun checkForAppUpdate(manual: Boolean) {
        viewModelScope.launch {
            val info = AppUpdateChecker.checkLatestRelease()
            if (info == null) {
                if (manual) {
                    _uiState.update {
                        it.copy(
                            transientHint = BilingualText(
                                AppStrings.updateCheckFailed(AppLanguage.ZH),
                                AppStrings.updateCheckFailed(AppLanguage.EN)
                            )
                        )
                    }
                }
                return@launch
            }
            if (info.hasNewerVersion) {
                _uiState.update { it.copy(availableUpdate = info, showUpdateDialog = true) }
            } else if (manual) {
                _uiState.update {
                    it.copy(
                        availableUpdate = info,
                        transientHint = BilingualText(
                            AppStrings.updateCurrentLatest(AppLanguage.ZH, APP_VERSION_NAME),
                            AppStrings.updateCurrentLatest(AppLanguage.EN, APP_VERSION_NAME)
                        )
                    )
                }
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun downloadUpdateNow(context: Context) {
        val info = _uiState.value.availableUpdate ?: return
        val enqueued = AppUpdateChecker.startApkDownload(context, info)
        _uiState.update {
            it.copy(
                showUpdateDialog = false,
                transientHint = if (enqueued) {
                    BilingualText(
                        AppStrings.updateDownloadingHint(AppLanguage.ZH, info.latestVersion),
                        AppStrings.updateDownloadingHint(AppLanguage.EN, info.latestVersion)
                    )
                } else null
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        voice.shutdown()
    }
}
