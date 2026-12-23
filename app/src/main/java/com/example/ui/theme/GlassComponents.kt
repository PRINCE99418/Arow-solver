package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val LiquidCyan = Color(0xFF38D0FF)
private val LiquidViolet = Color(0xFFA78BFA)

/**
 * Full-bleed luminous optical backdrop with vivid chromatic pools so translucent
 * Liquid Glass cards, pills, and floating top bars visibly refract color and depth.
 */
@Composable
fun GlassAmbientBackdrop(
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val baseBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF050A16),
                Color(0xFF0A1429),
                Color(0xFF060C18)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFE5EFFD),
                Color(0xFFF3F8FF),
                Color(0xFFDFEBFC)
            )
        )
    }

    val cyanPool = if (isDark) LiquidCyan else Color(0xFF0EA5E9)
    val violetPool = if (isDark) LiquidViolet else Color(0xFF8B5CF6)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush)
            .drawBehind {
                val w = size.width
                val h = size.height
                // Top-right chromatic accent pool behind the floating Liquid Glass top bar
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark) 0.36f else 0.24f),
                            accentColor.copy(alpha = if (isDark) 0.11f else 0.06f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.86f, h * 0.05f),
                        radius = w * 0.82f
                    )
                )
                // Upper-left electric cyan refraction pool
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            cyanPool.copy(alpha = if (isDark) 0.30f else 0.22f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.06f, h * 0.20f),
                        radius = w * 0.72f
                    )
                )
                // Center-right liquid violet lens depth pool
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            violetPool.copy(alpha = if (isDark) 0.26f else 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.94f, h * 0.54f),
                        radius = w * 0.70f
                    )
                )
                // Bottom-left anchor refraction pool
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                            cyanPool.copy(alpha = if (isDark) 0.08f else 0.05f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.14f, h * 0.88f),
                        radius = w * 0.68f
                    )
                )
            },
        content = content
    )
}

/**
 * Optical Liquid Glass surface modifier (iOS 26 / VisionOS style):
 * - Crystal-clear low-opacity translucent body
 * - Curved upper liquid meniscus dome sheen + crisp inner top edge catchlight
 * - Soft bottom caustic refraction pool
 * - Chromatic iridescent white/cyan/violet/accent Fresnel rim border
 */
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(26.dp),
    accentColor: Color,
    isDark: Boolean,
    emphasis: Float = 0.0f
): Modifier {
    val fillBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.135f + 0.03f * emphasis),
                Color(0xFF121E38).copy(alpha = 0.42f),
                Color(0xFF0A1326).copy(alpha = 0.54f)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.76f),
                Color(0xFFF0F6FF).copy(alpha = 0.46f),
                Color.White.copy(alpha = 0.62f)
            )
        )
    }

    val rimBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.66f + 0.12f * emphasis),
                LiquidCyan.copy(alpha = 0.42f + 0.20f * emphasis),
                LiquidViolet.copy(alpha = 0.34f + 0.16f * emphasis),
                accentColor.copy(alpha = 0.48f + 0.22f * emphasis),
                Color.White.copy(alpha = 0.52f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.98f),
                LiquidCyan.copy(alpha = 0.42f + 0.18f * emphasis),
                LiquidViolet.copy(alpha = 0.28f + 0.14f * emphasis),
                accentColor.copy(alpha = 0.40f + 0.18f * emphasis),
                Color.White.copy(alpha = 0.92f)
            )
        )
    }

    return this
        .clip(shape)
        .background(fillBrush)
        .drawBehind {
            val w = size.width
            val h = size.height
            if (w <= 2f || h <= 2f) return@drawBehind

            // Curved upper liquid meniscus dome sheen
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.20f else 0.64f),
                        Color(0xFFE0F7FF).copy(alpha = if (isDark) 0.06f else 0.22f),
                        Color.Transparent
                    ),
                    startY = -h * 0.26f,
                    endY = h * 0.44f
                ),
                topLeft = Offset(-w * 0.12f, -h * 0.34f),
                size = Size(w * 1.24f, h * 0.78f)
            )

            // Bottom caustic refraction exit pool
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.10f else 0.32f),
                        accentColor.copy(alpha = if (isDark) 0.14f else 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 1.06f),
                    radius = w * 0.58f
                )
            )

            // Crisp top specular liquid catchlight hairline
            val inset = (w * 0.08f).coerceAtMost(28.dp.toPx())
            if (w > inset * 2.2f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = if (isDark) 0.68f else 0.95f),
                            LiquidCyan.copy(alpha = if (isDark) 0.38f else 0.45f),
                            Color.Transparent
                        ),
                        startX = inset,
                        endX = w - inset
                    ),
                    start = Offset(inset, 1.4.dp.toPx()),
                    end = Offset(w - inset, 1.4.dp.toPx()),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
        }
        .border(width = 1.25.dp, brush = rimBrush, shape = shape)
}

/**
 * Floating Liquid Glass Top Bar for secondary screens.
 */
@Composable
fun GlassTopBar(
    title: String,
    subtitle: String? = null,
    accentColor: Color,
    isDark: Boolean,
    backContentDescription: String,
    backTestTag: String,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    val barShape = RoundedCornerShape(28.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassPanel(shape = barShape, accentColor = accentColor, isDark = isDark, emphasis = 0.45f)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDark) {
                                listOf(Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f))
                            } else {
                                listOf(Color.White.copy(alpha = 0.88f), Color.White.copy(alpha = 0.46f))
                            }
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDark) 0.58f else 0.95f),
                                LiquidCyan.copy(alpha = 0.42f),
                                accentColor.copy(alpha = 0.42f)
                            )
                        ),
                        shape = CircleShape
                    )
                    .testTag(backTestTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = backContentDescription,
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun GlassSurfaceCard(
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 26.dp,
    emphasis: Float = 0f,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glassPanel(shape = shape, accentColor = accentColor, isDark = isDark, emphasis = emphasis)
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
fun GlassPillSurface(
    accentColor: Color,
    isDark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = if (isDark) accentColor.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.56f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.65f else 0.96f),
                    LiquidCyan.copy(alpha = 0.52f),
                    accentColor.copy(alpha = 0.62f)
                )
            )
        ),
        content = content
    )
}

@Composable
fun GlassIconOrb(
    accentColor: Color,
    isDark: Boolean,
    sizeDp: Dp = 42.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.24f else 0.85f),
                        accentColor.copy(alpha = if (isDark) 0.22f else 0.16f),
                        LiquidViolet.copy(alpha = if (isDark) 0.10f else 0.06f)
                    )
                )
            )
            .border(
                width = 1.1.dp,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.72f else 0.96f),
                        LiquidCyan.copy(alpha = 0.52f),
                        accentColor.copy(alpha = 0.58f)
                    )
                ),
                shape = shape
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}
