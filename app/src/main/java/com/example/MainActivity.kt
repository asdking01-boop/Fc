package com.example

import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.CameraMode
import com.example.data.ControlSize
import com.example.data.GameMode
import com.example.data.MatchTimeOfDay
import com.example.data.MatchWeather
import com.example.data.OriginalClubCatalog
import com.example.i18n.AppLanguage
import com.example.i18n.Localization
import com.example.ui.KrasViewModel
import com.example.ui.MenuTab
import com.example.ui.home.HomeScreen
import com.example.ui.match.MatchScreen
import com.example.ui.match.PostMatchReportModal
import com.example.ui.modes.ModesScreen
import com.example.ui.settings.SettingsProfileScreen
import com.example.ui.splash.SplashScreen
import com.example.ui.squad.SquadScreen
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StadiumDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.KrasFcTheme
import com.example.ui.ultimate.UltimateTeamScreen
import kotlinx.coroutines.delay
import kotlin.math.abs

class MainActivity : ComponentActivity() {

    private val viewModel: KrasViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImmersiveLandscape()
        detectGamepad()

        setContent {
            KrasFcRoot(viewModel = viewModel)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) configureImmersiveLandscape()
    }

    private fun configureImmersiveLandscape() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun detectGamepad() {
        val connected = InputDevice.getDeviceIds().any { id ->
            val dev = InputDevice.getDevice(id)
            dev != null && ((dev.sources and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (dev.sources and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK)
        }
        viewModel.setGamepadConnected(connected)
    }

    // ==================== BLUETOOTH / USB GAMEPAD INPUT SUPPORT ====================

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        val engine = viewModel.uiState.value.activeEngine
        if (engine != null && (event.source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            viewModel.setGamepadConnected(true)
            val x = event.getAxisValue(MotionEvent.AXIS_X)
            val y = event.getAxisValue(MotionEvent.AXIS_Y)
            engine.input.moveX = if (abs(x) > 0.14f) x else 0f
            engine.input.moveZ = if (abs(y) > 0.14f) y else 0f
            val rTrigger = event.getAxisValue(MotionEvent.AXIS_RTRIGGER)
            if (rTrigger > 0.25f) engine.input.sprintHeld = true
            else if (rTrigger < 0.1f) engine.input.sprintHeld = false
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val engine = viewModel.uiState.value.activeEngine ?: return super.onKeyDown(keyCode, event)
        viewModel.setGamepadConnected(true)
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> {
                if (engine.hudState.value.isAttackingControlMode) engine.input.passHeld = true
                else engine.input.switchPressed = true
                true
            }
            KeyEvent.KEYCODE_BUTTON_B -> {
                if (engine.hudState.value.isAttackingControlMode) engine.input.shootHeld = true
                else engine.input.slidePressed = true
                true
            }
            KeyEvent.KEYCODE_BUTTON_X -> {
                if (engine.hudState.value.isAttackingControlMode) engine.input.throughPressed = true
                else engine.input.tacklePressed = true
                true
            }
            KeyEvent.KEYCODE_BUTTON_Y -> {
                if (engine.hudState.value.isAttackingControlMode) engine.input.finesseHeld = true
                else engine.input.gkRushHeld = true
                true
            }
            KeyEvent.KEYCODE_BUTTON_R1 -> {
                engine.input.sprintHeld = true
                engine.input.skillPressed = true
                true
            }
            KeyEvent.KEYCODE_BUTTON_START -> {
                engine.togglePause()
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val engine = viewModel.uiState.value.activeEngine ?: return super.onKeyUp(keyCode, event)
        return when (keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> { engine.input.passHeld = false; true }
            KeyEvent.KEYCODE_BUTTON_B -> { engine.input.shootHeld = false; true }
            KeyEvent.KEYCODE_BUTTON_Y -> { engine.input.finesseHeld = false; engine.input.gkRushHeld = false; true }
            KeyEvent.KEYCODE_BUTTON_R1 -> { engine.input.sprintHeld = false; true }
            else -> super.onKeyUp(keyCode, event)
        }
    }
}

@Composable
private fun KrasFcRoot(viewModel: KrasViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val language = if (state.settings.languageCode == "ar") AppLanguage.AR else AppLanguage.EN
    val isArabic = (language == AppLanguage.AR)
    val strings = Localization.forLanguage(language)

    KrasFcTheme(isArabic = isArabic) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(listOf(StadiumDark, ObsidianBg))
                )
        ) {
            when {
                state.showSplash -> {
                    SplashScreen(
                        strings = strings,
                        onFinished = { viewModel.finishSplash() }
                    )
                }

                state.activeEngine != null -> {
                    val joySize = runCatching { ControlSize.valueOf(state.settings.joystickSize) }.getOrDefault(ControlSize.MEDIUM)
                    val btnSize = runCatching { ControlSize.valueOf(state.settings.buttonSize) }.getOrDefault(ControlSize.MEDIUM)
                    val camMode = runCatching { CameraMode.valueOf(state.settings.cameraMode) }.getOrDefault(CameraMode.BROADCAST)
                    MatchScreen(
                        engine = state.activeEngine!!,
                        joystickSize = joySize,
                        buttonSize = btnSize,
                        joystickOffsetX = state.settings.joystickOffsetX,
                        joystickOffsetY = state.settings.joystickOffsetY,
                        buttonsOffsetX = state.settings.buttonsOffsetX,
                        buttonsOffsetY = state.settings.buttonsOffsetY,
                        initialCameraMode = camMode,
                        strings = strings,
                        matchResult = state.lastMatchResult,
                        onCameraModeChanged = { viewModel.setCameraMode(it) },
                        onExitMatch = { viewModel.exitMatch() }
                    )
                }

                else -> {
                    // Main Landscape Hub with Glassmorphic Navigation Rail
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                    ) {
                        NavigationRail(
                            containerColor = ObsidianBg.copy(alpha = 0.92f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .border(1.dp, GlassBorder.copy(alpha = 0.45f)),
                            header = {
                                Spacer(Modifier.height(6.dp))
                                Image(
                                    painter = painterResource(id = R.drawable.img_kras_icon),
                                    contentDescription = strings.appTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .border(1.5.dp, ElectricEmerald, CircleShape)
                                )
                            }
                        ) {
                            val navItems = listOf(
                                Triple(MenuTab.HOME, strings.navHome, Icons.Filled.Home),
                                Triple(MenuTab.PLAY, strings.navPlay, Icons.Filled.SportsSoccer),
                                Triple(MenuTab.MY_TEAM, strings.navMyTeam, Icons.Filled.Groups),
                                Triple(MenuTab.ULTIMATE, strings.navUltimate, Icons.Filled.Storefront),
                                Triple(MenuTab.SETTINGS, strings.navSettings, Icons.Filled.Settings)
                            )
                            navItems.forEach { (tab, label, icon) ->
                                NavigationRailItem(
                                    selected = state.selectedTab == tab,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = ObsidianBg,
                                        selectedTextColor = ElectricEmerald,
                                        indicatorColor = ElectricEmerald,
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            when (state.selectedTab) {
                                MenuTab.HOME -> HomeScreen(
                                    state = state,
                                    strings = strings,
                                    onQuickKickoff = {
                                        viewModel.startPlayableMatch(
                                            mode = GameMode.QUICK_MATCH,
                                            opponent = OriginalClubCatalog.opponentClubs.first(),
                                            weather = MatchWeather.CLEAR,
                                            timeOfDay = MatchTimeOfDay.NIGHT,
                                            halfDurationSeconds = 90
                                        )
                                    },
                                    onOpenPlayModes = { viewModel.selectTab(MenuTab.PLAY) },
                                    onOpenSquad = { viewModel.selectTab(MenuTab.MY_TEAM) },
                                    onOpenPacks = { viewModel.selectTab(MenuTab.ULTIMATE) },
                                    onClaimDaily = { viewModel.claimDailyReward() }
                                )

                                MenuTab.PLAY -> ModesScreen(
                                    state = state,
                                    strings = strings,
                                    isArabic = isArabic,
                                    onLaunchMatch = { mode, opp, weather, time, halfSec, isSim, cupRound ->
                                        viewModel.startPlayableMatch(mode, opp, weather, time, halfSec, isSim, cupRound)
                                    },
                                    onSimulateManagerMatch = { opp -> viewModel.simulateManagerMatch(opp) },
                                    onResetLeague = { viewModel.resetLeagueSeason() },
                                    onStartNewCup = { viewModel.startNewCup() },
                                    onCurrentCupOpponent = { viewModel.currentCupOpponent() }
                                )

                                MenuTab.MY_TEAM -> SquadScreen(
                                    state = state,
                                    strings = strings,
                                    trainingCostOf = { viewModel.repository.trainingCost(it) },
                                    onFormationSelected = { viewModel.updateFormation(it) },
                                    onTacticSelected = { viewModel.updateTactic(it) },
                                    onSwapPlayers = { a, b -> viewModel.swapPlayers(a, b) },
                                    onTrainPlayer = { viewModel.trainPlayer(it) }
                                )

                                MenuTab.ULTIMATE -> UltimateTeamScreen(
                                    state = state,
                                    strings = strings,
                                    sellValueOf = { viewModel.repository.sellValue(it) },
                                    onBuyPlayer = { viewModel.buyMarketPlayer(it) },
                                    onSellReserve = { viewModel.sellReservePlayer(it) },
                                    onOpenPack = { viewModel.openPack(it) },
                                    onDismissPackReveal = { viewModel.dismissPackReveal() }
                                )

                                MenuTab.SETTINGS -> SettingsProfileScreen(
                                    state = state,
                                    strings = strings,
                                    onLanguageSelected = { viewModel.setLanguage(it) },
                                    onGraphicsSelected = { viewModel.setGraphics(it) },
                                    onFpsSelected = { viewModel.setTargetFps(it) },
                                    onDifficultySelected = { viewModel.setDifficulty(it) },
                                    onCameraSelected = { viewModel.setCameraMode(it) },
                                    onJoystickSizeSelected = { viewModel.setJoystickSize(it) },
                                    onButtonSizeSelected = { viewModel.setButtonSize(it) },
                                    onJoystickOffsetChanged = { x, y -> viewModel.setJoystickOffset(x, y) },
                                    onButtonsOffsetChanged = { x, y -> viewModel.setButtonsOffset(x, y) },
                                    onResetControlPositions = { viewModel.resetControlPositions() },
                                    onSfxToggled = { viewModel.setSfxEnabled(it) },
                                    onCommentaryToggled = { viewModel.setCommentaryEnabled(it) },
                                    onMusicToggled = { viewModel.setMenuMusicEnabled(it) },
                                    onClubNameSaved = { viewModel.updateClubName(it) }
                                )
                            }
                        }
                    }

                    // Show simulated Manager Match report modal when outside 3D match
                    val simResult = state.lastMatchResult
                    if (simResult != null) {
                        PostMatchReportModal(
                            result = simResult,
                            strings = strings,
                            onContinue = { viewModel.dismissSimResult() }
                        )
                    }
                }
            }

            // Floating Toast Pill for rewards / signings / upgrades
            val toast = state.toastMessage
            LaunchedEffect(toast) {
                if (toast != null) {
                    delay(2200)
                    viewModel.clearToast()
                }
            }
            AnimatedVisibility(
                visible = toast != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(ObsidianBg.copy(alpha = 0.94f))
                        .border(1.2.dp, ChampionshipGold, RoundedCornerShape(50))
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(toast.orEmpty(), style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                }
            }
        }
    }
}
