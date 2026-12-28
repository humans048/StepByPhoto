package edu.school.stepbyphoto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import java.util.concurrent.Executors
import kotlin.math.hypot

internal enum class HandSignal(val message: String) {
    Starting("相機準備中"),
    Visible("已看到手部"),
    Missing("暫時看不到手部"),
    Apart("雙手的距離較遠"),
    OneHand("請把雙手一起放進畫面"),
    WaitingForMotion("請試著來回搓動雙手"),
    Rubbing("看到雙手來回搓動了"),
    Unavailable("相機或手部辨識無法啟用"),
}

@Composable
internal fun LiveHandPreview(
    front: Boolean,
    checkHandsTogether: Boolean,
    modifier: Modifier,
    onSignal: (HandSignal, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val report = rememberUpdatedState(onSignal)
    val previewView = remember { PreviewView(context).apply {
        scaleType = PreviewView.ScaleType.FIT_CENTER
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    } }
    AndroidView(factory = { previewView }, modifier = modifier)

    DisposableEffect(owner, front, checkHandsTogether) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val frames = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        val analyzer = HandAnalyzer(context.applicationContext, checkHandsTogether) { signal, remind ->
            main.execute { if (!disposed) report.value(signal, remind) }
        }
        frames.setAnalyzer(worker, analyzer)
        future.addListener({
            if (!disposed) {
                try {
                    val cameras = future.get()
                    provider = cameras
                    val preferred = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    val backup = if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                    val selector = if (cameras.hasCamera(preferred)) preferred else backup
                    cameras.bindToLifecycle(owner, selector, preview, frames)
                } catch (error: Exception) {
                    android.util.Log.e("StepByPhoto", "Unable to bind camera", error)
                    report.value(HandSignal.Unavailable, false)
                }
            }
        }, main)
        onDispose {
            disposed = true
            frames.clearAnalyzer()
            provider?.unbind(preview, frames)
            worker.execute { analyzer.close() }
            worker.shutdown()
        }
    }
}

private class HandAnalyzer(
    private val context: Context,
    private val checkHandsTogether: Boolean,
    private val report: (HandSignal, Boolean) -> Unit,
) : ImageAnalysis.Analyzer {
    private var detector: HandLandmarker? = null
    private var lastFrame = -350L
    private val motion = RubMotion()
    private var sawMotion = false
    private var lastSignal = HandSignal.Starting
    private var badSince = 0L
    private var reminded = false
    private var failed = false

    override fun analyze(frame: androidx.camera.core.ImageProxy) {
        val now = SystemClock.uptimeMillis()
        try {
            val interval = if (checkHandsTogether) 150L else 350L
            if (failed || now - lastFrame < interval) return
            lastFrame = now
            val model = detector ?: createDetector().also { detector = it }
            val source = frame.toBitmap()
            val rotation = frame.imageInfo.rotationDegrees
            val upright = if (rotation == 0) source else Bitmap.createBitmap(
                source, 0, 0, source.width, source.height, Matrix().apply { postRotate(rotation.toFloat()) }, true,
            )
            try {
                val input = BitmapImageBuilder(upright).build()
                val result = try { model.detectForVideo(input, now) } finally { input.close() }
                evaluate(signal(result, now, upright.width.toFloat() / upright.height), now)
            } finally {
                if (upright !== source) upright.recycle()
                source.recycle()
            }
        } catch (error: Exception) {
            fail(error)
        } catch (error: LinkageError) {
            fail(error)
        } finally {
            frame.close()
        }
    }

    private fun fail(error: Throwable) {
        failed = true
        android.util.Log.e("StepByPhoto", "Hand landmark analysis failed", error)
        report(HandSignal.Unavailable, false)
    }

    private fun createDetector(): HandLandmarker {
        val base = BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build()
        val options = HandLandmarker.HandLandmarkerOptions.builder().setBaseOptions(base)
            .setRunningMode(RunningMode.VIDEO).setNumHands(2)
            .setMinHandDetectionConfidence(.55f).setMinHandPresenceConfidence(.55f).build()
        return HandLandmarker.createFromOptions(context, options)
    }

    private fun signal(result: HandLandmarkerResult, now: Long, aspect: Float): HandSignal {
        val hands = result.landmarks()
        if (sawMotion) return HandSignal.Rubbing
        if (hands.isEmpty()) return HandSignal.Missing
        if (!checkHandsTogether) return HandSignal.Visible
        if (hands.size < 2) return HandSignal.OneHand
        val palms = hands.map { hand ->
            val center = hand[9]
            val wrist = hand[0]
            Palm(center.x() * aspect, center.y(), wrist.x() * aspect, wrist.y())
        }
        val first = palms[0]
        val second = palms[1]
        val scale = (first.size + second.size) / 2
        if (scale < .02f || hypot(first.x - second.x, first.y - second.y) > 2.3f * scale) {
            motion.reset()
            return HandSignal.Apart
        }
        sawMotion = motion.observe(first, second, scale, now)
        return if (sawMotion) HandSignal.Rubbing else HandSignal.WaitingForMotion
    }

    private fun evaluate(signal: HandSignal, now: Long) {
        if (signal != lastSignal) {
            lastSignal = signal
            badSince = now
            report(signal, false)
        }
        val delay = if (signal == HandSignal.WaitingForMotion) 5500L else 3500L
        if (signal != HandSignal.Visible && signal != HandSignal.Rubbing && !reminded && now - badSince >= delay) {
            reminded = true
            report(signal, true)
        }
    }

    fun close() {
        detector?.close()
    }
}
