package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.GuideSessionState
import com.example.solver.SolveResult
import com.example.ui.strings.AppCopy
import com.example.ui.theme.GlassAmbientBackdrop
import com.example.ui.theme.GlassIconOrb
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.GlassTopBar
import com.example.ui.theme.glassPanel

/**
 * Strictly a diagnostic capture inspector (NOT a game).
 * Renders the latest live MediaProjection screenshot with detected grid lines,
 * arrow IDs, head markers, directional symbols, and solver order overlaid on top.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DebugViewScreen(
    copy: AppCopy,
    session: GuideSessionState,
    onBack: () -> Unit,
    isDark: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    var showGrid by remember { mutableStateOf(true) }
    var showIds by remember { mutableStateOf(true) }
    var showVectors by remember { mutableStateOf(true) }

    val secondaryColor = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error

    GlassAmbientBackdrop(accentColor = accentColor, isDark = isDark) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                GlassTopBar(
                    title = copy.debugHeader,
                    subtitle = if (session.lastScanDurationMs > 0L) {
                        "${session.lastScanDurationMs} ms last scan"
                    } else {
                        null
                    },
                    accentColor = accentColor,
                    isDark = isDark,
                    backContentDescription = copy.back,
                    backTestTag = "debug_back_button",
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
                val bitmap = session.lastCapturedBitmap
                val detected = session.lastDetectedBoard
                val solveResult = session.lastSolveResult

                if (bitmap == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 520.dp)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassSurfaceCard(
                            accentColor = accentColor,
                            isDark = isDark,
                            cornerRadius = 26.dp,
                            emphasis = 0.25f,
                            contentPadding = 28.dp
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                GlassIconOrb(accentColor = accentColor, isDark = isDark, sizeDp = 64.dp) {
                                    Icon(
                                        imageVector = Icons.Rounded.FindInPage,
                                        contentDescription = copy.debugEmptyTitle,
                                        tint = accentColor,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                                Text(
                                    text = copy.debugEmptyTitle,
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = copy.debugEmptyDesc,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 620.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val chipColors = FilterChipDefaults.filterChipColors(
                            containerColor = if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.65f),
                            selectedContainerColor = accentColor.copy(alpha = if (isDark) 0.26f else 0.20f),
                            selectedLabelColor = if (isDark) Color.White else MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = showGrid,
                                onClick = { showGrid = !showGrid },
                                label = { Text(copy.debugShowGrid) },
                                colors = chipColors,
                                modifier = Modifier.testTag("debug_toggle_grid")
                            )
                            FilterChip(
                                selected = showIds,
                                onClick = { showIds = !showIds },
                                label = { Text(copy.debugShowIds) },
                                colors = chipColors,
                                modifier = Modifier.testTag("debug_toggle_ids")
                            )
                            FilterChip(
                                selected = showVectors,
                                onClick = { showVectors = !showVectors },
                                label = { Text(copy.debugShowVectors) },
                                colors = chipColors,
                                modifier = Modifier.testTag("debug_toggle_vectors")
                            )
                        }

                        val freeCount = when (solveResult) {
                            is SolveResult.Solved -> solveResult.freeNow.size
                            is SolveResult.NoSolution -> solveResult.freeNow.size
                            else -> 0
                        }
                        val blockedCount = when (solveResult) {
                            is SolveResult.Solved -> solveResult.blockedNow.size
                            is SolveResult.NoSolution -> solveResult.blockedNow.size
                            else -> 0
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MetricBadge(
                                label = copy.debugArrowsFound,
                                value = "${detected?.board?.arrows?.size ?: 0}",
                                accent = secondaryColor,
                                isDark = isDark,
                                modifier = Modifier.weight(1f)
                            )
                            MetricBadge(
                                label = copy.debugFreeNow,
                                value = "$freeCount",
                                accent = accentColor,
                                isDark = isDark,
                                modifier = Modifier.weight(1f)
                            )
                            MetricBadge(
                                label = copy.debugBlockedNow,
                                value = "$blockedCount",
                                accent = errorColor,
                                isDark = isDark,
                                modifier = Modifier.weight(1f)
                            )
                            MetricBadge(
                                label = copy.debugScanTime,
                                value = "${session.lastScanDurationMs}ms",
                                accent = MaterialTheme.colorScheme.onSurface,
                                isDark = isDark,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val frameAspect = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f))
                            .coerceIn(0.40f, 1.5f)

                        GlassSurfaceCard(
                            accentColor = accentColor,
                            isDark = isDark,
                            cornerRadius = 22.dp,
                            emphasis = 0.25f,
                            contentPadding = 8.dp
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(frameAspect)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = if (isDark) 0.22f else 0.55f),
                                        shape = RoundedCornerShape(16.dp)
                                    )
                            ) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Captured board debug frame",
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxSize()
                                )

                                if (detected != null) {
                                    val freeSet = when (solveResult) {
                                        is SolveResult.Solved -> solveResult.freeNow
                                        is SolveResult.NoSolution -> solveResult.freeNow
                                        else -> emptySet()
                                    }
                                    val idTextPaint = remember {
                                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                            color = android.graphics.Color.WHITE
                                            textSize = 26f
                                            textAlign = Paint.Align.CENTER
                                            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                                        }
                                    }
                                    val idBgPaint = remember {
                                        Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                            style = Paint.Style.FILL
                                        }
                                    }

                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val sx = size.width / detected.bitmapWidth.toFloat()
                                        val sy = size.height / detected.bitmapHeight.toFloat()

                                        val bLeft = detected.boardRectBitmap.left * sx
                                        val bTop = detected.boardRectBitmap.top * sy
                                        val bRight = detected.boardRectBitmap.right * sx
                                        val bBottom = detected.boardRectBitmap.bottom * sy
                                        val bW = bRight - bLeft
                                        val bH = bBottom - bTop

                                        if (showGrid) {
                                            val cols = detected.board.cols
                                            val rows = detected.board.rows
                                            for (c in 0..cols) {
                                                val x = bLeft + c * (bW / cols)
                                                drawLine(
                                                    color = secondaryColor.copy(alpha = 0.55f),
                                                    start = Offset(x, bTop),
                                                    end = Offset(x, bBottom),
                                                    strokeWidth = 1.5f
                                                )
                                            }
                                            for (r in 0..rows) {
                                                val y = bTop + r * (bH / rows)
                                                drawLine(
                                                    color = secondaryColor.copy(alpha = 0.55f),
                                                    start = Offset(bLeft, y),
                                                    end = Offset(bRight, y),
                                                    strokeWidth = 1.5f
                                                )
                                            }
                                            drawRect(
                                                color = secondaryColor,
                                                topLeft = Offset(bLeft, bTop),
                                                size = Size(bW, bH),
                                                style = Stroke(width = 3f)
                                            )
                                        }

                                        for (arrow in detected.board.arrows) {
                                            val visual = detected.visuals[arrow.id] ?: continue
                                            val isFree = arrow.id in freeSet
                                            val strokeCol = if (isFree) accentColor else errorColor.copy(alpha = 0.65f)

                                            val poly = visual.polylineInBitmap
                                            if (poly.size >= 2) {
                                                for (i in 0 until poly.lastIndex) {
                                                    drawLine(
                                                        color = strokeCol,
                                                        start = Offset(poly[i].x * sx, poly[i].y * sy),
                                                        end = Offset(poly[i + 1].x * sx, poly[i + 1].y * sy),
                                                        strokeWidth = if (isFree) 5f else 2.5f
                                                    )
                                                }
                                            }

                                            val hx = visual.headCenterInBitmap.x * sx
                                            val hy = visual.headCenterInBitmap.y * sy

                                            if (showVectors) {
                                                drawCircle(
                                                    color = strokeCol,
                                                    radius = if (isFree) 5.5f else 3.5f,
                                                    center = Offset(hx, hy)
                                                )
                                            }

                                            if (showIds && (isFree || detected.board.arrows.size <= 35)) {
                                                val label = "${arrow.id}${arrow.direction.symbol}"
                                                idBgPaint.color = strokeCol.copy(alpha = 0.9f).toArgb()
                                                drawContext.canvas.nativeCanvas.drawRoundRect(
                                                    hx - 24f,
                                                    hy - 15f,
                                                    hx + 24f,
                                                    hy + 11f,
                                                    6f,
                                                    6f,
                                                    idBgPaint
                                                )
                                                idTextPaint.textSize = 18f
                                                idTextPaint.color = android.graphics.Color.BLACK
                                                drawContext.canvas.nativeCanvas.drawText(
                                                    label,
                                                    hx,
                                                    hy + 4f,
                                                    idTextPaint
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        GlassSurfaceCard(
                            accentColor = accentColor,
                            isDark = isDark,
                            cornerRadius = 20.dp
                        ) {
                            Text(
                                text = copy.debugOrderTitle,
                                style = MaterialTheme.typography.titleSmall
                            )
                            when (solveResult) {
                                is SolveResult.Solved -> {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        solveResult.orderedArrowIds.forEachIndexed { idx, id ->
                                            val arrow = detected?.board?.arrowById(id)
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (idx == 0) {
                                                    accentColor.copy(alpha = if (isDark) 0.25f else 0.18f)
                                                } else if (isDark) {
                                                    Color.White.copy(alpha = 0.08f)
                                                } else {
                                                    Color.White.copy(alpha = 0.72f)
                                                }
                                            ) {
                                                Text(
                                                    text = "#${idx + 1} A$id ${arrow?.direction?.symbol ?: ""}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (idx == 0) {
                                                        accentColor
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    },
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                                is SolveResult.NoSolution -> {
                                    Text(
                                        text = "${copy.debugNoSolutionNote}\n(${solveResult.reason})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                else -> {
                                    Text(
                                        text = session.lastStatusMessage ?: copy.debugEmptyTitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricBadge(
    label: String,
    value: String,
    accent: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .glassPanel(
                shape = RoundedCornerShape(16.dp),
                accentColor = accent,
                isDark = isDark,
                emphasis = 0.1f
            )
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = value, style = MaterialTheme.typography.titleMedium, color = accent)
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
