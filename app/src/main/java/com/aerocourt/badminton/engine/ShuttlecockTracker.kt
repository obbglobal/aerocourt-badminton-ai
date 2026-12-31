package com.aerocourt.badminton.engine

import android.graphics.Bitmap
import com.aerocourt.badminton.model.*
import java.util.UUID
import kotlin.math.*

/**
 * V3 Optical Shuttlecock Flight Tracker & BWF Aerodynamic Drag V0 Solver.
 * Operates on a fast 240x135 downsampled RGBA buffer (< 1ms per frame on mobile CPU):
 * - Rolling EMA background subtraction + frame-difference motion gate (ignores static lights/walls)
 * - White & Optic-Yellow shuttlecock chromaticity filter
 * - 33-landmark torso & forearm exclusion mask (ignores moving white shirts/wristbands)
 * - Multi-frame collinear trajectory gate + aerodynamic drag initial exit speed V0 reconstruction
 */
class ShuttlecockTracker {

    companion object {
        const val SCAN_W = 240
        const val SCAN_H = 135
        const val GW = 24
        const val GH = 15
        const val SHUTTLE_DRAG_K = 0.215f // m^-1 for standard BWF shuttlecock
    }

    private var bgLuma: FloatArray? = null
    private var prevLuma: IntArray? = null
    private val pixelBuf = IntArray(SCAN_W * SCAN_H)

    private data class CandidateBlob(
        val xNorm: Float,
        val yNorm: Float,
        val xAspect: Float,
        val yAspect: Float,
        val area: Int,
        val contrast: Int,
        val tsMs: Long
    )

    private data class TrackNode(
        val xNorm: Float,
        val yNorm: Float,
        val xAspect: Float,
        val yAspect: Float,
        val tsMs: Long,
        val dtS: Float,
        val stepM: Float,
        val instKmh: Float
    )

    private class BallisticTrack(
        val id: String,
        val startTsMs: Long,
        var lastTsMs: Long,
        var lastInstKmh: Float = 0f,
        val points: MutableList<TrackNode> = mutableListOf()
    )

    private val tracks = mutableListOf<BallisticTrack>()

    @Volatile var latestConfirmedFlight: ShuttleFlightSummary? = null
        private set
    @Volatile var activeFlightTrail: List<TrailPoint> = emptyList()
        private set
    @Volatile var liveShuttleKmh: Float = 0f
        private set
    private var liveDecayUntilMs: Long = 0L
    private var lastFrameTsMs: Long = 0L

    @Synchronized
    fun reset() {
        bgLuma = null
        prevLuma = null
        tracks.clear()
        latestConfirmedFlight = null
        activeFlightTrail = emptyList()
        liveShuttleKmh = 0f
        lastFrameTsMs = 0L
    }

    @Synchronized
    fun recordSimulatedFlight(summary: ShuttleFlightSummary) {
        latestConfirmedFlight = summary
        activeFlightTrail = summary.points
        liveShuttleKmh = summary.v0Kmh
        liveDecayUntilMs = summary.lastTsMs + 1500L
    }

    @Synchronized
    fun processCameraBitmap(
        uprightBitmap: Bitmap,
        timestampMs: Long,
        normUnitsPerMeter: Float,
        poseTelemetry: FrameTelemetry?,
        colorMode: ShuttleColorMode
    ): ShuttleFlightSummary? {
        if (uprightBitmap.width < 16 || uprightBitmap.height < 16) return null
        val aspectWH = (uprightBitmap.width.toFloat() / uprightBitmap.height.toFloat()).coerceIn(0.35f, 2.85f)
        val dtS = if (lastFrameTsMs > 0L && timestampMs > lastFrameTsMs) {
            ((timestampMs - lastFrameTsMs) / 1000f).coerceIn(0.005f, 0.18f)
        } else {
            1f / 30f
        }
        lastFrameTsMs = timestampMs
        val safeScale = normUnitsPerMeter.coerceIn(0.14f, 1.80f)

        val scaled = Bitmap.createScaledBitmap(uprightBitmap, SCAN_W, SCAN_H, false)
        scaled.getPixels(pixelBuf, 0, SCAN_W, 0, 0, SCAN_W, SCAN_H)
        if (scaled !== uprightBitmap) scaled.recycle()

        val nPix = SCAN_W * SCAN_H
        val bg = bgLuma
        val prev = prevLuma
        if (bg == null || prev == null) {
            val newBg = FloatArray(nPix)
            val newPrev = IntArray(nPix)
            for (i in 0 until nPix) {
                val c = pixelBuf[i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = (r * 77 + g * 150 + b * 29) shr 8
                newBg[i] = y.toFloat()
                newPrev[i] = y
            }
            bgLuma = newBg
            prevLuma = newPrev
            return null
        }

        // Build body/arm exclusion mask in scan grid coordinates
        var torsoMinX = -1f; var torsoMaxX = -1f; var torsoMinY = -1f; var torsoMaxY = -1f
        val armSegs = ArrayList<FloatArray>(4)
        val lm = poseTelemetry?.landmarks2D
        if (lm != null && lm.size >= 33) {
            fun sx(k: Int) = lm[k].x * SCAN_W
            fun sy(k: Int) = lm[k].y * SCAN_H
            if (lm[11].visibility > 0.45f && lm[12].visibility > 0.45f) {
                torsoMinX = minOf(sx(11), sx(12), sx(23), sx(24)) - 6f
                torsoMaxX = maxOf(sx(11), sx(12), sx(23), sx(24)) + 6f
                torsoMinY = minOf(sy(0), sy(11), sy(12)) - 5f
                torsoMaxY = maxOf(sy(23), sy(24)) + 10f
            }
            armSegs.add(floatArrayOf(sx(11), sy(11), sx(13), sy(13)))
            armSegs.add(floatArrayOf(sx(13), sy(13), sx(15), sy(15)))
            armSegs.add(floatArrayOf(sx(12), sy(12), sx(14), sy(14)))
            armSegs.add(floatArrayOf(sx(14), sy(14), sx(16), sy(16)))
        }

        val cellCount = IntArray(GW * GH)
        val cellSumX = FloatArray(GW * GH)
        val cellSumY = FloatArray(GW * GH)
        val cellPeak = IntArray(GW * GH)

        for (y in 3 until SCAN_H - 3) {
            val rowOff = y * SCAN_W
            val gy = (y / 9).coerceAtMost(GH - 1)
            for (x in 3 until SCAN_W - 3) {
                val idx = rowOff + x
                val c = pixelBuf[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val luma = (r * 77 + g * 150 + b * 29) shr 8

                val prevY = prev[idx]
                val bgY = bg[idx]
                prev[idx] = luma
                bg[idx] = bgY * 0.93f + luma * 0.07f

                val dPrev = luma - prevY
                val dBg = luma - bgY.toInt()
                if (dPrev < 24 || dBg < 25) continue

                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                val isWhite = (colorMode != ShuttleColorMode.YELLOW) && r >= 162 && g >= 162 && b >= 148 && (maxC - minC) <= 60
                val isYellow = (colorMode != ShuttleColorMode.WHITE) && r >= 160 && g >= 165 && (r + g - 2 * b) >= 85
                if (!isWhite && !isYellow) continue

                val fx = x.toFloat()
                val fy = y.toFloat()
                if (torsoMaxX > 0f && fx in torsoMinX..torsoMaxX && fy in torsoMinY..torsoMaxY) continue

                var onArm = false
                for (seg in armSegs) {
                    if (ptSegDistSq(fx, fy, seg[0], seg[1], seg[2], seg[3]) < 24f) {
                        onArm = true
                        break
                    }
                }
                if (onArm) continue

                val ci = gy * GW + (x / 10).coerceAtMost(GW - 1)
                cellCount[ci]++
                cellSumX[ci] += fx
                cellSumY[ci] += fy
                if (dBg > cellPeak[ci]) cellPeak[ci] = dBg
            }
        }

        val visited = BooleanArray(GW * GH)
        val candidates = mutableListOf<CandidateBlob>()
        val stack = IntArray(GW * GH)

        for (cy in 0 until GH) {
            for (cx in 0 until GW) {
                val start = cy * GW + cx
                if (visited[start] || cellCount[start] < 2) continue
                var sp = 0
                stack[sp++] = start
                visited[start] = true

                var totalPix = 0
                var sumX = 0f
                var sumY = 0f
                var peakCon = 0
                var spanCells = 0

                while (sp > 0) {
                    val cur = stack[--sp]
                    val ux = cur % GW
                    val uy = cur / GW
                    totalPix += cellCount[cur]
                    sumX += cellSumX[cur]
                    sumY += cellSumY[cur]
                    if (cellPeak[cur] > peakCon) peakCon = cellPeak[cur]
                    spanCells++

                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            val nx = ux + dx
                            val ny = uy + dy
                            if (nx in 0 until GW && ny in 0 until GH) {
                                val ni = ny * GW + nx
                                if (!visited[ni] && cellCount[ni] >= 1) {
                                    visited[ni] = true
                                    stack[sp++] = ni
                                }
                            }
                        }
                    }
                }

                if (totalPix in 3..165 && spanCells <= 6) {
                    val bxNorm = (sumX / totalPix) / SCAN_W
                    val byNorm = (sumY / totalPix) / SCAN_H
                    val tipN = poseTelemetry?.tipNorm
                    if (tipN != null && hypot(bxNorm - tipN.x, byNorm - tipN.y) < 0.026f) continue
                    candidates.add(
                        CandidateBlob(
                            xNorm = bxNorm,
                            yNorm = byNorm,
                            xAspect = bxNorm * aspectWH,
                            yAspect = byNorm,
                            area = totalPix,
                            contrast = peakCon,
                            tsMs = timestampMs
                        )
                    )
                }
            }
        }

        tracks.removeAll { timestampMs - it.lastTsMs > 165L }
        val usedCand = BooleanArray(candidates.size)

        for (tr in tracks) {
            val last = tr.points.last()
            val trackDt = ((timestampMs - last.tsMs) / 1000f).coerceIn(max(0.005f, dtS * 0.8f), 0.16f)
            var bestIdx = -1
            var bestErr = Float.MAX_VALUE

            for (i in candidates.indices) {
                if (usedCand[i]) continue
                val c = candidates[i]
                val dxA = c.xAspect - last.xAspect
                val dyA = c.yAspect - last.yAspect
                val stepA = hypot(dxA, dyA)
                val stepM = stepA / safeScale
                val instKmh = (stepM / trackDt) * 3.6f

                if (stepA < 0.014f || instKmh < 22f || instKmh > 560f) continue

                if (tr.points.size >= 2) {
                    val prevPt = tr.points[tr.points.size - 2]
                    val vx0 = last.xAspect - prevPt.xAspect
                    val vy0 = last.yAspect - prevPt.yAspect
                    val len0 = hypot(vx0, vy0).coerceAtLeast(1e-4f)
                    val cosAng = (vx0 * dxA + vy0 * dyA) / (len0 * stepA)
                    if (cosAng < 0.78f) continue
                    if (instKmh > tr.lastInstKmh * 1.38f + 22f) continue

                    val predX = last.xAspect + vx0 * 0.86f
                    val predY = last.yAspect + vy0 * 0.86f + 0.5f * 9.81f * safeScale * trackDt * trackDt
                    val err = hypot(c.xAspect - predX, c.yAspect - predY)
                    if (err < bestErr) {
                        bestErr = err
                        bestIdx = i
                    }
                } else if (stepA < bestErr) {
                    bestErr = stepA
                    bestIdx = i
                }
            }

            if (bestIdx >= 0) {
                usedCand[bestIdx] = true
                val c = candidates[bestIdx]
                val stepM = hypot(c.xAspect - last.xAspect, c.yAspect - last.yAspect) / safeScale
                val instKmh = (stepM / trackDt) * 3.6f
                tr.points.add(TrackNode(c.xNorm, c.yNorm, c.xAspect, c.yAspect, timestampMs, trackDt, stepM, instKmh))
                tr.lastTsMs = timestampMs
                tr.lastInstKmh = instKmh
            }
        }

        candidates.indices
            .filter { !usedCand[it] }
            .sortedByDescending { candidates[it].contrast }
            .take(8)
            .forEach { idx ->
                val c = candidates[idx]
                val tr = BallisticTrack(
                    id = UUID.randomUUID().toString().take(8),
                    startTsMs = timestampMs,
                    lastTsMs = timestampMs
                )
                tr.points.add(TrackNode(c.xNorm, c.yNorm, c.xAspect, c.yAspect, timestampMs, dtS, 0f, 0f))
                tracks.add(tr)
            }

        var bestConfirmed: ShuttleFlightSummary? = null
        for (tr in tracks) {
            if (tr.points.size >= 3) {
                val p0 = tr.points[0]
                val p1 = tr.points[1]
                val pLast = tr.points.last()
                val totalChordM = hypot(pLast.xAspect - p0.xAspect, pLast.yAspect - p0.yAspect) / safeScale
                if (totalChordM < 0.34f) continue

                val ds1 = p1.stepM
                val dt1 = p1.dtS.coerceAtLeast(0.005f)
                val kdDs = (SHUTTLE_DRAG_K * ds1).coerceIn(0.001f, 0.56f)
                val v0DragMs = ((exp(kdDs) - 1f) / (SHUTTLE_DRAG_K * dt1))
                val seg1Ms = ds1 / dt1
                val seg12Ms = (ds1 + tr.points[2].stepM) / (dt1 + tr.points[2].dtS.coerceAtLeast(0.005f))

                val v0Ms = (0.62f * v0DragMs + 0.38f * max(seg1Ms, seg12Ms)).coerceIn(6f, 154f)
                val v0Kmh = (v0Ms * 3.6f * 10f).roundToInt() / 10f
                val endKmh = (pLast.instKmh.coerceIn(15f, v0Kmh) * 10f).roundToInt() / 10f
                val launchDeg = (-atan2(p1.yAspect - p0.yAspect, abs(p1.xAspect - p0.xAspect).coerceAtLeast(1e-4f)) * (180f / PI.toFloat())).roundToInt()

                val trail = tr.points.map { pt ->
                    TrailPoint(
                        xNorm = pt.xNorm,
                        yNorm = pt.yNorm,
                        speedKmh = if (pt.instKmh > 0f) pt.instKmh else v0Kmh,
                        timestampMs = pt.tsMs
                    )
                }

                val summary = ShuttleFlightSummary(
                    trackId = tr.id,
                    v0Kmh = v0Kmh,
                    v0Ms = (v0Ms * 10f).roundToInt() / 10f,
                    endKmh = endKmh,
                    launchDeg = launchDeg,
                    startTsMs = tr.startTsMs,
                    lastTsMs = timestampMs,
                    points = trail
                )
                latestConfirmedFlight = summary
                activeFlightTrail = trail
                liveShuttleKmh = v0Kmh
                liveDecayUntilMs = timestampMs + 1400L

                if (bestConfirmed == null || summary.v0Kmh > bestConfirmed.v0Kmh) {
                    bestConfirmed = summary
                }
            }
        }

        if (timestampMs > liveDecayUntilMs) {
            liveShuttleKmh = 0f
        }
        return bestConfirmed
    }

    private fun ptSegDistSq(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val vx = x2 - x1; val vy = y2 - y1
        val wx = px - x1; val wy = py - y1
        val c1 = vx * wx + vy * wy
        if (c1 <= 0f) return (px - x1) * (px - x1) + (py - y1) * (py - y1)
        val c2 = vx * vx + vy * vy
        if (c2 <= c1) return (px - x2) * (px - x2) + (py - y2) * (py - y2)
        val b = c1 / c2
        val bx = x1 + b * vx; val by = y1 + b * vy
        return (px - bx) * (px - bx) + (py - by) * (py - by)
    }
}
