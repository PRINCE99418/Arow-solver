package com.example.ui.screens

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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

/**
 * Strictly a diagnostic capture inspector (NOT a game).
 * Renders the latest live MediaProjection screenshot with detected grid lines,
 * arrow IDs, head markers, directional symbols, and solver order overlaid on top.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DebugViewScreen(
    copy: AppCopy,
    session: GuideSessionState,
    onBack: () -> Unit
) {
    var showGrid by remember { mutableStateOf(true) }
    var showIds by remember { mutableStateOf(true) }
    var showVectors by remember { mutableStateOf(true) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(copy.debugHeader, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("debug_back_button")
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
            val bitmap = session.lastCapturedBitmap
            val detected = session.lastDetectedBoard
            val solveResult = session.lastSolveResult

            if (bitmap == null) {
                // Clean diagnostic empty state — never fakes a game board.
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 520.dp)
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.size(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.FindInPage,
                                contentDescription = copy.debugEmptyTitle,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = copy.debugEmptyTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = copy.debugEmptyDesc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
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
                    // Layer visibility chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = showGrid,
                            onClick = { showGrid = !showGrid },
                            label = { Text(copy.debugShowGrid) },
                            modifier = Modifier.testTag("debug_toggle_grid")
                        )
                        FilterChip(
                            selected = showIds,
                            onClick = { showIds = !showIds },
                            label = { Text(copy.debugShowIds) },
                            modifier = Modifier.testTag("debug_toggle_ids")
                        )
                        FilterChip(
                            selected = showVectors,
                            onClick = { showVectors = !showVectors },
                            label = { Text(copy.debugShowVectors) },
                            modifier = Modifier.testTag("debug_toggle_vectors")
                        )
                    }

                    // Diagnostic metrics strip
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
                            modifier = Modifier.weight(1f)
                        )
                        MetricBadge(
                            label = copy.debugFreeNow,
                            value = "$freeCount",
                            accent = primaryColor,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBadge(
                            label = copy.debugBlockedNow,
                            value = "$blockedCount",
                            accent = errorColor,
                            modifier = Modifier.weight(1f)
                        )
                        MetricBadge(
                            label = copy.debugScanTime,
                            value = "${session.lastScanDurationMs}ms",
                            accent = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Captured frame with diagnostic vector overlay
                    val frameAspect = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f))
                        .coerceIn(0.40f, 1.5f)

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.Black),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(frameAspect)
                                .clip(RoundedCornerShape(18.dp))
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
                                        val strokeCol = if (isFree) primaryColor else errorColor.copy(alpha = 0.65f)

                                        // Trace arrow along its exact detected spine instead of overlapping boxes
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

                    // Solver Order Breakdown Card
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceVariant
                                                }
                                            ) {
                                                Text(
                                                    text = "#${idx + 1} A$id ${arrow?.direction?.symbol ?: ""}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (idx == 0) {
                                                        MaterialTheme.colorScheme.primary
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
                    }

                    Spacer(modifier = Modifier.height(12.dp))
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
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
}
