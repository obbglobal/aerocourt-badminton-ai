package com.aerocourt.badminton.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.aerocourt.badminton.model.*
import kotlin.math.*

private val Emerald = Color(0xFF10B981)
private val Cyan = Color(0xFF06B6D4)
private val Gold = Color(0xFFF59E0B)
private val Coral = Color(0xFFF43F5E)
private val LimeVolt = Color(0xFFA3E635)

private fun speedColor(kmh: Float): Color = when {
    kmh < 55f -> Color(0xFF38BDF8)
    kmh < 115f -> Emerald
    kmh < 170f -> Gold
    else -> Coral
}

@Composable
fun SkeletonAndTrajectoryOverlay(
    frame: FrameTelemetry?,
    trail: List<TrailPoint>,
    shuttleTrail: List<TrailPoint>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val canvasW = size.width
        val canvasH = size.height
        if (canvasW <= 1f || canvasH <= 1f) return@Canvas

        val imgAspect = (frame?.imageAspectWH ?: (canvasW / canvasH)).coerceIn(0.35f, 2.85f)
        val viewAspect = canvasW / canvasH
        val drawW: Float
        val drawH: Float
        val offX: Float
        val offY: Float
        if (viewAspect > imgAspect) {
            drawH = canvasH
            drawW = canvasH * imgAspect
            offX = (canvasW - drawW) * 0.5f
            offY = 0f
        } else {
            drawW = canvasW
            drawH = canvasW / imgAspect
            offX = 0f
            offY = (canvasH - drawH) * 0.5f
        }

        fun mapPt(nx: Float, ny: Float) = Offset(offX + nx * drawW, offY + ny * drawH)

        drawLine(
            color = Cyan.copy(alpha = 0.32f),
            start = Offset(offX, offY + drawH * 0.05f),
            end = Offset(offX + drawW, offY + drawH * 0.05f),
            strokeWidth = 2f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 12f))
        )

        // 1. Racket Thermal Speed Ribbon
        if (trail.size > 1) {
            val now = trail.last().timestampMs
            for (i in 1 until trail.size) {
                val p0 = trail[i - 1]
                val p1 = trail[i]
                if (hypot(p1.xNorm - p0.xNorm, p1.yNorm - p0.yNorm) > 0.35f) continue
                val age = ((now - p1.timestampMs) / 620f).coerceIn(0f, 1f)
                drawLine(
                    color = speedColor(p1.speedKmh).copy(alpha = (1f - age) * 0.88f),
                    start = mapPt(p0.xNorm, p0.yNorm),
                    end = mapPt(p1.xNorm, p1.yNorm),
                    strokeWidth = (6f + p1.speedKmh / 18f).coerceIn(6f, 22f),
                    cap = StrokeCap.Round
                )
            }
        }

        // 2. V3 Shuttlecock Ballistic Laser Arc (Lime-Volt!)
        if (shuttleTrail.size > 1) {
            for (i in 1 until shuttleTrail.size) {
                val s0 = mapPt(shuttleTrail[i - 1].xNorm, shuttleTrail[i - 1].yNorm)
                val s1 = mapPt(shuttleTrail[i].xNorm, shuttleTrail[i].yNorm)
                drawLine(
                    color = LimeVolt.copy(alpha = 0.35f),
                    start = s0,
                    end = s1,
                    strokeWidth = 18f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = LimeVolt,
                    start = s0,
                    end = s1,
                    strokeWidth = 8.5f,
                    cap = StrokeCap.Round
                )
            }
            for (pt in shuttleTrail) {
                val center = mapPt(pt.xNorm, pt.yNorm)
                drawCircle(color = Color(0xFFECFCCB), radius = 9f, center = center)
                drawCircle(color = Color(0xFF65A30D), radius = 9f, center = center, style = Stroke(width = 3f))
            }
        }

        // 3. 33-Point Skeleton + Virtual Badminton Racket
        if (frame != null && frame.landmarks2D.size >= 33) {
            val lm = frame.landmarks2D
            val pairs = listOf(
                11 to 12, 11 to 23, 12 to 24, 23 to 24,
                11 to 13, 13 to 15, 12 to 14, 14 to 16,
                23 to 25, 25 to 27, 24 to 26, 26 to 28
            )
            for ((a, b) in pairs) {
                if (lm[a].visibility < 0.42f || lm[b].visibility < 0.42f) continue
                val isDom = (frame.resolvedArmRight && ((a == 12 && b == 14) || (a == 14 && b == 16))) ||
                    (!frame.resolvedArmRight && ((a == 11 && b == 13) || (a == 13 && b == 15)))
                drawLine(
                    color = if (isDom) Emerald else Cyan.copy(alpha = 0.72f),
                    start = mapPt(lm[a].x, lm[a].y),
                    end = mapPt(lm[b].x, lm[b].y),
                    strokeWidth = if (isDom) 9f else 5.5f,
                    cap = StrokeCap.Round
                )
            }

            val wIdx = if (frame.resolvedArmRight) 16 else 15
            val wristPt = mapPt(lm[wIdx].x, lm[wIdx].y)
            val tipPt = mapPt(frame.tipNorm.x, frame.tipNorm.y)
            val shaftEnd = Offset(
                wristPt.x + (tipPt.x - wristPt.x) * 0.56f,
                wristPt.y + (tipPt.y - wristPt.y) * 0.56f
            )
            val headCenter = Offset(
                wristPt.x + (tipPt.x - wristPt.x) * 0.79f,
                wristPt.y + (tipPt.y - wristPt.y) * 0.79f
            )
            val rLen = hypot(tipPt.x - wristPt.x, tipPt.y - wristPt.y)
            val major = max(18f, rLen * 0.22f)
            val minor = major * 0.72f
            val deg = atan2(tipPt.y - wristPt.y, tipPt.x - wristPt.x) * (180f / PI.toFloat())

            drawLine(
                color = Color(0xFFE2E8F0),
                start = wristPt,
                end = shaftEnd,
                strokeWidth = 6.5f,
                cap = StrokeCap.Round
            )
            rotate(degrees = deg, pivot = headCenter) {
                drawOval(
                    color = speedColor(frame.racketSpeedKmh),
                    topLeft = Offset(headCenter.x - major, headCenter.y - minor),
                    size = Size(major * 2f, minor * 2f),
                    style = Stroke(width = 6f)
                )
            }
        }
    }
}

@Composable
fun FiveDimRadarChart(
    breakdown: List<DimensionScore>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.52f
        val r = min(size.width, size.height) * 0.39f

        for (lv in listOf(0.25f, 0.5f, 0.75f, 1.0f)) {
            val p = Path()
            for (i in 0 until 5) {
                val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
                val x = cx + cos(ang) * r * lv
                val y = cy + sin(ang) * r * lv
                if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            p.close()
            drawPath(p, color = Color(0x3394A3B8), style = Stroke(width = 2f))
        }

        val refPath = Path()
        for (i in 0 until 5) {
            val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
            val x = cx + cos(ang) * r * 0.90f
            val y = cy + sin(ang) * r * 0.90f
            if (i == 0) refPath.moveTo(x, y) else refPath.lineTo(x, y)
        }
        refPath.close()
        drawPath(
            refPath,
            color = Gold.copy(alpha = 0.7f),
            style = Stroke(width = 3f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        )

        if (breakdown.size == 5) {
            val valPath = Path()
            breakdown.forEachIndexed { i, dim ->
                val ratio = (dim.score.toFloat() / dim.maxScore.toFloat()).coerceIn(0.1f, 1f)
                val ang = (-PI / 2.0 + i * 2.0 * PI / 5.0).toFloat()
                val x = cx + cos(ang) * r * ratio
                val y = cy + sin(ang) * r * ratio
                if (i == 0) valPath.moveTo(x, y) else valPath.lineTo(x, y)
            }
            valPath.close()
            drawPath(valPath, color = Emerald.copy(alpha = 0.30f))
            drawPath(valPath, color = Emerald, style = Stroke(width = 5f))
        }
    }
}

@Composable
fun VelocityWaveformChart(
    samples: List<CurveSample>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (samples.size < 2) return@Canvas

        val maxRacket = samples.maxOf { it.racketKmh }
        val maxShuttle = samples.mapNotNull { it.shuttleKmh }.maxOrNull() ?: 0f
        val maxSpd = max(130f, max(maxRacket, maxShuttle) * 1.16f)
        fun xOf(i: Int) = (i.toFloat() / (samples.size - 1)) * w
        fun yOf(kmh: Float) = h - (kmh / maxSpd).coerceIn(0f, 1f) * (h * 0.86f) - h * 0.06f

        val wristPath = Path()
        val racketPath = Path()
        val shuttlePath = Path()
        var shuttleStarted = false
        var peakIdx = 0

        samples.forEachIndexed { idx, s ->
            if (s.isPeak) peakIdx = idx
            val x = xOf(idx)
            if (idx == 0) {
                wristPath.moveTo(x, yOf(s.wristKmh))
                racketPath.moveTo(x, yOf(s.racketKmh))
            } else {
                wristPath.lineTo(x, yOf(s.wristKmh))
                racketPath.lineTo(x, yOf(s.racketKmh))
            }
            if (s.shuttleKmh != null) {
                if (!shuttleStarted) {
                    shuttlePath.moveTo(x, yOf(s.shuttleKmh))
                    shuttleStarted = true
                } else {
                    shuttlePath.lineTo(x, yOf(s.shuttleKmh))
                }
            }
        }

        drawPath(wristPath, color = Cyan, style = Stroke(width = 4f))
        drawPath(racketPath, color = Gold, style = Stroke(width = 5.8f))
        if (shuttleStarted) {
            drawPath(shuttlePath, color = LimeVolt, style = Stroke(width = 6.5f))
        }

        val px = xOf(peakIdx)
        val topKmh = samples[peakIdx].shuttleKmh ?: samples[peakIdx].racketKmh
        val py = yOf(topKmh)
        drawLine(
            color = LimeVolt.copy(alpha = 0.65f),
            start = Offset(px, 0f),
            end = Offset(px, h),
            strokeWidth = 2.5f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
        )
        drawCircle(color = LimeVolt, radius = 9.5f, center = Offset(px, py))
    }
}
