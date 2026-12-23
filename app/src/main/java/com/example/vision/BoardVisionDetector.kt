package com.example.vision

import android.graphics.Bitmap
import com.example.data.CalibrationProfile

/**
 * Android Bitmap wrapper around the pure-Kotlin [PixelBufferAnalyzer].
 */
class BoardVisionDetector(
    private val analyzer: PixelBufferAnalyzer = PixelBufferAnalyzer()
) {
    private val cropBufferLock = Any()
    private var reusableCropPixels: IntArray = IntArray(0)

    fun computeCropBounds(bmpW: Int, bmpH: Int, calibration: CalibrationProfile?): IntArray =
        analyzer.computeCropBounds(bmpW, bmpH, calibration)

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
        val bounds = analyzer.computeCropBounds(w, h, calibration)
        val cropLeft = bounds[0]
        val cropTop = bounds[1]
        val cropRight = bounds[2]
        val cropBottom = bounds[3]
        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop
        val needed = cropW * cropH

        return synchronized(cropBufferLock) {
            if (reusableCropPixels.size < needed) {
                reusableCropPixels = IntArray(needed)
            }
            bitmap.getPixels(reusableCropPixels, 0, cropW, cropLeft, cropTop, cropW, cropH)
            analyzer.analyzeRegion(
                regionPixels = reusableCropPixels,
                regionLeft = cropLeft,
                regionTop = cropTop,
                regionStride = cropW,
                bmpW = w,
                bmpH = h,
                calibration = calibration,
                excludeRectBitmap = excludeRectBitmap,
                ignoreOverlayColorArgb = ignoreOverlayColorArgb
            )
        }
    }

    fun detectFromCropBuffer(
        cropPixels: IntArray,
        cropLeft: Int,
        cropTop: Int,
        cropW: Int,
        bmpW: Int,
        bmpH: Int,
        calibration: CalibrationProfile?,
        excludeRectBitmap: Rect2D? = null,
        ignoreOverlayColorArgb: Int? = null
    ): DetectionOutcome {
        return analyzer.analyzeRegion(
            regionPixels = cropPixels,
            regionLeft = cropLeft,
            regionTop = cropTop,
            regionStride = cropW,
            bmpW = bmpW,
            bmpH = bmpH,
            calibration = calibration,
            excludeRectBitmap = excludeRectBitmap,
            ignoreOverlayColorArgb = ignoreOverlayColorArgb
        )
    }
}
