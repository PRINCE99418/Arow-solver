package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppLanguage
import com.example.ui.strings.AppCopy
import com.example.ui.theme.GlassAmbientBackdrop
import com.example.ui.theme.GlassIconOrb
import com.example.ui.theme.GlassPillSurface
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.glassPanel

@Composable
fun OnboardingScreen(
    copy: AppCopy,
    language: AppLanguage,
    onToggleLanguage: () -> Unit,
    onContinue: () -> Unit,
    isDark: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    GlassAmbientBackdrop(accentColor = accentColor, isDark = isDark) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent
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
                    // Floating frosted-glass top header bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glassPanel(
                                shape = RoundedCornerShape(22.dp),
                                accentColor = accentColor,
                                isDark = isDark,
                                emphasis = 0.35f
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_glass_neon_icon_1798040647571),
                                contentDescription = copy.appTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.45f),
                                        RoundedCornerShape(10.dp)
                                    )
                            )
                            Text(
                                text = copy.appTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Surface(
                            onClick = onToggleLanguage,
                            shape = RoundedCornerShape(50),
                            color = if (isDark) Color.White.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.68f),
                            border = BorderStroke(
                                1.dp,
                                accentColor.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.testTag("onboarding_language_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Translate,
                                    contentDescription = "Switch Language",
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (language == AppLanguage.HINGLISH) "Hinglish" else "English",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    // Glass-framed Hero banner
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(182.dp)
                            .glassPanel(
                                shape = RoundedCornerShape(24.dp),
                                accentColor = accentColor,
                                isDark = isDark,
                                emphasis = 0.35f
                            )
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_guide_hero_1796979575435),
                            contentDescription = "Arrow Guide visual guidance preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            Color(0xFF070C18).copy(alpha = 0.88f)
                                        )
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(16.dp)
                        ) {
                            GlassPillSurface(accentColor = accentColor, isDark = true) {
                                Text(
                                    text = copy.safeOfflineBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = copy.onboardingTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }

                    Text(
                        text = copy.onboardingSubtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    PermissionInfoRow(
                        icon = Icons.Rounded.Layers,
                        title = copy.permOverlayTitle,
                        description = copy.permOverlayDesc,
                        accentColor = accentColor,
                        isDark = isDark
                    )

                    PermissionInfoRow(
                        icon = Icons.Rounded.ScreenshotMonitor,
                        title = copy.permCaptureTitle,
                        description = copy.permCaptureDesc,
                        accentColor = accentColor,
                        isDark = isDark
                    )

                    PermissionInfoRow(
                        icon = Icons.Rounded.NotificationsActive,
                        title = copy.permNotifTitle,
                        description = copy.permNotifDesc,
                        accentColor = accentColor,
                        isDark = isDark
                    )

                    GlassSurfaceCard(
                        accentColor = accentColor,
                        isDark = isDark,
                        cornerRadius = 20.dp,
                        emphasis = 0.3f
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassIconOrb(accentColor = accentColor, isDark = isDark, sizeDp = 40.dp) {
                                Icon(
                                    imageVector = Icons.Rounded.VerifiedUser,
                                    contentDescription = "Safe Guidance Guarantee",
                                    tint = accentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = copy.safePromise,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Button(
                        onClick = onContinue,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("onboarding_continue_button"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color(0xFF041016)
                        )
                    ) {
                        Text(
                            text = copy.onboardingContinue,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun PermissionInfoRow(
    icon: ImageVector,
    title: String,
    description: String,
    accentColor: Color,
    isDark: Boolean
) {
    GlassSurfaceCard(
        accentColor = accentColor,
        isDark = isDark,
        cornerRadius = 20.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            GlassIconOrb(
                accentColor = MaterialTheme.colorScheme.secondary,
                isDark = isDark,
                sizeDp = 44.dp
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
