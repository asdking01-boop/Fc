package com.example.ui.match

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ControlSize
import com.example.engine.ControlInput
import com.example.engine.MatchHudState
import com.example.engine.RadarDot
import com.example.i18n.KrasStrings
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelocityCyan
import kotlin.math.hypot

/**
 * Broadcast-style top-left live scoreboard pill with team colors, score, match clock, red cards, camera cycle & pause.
 */
@Composable
fun BroadcastScoreboard(
    hud: MatchHudState,
    strings: KrasStrings,
    onCycleCamera: () -> Unit,
    onPause: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(ObsidianBg.copy(alpha = 0.84f))
                .border(1.dp, GlassBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Clock pill
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ElectricEmerald)
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                val clockText = if (hud.isPenaltyMode) {
                    "${strings.penaltyRound} ${hud.penaltyRound}"
                } else if (hud.isTrainingMode) {
                    "DRILL"
                } else {
                    "${if (hud.half == 1) strings.firstHalf else strings.secondHalf} ${hud.matchMinute}'"
                }
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                    color = ObsidianBg
                )
            }

            // Home club
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(hud.homePrimaryHex)))
            Text(hud.homeShortCode, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            if (hud.homeRedCards > 0) {
                Box(Modifier.size(width = 6.dp, height = 10.dp).background(CrimsonRed))
            }

            // Score
            Text(
                text = "${hud.homeScore} - ${hud.awayScore}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black),
                color = ChampionshipGold
            )

            // Away club
            if (hud.awayRedCards > 0) {
                Box(Modifier.size(width = 6.dp, height = 10.dp).background(CrimsonRed))
            }
            Text(hud.awayShortCode, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            Box(Modifier.size(10.dp).clip(CircleShape).background(Color(hud.awayPrimaryHex)))

            // Live FPS badge
            Text(
                text = "${hud.fpsDisplay} FPS",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // Camera Angle cycle button
        IconButton(
            onClick = onCycleCamera,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(ObsidianBg.copy(alpha = 0.78f))
                .border(1.dp, GlassBorder, CircleShape)
                .testTag("cycle_camera_btn")
        ) {
            Icon(Icons.Filled.Videocam, contentDescription = strings.cameraAngle, tint = VelocityCyan)
        }

        // Pause button
        IconButton(
            onClick = onPause,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(ObsidianBg.copy(alpha = 0.78f))
                .border(1.dp, GlassBorder, CircleShape)
                .testTag("pause_match_btn")
        ) {
            Icon(Icons.Filled.Pause, contentDescription = strings.pauseMatch, tint = TextPrimary)
        }
    }
}

/**
 * Smooth 360-degree multi-touch Virtual Joystick for left-hand movement control.
 */
@Composable
fun VirtualJoystick(
    controlInput: ControlInput,
    controlSize: ControlSize,
    modifier: Modifier = Modifier
) {
    val diameter: Dp = (132f * controlSize.scale).dp
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    var active by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(diameter)
            .testTag("virtual_joystick")
            .pointerInput(controlInput) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    active = true
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxRadius = size.width * 0.38f

                    fun updateFromPos(pos: Offset) {
                        val dx = pos.x - center.x
                        val dy = pos.y - center.y
                        val dist = hypot(dx, dy)
                        val clampedDist = dist.coerceAtMost(maxRadius)
                        val angleX = if (dist > 0.01f) dx / dist else 0f
                        val angleY = if (dist > 0.01f) dy / dist else 0f
                        knobOffset = Offset(angleX * clampedDist, angleY * clampedDist)
                        val normMag = (clampedDist / maxRadius).coerceIn(0f, 1f)
                        controlInput.moveX = angleX * normMag
                        controlInput.moveZ = angleY * normMag
                    }

                    updateFromPos(down.position)
                    down.consume()

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        updateFromPos(change.position)
                        change.consume()
                    }
                    active = false
                    knobOffset = Offset.Zero
                    controlInput.moveX = 0f
                    controlInput.moveZ = 0f
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2f, size.height / 2f)
            val outerR = size.minDimension * 0.46f
            // Outer glass ring
            drawCircle(
                color = ObsidianBg.copy(alpha = if (active) 0.56f else 0.36f),
                radius = outerR,
                center = c
            )
            drawCircle(
                color = if (active) ElectricEmerald.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.32f),
                radius = outerR,
                center = c,
                style = Stroke(width = 3f)
            )
            // Directional cross-ticks
            val tick = outerR * 0.78f
            val tickColor = Color.White.copy(alpha = 0.25f)
            drawCircle(tickColor, 3f, c + Offset(tick, 0f))
            drawCircle(tickColor, 3f, c + Offset(-tick, 0f))
            drawCircle(tickColor, 3f, c + Offset(0f, tick))
            drawCircle(tickColor, 3f, c + Offset(0f, -tick))

            // Movable thumb knob
            val knobCenter = c + knobOffset
            drawCircle(
                color = if (active) ElectricEmerald.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.65f),
                radius = outerR * 0.38f,
                center = knobCenter
            )
            drawCircle(
                color = ObsidianBg.copy(alpha = 0.5f),
                radius = outerR * 0.16f,
                center = knobCenter
            )
        }
    }
}

/**
 * Right-side radial mobile football buttons that automatically switch between Attacking and Defending modes!
 */
@Composable
fun ActionButtonsCluster(
    isAttacking: Boolean,
    controlInput: ControlInput,
    powerCharge: Float,
    buttonSize: ControlSize,
    strings: KrasStrings,
    modifier: Modifier = Modifier
) {
    val scale = buttonSize.scale
    val primarySize = (64f * scale).dp
    val secondarySize = (54f * scale).dp

    Box(
        modifier = modifier.size((210f * scale).dp),
        contentAlignment = Alignment.BottomEnd
    ) {
        if (isAttacking) {
            // Top-right: SPRINT & SKILL (Hold to sprint, quick tap triggers skill burst!)
            HoldActionCircle(
                label = strings.btnSprintSkill,
                size = secondarySize,
                accent = VelocityCyan,
                testTag = "btn_sprint_skill",
                onDown = {
                    controlInput.sprintHeld = true
                    controlInput.skillPressed = true
                },
                onUp = { controlInput.sprintHeld = false },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 6.dp, top = 8.dp)
            )

            // Top-left of cluster: THROUGH BALL
            HoldActionCircle(
                label = strings.btnThrough,
                size = secondarySize,
                accent = Color(0xFF9C6BFF),
                testTag = "btn_through",
                onDown = { controlInput.throughPressed = true },
                onUp = {},
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 24.dp, top = 28.dp)
            )

            // Left-bottom: PASS (Tap short pass, hold lofted cross)
            HoldActionCircle(
                label = strings.btnPass,
                size = secondarySize,
                accent = ElectricEmerald,
                testTag = "btn_pass",
                chargeProgress = if (controlInput.passHeld) powerCharge else 0f,
                onDown = { controlInput.passHeld = true },
                onUp = { controlInput.passHeld = false },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 12.dp)
            )

            // Center-left-mid: FINESSE / CURVE SHOT
            HoldActionCircle(
                label = strings.btnFinesse,
                size = (48f * scale).dp,
                accent = ChampionshipGold,
                testTag = "btn_finesse",
                chargeProgress = if (controlInput.finesseHeld) powerCharge else 0f,
                onDown = { controlInput.finesseHeld = true },
                onUp = { controlInput.finesseHeld = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 14.dp, end = 6.dp)
            )

            // Bottom-right main trigger: SHOOT / POWER SHOT
            HoldActionCircle(
                label = strings.btnShoot,
                size = primarySize,
                accent = CrimsonRed,
                testTag = "btn_shoot",
                chargeProgress = if (controlInput.shootHeld) powerCharge else 0f,
                onDown = { controlInput.shootHeld = true },
                onUp = { controlInput.shootHeld = false },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 6.dp)
            )
        } else {
            // --- DEFENDING MODE BUTTONS ---
            HoldActionCircle(
                label = strings.btnSprintSkill,
                size = secondarySize,
                accent = VelocityCyan,
                testTag = "btn_def_sprint",
                onDown = { controlInput.sprintHeld = true },
                onUp = { controlInput.sprintHeld = false },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 6.dp, top = 8.dp)
            )

            HoldActionCircle(
                label = strings.btnGkRush,
                size = secondarySize,
                accent = ChampionshipGold,
                testTag = "btn_gk_rush",
                onDown = { controlInput.gkRushHeld = true },
                onUp = { controlInput.gkRushHeld = false },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 24.dp, top = 28.dp)
            )

            HoldActionCircle(
                label = strings.btnSwitch,
                size = secondarySize,
                accent = ElectricEmerald,
                testTag = "btn_switch",
                onDown = { controlInput.switchPressed = true },
                onUp = {},
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 6.dp, bottom = 12.dp)
            )

            HoldActionCircle(
                label = strings.btnSlide,
                size = (52f * scale).dp,
                accent = CrimsonRed,
                testTag = "btn_slide",
                onDown = { controlInput.slidePressed = true },
                onUp = {},
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 12.dp, end = 4.dp)
            )

            HoldActionCircle(
                label = strings.btnTackle,
                size = primarySize,
                accent = VelocityCyan,
                testTag = "btn_tackle",
                onDown = { controlInput.tacklePressed = true },
                onUp = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = 6.dp)
            )
        }
    }
}

@Composable
private fun HoldActionCircle(
    label: String,
    size: Dp,
    accent: Color,
    testTag: String,
    chargeProgress: Float = 0f,
    onDown: () -> Unit,
    onUp: () -> Unit,
    modifier: Modifier = Modifier
) {
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .size(size)
            .testTag(testTag)
            .pointerInput(label) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onDown()
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        change.consume()
                    }
                    pressed = false
                    onUp()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f - 2f
            drawCircle(
                color = if (pressed) accent.copy(alpha = 0.85f) else ObsidianBg.copy(alpha = 0.62f),
                radius = r
            )
            drawCircle(
                color = accent.copy(alpha = if (pressed) 1f else 0.85f),
                radius = r,
                style = Stroke(width = 3.5f)
            )
            if (chargeProgress > 0.02f) {
                drawArc(
                    color = if (chargeProgress > 0.76f) ChampionshipGold else Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * chargeProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = 6f, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Black,
                fontSize = 10.sp
            ),
            color = if (pressed) ObsidianBg else Color.White,
            maxLines = 1
        )
    }
}

/**
 * Compact active player name, stamina bar, and live tactical radar minimap at bottom-center.
 */
@Composable
fun BottomTacticalStrip(
    hud: MatchHudState,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Active player badge + power gauge
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(ObsidianBg.copy(alpha = 0.76f))
                .border(1.dp, GlassBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "#${hud.controlledPlayerNumber} ${hud.controlledPlayerName}",
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary
            )
            LinearProgressIndicator(
                progress = { hud.controlledPlayerStamina.coerceIn(0f, 1f) },
                modifier = Modifier
                    .width(46.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(50)),
                color = when {
                    hud.controlledPlayerStamina > 0.45f -> ElectricEmerald
                    hud.controlledPlayerStamina > 0.22f -> ChampionshipGold
                    else -> CrimsonRed
                },
                trackColor = Color.White.copy(alpha = 0.16f)
            )
            if (hud.powerCharge > 0.04f) {
                Text(
                    text = hud.powerChargeLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
                    color = if (hud.powerCharge > 0.76f) ChampionshipGold else ElectricEmerald
                )
            }
        }

        // Tactical 2D Radar Minimap
        if (!hud.isPenaltyMode) {
            TacticalRadarMinimap(
                dots = hud.radarDots,
                homeColor = Color(hud.homePrimaryHex),
                awayColor = Color(hud.awayPrimaryHex)
            )
        }
    }
}

@Composable
private fun TacticalRadarMinimap(
    dots: List<RadarDot>,
    homeColor: Color,
    awayColor: Color
) {
    Canvas(
        modifier = Modifier
            .size(width = 128.dp, height = 74.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0A2416).copy(alpha = 0.72f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(8.dp))
    ) {
        val w = size.width
        val h = size.height
        // Halfway line & center circle
        drawLine(Color.White.copy(alpha = 0.32f), Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.5f)
        drawCircle(Color.White.copy(alpha = 0.32f), radius = h * 0.22f, center = Offset(w / 2f, h / 2f), style = Stroke(1.5f))

        for (dot in dots) {
            val px = ((dot.normX + 1f) * 0.5f) * w
            val py = ((dot.normZ + 1f) * 0.5f) * h
            if (dot.isBall) {
                drawCircle(ChampionshipGold, radius = 3.5f, center = Offset(px, py))
            } else {
                val c = if (dot.isHome) homeColor else awayColor
                drawCircle(c, radius = if (dot.isControlled) 4.2f else 3f, center = Offset(px, py))
                if (dot.isControlled) {
                    drawCircle(Color.White, radius = 5.5f, center = Offset(px, py), style = Stroke(1.5f))
                }
            }
        }
    }
}
