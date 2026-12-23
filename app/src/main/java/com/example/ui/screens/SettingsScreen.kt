package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import com.example.ui.strings.AppCopy
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    val activeColor = Color(settings.customHighlightColorArgb)
    val hexString = remember(settings.customHighlightColorArgb) {
        String.format("#%06X", (settings.customHighlightColorArgb and 0xFFFFFFL))
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(copy.setHeader, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = copy.back)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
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
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 360-Degree Custom Color Wheel + Quick Presets + Live Arrow Preview
                SettingsCard(title = copy.setColorWheelTitle) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Live Arrow-Shape Preview Banner
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                .border(
                                    width = 1.dp,
                                    color = activeColor.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(14.dp)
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
                                    .size(width = 96.dp, height = 56.dp)
                                    .clip(RoundedCornerShape(10.dp))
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
                                            .border(1.dp, Color.White.copy(alpha = 0.7f), CircleShape)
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

                        // Interactive 360-degree HSV Color Wheel
                        ColorWheelPicker(
                            selectedColorArgb = settings.customHighlightColorArgb,
                            brightnessLabel = copy.setColorBrightness,
                            onColorSelected = onCustomColorChange,
                            modifier = Modifier.testTag("settings_color_wheel")
                        )

                        // Quick Preset Swatches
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
                                                color = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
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
                }

                // Language Selector
                SettingsCard(title = copy.setLanguage) {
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

                // Intensity & Ultra-Fast Zero-Flicker Scan Speed Sliders
                SettingsCard(title = copy.setScanInterval) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = settings.glowIntensity,
                                onValueChange = onGlowChange,
                                valueRange = 0.2f..1.0f
                            )
                        }
                    }
                }

                // Pro Safety & Special Controls
                SettingsCard(title = copy.setProControlsTitle) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                }

                // Visual Toggles
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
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
                }

                // Optional Fine Overlay Alignment (MIUI / HyperOS cutout/theme safety nudge)
                SettingsCard(title = copy.setOverlayAlignTitle) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                }

                Spacer(modifier = Modifier.height(14.dp))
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

    // Sync HSV state whenever an external preset or stored color updates.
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

                // Outer hue ring
                drawCircle(
                    brush = Brush.sweepGradient(colors = sweepColors, center = center),
                    radius = radius,
                    center = center
                )

                // Center saturation blend to white-at-brightness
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

                // Crisp metallic border around wheel
                drawCircle(
                    color = Color.White.copy(alpha = 0.22f),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 3f)
                )

                // Selected thumb indicator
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

        // Brightness Slider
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
        com.example.overlay.NeonGlowPalette.derive(highlightColorArgb, glowIntensity)
    }
    val outerColor = Color(neon.outerBloomArgb)
    val midColor = Color(neon.midNeonArgb)
    val coreColor = Color(neon.hotCoreArgb)

    Canvas(modifier = modifier.background(Color(0xFFF8FAFC))) {
        val w = size.width
        val h = size.height
        for (gx in 1..5) {
            for (gy in 1..3) {
                drawCircle(
                    color = Color(0xFFD5DCE6),
                    radius = 2f,
                    center = Offset(w * gx / 6f, h * gy / 4f)
                )
            }
        }
        val arrowPath = Path().apply {
            moveTo(w * 0.16f, h * 0.72f)
            lineTo(w * 0.16f, h * 0.34f)
            lineTo(w * 0.56f, h * 0.34f)
        }
        val headPath = Path().apply {
            moveTo(w * 0.68f, h * 0.34f)
            lineTo(w * 0.49f, h * 0.16f)
            lineTo(w * 0.49f, h * 0.52f)
            close()
        }
        // Layer 1: Wide glowing outer aura
        drawPath(
            path = arrowPath,
            color = outerColor,
            style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = headPath,
            color = outerColor,
            style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        // Layer 2: Electric vivid neon body
        drawPath(
            path = arrowPath,
            color = midColor,
            style = Stroke(width = 7.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(path = headPath, color = midColor)
        // Layer 3: Crisp shining white-tinted core tube
        drawPath(
            path = arrowPath,
            color = coreColor,
            style = Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        if (showExitRay) {
            drawLine(
                color = Color(neon.rayArgb),
                start = Offset(w * 0.70f, h * 0.34f),
                end = Offset(w * 0.96f, h * 0.34f),
                strokeWidth = 3f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            content()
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
