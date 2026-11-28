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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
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
 * Premium sports TV broadcast scoreboard bug inspired by FC Mobile & European live broadcasts.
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
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Main broadcast graphic pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xE60B111C),
                            Color(0xF0111927),
                            Color(0xE60B111C)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                .height(34.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live match clock block
            Box(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(listOf(ElectricEmerald, Color(0xFF00B86B)))
                    )
                    .padding(horizontal = 8.dp)
                    .height(34.dp),
                contentAlignment = Alignment.Center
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
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 11.sp
                    ),
                    color = ObsidianBg,
                    maxLines = 1
                )
            }

            // Home club strip + code
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .background(Color(hud.homePrimaryHex))
            )
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = hud.homeShortCode,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = TextPrimary,
                    maxLines = 1
                )
                if (hud.homeRedCards > 0) {
                    Box(
                        Modifier
                            .size(width = 5.dp, height = 9.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(CrimsonRed)
                    )
                }
            }

            // Central dark metallic score plate
            Row(
                modifier = Modifier
                    .height(26.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color(0xFF070B12))
                    .border(0.75.dp, ChampionshipGold.copy(alpha = 0.45f), RoundedCornerShape(5.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = hud.homeScore.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    ),
                    color = Color.White
                )
                Text(
                    text = "-",
                    style = MaterialTheme.typography.labelMedium,
                    color = ChampionshipGold
                )
                Text(
                    text = hud.awayScore.toString(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 15.sp
                    ),
                    color = Color.White
                )
            }

            // Away club code + strip
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (hud.awayRedCards > 0) {
                    Box(
                        Modifier
                            .size(width = 5.dp, height = 9.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(CrimsonRed)
                    )
                }
                Text(
                    text = hud.awayShortCode,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = TextPrimary,
                    maxLines = 1
                )
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .background(Color(hud.awayPrimaryHex))
            )

            // Subtle FPS telemetry tag
            Text(
                text = "${hud.fpsDisplay}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = TextSecondary.copy(alpha = 0.78f),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }

        // Compact translucent Camera button (48dp touch target, sleek 36dp visual pill)
        IconButton(
            onClick = onCycleCamera,
            modifier = Modifier
                .size(48.dp)
                .testTag("cycle_camera_btn")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ObsidianBg.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Videocam,
                    contentDescription = strings.cameraAngle,
                    tint = VelocityCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Compact translucent Pause button (48dp touch target, sleek 36dp visual pill)
        IconButton(
            onClick = onPause,
            modifier = Modifier
                .size(48.dp)
                .testTag("pause_match_btn")
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(ObsidianBg.copy(alpha = 0.52f))
                    .border(1.dp, Color.White.copy(alpha = 0.22f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Pause,
                    contentDescription = strings.pauseMatch,
                    tint = TextPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Sleek, smaller, semi-transparent 360-degree multi-touch Virtual Joystick pinned strictly to the LEFT side.
 */
@Composable
fun VirtualJoystick(
    controlInput: ControlInput,
    controlSize: ControlSize,
    modifier: Modifier = Modifier
) {
    // Clean, compact footprint so more of the 3D stadium pitch remains visible
    val diameter: Dp = (106f * controlSize.scale).dp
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
                    val maxRadius = size.width * 0.39f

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
            val outerR = size.minDimension * 0.45f

            // Subtle frosted outer base
            drawCircle(
                color = ObsidianBg.copy(alpha = if (active) 0.38f else 0.22f),
                radius = outerR,
                center = c
            )
            // Crisp semi-transparent ring
            drawCircle(
                color = if (active) ElectricEmerald.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.28f),
                radius = outerR,
                center = c,
                style = Stroke(width = 2.2f)
            )
            // Subtle directional pips
            val tick = outerR * 0.78f
            val tickColor = Color.White.copy(alpha = if (active) 0.38f else 0.18f)
            drawCircle(tickColor, 2.2f, c + Offset(tick, 0f))
            drawCircle(tickColor, 2.2f, c + Offset(-tick, 0f))
            drawCircle(tickColor, 2.2f, c + Offset(0f, tick))
            drawCircle(tickColor, 2.2f, c + Offset(0f, -tick))

            // Semi-transparent floating thumb pad
            val knobCenter = c + knobOffset
            drawCircle(
                color = if (active) ElectricEmerald.copy(alpha = 0.80f) else Color.White.copy(alpha = 0.44f),
                radius = outerR * 0.35f,
                center = knobCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = if (active) 0.90f else 0.48f),
                radius = outerR * 0.35f,
                center = knobCenter,
                style = Stroke(width = 1.6f)
            )
            drawCircle(
                color = ObsidianBg.copy(alpha = 0.42f),
                radius = outerR * 0.13f,
                center = knobCenter
            )
        }
    }
}

/**
 * Smaller, cleaner, semi-transparent right-side action buttons that automatically switch
 * between Attacking and Defending modes. Pinned strictly to the RIGHT side even in Arabic RTL.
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
    // Sleek, ergonomic sizes that preserve touch comfort without crowding the pitch
    val primarySize = (54f * scale).dp.coerceAtLeast(48.dp)
    val secondarySize = (46f * scale).dp.coerceAtLeast(42.dp)
    val tertiarySize = (42f * scale).dp.coerceAtLeast(38.dp)

    Box(
        modifier = modifier.size((182f * scale).dp),
        contentAlignment = Alignment.BottomEnd
    ) {
        if (isAttacking) {
            // Top-right: SPRINT & SKILL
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

            // Top-left of arc: THROUGH BALL
            HoldActionCircle(
                label = strings.btnThrough,
                size = secondarySize,
                accent = Color(0xFFA77BFF),
                testTag = "btn_through",
                onDown = { controlInput.throughPressed = true },
                onUp = {},
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 22.dp, top = 26.dp)
            )

            // Bottom-left: PASS / CROSS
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
                    .padding(start = 6.dp, bottom = 10.dp)
            )

            // Center-mid: FINESSE / CURVE
            HoldActionCircle(
                label = strings.btnFinesse,
                size = tertiarySize,
                accent = ChampionshipGold,
                testTag = "btn_finesse",
                chargeProgress = if (controlInput.finesseHeld) powerCharge else 0f,
                onDown = { controlInput.finesseHeld = true },
                onUp = { controlInput.finesseHeld = false },
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 12.dp, end = 6.dp)
            )

            // Bottom-right primary: SHOOT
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
                    .padding(end = 4.dp, bottom = 4.dp)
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
                    .padding(start = 22.dp, top = 26.dp)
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
                    .padding(start = 6.dp, bottom = 10.dp)
            )

            HoldActionCircle(
                label = strings.btnSlide,
                size = tertiarySize,
                accent = CrimsonRed,
                testTag = "btn_slide",
                onDown = { controlInput.slidePressed = true },
                onUp = {},
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 12.dp, end = 6.dp)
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
                    .padding(end = 4.dp, bottom = 4.dp)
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
            // Translucent glass fill when idle, bright solid accent on press
            drawCircle(
                color = if (pressed) accent.copy(alpha = 0.84f) else ObsidianBg.copy(alpha = 0.36f),
                radius = r
            )
            // Subtle inner sheen highlight
            if (!pressed) {
                drawCircle(
                    color = accent.copy(alpha = 0.14f),
                    radius = r * 0.86f
                )
            }
            // Crisp thin outer rim
            drawCircle(
                color = accent.copy(alpha = if (pressed) 1f else 0.72f),
                radius = r,
                style = Stroke(width = 2.4f)
            )
            if (chargeProgress > 0.02f) {
                drawArc(
                    color = if (chargeProgress > 0.76f) ChampionshipGold else Color.White,
                    startAngle = -90f,
                    sweepAngle = 360f * chargeProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Black,
                fontSize = 9.sp,
                letterSpacing = 0.sp
            ),
            color = if (pressed) ObsidianBg else Color.White.copy(alpha = 0.92f),
            maxLines = 1
        )
    }
}

/**
 * Refined active player broadcast nameplate + stamina gauge + smaller translucent tactical radar minimap.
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
        // Sleek FC-style player indicator pill
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xB809101B))
                .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Jersey number chip
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(hud.homePrimaryHex))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = "${hud.controlledPlayerNumber}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Black,
                        fontSize = 10.sp
                    ),
                    color = Color.White
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = hud.controlledPlayerName,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        ),
                        color = TextPrimary,
                        maxLines = 1
                    )
                    if (hud.powerCharge > 0.04f) {
                        Text(
                            text = hud.powerChargeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Black,
                                fontSize = 9.sp
                            ),
                            color = if (hud.powerCharge > 0.76f) ChampionshipGold else ElectricEmerald
                        )
                    }
                }
                // Crisp dual-zone stamina & power bar
                val showPower = hud.powerCharge > 0.04f
                LinearProgressIndicator(
                    progress = {
                        if (showPower) hud.powerCharge.coerceIn(0f, 1f)
                        else hud.controlledPlayerStamina.coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .width(84.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50)),
                    color = if (showPower) {
                        if (hud.powerCharge > 0.78f) CrimsonRed else ChampionshipGold
                    } else {
                        when {
                            hud.controlledPlayerStamina > 0.45f -> ElectricEmerald
                            hud.controlledPlayerStamina > 0.22f -> ChampionshipGold
                            else -> CrimsonRed
                        }
                    },
                    trackColor = Color.White.copy(alpha = 0.16f)
                )
            }
        }

        // Smaller, cleaner translucent tactical radar minimap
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
            .size(width = 98.dp, height = 56.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF0A2416).copy(alpha = 0.48f))
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(6.dp))
    ) {
        val w = size.width
        val h = size.height
        val lineCol = Color.White.copy(alpha = 0.24f)

        // Halfway line & center circle
        drawLine(lineCol, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1f)
        drawCircle(lineCol, radius = h * 0.20f, center = Offset(w / 2f, h / 2f), style = Stroke(1f))

        // Subtle penalty boxes
        val penW = w * 0.15f
        val penH = h * 0.54f
        drawRect(lineCol, topLeft = Offset(0f, (h - penH) / 2f), size = Size(penW, penH), style = Stroke(1f))
        drawRect(lineCol, topLeft = Offset(w - penW, (h - penH) / 2f), size = Size(penW, penH), style = Stroke(1f))

        for (dot in dots) {
            val px = ((dot.normX + 1f) * 0.5f) * w
            val py = ((dot.normZ + 1f) * 0.5f) * h
            if (dot.isBall) {
                drawCircle(ChampionshipGold, radius = 2.8f, center = Offset(px, py))
            } else {
                val c = if (dot.isHome) homeColor else awayColor
                drawCircle(c, radius = if (dot.isControlled) 3.4f else 2.3f, center = Offset(px, py))
                if (dot.isControlled) {
                    drawCircle(Color.White, radius = 4.6f, center = Offset(px, py), style = Stroke(1.2f))
                }
            }
        }
    }
}
