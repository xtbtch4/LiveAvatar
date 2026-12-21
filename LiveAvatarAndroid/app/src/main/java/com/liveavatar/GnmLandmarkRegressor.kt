package com.liveavatar

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

/**
 * On-device Google GNM v4 GLR-Small landmark regressor.
 *
 * Input: 448x448 RGB uint8 face ROI.
 * Outputs: 729 (x,y) points and per-point variances in ROI pixel coordinates.
 */
class GnmLandmarkRegressor(context: Context) : AutoCloseable {
    data class Result(
        val points: Array<FloatArray>,
        val variances: FloatArray,
        val roiLeft: Int,
        val roiTop: Int,
        val roiSize: Int
    )

    private val interpreter: Interpreter

    init {
        val afd = context.assets.openFd("gnm_glr_small_v4.tflite")
        val model = FileInputStream(afd.fileDescriptor).channel.map(
            FileChannel.MapMode.READ_ONLY,
            afd.startOffset,
            afd.declaredLength
        )
        afd.close()
        interpreter = Interpreter(model, Interpreter.Options().setNumThreads(4))
    }

    fun predict(frame: Bitmap, normalizedFacePoints: List<Pair<Float, Float>>): Result? {
        if (normalizedFacePoints.isEmpty()) return null
        var minX = 1f
        var minY = 1f
        var maxX = 0f
        var maxY = 0f
        for ((x, y) in normalizedFacePoints) {
            minX = min(minX, x)
            minY = min(minY, y)
            maxX = max(maxX, x)
            maxY = max(maxY, y)
        }

        val width = (maxX - minX) * frame.width
        val height = (maxY - minY) * frame.height
        val side = (max(width, height) * 1.2f).toInt().coerceAtLeast(32)
            .coerceAtMost(min(frame.width, frame.height))
        val centerX = ((minX + maxX) * 0.5f * frame.width).toInt()
        val centerY = ((minY + maxY) * 0.5f * frame.height).toInt()
        val left = (centerX - side / 2).coerceIn(0, frame.width - side)
        val top = (centerY - side / 2).coerceIn(0, frame.height - side)

        val roi = Bitmap.createBitmap(frame, left, top, side, side)
        val inputBitmap = Bitmap.createScaledBitmap(roi, 448, 448, true)
        if (roi !== inputBitmap) roi.recycle()

        val input = ByteBuffer.allocateDirect(448 * 448 * 3).order(ByteOrder.nativeOrder())
        val pixels = IntArray(448 * 448)
        inputBitmap.getPixels(pixels, 0, 448, 0, 0, 448, 448)
        inputBitmap.recycle()
        for (pixel in pixels) {
            input.put(((pixel shr 16) and 0xff).toByte())
            input.put(((pixel shr 8) and 0xff).toByte())
            input.put((pixel and 0xff).toByte())
        }
        input.rewind()

        val coordinates = Array(1) { Array(729) { FloatArray(2) } }
        val variances = Array(1) { Array(729) { FloatArray(1) } }
        val coordinateOutputIndex = (0 until interpreter.outputTensorCount).firstOrNull {
            val shape = interpreter.getOutputTensor(it).shape()
            shape.size == 3 && shape[1] == 729 && shape[2] == 2
        } ?: error("GNM GLR coordinates output [1,729,2] not found")
        val varianceOutputIndex = (0 until interpreter.outputTensorCount).firstOrNull {
            val shape = interpreter.getOutputTensor(it).shape()
            shape.size == 3 && shape[1] == 729 && shape[2] == 1
        } ?: error("GNM GLR variance output [1,729,1] not found")

        interpreter.runForMultipleInputsOutputs(
            arrayOf(input),
            mapOf(coordinateOutputIndex to coordinates, varianceOutputIndex to variances)
        )
        return Result(
            points = coordinates[0],
            variances = FloatArray(729) { variances[0][it][0] },
            roiLeft = left,
            roiTop = top,
            roiSize = side
        )
    }

    override fun close() {
        interpreter.close()
    }
}
