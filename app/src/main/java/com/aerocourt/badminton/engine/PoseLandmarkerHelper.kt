package com.aerocourt.badminton.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Log
import androidx.camera.core.ImageProxy
import com.aerocourt.badminton.model.BilingualText
import com.aerocourt.badminton.model.Point2D
import com.aerocourt.badminton.model.Point3D
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import kotlin.math.max

class PoseLandmarkerHelper(
    private val context: Context,
    private val onResult: (landmarks2D: List<Point2D>, world3D: List<Point3D>?, timestampMs: Long, imageAspectWH: Float) -> Unit,
    private val onStatusChange: (BilingualText) -> Unit
) {
    private var poseLandmarker: PoseLandmarker? = null
    private var lastTimestampMs: Long = 0L
    private var reusableBitmap: Bitmap? = null
    @Volatile private var latestImageAspectWH: Float = 9f / 16f

    init {
        setupPoseLandmarker()
    }

    private fun setupPoseLandmarker() {
        val modelCandidates = listOf("pose_landmarker_full.task", "pose_landmarker_lite.task")
        val delegates = listOf(Delegate.GPU, Delegate.CPU)

        for (modelName in modelCandidates) {
            for (delegate in delegates) {
                try {
                    val baseOptions = BaseOptions.builder()
                        .setDelegate(delegate)
                        .setModelAssetPath(modelName)
                        .build()

                    val options = PoseLandmarker.PoseLandmarkerOptions.builder()
                        .setBaseOptions(baseOptions)
                        .setRunningMode(RunningMode.LIVE_STREAM)
                        .setNumPoses(1)
                        .setMinPoseDetectionConfidence(0.58f)
                        .setMinPosePresenceConfidence(0.58f)
                        .setMinTrackingConfidence(0.58f)
                        .setResultListener { result, input -> returnLivestreamResult(result, input) }
                        .setErrorListener { err ->
                            Log.w(TAG, "MediaPipe runtime warning: ${err.message}")
                        }
                        .build()

                    poseLandmarker = PoseLandmarker.createFromOptions(context, options)
                    val tag = if (modelName.contains("full")) "Full" else "Lite"
                    onStatusChange(
                        BilingualText(
                            zh = "3D骨骼引擎就绪 ($tag · ${delegate.name}) · v2.1.0",
                            en = "3D Pose Engine Ready ($tag · ${delegate.name}) · v2.1.0"
                        )
                    )
                    return
                } catch (e: Exception) {
                    Log.w(TAG, "Init attempt failed ($modelName / $delegate): ${e.message}")
                }
            }
        }
        onStatusChange(
            BilingualText(
                zh = "⚠️ 未找到骨骼模型，可使用内置仿真体验",
                en = "⚠️ Pose model missing — Built-in Demo ready"
            )
        )
    }

    fun detectLiveStream(imageProxy: ImageProxy, isFrontCamera: Boolean) {
        val landmarker = poseLandmarker
        if (landmarker == null) {
            imageProxy.close()
            return
        }

        val width = imageProxy.width
        val height = imageProxy.height
        val rotation = imageProxy.imageInfo.rotationDegrees

        val bmp = reusableBitmap?.takeIf { it.width == width && it.height == height }
            ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { reusableBitmap = it }

        imageProxy.planes[0].buffer.rewind()
        bmp.copyPixelsFromBuffer(imageProxy.planes[0].buffer)
        imageProxy.close()

        val matrix = Matrix().apply {
            postRotate(rotation.toFloat())
            if (isFrontCamera) {
                postScale(-1f, 1f)
            }
        }

        val rotatedBitmap = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (rotatedBitmap.height > 0) {
            latestImageAspectWH = rotatedBitmap.width.toFloat() / rotatedBitmap.height.toFloat()
        }
        val mpImage = BitmapImageBuilder(rotatedBitmap).build()

        val frameTs = max(lastTimestampMs + 1L, SystemClock.uptimeMillis())
        lastTimestampMs = frameTs

        try {
            landmarker.detectAsync(mpImage, frameTs)
        } catch (e: Exception) {
            Log.w(TAG, "detectAsync error: ${e.message}")
        }
    }

    private fun returnLivestreamResult(result: PoseLandmarkerResult, input: MPImage) {
        val poses = result.landmarks()
        if (poses.isEmpty() || poses[0].size < 33) return

        val aspect = if (input.height > 0) input.width.toFloat() / input.height.toFloat() else latestImageAspectWH

        val lm2D = poses[0].map { lm ->
            Point2D(
                x = lm.x(),
                y = lm.y(),
                visibility = lm.visibility().orElse(0.9f)
            )
        }

        val worldPoses = result.worldLandmarks()
        val lm3D = if (worldPoses.isNotEmpty() && worldPoses[0].size >= 33) {
            worldPoses[0].map { w ->
                Point3D(
                    x = w.x(),
                    y = w.y(),
                    z = w.z(),
                    visibility = w.visibility().orElse(0.9f)
                )
            }
        } else null

        onResult(lm2D, lm3D, result.timestampMs(), aspect)
    }

    fun close() {
        poseLandmarker?.close()
        poseLandmarker = null
    }

    companion object {
        private const val TAG = "PoseLandmarkerHelper"
    }
}
