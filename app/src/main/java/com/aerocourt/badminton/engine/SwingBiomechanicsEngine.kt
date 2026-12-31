package com.aerocourt.badminton.engine

import com.aerocourt.badminton.model.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.*

class SwingBiomechanicsEngine {

    private val filterBank = PoseFilterBank()
    private val frameHistory = ArrayDeque<FrameTelemetry>(150)
    private val activeSwingFrames = mutableListOf<FrameTelemetry>()

    var scaleInitialized = false
        private set
    var normUnitsPerMeter = 0.42f
        private set
    private var maxObservedShoulderNorm = 0f

    private var lastFrameTsMs: Long = 0L
    var measuredFps: Float = 30f
        private set

    var swingPhase: SwingPhase = SwingPhase.IDLE
        private set
    private var consecutiveTriggerFrames = 0
    private var activePeakSpeed = 0f
    private var followEndMs = 0L
    private var cooldownUntilMs = 0L
    private var armingUntilMs = 0L

    private var resolvedArmRight = true
    private var rightActivity = 0f
    private var leftActivity = 0f
    private var prevRightW: Point2D? = null
    private var prevLeftW: Point2D? = null

    private var swingCounter = 0

    data class ProcessOutput(
        val telemetry: FrameTelemetry,
        val phase: SwingPhase,
        val completedSwing: SwingRecord?,
        val transientHint: BilingualText?
    )

    fun reset(resetScale: Boolean = false, warmupMs: Long = 0L, nowMs: Long = System.currentTimeMillis()) {
        filterBank.reset()
        frameHistory.clear()
        activeSwingFrames.clear()
        swingPhase = if (warmupMs > 0) SwingPhase.WARMUP else SwingPhase.IDLE
        consecutiveTriggerFrames = 0
        activePeakSpeed = 0f
        lastFrameTsMs = 0L
        prevRightW = null
        prevLeftW = null
        if (warmupMs > 0) armingUntilMs = nowMs + warmupMs
        if (resetScale) {
            scaleInitialized = false
            maxObservedShoulderNorm = 0f
        }
    }

    fun triggerRecalibration(nowMs: Long) {
        scaleInitialized = false
        maxObservedShoulderNorm = 0f
        armingUntilMs = nowMs + 1200L
        swingPhase = SwingPhase.WARMUP
    }

    fun processPoseFrame(
        raw2D: List<Point2D>,
        raw3D: List<Point3D>?,
        timestampMs: Long,
        aspectRatioWH: Float,
        userHeightCm: Float,
        racketLengthCm: Float,
        triggerSpeedKmh: Float,
        strokeType: StrokeType,
        handPref: HandPreference,
        latestOpticalShuttle: ShuttleFlightSummary? = null,
        isSimulated: Boolean = false
    ): ProcessOutput? {
        if (raw2D.size < 33) return null
        val safeAspect = aspectRatioWH.coerceIn(0.35f, 2.85f)

        val dtS = if (lastFrameTsMs > 0L && timestampMs > lastFrameTsMs) {
            ((timestampMs - lastFrameTsMs) / 1000f).coerceIn(0.006f, 0.20f)
        } else {
            1f / 30f
        }
        lastFrameTsMs = timestampMs
        measuredFps = measuredFps * 0.88f + (1f / dtS) * 0.12f

        val filtered = if (isSimulated) {
            PoseFilterBank.FilteredPose(raw2D, raw3D, false)
        } else {
            filterBank.filter(raw2D, raw3D, dtS)
        }

        val lm = filtered.landmarks2D
        val wlm = filtered.worldLandmarks3D
        val heightM = (userHeightCm.coerceIn(120f, 225f)) / 100f
        val racketM = (racketLengthCm.coerceIn(55f, 72f)) / 100f

        fun toAspect(k: Int) = Point2D(lm[k].x * safeAspect, lm[k].y, lm[k].visibility, lm[k].jumped)

        // 1. Multi-segment Anthropometric Scale Calibration
        if (swingPhase == SwingPhase.IDLE || swingPhase == SwingPhase.WARMUP || !scaleInitialized) {
            val ls = toAspect(11); val rs = toAspect(12)
            val le = toAspect(13); val re = toAspect(14)
            val lh = toAspect(23); val rh = toAspect(24)
            val nose = toAspect(0)

            if (ls.visibility > 0.55f && rs.visibility > 0.55f) {
                val estimates = mutableListOf<Float>()
                val shWidth = dist2D(ls, rs)
                maxObservedShoulderNorm = max(shWidth, maxObservedShoulderNorm * 0.995f)
                if (maxObservedShoulderNorm > 0.04f) {
                    estimates.add(maxObservedShoulderNorm / (0.238f * heightM))
                }
                if (nose.visibility > 0.6f && lm[0].y in 0.03f..0.85f) {
                    val midS = Point2D((ls.x + rs.x) * 0.5f, (ls.y + rs.y) * 0.5f)
                    val headNeck = dist2D(nose, midS)
                    if (headNeck > 0.03f) estimates.add(headNeck / (0.168f * heightM))
                }
                val maxArm = max(
                    if (le.visibility > 0.55f) dist2D(ls, le) else 0f,
                    if (re.visibility > 0.55f) dist2D(rs, re) else 0f
                )
                if (maxArm > 0.035f) estimates.add(maxArm / (0.186f * heightM))

                if (lh.visibility > 0.68f && rh.visibility > 0.68f && lm[23].y < 0.90f && lm[24].y < 0.90f) {
                    val midS = Point2D((ls.x + rs.x) * 0.5f, (ls.y + rs.y) * 0.5f)
                    val midH = Point2D((lh.x + rh.x) * 0.5f, (lh.y + rh.y) * 0.5f)
                    val torso = dist2D(midS, midH)
                    if (torso > 0.06f) estimates.add(torso / (0.288f * heightM))
                }

                if (estimates.isNotEmpty()) {
                    estimates.sort()
                    val pick = estimates[(estimates.size * 0.68f).toInt().coerceAtMost(estimates.lastIndex)]
                    val clamped = pick.coerceIn(0.16f / heightM, 2.35f / heightM)
                    if (!scaleInitialized) {
                        normUnitsPerMeter = clamped
                        scaleInitialized = true
                    } else {
                        normUnitsPerMeter = normUnitsPerMeter * 0.92f + clamped * 0.08f
                    }
                }
            }
        }

        // 2. Dominant Arm Resolution
        when (handPref) {
            HandPreference.RIGHT -> resolvedArmRight = true
            HandPreference.LEFT -> resolvedArmRight = false
            HandPreference.AUTO -> {
                if (swingPhase == SwingPhase.IDLE || swingPhase == SwingPhase.WARMUP) {
                    val rw = toAspect(16); val lw = toAspect(15)
                    val prw = prevRightW; val plw = prevLeftW
                    if (prw != null && plw != null) {
                        val rv = if (rw.visibility > 0.5f) dist2D(rw, prw) / dtS else 0f
                        val lv = if (lw.visibility > 0.5f) dist2D(lw, plw) / dtS else 0f
                        rightActivity = rightActivity * 0.82f + rv * 0.18f
                        leftActivity = leftActivity * 0.82f + lv * 0.18f
                        if (leftActivity > rightActivity * 1.28f && lw.visibility > 0.6f) resolvedArmRight = false
                        else if (rightActivity > leftActivity * 1.15f && rw.visibility > 0.6f) resolvedArmRight = true
                    }
                    prevRightW = rw; prevLeftW = lw
                }
            }
        }

        val sIdx = if (resolvedArmRight) 12 else 11
        val eIdx = if (resolvedArmRight) 14 else 13
        val wIdx = if (resolvedArmRight) 16 else 15
        val iIdx = if (resolvedArmRight) 20 else 19
        val hIdx = if (resolvedArmRight) 24 else 23
        val nsIdx = if (resolvedArmRight) 11 else 12

        val domS = toAspect(sIdx)
        val domE = toAspect(eIdx)
        val domW = toAspect(wIdx)
        val domI = toAspect(iIdx)
        val rawDomH = toAspect(hIdx)
        val nonS = toAspect(nsIdx)

        if (domS.visibility < 0.45f || domE.visibility < 0.45f || domW.visibility < 0.42f) return null

        val virtualDomH = if (rawDomH.visibility > 0.6f && lm[hIdx].y < 0.92f) {
            rawDomH
        } else {
            Point2D(domS.x, domS.y + 0.288f * heightM * normUnitsPerMeter, 0.8f)
        }

        // 3. View-Invariant 3D + 2D Joint Angles
        var viewAngleDeg = 45
        var shoulderAzimuthDeg = 0f
        if (wlm != null) {
            val dx3 = wlm[12].x - wlm[11].x
            val dz3 = wlm[12].z - wlm[11].z
            shoulderAzimuthDeg = atan2(dz3, dx3) * (180f / PI.toFloat())
            viewAngleDeg = (atan2(abs(dz3), abs(dx3)) * (180f / PI.toFloat())).roundToInt()
        }

        val elbow2D = calcAngle2D(domS, domE, domW)
        val shoulder2D = calcAngle2D(virtualDomH, domS, domE)
        val elbowDeg: Float
        val shoulderDeg: Float
        if (wlm != null && domE.visibility > 0.6f && domW.visibility > 0.6f) {
            val e3d = calcAngle3D(wlm[sIdx], wlm[eIdx], wlm[wIdx])
            val s3d = calcAngle3D(wlm[hIdx], wlm[sIdx], wlm[eIdx])
            elbowDeg = 0.82f * e3d + 0.18f * elbow2D
            shoulderDeg = 0.78f * s3d + 0.22f * shoulder2D
        } else {
            elbowDeg = elbow2D
            shoulderDeg = shoulder2D
        }

        // 4. Stable Shaft Vector & Anti-Spike Rigid-Body Speed
        val prev = frameHistory.lastOrNull()
        val prev2 = if (frameHistory.size >= 2) frameHistory[frameHistory.size - 2] else null

        var fx = domW.x - domE.x
        var fy = domW.y - domE.y
        val forearmLen = hypot(fx, fy)
        val refForearm = 0.146f * heightM * normUnitsPerMeter
        val foreshortenConf = (forearmLen / max(0.02f, 0.55f * refForearm)).coerceIn(0.12f, 1.0f)

        if (forearmLen > 1e-4f) {
            fx /= forearmLen; fy /= forearmLen
        } else {
            fx = 0f; fy = -1f
        }

        var rx = fx; var ry = fy
        if (isSimulated && domI.visibility > 0.8f) {
            var hx = domI.x - domW.x; var hy = domI.y - domW.y
            val hl = hypot(hx, hy).coerceAtLeast(1e-4f)
            hx /= hl; hy /= hl
            rx = fx * 0.28f + hx * 0.72f
            ry = fy * 0.28f + hy * 0.72f
            val rn = hypot(rx, ry).coerceAtLeast(1e-4f)
            rx /= rn; ry /= rn
        }

        val racketNorm = racketM * normUnitsPerMeter
        val effLever = if (isSimulated) 0.92f else (0.50f + 0.40f * foreshortenConf)
        val tipAspect = Point2D(
            x = domW.x + rx * racketNorm * effLever,
            y = domW.y + ry * racketNorm * effLever
        )

        val clippedTop = lm[wIdx].y < 0.035f
        val outOfBorder = lm[wIdx].x < 0.02f || lm[wIdx].x > 0.98f || lm[wIdx].y < 0.015f || lm[wIdx].y > 0.985f
        val lowConf = domS.visibility < 0.56f || domE.visibility < 0.56f || domW.visibility < 0.56f
        val curArmLen = dist2D(domS, domE) + forearmLen
        val sameArm = prev != null && prev.resolvedArmRight == resolvedArmRight
        val armTeleport = if (prev != null && sameArm && prev.armLenNorm > 0.03f) abs(curArmLen - prev.armLenNorm) / prev.armLenNorm > 0.45f else false

        var isGlitch = !isSimulated && (outOfBorder || lowConf || armTeleport || filtered.anyLimbJump)
        var wristSpeedMs = 0f
        var racketSpeedMs = 0f

        if (sameArm && !isGlitch && dtS > 0.002f && prev != null) {
            val step1WristM = dist2D(domW, prev.domW) / normUnitsPerMeter
            val maxAllowedStepM = if (prev.wristSpeedMs > 3.5f) 0.95f else 0.48f
            if (!isSimulated && step1WristM > maxAllowedStepM) {
                isGlitch = true
            } else {
                var rawWristMs = step1WristM / dtS
                var rawTipMs = (dist2D(tipAspect, Point2D(prev.tipNorm.x * safeAspect, prev.tipNorm.y)) / normUnitsPerMeter) / dtS

                if (prev2 != null && prev2.resolvedArmRight == resolvedArmRight && !prev.isGlitch) {
                    val dt2 = dtS + prev.dtS
                    val cWrist = (dist2D(domW, prev2.domW) / normUnitsPerMeter) / dt2
                    val cTip = (dist2D(tipAspect, Point2D(prev2.tipNorm.x * safeAspect, prev2.tipNorm.y)) / normUnitsPerMeter) / dt2
                    rawWristMs = 0.52f * rawWristMs + 0.48f * cWrist
                    rawTipMs = 0.55f * rawTipMs + 0.45f * cTip
                }

                val elbowExtRate = max(0f, (elbowDeg - prev.elbowDeg) / dtS)
                val pronationWhip = if (isSimulated) 1.32f
                else if (rawWristMs > 2.6f) 1.06f + ((elbowExtRate - 60f) / 520f).coerceIn(0f, 0.28f)
                else 1.0f

                val fpsArcComp = if (!isSimulated && dtS > 0.024f && rawWristMs > 3.0f) 1.10f else 1.0f
                val candTipMs = (max(rawTipMs, rawWristMs * 1.42f) * pronationWhip * fpsArcComp).coerceIn(0f, 70.8f)
                val candWristMs = (rawWristMs * fpsArcComp).coerceIn(0f, 25.0f)

                if (isSimulated) {
                    racketSpeedMs = prev.racketSpeedMs * 0.18f + candTipMs * 0.82f
                    wristSpeedMs = prev.wristSpeedMs * 0.22f + candWristMs * 0.78f
                } else {
                    val maxStepUp = if (prev.racketSpeedMs < 2.5f) 14.0f else (prev.racketSpeedMs * 2.45f + 12.0f)
                    val guardedTip = min(candTipMs, maxStepUp)
                    racketSpeedMs = (prev.racketSpeedMs * 0.16f + guardedTip * 0.84f).coerceIn(0f, 69.5f)
                    wristSpeedMs = (prev.wristSpeedMs * 0.20f + candWristMs * 0.80f).coerceIn(0f, 24.5f)
                }
            }
        } else if (prev != null && isGlitch) {
            racketSpeedMs = prev.racketSpeedMs * 0.60f
            wristSpeedMs = prev.wristSpeedMs * 0.60f
        }

        val sVecX = domS.x - nonS.x
        val sVecY = domS.y - nonS.y
        val sVecLen = hypot(sVecX, sVecY)
        val hasAxis = sVecLen > 0.02f

        val telemetry = FrameTelemetry(
            timestampMs = timestampMs,
            dtS = dtS,
            imageAspectWH = safeAspect,
            isGlitch = isGlitch,
            clippedTop = clippedTop,
            isSimulated = isSimulated,
            resolvedArmRight = resolvedArmRight,
            landmarks2D = lm,
            domS = domS,
            domE = domE,
            domW = domW,
            domH = virtualDomH,
            nonS = nonS,
            tipNorm = Point2D(tipAspect.x / safeAspect, tipAspect.y),
            shoulderAxisX = if (hasAxis) sVecX / sVecLen else 0f,
            shoulderAxisY = if (hasAxis) sVecY / sVecLen else 0f,
            hasShoulderAxis = hasAxis,
            wlmDomWX = wlm?.get(wIdx)?.x,
            wlmNonSX = wlm?.get(nsIdx)?.x,
            elbowDeg = elbowDeg,
            shoulderDeg = shoulderDeg,
            shoulderAzimuthDeg = shoulderAzimuthDeg,
            viewAngleDeg = viewAngleDeg,
            shoulderSpanM = dist2D(domS, nonS) / normUnitsPerMeter,
            wristSpeedKmh = wristSpeedMs * 3.6f,
            racketSpeedKmh = racketSpeedMs * 3.6f,
            wristSpeedMs = wristSpeedMs,
            racketSpeedMs = racketSpeedMs,
            accelMs2 = if (prev != null && !isGlitch) abs(racketSpeedMs - prev.racketSpeedMs) / dtS else 0f,
            armLenNorm = curArmLen,
            bodyMidXNorm = (domS.x + nonS.x) * 0.5f,
            bodyMidYNorm = (domS.y + nonS.y) * 0.5f
        )

        if (frameHistory.size >= 140) frameHistory.removeFirst()
        frameHistory.addLast(telemetry)

        var completed: SwingRecord? = null
        var hint: BilingualText? = null

        if (!isSimulated && timestampMs < armingUntilMs) {
            swingPhase = SwingPhase.WARMUP
            return ProcessOutput(telemetry, swingPhase, null, null)
        } else if (swingPhase == SwingPhase.WARMUP) {
            swingPhase = SwingPhase.IDLE
        }

        val trigger = triggerSpeedKmh.coerceIn(18f, 85f)

        when (swingPhase) {
            SwingPhase.WARMUP -> {}
            SwingPhase.IDLE -> {
                if (timestampMs >= cooldownUntilMs) {
                    val accelOk = !telemetry.isGlitch && telemetry.racketSpeedKmh >= trigger && telemetry.wristSpeedKmh >= 10.5f
                    consecutiveTriggerFrames = if (accelOk) consecutiveTriggerFrames + 1 else 0
                    val needed = if (isSimulated) 1 else 2
                    if (consecutiveTriggerFrames >= needed) {
                        activeSwingFrames.clear()
                        val prepCount = min(28, frameHistory.size)
                        val startIdx = frameHistory.size - prepCount
                        for (i in startIdx until frameHistory.size) {
                            activeSwingFrames.add(frameHistory[i])
                        }
                        activePeakSpeed = telemetry.racketSpeedKmh
                        consecutiveTriggerFrames = 0
                        swingPhase = SwingPhase.SWINGING
                    }
                }
            }
            SwingPhase.SWINGING -> {
                activeSwingFrames.add(telemetry)
                if (!telemetry.isGlitch && telemetry.racketSpeedKmh > activePeakSpeed) {
                    activePeakSpeed = telemetry.racketSpeedKmh
                }
                if (telemetry.racketSpeedKmh < max(trigger * 0.60f, activePeakSpeed * 0.44f) || activeSwingFrames.size > 75) {
                    swingPhase = SwingPhase.FOLLOW_THROUGH
                    followEndMs = timestampMs + 340L
                }
            }
            SwingPhase.FOLLOW_THROUGH -> {
                activeSwingFrames.add(telemetry)
                if (timestampMs >= followEndMs || activeSwingFrames.size > 105) {
                    val res = evaluateCompletedSwing(strokeType, safeAspect, latestOpticalShuttle, timestampMs)
                    completed = res.first
                    hint = res.second
                    swingPhase = SwingPhase.IDLE
                    cooldownUntilMs = timestampMs + if (completed != null) 550L else 280L
                }
            }
        }

        return ProcessOutput(telemetry, swingPhase, completed, hint)
    }

    private fun evaluateCompletedSwing(
        strokeType: StrokeType,
        aspectRatioWH: Float,
        latestOpticalShuttle: ShuttleFlightSummary?,
        nowMs: Long
    ): Pair<SwingRecord?, BilingualText?> {
        val clean = activeSwingFrames.filter { !it.isGlitch }
        val clippedAny = activeSwingFrames.any { it.clippedTop }
        activeSwingFrames.clear()

        if (clean.size < 6) return null to null

        var peakIdx = 0
        for (i in 1 until clean.size) {
            if (clean[i].racketSpeedKmh > clean[peakIdx].racketSpeedKmh) peakIdx = i
        }
        val peakF = clean[peakIdx]
        val armLen = max(0.05f, peakF.armLenNorm)

        var wristPath = 0f
        var tipSpan = 0f
        var minWristY = Float.POSITIVE_INFINITY
        var maxFollowY = Float.NEGATIVE_INFINITY
        val tip0 = Point2D(clean[0].tipNorm.x * aspectRatioWH, clean[0].tipNorm.y)

        for (i in 1 until clean.size) {
            wristPath += dist2D(clean[i].domW, clean[i - 1].domW)
            val tipCur = Point2D(clean[i].tipNorm.x * aspectRatioWH, clean[i].tipNorm.y)
            tipSpan = max(tipSpan, dist2D(tip0, tipCur))
        }
        for (i in 0..min(clean.lastIndex, peakIdx + 2)) {
            minWristY = min(minWristY, clean[i].domW.y)
        }
        for (i in peakIdx..clean.lastIndex) {
            maxFollowY = max(maxFollowY, clean[i].domW.y)
        }

        val wristPathM = wristPath / normUnitsPerMeter
        val tipChordM = tipSpan / normUnitsPerMeter

        if (!peakF.isSimulated) {
            if (wristPathM < 0.24f || tipChordM < 0.42f || peakF.wristSpeedKmh < 11.5f) {
                return null to BilingualText("动作幅度过小，已自动忽略手部微动", "Micro-movement ignored — make a full swing")
            }
            if (strokeType == StrokeType.SMASH || strokeType == StrokeType.CLEAR) {
                val lifted = minWristY < peakF.domS.y + 0.16f * armLen
                val struckDown = (maxFollowY - minWristY) > 0.18f * armLen
                if (!lifted || !struckDown) {
                    return null to BilingualText("未检测到高点举拍向下挥击轨迹，已过滤日常动作", "Non-overhead motion filtered out")
                }
            } else if (minWristY > peakF.domH.y) {
                return null to BilingualText("手腕低于髋部，已忽略非平抽挥拍动作", "Wrist below hip — non-drive motion ignored")
            }
        }

        var maxWristKmh = 1f
        var maxAccel = 0f
        var speedSum = 0f
        for (fr in clean) {
            maxWristKmh = max(maxWristKmh, fr.wristSpeedKmh)
            maxAccel = max(maxAccel, fr.accelMs2)
            speedSum += fr.racketSpeedKmh
        }

        var accelStartIdx = max(1, peakIdx - 3)
        for (i in peakIdx downTo 1) {
            if (clean[i].wristSpeedKmh < maxWristKmh * 0.52f) {
                accelStartIdx = i
                break
            }
        }

        val truePrep = clean.subList(0, max(2, accelStartIdx + 1))
        val prePeak = clean.subList(0, max(2, peakIdx))
        val follow = clean.subList(peakIdx, clean.size)

        val maxPrepShoulder = truePrep.maxOf { it.shoulderDeg }
        val minPrepElbow = prePeak.minOf { it.elbowDeg }

        var minAz = Float.POSITIVE_INFINITY; var maxAz = Float.NEGATIVE_INFINITY
        var minSpan = Float.POSITIVE_INFINITY; var maxSpan = 0f
        var has3D = false
        for (fr in clean) {
            if (fr.wlmDomWX != null) {
                has3D = true
                minAz = min(minAz, fr.shoulderAzimuthDeg)
                maxAz = max(maxAz, fr.shoulderAzimuthDeg)
            }
            minSpan = min(minSpan, fr.shoulderSpanM)
            maxSpan = max(maxSpan, fr.shoulderSpanM)
        }
        val rot3D = if (has3D) (maxAz - minAz).coerceIn(0f, 115f) else 0f
        val rot2DRatio = if (maxSpan > 0.05f) ((maxSpan - minSpan) / maxSpan).coerceIn(0f, 0.85f) else 0.25f
        val effectiveTurnDeg = if (has3D) max(rot3D, rot2DRatio * 85f) else rot2DRatio * 95f

        val meanSpeedKmh = max(5f, speedSum / clean.size)
        val whipGain = (peakF.racketSpeedKmh / max(8f, maxWristKmh)).coerceIn(1.05f, 5.0f)

        var impactElbow = peakF.elbowDeg
        var impactHeightRatio = (peakF.domS.y - peakF.domW.y) / armLen
        for (k in max(0, peakIdx - 1)..min(clean.lastIndex, peakIdx + 1)) {
            impactElbow = max(impactElbow, clean[k].elbowDeg)
            impactHeightRatio = max(impactHeightRatio, (clean[k].domS.y - clean[k].domW.y) / armLen)
        }

        val impulseRatio = peakF.racketSpeedKmh / meanSpeedKmh

        var crossedMidline = false
        var droppedBelowChest = false
        var minBodyX = Float.POSITIVE_INFINITY
        var maxBodyX = Float.NEGATIVE_INFINITY

        for (fr in follow) {
            if (fr.domW.y > fr.domS.y + armLen * 0.30f) droppedBelowChest = true
            val domWX3 = fr.wlmDomWX
            val nonSX3 = fr.wlmNonSX
            if (domWX3 != null && nonSX3 != null) {
                val nonSide = sign(nonSX3).let { if (it == 0f) -1f else it }
                if (domWX3 * nonSide > -0.03f) crossedMidline = true
            }
            if (fr.hasShoulderAxis) {
                val proj = (fr.domW.x - fr.bodyMidXNorm) * fr.shoulderAxisX + (fr.domW.y - fr.bodyMidYNorm) * fr.shoulderAxisY
                if (proj < 0.015f) crossedMidline = true
            } else if (fr.domW.y > fr.domS.y + armLen * 0.52f) {
                crossedMidline = true
            }
        }
        for (fr in clean) {
            minBodyX = min(minBodyX, fr.bodyMidXNorm)
            maxBodyX = max(maxBodyX, fr.bodyMidXNorm)
        }
        val swayMeters = (maxBodyX - minBodyX) / normUnitsPerMeter

        // --- Bilingual 5-Dimension 100-Point Scoring ---
        val breakdown = mutableListOf<DimensionScore>()
        val issues = mutableListOf<BilingualText>()

        // 1. Prep (20)
        val s1: Int
        val d1Zh: String
        val d1En: String
        if (strokeType == StrokeType.DRIVE) {
            val e = rangeScore(maxPrepShoulder, 42f, 115f, 18f, 150f, 10f)
            val f = rangeScore(minPrepElbow, 65f, 128f, 40f, 160f, 10f)
            s1 = (e + f).roundToInt().coerceIn(4, 20)
            if (s1 >= 16) {
                d1Zh = "平抽挡举拍紧凑，肘部支点稳定。"
                d1En = "Compact racket preparation with stable front elbow fulcrum."
            } else {
                d1Zh = "准备肘位偏低或引拍偏慢，注意身前立腕。"
                d1En = "Elbow slightly low during prep — keep racket up in front of body."
            }
        } else {
            val e = rangeScore(maxPrepShoulder, 88f, 175f, 42f, 180f, 10f)
            val f = rangeScore(minPrepElbow, 50f, 100f, 32f, 145f, 10f)
            s1 = (e + f).roundToInt().coerceIn(4, 20)
            val notesZh = mutableListOf<String>()
            val notesEn = mutableListOf<String>()
            if (maxPrepShoulder < 82f) {
                notesZh.add("蓄力抬肘仅 ${maxPrepShoulder.roundToInt()}°(塌肘)")
                notesEn.add("Low elbow lift ${maxPrepShoulder.roundToInt()}° (dropped elbow)")
                issues.add(BilingualText(
                    "准备架拍时存在塌肘，请将持拍手肘抬高至与肩同高",
                    "Keep your hitting elbow up at shoulder height during preparation"
                ))
            } else {
                notesZh.add("架拍抬肘 ${maxPrepShoulder.roundToInt()}° 到位")
                notesEn.add("Solid elbow lift (${maxPrepShoulder.roundToInt()}°)")
            }
            if (minPrepElbow > 112f) {
                notesZh.add("引拍肘角 ${minPrepElbow.roundToInt()}°(折叠不足)")
                notesEn.add("Insufficient forearm cocking (${minPrepElbow.roundToInt()}°)")
                issues.add(BilingualText(
                    "引拍小臂后倒折叠不够，需放松手腕向脑后自然倒拍蓄力",
                    "Relax wrist and drop racket head deeper behind your back to load power"
                ))
            } else {
                notesZh.add("倒拍折叠 ${minPrepElbow.roundToInt()}° 充分")
                notesEn.add("Deep racket cocking (${minPrepElbow.roundToInt()}°)")
            }
            d1Zh = notesZh.joinToString("；") + "。"
            d1En = notesEn.joinToString("; ") + "."
        }
        breakdown.add(
            DimensionScore(
                key = "prep",
                name = BilingualText("1. 架拍与引拍蓄力", "1. Prep & Racket Cocking"),
                shortAxisLabel = BilingualText("架拍蓄力", "Prep"),
                maxScore = 20,
                score = s1,
                metricsText = BilingualText(
                    "蓄力抬肘 ${maxPrepShoulder.roundToInt()}° | 最小肘角 ${minPrepElbow.roundToInt()}°",
                    "Shoulder Lift ${maxPrepShoulder.roundToInt()}° | Min Elbow ${minPrepElbow.roundToInt()}°"
                ),
                explanation = BilingualText(d1Zh, d1En)
            )
        )

        // 2. Kinetic Chain (20)
        val s2Turn = if (strokeType == StrokeType.DRIVE) rangeScore(effectiveTurnDeg, 10f, 55f, 0f, 85f, 8f)
        else rangeScore(effectiveTurnDeg, 28f, 95f, 5f, 115f, 9f)
        val s2Whip = rangeScore(whipGain, 1.62f, 5.0f, 1.08f, 6.5f, if (strokeType == StrokeType.DRIVE) 12f else 11f)
        val s2 = (s2Turn + s2Whip).roundToInt().coerceIn(4, 20)
        val whipStr = "%.2f".format(Locale.US, whipGain)
        val d2Pair: BilingualText = when {
            s2 >= 16 -> BilingualText(
                "躯干转体充分(${effectiveTurnDeg.roundToInt()}°)，肩肘腕甩鞭增益达 ${whipStr}x。",
                "Strong torso rotation (${effectiveTurnDeg.roundToInt()}°) with ${whipStr}x kinetic whip gain."
            )
            effectiveTurnDeg < 22f && strokeType != StrokeType.DRIVE -> {
                issues.add(BilingualText(
                    "准备时侧身转体不足，建议非持拍肩对网侧身蹬转发力",
                    "Turn sideways more — point your non-racket shoulder toward the net"
                ))
                BilingualText(
                    "转体仅约 ${effectiveTurnDeg.roundToInt()}°，偏正面纯手臂发力。",
                    "Torso turn only ~${effectiveTurnDeg.roundToInt()}° — relying mostly on arm swing."
                )
            }
            else -> {
                issues.add(BilingualText(
                    "大小臂发力偏僵硬同步，体会大臂微制动甩动拍头的鞭打感",
                    "Decelerate upper arm before impact to whip forearm & racket head faster"
                ))
                BilingualText(
                    "鞭打增益 ${whipStr}x 偏低，存在同步抡臂。",
                    "Low whip gain (${whipStr}x) — stiff arm swing without sequential snap."
                )
            }
        }
        breakdown.add(
            DimensionScore(
                key = "chain",
                name = BilingualText("2. 蹬转与鞭打发力链", "2. Rotation & Kinetic Whip"),
                shortAxisLabel = BilingualText("鞭打发力", "Chain"),
                maxScore = 20,
                score = s2,
                metricsText = BilingualText(
                    "3D转体 ~${effectiveTurnDeg.roundToInt()}° | 鞭打比 ${whipStr}x",
                    "3D Turn ~${effectiveTurnDeg.roundToInt()}° | Whip Gain ${whipStr}x"
                ),
                explanation = d2Pair
            )
        )

        // 3. High Contact & Extension (25)
        val s3: Int
        val d3Pair: BilingualText
        if (strokeType == StrokeType.DRIVE) {
            val e = rangeScore(impactElbow, 128f, 170f, 88f, 180f, 14f)
            val h = rangeScore(impactHeightRatio, -0.18f, 0.48f, -0.6f, 0.88f, 11f)
            s3 = (e + h).roundToInt().coerceIn(5, 25)
            d3Pair = if (s3 >= 20) {
                BilingualText(
                    "平抽身前击球点稳固，肘伸展 ${impactElbow.roundToInt()}°。",
                    "Crisp front contact zone with ${impactElbow.roundToInt()}° elbow extension."
                )
            } else {
                BilingualText(
                    "注意在身前更高点抢点发力。",
                    "Intercept the shuttle earlier and higher in front of your body."
                )
            }
        } else {
            val e = rangeScore(impactElbow, 152f, 179f, 108f, 180f, 14f)
            val targetH = if (strokeType == StrokeType.CLEAR) 0.68f else 0.60f
            val h = rangeScore(impactHeightRatio, targetH, 1.12f, 0.12f, 1.30f, 11f)
            s3 = (e + h).roundToInt().coerceIn(5, 25)
            val notesZh = mutableListOf<String>()
            val notesEn = mutableListOf<String>()
            if (impactElbow < 144f) {
                notesZh.add("击球肘角仅 ${impactElbow.roundToInt()}°(屈肘缩手)")
                notesEn.add("Bent elbow at impact (${impactElbow.roundToInt()}°)")
                issues.add(BilingualText(
                    "击球瞬间明显屈肘缩手，请向上方最高点充分伸直手臂迎球",
                    "Reach up and fully extend your arm at the highest overhead contact point"
                ))
            } else {
                notesZh.add("击球手臂充分伸展(${impactElbow.roundToInt()}°)")
                notesEn.add("Full arm extension (${impactElbow.roundToInt()}°)")
            }
            if (impactHeightRatio < targetH - 0.12f) {
                notesZh.add("击球点偏低(${(impactHeightRatio * 100).roundToInt()}%)")
                notesEn.add("Late/low contact (${(impactHeightRatio * 100).roundToInt()}%)")
                issues.add(BilingualText(
                    "击球点偏低偏晚，请提前引拍抢头顶前上方高点",
                    "Contact point is low — prepare earlier to strike high in front of overhead"
                ))
            } else {
                notesZh.add("抢占头顶高击球点(${(impactHeightRatio * 100).roundToInt()}%)")
                notesEn.add("High overhead reach (${(impactHeightRatio * 100).roundToInt()}%)")
            }
            d3Pair = BilingualText(notesZh.joinToString("；") + "。", notesEn.joinToString("; ") + ".")
        }
        breakdown.add(
            DimensionScore(
                key = "impact",
                name = BilingualText("3. 最高击球点与伸展度", "3. Contact Height & Reach"),
                shortAxisLabel = BilingualText("高点伸展", "Impact"),
                maxScore = 25,
                score = s3,
                metricsText = BilingualText(
                    "击球肘角 ${impactElbow.roundToInt()}° | 肩上伸展比 ${(impactHeightRatio * 100).roundToInt()}%",
                    "Impact Elbow ${impactElbow.roundToInt()}° | Reach ${(impactHeightRatio * 100).roundToInt()}%"
                ),
                explanation = d3Pair
            )
        )

        // 4. Pronation Snap (20)
        val s4Imp = rangeScore(impulseRatio, 2.05f, 6.2f, 1.18f, 8.0f, 12f)
        val s4Acc = rangeScore(maxAccel, 110f, 2600f, 25f, 3800f, 8f)
        val s4 = (s4Imp + s4Acc).roundToInt().coerceIn(4, 20)
        val impStr = "%.2f".format(Locale.US, impulseRatio)
        val d4Pair = if (s4 >= 16) {
            BilingualText(
                "引拍放松、触球瞬间内旋闪动爆发极佳(脉冲比 ${impStr}x)。",
                "Explosive forearm pronation & grip snap at impact (impulse ${impStr}x)."
            )
        } else {
            issues.add(BilingualText(
                "全程握拍偏紧发死力，练习引拍松握、触球瞬间小臂内旋抓紧闪动",
                "Keep grip relaxed during swing, then pronate forearm & tighten fingers at impact"
            ))
            BilingualText(
                "脉冲比 ${impStr}x 偏匀速，缺少触球瞬间小臂内旋寸劲。",
                "Uniform speed (impulse ${impStr}x) — needs sharper forearm pronation snap."
            )
        }
        breakdown.add(
            DimensionScore(
                key = "snap",
                name = BilingualText("4. 内旋闪动加速爆发", "4. Pronation Snap & Burst"),
                shortAxisLabel = BilingualText("内旋爆发", "Snap"),
                maxScore = 20,
                score = s4,
                metricsText = BilingualText(
                    "闪动脉冲比 ${impStr}x | 峰值加速 ${maxAccel.roundToInt()} m/s²",
                    "Snap Impulse ${impStr}x | Peak Accel ${maxAccel.roundToInt()} m/s²"
                ),
                explanation = d4Pair
            )
        )

        // 5. Follow-Through & Core Balance (15)
        val s5Follow = when {
            strokeType == StrokeType.DRIVE -> 8.5f
            crossedMidline && droppedBelowChest -> 9f
            crossedMidline || droppedBelowChest -> 6.5f
            else -> 2.5f
        }
        val s5Bal = rangeScore(swayMeters, 0f, 0.30f, 0f, 0.72f, 6f)
        val s5 = (s5Follow + s5Bal).roundToInt().coerceIn(3, 15)
        val d5Pair = when {
            s5Follow >= 8f && s5Bal >= 4.8f -> BilingualText(
                "顺势跨过身体中线自然卸力收拍，重心稳定。",
                "Smooth cross-body follow-through with rock-solid core balance."
            )
            s5Follow < 5f -> {
                issues.add(BilingualText(
                    "击球后切忌半空急停刹车，让球拍顺惯性自然挥至非持拍侧腰腹卸力",
                    "Avoid braking mid-air after impact — let racket follow through across your waist"
                ))
                BilingualText(
                    "击球后半空急停未随挥卸力，长期易伤肩袖与手腕！",
                    "Abrupt stop after impact increases shoulder & wrist injury risk!"
                )
            }
            s5Bal < 4.5f -> {
                issues.add(BilingualText(
                    "挥拍时核心收紧，减少身体重心过度前冲晃动",
                    "Engage core muscles to reduce lateral body sway (${(swayMeters * 100).roundToInt()} cm)"
                ))
                BilingualText(
                    "重心水平偏移 ${(swayMeters * 100).roundToInt()}cm 偏大，注意核心稳定。",
                    "Body sway ${(swayMeters * 100).roundToInt()}cm is high — stabilize core posture."
                )
            }
            else -> BilingualText(
                "已向下收拍缓冲，可进一步放松跨过身体中线。",
                "Good downward deceleration; allow natural follow-through across body midline."
            )
        }
        breakdown.add(
            DimensionScore(
                key = "follow",
                name = BilingualText("5. 随挥卸力与重心稳定", "5. Follow-Through & Balance"),
                shortAxisLabel = BilingualText("随挥稳定", "Follow"),
                maxScore = 15,
                score = s5,
                metricsText = BilingualText(
                    "跨中线随挥: ${if (crossedMidline) "已达成" else "未跨中线"} | 偏移 ${(swayMeters * 100).roundToInt()}cm",
                    "Cross-Midline: ${if (crossedMidline) "Yes" else "No"} | Sway ${(swayMeters * 100).roundToInt()}cm"
                ),
                explanation = d5Pair
            )
        )

        val totalScore = breakdown.sumOf { it.score }
        val (gradeLetter, gradeLabel) = when {
            totalScore >= 90 -> "S" to BilingualText("S级 · 专业示范水准", "Grade S · Pro Benchmark")
            totalScore >= 80 -> "A" to BilingualText("A级 · 动作标准流畅", "Grade A · Clean Mechanics")
            totalScore >= 70 -> "B" to BilingualText("B级 · 发力基本规范", "Grade B · Solid Club Form")
            totalScore >= 60 -> "C" to BilingualText("C级 · 局部动作待纠偏", "Grade C · Needs Tuning")
            else -> "D" to BilingualText("D级 · 发力链需重构", "Grade D · Rebuild Chain")
        }

        // V3 Shuttlecock Speed Fusion: Optical Tracked V0 vs Biomechanical Sweet-Spot Restitution
        val hasOpticalHit = latestOpticalShuttle != null &&
            (nowMs - latestOpticalShuttle.lastTsMs) < 950L &&
            latestOpticalShuttle.startTsMs >= (clean.first().timestampMs - 120L)

        val sweetSpotFactor = 1.12f + 0.16f * (s3 / 25f) + 0.12f * (s4 / 20f)
        val aeroEstShuttleKmh = ((peakF.racketSpeedKmh * sweetSpotFactor) * 10f).roundToInt() / 10f

        val shuttleSpeedKmh: Float
        val shuttleEndKmh: Float
        val shuttleMeasured: Boolean
        if (hasOpticalHit && latestOpticalShuttle != null) {
            val maxPhys = max(peakF.racketSpeedKmh * 1.62f, peakF.racketSpeedKmh + 45f)
            shuttleSpeedKmh = ((latestOpticalShuttle.v0Kmh.coerceIn(peakF.racketSpeedKmh * 0.72f, maxPhys)) * 10f).roundToInt() / 10f
            shuttleEndKmh = min(shuttleSpeedKmh, latestOpticalShuttle.endKmh)
            shuttleMeasured = true
        } else {
            shuttleSpeedKmh = aeroEstShuttleKmh
            shuttleEndKmh = ((aeroEstShuttleKmh * 0.58f) * 10f).roundToInt() / 10f
            shuttleMeasured = false
        }
        val shuttleSpeedMs = ((shuttleSpeedKmh / 3.6f) * 10f).roundToInt() / 10f
        val smashFactor = ((shuttleSpeedKmh / max(15f, peakF.racketSpeedKmh)) * 100f).roundToInt() / 100f

        var cumMs = 0f
        val relTimes = FloatArray(clean.size)
        for (i in 1 until clean.size) {
            cumMs += clean[i].dtS * 1000f
            relTimes[i] = cumMs
        }
        val peakMs = relTimes[peakIdx]
        val curve = clean.mapIndexed { idx, fr ->
            val relT = (relTimes[idx] - peakMs).roundToInt()
            val shSample = if (relT >= 0) {
                val tFlyS = relT / 1000f
                val vMs = shuttleSpeedMs / (1f + ShuttlecockTracker.SHUTTLE_DRAG_K * shuttleSpeedMs * tFlyS)
                ((vMs * 3.6f) * 10f).roundToInt() / 10f
            } else null
            CurveSample(
                relativeMs = relT,
                racketKmh = (fr.racketSpeedKmh * 10f).roundToInt() / 10f,
                wristKmh = (fr.wristSpeedKmh * 10f).roundToInt() / 10f,
                shuttleKmh = shSample,
                isPeak = idx == peakIdx
            )
        }

        swingCounter++
        val nowDate = Date()
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.US).format(nowDate)
        val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(nowDate)

        val record = SwingRecord(
            id = swingCounter,
            timeStr = timeStr,
            dateStr = dateStr,
            strokeType = strokeType,
            peakSpeedKmh = (peakF.racketSpeedKmh * 10f).roundToInt() / 10f,
            peakSpeedMs = (peakF.racketSpeedMs * 10f).roundToInt() / 10f,
            shuttleSpeedKmh = shuttleSpeedKmh,
            shuttleSpeedMs = shuttleSpeedMs,
            shuttleEndKmh = shuttleEndKmh,
            shuttleMeasured = shuttleMeasured,
            smashFactor = smashFactor,
            wristSpeedKmh = (maxWristKmh * 10f).roundToInt() / 10f,
            whipGain = (whipGain * 100f).roundToInt() / 100f,
            peakAccelMs2 = maxAccel.roundToInt(),
            totalScore = totalScore,
            gradeLetter = gradeLetter,
            gradeLabel = gradeLabel,
            breakdown = breakdown,
            issues = issues,
            curvePoints = curve
        )

        val clipWarn = if (clippedAny) BilingualText(
            "⚠️ 挥拍最高点接近画面上边缘，建议手机后退半步或略微上仰",
            "⚠️ Racket neared top edge — step back slightly or tilt camera up"
        ) else null
        return record to clipWarn
    }

    private fun rangeScore(v: Float, idealLo: Float, idealHi: Float, minB: Float, maxB: Float, maxPts: Float): Float {
        if (v in idealLo..idealHi) return maxPts
        return if (v < idealLo) {
            if (v <= minB) maxPts * 0.22f
            else maxPts * (0.22f + 0.78f * ((v - minB) / max(1e-4f, idealLo - minB)))
        } else {
            if (v >= maxB) maxPts * 0.35f
            else maxPts * (0.35f + 0.65f * ((maxB - v) / max(1e-4f, maxB - idealHi)))
        }
    }

    private fun dist2D(a: Point2D, b: Point2D): Float = hypot(a.x - b.x, a.y - b.y)

    private fun calcAngle2D(a: Point2D, b: Point2D, c: Point2D): Float {
        val ux = a.x - b.x; val uy = a.y - b.y
        val vx = c.x - b.x; val vy = c.y - b.y
        val nu = hypot(ux, uy); val nv = hypot(vx, vy)
        if (nu < 1e-5f || nv < 1e-5f) return 180f
        return acos(((ux * vx + uy * vy) / (nu * nv)).coerceIn(-1f, 1f)) * (180f / PI.toFloat())
    }

    private fun calcAngle3D(a: Point3D, b: Point3D, c: Point3D): Float {
        val ux = a.x - b.x; val uy = a.y - b.y; val uz = a.z - b.z
        val vx = c.x - b.x; val vy = c.y - b.y; val vz = c.z - b.z
        val nu = sqrt(ux * ux + uy * uy + uz * uz)
        val nv = sqrt(vx * vx + vy * vy + vz * vz)
        if (nu < 1e-5f || nv < 1e-5f) return 180f
        return acos(((ux * vx + uy * vy + uz * vz) / (nu * nv)).coerceIn(-1f, 1f)) * (180f / PI.toFloat())
    }
}
