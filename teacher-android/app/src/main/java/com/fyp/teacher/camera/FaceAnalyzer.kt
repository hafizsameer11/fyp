package com.fyp.teacher.camera

import android.graphics.RectF
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.view.transform.CoordinateTransform
import androidx.camera.view.transform.ImageProxyTransformFactory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import java.util.concurrent.atomic.AtomicBoolean

data class ViewMappedFace(
    val trackId: Int,
    val boxInView: RectF,
)

data class TrackedFaceFrame(
    val faces: List<Face>,
    /** Boxes already mapped into preview/view space when non-empty. */
    val viewMappedFaces: List<ViewMappedFace>,
    val rotationDegrees: Int,
    val imageWidth: Int,
    val imageHeight: Int,
    /** Full frame; caller must [Bitmap.recycle] after use. */
    val bitmap: android.graphics.Bitmap,
)

class FaceAnalyzer(
    private val previewTransformHolder: PreviewOutputTransformHolder,
    private val onFaces: (TrackedFaceFrame) -> Unit,
) : ImageAnalysis.Analyzer {

    private val busy = AtomicBoolean(false)
    private val options = FaceDetectorOptions.Builder()
        .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
        .setContourMode(FaceDetectorOptions.CONTOUR_MODE_NONE)
        .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_NONE)
        .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_NONE)
        .enableTracking()
        .build()

    private val detector = FaceDetection.getClient(options)
    private var closed = false

    fun close() {
        if (closed) return
        closed = true
        detector.close()
    }

    override fun analyze(imageProxy: ImageProxy) {
        if (!busy.compareAndSet(false, true)) {
            imageProxy.close()
            return
        }
        val rotation = imageProxy.imageInfo.rotationDegrees
        val bmp = try {
            rgbaImageProxyToBitmap(imageProxy)
        } catch (_: Exception) {
            busy.set(false)
            imageProxy.close()
            return
        }
        val input = InputImage.fromBitmap(bmp, rotation)
        val task = detector.process(input)
        task.addOnCompleteListener {
            busy.set(false)
        }
        task.addOnSuccessListener { faces ->
            val viewMapped = mapFacesToPreview(faces, imageProxy)
            imageProxy.close()
            onFaces(
                TrackedFaceFrame(
                    faces = faces,
                    viewMappedFaces = viewMapped,
                    rotationDegrees = rotation,
                    imageWidth = bmp.width,
                    imageHeight = bmp.height,
                    bitmap = bmp,
                ),
            )
        }
        task.addOnFailureListener {
            bmp.recycle()
            imageProxy.close()
        }
    }

    private fun mapFacesToPreview(faces: List<Face>, imageProxy: ImageProxy): List<ViewMappedFace> {
        val previewTransform = previewTransformHolder.get() ?: return emptyList()
        if (imageProxy.image == null) return emptyList()
        val imageTransform = ImageProxyTransformFactory().getOutputTransform(imageProxy)
        val coordinateTransform = CoordinateTransform(imageTransform, previewTransform)
        val out = mutableListOf<ViewMappedFace>()
        for (face in faces) {
            val tid = face.trackingId ?: continue
            if (tid < 0) continue
            val rect = RectF(face.boundingBox)
            coordinateTransform.mapRect(rect)
            if (rect.width() <= 1f || rect.height() <= 1f) continue
            out.add(ViewMappedFace(tid, rect))
        }
        return out
    }
}
