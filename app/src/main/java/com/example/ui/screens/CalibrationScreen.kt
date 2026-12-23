package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CalibrationProfile
import com.example.data.GuideSessionState
import com.example.ui.strings.AppCopy
import com.example.ui.theme.GlassAmbientBackdrop
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.GlassTopBar
import kotlin.math.roundToInt

@Composable
fun CalibrationScreen(
    copy: AppCopy,
    calibration: CalibrationProfile,
    session: GuideSessionState,
    onSave: (CalibrationProfile, () -> Unit) -> Unit,
    onReset: (() -> Unit) -> Unit,
    onBack: () -> Unit,
    isDark: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val context = LocalContext.current

    var useManual by remember { mutableStateOf(calibration.useManualCrop) }
    var leftFrac by remember { mutableFloatStateOf(calibration.leftFrac) }
    var topFrac by remember { mutableFloatStateOf(calibration.topFrac) }
    var rightFrac by remember { mutableFloatStateOf(calibration.rightFrac) }
    var bottomFrac by remember { mutableFloatStateOf(calibration.bottomFrac) }
    var gridRows by remember { mutableIntStateOf(calibration.gridRows) }
    var gridCols by remember { mutableIntStateOf(calibration.gridCols) }

    LaunchedEffect(calibration) {
        useManual = calibration.useManualCrop
        leftFrac = calibration.leftFrac
        topFrac = calibration.topFrac
        rightFrac = calibration.rightFrac
        bottomFrac = calibration.bottomFrac
        gridRows = calibration.gridRows
        gridCols = calibration.gridCols
    }

    val secondaryColor = MaterialTheme.colorScheme.secondary

    GlassAmbientBackdrop(accentColor = accentColor, isDark = isDark) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                GlassTopBar(
                    title = copy.calHeader,
                    subtitle = "Profile: ${calibration.resolutionKey}",
                    accentColor = accentColor,
                    isDark = isDark,
                    backContentDescription = copy.back,
                    backTestTag = "calibration_back_button",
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
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Manual Lock Toggle Glass Card
                    GlassSurfaceCard(
                        accentColor = accentColor,
                        isDark = isDark,
                        cornerRadius = 20.dp
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(copy.calAutoToggle, style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = copy.calAutoDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = useManual,
                                onCheckedChange = { useManual = it },
                                modifier = Modifier.testTag("calibration_manual_switch")
                            )
                        }
                    }

                    // Live Crop & Grid Preview over last captured frame
                    val bitmap = session.lastCapturedBitmap
                    val aspectRatio = if (bitmap != null && bitmap.height > 0) {
                        bitmap.width.toFloat() / bitmap.height.toFloat()
                    } else {
                        (session.screenWidthPx.toFloat() / session.screenHeightPx.toFloat().coerceAtLeast(1f))
                            .coerceIn(0.42f, 0.75f)
                    }

                    GlassSurfaceCard(
                        accentColor = accentColor,
                        isDark = isDark,
                        cornerRadius = 22.dp,
                        emphasis = 0.25f,
                        contentPadding = 12.dp
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .align(Alignment.CenterHorizontally)
                                .aspectRatio(aspectRatio)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0xFF0A0E16))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = if (isDark) 0.24f else 0.55f),
                                    shape = RoundedCornerShape(16.dp)
                                )
                        ) {
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Last captured game screenshot",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(14.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = copy.calNoFrameHint,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                            }

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cLeft = leftFrac * size.width
                                val cTop = topFrac * size.height
                                val cRight = rightFrac * size.width
                                val cBottom = bottomFrac * size.height
                                val cW = (cRight - cLeft).coerceAtLeast(4f)
                                val cH = (cBottom - cTop).coerceAtLeast(4f)

                                val dim = Color.Black.copy(alpha = 0.48f)
                                drawRect(dim, Offset.Zero, Size(size.width, cTop))
                                drawRect(dim, Offset(0f, cBottom), Size(size.width, size.height - cBottom))
                                drawRect(dim, Offset(0f, cTop), Size(cLeft, cH))
                                drawRect(dim, Offset(cRight, cTop), Size(size.width - cRight, cH))

                                val cellW = cW / gridCols.toFloat()
                                val cellH = cH / gridRows.toFloat()
                                for (c in 1 until gridCols) {
                                    val x = cLeft + c * cellW
                                    drawLine(
                                        color = secondaryColor.copy(alpha = 0.65f),
                                        start = Offset(x, cTop),
                                        end = Offset(x, cBottom),
                                        strokeWidth = 1.5f
                                    )
                                }
                                for (r in 1 until gridRows) {
                                    val y = cTop + r * cellH
                                    drawLine(
                                        color = secondaryColor.copy(alpha = 0.65f),
                                        start = Offset(cLeft, y),
                                        end = Offset(cRight, y),
                                        strokeWidth = 1.5f
                                    )
                                }

                                // Soft outer glow + crisp neon crop frame
                                drawRect(
                                    color = accentColor.copy(alpha = 0.32f),
                                    topLeft = Offset(cLeft, cTop),
                                    size = Size(cW, cH),
                                    style = Stroke(width = 9f)
                                )
                                drawRect(
                                    color = accentColor,
                                    topLeft = Offset(cLeft, cTop),
                                    size = Size(cW, cH),
                                    style = Stroke(width = 3.2f)
                                )
                            }
                        }
                    }

                    // Grid Rows & Columns Steppers
                    GlassSurfaceCard(
                        accentColor = accentColor,
                        isDark = isDark,
                        cornerRadius = 20.dp
                    ) {
                        GridStepperRow(
                            label = copy.calGridRows,
                            value = gridRows,
                            accentColor = accentColor,
                            isDark = isDark,
                            onDecrement = { if (gridRows > 3) gridRows-- },
                            onIncrement = { if (gridRows < 14) gridRows++ }
                        )
                        GridStepperRow(
                            label = copy.calGridCols,
                            value = gridCols,
                            accentColor = accentColor,
                            isDark = isDark,
                            onDecrement = { if (gridCols > 3) gridCols-- },
                            onIncrement = { if (gridCols < 14) gridCols++ }
                        )
                    }

                    // Crop Margin Sliders
                    GlassSurfaceCard(
                        accentColor = accentColor,
                        isDark = isDark,
                        cornerRadius = 20.dp
                    ) {
                        CropSlider(copy.calLeft, leftFrac, 0f..0.40f, accentColor) {
                            leftFrac = it.coerceAtMost(rightFrac - 0.20f)
                        }
                        CropSlider(copy.calRight, rightFrac, 0.60f..1f, accentColor) {
                            rightFrac = it.coerceAtLeast(leftFrac + 0.20f)
                        }
                        CropSlider(copy.calTop, topFrac, 0.05f..0.45f, accentColor) {
                            topFrac = it.coerceAtMost(bottomFrac - 0.20f)
                        }
                        CropSlider(copy.calBottom, bottomFrac, 0.50f..0.96f, accentColor) {
                            bottomFrac = it.coerceAtLeast(topFrac + 0.20f)
                        }
                    }

                    // Save & Reset Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                onReset {
                                    Toast.makeText(context, copy.calReset, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("calibration_reset_button"),
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                Color.White.copy(alpha = if (isDark) 0.28f else 0.72f)
                            )
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = copy.calReset)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(copy.calReset)
                        }

                        Button(
                            onClick = {
                                val updated = CalibrationProfile(
                                    resolutionKey = calibration.resolutionKey,
                                    leftFrac = leftFrac,
                                    topFrac = topFrac,
                                    rightFrac = rightFrac,
                                    bottomFrac = bottomFrac,
                                    gridRows = gridRows,
                                    gridCols = gridCols,
                                    useManualCrop = useManual
                                )
                                onSave(updated) {
                                    Toast.makeText(context, copy.calSavedToast, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1.3f)
                                .height(52.dp)
                                .testTag("calibration_save_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = Color(0xFF041016)
                            )
                        ) {
                            Icon(Icons.Rounded.Save, contentDescription = copy.calSaveRetest)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(copy.calSaveRetest)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun GridStepperRow(
    label: String,
    value: Int,
    accentColor: Color,
    isDark: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.titleSmall)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            FilledTonalIconButton(
                onClick = onDecrement,
                modifier = Modifier.clip(CircleShape),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
                )
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = accentColor
            )
            FilledTonalIconButton(
                onClick = onIncrement,
                modifier = Modifier.clip(CircleShape),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.72f)
                )
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Increase $label")
            }
        }
    }
}

@Composable
private fun CropSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = accentColor
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range
        )
    }
}
