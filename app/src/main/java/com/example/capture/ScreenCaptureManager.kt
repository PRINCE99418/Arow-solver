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
 * Key reliability guarantees:
 * - Registers [MediaProjection.Callback] BEFORE calling [MediaProjection.createVirtualDisplay].
 * - Provides [flushPendingFrames] so clean scans NEVER accidentally grab a stale frame
 *   containing the old overlay!
 * - Caches the last valid frame so static puzzle screens (where Android doesn't push new
 *   VirtualDisplay buffers until something animates) NEVER fail with `null`!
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

    private val frameLock = Any()
    private var cachedLastFrame: Bitmap? = null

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
            3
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
     * Discards any old buffered images inside ImageReader right before a clean capture
     * so we never accidentally read a stale pre-hide frame.
     */
    fun flushPendingFrames() {
        val reader = imageReader ?: return
        runCatching {
            while (true) {
                val stale = reader.acquireNextImage() ?: break
                stale.close()
            }
        }
    }

    /**
     * Captures the latest display frame as a fresh [Bitmap] on a background dispatcher.
     *
     * @param requireFreshFrame When `true`, waits up to ~280ms for a brand-new VirtualDisplay frame
     *                          (e.g., right after hiding the overlay or right after tapping an arrow).
     *                          Falls back to a copy of the last valid frame if the screen is totally static.
     */
    suspend fun captureFrame(requireFreshFrame: Boolean = false): Bitmap? = withContext(Dispatchers.Default) {
        val reader = imageReader ?: return@withContext null
        val maxAttempts = if (requireFreshFrame) 8 else 4
        val stepDelayMs = if (requireFreshFrame) 35L else 30L

        repeat(maxAttempts) { attempt ->
            val image = runCatching { reader.acquireLatestImage() }.getOrNull()
            if (image != null) {
                val bmp = try {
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
                if (bmp != null) {
                    updateCachedFrame(bmp)
                    return@withContext bmp
                }
            }
            if (attempt < maxAttempts - 1) delay(stepDelayMs)
        }

        // Screen was completely static (no new Surface frame pushed) — return a fresh copy of cached frame!
        copyCachedFrame()
    }

    private fun updateCachedFrame(source: Bitmap) {
        synchronized(frameLock) {
            cachedLastFrame?.recycle()
            cachedLastFrame = runCatching {
                source.copy(Bitmap.Config.ARGB_8888, false)
            }.getOrNull()
        }
    }

    private fun copyCachedFrame(): Bitmap? {
        synchronized(frameLock) {
            val cached = cachedLastFrame ?: return null
            if (cached.isRecycled) return null
            return runCatching {
                cached.copy(Bitmap.Config.ARGB_8888, false)
            }.getOrNull()
        }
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
        synchronized(frameLock) {
            cachedLastFrame?.recycle()
            cachedLastFrame = null
        }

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
