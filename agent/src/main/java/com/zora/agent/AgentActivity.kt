package com.zora.agent

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executor

class AgentActivity : AppCompatActivity() {
    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var cameraProvider: ProcessCameraProvider? = null
    private var streamingPreview = false
    private var cameraRequestInProgress = false
    private val cameraMainExecutor: Executor by lazy { ContextCompat.getMainExecutor(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(7, 19, 33)
        window.navigationBarColor = android.graphics.Color.rgb(7, 19, 33)
        buildScreen()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(android.graphics.Color.rgb(7, 19, 33))
        }
        val title = TextView(this).apply {
            text = "ZORA AGENT"
            textSize = 23f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "KAMERA NONAKTIF"
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.rgb(66, 221, 245))
            setPadding(0, 12, 0, 16)
        }
        previewView = PreviewView(this).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
        val previewContainer = FrameLayout(this).apply {
            setBackgroundColor(android.graphics.Color.BLACK)
            addView(previewView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }
        val start = makeButton("MULAI KAMERA")
        val switch = makeButton("GANTI DEPAN / BELAKANG")
        val stop = makeButton("HENTIKAN KAMERA")
        root.addView(title)
        root.addView(status)
        root.addView(previewContainer, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        root.addView(start)
        root.addView(switch)
        root.addView(stop)
        setContentView(root)

        start.setOnClickListener { requestCameraPermissionAndStart() }
        switch.setOnClickListener {
            if (streamingPreview) {
                lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                    CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                startCamera()
            }
        }
        stop.setOnClickListener { stopCamera() }
    }

    private fun makeButton(label: String) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(android.graphics.Color.WHITE)
        setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.rgb(24, 51, 74)))
        val p = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 54)
        p.topMargin = 10
        layoutParams = p
    }

    private fun requestCameraPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED) {
            startCamera()
        } else {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CAMERA), REQUEST_CAMERA)
        }
    }

    private fun startCamera() {
        if (isFinishing || isDestroyed || cameraRequestInProgress) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            != PackageManager.PERMISSION_GRANTED) {
            status.text = "IZIN KAMERA DIPERLUKAN"
            return
        }

        cameraRequestInProgress = true
        status.text = "MENYIAPKAN KAMERA…"
        try {
            val future = ProcessCameraProvider.getInstance(applicationContext)
            future.addListener({
                cameraRequestInProgress = false
                if (isFinishing || isDestroyed) return@addListener
                try {
                    val provider = future.get()
                    cameraProvider = provider
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val selector = CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build()
                    provider.unbindAll()
                    provider.bindToLifecycle(this, selector, preview)
                    streamingPreview = true
                    status.text = if (lensFacing == CameraSelector.LENS_FACING_FRONT)
                        "KAMERA DEPAN AKTIF • PREVIEW LOKAL"
                    else "KAMERA BELAKANG AKTIF • PREVIEW LOKAL"
                } catch (error: Exception) {
                    streamingPreview = false
                    status.text = "KAMERA GAGAL DIBUKA"
                    android.util.Log.e(TAG, "Camera start failed", error)
                }
            }, cameraMainExecutor)
        } catch (error: Exception) {
            cameraRequestInProgress = false
            streamingPreview = false
            status.text = "KAMERA TIDAK TERSEDIA"
            android.util.Log.e(TAG, "Camera provider unavailable", error)
        }
    }

    private fun stopCamera() {
        cameraRequestInProgress = false
        try {
            cameraProvider?.unbindAll()
        } catch (error: Exception) {
            android.util.Log.w(TAG, "Camera stop warning", error)
        }
        streamingPreview = false
        if (::status.isInitialized) status.text = "KAMERA NONAKTIF"
        if (::previewView.isInitialized) previewView.visibility = View.VISIBLE
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CAMERA) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startCamera()
            } else {
                status.text = "IZIN KAMERA DITOLAK"
            }
        }
    }

    override fun onStop() {
        stopCamera()
        super.onStop()
    }

    override fun onDestroy() {
        stopCamera()
        cameraProvider = null
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_CAMERA = 41
        private const val TAG = "ZoraAgent"
    }
}
