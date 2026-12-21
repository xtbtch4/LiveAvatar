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
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private lateinit var avatarView: AvatarGLView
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
        window.statusBarColor = android.graphics.Color.rgb(9, 10, 17)
        window.navigationBarColor = android.graphics.Color.rgb(9, 10, 17)

        val root = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(9, 10, 17))
        }
        avatarView = AvatarGLView(this)
        status = TextView(this).apply {
            text = "Подготовка 3D-аватара…"
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(24, 18, 24, 18)
            setBackgroundColor(0x99000000.toInt())
        }
        root.addView(avatarView, FrameLayout.LayoutParams(-1, -1))
        root.addView(status, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        setContentView(root)

        try {
            tracker = FaceTracker(this) { pose, message ->
                avatarView.updatePose(pose)
                runOnUiThread { status.text = message }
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
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                .build()
            analysis.setAnalyzer(cameraExecutor) { image ->
                try {
                    tracker?.process(image)
                } finally {
                    image.close()
                }
            }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(
                    this, CameraSelector.DEFAULT_FRONT_CAMERA, analysis
                )
                if (tracker != null) status.text = "Камера запущена. Управляйте 3D-аватаром лицом."
            } catch (e: Exception) {
                status.text = "Ошибка запуска камеры: ${e.message}"
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onResume() {
        super.onResume()
        if (::avatarView.isInitialized) avatarView.onResume()
    }

    override fun onPause() {
        if (::avatarView.isInitialized) avatarView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        tracker?.close()
        cameraExecutor.shutdown()
        super.onDestroy()
    }
}
