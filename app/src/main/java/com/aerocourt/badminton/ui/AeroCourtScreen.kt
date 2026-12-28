package com.aerocourt.badminton.ui

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aerocourt.badminton.engine.PoseLandmarkerHelper
import com.aerocourt.badminton.model.*
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private val BgDark = Color(0xFF090E1A)
private val PanelDark = Color(0xFF111827)
private val PanelAlt = Color(0xFF172136)
private val Emerald = Color(0xFF10B981)
private val Cyan = Color(0xFF06B6D4)
private val Gold = Color(0xFFF59E0B)
private val TextMain = Color(0xFFF1F5F9)
private val TextSub = Color(0xFF94A3B8)

@Composable
fun AeroCourtScreen(
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    viewModel: SwingAnalyzerViewModel
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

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
            onResult = { lm2D, world3D, ts ->
                val w = previewView.width.takeIf { it > 0 } ?: 720
                val h = previewView.height.takeIf { it > 0 } ?: 1280
                viewModel.onLivePoseDetected(lm2D, world3D, ts, w.toFloat() / h.toFloat())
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

    // Bind CameraX with 60fps High-Speed Request whenever permission or lens changes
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

            val analysisBuilder = ImageAnalysis.Builder()
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)


            val analysis = analysisBuilder.build().also { ia ->
                ia.setAnalyzer(cameraExecutor) { proxy ->
                    landmarkerHelper.detectLiveStream(proxy, state.isFrontCamera)
                }
            }

            try {
                provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
            } catch (_: Exception) {}
        }, ContextCompat.getMainExecutor(context))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Compact Mobile Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelDark)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("羽动智析 AeroCourt AI", color = TextMain, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(state.engineStatus, color = Emerald, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallActionChip(
                    label = if (state.isFrontCamera) "🔄 前置" else "🔄 后置60帧",
                    active = true,
                    onClick = viewModel::toggleCameraLens
                )
                SmallActionChip(
                    label = if (state.voiceEnabled) "🔊 语音开" else "🔇 静音",
                    active = state.voiceEnabled,
                    onClick = viewModel::toggleVoice
                )
            }
        }

        // 2. Live Camera + 3D Skeleton & Thermal Ribbon Stage (42% screen height)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.44f)
                .background(Color.Black)
        ) {
            if (hasCameraPermission && !state.isSimulating) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
            } else if (!hasCameraPermission && !state.isSimulating) {
                Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("需要相机权限以实时捕捉挥拍骨骼与极速", color = TextMain, fontSize = 14.sp)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onRequestCameraPermission) {
                        Text("授权开启手机摄像头")
                    }
                }
            }

            SkeletonAndTrajectoryOverlay(
                frame = state.currentFrame,
                trail = state.trail,
                modifier = Modifier.fillMaxSize()
            )

            // HUD Overlay Top-Left & Top-Right
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC090E1A))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text("${state.phase.label} · ${state.fps} FPS", color = TextMain, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                    state.currentFrame?.let { f ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xCC090E1A))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "肘角 ${f.elbowDeg.roundToInt()}° | 抬肘 ${f.shoulderDeg.roundToInt()}° | ${if (f.resolvedArmRight) "右手" else "左手"}",
                                color = Cyan,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    state.transientHint?.let { hint ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xD978350F))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(hint, color = Color(0xFFFEF3C7), fontSize = 11.sp)
                        }
                    }
                }

                // Live Speed Badge
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xD9090E1A))
                        .border(1.dp, Cyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text("瞬时拍头挥速", color = TextSub, fontSize = 10.sp)
                    Text(
                        "${"%.1f".format(state.currentFrame?.racketSpeedKmh ?: 0f)} km/h",
                        color = Cyan,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // 3. Scrollable Telemetry, Controls, 100-Point Rubric & History Sheet (56% screen height)
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.56f)
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Quick Controls & Built-in Demo Strip
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StrokeType.entries.forEach { st ->
                        SmallActionChip(
                            label = st.displayName,
                            active = state.strokeType == st,
                            onClick = { viewModel.setStrokeType(st) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    SmallActionChip(label = "🎯 标定比例", active = false, onClick = viewModel::recalibrate)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("免镜头测试:", color = TextSub, fontSize = 11.sp)
                    SmallActionChip("🏆 专业杀球", false) { viewModel.runBuiltInDemo("pro") }
                    SmallActionChip("⚡ 进阶挥拍", false) { viewModel.runBuiltInDemo("club") }
                    SmallActionChip("⚠️ 业余错误", false) { viewModel.runBuiltInDemo("amateur") }
                }
            }

            // Dual Primary KPI Cards: MAX SPEED & 100-POINT SCORE
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Max Speed Card
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .border(1.dp, Gold.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text("🏆 最快拍头挥速 (MAX)", color = TextSub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                "%.1f".format(state.fastestSwing?.peakSpeedKmh ?: 0f),
                                color = Gold,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("km/h", color = TextSub, fontSize = 12.sp)
                        }
                        Text(
                            state.fastestSwing?.let { "理论球速 ~${it.estShuttleKmh} km/h" } ?: "挥拍后自动锁定极速",
                            color = TextSub,
                            fontSize = 11.sp
                        )
                    }

                    // 100-Point Rationality Score Card
                    val sel = state.selectedSwing
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .border(1.dp, Emerald.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                            .padding(12.dp)
                    ) {
                        Text("🎯 动作合理性评分", color = TextSub, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                sel?.totalScore?.toString() ?: "--",
                                color = Emerald,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("/ 100分", color = TextSub, fontSize = 12.sp)
                        }
                        Text(
                            sel?.let { "${it.gradeLabel} · 本拍 ${it.peakSpeedKmh} km/h" } ?: "满分 100 分五维评估",
                            color = Emerald,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Velocity Curve + Radar Overview
            state.selectedSwing?.let { sw ->
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(PanelDark)
                            .padding(12.dp)
                    ) {
                        Text("📈 第 #${sw.id} 拍速度时序曲线（金:拍头 ${sw.peakSpeedKmh} km/h / 蓝:手腕 ${sw.wristSpeedKmh} km/h）",
                            color = TextMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        VelocityWaveformChart(
                            samples = sw.curvePoints,
                            modifier = Modifier.fillMaxWidth().height(110.dp)
                        )
                    }
                }

                // 5-Dimension Detailed Rubric Breakdown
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
                            Text("🧬 100分制五维动作合理性打分说明", color = TextMain, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                            SmallActionChip("📤 导出CSV", false) { viewModel.shareCsvReport(context) }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FiveDimRadarChart(
                                breakdown = sw.breakdown,
                                modifier = Modifier.size(115.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = if (sw.issues.isEmpty()) "✅ 动作非常标准！侧身蓄力、高点全伸展与随挥卸力均达专业示范标准。"
                                else "💡 重点改进建议：\n• " + sw.issues.take(2).joinToString("\n• "),
                                color = TextSub,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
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
                                    Text(dim.name, color = TextMain, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                                    Text("${dim.score} / ${dim.maxScore} 分", color = Emerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { dim.score.toFloat() / dim.maxScore.toFloat() },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = Emerald,
                                    trackColor = Color(0x3394A3B8)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(dim.metricsText, color = Cyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                                Text(dim.explanation, color = TextSub, fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }

            // Session History List
            if (state.swings.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("🗂️ 本组挥拍记录（共 ${state.swings.size} 拍，点击回看）", color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        SmallActionChip("清空", false, onClick = viewModel::clearHistory)
                    }
                }
                items(state.swings) { rec ->
                    val isMax = state.fastestSwing?.id == rec.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isMax) Color(0x24F59E0B) else PanelDark)
                            .clickable { viewModel.selectSwing(rec) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("#${rec.id} ${if (isMax) "🏆" else ""} ${rec.strokeType.displayName}", color = TextMain, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        Text("${rec.peakSpeedKmh} km/h", color = if (isMax) Gold else Cyan, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                        Text("${rec.totalScore} 分 (${rec.gradeLetter})", color = Emerald, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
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
            .padding(horizontal = 9.dp, vertical = 5.dp)
    ) {
        Text(label, color = if (active) Emerald else TextMain, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
    }
}
