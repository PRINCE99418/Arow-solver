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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Full-bleed luminous optical backdrop that gives translucent frosted-glass cards
 * and floating glass top bars real depth to refract.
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
                Color(0xFF070C18),
                Color(0xFF0B1224),
                Color(0xFF070B14)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFFEEF4FC),
                Color(0xFFF6F9FE),
                Color(0xFFE7EFFA)
            )
        )
    }

    val cyanGlow = if (isDark) Color(0xFF38BDF8) else Color(0xFF0EA5E9)
    val violetGlow = if (isDark) Color(0xFF6366F1) else Color(0xFF818CF8)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush)
            .drawBehind {
                val w = size.width
                val h = size.height
                // Top-right active neon refraction orb (behind glass top bar!)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark) 0.28f else 0.18f),
                            accentColor.copy(alpha = if (isDark) 0.08f else 0.04f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.88f, h * 0.06f),
                        radius = w * 0.78f
                    )
                )
                // Upper-left electric cyan refraction orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            cyanGlow.copy(alpha = if (isDark) 0.22f else 0.16f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.08f, h * 0.22f),
                        radius = w * 0.70f
                    )
                )
                // Mid-right deep violet glass depth orb
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            violetGlow.copy(alpha = if (isDark) 0.18f else 0.11f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.92f, h * 0.56f),
                        radius = w * 0.66f
                    )
                )
                // Bottom-left neon anchor glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(w * 0.14f, h * 0.90f),
                        radius = w * 0.64f
                    )
                )
            },
        content = content
    )
}

/**
 * Reusable frosted-glass card surface modifier with diagonal specular sheen and hairline
 * white-to-accent glass rim border.
 */
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(22.dp),
    accentColor: Color,
    isDark: Boolean,
    emphasis: Float = 0.0f
): Modifier {
    val fillBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.115f + 0.03f * emphasis),
                Color(0xFF131E33).copy(alpha = 0.56f),
                Color(0xFF0A1222).copy(alpha = 0.66f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.80f),
                Color(0xFFF1F5FC).copy(alpha = 0.64f),
                Color.White.copy(alpha = 0.72f)
            )
        )
    }

    val rimBrush = if (isDark) {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f + 0.12f * emphasis),
                accentColor.copy(alpha = 0.30f + 0.25f * emphasis),
                Color.White.copy(alpha = 0.10f),
                accentColor.copy(alpha = 0.38f + 0.24f * emphasis)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.95f),
                accentColor.copy(alpha = 0.30f + 0.22f * emphasis),
                Color.White.copy(alpha = 0.65f),
                accentColor.copy(alpha = 0.28f + 0.20f * emphasis)
            )
        )
    }

    return this
        .clip(shape)
        .background(fillBrush)
        .border(width = 1.1.dp, brush = rimBrush, shape = shape)
        .drawBehind {
            // Subtle upper-left specular studio light wash inside the glass panel
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (isDark) 0.10f else 0.35f),
                        Color.Transparent
                    ),
                    start = Offset.Zero,
                    end = Offset(size.width * 0.65f, size.height * 0.42f)
                )
            )
        }
}

/**
 * Floating Premium Frosted-Glass Top Bar for secondary screens ("upr bhi glassmorphism karo").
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
    val barShape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .glassPanel(shape = barShape, accentColor = accentColor, isDark = isDark, emphasis = 0.35f)
            .padding(horizontal = 6.dp, vertical = 4.dp),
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
                        if (isDark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.60f)
                    )
                    .testTag(backTestTag)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = backContentDescription,
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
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
    cornerRadius: Dp = 22.dp,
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
        color = if (isDark) accentColor.copy(alpha = 0.16f) else accentColor.copy(alpha = 0.12f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = if (isDark) 0.42f else 0.85f),
                    accentColor.copy(alpha = 0.58f)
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
    sizeDp: Dp = 40.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = Modifier
            .size(sizeDp)
            .clip(RoundedCornerShape(13.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isDark) 0.28f else 0.20f),
                        Color.White.copy(alpha = if (isDark) 0.06f else 0.50f)
                    )
                )
            )
            .border(
                width = 1.dp,
                color = accentColor.copy(alpha = 0.48f),
                shape = RoundedCornerShape(13.dp)
            ),
        contentAlignment = Alignment.Center,
        content = content
    )
}
