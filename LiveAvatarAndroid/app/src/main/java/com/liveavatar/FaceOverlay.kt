package com.liveavatar

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

class FaceOverlay(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(137, 124, 255)
        style = Paint.Style.FILL
    }
    @Volatile private var landmarks: List<Pair<Float, Float>> = emptyList()

    fun setLandmarks(value: List<Pair<Float, Float>>) {
        landmarks = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pts = landmarks
        if (pts.isEmpty()) return
        // PreviewView uses FILL_CENTER. Coordinate mirroring/cropping calibration is a follow-up.
        pts.forEach { (x, y) ->
            canvas.drawCircle(x * width, y * height, 2.1f * resources.displayMetrics.density, paint)
        }
    }
}
