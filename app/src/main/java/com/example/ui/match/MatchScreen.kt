package com.example.ui.match

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CameraMode
import com.example.data.ControlSize
import com.example.data.MatchResultStats
import com.example.data.TeamTactic
import com.example.engine.FootballEngine
import com.example.engine.MatchEventType
import com.example.engine.MatchHudState
import com.example.engine.MatchPhase
import com.example.engine.StadiumGLRenderer
import com.example.i18n.KrasStrings
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.CrimsonRed
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelocityCyan

@Composable
fun MatchScreen(
    engine: FootballEngine,
    joystickSize: ControlSize,
    buttonSize: ControlSize,
    joystickOffsetX: Float,
    joystickOffsetY: Float,
    buttonsOffsetX: Float,
    buttonsOffsetY: Float,
    initialCameraMode: CameraMode,
    strings: KrasStrings,
    matchResult: MatchResultStats?,
    onCameraModeChanged: (CameraMode) -> Unit,
    onExitMatch: () -> Unit
) {
    val context = LocalContext.current
    val hud by engine.hudState.collectAsStateWithLifecycle()
    var activeCamera by remember { mutableStateOf(initialCameraMode) }

    // Detect OpenGL ES 3.0+ for hardware GPU-instanced crowd & high-precision PBR (fallback to ES 2.0)
    val useGles3 = remember(context) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val glesVersion = am?.deviceConfigurationInfo?.reqGlEsVersion ?: 0x20000
        glesVersion >= 0x30000
    }

    val renderer = remember(engine, useGles3) {
        StadiumGLRenderer(context.applicationContext, engine, activeCamera, useGles3)
    }

    BackHandler {
        if (hud.phase == MatchPhase.FULLTIME) {
            onExitMatch()
        } else {
            engine.togglePause()
        }
    }

    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }
    val targetFps = engine.config.targetFps.fps.toFloat()
    DisposableEffect(context, targetFps) {
        val activity = context as? Activity
        val window = activity?.window
        if (window != null) {
            val lp = window.attributes
            lp.preferredRefreshRate = targetFps
            window.attributes = lp
        }
        onDispose {
            glViewRef?.onPause()
            if (window != null) {
                val lp = window.attributes
                lp.preferredRefreshRate = 0f
                window.attributes = lp
            }
        }
    }

    // Subtle cinematic widescreen letterbox bars during replays & goal celebrations
    val isCinematic = hud.phase == MatchPhase.INSTANT_REPLAY || hud.phase == MatchPhase.GOAL_CELEBRATION
    val letterboxHeight by animateDpAsState(
        targetValue = if (isCinematic) 22.dp else 0.dp,
        animationSpec = tween(durationMillis = 320),
        label = "cinematic_letterbox"
    )

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // 1. Real-Time Hardware-Accelerated OpenGL ES 3.0 / 2.0 PBR 3D Stadium View
        AndroidView(
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(if (useGles3) 3 else 2)
                    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                    preserveEGLContextOnPause = true
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        holder.surface?.let { surf ->
                            if (surf.isValid) {
                                surf.setFrameRate(targetFps, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
                            }
                        }
                    }
                    glViewRef = this
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // Cinematic letterbox framing during goal celebrations & multi-angle instant replays
        if (letterboxHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(letterboxHeight)
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.88f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(letterboxHeight)
                    .align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.88f))
            )
        }

        // 2. Live Broadcast Scoreboard, Status Overlays & Non-Mirrored Touch Controls
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            BroadcastScoreboard(
                hud = hud,
                strings = strings,
                onCycleCamera = {
                    val modes = CameraMode.entries
                    activeCamera = modes[(modes.indexOf(activeCamera) + 1) % modes.size]
                    renderer.cameraMode = activeCamera
                    onCameraModeChanged(activeCamera)
                },
                onPause = { engine.togglePause() },
                modifier = Modifier.align(Alignment.TopStart)
            )

            // Training / Penalty mode info pill top-right
            if (hud.isTrainingMode) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ObsidianBg.copy(alpha = 0.80f))
                        .border(1.dp, ChampionshipGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("${strings.trainingTargets}: ${hud.trainingTargetsHit}", style = MaterialTheme.typography.labelLarge, color = ElectricEmerald)
                    Text("${strings.trainingScore}: ${hud.trainingScore}", style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                    OutlinedButton(
                        onClick = { engine.resetTrainingBall() },
                        modifier = Modifier.height(34.dp).testTag("reset_training_ball_btn")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = strings.resetBall, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.resetBall, style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else if (hud.isPenaltyMode && hud.phase != MatchPhase.FULLTIME) {
                PenaltyScoreTracker(
                    hud = hud,
                    strings = strings,
                    modifier = Modifier.align(Alignment.TopEnd)
                )
            }

            // 3. Touch Controls — ALWAYS forced LTR so Arabic RTL NEVER mirrors joystick/buttons!
            val showControls = !hud.isPaused && (
                hud.phase == MatchPhase.PLAYING ||
                    hud.phase == MatchPhase.PENALTY_AIMING ||
                    hud.phase == MatchPhase.KICKOFF_WAIT
                )
            if (showControls) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Left Side: Virtual Joystick with customizable position offset
                        VirtualJoystick(
                            controlInput = engine.input,
                            controlSize = joystickSize,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 14.dp, bottom = 10.dp)
                                .offset(x = joystickOffsetX.dp, y = joystickOffsetY.dp)
                        )

                        // Center Bottom: Active player indicator + smaller translucent minimap
                        BottomTacticalStrip(
                            hud = hud,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 4.dp)
                        )

                        // Right Side: Attacking / Defending action buttons with customizable offset
                        ActionButtonsCluster(
                            isAttacking = hud.isAttackingControlMode,
                            controlInput = engine.input,
                            powerCharge = hud.powerCharge,
                            buttonSize = buttonSize,
                            strings = strings,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 10.dp, bottom = 8.dp)
                                .offset(x = buttonsOffsetX.dp, y = buttonsOffsetY.dp)
                        )
                    }
                }
            }

            // 4. Stadium Flyover Intro & Starting Lineups Presentation
            AnimatedVisibility(
                visible = hud.phase == MatchPhase.STADIUM_INTRO,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                StadiumIntroOverlay(
                    hud = hud,
                    strings = strings,
                    onSkipIntro = { engine.skipIntro() }
                )
            }

            // 5. Cinematic Broadcast Instant Replay Bug + Skip Replay Button
            AnimatedVisibility(
                visible = hud.phase == MatchPhase.INSTANT_REPLAY,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp)
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.horizontalGradient(
                                listOf(Color(0xE60B111C), CrimsonRed.copy(alpha = 0.88f))
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                    Icon(Icons.Filled.Replay, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(strings.replayCameraBadge, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black), color = Color.White)
                    Button(
                        onClick = { engine.skipReplay() },
                        colors = ButtonDefaults.buttonColors(containerColor = ObsidianBg.copy(alpha = 0.90f), contentColor = Color.White),
                        modifier = Modifier.height(32.dp).testTag("skip_replay_btn")
                    ) {
                        Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.skipReplay, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }

            // 6. Dynamic Event Banner (GOAL!, OFFSIDE, YELLOW/RED CARD, CORNER, SAVE!)
            AnimatedVisibility(
                visible = hud.eventType != MatchEventType.NONE && hud.phase != MatchPhase.FULLTIME,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp)
            ) {
                MatchEventOverlayBanner(hud = hud, strings = strings)
            }
        }

        // 7. Pause, Tactics & Substitutions Modal
        if (hud.isPaused && hud.phase != MatchPhase.FULLTIME) {
            PauseTacticsModal(
                hud = hud,
                strings = strings,
                onResume = { engine.togglePause() },
                onTacticSelected = { engine.setTactic(it) },
                onSubSlot = { engine.makeQuickSubstitution(it) },
                onRestart = { engine.restartMatch() },
                onQuit = onExitMatch
            )
        }

        // 8. Full-Time Match Report, Statistics, Man of the Match & Coin Rewards
        if (hud.phase == MatchPhase.FULLTIME && matchResult != null) {
            PostMatchReportModal(
                result = matchResult,
                strings = strings,
                onContinue = onExitMatch,
                onRematch = { engine.restartMatch() }
            )
        }
    }
}

@Composable
private fun StadiumIntroOverlay(
    hud: MatchHudState,
    strings: KrasStrings,
    onSkipIntro: () -> Unit
) {
    GlassCard(
        accentBorder = ElectricEmerald,
        modifier = Modifier
            .fillMaxWidth(0.86f)
            .padding(bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.stadiumIntroSub, style = MaterialTheme.typography.labelSmall, color = ElectricEmerald)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${hud.homeTeamName}  vs  ${hud.awayTeamName}",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "${strings.startingLineups}: ${hud.homeLineupNames.take(5).joinToString(" • ")}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(12.dp))
            PrimaryActionButton(
                text = strings.skipIntro,
                onClick = onSkipIntro,
                testTag = "skip_intro_btn"
            )
        }
    }
}

@Composable
private fun PenaltyScoreTracker(
    hud: MatchHudState,
    strings: KrasStrings,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(ObsidianBg.copy(alpha = 0.84f))
            .border(1.dp, ChampionshipGold.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.End
    ) {
        Text(
            text = if (hud.isUserPenaltyShooter) strings.shootNow else strings.diveNow,
            style = MaterialTheme.typography.labelLarge,
            color = if (hud.isUserPenaltyShooter) ElectricEmerald else ChampionshipGold
        )
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 0 until 5) {
                val res = hud.homePenalties.getOrNull(i)
                val col = when (res) {
                    true -> ElectricEmerald
                    false -> CrimsonRed
                    null -> Color.White.copy(alpha = 0.25f)
                }
                Box(Modifier.size(10.dp).clip(CircleShape).background(col))
            }
        }
        Spacer(Modifier.height(3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            for (i in 0 until 5) {
                val res = hud.awayPenalties.getOrNull(i)
                val col = when (res) {
                    true -> ChampionshipGold
                    false -> CrimsonRed
                    null -> Color.White.copy(alpha = 0.25f)
                }
                Box(Modifier.size(10.dp).clip(CircleShape).background(col))
            }
        }
    }
}

@Composable
private fun MatchEventOverlayBanner(hud: MatchHudState, strings: KrasStrings) {
    val accent = when (hud.eventType) {
        MatchEventType.GOAL -> ElectricEmerald
        MatchEventType.YELLOW_CARD -> ChampionshipGold
        MatchEventType.RED_CARD -> CrimsonRed
        MatchEventType.OFFSIDE -> VelocityCyan
        else -> Color.White
    }
    val heading = when (hud.eventType) {
        MatchEventType.GOAL -> strings.goalBanner
        MatchEventType.OFFSIDE -> strings.offside
        MatchEventType.FOUL -> strings.foul
        MatchEventType.YELLOW_CARD -> strings.yellowCard
        MatchEventType.RED_CARD -> strings.redCard
        MatchEventType.CORNER_KICK -> strings.cornerKick
        MatchEventType.THROW_IN -> strings.throwIn
        MatchEventType.FREE_KICK -> strings.freeKick
        MatchEventType.PENALTY_KICK -> strings.penaltyKick
        MatchEventType.GOAL_KICK -> strings.goalKick
        MatchEventType.HALFTIME -> strings.halftime
        else -> hud.eventTitle
    }

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(ObsidianBg.copy(alpha = 0.92f), accent.copy(alpha = 0.24f), ObsidianBg.copy(alpha = 0.92f))
                )
            )
            .border(1.5.dp, accent, RoundedCornerShape(14.dp))
            .padding(horizontal = 24.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = heading, style = MaterialTheme.typography.headlineMedium, color = accent)
        if (hud.eventTitle.isNotEmpty() && hud.eventTitle != heading) {
            Text(text = hud.eventTitle, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
        if (hud.eventSubtitle.isNotEmpty()) {
            Text(text = hud.eventSubtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}

@Composable
private fun PauseTacticsModal(
    hud: MatchHudState,
    strings: KrasStrings,
    onResume: () -> Unit,
    onTacticSelected: (TeamTactic) -> Unit,
    onSubSlot: (Int) -> Unit,
    onRestart: () -> Unit,
    onQuit: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.78f)),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            accentBorder = ElectricEmerald,
            modifier = Modifier
                .fillMaxWidth(0.76f)
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.pauseMatch, style = MaterialTheme.typography.headlineMedium, color = ElectricEmerald)
                    Text("${hud.homeShortCode} ${hud.homeScore} - ${hud.awayScore} ${hud.awayShortCode}", style = MaterialTheme.typography.titleLarge, color = ChampionshipGold)
                }

                // Live Tactical Mentality Switcher
                Text(strings.teamTactics, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TeamTactic.entries.forEach { tactic ->
                        val label = when (tactic) {
                            TeamTactic.BALANCED -> strings.balanced
                            TeamTactic.ATTACKING -> strings.attacking
                            TeamTactic.DEFENSIVE -> strings.defensive
                            TeamTactic.HIGH_PRESS -> strings.highPress
                        }
                        FilterChip(
                            selected = hud.currentTactic == tactic,
                            onClick = { onTacticSelected(tactic) },
                            label = { Text(label) }
                        )
                    }
                }

                // Quick Substitutions (fresh legs restore stamina to 100%)
                Text(strings.substitutions, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(hud.homeLineupNames) { slotIdx, playerLabel ->
                        OutlinedButton(
                            onClick = { onSubSlot(slotIdx) },
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(playerLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PrimaryActionButton(
                        text = strings.resumeMatch,
                        onClick = onResume,
                        testTag = "resume_match_btn",
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onRestart,
                        modifier = Modifier.height(48.dp).testTag("restart_match_btn")
                    ) {
                        Text(strings.restartMatch)
                    }
                    OutlinedButton(
                        onClick = onQuit,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonRed),
                        modifier = Modifier.height(48.dp).testTag("quit_match_btn")
                    ) {
                        Text(strings.quitMatch)
                    }
                }
            }
        }
    }
}

@Composable
fun PostMatchReportModal(
    result: MatchResultStats,
    strings: KrasStrings,
    onContinue: () -> Unit,
    onRematch: (() -> Unit)? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg.copy(alpha = 0.88f)),
        contentAlignment = Alignment.Center
    ) {
        GlassCard(
            accentBorder = ChampionshipGold,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .padding(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.matchStats, style = MaterialTheme.typography.labelLarge, color = ElectricEmerald)
                    Text("+${result.coinsEarned} ${strings.coins}", style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                }

                // Final Scoreboard Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ObsidianBg.copy(alpha = 0.72f))
                        .padding(vertical = 10.dp, horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(result.homeTeamName, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                    Text(
                        "${result.homeGoals}  -  ${result.awayGoals}",
                        style = MaterialTheme.typography.displayMedium,
                        color = ChampionshipGold
                    )
                    Text(result.awayTeamName, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                }

                // Match Statistics Comparison Bars
                StatCompareRow(strings.possession, "${result.homePossessionPct}%", "${100 - result.homePossessionPct}%", result.homePossessionPct / 100f)
                StatCompareRow(strings.shots, result.homeShots.toString(), result.awayShots.toString(), ratioOf(result.homeShots, result.awayShots))
                StatCompareRow(strings.shotsOnTarget, result.homeShotsOnTarget.toString(), result.awayShotsOnTarget.toString(), ratioOf(result.homeShotsOnTarget, result.awayShotsOnTarget))
                StatCompareRow(strings.passAccuracy, "${result.homePassAccuracyPct}%", "${result.awayPassAccuracyPct}%", ratioOf(result.homePassAccuracyPct, result.awayPassAccuracyPct))
                StatCompareRow(strings.tackles, result.homeTackles.toString(), result.awayTackles.toString(), ratioOf(result.homeTackles, result.awayTackles))

                // Man of the Match highlight
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ChampionshipGold.copy(alpha = 0.14f))
                        .border(1.dp, ChampionshipGold.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ChampionshipGold)
                        Column {
                            Text(strings.manOfTheMatch, style = MaterialTheme.typography.labelSmall, color = ChampionshipGold)
                            Text(result.manOfTheMatchName, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                    }
                    Text(
                        text = String.format("%.1f", result.manOfTheMatchRating),
                        style = MaterialTheme.typography.headlineMedium,
                        color = ElectricEmerald
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (onRematch != null) {
                        OutlinedButton(
                            onClick = onRematch,
                            modifier = Modifier.height(48.dp).testTag("rematch_btn")
                        ) {
                            Text(strings.restartMatch)
                        }
                    }
                    PrimaryActionButton(
                        text = strings.continueBtn,
                        onClick = onContinue,
                        testTag = "postmatch_continue_btn",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatCompareRow(label: String, homeVal: String, awayVal: String, homeRatio: Float) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(homeVal, style = MaterialTheme.typography.labelLarge, color = ElectricEmerald)
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(awayVal, style = MaterialTheme.typography.labelLarge, color = VelocityCyan)
        }
        LinearProgressIndicator(
            progress = { homeRatio.coerceIn(0.08f, 0.92f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(50)),
            color = ElectricEmerald,
            trackColor = VelocityCyan.copy(alpha = 0.5f)
        )
    }
}

private fun ratioOf(a: Int, b: Int): Float {
    val sum = (a + b).coerceAtLeast(1)
    return a.toFloat() / sum.toFloat()
}
