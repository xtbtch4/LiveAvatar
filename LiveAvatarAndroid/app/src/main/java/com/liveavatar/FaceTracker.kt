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

class FaceTracker(
    context: Context,
    private val onUpdate: (List<Pair<Float, Float>>, String) -> Unit
) {
    private val landmarker: FaceLandmarker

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
            val plane = proxy.planes[0]
            val buffer: ByteBuffer = plane.buffer
            buffer.rewind()
            val bitmap = Bitmap.createBitmap(proxy.width, proxy.height, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(proxy.width * proxy.height)
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride
            for (y in 0 until proxy.height) {
                val rowStart = y * rowStride
                for (x in 0 until proxy.width) {
                    val i = rowStart + x * pixelStride
                    val r = buffer.get(i).toInt() and 0xff
                    val g = buffer.get(i + 1).toInt() and 0xff
                    val b = buffer.get(i + 2).toInt() and 0xff
                    val a = buffer.get(i + 3).toInt() and 0xff
                    pixels[y * proxy.width + x] =
                        (a shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            bitmap.setPixels(pixels, 0, proxy.width, 0, 0, proxy.width, proxy.height)
            val rotation = proxy.imageInfo.rotationDegrees
            val inputBitmap = if (rotation != 0) {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                    .also { bitmap.recycle() }
            } else {
                bitmap
            }
            val result = try {
                landmarker.detect(BitmapImageBuilder(inputBitmap).build())
            } finally {
                inputBitmap.recycle()
            }
            val face = result.faceLandmarks().firstOrNull()
            if (face == null) {
                onUpdate(emptyList(), "Лицо не обнаружено")
            } else {
                val points = face.map { Pair(it.x(), it.y()) }
                onUpdate(points, "Лицо отслеживается • ${points.size} точек")
            }
        } catch (e: Exception) {
            onUpdate(emptyList(), "Ошибка трекинга: ${e.message}")
        }
    }

    fun close() = landmarker.close()
}
