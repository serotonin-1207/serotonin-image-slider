package com.serotonin.imageslider.core.util

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.io.Closeable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

object HumanPresenceDetector {
    fun start(
        context: Context,
        lifecycleOwner: LifecycleOwner,
        onPersonDetected: () -> Unit,
        onStatus: (String) -> Unit,
    ): Closeable {
        val closed = AtomicBoolean(false)
        val processing = AtomicBoolean(false)
        val executor = Executors.newSingleThreadExecutor()
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                .setMinFaceSize(.12f)
                .build(),
        )
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var analysis: ImageAnalysis? = null
        var lastAnalyzedAt = 0L

        providerFuture.addListener({
            if (closed.get()) return@addListener
            runCatching {
                provider = providerFuture.get()
                analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(android.util.Size(640, 480))
                    .build().also { useCase ->
                        useCase.setAnalyzer(executor) { proxy ->
                            val now = System.currentTimeMillis()
                            if (now - lastAnalyzedAt < 900 || !processing.compareAndSet(false, true)) {
                                proxy.close(); return@setAnalyzer
                            }
                            lastAnalyzedAt = now
                            analyze(proxy, detector, mainExecutor, onPersonDetected) { processing.set(false) }
                        }
                    }
                provider?.unbindAll()
                provider?.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_FRONT_CAMERA, analysis)
                onStatus("사람 감지 중")
            }.onFailure { onStatus("전면 카메라를 시작하지 못했습니다") }
        }, mainExecutor)

        return Closeable {
            if (closed.compareAndSet(false, true)) {
                mainExecutor.execute { analysis?.clearAnalyzer(); provider?.unbind(analysis) }
                detector.close()
                executor.shutdownNow()
            }
        }
    }

    @androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
    private fun analyze(
        proxy: ImageProxy,
        detector: com.google.mlkit.vision.face.FaceDetector,
        mainExecutor: java.util.concurrent.Executor,
        onDetected: () -> Unit,
        onComplete: () -> Unit,
    ) {
        val mediaImage = proxy.image
        if (mediaImage == null) { proxy.close(); onComplete(); return }
        val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
        detector.process(image)
            .addOnSuccessListener(mainExecutor) { faces -> if (faces.isNotEmpty()) onDetected() }
            .addOnCompleteListener { proxy.close(); onComplete() }
    }
}
