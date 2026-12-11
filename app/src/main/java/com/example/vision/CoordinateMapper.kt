package com.example.vision

/**
 * Maps coordinates from MediaProjection screenshot pixels into the local drawing
 * coordinate space of the full-screen transparent overlay window.
 *
 * Accounts for:
 * - Scaling between captured VirtualDisplay bitmap resolution and real screen metrics
 * - Overlay window origin offset on screen (status bar, display cutout / notch, multi-window)
 */
data class ScreenCoordinateMapper(
    val bitmapWidth: Int,
    val bitmapHeight: Int,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val overlayOriginX: Int = 0,
    val overlayOriginY: Int = 0
) {
    val scaleX: Float
        get() = if (bitmapWidth > 0) screenWidthPx.toFloat() / bitmapWidth.toFloat() else 1f

    val scaleY: Float
        get() = if (bitmapHeight > 0) screenHeightPx.toFloat() / bitmapHeight.toFloat() else 1f

    fun mapPoint(point: Point2D): Point2D {
        return Point2D(
            x = point.x * scaleX - overlayOriginX,
            y = point.y * scaleY - overlayOriginY
        )
    }

    fun mapRect(rect: Rect2D): Rect2D {
        return Rect2D(
            left = rect.left * scaleX - overlayOriginX,
            top = rect.top * scaleY - overlayOriginY,
            right = rect.right * scaleX - overlayOriginX,
            bottom = rect.bottom * scaleY - overlayOriginY
        )
    }

    fun mapPolyline(points: List<Point2D>): List<Point2D> = points.map { mapPoint(it) }
}
