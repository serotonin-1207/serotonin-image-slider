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
                // 벽에 둔 태블릿은 얼굴이 화면에서 작게 잡힌다. 너무 큰 얼굴만
                // 허용하면 가까이 와도 화면 보호가 풀리지 않는 것처럼 보인다.
                .setMinFaceSize(.05f)
                .build(),
        )
        val motionDetector = LumaMotionDetector()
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
                            if (now - lastAnalyzedAt < 600 || !processing.compareAndSet(false, true)) {
                                proxy.close(); return@setAnalyzer
                            }
                            lastAnalyzedAt = now
                            analyze(proxy, detector, motionDetector, mainExecutor, onPersonDetected) { processing.set(false) }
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
        motionDetector: LumaMotionDetector,
        mainExecutor: java.util.concurrent.Executor,
        onDetected: () -> Unit,
        onComplete: () -> Unit,
    ) {
        val mediaImage = proxy.image
        if (mediaImage == null) { proxy.close(); onComplete(); return }
        // 얼굴이 작거나 옆을 보고 있어 ML Kit가 놓치더라도, 카메라 가까이에서
        // 생긴 큰 움직임은 사람이 돌아온 보조 신호로 사용한다. 프레임은 저장하지 않는다.
        val plane = proxy.planes.firstOrNull()
        if (plane != null && motionDetector.observe(
                buffer = plane.buffer,
                width = proxy.width,
                height = proxy.height,
                rowStride = plane.rowStride,
                pixelStride = plane.pixelStride,
            )
        ) {
            mainExecutor.execute(onDetected)
        }
        val image = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
        detector.process(image)
            .addOnSuccessListener(mainExecutor) { faces -> if (faces.isNotEmpty()) onDetected() }
            .addOnCompleteListener { proxy.close(); onComplete() }
    }
}
