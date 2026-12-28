package com.aerocourt.badminton.engine

import com.aerocourt.badminton.model.Point2D
import com.aerocourt.badminton.model.Point3D
import kotlin.math.PI
import kotlin.math.abs

/**
 * 1€ (One-Euro) Adaptive Low-Pass Filter (Casiez et al., CHI 2012)
 * Includes Pre-Filter Outlier Gate so single-frame camera occlusion teleports
 * never enter filter state or smear into fake 300+ km/h swings.
 */
class OneEuroFilter1D(
    private val minCutoff: Float = 1.7f,
    private val beta: Float = 3.6f,
    private val dCutoff: Float = 1.0f,
    private val maxRestStep: Float = 0.22f
) {
    private var xPrev: Float? = null
    private var dxPrev: Float = 0f
    private var pendingOutlier: Float? = null

    data class FilterOutput(val value: Float, val jumped: Boolean)

    fun reset() {
        xPrev = null
        dxPrev = 0f
        pendingOutlier = null
    }

    private fun alpha(dt: Float, cutoff: Float): Float {
        val safeDt = dt.coerceAtLeast(0.001f)
        val tau = (1.0 / (2.0 * PI * cutoff)).toFloat()
        return 1f / (1f + tau / safeDt)
    }

    fun filter(x: Float, dt: Float): FilterOutput {
        val prev = xPrev
        if (prev == null || !x.isFinite()) {
            xPrev = x
            dxPrev = 0f
            pendingOutlier = null
            return FilterOutput(x, false)
        }

        val jump = abs(x - prev)
        if (maxRestStep > 0f && abs(dxPrev) < 2.2f && jump > maxRestStep) {
            val pending = pendingOutlier
            if (pending != null && abs(x - pending) < maxRestStep * 0.7f) {
                // Confirmed persistent re-entry -> re-lock cleanly with zero velocity spike
                xPrev = x
                dxPrev = 0f
                pendingOutlier = null
                return FilterOutput(x, true)
            }
            pendingOutlier = x
            return FilterOutput(prev, true)
        }
        pendingOutlier = null

        val safeDt = dt.coerceAtLeast(0.001f)
        val rawDx = (x - prev) / safeDt
        val aD = alpha(safeDt, dCutoff)
        val dxHat = aD * rawDx + (1f - aD) * dxPrev
        val cutoff = minCutoff + beta * abs(dxHat)
        val aX = alpha(safeDt, cutoff)
        val xHat = aX * x + (1f - aX) * prev

        xPrev = xHat
        dxPrev = dxHat
        return FilterOutput(xHat, false)
    }
}

class PoseFilterBank {
    private val lm2DX = Array(33) { OneEuroFilter1D(1.7f, 3.6f, 1.0f, 0.22f) }
    private val lm2DY = Array(33) { OneEuroFilter1D(1.7f, 3.6f, 1.0f, 0.22f) }

    private val lm3DX = Array(33) { OneEuroFilter1D(1.4f, 2.0f, 1.0f, 0.45f) }
    private val lm3DY = Array(33) { OneEuroFilter1D(1.4f, 2.0f, 1.0f, 0.45f) }
    private val lm3DZ = Array(33) { OneEuroFilter1D(1.1f, 1.4f, 1.0f, 0.55f) }

    data class FilteredPose(
        val landmarks2D: List<Point2D>,
        val worldLandmarks3D: List<Point3D>?,
        val anyLimbJump: Boolean
    )

    fun reset() {
        for (i in 0 until 33) {
            lm2DX[i].reset(); lm2DY[i].reset()
            lm3DX[i].reset(); lm3DY[i].reset(); lm3DZ[i].reset()
        }
    }

    fun filter(raw2D: List<Point2D>, raw3D: List<Point3D>?, dt: Float): FilteredPose {
        var anyJump = false
        val out2D = raw2D.mapIndexed { idx, pt ->
            if (pt.visibility < 0.35f) {
                lm2DX[idx].reset()
                lm2DY[idx].reset()
                pt.copy(jumped = true)
            } else {
                val fx = lm2DX[idx].filter(pt.x, dt)
                val fy = lm2DY[idx].filter(pt.y, dt)
                val jumped = fx.jumped || fy.jumped
                if (idx in 11..16 && jumped) anyJump = true
                Point2D(fx.value, fy.value, pt.visibility, jumped)
            }
        }

        val out3D = if (raw3D != null && raw3D.size == 33) {
            raw3D.mapIndexed { idx, pt ->
                if (pt.visibility < 0.35f) {
                    lm3DX[idx].reset(); lm3DY[idx].reset(); lm3DZ[idx].reset()
                    pt
                } else {
                    Point3D(
                        x = lm3DX[idx].filter(pt.x, dt).value,
                        y = lm3DY[idx].filter(pt.y, dt).value,
                        z = lm3DZ[idx].filter(pt.z, dt).value,
                        visibility = pt.visibility
                    )
                }
            }
        } else null

        return FilteredPose(out2D, out3D, anyJump)
    }
}
