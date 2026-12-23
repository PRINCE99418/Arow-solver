package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.HighlightColorPreset
import com.example.data.HighlightMode
import com.example.overlay.NeonGlowPalette
import com.example.ui.strings.AppCopy
import com.example.ui.theme.GlassAmbientBackdrop
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.GlassTopBar
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    copy: AppCopy,
    settings: AppSettings,
    onLanguageChange: (AppLanguage) -> Unit,
    onDefaultModeChange: (HighlightMode) -> Unit,
    onColorPresetChange: (HighlightColorPreset) -> Unit,
    onCustomColorChange: (Long) -> Unit,
    onGlowChange: (Float) -> Unit,
    onScanIntervalChange: (Long) -> Unit,
    onAutoTapDelayChange: (Long) -> Unit,
    onShowStepNumbersChange: (Boolean) -> Unit,
    onShowBlockedOutlinesChange: (Boolean) -> Unit,
    onShowExitPathsChange: (Boolean) -> Unit,
    onShakeToStopChange: (Boolean) -> Unit,
    onHapticFeedbackChange: (Boolean) -> Unit,
    onStealthMiniOrbChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onOverlayOffsetChange: (Int, Int) -> Unit,
    onBack: () -> Unit
) {
    val isDark = settings.darkTheme
    val neonPalette = remember(settings.activeHighlightColorInt, settings.glowIntensity) {
        NeonGlowPalette.derive(settings.activeHighlightColorInt, settings.glowIntensity)
    }
    val activeColor = Color(neonPalette.midNeonArgb)
    val hexString = remember(settings.customHighlightColorArgb) {
        String.format("#%06X", (settings.customHighlightColorArgb and 0xFFFFFFL))
    }

    GlassAmbientBackdrop(accentColor = activeColor, isDark = isDark) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                GlassTopBar(
                    title = copy.setHeader,
                    subtitle = copy.proVersionTag,
                    accentColor = activeColor,
                    isDark = isDark,
                    backContentDescription = copy.back,
                    backTestTag = "settings_back_button",
                    onBack = onBack
                )
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // 360-Degree Custom Color Wheel + Quick Presets + Live Optical Neon & Ray Preview
                    GlassSurfaceCard(
                        accentColor = activeColor,
                        isDark = isDark,
                        emphasis = 0.45f
                    ) {
                        Text(
                            text = copy.setColorWheelTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isDark) Color.White.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.56f)
                                )
                                .border(
                                    width = 1.dp,
                                    color = activeColor.copy(alpha = 0.48f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            LiveArrowColorPreview(
                                highlightColorArgb = settings.activeHighlightColorInt,
                                glowIntensity = settings.glowIntensity,
                                showExitRay = settings.showExitPaths,
                                modifier = Modifier
                                    .size(width = 114.dp, height = 64.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Palette,
                                        contentDescription = null,
                                        tint = activeColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = copy.homeActiveColorLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(activeColor)
                                            .border(1.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                                    )
                                    Text(
                                        text = hexString,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }

                        ColorWheelPicker(
                            selectedColorArgb = settings.customHighlightColorArgb,
                            brightnessLabel = copy.setColorBrightness,
                            onColorSelected = onCustomColorChange,
                            modifier = Modifier.testTag("settings_color_wheel")
                        )

                        Text(
                            text = copy.setHighlightColor,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            HighlightColorPreset.entries.forEach { preset ->
                                val selected =
                                    (settings.customHighlightColorArgb and 0xFFFFFFL) == (preset.colorHex and 0xFFFFFFL)
                                val swatchColor = Color(preset.colorHex)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onColorPresetChange(preset) }
                                        .padding(4.dp)
                                        .testTag("color_preset_${preset.name.lowercase()}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 3.dp else 1.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected",
                                                tint = Color.Black,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = if (settings.language == AppLanguage.HINGLISH) {
                                            preset.labelHinglish
                                        } else {
                                            preset.labelEn
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Language Selector
                    GlassSurfaceCard(accentColor = activeColor, isDark = isDark) {
                        Text(
                            text = copy.setLanguage,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            FilterChip(
                                selected = settings.language == AppLanguage.HINGLISH,
                                onClick = { onLanguageChange(AppLanguage.HINGLISH) },
                                label = { Text("Hinglish") },
                                modifier = Modifier.testTag("lang_hinglish_chip")
                            )
                            FilterChip(
                                selected = settings.language == AppLanguage.ENGLISH,
                                onClick = { onLanguageChange(AppLanguage.ENGLISH) },
                                label = { Text("English") },
                                modifier = Modifier.testTag("lang_english_chip")
                            )
                        }
                    }

                    // Intensity & Scan Speed Sliders
                    GlassSurfaceCard(accentColor = activeColor, isDark = isDark) {
                        Text(
                            text = copy.setScanInterval,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(copy.setScanInterval, style = MaterialTheme.typography.bodyMedium)
                                val speedLabel = if (settings.scanIntervalMs < 1000L) {
                                    "${settings.scanIntervalMs}ms"
                                } else {
                                    String.format("%.1fs", settings.scanIntervalMs / 1000f)
                                }
                                Text(
                                    text = speedLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = activeColor
                                )
                            }
                            Slider(
                                value = settings.scanIntervalMs.toFloat().coerceIn(80f, 1000f),
                                onValueChange = { raw ->
                                    val snapped = ((raw / 20f).roundToInt() * 20L).coerceIn(80L, 1000L)
                                    onScanIntervalChange(snapped)
                                },
                                valueRange = 80f..1000f,
                                colors = SliderDefaults.colors(
                                    thumbColor = activeColor,
                                    activeTrackColor = activeColor
                                )
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(copy.setAutoTapDelay, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${settings.autoTapDelayMs}ms",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Slider(
                                value = settings.autoTapDelayMs.toFloat().coerceIn(60f, 600f),
                                onValueChange = { raw ->
                                    val snapped = ((raw / 15f).roundToInt() * 15L).coerceIn(60L, 600L)
                                    onAutoTapDelayChange(snapped)
                                },
                                valueRange = 60f..600f,
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.secondary,
                                    activeTrackColor = MaterialTheme.colorScheme.secondary
                                )
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(copy.setGlowIntensity, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = "${(settings.glowIntensity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = activeColor
                                )
                            }
                            Slider(
                                value = settings.glowIntensity,
                                onValueChange = onGlowChange,
                                valueRange = 0.2f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = activeColor,
                                    activeTrackColor = activeColor
                                )
                            )
                        }
                    }

                    // Pro Safety & Special Controls
                    GlassSurfaceCard(accentColor = MaterialTheme.colorScheme.secondary, isDark = isDark) {
                        Text(
                            text = copy.setProControlsTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        SettingsToggleRow(
                            label = copy.setShakeToStop,
                            checked = settings.shakeToStopEnabled,
                            testTag = "toggle_shake_to_stop",
                            onCheckedChange = onShakeToStopChange
                        )
                        SettingsToggleRow(
                            label = copy.setHapticFeedback,
                            checked = settings.hapticFeedbackEnabled,
                            testTag = "toggle_haptic_feedback",
                            onCheckedChange = onHapticFeedbackChange
                        )
                        SettingsToggleRow(
                            label = copy.setStealthMiniOrb,
                            checked = settings.stealthMiniOrbEnabled,
                            testTag = "toggle_stealth_mini_orb",
                            onCheckedChange = onStealthMiniOrbChange
                        )
                    }

                    // Visual Toggles
                    GlassSurfaceCard(accentColor = MaterialTheme.colorScheme.secondary, isDark = isDark) {
                        SettingsToggleRow(
                            label = copy.setShowBlockedOutlines,
                            checked = settings.showBlockedOutlines,
                            testTag = "toggle_blocked_outlines",
                            onCheckedChange = onShowBlockedOutlinesChange
                        )
                        SettingsToggleRow(
                            label = copy.setDarkTheme,
                            checked = settings.darkTheme,
                            testTag = "toggle_dark_theme",
                            onCheckedChange = onDarkThemeChange
                        )
                    }

                    // Optional Fine Overlay Alignment (Xiaomi / HyperOS)
                    GlassSurfaceCard(accentColor = activeColor, isDark = isDark) {
                        Text(
                            text = copy.setOverlayAlignTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(copy.setOverlayOffsetX, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${settings.overlayOffsetXPx} px",
                                style = MaterialTheme.typography.labelMedium,
                                color = activeColor
                            )
                        }
                        Slider(
                            value = settings.overlayOffsetXPx.toFloat(),
                            onValueChange = { onOverlayOffsetChange(it.roundToInt(), settings.overlayOffsetYPx) },
                            valueRange = -24f..24f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(copy.setOverlayOffsetY, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = "${settings.overlayOffsetYPx} px",
                                style = MaterialTheme.typography.labelMedium,
                                color = activeColor
                            )
                        }
                        Slider(
                            value = settings.overlayOffsetYPx.toFloat(),
                            onValueChange = { onOverlayOffsetChange(settings.overlayOffsetXPx, it.roundToInt()) },
                            valueRange = -24f..24f
                        )
                        TextButton(
                            onClick = { onOverlayOffsetChange(0, 0) },
                            modifier = Modifier.align(Alignment.End).testTag("reset_overlay_offset_btn")
                        ) {
                            Text(copy.setOverlayOffsetReset)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                }
            }
        }
    }
}

@Composable
private fun ColorWheelPicker(
    selectedColorArgb: Long,
    brightnessLabel: String,
    onColorSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var hue by remember { mutableFloatStateOf(154f) }
    var sat by remember { mutableFloatStateOf(0.93f) }
    var brightness by remember { mutableFloatStateOf(0.91f) }

    LaunchedEffect(selectedColorArgb) {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(selectedColorArgb.toInt(), hsv)
        hue = hsv[0]
        sat = hsv[1]
        brightness = hsv[2].coerceIn(0.25f, 1f)
    }

    fun emitColor(h: Float, s: Float, v: Float) {
        val rgb = AndroidColor.HSVToColor(floatArrayOf(h, s, v))
        val argb = 0xFF000000L or (rgb.toLong() and 0xFFFFFFL)
        onColorSelected(argb)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier.size(216.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val radius = (minOf(size.width, size.height) / 2f) - 10f
                            val dx = offset.x - cx
                            val dy = offset.y - cy
                            val dist = hypot(dx, dy).coerceAtMost(radius)
                            val angleDeg = ((atan2(dy, dx) * 180.0 / PI).toFloat() + 360f) % 360f
                            hue = angleDeg
                            sat = (dist / radius).coerceIn(0f, 1f)
                            emitColor(hue, sat, brightness)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val radius = (minOf(size.width, size.height) / 2f) - 10f
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val dist = hypot(dx, dy).coerceAtMost(radius)
                            val angleDeg = ((atan2(dy, dx) * 180.0 / PI).toFloat() + 360f) % 360f
                            hue = angleDeg
                            sat = (dist / radius).coerceIn(0f, 1f)
                            emitColor(hue, sat, brightness)
                        }
                    }
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = (minOf(size.width, size.height) / 2f) - 10f

                val sweepColors = listOf(
                    Color(AndroidColor.HSVToColor(floatArrayOf(0f, 1f, brightness))),
                    Color(AndroidColor.HSVToColor(floatArrayOf(60f, 1f, brightness))),
                    Color(AndroidColor.HSVToColor(floatArrayOf(120f, 1f, brightness))),
                    Color(AndroidColor.HSVToColor(floatArrayOf(180f, 1f, brightness))),
                    Color(AndroidColor.HSVToColor(floatArrayOf(240f, 1f, brightness))),
                    Color(AndroidColor.HSVToColor(floatArrayOf(300f, 1f, brightness))),
                    Color(AndroidColor.HSVToColor(floatArrayOf(360f, 1f, brightness)))
                )

                drawCircle(
                    brush = Brush.sweepGradient(colors = sweepColors, center = center),
                    radius = radius,
                    center = center
                )

                val centerWhite = Color(brightness, brightness, brightness, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(centerWhite, Color.Transparent),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )

                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 3.5f)
                )

                val rad = Math.toRadians(hue.toDouble())
                val thumbX = center.x + (radius * sat * cos(rad)).toFloat()
                val thumbY = center.y + (radius * sat * sin(rad)).toFloat()
                val currentColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, brightness)))

                drawCircle(
                    color = Color.Black.copy(alpha = 0.55f),
                    radius = 16f,
                    center = Offset(thumbX, thumbY)
                )
                drawCircle(
                    color = currentColor,
                    radius = 12f,
                    center = Offset(thumbX, thumbY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 13f,
                    center = Offset(thumbX, thumbY),
                    style = Stroke(width = 3.5f)
                )
            }
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = brightnessLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${(brightness * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(selectedColorArgb)
                )
            }
            Slider(
                value = brightness,
                onValueChange = { newV ->
                    brightness = newV
                    emitColor(hue, sat, brightness)
                },
                valueRange = 0.25f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = Color(selectedColorArgb),
                    activeTrackColor = Color(selectedColorArgb)
                )
            )
        }
    }
}

@Composable
private fun LiveArrowColorPreview(
    highlightColorArgb: Int,
    glowIntensity: Float,
    showExitRay: Boolean,
    modifier: Modifier = Modifier
) {
    val neon = remember(highlightColorArgb, glowIntensity) {
        NeonGlowPalette.derive(highlightColorArgb, glowIntensity)
    }

    Canvas(modifier = modifier.background(Color(0xFFF8FAFC))) {
        val w = size.width
        val h = size.height
        for (gx in 1..6) {
            for (gy in 1..3) {
                drawCircle(
                    color = Color(0xFFD5DCE6),
                    radius = 2f,
                    center = Offset(w * gx / 7f, h * gy / 4f)
                )
            }
        }
        val arrowPath = Path().apply {
            moveTo(w * 0.14f, h * 0.72f)
            lineTo(w * 0.14f, h * 0.36f)
            lineTo(w * 0.50f, h * 0.36f)
        }
        val tipX = w * 0.63f
        val tipY = h * 0.36f
        val headPath = Path().apply {
            moveTo(tipX, tipY)
            lineTo(w * 0.44f, h * 0.17f)
            lineTo(w * 0.44f, h * 0.55f)
            close()
        }
        val innerHeadPath = Path().apply {
            moveTo(tipX - w * 0.03f, tipY)
            lineTo(w * 0.48f, h * 0.27f)
            lineTo(w * 0.48f, h * 0.45f)
            close()
        }

        // 6-stage optical light falloff preview matching live overlay!
        drawPath(arrowPath, Color(neon.ambientFogArgb), style = Stroke(26f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(arrowPath, Color(neon.outerBloomArgb), style = Stroke(18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(headPath, Color(neon.outerBloomArgb), style = Stroke(12f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(arrowPath, Color(neon.innerCoronaArgb), style = Stroke(11.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(arrowPath, Color(neon.deepRimArgb), style = Stroke(8.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(arrowPath, Color(neon.midNeonArgb), style = Stroke(6.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(headPath, Color(neon.midNeonArgb))
        drawPath(arrowPath, Color(neon.hotCoreArgb), style = Stroke(2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(innerHeadPath, Color(neon.hotCoreArgb))
        drawPath(arrowPath, Color(neon.sparkleArgb), style = Stroke(1.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // Volumetric starburst light rays shooting off arrow tip
        val rayAngles = floatArrayOf(0f, 0.35f, -0.35f, 0.72f, -0.72f)
        val rayLens = floatArrayOf(28f, 21f, 21f, 15f, 15f)
        for (i in rayAngles.indices) {
            val a = rayAngles[i].toDouble()
            val len = rayLens[i] * (0.75f + 0.35f * glowIntensity)
            val rx = cos(a).toFloat()
            val ry = sin(a).toFloat()
            val mid = Offset(tipX + rx * (len * 0.45f), tipY + ry * (len * 0.45f))
            val end = Offset(tipX + rx * len, tipY + ry * len)
            drawLine(Color(neon.rayTailArgb), mid, end, strokeWidth = 3f, cap = StrokeCap.Round)
            drawLine(Color(neon.sparkleArgb), Offset(tipX, tipY), mid, strokeWidth = 1.6f, cap = StrokeCap.Round)
        }
        // Starburst glint orb at tip
        drawCircle(Color(neon.outerBloomArgb), radius = 10f, center = Offset(tipX, tipY))
        drawCircle(Color(neon.hotCoreArgb), radius = 4.5f, center = Offset(tipX, tipY))
        drawCircle(Color(neon.sparkleArgb), radius = 2.2f, center = Offset(tipX, tipY))

        if (showExitRay) {
            drawLine(
                color = Color(neon.rayArgb),
                start = Offset(tipX + 4f, tipY),
                end = Offset(w * 0.96f, tipY),
                strokeWidth = 2.5f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
