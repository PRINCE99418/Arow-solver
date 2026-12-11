package com.example.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.view.WindowManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Manages Android 14+ compliant MediaProjection screen capture into a local Bitmap.
 *
 * Key Android 14+ compliance guarantees:
 * - Registers [MediaProjection.Callback] BEFORE calling [MediaProjection.createVirtualDisplay].
 * - Gracefully handles projection revocation via [onProjectionStopped].
 * - Strips ImageReader row stride padding accurately so bitmap dimensions match screen ratio.
 */
class ScreenCaptureManager(
    private val context: Context,
    private val onProjectionStopped: () -> Unit
) {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    var realWidthPx: Int = 1080
        private set
    var realHeightPx: Int = 2400
        private set
    var densityDpi: Int = DisplayMetrics.DENSITY_DEFAULT
        private set

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            release()
            onProjectionStopped()
        }
    }

    fun start(projection: MediaProjection) {
        release()
        refreshDisplayMetrics()

        val thread = HandlerThread("ArrowGuideCapture").apply { start() }
        handlerThread = thread
        handler = Handler(thread.looper)

        mediaProjection = projection
        // Mandatory on Android 14+ BEFORE createVirtualDisplay()
        projection.registerCallback(projectionCallback, handler)

        val reader = ImageReader.newInstance(
            realWidthPx,
            realHeightPx,
            PixelFormat.RGBA_8888,
            2
        )
        imageReader = reader

        virtualDisplay = projection.createVirtualDisplay(
            "ArrowGuideVirtualDisplay",
            realWidthPx,
            realHeightPx,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    /**
     * Captures the latest display frame as a fresh [Bitmap] on a background dispatcher.
     * Retries briefly if the VirtualDisplay surface has not yet pushed a new frame.
     */
    suspend fun captureFrame(): Bitmap? = withContext(Dispatchers.Default) {
        val reader = imageReader ?: return@withContext null
        repeat(6) { attempt ->
            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
            if (image != null) {
                return@withContext try {
                    val planes = image.planes
                    val buffer = planes[0].buffer
                    val pixelStride = planes[0].pixelStride
                    val rowStride = planes[0].rowStride
                    val rowPadding = rowStride - pixelStride * image.width

                    val rawWidth = image.width + rowPadding / pixelStride
                    val rawBitmap = Bitmap.createBitmap(
                        rawWidth,
                        image.height,
                        Bitmap.Config.ARGB_8888
                    )
                    rawBitmap.copyPixelsFromBuffer(buffer)

                    if (rawWidth != image.width) {
                        val cropped = Bitmap.createBitmap(rawBitmap, 0, 0, image.width, image.height)
                        rawBitmap.recycle()
                        cropped
                    } else {
                        rawBitmap
                    }
                } catch (_: Exception) {
                    null
                } finally {
                    image.close()
                }
            }
            if (attempt < 5) delay(45L)
        }
        null
    }

    fun refreshDisplayMetrics() {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            realWidthPx = bounds.width().coerceAtLeast(320)
            realHeightPx = bounds.height().coerceAtLeast(320)
            densityDpi = context.resources.displayMetrics.densityDpi
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            realWidthPx = metrics.widthPixels.coerceAtLeast(320)
            realHeightPx = metrics.heightPixels.coerceAtLeast(320)
            densityDpi = metrics.densityDpi
        }
    }

    fun release() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null

        runCatching { imageReader?.close() }
        imageReader = null

        runCatching {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        }
        mediaProjection = null

        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        handler = null
    }
}
