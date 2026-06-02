package com.fyp.teacher.camera

import androidx.camera.view.transform.OutputTransform
import java.util.concurrent.atomic.AtomicReference

/** Latest [PreviewView.outputTransform] for mapping analysis boxes onto the preview. */
class PreviewOutputTransformHolder {
    private val ref = AtomicReference<OutputTransform?>(null)

    fun set(transform: OutputTransform?) {
        ref.set(transform)
    }

    fun get(): OutputTransform? = ref.get()
}
