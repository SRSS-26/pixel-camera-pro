package com.ronnie.camerapro

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.provider.MediaStore
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.*
import androidx.camera.extensions.ExtensionMode
import androidx.camera.extensions.ExtensionsManager
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.*
import androidx.camera.video.VideoCapture
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.ronnie.camerapro.databinding.ActivityMainBinding
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private var cameraProvider: ProcessCameraProvider? = null
    private var extensionsManager: ExtensionsManager? = null
    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var extensionMode = ExtensionMode.NONE
    private var flashMode = ImageCapture.FLASH_MODE_OFF
    private var isVideoMode = false
    private var timerSeconds = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        setupUi()
        if (hasPermissions()) startCamera() else requestPermissions()
    }

    // ---------------- Permissions ----------------
    private val perms = arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    private fun hasPermissions() = perms.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }
    private fun requestPermissions() = ActivityCompat.requestPermissions(this, perms, 10)
    override fun onRequestPermissionsResult(rc: Int, p: Array<String>, r: IntArray) {
        super.onRequestPermissionsResult(rc, p, r)
        if (hasPermissions()) startCamera()
        else { toast("Camera permission is required"); finish() }
    }

    // ---------------- Camera setup ----------------
    private fun startCamera() {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            cameraProvider = providerFuture.get()
            val extFuture = ExtensionsManager.getInstanceAsync(this, cameraProvider!!)
            extFuture.addListener({
                extensionsManager = extFuture.get()
                updateExtensionButtons()
                bindUseCases()
            }, ContextCompat.getMainExecutor(this))
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindUseCases() {
        val provider = cameraProvider ?: return
        provider.unbindAll()

        var selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        val extMgr = extensionsManager
        if (extensionMode != ExtensionMode.NONE && extMgr != null &&
            extMgr.isExtensionAvailable(selector, extensionMode)
        ) {
            selector = extMgr.getExtensionEnabledCameraSelector(selector, extensionMode)
        }

        val preview = Preview.Builder().build()
            .also { it.surfaceProvider = b.previewView.surfaceProvider }

        try {
            camera = if (isVideoMode) {
                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.fromOrderedList(
                            listOf(Quality.UHD, Quality.FHD, Quality.HD),
                            FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)
                        )
                    ).build()
                videoCapture = VideoCapture.withOutput(recorder)
                imageCapture = null
                provider.bindToLifecycle(this, selector, preview, videoCapture)
            } else {
                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .setFlashMode(flashMode)
                    .build()
                videoCapture = null
                provider.bindToLifecycle(this, selector, preview, imageCapture)
            }
            setupCameraControls()
        } catch (e: Exception) {
            toast("Camera bind failed: ${e.message}")
        }
    }

    // ---------------- Controls: zoom, focus, exposure ----------------
    private fun setupCameraControls() {
        val cam = camera ?: return

        // Pinch to zoom
        val scaleDetector = ScaleGestureDetector(this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(d: ScaleGestureDetector): Boolean {
                    val zoom = cam.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                    cam.cameraControl.setZoomRatio(zoom * d.scaleFactor)
                    return true
                }
            })

        // Tap to focus
        b.previewView.setOnTouchListener { v, e ->
            scaleDetector.onTouchEvent(e)
            if (e.action == MotionEvent.ACTION_UP && !scaleDetector.isInProgress) {
                val point = b.previewView.meteringPointFactory.createPoint(e.x, e.y)
                cam.cameraControl.startFocusAndMetering(
                    FocusMeteringAction.Builder(point).build()
                )
                v.performClick()
            }
            true
        }

        // Zoom slider
        cam.cameraInfo.zoomState.observe(this) { z ->
            b.zoomSlider.max = 100
            val range = z.maxZoomRatio - z.minZoomRatio
            if (range > 0) b.zoomSlider.progress =
                (((z.zoomRatio - z.minZoomRatio) / range) * 100).toInt()
            b.zoomLabel.text = String.format(Locale.US, "%.1fx", z.zoomRatio)
        }
        b.zoomSlider.setOnSeekBarChangeListener(seek { p ->
            val z = cam.cameraInfo.zoomState.value ?: return@seek
            val ratio = z.minZoomRatio + (z.maxZoomRatio - z.minZoomRatio) * p / 100f
            cam.cameraControl.setZoomRatio(ratio)
        })

        // Exposure compensation slider
        val evRange = cam.cameraInfo.exposureState.exposureCompensationRange
        b.evSlider.max = evRange.upper - evRange.lower
        b.evSlider.progress = cam.cameraInfo.exposureState.exposureCompensationIndex - evRange.lower
        b.evSlider.setOnSeekBarChangeListener(seek { p ->
            cam.cameraControl.setExposureCompensationIndex(evRange.lower + p)
            b.evLabel.text = "EV ${evRange.lower + p}"
        })
    }

    private fun seek(onChange: (Int) -> Unit) = object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
            if (fromUser) onChange(p)
        }
        override fun onStartTrackingTouch(s: SeekBar?) {}
        override fun onStopTrackingTouch(s: SeekBar?) {}
    }

    // ---------------- Extensions (Night / HDR / Bokeh) ----------------
    private fun updateExtensionButtons() {
        val extMgr = extensionsManager ?: return
        val sel = CameraSelector.Builder().requireLensFacing(lensFacing).build()
        b.btnNight.isEnabled = extMgr.isExtensionAvailable(sel, ExtensionMode.NIGHT)
        b.btnHdr.isEnabled = extMgr.isExtensionAvailable(sel, ExtensionMode.HDR)
        b.btnBokeh.isEnabled = extMgr.isExtensionAvailable(sel, ExtensionMode.BOKEH)
        b.btnNight.alpha = if (b.btnNight.isEnabled) 1f else 0.35f
        b.btnHdr.alpha = if (b.btnHdr.isEnabled) 1f else 0.35f
        b.btnBokeh.alpha = if (b.btnBokeh.isEnabled) 1f else 0.35f
    }

    private fun setExtension(mode: Int) {
        extensionMode = if (extensionMode == mode) ExtensionMode.NONE else mode
        highlightExtension()
        bindUseCases()
    }

    private fun highlightExtension() {
        b.btnAutoMode.setTextColor(color(extensionMode == ExtensionMode.NONE))
        b.btnNight.setTextColor(color(extensionMode == ExtensionMode.NIGHT))
        b.btnHdr.setTextColor(color(extensionMode == ExtensionMode.HDR))
        b.btnBokeh.setTextColor(color(extensionMode == ExtensionMode.BOKEH))
    }

    private fun color(active: Boolean) =
        ContextCompat.getColor(this, if (active) R.color.accent else R.color.white)

    // ---------------- UI wiring ----------------
    private fun setupUi() {
        b.btnShutter.setOnClickListener {
            if (timerSeconds > 0) startTimer() else capture()
        }
        b.btnSwitch.setOnClickListener {
            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK)
                CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
            updateExtensionButtons(); bindUseCases()
        }
        b.btnMode.setOnClickListener {
            isVideoMode = !isVideoMode
            b.btnMode.text = if (isVideoMode) "PHOTO" else "VIDEO"
            b.btnShutter.setBackgroundResource(
                if (isVideoMode) R.drawable.shutter_video else R.drawable.shutter_photo
            )
            bindUseCases()
        }
        b.btnFlash.setOnClickListener {
            flashMode = when (flashMode) {
                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_AUTO
                ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                else -> ImageCapture.FLASH_MODE_OFF
            }
            b.btnFlash.text = when (flashMode) {
                ImageCapture.FLASH_MODE_AUTO -> "⚡A"
                ImageCapture.FLASH_MODE_ON -> "⚡ON"
                else -> "⚡OFF"
            }
            imageCapture?.flashMode = flashMode
            if (isVideoMode) camera?.cameraControl?.enableTorch(flashMode == ImageCapture.FLASH_MODE_ON)
        }
        b.btnGrid.setOnClickListener {
            b.gridOverlay.visibility =
                if (b.gridOverlay.visibility == android.view.View.VISIBLE)
                    android.view.View.GONE else android.view.View.VISIBLE
        }
        b.btnTimer.setOnClickListener {
            timerSeconds = when (timerSeconds) { 0 -> 3; 3 -> 10; else -> 0 }
            b.btnTimer.text = if (timerSeconds == 0) "⏱ OFF" else "⏱ ${timerSeconds}s"
        }
        b.btnAutoMode.setOnClickListener { extensionMode = ExtensionMode.NONE; highlightExtension(); bindUseCases() }
        b.btnNight.setOnClickListener { setExtension(ExtensionMode.NIGHT) }
        b.btnHdr.setOnClickListener { setExtension(ExtensionMode.HDR) }
        b.btnBokeh.setOnClickListener { setExtension(ExtensionMode.BOKEH) }
        highlightExtension()
    }

    private fun startTimer() {
        b.timerText.visibility = android.view.View.VISIBLE
        object : CountDownTimer(timerSeconds * 1000L, 1000) {
            override fun onTick(ms: Long) { b.timerText.text = "${ms / 1000 + 1}" }
            override fun onFinish() {
                b.timerText.visibility = android.view.View.GONE
                capture()
            }
        }.start()
    }

    private fun capture() = if (isVideoMode) toggleVideo() else takePhoto()

    // ---------------- Photo ----------------
    private fun takePhoto() {
        val ic = imageCapture ?: return
        val name = "CameraPro_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            .format(System.currentTimeMillis())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= 29)
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/CameraPro")
        }
        val output = ImageCapture.OutputFileOptions.Builder(
            contentResolver, MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ).build()
        ic.takePicture(output, ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(r: ImageCapture.OutputFileResults) =
                    toast("Photo saved ✓")
                override fun onError(e: ImageCaptureException) =
                    toast("Capture failed: ${e.message}")
            })
    }

    // ---------------- Video ----------------
    private fun toggleVideo() {
        val vc = videoCapture ?: return
        val current = activeRecording
        if (current != null) {
            current.stop(); activeRecording = null; return
        }
        val name = "CameraPro_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            .format(System.currentTimeMillis())
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            if (Build.VERSION.SDK_INT >= 29)
                put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/CameraPro")
        }
        val options = MediaStoreOutputOptions
            .Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI)
            .setContentValues(values).build()

        var pending = vc.output.prepareRecording(this, options)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) pending = pending.withAudioEnabled()

        activeRecording = pending.start(ContextCompat.getMainExecutor(this)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    b.recIndicator.visibility = android.view.View.VISIBLE
                    toast("Recording…")
                }
                is VideoRecordEvent.Finalize -> {
                    b.recIndicator.visibility = android.view.View.GONE
                    toast(if (event.hasError()) "Video error: ${event.error}" else "Video saved ✓")
                }
                else -> {}
            }
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
