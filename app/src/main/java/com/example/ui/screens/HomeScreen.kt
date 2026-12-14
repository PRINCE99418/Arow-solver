package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.autotap.BoardDifficultyRating
import com.example.autotap.TurboEtaEstimator
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.GuideSessionState
import com.example.data.SpeedrunStats
import com.example.ui.PermissionStatusUi
import com.example.ui.strings.AppCopy

@Composable
fun HomeScreen(
    copy: AppCopy,
    settings: AppSettings,
    speedrunStats: SpeedrunStats,
    permissions: PermissionStatusUi,
    session: GuideSessionState,
    onToggleLanguage: () -> Unit,
    onStartOrStopGuide: () -> Unit,
    onOpenGame: () -> Unit,
    onResetSpeedrunStats: () -> Unit,
    onGrantOverlay: () -> Unit,
    onGrantNotification: () -> Unit,
    onGrantAutoTap: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMiuiGuide: () -> Unit
) {
    val activeAccent = Color(settings.customHighlightColorArgb)
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val hexLabel = remember(settings.customHighlightColorArgb) {
        String.format("#%06X", (settings.customHighlightColorArgb and 0xFFFFFFL))
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background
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
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Flagship Brand Header Row with New Pro Logo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(15.dp))
                                .border(
                                    width = 1.5.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(activeAccent, secondaryGlow)
                                    ),
                                    shape = RoundedCornerShape(15.dp)
                                )
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_pro_logo_fg_1796991261734),
                                contentDescription = copy.appTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = copy.appTitle,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = activeAccent.copy(alpha = 0.14f),
                                border = BorderStroke(0.75.dp, activeAccent.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = copy.proVersionTag,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = activeAccent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    FilledTonalButton(
                        onClick = onToggleLanguage,
                        modifier = Modifier.testTag("home_language_toggle"),
                        shape = RoundedCornerShape(50)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Translate,
                            contentDescription = "Switch Language",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(if (settings.language == AppLanguage.HINGLISH) "Hinglish" else "EN")
                    }
                }

                // Hero Start Guide Card with dynamic custom-color aura
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = 1.2.dp,
                        color = if (session.isServiceRunning) {
                            activeAccent.copy(alpha = 0.72f)
                        } else {
                            MaterialTheme.colorScheme.outline
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawBehind {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            activeAccent.copy(alpha = if (session.isServiceRunning) 0.24f else 0.14f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.86f, size.height * 0.14f),
                                        radius = size.width * 0.75f
                                    )
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            secondaryGlow.copy(alpha = 0.11f),
                                            Color.Transparent
                                        ),
                                        center = Offset(size.width * 0.1f, size.height * 0.9f),
                                        radius = size.width * 0.6f
                                    )
                                )
                            }
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        val statusText = when {
                            session.isServiceRunning && session.isOverlayPaused -> copy.guidePausedStatus
                            session.isServiceRunning -> copy.guideActiveStatus
                            else -> copy.guideReadyStatus
                        }
                        val statusDotColor = when {
                            session.isServiceRunning && session.isOverlayPaused -> MaterialTheme.colorScheme.tertiary
                            session.isServiceRunning -> activeAccent
                            else -> MaterialTheme.colorScheme.secondary
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor)
                            )
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (session.isServiceRunning) {
                                    statusDotColor
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        Button(
                            onClick = onStartOrStopGuide,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                                .testTag("start_guide_button"),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (session.isServiceRunning) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                contentColor = if (session.isServiceRunning) {
                                    MaterialTheme.colorScheme.onError
                                } else {
                                    MaterialTheme.colorScheme.onPrimary
                                }
                            )
                        ) {
                            Icon(
                                imageVector = if (session.isServiceRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                contentDescription = if (session.isServiceRunning) copy.stopGuide else copy.startGuide,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (session.isServiceRunning) copy.stopGuide else copy.startGuide,
                                style = MaterialTheme.typography.titleLarge
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenGame,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_game_button"),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SportsEsports,
                                contentDescription = copy.openGame,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = copy.openGame,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Text(
                            text = copy.safeOfflineBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Quick 360-Degree Custom Overlay Color Bar
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable(onClick = onOpenSettings)
                        .testTag("home_color_wheel_card"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.42f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(activeAccent)
                                    .border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = copy.homeCustomizeColor,
                                    tint = Color.Black.copy(alpha = 0.8f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = copy.homeActiveColorLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = hexLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = copy.homeCustomizeColor,
                                style = MaterialTheme.typography.labelLarge,
                                color = activeAccent
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = activeAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Tool #4: Speedrun Telemetry & Live Board Difficulty Analyzer Card
                SpeedrunTelemetryCard(
                    stats = speedrunStats,
                    session = session,
                    isHinglish = settings.language == AppLanguage.HINGLISH,
                    accentColor = activeAccent,
                    onReset = onResetSpeedrunStats
                )

                // Permission Status Card
                Card(
                    shape = RoundedCornerShape(20.dp),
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
                            text = copy.statusCardTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        PermissionStatusRow(
                            label = copy.overlayPermLabel,
                            isReady = permissions.overlayGranted,
                            statusText = if (permissions.overlayGranted) copy.granted else copy.needed,
                            actionLabel = if (permissions.overlayGranted) null else copy.grantAction,
                            testTag = "fix_overlay_button",
                            onAction = onGrantOverlay
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            label = copy.capturePermLabel,
                            isReady = session.hasMediaProjectionToken,
                            statusText = if (session.hasMediaProjectionToken) copy.active else copy.needed,
                            actionLabel = if (session.hasMediaProjectionToken) null else copy.startGuide,
                            testTag = "fix_capture_button",
                            onAction = onStartOrStopGuide
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            label = copy.notifPermLabel,
                            isReady = permissions.notificationGranted,
                            statusText = if (permissions.notificationGranted) copy.granted else copy.needed,
                            actionLabel = if (permissions.notificationGranted) null else copy.grantAction,
                            testTag = "fix_notif_button",
                            onAction = onGrantNotification
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            label = copy.autoTapPermLabel,
                            isReady = permissions.autoTapServiceGranted,
                            statusText = if (permissions.autoTapServiceGranted) copy.active else copy.optionalOff,
                            actionLabel = if (permissions.autoTapServiceGranted) null else copy.grantAction,
                            testTag = "fix_autotap_button",
                            onAction = onGrantAutoTap
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        PermissionStatusRow(
                            label = copy.miuiPermLabel,
                            isReady = !permissions.isXiaomiDevice,
                            statusText = if (permissions.isXiaomiDevice) copy.needed else "MIUI",
                            actionLabel = copy.openGuideAction,
                            testTag = "open_miui_status_button",
                            onAction = onOpenMiuiGuide
                        )
                    }
                }

                // Quick Tools 2x2 Grid
                Text(
                    text = copy.quickToolsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolTileCard(
                        icon = Icons.Rounded.CropFree,
                        title = copy.calibrationTitle,
                        subtitle = copy.calibrationSub,
                        accentColor = secondaryGlow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("nav_calibration_card"),
                        onClick = onOpenCalibration
                    )
                    ToolTileCard(
                        icon = Icons.Rounded.BugReport,
                        title = copy.debugTitle,
                        subtitle = copy.debugSub,
                        accentColor = secondaryGlow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("nav_debug_card"),
                        onClick = onOpenDebug
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ToolTileCard(
                        icon = Icons.Rounded.Settings,
                        title = copy.settingsTitle,
                        subtitle = copy.settingsSub,
                        accentColor = activeAccent,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("nav_settings_card"),
                        onClick = onOpenSettings
                    )
                    ToolTileCard(
                        icon = Icons.Rounded.Smartphone,
                        title = copy.miuiTitle,
                        subtitle = copy.miuiSub,
                        accentColor = secondaryGlow,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("nav_miui_card"),
                        onClick = onOpenMiuiGuide
                    )
                }

                // Short How to Use Card
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = copy.howToUseTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        copy.howToSteps.forEach { (stepTitle, stepDesc) ->
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = stepTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = stepDesc,
                                    style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun PermissionStatusRow(
    label: String,
    isReady: Boolean,
    statusText: String,
    actionLabel: String?,
    testTag: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isReady) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                contentDescription = statusText,
                tint = if (isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(20.dp)
            )
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary
                )
            }
        }

        if (actionLabel != null) {
            TextButton(
                onClick = onAction,
                modifier = Modifier.testTag(testTag)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ToolTileCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.14f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SpeedrunTelemetryCard(
    stats: SpeedrunStats,
    session: GuideSessionState,
    isHinglish: Boolean,
    accentColor: Color,
    onReset: () -> Unit
) {
    val liveReport = remember(session.lastDetectedBoard, session.lastSolveResult) {
        val board = session.lastDetectedBoard
        val sol = session.lastSolveResult
        if (board != null && sol != null && board.board.arrows.isNotEmpty()) {
            TurboEtaEstimator.analyzeBoard(board, sol)
        } else {
            null
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_speedrun_telemetry_card"),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.16f),
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Speed,
                                contentDescription = "Speedrun Telemetry",
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = if (isHinglish) "Speedrun & Board Analyzer" else "Speedrun & Board Analyzer",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isHinglish) "Ultra Turbo Personal Records" else "Ultra Turbo Personal Records",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (stats.levelsCleared > 0) {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("reset_speedrun_stats_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reset Stats",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isHinglish) "Reset" else "Reset",
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TelemetryMetricPill(
                    label = if (isHinglish) "Levels" else "Levels",
                    value = stats.levelsCleared.toString(),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = if (isHinglish) "Best Time" else "Best PB",
                    value = TurboEtaEstimator.formatDurationPrecise(stats.bestClearTimeMs),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = if (isHinglish) "Peak Pace" else "Peak/sec",
                    value = if (stats.peakArrowsPerSec > 0f) {
                        String.format("%.1f/s", stats.peakArrowsPerSec)
                    } else {
                        "--"
                    },
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
                TelemetryMetricPill(
                    label = if (isHinglish) "Arrows" else "Arrows",
                    value = stats.totalArrowsCleared.toString(),
                    accent = accentColor,
                    modifier = Modifier.weight(1f)
                )
            }

            if (liveReport != null) {
                val estMs = TurboEtaEstimator.estimateRemainingMs(
                    remainingArrows = liveReport.totalArrows,
                    remainingWaves = liveReport.waveDepth,
                    isUltraTurbo = true
                )
                val badgeColor = when (liveReport.rating) {
                    BoardDifficultyRating.EASY -> Color(0xFF22C55E)
                    BoardDifficultyRating.MEDIUM -> Color(0xFF38BDF8)
                    BoardDifficultyRating.HARD -> Color(0xFFF59E0B)
                    BoardDifficultyRating.INSANE -> Color(0xFFEF4444)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = badgeColor.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${liveReport.rating.labelEn}  |  ${liveReport.waveDepth} Waves  |  Key +${liveReport.maxUnblockImpact}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = badgeColor
                        )
                        Text(
                            text = "ETA ${TurboEtaEstimator.formatEtaCompact(estMs)}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryMetricPill(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                ),
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
