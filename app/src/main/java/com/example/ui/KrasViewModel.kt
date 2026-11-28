package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.CommentaryEngine
import com.example.audio.SoundEngine
import com.example.data.CameraMode
import com.example.data.ClubProfileEntity
import com.example.data.ControlSize
import com.example.data.CupMatchup
import com.example.data.Difficulty
import com.example.data.Formation
import com.example.data.GameMode
import com.example.data.GraphicsQuality
import com.example.data.KrasDatabase
import com.example.data.KrasRepository
import com.example.data.LeagueStandingEntity
import com.example.data.MatchConfig
import com.example.data.MatchHistoryEntity
import com.example.data.MatchResultStats
import com.example.data.MatchTimeOfDay
import com.example.data.MatchWeather
import com.example.data.OpponentClub
import com.example.data.OriginalClubCatalog
import com.example.data.PackType
import com.example.data.PlayerCardEntity
import com.example.data.SettingsEntity
import com.example.data.TargetFps
import com.example.data.TeamTactic
import com.example.engine.FootballEngine
import com.example.i18n.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.random.Random

enum class MenuTab {
    HOME,
    PLAY,
    MY_TEAM,
    ULTIMATE,
    SETTINGS
}

data class CupTournamentState(
    val currentRound: Int = 0, // 0=QF, 1=SF, 2=Final, 3=Completed
    val eliminated: Boolean = false,
    val championName: String? = null,
    val matchups: List<CupMatchup> = emptyList()
)

data class MainUiState(
    val showSplash: Boolean = true,
    val selectedTab: MenuTab = MenuTab.HOME,
    val profile: ClubProfileEntity = ClubProfileEntity(),
    val squad: List<PlayerCardEntity> = emptyList(),
    val matchHistory: List<MatchHistoryEntity> = emptyList(),
    val leagueStandings: List<LeagueStandingEntity> = emptyList(),
    val settings: SettingsEntity = SettingsEntity(),
    val teamOvr: Int = 76,
    val teamChemistry: Int = 88,
    val canClaimDaily: Boolean = true,
    val activeEngine: FootballEngine? = null,
    val lastMatchResult: MatchResultStats? = null,
    val revealedPackCards: List<PlayerCardEntity>? = null,
    val cupState: CupTournamentState = CupTournamentState(),
    val gamepadConnected: Boolean = false,
    val toastMessage: String? = null
)

class KrasViewModel(application: Application) : AndroidViewModel(application) {

    private val database = KrasDatabase.getInstance(application)
    val repository = KrasRepository(database.krasDao())
    val soundEngine = SoundEngine()
    val commentaryEngine = CommentaryEngine(application)

    private val _showSplash = MutableStateFlow(true)
    private val _selectedTab = MutableStateFlow(MenuTab.HOME)
    private val _activeEngine = MutableStateFlow<FootballEngine?>(null)
    private val _lastMatchResult = MutableStateFlow<MatchResultStats?>(null)
    private val _revealedPackCards = MutableStateFlow<List<PlayerCardEntity>?>(null)
    private val _cupState = MutableStateFlow(buildInitialCup("KRAS FC"))
    private val _gamepadConnected = MutableStateFlow(false)
    private val _toastMessage = MutableStateFlow<String?>(null)

    private val repoFlow = combine(
        repository.profile,
        repository.squad,
        repository.matchHistory,
        repository.leagueStandings,
        repository.settings
    ) { profile, squad, history, standings, settings ->
        RepoSnapshot(profile, squad, history, standings, settings)
    }

    private val localFlow = combine(
        _showSplash,
        _selectedTab,
        _activeEngine,
        _lastMatchResult,
        _revealedPackCards
    ) { splash, tab, engine, result, pack ->
        LocalSnapshot(splash, tab, engine, result, pack)
    }

    val uiState: StateFlow<MainUiState> = combine(
        repoFlow,
        localFlow,
        _cupState,
        _gamepadConnected,
        _toastMessage
    ) { repo, local, cup, gamepad, toast ->
        val formation = Formation.entries.firstOrNull { it.code == repo.profile.formationCode } ?: Formation.F_433
        val today = currentEpochDay()
        // Keep audio engines synced with user settings
        soundEngine.sfxEnabled = repo.settings.sfxEnabled
        soundEngine.menuMusicEnabled = repo.settings.menuMusicEnabled && local.activeEngine == null && !local.showSplash
        commentaryEngine.enabled = repo.settings.commentaryEnabled
        commentaryEngine.setLanguage(if (repo.settings.languageCode == "ar") AppLanguage.AR else AppLanguage.EN)

        MainUiState(
            showSplash = local.showSplash,
            selectedTab = local.selectedTab,
            profile = repo.profile,
            squad = repo.squad,
            matchHistory = repo.history,
            leagueStandings = repo.standings,
            settings = repo.settings,
            teamOvr = KrasRepository.calculateTeamOvr(repo.squad),
            teamChemistry = KrasRepository.calculateChemistry(repo.squad, formation),
            canClaimDaily = repo.profile.lastDailyClaimDay < today,
            activeEngine = local.activeEngine,
            lastMatchResult = local.lastResult,
            revealedPackCards = local.revealedPack,
            cupState = cup,
            gamepadConnected = gamepad,
            toastMessage = toast
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MainUiState()
    )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }
    }

    fun finishSplash() {
        _showSplash.value = false
        if (uiState.value.settings.menuMusicEnabled) {
            soundEngine.startMenuMusic()
        }
    }

    fun selectTab(tab: MenuTab) {
        soundEngine.playUiClick()
        _selectedTab.value = tab
    }

    fun setGamepadConnected(connected: Boolean) {
        _gamepadConnected.value = connected
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun claimDailyReward() {
        viewModelScope.launch {
            val ok = repository.claimDailyReward(currentEpochDay())
            if (ok) {
                soundEngine.playPackRevealFanfare()
                _toastMessage.value = "+1,500 Coins!"
            }
        }
    }

    fun updateClubName(name: String) {
        viewModelScope.launch {
            repository.updateClubName(name)
            _cupState.value = buildInitialCup(name.trim().ifEmpty { "KRAS FC" })
            soundEngine.playUiClick()
        }
    }

    fun updateFormation(formation: Formation) {
        viewModelScope.launch {
            repository.updateFormation(formation)
            soundEngine.playUiClick()
        }
    }

    fun updateTactic(tactic: TeamTactic) {
        viewModelScope.launch {
            repository.updateTactic(tactic)
            soundEngine.playUiClick()
        }
    }

    fun swapPlayers(a: PlayerCardEntity, b: PlayerCardEntity) {
        viewModelScope.launch {
            repository.swapSquadPlayers(a, b)
            soundEngine.playUiClick()
        }
    }

    fun trainPlayer(player: PlayerCardEntity) {
        viewModelScope.launch {
            val ok = repository.trainPlayer(player)
            if (ok) {
                soundEngine.playPackRevealFanfare()
                _toastMessage.value = "${player.name} -> ${player.ovr + 1} OVR!"
            } else {
                _toastMessage.value = "Not enough coins or max 99 OVR"
            }
        }
    }

    fun buyMarketPlayer(template: OriginalClubCatalog.PlayerTemplate) {
        viewModelScope.launch {
            val ok = repository.buyMarketPlayer(template)
            if (ok) {
                soundEngine.playPackRevealFanfare()
                _toastMessage.value = "Signed ${template.name} (${template.ovr})!"
            } else {
                _toastMessage.value = "Not enough coins"
            }
        }
    }

    fun sellReservePlayer(player: PlayerCardEntity) {
        viewModelScope.launch {
            val gained = repository.sellReservePlayer(player)
            if (gained > 0) {
                soundEngine.playUiClick()
                _toastMessage.value = "Sold ${player.name} for +$gained"
            }
        }
    }

    fun openPack(packType: PackType) {
        viewModelScope.launch {
            val cards = repository.openPack(packType)
            if (cards != null) {
                soundEngine.playPackRevealFanfare()
                _revealedPackCards.value = cards
            } else {
                _toastMessage.value = "Not enough coins"
            }
        }
    }

    fun dismissPackReveal() {
        soundEngine.playUiClick()
        _revealedPackCards.value = null
    }

    // ==================== SETTINGS ====================

    fun setLanguage(lang: AppLanguage) = updateSettings { it.copy(languageCode = lang.code) }
    fun setGraphics(q: GraphicsQuality) = updateSettings { it.copy(graphicsQuality = q.name) }
    fun setTargetFps(f: TargetFps) = updateSettings { it.copy(targetFps = f.name) }
    fun setDifficulty(d: Difficulty) = updateSettings { it.copy(difficulty = d.name) }
    fun setCameraMode(c: CameraMode) = updateSettings { it.copy(cameraMode = c.name) }
    fun setJoystickSize(s: ControlSize) = updateSettings { it.copy(joystickSize = s.name) }
    fun setButtonSize(s: ControlSize) = updateSettings { it.copy(buttonSize = s.name) }
    fun setJoystickOffset(x: Float, y: Float) = updateSettings(playClick = false) {
        it.copy(joystickOffsetX = x.coerceIn(-40f, 60f), joystickOffsetY = y.coerceIn(-60f, 30f))
    }
    fun setButtonsOffset(x: Float, y: Float) = updateSettings(playClick = false) {
        it.copy(buttonsOffsetX = x.coerceIn(-60f, 40f), buttonsOffsetY = y.coerceIn(-60f, 30f))
    }
    fun resetControlPositions() = updateSettings {
        it.copy(joystickOffsetX = 0f, joystickOffsetY = 0f, buttonsOffsetX = 0f, buttonsOffsetY = 0f)
    }
    fun setSfxEnabled(v: Boolean) = updateSettings { it.copy(sfxEnabled = v) }
    fun setCommentaryEnabled(v: Boolean) = updateSettings { it.copy(commentaryEnabled = v) }
    fun setMenuMusicEnabled(v: Boolean) = updateSettings { it.copy(menuMusicEnabled = v) }

    private fun updateSettings(playClick: Boolean = true, transform: (SettingsEntity) -> SettingsEntity) {
        viewModelScope.launch {
            repository.updateSettings(transform)
            if (playClick) soundEngine.playUiClick()
        }
    }

    // ==================== MATCH LAUNCHING & MODES ====================

    fun startPlayableMatch(
        mode: GameMode,
        opponent: OpponentClub,
        weather: MatchWeather,
        timeOfDay: MatchTimeOfDay,
        halfDurationSeconds: Int,
        isManagerSim: Boolean = false,
        cupRoundIndex: Int = -1
    ) {
        val s = uiState.value
        val formation = Formation.entries.firstOrNull { it.code == s.profile.formationCode } ?: Formation.F_433
        val tactic = runCatching { TeamTactic.valueOf(s.profile.tacticName) }.getOrDefault(TeamTactic.BALANCED)
        val difficulty = runCatching { Difficulty.valueOf(s.settings.difficulty) }.getOrDefault(Difficulty.PROFESSIONAL)
        val camera = runCatching { CameraMode.valueOf(s.settings.cameraMode) }.getOrDefault(CameraMode.BROADCAST)
        val graphics = runCatching { GraphicsQuality.valueOf(s.settings.graphicsQuality) }.getOrDefault(GraphicsQuality.HIGH)
        val fps = runCatching { TargetFps.valueOf(s.settings.targetFps) }.getOrDefault(TargetFps.FPS_60)

        soundEngine.stopMenuMusic()
        _lastMatchResult.value = null

        val cfg = MatchConfig(
            mode = mode,
            homeClubName = s.profile.clubName,
            homeShortCode = s.profile.clubName.take(3).uppercase(),
            awayClub = opponent,
            homeFormation = formation,
            homeTactic = tactic,
            difficulty = difficulty,
            weather = weather,
            timeOfDay = timeOfDay,
            halfDurationSeconds = halfDurationSeconds,
            cameraMode = camera,
            graphicsQuality = graphics,
            targetFps = fps,
            homeSquad = s.squad,
            isManagerSimOnly = isManagerSim,
            cupRoundIndex = cupRoundIndex
        )

        val engine = FootballEngine(
            config = cfg,
            soundEngine = soundEngine,
            commentaryEngine = commentaryEngine,
            onMatchCompleted = { result ->
                onMatchFinished(result, opponent.id)
            }
        )
        _activeEngine.value = engine
    }

    fun simulateManagerMatch(opponent: OpponentClub) {
        val s = uiState.value
        val ovrDiff = (s.teamOvr + (s.teamChemistry - 70) / 10) - opponent.rating
        val tacticMod = when (runCatching { TeamTactic.valueOf(s.profile.tacticName) }.getOrDefault(TeamTactic.BALANCED)) {
            TeamTactic.ATTACKING -> 1
            TeamTactic.HIGH_PRESS -> 1
            else -> 0
        }
        val homeGoals = (Random.nextInt(0, 4) + if (ovrDiff > 2) 1 else 0 + tacticMod).coerceIn(0, 6)
        val awayGoals = (Random.nextInt(0, 3) + if (ovrDiff < -2) 1 else 0).coerceIn(0, 5)
        val starters = s.squad.filter { it.startingSlot in 0..10 }
        val motm = starters.maxByOrNull { it.ovr }?.name ?: "Viktor Krasnov"
        val coins = (if (homeGoals > awayGoals) 800 else if (homeGoals == awayGoals) 450 else 250) + homeGoals * 100

        val stats = MatchResultStats(
            mode = GameMode.MANAGER_MODE,
            homeTeamName = s.profile.clubName,
            awayTeamName = opponent.nameEn,
            homeGoals = homeGoals,
            awayGoals = awayGoals,
            homePossessionPct = (50 + ovrDiff).coerceIn(34, 68),
            homeShots = homeGoals * 3 + Random.nextInt(2, 7),
            awayShots = awayGoals * 3 + Random.nextInt(2, 6),
            homeShotsOnTarget = homeGoals + Random.nextInt(1, 5),
            awayShotsOnTarget = awayGoals + Random.nextInt(1, 4),
            homePassAccuracyPct = (80 + Random.nextInt(0, 14)).coerceAtMost(95),
            awayPassAccuracyPct = (76 + Random.nextInt(0, 14)).coerceAtMost(92),
            homeTackles = Random.nextInt(6, 16),
            awayTackles = Random.nextInt(6, 15),
            manOfTheMatchName = motm,
            manOfTheMatchRating = (7.4f + Random.nextFloat() * 1.8f).coerceAtMost(9.6f),
            coinsEarned = coins,
            playerRatings = starters.map { it.name to ((6.4f + Random.nextFloat() * 2.1f) * 10f).roundToInt() / 10f }
        )
        soundEngine.playWhistle(true)
        onMatchFinished(stats, opponent.id)
    }

    private fun onMatchFinished(result: MatchResultStats, awayClubId: String) {
        var cupWon = false
        if (result.mode == GameMode.CUP_TOURNAMENT && result.cupRoundIndex >= 0) {
            cupWon = advanceCupBracket(result.homeGoals, result.awayGoals)
        }
        viewModelScope.launch {
            repository.recordMatchResult(result, awayClubId, cupWon = cupWon)
        }
        _lastMatchResult.value = result
    }

    fun exitMatch() {
        _activeEngine.value?.release()
        _activeEngine.value = null
        _lastMatchResult.value = null
        if (uiState.value.settings.menuMusicEnabled) {
            soundEngine.startMenuMusic()
        }
    }

    fun dismissSimResult() {
        _lastMatchResult.value = null
    }

    fun resetLeagueSeason() {
        viewModelScope.launch {
            repository.resetLeagueSeason(uiState.value.profile.clubName)
            soundEngine.playUiClick()
        }
    }

    // ==================== CUP TOURNAMENT ====================

    fun startNewCup() {
        _cupState.value = buildInitialCup(uiState.value.profile.clubName)
        soundEngine.playUiClick()
    }

    fun currentCupOpponent(): OpponentClub {
        val cup = _cupState.value
        val userTie = cup.matchups.firstOrNull { it.round == cup.currentRound && it.homeClubId == "user_kras" }
        val oppId = userTie?.awayClubId ?: OriginalClubCatalog.opponentClubs.first().id
        return OriginalClubCatalog.opponentClubs.firstOrNull { it.id == oppId } ?: OriginalClubCatalog.opponentClubs.first()
    }

    private fun advanceCupBracket(userGoals: Int, oppGoals: Int): Boolean {
        val cup = _cupState.value
        val userWon = userGoals >= oppGoals // Ties resolved in user's favor on away/extra goal edge
        val round = cup.currentRound
        val updated = cup.matchups.map { m ->
            if (m.round == round && m.homeClubId == "user_kras") {
                m.copy(homeGoals = userGoals, awayGoals = oppGoals)
            } else m
        }.toMutableList()

        if (!userWon) {
            _cupState.value = cup.copy(eliminated = true, matchups = updated)
            return false
        }
        if (round >= 2) {
            _cupState.value = cup.copy(
                currentRound = 3,
                championName = uiState.value.profile.clubName,
                matchups = updated
            )
            return true
        }
        // Advance next round with a fresh AI opponent
        val nextOpponent = OriginalClubCatalog.opponentClubs[(round + 2) % OriginalClubCatalog.opponentClubs.size]
        updated.add(
            CupMatchup(
                round = round + 1,
                homeName = uiState.value.profile.clubName,
                awayName = nextOpponent.nameEn,
                homeClubId = "user_kras",
                awayClubId = nextOpponent.id
            )
        )
        _cupState.value = cup.copy(currentRound = round + 1, matchups = updated)
        return false
    }

    private fun buildInitialCup(clubName: String): CupTournamentState {
        val opps = OriginalClubCatalog.opponentClubs.shuffled()
        return CupTournamentState(
            currentRound = 0,
            eliminated = false,
            championName = null,
            matchups = listOf(
                CupMatchup(0, clubName, opps[0].nameEn, "user_kras", opps[0].id)
            )
        )
    }

    private fun currentEpochDay(): Long = System.currentTimeMillis() / 86_400_000L

    override fun onCleared() {
        super.onCleared()
        _activeEngine.value?.release()
        soundEngine.release()
        commentaryEngine.shutdown()
    }

    private data class RepoSnapshot(
        val profile: ClubProfileEntity,
        val squad: List<PlayerCardEntity>,
        val history: List<MatchHistoryEntity>,
        val standings: List<LeagueStandingEntity>,
        val settings: SettingsEntity
    )

    private data class LocalSnapshot(
        val showSplash: Boolean,
        val selectedTab: MenuTab,
        val activeEngine: FootballEngine?,
        val lastResult: MatchResultStats?,
        val revealedPack: List<PlayerCardEntity>?
    )
}
