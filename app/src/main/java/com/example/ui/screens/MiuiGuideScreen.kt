package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.strings.AppCopy
import com.example.ui.theme.GlassAmbientBackdrop
import com.example.ui.theme.GlassIconOrb
import com.example.ui.theme.GlassSurfaceCard
import com.example.ui.theme.GlassTopBar

@Composable
fun MiuiGuideScreen(
    copy: AppCopy,
    onOpenAutostart: () -> Unit,
    onOpenPopupPerms: () -> Unit,
    onOpenBattery: () -> Unit,
    onBack: () -> Unit,
    isDark: Boolean = true,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    GlassAmbientBackdrop(accentColor = accentColor, isDark = isDark) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                GlassTopBar(
                    title = copy.miuiHeader,
                    subtitle = "Xiaomi / Redmi / POCO",
                    accentColor = accentColor,
                    isDark = isDark,
                    backContentDescription = copy.back,
                    backTestTag = "miui_back_button",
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
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = copy.miuiIntro,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    MiuiStepCard(
                        icon = Icons.Rounded.RocketLaunch,
                        title = copy.miuiStep1Title,
                        description = copy.miuiStep1Desc,
                        buttonLabel = copy.miuiStep1Btn,
                        testTag = "miui_autostart_button",
                        accentColor = accentColor,
                        isDark = isDark,
                        onClick = onOpenAutostart
                    )

                    MiuiStepCard(
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        title = copy.miuiStep2Title,
                        description = copy.miuiStep2Desc,
                        buttonLabel = copy.miuiStep2Btn,
                        testTag = "miui_popup_button",
                        accentColor = accentColor,
                        isDark = isDark,
                        onClick = onOpenPopupPerms
                    )

                    MiuiStepCard(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = copy.miuiStep3Title,
                        description = copy.miuiStep3Desc,
                        buttonLabel = copy.miuiStep3Btn,
                        testTag = "miui_battery_button",
                        accentColor = accentColor,
                        isDark = isDark,
                        onClick = onOpenBattery
                    )

                    GlassSurfaceCard(
                        accentColor = MaterialTheme.colorScheme.secondary,
                        isDark = isDark,
                        cornerRadius = 20.dp,
                        emphasis = 0.2f
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GlassIconOrb(
                                accentColor = MaterialTheme.colorScheme.secondary,
                                isDark = isDark,
                                sizeDp = 42.dp
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = copy.miuiStep4Title,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = copy.miuiStep4Title, style = MaterialTheme.typography.titleSmall)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = copy.miuiStep4Desc,
                                    style = MaterialTheme.typography.bodyMedium,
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

@Composable
private fun MiuiStepCard(
    icon: ImageVector,
    title: String,
    description: String,
    buttonLabel: String,
    testTag: String,
    accentColor: Color,
    isDark: Boolean,
    onClick: () -> Unit
) {
    GlassSurfaceCard(
        accentColor = accentColor,
        isDark = isDark,
        cornerRadius = 20.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassIconOrb(accentColor = accentColor, isDark = isDark, sizeDp = 42.dp) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(text = title, style = MaterialTheme.typography.titleMedium)
        }
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag(testTag),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = Color(0xFF041016)
            )
        ) {
            Icon(imageVector = icon, contentDescription = buttonLabel)
            Spacer(modifier = Modifier.width(8.dp))
            Text(buttonLabel)
        }
    }
}
