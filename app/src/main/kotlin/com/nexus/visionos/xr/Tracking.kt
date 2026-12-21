package com.nexus.visionos.xr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.activity.ComponentActivity
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.nexus.xr.*
import java.util.concurrent.Executors
import kotlin.math.atan

/** Orientation-only (3DoF) head tracking from the rotation-vector sensors. */
class HeadTracker(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val available get() = sensor != null
    @Volatile var displayDegrees = 90
    @Volatile private var device: Quat? = null
    @Volatile private var yawOffset: Float? = null

    fun start() { sensor?.let { manager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stop() { manager.unregisterListener(this) }
    fun recenter() { yawOffset = null }
    val hasReading get() = fixed || device != null
    /** For the emulator test only, whose virtual rotation sensor jumps while nothing moves. */
    @Volatile var fixed = false

    /** Latest camera orientation. Without a sensor the view stays fixed and says so in Settings. */
    fun orientation(): Quat {
        if (fixed) return Quat.IDENTITY
        val raw = device ?: return Quat.IDENTITY
        val camera = cameraOrientation(raw, displayDegrees)
        val offset = yawOffset ?: yawOf(camera).also { yawOffset = it }
        return recentered(camera, offset)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val q = FloatArray(4)
        SensorManager.getQuaternionFromVector(q, event.values)
        device = Quat(q[0], q[1], q[2], q[3])
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

class HandFrame(val hands: List<Hand>, val aspect: Float, val timeMs: Long, val latencyMs: Long)

/** MediaPipe Hand Landmarker in live-stream mode. At most one frame is in flight. */
class HandTracker(private val context: Context, wantGpu: Boolean) : ImageAnalysis.Analyzer {
    @Volatile var latest: HandFrame? = null
        private set
    @Volatile var error: String? = null
        private set
    @Volatile var minIntervalMs = 33L
    /** Extra counter-clockwise quarter turns, matching the passthrough correction. */
    @Volatile var extraTurns = 0
    /** For phones or lenses where left and right come out reversed. */
    @Volatile var swapSides = false
    /**
     * Average brightness of the camera picture, 0 to 255, or -1 before the first one. Near black
     * means a VR Box's front panel covers the camera; dim means the room is too dark for hands.
     */
    @Volatile var brightness = -1f
        private set
    private var measuredAt = 0L
    /** Two reused pictures for turning frames upright, so no new one is made for every frame. */
    private val turned = arrayOfNulls<Bitmap>(2)
    private var nextTurned = 0

    private val identity = HandIdentity()
    @Volatile private var busySince = 0L
    private val guard = context.getSharedPreferences("gpu_guard", Context.MODE_PRIVATE)
    /**
     * A broken GPU driver can crash the app without an exception. A flag is written before the GPU
     * is tried and cleared on its first result, so a crash makes the next launch use the CPU.
     */
    var gpu = wantGpu && !guard.getBoolean("unfinished", false)
        private set
    /** True when the GPU was asked for but crashed the app last time. */
    val gpuCrashed = wantGpu && !gpu
    @Volatile private var proven = false
    private var lastSubmit = 0L
    @Volatile private var aspect = 4f / 3f
    private var closed = false

    private val landmarker: HandLandmarker? = create()

    private fun create(): HandLandmarker? {
        if (gpu) {
            guard.edit().putBoolean("unfinished", true).commit()
            try {
                return build(Delegate.GPU)
            } catch (t: Throwable) {
                Log.w("NexusXR", "GPU hand tracking unavailable, using the CPU", t)
                guard.edit().remove("unfinished").apply()
                gpu = false
            }
        }
        return try {
            build(Delegate.CPU)
        } catch (t: Throwable) { // includes missing native libraries
            Log.e("NexusXR", "Hand landmarker failed", t)
            error = t.message ?: t.javaClass.simpleName
            null
        }
    }

    private fun build(delegate: Delegate): HandLandmarker {
        val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").setDelegate(delegate).build())
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumHands(2)
            .setMinHandDetectionConfidence(0.5f)
            .setMinHandPresenceConfidence(0.5f)
            .setMinTrackingConfidence(0.5f)
            .setResultListener { result, _ ->
                if (latest == null) Log.i("NexusXR", "First hand tracking result")
                if (!proven) {
                    proven = true
                    if (gpu) guard.edit().remove("unfinished").apply()
                }
                val now = SystemClock.uptimeMillis()
                val hands = result.landmarks().map { list -> list.map { Point(it.x(), it.y()) } }
                // MediaPipe names hands assuming a mirrored selfie image; the back camera is not mirrored.
                val sides = result.handednesses().map { names ->
                    when (names.firstOrNull()?.categoryName()) {
                        "Left" -> if (swapSides) Side.LEFT else Side.RIGHT
                        "Right" -> if (swapSides) Side.RIGHT else Side.LEFT
                        else -> Side.UNKNOWN
                    }
                }
                latest = HandFrame(identity.assign(hands, sides), aspect, now, now - result.timestampMs())
                busySince = 0
            }
            .setErrorListener { error = it.message; busySince = 0 }
            .build()
        return HandLandmarker.createFromOptions(context, options).also { Log.i("NexusXR", "Hand landmarker ready ($delegate)") }
    }

    /** True when another picture would be used now. */
    fun wantsFrame(now: Long) = now - lastSubmit >= minIntervalMs && (busySince == 0L || now - busySince >= STALL_MS)

    override fun analyze(image: ImageProxy) {
        image.use {
            if (!wantsFrame(SystemClock.uptimeMillis())) return
            try {
                submit(it.toBitmap(), it.imageInfo.rotationDegrees - extraTurns * 90)
            } catch (e: RuntimeException) {
                error = e.message
                busySince = 0
            }
        }
    }

    /** [degrees] turns [source] clockwise until it is upright. */
    fun submit(source: Bitmap, degrees: Int) {
        val now = SystemClock.uptimeMillis()
        if (!wantsFrame(now)) return
        try {
            val upright = upright(source, degrees)
            if (now - measuredAt >= MEASURE_MS) {
                measuredAt = now
                brightness = averageBrightness(upright)
            }
            synchronized(this) {
                val detector = landmarker ?: return
                if (closed) return
                aspect = upright.width.toFloat() / upright.height
                lastSubmit = now
                busySince = now
                detector.detectAsync(BitmapImageBuilder(upright).build(), now)
            }
        } catch (e: RuntimeException) {
            error = e.message
            busySince = 0
        }
    }

    /**
     * The picture turned clockwise by [degrees] (a multiple of 90), drawn into one of two pictures
     * that are kept, alternately. One is with the tracker at most while the other is filled.
     */
    private fun upright(source: Bitmap, degrees: Int): Bitmap {
        val d = ((degrees % 360) + 360) % 360
        if (d == 0) return source
        val sideways = d == 90 || d == 270
        val w = if (sideways) source.height else source.width
        val h = if (sideways) source.width else source.height
        nextTurned = (nextTurned + 1) % turned.size
        val target = turned[nextTurned]?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { turned[nextTurned] = it }
        val matrix = Matrix().apply {
            postRotate(d.toFloat())
            when (d) {
                90 -> postTranslate(source.height.toFloat(), 0f)
                180 -> postTranslate(source.width.toFloat(), source.height.toFloat())
                else -> postTranslate(0f, source.width.toFloat())
            }
        }
        Canvas(target).drawBitmap(source, matrix, null)
        return target
    }

    /** A quick look at 64 points spread over the picture. */
    private fun averageBrightness(picture: Bitmap): Float {
        var sum = 0f
        for (i in 0 until 8) for (j in 0 until 8) {
            val c = picture.getPixel((picture.width * (2 * i + 1)) / 16, (picture.height * (2 * j + 1)) / 16)
            sum += 0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)
        }
        return sum / 64
    }

    private companion object {
        const val STALL_MS = 3000L
        const val MEASURE_MS = 500L
    }

    @Synchronized fun close() {
        closed = true
        if (gpu && !proven) guard.edit().remove("unfinished").apply()
        landmarker?.close()
    }
}

/** One CameraX session feeds both passthrough and hand tracking, so cameras never compete. */
class CameraFeed(private val activity: ComponentActivity, private val tracker: HandTracker) {
    private val executor = Executors.newSingleThreadExecutor()
    private var provider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var bound: Camera? = null
    /** The phone's flashlight, for rooms too dark to see hands in. Kept across camera restarts. */
    var torch = false
        set(on) { field = on; bound?.cameraControl?.enableTorch(on) }
    val hasTorch get() = bound?.cameraInfo?.hasFlashUnit() == true
    /** A start that is still waiting for the camera service is dropped if [stop] comes first. */
    private var generation = 0

    private fun selector(size: Size) = ResolutionSelector.Builder()
        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
        .setResolutionStrategy(ResolutionStrategy(size, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
        .build()

    fun start(rotation: Int, surfaces: Preview.SurfaceProvider, onError: (String) -> Unit) {
        val future = ProcessCameraProvider.getInstance(activity)
        val mine = ++generation
        future.addListener({
            if (mine != generation) return@addListener
            try {
                val cameras = future.get()
                val preview = Preview.Builder().setResolutionSelector(selector(Size(1280, 960)))
                    .setTargetRotation(rotation).build()
                val images = ImageAnalysis.Builder().setResolutionSelector(selector(Size(640, 480)))
                    .setTargetRotation(rotation)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                images.setAnalyzer(executor, tracker)
                preview.setSurfaceProvider(surfaces)
                cameras.unbindAll()
                val lens = if (cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA
                else CameraSelector.DEFAULT_FRONT_CAMERA
                bound = cameras.bindToLifecycle(activity, lens, preview, images)
                if (torch) bound?.cameraControl?.enableTorch(true)
                provider = cameras
                analysis = images
            } catch (e: Exception) {
                Log.e("NexusXR", "Camera failed", e)
                onError(e.message ?: e.javaClass.simpleName)
            }
        }, ContextCompat.getMainExecutor(activity))
    }

    fun setRotation(rotation: Int) { analysis?.targetRotation = rotation }
    fun stop() { generation++; provider?.unbindAll(); provider = null; analysis = null; bound = null }
    fun shutdown() { stop(); executor.shutdown() }

    /** Vertical field of view of the full 4:3 image in landscape, from the lens data. */
    fun verticalFov(): Float = runCatching {
        val manager = activity.getSystemService(CameraManager::class.java)
        val id = manager.cameraIdList.first {
            manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
        }
        val info = manager.getCameraCharacteristics(id)
        val size = info.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
        val focal = info.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!![0]
        val height = minOf(size.height, size.width * 0.75f)
        Math.toDegrees(2.0 * atan(height / (2.0 * focal))).toFloat().coerceIn(35f, 80f)
    }.getOrDefault(50f)
}
