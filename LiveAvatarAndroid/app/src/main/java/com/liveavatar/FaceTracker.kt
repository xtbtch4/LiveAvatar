package com.liveavatar

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import java.nio.ByteBuffer
import kotlin.math.atan2
import kotlin.math.sqrt

class FaceTracker(
    context: Context,
    private val onUpdate: (AvatarPose, String) -> Unit
) {
    private val landmarker: FaceLandmarker
    private val gnmRegressor = runCatching { GnmLandmarkRegressor(context) }.getOrNull()
    private var frameCounter = 0
    private var gnmReady = false

    init {
        val base = BaseOptions.builder()
            .setModelAssetPath("face_landmarker.task")
            .build()
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(base)
            .setRunningMode(RunningMode.IMAGE)
            .setNumFaces(1)
            .setOutputFaceBlendshapes(true)
            .setOutputFacialTransformationMatrixes(true)
            .build()
        landmarker = FaceLandmarker.createFromOptions(context, options)
    }

    fun process(proxy: ImageProxy) {
        try {
            val yPlane = proxy.planes[0]
            val uPlane = proxy.planes[1]
            val vPlane = proxy.planes[2]
            val yBuffer = yPlane.buffer
            val uBuffer = uPlane.buffer
            val vBuffer = vPlane.buffer
            val yRowStride = yPlane.rowStride
            val uvRowStride = uPlane.rowStride
            val uvPixelStride = uPlane.pixelStride
            val pixels = IntArray(proxy.width * proxy.height)

            // ImageProxy YUV_420_888 has separate Y, U and V planes.
            // Reading plane[0] as RGBA produces a corrupt frame and prevents MediaPipe detection.
            for (y in 0 until proxy.height) {
                val yRow = y * yRowStride
                val uvRow = (y shr 1) * uvRowStride
                for (x in 0 until proxy.width) {
                    val yValue = (yBuffer.get(yRow + x).toInt() and 0xff) - 16
                    val uvOffset = uvRow + (x shr 1) * uvPixelStride
                    val uValue = (uBuffer.get(uvOffset).toInt() and 0xff) - 128
                    val vValue = (vBuffer.get(uvOffset).toInt() and 0xff) - 128
                    val yy = (yValue.coerceAtLeast(0) * 1192)
                    val r = ((yy + 1634 * vValue).coerceIn(0, 262143) shr 10)
                    val g = ((yy - 833 * vValue - 400 * uValue).coerceIn(0, 262143) shr 10)
                    val b = ((yy + 2066 * uValue).coerceIn(0, 262143) shr 10)
                    pixels[y * proxy.width + x] =
                        (0xff shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            val bitmap = Bitmap.createBitmap(proxy.width, proxy.height, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(pixels, 0, proxy.width, 0, 0, proxy.width, proxy.height)
            val rotation = proxy.imageInfo.rotationDegrees
            val inputBitmap = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    .also { bitmap.recycle() }
            } else bitmap

            val result = landmarker.detect(BitmapImageBuilder(inputBitmap).build())
            val face = result.faceLandmarks().firstOrNull()
            if (face == null) {
                inputBitmap.recycle()
                onUpdate(AvatarPose(), "Лицо не обнаружено")
                return
            }

            // GLR must read the camera bitmap before it is recycled.
            frameCounter++
            if (frameCounter % 3 == 0 && gnmRegressor != null) {
                gnmReady = runCatching {
                    val points = face.map { it.x() to it.y() }
                    gnmRegressor?.predict(inputBitmap, points)?.points?.size == 729
                }.getOrDefault(false)
            }
            inputBitmap.recycle()

            fun dist(a: Int, b: Int): Float {
                val dx = face[a].x() - face[b].x()
                val dy = face[a].y() - face[b].y()
                return sqrt(dx * dx + dy * dy)
            }
            val eyeWidth = dist(33, 263).coerceAtLeast(0.001f)
            val eyeMidY = (face[33].y() + face[263].y()) * 0.5f
            val mouthMidY = (face[13].y() + face[14].y()) * 0.5f
            val noseX = face[1].x()
            val eyeMidX = (face[33].x() + face[263].x()) * 0.5f
            val yaw = (((noseX - eyeMidX) / eyeWidth) * 2.1f).coerceIn(-0.75f, 0.75f)
            val pitchRatio = (face[1].y() - eyeMidY) /
                (mouthMidY - eyeMidY).coerceAtLeast(0.001f)
            val pitch = ((pitchRatio - 0.48f) * 1.2f).coerceIn(-0.55f, 0.55f)
            val roll = atan2(
                face[263].y() - face[33].y(),
                face[263].x() - face[33].x()
            ).coerceIn(-0.65f, 0.65f)
            val mouthRatio = dist(13, 14) / eyeWidth
            val mouthOpen = ((mouthRatio - 0.025f) / 0.20f).coerceIn(0f, 1f)
            val leftEye = dist(159, 145) / eyeWidth
            val rightEye = dist(386, 374) / eyeWidth
            val eyeOpen = (leftEye + rightEye) * 0.5f
            val blink = (1f - eyeOpen / 0.14f).coerceIn(0f, 1f)

            onUpdate(
                AvatarPose(yaw, pitch, roll, mouthOpen, blink),
                if (gnmReady) "GNM GLR • 729 ориентиров • лицо отслеживается" else "MediaPipe • 478 точек • GNM GLR загружается/проверяется"
            )
        } catch (e: Exception) {
            onUpdate(AvatarPose(), "Ошибка трекинга: ${e.message}")
        }
    }

    fun close() {
        landmarker.close()
        gnmRegressor?.close()
    }
}
