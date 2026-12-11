package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.AppLanguage
import com.example.data.AppSettings
import com.example.data.HighlightColorPreset
import com.example.data.HighlightMode
import com.example.ui.strings.AppCopy
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    copy: AppCopy,
    settings: AppSettings,
    onLanguageChange: (AppLanguage) -> Unit,
    onDefaultModeChange: (HighlightMode) -> Unit,
    onColorPresetChange: (HighlightColorPreset) -> Unit,
    onGlowChange: (Float) -> Unit,
    onScanIntervalChange: (Long) -> Unit,
    onShowStepNumbersChange: (Boolean) -> Unit,
    onShowBlockedOutlinesChange: (Boolean) -> Unit,
    onDarkThemeChange: (Boolean) -> Unit,
    onBack: () -> Unit
) {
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

                // Default Mode after Scan
                SettingsCard(title = copy.setDefaultScanMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.defaultHighlightMode == HighlightMode.SHOW_ALL_SAFE,
                                onClick = { onDefaultModeChange(HighlightMode.SHOW_ALL_SAFE) },
                                label = { Text(copy.modeShowAllSafe) },
                                modifier = Modifier.testTag("mode_safe_chip")
                            )
                            FilterChip(
                                selected = settings.defaultHighlightMode == HighlightMode.NEXT_MOVE,
                                onClick = { onDefaultModeChange(HighlightMode.NEXT_MOVE) },
                                label = { Text(copy.modeNextMove) },
                                modifier = Modifier.testTag("mode_next_chip")
                            )
                        }
                        FilterChip(
                            selected = settings.defaultHighlightMode == HighlightMode.FULL_SOLUTION,
                            onClick = { onDefaultModeChange(HighlightMode.FULL_SOLUTION) },
                            label = { Text(copy.modeFullSolution) },
                            modifier = Modifier.testTag("mode_full_chip")
                        )
                    }
                }

                // Highlight Color Palette
                SettingsCard(title = copy.setHighlightColor) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        HighlightColorPreset.entries.forEach { preset ->
                            val selected = settings.highlightColor == preset
                            val swatchColor = Color(preset.colorHex)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onColorPresetChange(preset) }
                                    .padding(6.dp)
                                    .testTag("color_preset_${preset.name.lowercase()}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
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
                                            modifier = Modifier.size(22.dp)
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

                // Glow & Scan Interval Sliders
                SettingsCard(title = copy.setGlowIntensity) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(copy.setScanInterval, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    text = String.format("%.1fs", settings.scanIntervalMs / 1000f),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.secondary
                                )
                            }
                            Slider(
                                value = settings.scanIntervalMs.toFloat(),
                                onValueChange = { onScanIntervalChange((it / 100f).roundToInt() * 100L) },
                                valueRange = 1000f..1500f,
                                steps = 4
                            )
                        }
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
                            label = copy.setShowStepNumbers,
                            checked = settings.showStepNumbers,
                            testTag = "toggle_step_numbers",
                            onCheckedChange = onShowStepNumbersChange
                        )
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

                Spacer(modifier = Modifier.height(12.dp))
            }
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
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
