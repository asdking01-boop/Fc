package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.CameraMode
import com.example.data.ControlSize
import com.example.data.Difficulty
import com.example.data.GraphicsQuality
import com.example.data.TargetFps
import com.example.i18n.AppLanguage
import com.example.i18n.KrasStrings
import com.example.ui.MainUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelocityCyan
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsProfileScreen(
    state: MainUiState,
    strings: KrasStrings,
    onLanguageSelected: (AppLanguage) -> Unit,
    onGraphicsSelected: (GraphicsQuality) -> Unit,
    onFpsSelected: (TargetFps) -> Unit,
    onDifficultySelected: (Difficulty) -> Unit,
    onCameraSelected: (CameraMode) -> Unit,
    onJoystickSizeSelected: (ControlSize) -> Unit,
    onButtonSizeSelected: (ControlSize) -> Unit,
    onJoystickOffsetChanged: (Float, Float) -> Unit,
    onButtonsOffsetChanged: (Float, Float) -> Unit,
    onResetControlPositions: () -> Unit,
    onSfxToggled: (Boolean) -> Unit,
    onCommentaryToggled: (Boolean) -> Unit,
    onMusicToggled: (Boolean) -> Unit,
    onClubNameSaved: (String) -> Unit
) {
    val s = state.settings
    val curLang = if (s.languageCode == "ar") AppLanguage.AR else AppLanguage.EN
    val curGfx = runCatching { GraphicsQuality.valueOf(s.graphicsQuality) }.getOrDefault(GraphicsQuality.HIGH)
    val curFps = runCatching { TargetFps.valueOf(s.targetFps) }.getOrDefault(TargetFps.FPS_60)
    val curDiff = runCatching { Difficulty.valueOf(s.difficulty) }.getOrDefault(Difficulty.PROFESSIONAL)
    val curCam = runCatching { CameraMode.valueOf(s.cameraMode) }.getOrDefault(CameraMode.BROADCAST)
    val curJoy = runCatching { ControlSize.valueOf(s.joystickSize) }.getOrDefault(ControlSize.MEDIUM)
    val curBtn = runCatching { ControlSize.valueOf(s.buttonSize) }.getOrDefault(ControlSize.MEDIUM)

    var clubNameDraft by remember(state.profile.clubName) { mutableStateOf(state.profile.clubName) }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Left Column: Language, Graphics, FPS, Difficulty, Camera
        GlassCard(modifier = Modifier.weight(0.54f).fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.settingsTitle, style = MaterialTheme.typography.headlineMedium, color = ElectricEmerald)

                // Language switcher (English / Arabic RTL)
                Text(strings.languageLabel, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        FilterChip(
                            selected = curLang == lang,
                            onClick = { onLanguageSelected(lang) },
                            label = { Text(lang.displayName) },
                            modifier = Modifier.testTag("lang_${lang.code}")
                        )
                    }
                }

                // Graphics Quality (Low / Medium / High / Ultra)
                Text(strings.graphicsQuality, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        GraphicsQuality.LOW to strings.low,
                        GraphicsQuality.MEDIUM to strings.medium,
                        GraphicsQuality.HIGH to strings.high,
                        GraphicsQuality.ULTRA to strings.ultra
                    ).forEach { (q, lbl) ->
                        FilterChip(selected = curGfx == q, onClick = { onGraphicsSelected(q) }, label = { Text(lbl) })
                    }
                }

                // Target FPS (30 / 60 / 90 / 120)
                Text(strings.targetFps, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TargetFps.entries.forEach { f ->
                        FilterChip(selected = curFps == f, onClick = { onFpsSelected(f) }, label = { Text("${f.fps} FPS") })
                    }
                }

                // AI Difficulty (5 levels)
                Text(strings.aiDifficulty, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        Difficulty.BEGINNER to strings.beginner,
                        Difficulty.AMATEUR to strings.amateur,
                        Difficulty.PROFESSIONAL to strings.professional,
                        Difficulty.WORLD_CLASS to strings.worldClass,
                        Difficulty.LEGENDARY to strings.legendary
                    ).forEach { (d, lbl) ->
                        FilterChip(selected = curDiff == d, onClick = { onDifficultySelected(d) }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                    }
                }

                // Match Camera Angle (5 angles incl. Broadcast & End-to-End)
                Text(strings.cameraAngle, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        CameraMode.BROADCAST to strings.broadcast,
                        CameraMode.TELE to strings.tele,
                        CameraMode.DYNAMIC to strings.dynamicCam,
                        CameraMode.PRO_CAM to strings.proCam,
                        CameraMode.END_TO_END to strings.endToEndCam
                    ).forEach { (c, lbl) ->
                        FilterChip(selected = curCam == c, onClick = { onCameraSelected(c) }, label = { Text(lbl, style = MaterialTheme.typography.labelSmall) })
                    }
                }
            }
        }

        // Right Column: Club Profile, Controls Sizing & Customizable Positions, Audio & Bluetooth Controller
        GlassCard(accentBorder = VelocityCyan, modifier = Modifier.weight(0.46f).fillMaxHeight()) {
            Column(
                modifier = Modifier
                    .padding(14.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.clubProfile, style = MaterialTheme.typography.titleMedium, color = ChampionshipGold)

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clubNameDraft,
                        onValueChange = { clubNameDraft = it.take(18) },
                        label = { Text(strings.clubName) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    PrimaryActionButton(
                        text = strings.saveName,
                        onClick = { onClubNameSaved(clubNameDraft) },
                        testTag = "save_club_name_btn"
                    )
                }

                // Controls Size Customization
                Text(strings.joystickSize, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ControlSize.SMALL to strings.small, ControlSize.MEDIUM to strings.medium, ControlSize.LARGE to strings.large).forEach { (sz, lbl) ->
                        FilterChip(selected = curJoy == sz, onClick = { onJoystickSizeSelected(sz) }, label = { Text(lbl) })
                    }
                }

                Text(strings.buttonScale, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ControlSize.SMALL to strings.small, ControlSize.MEDIUM to strings.medium, ControlSize.LARGE to strings.large).forEach { (sz, lbl) ->
                        FilterChip(selected = curBtn == sz, onClick = { onButtonSizeSelected(sz) }, label = { Text(lbl) })
                    }
                }

                // Customizable Control Positions (Joystick always on Left, Action Buttons always on Right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.controlPositions, style = MaterialTheme.typography.labelLarge, color = VelocityCyan)
                    OutlinedButton(
                        onClick = onResetControlPositions,
                        modifier = Modifier.height(34.dp).testTag("reset_control_positions_btn")
                    ) {
                        Icon(Icons.Filled.RestartAlt, contentDescription = strings.resetPositions)
                        Text(strings.resetPositions, style = MaterialTheme.typography.labelSmall)
                    }
                }

                Text(
                    "${strings.joystickPosition}: X ${s.joystickOffsetX.roundToInt()}dp / Y ${s.joystickOffsetY.roundToInt()}dp",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = s.joystickOffsetX,
                        onValueChange = { onJoystickOffsetChanged(it, s.joystickOffsetY) },
                        valueRange = -24f..54f,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = s.joystickOffsetY,
                        onValueChange = { onJoystickOffsetChanged(s.joystickOffsetX, it) },
                        valueRange = -52f..18f,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    "${strings.buttonsPosition}: X ${s.buttonsOffsetX.roundToInt()}dp / Y ${s.buttonsOffsetY.roundToInt()}dp",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        value = s.buttonsOffsetX,
                        onValueChange = { onButtonsOffsetChanged(it, s.buttonsOffsetY) },
                        valueRange = -54f..24f,
                        modifier = Modifier.weight(1f)
                    )
                    Slider(
                        value = s.buttonsOffsetY,
                        onValueChange = { onButtonsOffsetChanged(s.buttonsOffsetX, it) },
                        valueRange = -52f..18f,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Audio toggles
                ToggleRow(strings.soundEffects, s.sfxEnabled, onSfxToggled)
                ToggleRow(strings.stadiumCommentary, s.commentaryEnabled, onCommentaryToggled)
                ToggleRow(strings.menuMusic, s.menuMusicEnabled, onMusicToggled)

                // Bluetooth Gamepad Indicator
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsEsports,
                        contentDescription = strings.controllerStatus,
                        tint = if (state.gamepadConnected) ElectricEmerald else TextSecondary
                    )
                    Column {
                        Text(strings.controllerStatus, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                        Text(
                            text = if (state.gamepadConnected) strings.controllerConnected else strings.controllerNotConnected,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.gamepadConnected) ElectricEmerald else TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
