package com.aerocourt.badminton.ui

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aerocourt.badminton.engine.PoseLandmarkerHelper
import com.aerocourt.badminton.i18n.AppStrings
import com.aerocourt.badminton.model.*
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

private val BgDark = Color(0xFF090E1A)
private val PanelDark = Color(0xFF111827)
private val PanelAlt = Color(0xFF172136)
private val Emerald = Color(0xFF10B981)
private val Cyan = Color(0xFF06B6D4)
private val Gold = Color(0xFFF59E0B)
private val LimeVolt = Color(0xFFA3E635)
private val TextMain = Color(0xFFF1F5F9)
private val TextSub = Color(0xFF94A3B8)

@Composable
fun AeroCourtScreen(
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    viewModel: SwingAnalyzerViewModel
) {
    val state by viewModel.uiState.collectAsState()
    val lang = state.activeLanguage
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentSystemLocale = remember(configuration) {
        val locales = configuration.locales
        if (!locales.isEmpty) locales.get(0) else Locale.getDefault()
    }
    LaunchedEffect(currentSystemLocale) {
        viewModel.onSystemLocaleChanged(currentSystemLocale)
    }

    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    val landmarkerHelper = remember {
        PoseLandmarkerHelper(
            context = context,
            onBitmapFrame = { bmp, ts ->
                viewModel.onCameraBitmapFrame(bmp, ts)
            },
            onResult = { lm2D, world3D, ts, imgAspectWH ->
                viewModel.onLivePoseDetected(lm2D, world3D, ts, imgAspectWH)
            },
            onStatusChange = viewModel::updateEngineStatus
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            landmarkerHelper.close()
            cameraExecutor.shutdown()
        }
    }

    LaunchedEffect(hasCameraPermission, state.isFrontCamera) {
        if (!hasCameraPermission) return@LaunchedEffect
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            provider.unbindAll()

            val selector = if (state.isFrontCamera) {
                CameraSelector.DEFAULT_FRONT_CAMERA
            } else {
                CameraSelector.DEFAULT_BACK_CAMERA
            }

            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }

            val analysis = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also { ia ->
                    ia.setAnalyzer(cameraExecutor) { proxy ->
                        landmarkerHelper.detectLiveStream(proxy, state.isFrontCamera)
                    }
                }

            try {
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(context))
    }

    // Social Media Watermarked Poster Preview & Share Modal
    state.posterPreviewBitmap?.let { bmp ->
        Dialog(onDismissRequest = viewModel::dismissPosterPreview) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(PanelDark)
                    .border(1.dp, LimeVolt.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                    .padding(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = AppStrings.posterDialogTitle(lang),
                    color = TextMain,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "AeroCourt V3 Poster",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0x3394A3B8), RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::dismissPosterPreview,
                        modifier = Modifier.weight(0.38f)
                    ) {
                        Text(AppStrings.closeBtn(lang), color = TextSub, fontSize = 12.5.sp)
                    }
                    Button(
                        onClick = { viewModel.confirmSharePoster(context) },
                        colors = ButtonDefaults.buttonColors(containerColor = LimeVolt),
                        modifier = Modifier.weight(0.62f)
                    ) {
                        Text(
                            AppStrings.shareNowBtn(lang),
                            color = Color(0xFF0A1A03),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    // In-App Auto-Update Dialog
    if (state.showUpdateDialog && state.availableUpdate != null) {
        val upd = state.availableUpdate!!
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdateDialog,
            containerColor = PanelDark,
            titleContentColor = TextMain,
            textContentColor = TextSub,
            title = {
                Text(AppStrings.updateAvailableTitle(lang, upd.latestVersion), fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    text = upd.releaseNotes.ifBlank { upd.releaseTitle },
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.downloadUpdateNow(context) },
                    colors = ButtonDefaults.buttonColors(containerColor = Emerald)
                ) {
                    Text(AppStrings.updateDownloadBtn(lang), color = Color(0xFF04130E), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUpdateDialog) {
                    Text(AppStrings.closeBtn(lang), color = TextSub)
                }
            }
        )
    }

    // Adaptive Screen Container (Small Phone / Tall Phone / Landscape / Foldable / Tablet)
    val screenW = configuration.screenWidthDp.dp
    val screenH = configuration.screenHeightDp.dp
    val isWideCockpit = screenW >= 600.dp || (screenW > screenH && screenW >= 480.dp)
    val isCompactPhone = !isWideCockpit && (screenW < 370.dp || screenH < 680.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        AdaptiveTopBar(
            state = state,
            lang = lang,
            isCompact = isCompactPhone,
            onSelectLanguageMode = { mode -> viewModel.setLanguageMode(mode, currentSystemLocale) },
            onToggleLens = viewModel::toggleCameraLens,
            onToggleVoice = viewModel::toggleVoice,
            onCheckUpdate = { viewModel.checkForAppUpdate(manual = true) }
        )

        if (isWideCockpit) {
            Row(modifier = Modifier.fillMaxSize()) {
                CameraStageBox(
                    state = state,
                    lang = lang,
                    hasCameraPermission = hasCameraPermission,
                    onRequestCameraPermission = onRequestCameraPermission,
                    previewView = previewView,
                    showExpandToggle = false,
                    onToggleExpand = viewModel::toggleCameraStageExpanded,
                    modifier = Modifier.weight(0.50f).fillMaxHeight()
                )
                AnalyticsDashboardPane(
                    state = state,
                    lang = lang,
                    isCompact = false,
                    context = context,
                    viewModel = viewModel,
                    modifier = Modifier.weight(0.50f).fillMaxHeight()
                )
            }
        } else {
            val camWeight = when {
                state.cameraStageExpanded -> 0.56f
                isCompactPhone -> 0.36f
                else -> 0.41f
            }
            CameraStageBox(
                state = state,
                lang = lang,
                hasCameraPermission = hasCameraPermission,
                onRequestCameraPermission = onRequestCameraPermission,
                previewView = previewView,
                showExpandToggle = true,
                onToggleExpand = viewModel::toggleCameraStageExpanded,
                modifier = Modifier.fillMaxWidth().weight(camWeight)
            )
            AnalyticsDashboardPane(
                state = state,
                lang = lang,
                isCompact = isCompactPhone,
                context = context,
                viewModel = viewModel,
                modifier = Modifier.fillMaxWidth().weight(1f - camWeight)
            )
        }
    }
}

@Composable
private fun AdaptiveTopBar(
    state: UiState,
    lang: AppLanguage,
    isCompact: Boolean,
    onSelectLanguageMode: (LanguageMode) -> Unit,
    onToggleLens: () -> Unit,
    onToggleVoice: () -> Unit,
    onCheckUpdate: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(PanelDark)
            .padding(horizontal = if (isCompact) 10.dp else 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = AppStrings.appTitle(lang),
                    color = TextMain,
                    fontSize = if (isCompact) 14.sp else 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(LimeVolt.copy(alpha = 0.18f))
                        .clickable(onClick = onCheckUpdate)
                        .padding(horizontal = 5.dp, vertical = 1.5.dp)
                ) {
                    Text(
                        text = if (state.availableUpdate?.hasNewerVersion == true) "v$APP_VERSION_NAME ●" else "v$APP_VERSION_NAME",
                        color = LimeVolt,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Text(
                text = state.engineStatus.get(lang),
                color = Emerald,
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LanguageSegmentedControl(
                languageMode = state.languageMode,
                activeLanguage = lang,
                onSelect = onSelectLanguageMode
            )
            SmallActionChip(
                label = if (state.isFrontCamera) AppStrings.frontCam(lang) else AppStrings.rearCam(lang),
                active = true,
                onClick = onToggleLens
            )
            SmallActionChip(
                label = if (state.voiceEnabled) AppStrings.voiceOn(lang) else AppStrings.voiceOff(lang),
                active = state.voiceEnabled,
                onClick = onToggleVoice
            )
        }
    }
}

@Composable
private fun LanguageSegmentedControl(
    languageMode: LanguageMode,
    activeLanguage: AppLanguage,
    onSelect: (LanguageMode) -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(PanelAlt)
            .border(1.dp, Color(0x3394A3B8), RoundedCornerShape(8.dp))
            .padding(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val zhSelected = activeLanguage == AppLanguage.ZH
        val enSelected = activeLanguage == AppLanguage.EN
        val isAuto = languageMode == LanguageMode.AUTO

        LangPillOption("中文", zhSelected, isAuto && zhSelected) { onSelect(LanguageMode.ZH) }
        LangPillOption("EN", enSelected, isAuto && enSelected) { onSelect(LanguageMode.EN) }
        if (!isAuto) {
            LangPillOption(AppStrings.autoLangTag(activeLanguage), false, false) { onSelect(LanguageMode.AUTO) }
        }
    }
}

@Composable
private fun LangPillOption(
    text: String,
    highlighted: Boolean,
    subDot: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlighted) Cyan.copy(alpha = 0.24f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 3.5.dp)
    ) {
        Text(
            text = if (subDot) "$text·A" else text,
            color = if (highlighted) Cyan else TextSub,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun CameraStageBox(
    state: UiState,
    lang: AppLanguage,
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    previewView: PreviewView,
    showExpandToggle: Boolean,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.background(Color.Black)) {
        if (hasCameraPermission && !state.isSimulating) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        } else if (!hasCameraPermission && !state.isSimulating) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(AppStrings.cameraPermPrompt(lang), color = TextMain, fontSize = 13.5.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = onRequestCameraPermission) {
                    Text(AppStrings.grantCameraBtn(lang))
                }
            }
        }

        SkeletonAndTrajectoryOverlay(
            frame = state.currentFrame,
            trail = state.trail,
            shuttleTrail = state.shuttleTrail,
            modifier = Modifier.fillMaxSize()
        )

        // Top HUD Overlay: Left Status + Right Dual Speed Radar (Shuttle + Racket)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f).padding(end = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC090E1A))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        "${state.phase.label.get(lang)} · ${state.fps} FPS",
                        color = TextMain,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                state.currentFrame?.let { f ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC090E1A))
                            .padding(horizontal = 8.dp, vertical = 3.5.dp)
                    ) {
                        Text(
                            AppStrings.hudAngles(lang, f.elbowDeg.roundToInt(), f.shoulderDeg.roundToInt(), f.resolvedArmRight),
                            color = Cyan,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
                state.transientHint?.let { hint ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xD978350F))
                            .padding(horizontal = 8.dp, vertical = 3.5.dp)
                    ) {
                        Text(hint.get(lang), color = Color(0xFFFEF3C7), fontSize = 10.sp, maxLines = 2)
                    }
                }
            }

            // Dual Live Speed Badges: Shuttle Speed (Lime-Volt) + Racket Speed (Cyan)
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                horizontalAlignment = Alignment.End
            ) {
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xDE090E1A))
                        .border(1.dp, LimeVolt.copy(alpha = 0.6f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(AppStrings.liveShuttleSpeed(lang), color = Color(0xFFBEF264), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "${"%.1f".format(Locale.US, state.liveShuttleKmh)} km/h",
                        color = LimeVolt,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0xD9090E1A))
                        .border(1.dp, Cyan.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(AppStrings.liveTipSpeed(lang), color = TextSub, fontSize = 9.sp)
                    Text(
                        "${"%.1f".format(Locale.US, state.currentFrame?.racketSpeedKmh ?: 0f)} km/h",
                        color = Cyan,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        if (showExpandToggle) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xCC090E1A))
                    .border(1.dp, Color(0x3394A3B8), RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(AppStrings.expandStage(lang, state.cameraStageExpanded), color = TextSub, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
private fun AnalyticsDashboardPane(
    state: UiState,
    lang: AppLanguage,
    isCompact: Boolean,
    context: android.content.Context,
    viewModel: SwingAnalyzerViewModel,
    modifier: Modifier = Modifier
) {
    val kpiFontSize = if (isCompact) 21.sp else 25.sp
    val radarSize = if (isCompact) 94.dp else 112.dp

    LazyColumn(
        modifier = modifier.padding(horizontal = if (isCompact) 9.dp else 12.dp),
        contentPadding = PaddingValues(vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Horizontally scrollable Stroke Selector + Shuttle Color Filter + Calibrate + Update
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StrokeType.entries.forEach { st ->
                    SmallActionChip(
                        label = st.label.get(lang),
                        active = state.strokeType == st,
                        onClick = { viewModel.setStrokeType(st) }
                    )
                }
                SmallActionChip(
                    label = state.shuttleColorMode.label.get(lang),
                    active = true,
                    onClick = viewModel::cycleShuttleColorMode
                )
                SmallActionChip(label = AppStrings.recalibrateBtn(lang), active = false, onClick = viewModel::recalibrate)
                SmallActionChip(
                    label = AppStrings.checkUpdate(lang),
                    active = state.availableUpdate?.hasNewerVersion == true,
                    onClick = { viewModel.checkForAppUpdate(manual = true) }
                )
            }
        }

        // V3 Ballistic Simulation + Social Share Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(AppStrings.simLabel(lang), color = TextSub, fontSize = 11.sp)
                SmallActionChip(AppStrings.simPro(lang), false) { viewModel.runBuiltInDemo("pro") }
                SmallActionChip(AppStrings.simClub(lang), false) { viewModel.runBuiltInDemo("club") }
                SmallActionChip(AppStrings.simAmateur(lang), false) { viewModel.runBuiltInDemo("amateur") }
                SmallActionChip(
                    label = AppStrings.sharePosterBtn(lang),
                    active = state.swings.isNotEmpty(),
                    onClick = viewModel::openSocialPosterPreview
                )
            }
        }

        // 2x2 V3 Telemetry KPI Grid: Max Shuttle Speed | Max Racket Speed | 100-Pt Score | Current Shot
        item {
            val bestShuttleVal = max(state.fastestShuttle?.shuttleSpeedKmh ?: 0f, state.standaloneMaxShuttleKmh)
            val bestShuttleMeasured: Boolean? = state.fastestShuttle?.shuttleMeasured
                ?: if (state.standaloneMaxShuttleKmh > 0f) true else null

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // KPI 1: MAX SHUTTLE SPEED
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .border(1.dp, LimeVolt.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                            .padding(if (isCompact) 9.dp else 11.dp)
                    ) {
                        Text(
                            AppStrings.maxShuttleCardTitle(lang),
                            color = Color(0xFFBEF264),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "%.1f".format(Locale.US, bestShuttleVal),
                                color = LimeVolt,
                                fontSize = kpiFontSize,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("km/h", color = TextSub, fontSize = 11.sp)
                        }
                        Text(
                            AppStrings.shuttleModeBadge(lang, bestShuttleMeasured),
                            color = if (bestShuttleMeasured == true) LimeVolt else Cyan,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // KPI 2: MAX RACKET SPEED
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(if (isCompact) 9.dp else 11.dp)
                    ) {
                        Text(
                            AppStrings.maxSpeedCardTitle(lang),
                            color = TextSub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "%.1f".format(Locale.US, state.fastestSwing?.peakSpeedKmh ?: 0f),
                                color = Gold,
                                fontSize = kpiFontSize,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("km/h", color = TextSub, fontSize = 11.sp)
                        }
                        Text(
                            AppStrings.smashFactorSub(lang, state.selectedSwing?.smashFactor, state.selectedSwing?.peakSpeedKmh),
                            color = TextSub,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val sel = state.selectedSwing
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // KPI 3: 100-PT RATIONALITY SCORE
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .border(1.dp, Emerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(if (isCompact) 9.dp else 11.dp)
                    ) {
                        Text(
                            AppStrings.scoreCardTitle(lang),
                            color = TextSub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                sel?.totalScore?.toString() ?: "--",
                                color = Emerald,
                                fontSize = kpiFontSize,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(AppStrings.scoreUnit(lang), color = TextSub, fontSize = 11.sp)
                        }
                        Text(
                            sel?.gradeLabel?.get(lang) ?: AppStrings.scoreSubtitleEmpty(lang),
                            color = Emerald,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // KPI 4: CURRENT SHOT SHUTTLE & WHIP
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .border(1.dp, Cyan.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(if (isCompact) 9.dp else 11.dp)
                    ) {
                        Text(
                            AppStrings.curShotCardTitle(lang),
                            color = TextSub,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "%.1f".format(Locale.US, sel?.shuttleSpeedKmh ?: 0f),
                                color = Cyan,
                                fontSize = kpiFontSize,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("km/h", color = TextSub, fontSize = 11.sp)
                        }
                        Text(
                            sel?.let {
                                if (lang == AppLanguage.ZH) "手腕 ${it.wristSpeedKmh} · 鞭打 ${it.whipGain}x"
                                else "Wrist ${it.wristSpeedKmh} · Whip ${it.whipGain}x"
                            } ?: (if (lang == AppLanguage.ZH) "共 ${state.swings.size} 拍" else "${state.swings.size} Shots"),
                            color = TextSub,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Selected Swing Analytics + Share Poster CTA + 5-Dimension Breakdown
        state.selectedSwing?.let { sw ->
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(LimeVolt.copy(alpha = 0.14f))
                        .border(1.dp, LimeVolt.copy(alpha = 0.65f), RoundedCornerShape(12.dp))
                        .clickable { viewModel.openSocialPosterPreview() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = AppStrings.sharePosterBtn(lang),
                            color = LimeVolt,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (lang == AppLanguage.ZH) "生成包含球速、拍速与 100 分雷达图的 AeroCourt 水印海报"
                            else "Generate HD poster with Shuttle Speed, Racket Speed & AeroCourt watermark",
                            color = TextSub,
                            fontSize = 11.sp
                        )
                    }
                    Text("➔", color = LimeVolt, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PanelDark)
                        .padding(12.dp)
                ) {
                    Text(
                        AppStrings.curveTitle(lang, sw.id, sw.shuttleSpeedKmh, sw.peakSpeedKmh),
                        color = TextMain,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(8.dp))
                    VelocityWaveformChart(
                        samples = sw.curvePoints,
                        modifier = Modifier.fillMaxWidth().height(if (isCompact) 96.dp else 114.dp)
                    )
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(PanelDark)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            AppStrings.rubricHeader(lang),
                            color = TextMain,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        SmallActionChip(AppStrings.exportCsvBtn(lang), false) { viewModel.shareCsvReport(context) }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FiveDimRadarChart(
                            breakdown = sw.breakdown,
                            modifier = Modifier.size(radarSize)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = if (sw.issues.isEmpty()) AppStrings.perfectFormMsg(lang)
                            else AppStrings.keyAdvicePrefix(lang) + sw.issues.take(2).joinToString("\n• ") { it.get(lang) },
                            color = TextSub,
                            fontSize = 11.5.sp,
                            lineHeight = 16.5.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    sw.breakdown.forEach { dim ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(PanelAlt)
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(dim.name.get(lang), color = TextMain, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    AppStrings.pointsSuffix(lang, dim.score, dim.maxScore),
                                    color = Emerald,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { dim.score.toFloat() / dim.maxScore.toFloat() },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                color = Emerald,
                                trackColor = Color(0x3394A3B8)
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(dim.metricsText.get(lang), color = Cyan, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                            Text(dim.explanation.get(lang), color = TextSub, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        // Session History List (Shows Shuttle Speed + Racket Speed + Score!)
        if (state.swings.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        AppStrings.historyHeader(lang, state.swings.size),
                        color = TextMain,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    SmallActionChip(AppStrings.clearBtn(lang), false, onClick = viewModel::clearHistory)
                }
            }
            items(state.swings) { rec ->
                val isMax = state.fastestShuttle?.id == rec.id
                val modeIcon = if (rec.shuttleMeasured) "🎯" else "📐"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isMax) Color(0x22A3E635) else PanelDark)
                        .clickable { viewModel.selectSwing(rec) }
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "#${rec.id} ${if (isMax) "🏆" else ""} ${rec.strokeType.label.get(lang)}",
                        color = TextMain,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "$modeIcon ${rec.shuttleSpeedKmh} km/h",
                        color = LimeVolt,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        "⚡${rec.peakSpeedKmh}",
                        color = Gold,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        "${rec.totalScore}(${rec.gradeLetter})",
                        color = Emerald,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallActionChip(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Emerald.copy(alpha = 0.20f) else PanelAlt)
            .border(1.dp, if (active) Emerald else Color(0x2894A3B8), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.5.dp, vertical = 4.5.dp)
    ) {
        Text(label, color = if (active) Emerald else TextMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
