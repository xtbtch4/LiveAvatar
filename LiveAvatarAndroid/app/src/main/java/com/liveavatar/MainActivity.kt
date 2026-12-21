package com.liveavatar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var overlay: FaceOverlay
    private lateinit var status: TextView
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var tracker: FaceTracker? = null

    private val permission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startCamera() else status.text = "Нужен доступ к камере"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 16, 24)
        window.navigationBarColor = android.graphics.Color.rgb(16, 16, 24)

        val root = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(16, 16, 24))
        }
        previewView = PreviewView(this).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        overlay = FaceOverlay(this)
        status = TextView(this).apply {
            text = "Подготовка отслеживания лица…"
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(24, 18, 24, 18)
            setBackgroundColor(0x99000000.toInt())
        }
        root.addView(previewView, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(root)

        try {
            tracker = FaceTracker(this) { points, message ->
                runOnUiThread {
                    overlay.setLandmarks(points)
                    status.text = message
                }
            }
        } catch (e: Exception) {
            status.text = "Не удалось загрузить модель: ${e.message}"
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) startCamera()
        else permission.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
            }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(cameraExecutor) { image ->
                tracker?.process(image)
                image.close()
            }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis
                )
                if (tracker != null) status.text = "Камера запущена. Ищу лицо…"
            } catch (e: Exception) {
                status.text = "Ошибка запуска камеры: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        tracker?.close()
        cameraExecutor.shutdown()
        super.onDestroy()
    }
}
