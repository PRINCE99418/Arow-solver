package com.example.vision

import android.graphics.Bitmap
import com.example.data.CalibrationProfile

/**
 * Android Bitmap wrapper around the pure-Kotlin [PixelBufferAnalyzer].
 */
class BoardVisionDetector(
    private val analyzer: PixelBufferAnalyzer = PixelBufferAnalyzer()
) {
    fun detect(
        bitmap: Bitmap,
        calibration: CalibrationProfile?,
        excludeRectBitmap: Rect2D? = null,
        ignoreOverlayColorArgb: Int? = null
    ): DetectionOutcome {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 100 || h < 100) {
            return DetectionOutcome.BoardNotFound("Frame too small.")
        }
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return analyzer.analyze(
            fullPixels = pixels,
            bmpW = w,
            bmpH = h,
            calibration = calibration,
            excludeRectBitmap = excludeRectBitmap,
            ignoreOverlayColorArgb = ignoreOverlayColorArgb
        )
    }
}
