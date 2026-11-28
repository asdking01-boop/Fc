package com.example.engine

import com.example.audio.CommentaryEngine
import com.example.audio.SoundEngine
import com.example.data.GameMode
import com.example.data.MatchConfig
import com.example.data.MatchResultStats
import com.example.data.OriginalClubCatalog
import com.example.data.PlayerCardEntity
import com.example.data.PlayerPosition
import com.example.data.PositionGroup
import com.example.data.TeamTactic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full real-time 11 vs 11 3D football match engine with:
 * - Realistic player acceleration, stamina, dribbling, skill moves, passing, through balls, shooting, finesse & power shots, crossing & heading, tackling & sliding
 * - Intelligent 5-tier AI for teammates, opponents, and goalkeepers
 * - Complete match rules: goals, celebrations, 4.5s slow-motion instant replays, offside, fouls, yellow/red cards, corners, throw-ins, free kicks, penalties
 * - Dedicated Penalty Shootout & Training Arena playable modes
 */
class FootballEngine(
    val config: MatchConfig,
    private val soundEngine: SoundEngine,
    private val commentaryEngine: CommentaryEngine,
    private val onMatchCompleted: (MatchResultStats) -> Unit
) {
    val input = ControlInput()
    val ball = BallState()
    val players = mutableListOf<MatchPlayer>()
    val trainingTargets = mutableListOf<TrainingTarget>()

    private val _hudState = MutableStateFlow(MatchHudState())
    val hudState: StateFlow<MatchHudState> = _hudState.asStateFlow()

    @Volatile var phase: MatchPhase = MatchPhase.STADIUM_INTRO
    @Volatile var isPaused: Boolean = false
    @Volatile var crowdExcitement: Float = 0.25f
    @Volatile var cameraShake: Float = 0f
    @Volatile var celebrationScorerIndex: Int = -1
    @Volatile var controlledHomeIndex: Int = 9

    var currentTactic: TeamTactic = config.homeTactic
    private var phaseTimer = 0f
    private var half = 1
    private var halfElapsedSec = 0f
    private var homeScore = 0
    private var awayScore = 0
    private var homeRedCards = 0
    private var awayRedCards = 0

    // Match statistics
    private var homePossessionSec = 1f
    private var awayPossessionSec = 1f
    private var homeShots = 0
    private var awayShots = 0
    private var homeShotsOnTarget = 0
    private var awayShotsOnTarget = 0
    private var homePassesAttempted = 1
    private var homePassesCompleted = 1
    private var awayPassesAttempted = 1
    private var awayPassesCompleted = 1
    private var homeTackles = 0
    private var awayTackles = 0

    // Charge meters for touch controls
    private var shootCharge = 0f
    private var passCharge = 0f
    private var finesseMode = false
    private var prevShootHeld = false
    private var prevPassHeld = false

    // Event banner state
    private var eventType = MatchEventType.NONE
    private var eventTitle = ""
    private var eventSubtitle = ""
    private var eventBannerTimer = 0f

    // Pending set piece state
    private var pendingSetPiece = SetPieceType.KICKOFF
    private var setPieceX = 0f
    private var setPieceZ = 0f
    private var setPieceForHome = true

    // Circular Instant Replay ring buffer (~4.5s at 30Hz snapshots = 135 frames)
    private val replayBuffer = ArrayDeque<ReplayFrame>(150)
    private var replayCaptureAccum = 0f
    private var replayPlaybackFrames: List<ReplayFrame> = emptyList()
    private var replayCursor = 0f
    @Volatile var activeReplayFrame: ReplayFrame? = null

    // Penalty Shootout state
    private var penaltyRound = 1
    private var isUserPenaltyShooter = true
    private val homePenalties = mutableListOf<Boolean?>()
    private val awayPenalties = mutableListOf<Boolean?>()
    private var penaltyWaitTimer = 0f
    private var penaltyAimZ = 0f
    private var penaltyGkDiveDir = 0f

    // Training Arena state
    private var trainingTargetsHit = 0
    private var trainingScore = 0

    // HUD throttling & FPS counter
    private var hudEmitAccum = 0f
    private var fpsFrames = 0
    private var fpsAccum = 0f
    private var measuredFps = config.targetFps.fps
    private var matchFinishedCallbackSent = false

    init {
        buildTeams()
        when (config.mode) {
            GameMode.PENALTY_SHOOTOUT -> initPenaltyShootout()
            GameMode.TRAINING_ARENA -> initTrainingArena()
            else -> initFullMatch()
        }
        publishHud()
    }

    private fun buildTeams() {
        players.clear()
        val homeCards = buildStartingCards(config.homeSquad, config.homeFormation.slots.size)
        config.homeFormation.slots.forEachIndexed { idx, slot ->
            val card = homeCards[idx]
            players.add(
                MatchPlayer(
                    index = idx,
                    isHome = true,
                    slotIndex = idx,
                    name = card.name,
                    jerseyNumber = card.jerseyNumber,
                    position = slot.position,
                    ovr = card.ovr,
                    pace = card.pace,
                    shooting = card.shooting,
                    passing = card.passing,
                    dribbling = card.dribbling,
                    defending = card.defending,
                    physical = card.physical,
                    homeNormX = slot.normX,
                    homeNormZ = slot.normZ,
                    skinToneIndex = idx % 4
                )
            )
        }

        val awayCards = OriginalClubCatalog.generateOpponentRoster(config.awayClub)
        config.awayClub.formation.slots.forEachIndexed { idx, slot ->
            val card = awayCards[idx]
            players.add(
                MatchPlayer(
                    index = 11 + idx,
                    isHome = false,
                    slotIndex = idx,
                    name = card.name,
                    jerseyNumber = card.jerseyNumber,
                    position = slot.position,
                    ovr = card.ovr,
                    pace = card.pace,
                    shooting = card.shooting,
                    passing = card.passing,
                    dribbling = card.dribbling,
                    defending = card.defending,
                    physical = card.physical,
                    homeNormX = -slot.normX, // Away defends +X, attacks -X
                    homeNormZ = -slot.normZ,
                    skinToneIndex = (idx + 2) % 4
                )
            )
        }
        controlledHomeIndex = 9
    }

    private fun buildStartingCards(squad: List<PlayerCardEntity>, count: Int): List<PlayerCardEntity> {
        val starters = squad.filter { it.startingSlot in 0 until count }.sortedBy { it.startingSlot }
        if (starters.size == count) return starters
        val defaults = OriginalClubCatalog.starterEntities().filter { it.startingSlot >= 0 }
        return List(count) { i -> starters.firstOrNull { it.startingSlot == i } ?: defaults[i] }
    }

    private fun initFullMatch() {
        phase = MatchPhase.STADIUM_INTRO
        phaseTimer = 4.2f
        placePlayersForKickoff(homeKickoff = true)
        ball.x = 0f; ball.y = PitchDimensions.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f; ball.ownerIndex = -1
        soundEngine.startStadiumCrowdBed()
    }

    private fun initPenaltyShootout() {
        phase = MatchPhase.PENALTY_AIMING
        penaltyRound = 1
        isUserPenaltyShooter = true
        homePenalties.clear()
        awayPenalties.clear()
        setupPenaltyTurn()
        soundEngine.startStadiumCrowdBed()
    }

    private fun initTrainingArena() {
        phase = MatchPhase.PLAYING
        trainingTargetsHit = 0
        trainingScore = 0
        // Position attacker + 2 teammates + opponent GK for 3D shooting & dribbling drills
        players.forEach { p ->
            if (p.index == 9) {
                p.x = 20f; p.z = 0f; p.facingAngle = 0f
            } else if (p.index == 8) {
                p.x = 24f; p.z = -12f; p.facingAngle = 0f
            } else if (p.index == 10) {
                p.x = 24f; p.z = 12f; p.facingAngle = 0f
            } else if (p.index == 11) { // Away GK
                p.x = PitchDimensions.HALF_LENGTH - 1.6f; p.z = 0f; p.facingAngle = Math.PI.toFloat()
            } else {
                p.x = if (p.isHome) -38f else -45f
                p.z = (p.slotIndex - 5) * 4f
                p.redCarded = true // Hide extra players in training drill
            }
        }
        controlledHomeIndex = 9
        resetTrainingBall()
        spawnTrainingTargets()
        soundEngine.startStadiumCrowdBed()
    }

    fun resetTrainingBall() {
        val p = players[9]
        p.x = 22f; p.z = 0f; p.vx = 0f; p.vz = 0f; p.facingAngle = 0f
        ball.x = 22.8f; ball.y = PitchDimensions.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f; ball.spinY = 0f
        ball.ownerIndex = 9
    }

    private fun spawnTrainingTargets() {
        trainingTargets.clear()
        trainingTargets.addAll(
            listOf(
                TrainingTarget(1, PitchDimensions.HALF_LENGTH - 0.3f, 1.85f, -2.85f, 0.78f),
                TrainingTarget(2, PitchDimensions.HALF_LENGTH - 0.3f, 1.85f, 2.85f, 0.78f),
                TrainingTarget(3, PitchDimensions.HALF_LENGTH - 0.3f, 0.72f, -2.6f, 0.75f),
                TrainingTarget(4, PitchDimensions.HALF_LENGTH - 0.3f, 0.72f, 2.6f, 0.75f)
            )
        )
    }

    fun skipIntro() {
        if (phase == MatchPhase.STADIUM_INTRO) {
            beginKickoffPlay()
        }
    }

    fun skipReplay() {
        if (phase == MatchPhase.INSTANT_REPLAY || phase == MatchPhase.GOAL_CELEBRATION) {
            activeReplayFrame = null
            finishGoalSequence()
        }
    }

    fun togglePause() {
        if (phase == MatchPhase.FULLTIME) return
        isPaused = !isPaused
        publishHud()
    }

    fun setTactic(tactic: TeamTactic) {
        currentTactic = tactic
        publishHud()
    }

    fun makeQuickSubstitution(slotToRefresh: Int) {
        val target = players.firstOrNull { it.isHome && it.slotIndex == slotToRefresh && !it.redCarded } ?: return
        target.stamina = 1.0f
        target.matchRating = max(target.matchRating, 6.8f)
        soundEngine.playUiClick()
        publishHud()
    }

    fun restartMatch() {
        homeScore = 0; awayScore = 0; half = 1; halfElapsedSec = 0f
        homeRedCards = 0; awayRedCards = 0
        homePossessionSec = 1f; awayPossessionSec = 1f
        homeShots = 0; awayShots = 0; homeShotsOnTarget = 0; awayShotsOnTarget = 0
        homePassesAttempted = 1; homePassesCompleted = 1
        awayPassesAttempted = 1; awayPassesCompleted = 1
        homeTackles = 0; awayTackles = 0
        matchFinishedCallbackSent = false
        isPaused = false
        replayBuffer.clear()
        activeReplayFrame = null
        buildTeams()
        when (config.mode) {
            GameMode.PENALTY_SHOOTOUT -> initPenaltyShootout()
            GameMode.TRAINING_ARENA -> initTrainingArena()
            else -> initFullMatch()
        }
        publishHud()
    }

    fun step(rawDt: Float) {
        val dt = rawDt.coerceIn(0.001f, 0.045f)

        // FPS tracker
        fpsFrames++
        fpsAccum += dt
        if (fpsAccum >= 0.5f) {
            measuredFps = (fpsFrames / fpsAccum).roundToInt().coerceAtLeast(15)
            fpsFrames = 0
            fpsAccum = 0f
        }

        if (isPaused) return

        if (cameraShake > 0f) cameraShake = (cameraShake - dt * 2.8f).coerceAtLeast(0f)
        if (eventBannerTimer > 0f) {
            eventBannerTimer -= dt
            if (eventBannerTimer <= 0f) {
                eventType = MatchEventType.NONE
                eventTitle = ""
                eventSubtitle = ""
            }
        }
        crowdExcitement = (crowdExcitement - dt * 0.12f).coerceAtLeast(0.22f)

        when (phase) {
            MatchPhase.STADIUM_INTRO -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) beginKickoffPlay()
            }
            MatchPhase.KICKOFF_WAIT -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) {
                    phase = MatchPhase.PLAYING
                    soundEngine.playWhistle(false)
                }
            }
            MatchPhase.SET_PIECE -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) executePendingSetPiece()
            }
            MatchPhase.GOAL_CELEBRATION -> {
                updateCelebration(dt)
            }
            MatchPhase.INSTANT_REPLAY -> {
                updateReplayPlayback(dt)
            }
            MatchPhase.HALFTIME -> {
                phaseTimer -= dt
                if (phaseTimer <= 0f) startSecondHalf()
            }
            MatchPhase.PLAYING -> {
                if (config.mode == GameMode.TRAINING_ARENA) {
                    stepTrainingPlay(dt)
                } else {
                    stepLiveMatch(dt)
                }
            }
            MatchPhase.PENALTY_AIMING, MatchPhase.PENALTY_FLIGHT, MatchPhase.PENALTY_RESULT -> {
                stepPenaltyShootout(dt)
            }
            MatchPhase.FULLTIME -> { /* Match finished */ }
        }

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.05f) {
            hudEmitAccum = 0f
            publishHud()
        }
    }

    private fun beginKickoffPlay() {
        phase = MatchPhase.PLAYING
        soundEngine.playWhistle(false)
        showBanner(MatchEventType.KICKOFF, config.homeClubName, "vs ${config.awayClub.nameEn}", 2.0f)
        commentaryEngine.announceKickoff(config.homeClubName, config.awayClub.nameEn)
    }

    private fun stepLiveMatch(dt: Float) {
        // Advance match clock
        halfElapsedSec += dt
        if (halfElapsedSec >= config.halfDurationSeconds) {
            if (half == 1) {
                phase = MatchPhase.HALFTIME
                phaseTimer = 3.2f
                soundEngine.playWhistle(true)
                showBanner(MatchEventType.HALFTIME, "$homeScore - $awayScore", config.homeClubName, 3.0f)
                commentaryEngine.announceHalftime(homeScore, awayScore)
                return
            } else {
                concludeMatch()
                return
            }
        }

        // Track possession
        if (ball.ownerIndex >= 0) {
            if (players[ball.ownerIndex].isHome) homePossessionSec += dt else awayPossessionSec += dt
        } else if (ball.lastTouchTeam == 0) {
            homePossessionSec += dt * 0.5f
        } else {
            awayPossessionSec += dt * 0.5f
        }

        processUserControls(dt)
        updateAllPlayers(dt, trainingMode = false)
        FootballPhysicsAndRules.resolvePlayerCollisions(players)

        val boundaryEvent = FootballPhysicsAndRules.stepBallPhysics(ball, dt, config.weather, trainingMode = false)
        handleBoundaryEvent(boundaryEvent)

        if (phase == MatchPhase.PLAYING) {
            handleBallPickupAndIntercepts()
            captureReplayFrame(dt)
        }
    }

    private fun stepTrainingPlay(dt: Float) {
        processUserControls(dt)
        updateAllPlayers(dt, trainingMode = true)
        val ev = FootballPhysicsAndRules.stepBallPhysics(ball, dt, config.weather, trainingMode = true)
        if (ev is FootballPhysicsAndRules.BallBoundaryEvent.GoalScored && ev.scoringTeamIsHome) {
            trainingScore += 150
            crowdExcitement = 0.9f
            soundEngine.playGoalCelebration()
            showBanner(MatchEventType.GOAL, "+150 PTS", players[9].name, 1.5f)
            resetTrainingBall()
            return
        } else if (ev is FootballPhysicsAndRules.BallBoundaryEvent.PostClang) {
            soundEngine.playPostClang()
        }

        // Check shooting targets hit
        var allHit = true
        for (i in trainingTargets.indices) {
            val t = trainingTargets[i]
            if (!t.hit) {
                val dist = hypot(hypot(ball.x - t.x, ball.y - t.y), ball.z - t.z)
                if (dist <= t.radius + PitchDimensions.BALL_RADIUS + 0.25f) {
                    trainingTargets[i] = t.copy(hit = true)
                    trainingTargetsHit++
                    trainingScore += 300
                    soundEngine.playPostClang()
                    soundEngine.playCrowdOoh()
                    showBanner(MatchEventType.GOAL, "TARGET HIT! +300", "", 1.4f)
                } else {
                    allHit = false
                }
            }
        }
        if (allHit && trainingTargets.isNotEmpty()) {
            spawnTrainingTargets()
        }
        handleBallPickupAndIntercepts()
    }

    private fun processUserControls(dt: Float) {
        val userHasBall = (ball.ownerIndex in 0..10)
        if (userHasBall) {
            controlledHomeIndex = ball.ownerIndex
        } else if (input.switchPressed) {
            input.switchPressed = false
            switchToBestDefender()
        } else {
            // Auto-switch if current player is very far from ball and another home outfielder is right next to it
            val cur = players[controlledHomeIndex]
            val curDist = hypot(cur.x - ball.x, cur.z - ball.z)
            if (curDist > 16f) {
                val nearest = findNearestOutfielder(isHome = true, excludeIdx = -1)
                if (nearest != null && hypot(nearest.x - ball.x, nearest.z - ball.z) < curDist - 5f) {
                    controlledHomeIndex = nearest.index
                }
            }
        }

        val active = players[controlledHomeIndex]
        if (active.redCarded) {
            switchToBestDefender()
            return
        }

        if (userHasBall && active.index == ball.ownerIndex) {
            // --- ATTACKING CONTROLS ---
            if (input.skillPressed && active.skillTimer <= 0f) {
                input.skillPressed = false
                active.skillTimer = 0.45f
                active.stamina = (active.stamina - 0.08f).coerceAtLeast(0.05f)
                val boostX = cos(active.facingAngle) * 11.5f
                val boostZ = sin(active.facingAngle) * 11.5f
                active.vx = boostX
                active.vz = boostZ
                showBanner(MatchEventType.SKILL_MOVE, "SKILL BURST!", active.name, 0.9f)
            } else {
                input.skillPressed = false
            }

            // Shoot / Finesse charge & release
            val shootingNow = input.shootHeld || input.finesseHeld
            if (shootingNow) {
                finesseMode = input.finesseHeld
                shootCharge = (shootCharge + dt * 1.45f).coerceAtMost(1f)
            } else if (prevShootHeld && shootCharge > 0.03f) {
                performShot(active, shootCharge, isFinesse = finesseMode)
                shootCharge = 0f
                finesseMode = false
            }
            prevShootHeld = shootingNow

            // Short / Lofted Pass charge & release
            if (input.passHeld) {
                passCharge = (passCharge + dt * 1.5f).coerceAtMost(1f)
            } else if (prevPassHeld && passCharge > 0.03f) {
                performPass(active, passCharge, isThrough = false)
                passCharge = 0f
            }
            prevPassHeld = input.passHeld

            // Through ball instant release
            if (input.throughPressed) {
                input.throughPressed = false
                performPass(active, power = 0.62f, isThrough = true)
            }
            input.tacklePressed = false
            input.slidePressed = false
        } else {
            // --- DEFENDING CONTROLS ---
            shootCharge = 0f
            passCharge = 0f
            prevShootHeld = false
            prevPassHeld = false
            input.throughPressed = false
            input.skillPressed = false

            if (input.tacklePressed) {
                input.tacklePressed = false
                attemptTackle(active, isSlide = false)
            }
            if (input.slidePressed && active.slideTimer <= 0f) {
                input.slidePressed = false
                attemptTackle(active, isSlide = true)
            }
            // Allow one-touch header/volley if user presses Shoot while loose ball is airborne nearby
            if (input.shootHeld && hypot(active.x - ball.x, active.z - ball.z) < 2.4f && ball.ownerIndex == -1) {
                performVolleyOrHeader(active)
            }
        }
    }

    private fun performShot(shooter: MatchPlayer, power: Float, isFinesse: Boolean) {
        val goalX = if (shooter.isHome) PitchDimensions.HALF_LENGTH else -PitchDimensions.HALF_LENGTH
        val aimZ = if (abs(input.moveZ) > 0.15f && shooter.isHome) {
            (input.moveZ * (PitchDimensions.GOAL_HALF_WIDTH - 0.45f)).coerceIn(-3.5f, 3.5f)
        } else {
            val oppGk = players[if (shooter.isHome) 11 else 0]
            if (oppGk.z > 0f) -2.75f else 2.75f
        }
        val dx = goalX - shooter.x
        val dz = aimZ - shooter.z
        val dist = hypot(dx, dz).coerceAtLeast(1f)

        val shootSkill = shooter.shooting / 100f
        val inaccuracy = (1f - shootSkill) * 1.6f * (if (power > 0.85f) 1.35f else 0.7f)
        val jitterZ = (Random.nextFloat() * 2f - 1f) * inaccuracy

        val isPowerShot = power >= 0.76f && !isFinesse
        val baseSpeed = when {
            isPowerShot -> 28f + power * 10f
            isFinesse -> 20f + power * 8f
            else -> 19f + power * 12f
        }

        val nx = dx / dist
        val nz = (dz + jitterZ) / dist
        val norm = hypot(nx, nz).coerceAtLeast(0.01f)

        ball.ownerIndex = -1
        ball.pickupCooldown = 0.22f
        ball.lastTouchTeam = if (shooter.isHome) 0 else 1
        ball.lastTouchPlayerIndex = shooter.index
        ball.lastPassWasAttacking = false

        ball.vx = (nx / norm) * baseSpeed
        ball.vz = (nz / norm) * baseSpeed
        ball.vy = when {
            isFinesse -> 3.8f + power * 4.5f
            isPowerShot -> 2.6f + power * 4.2f
            else -> 2.1f + power * 5.8f
        }
        ball.spinY = if (isFinesse) (if (aimZ >= 0f) -9.5f else 9.5f) else (Random.nextFloat() - 0.5f) * 2.2f

        shooter.facingAngle = atan2(ball.vz, ball.vx)
        shooter.kickAnimTimer = 0.34f
        soundEngine.playKick(if (isPowerShot) 1.0f else power)
        if (isPowerShot) cameraShake = 0.38f

        if (shooter.isHome) {
            homeShots++
            if (abs(aimZ + jitterZ) < PitchDimensions.GOAL_HALF_WIDTH) homeShotsOnTarget++
        } else {
            awayShots++
            if (abs(aimZ + jitterZ) < PitchDimensions.GOAL_HALF_WIDTH) awayShotsOnTarget++
        }
        crowdExcitement = max(crowdExcitement, 0.72f)
    }

    private fun performVolleyOrHeader(player: MatchPlayer) {
        ball.ownerIndex = player.index
        performShot(player, power = 0.72f, isFinesse = false)
    }

    private fun performPass(passer: MatchPlayer, power: Float, isThrough: Boolean) {
        val dirX: Float
        val dirZ: Float
        if (passer.isHome && hypot(input.moveX, input.moveZ) > 0.15f) {
            val mag = hypot(input.moveX, input.moveZ)
            dirX = input.moveX / mag
            dirZ = input.moveZ / mag
        } else {
            dirX = cos(passer.facingAngle)
            dirZ = sin(passer.facingAngle)
        }

        val target = findBestPassTarget(passer, dirX, dirZ, isThrough)
        val targetX: Float
        val targetZ: Float
        if (target != null) {
            val lead = if (isThrough) 7.5f else 1.8f
            val attackSign = if (passer.isHome) 1f else -1f
            targetX = (target.x + target.vx * 0.45f + if (isThrough) attackSign * lead else 0f)
                .coerceIn(-PitchDimensions.HALF_LENGTH + 3f, PitchDimensions.HALF_LENGTH - 3f)
            targetZ = (target.z + target.vz * 0.4f)
                .coerceIn(-PitchDimensions.HALF_WIDTH + 2f, PitchDimensions.HALF_WIDTH - 2f)
        } else {
            val dist = 12f + power * 18f
            targetX = passer.x + dirX * dist
            targetZ = passer.z + dirZ * dist
        }

        val dx = targetX - passer.x
        val dz = targetZ - passer.z
        val dist = hypot(dx, dz).coerceAtLeast(1f)
        val isLoftedCross = !isThrough && (power > 0.58f || dist > 26f)
        val speed = (if (isThrough) 18.5f else 14.5f) + (dist * 0.38f).coerceAtMost(13f) + power * 5f

        ball.ownerIndex = -1
        ball.pickupCooldown = 0.18f
        ball.lastTouchTeam = if (passer.isHome) 0 else 1
        ball.lastTouchPlayerIndex = passer.index
        ball.lastPasserIndex = passer.index
        ball.lastPassWasAttacking = if (passer.isHome) dx > 1.5f else dx < -1.5f
        ball.offsideDefenderX = FootballPhysicsAndRules.computeSecondLastDefenderX(players, passer.isHome)

        ball.vx = (dx / dist) * speed
        ball.vz = (dz / dist) * speed
        ball.vy = if (isLoftedCross) (6.4f + power * 3.8f) else (0.5f + power * 1.1f)
        ball.spinY = if (isLoftedCross) (if (passer.z > 0f) -5.5f else 5.5f) else 0f

        passer.facingAngle = atan2(dz, dx)
        passer.kickAnimTimer = 0.26f
        soundEngine.playKick(0.35f + power * 0.4f)

        if (passer.isHome) {
            homePassesAttempted++
            if (target != null && !target.redCarded) controlledHomeIndex = target.index
        } else {
            awayPassesAttempted++
        }
    }

    private fun findBestPassTarget(passer: MatchPlayer, dirX: Float, dirZ: Float, isThrough: Boolean): MatchPlayer? {
        var best: MatchPlayer? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for (p in players) {
            if (p.isHome != passer.isHome || p.index == passer.index || p.redCarded) continue
            if (p.position == PlayerPosition.GK && isThrough) continue
            val dx = p.x - passer.x
            val dz = p.z - passer.z
            val dist = hypot(dx, dz)
            if (dist < 3.5f || dist > 46f) continue
            val alignment = (dx * dirX + dz * dirZ) / dist
            if (alignment < 0.25f) continue
            val forwardBonus = if (isThrough) {
                val attackSign = if (passer.isHome) 1f else -1f
                if (dx * attackSign > 0f) 0.7f else -0.5f
            } else 0f
            val score = alignment * 2.4f - (dist / 48f) + forwardBonus
            if (score > bestScore) {
                bestScore = score
                best = p
            }
        }
        return best
    }

    private fun attemptTackle(tackler: MatchPlayer, isSlide: Boolean) {
        if (isSlide) {
            tackler.slideTimer = 0.48f
            val lungeSpeed = 12.8f
            tackler.vx = cos(tackler.facingAngle) * lungeSpeed
            tackler.vz = sin(tackler.facingAngle) * lungeSpeed
            soundEngine.playSlideTackle()
        } else {
            tackler.kickAnimTimer = 0.22f
        }

        val reach = if (isSlide) 2.55f else 1.85f
        val carrier = if (ball.ownerIndex >= 0) players[ball.ownerIndex] else null
        if (carrier != null && carrier.isHome != tackler.isHome) {
            val dist = hypot(carrier.x - tackler.x, carrier.z - tackler.z)
            if (dist <= reach) {
                // Evaluate clean tackle vs foul from behind
                val fromBehind = cos(tackler.facingAngle) * cos(carrier.facingAngle) +
                    sin(tackler.facingAngle) * sin(carrier.facingAngle) > 0.55f
                val foulChance = when {
                    isSlide && fromBehind -> 0.44f
                    isSlide -> 0.16f
                    else -> 0.06f
                }
                val defAdvantage = (tackler.defending - carrier.dribbling) * 0.004f
                if (Random.nextFloat() < (foulChance - defAdvantage).coerceIn(0.03f, 0.55f) && config.mode != GameMode.TRAINING_ARENA) {
                    awardFoul(tackler, carrier, isSlide)
                    return
                }
                // Clean dispossession!
                ball.ownerIndex = tackler.index
                ball.lastTouchTeam = if (tackler.isHome) 0 else 1
                ball.lastTouchPlayerIndex = tackler.index
                carrier.stunTimer = 0.55f
                tackler.tacklesWon++
                tackler.matchRating = (tackler.matchRating + 0.25f).coerceAtMost(9.9f)
                if (tackler.isHome) homeTackles++ else awayTackles++
                soundEngine.playKick(0.45f)
            }
        } else if (ball.ownerIndex == -1 && hypot(ball.x - tackler.x, ball.z - tackler.z) <= reach) {
            ball.ownerIndex = tackler.index
            ball.lastTouchTeam = if (tackler.isHome) 0 else 1
            ball.lastTouchPlayerIndex = tackler.index
        }
    }

    private fun awardFoul(fouler: MatchPlayer, victim: MatchPlayer, recklessSlide: Boolean) {
        soundEngine.playWhistle(true)
        victim.stunTimer = 0.7f
        val inBox = FootballPhysicsAndRules.isInsidePenaltyBox(victim.x, victim.z, defendedByHome = fouler.isHome)

        var cardLabel: String? = null
        if (recklessSlide || Random.nextFloat() < 0.25f) {
            fouler.yellowCards++
            if (fouler.yellowCards >= 2) {
                fouler.redCarded = true
                if (fouler.isHome) homeRedCards++ else awayRedCards++
                cardLabel = "RED"
                showBanner(MatchEventType.RED_CARD, fouler.name, "SENT OFF", 2.4f)
            } else {
                cardLabel = "YELLOW"
                showBanner(MatchEventType.YELLOW_CARD, fouler.name, "BOOKED", 2.1f)
            }
        } else {
            showBanner(MatchEventType.FOUL, if (victim.isHome) config.homeClubName else config.awayClub.nameEn, "FREE KICK", 1.8f)
        }
        commentaryEngine.announceFoul(cardLabel)

        phase = MatchPhase.SET_PIECE
        phaseTimer = 1.65f
        setPieceForHome = victim.isHome
        if (inBox) {
            pendingSetPiece = SetPieceType.PENALTY_KICK
            setPieceX = if (victim.isHome) PitchDimensions.PENALTY_SPOT_X else -PitchDimensions.PENALTY_SPOT_X
            setPieceZ = 0f
            showBanner(MatchEventType.PENALTY_KICK, if (victim.isHome) config.homeClubName else config.awayClub.nameEn, "SPOT KICK", 2.2f)
        } else {
            pendingSetPiece = SetPieceType.FREE_KICK
            setPieceX = victim.x.coerceIn(-PitchDimensions.HALF_LENGTH + 5f, PitchDimensions.HALF_LENGTH - 5f)
            setPieceZ = victim.z.coerceIn(-PitchDimensions.HALF_WIDTH + 3f, PitchDimensions.HALF_WIDTH - 3f)
        }
    }

    private fun updateAllPlayers(dt: Float, trainingMode: Boolean) {
        val diff = config.difficulty
        for (p in players) {
            if (p.redCarded) continue
            if (p.kickAnimTimer > 0f) p.kickAnimTimer = (p.kickAnimTimer - dt).coerceAtLeast(0f)
            if (p.slideTimer > 0f) p.slideTimer = (p.slideTimer - dt).coerceAtLeast(0f)
            if (p.skillTimer > 0f) p.skillTimer = (p.skillTimer - dt).coerceAtLeast(0f)
            if (p.diveTimer > 0f) p.diveTimer = (p.diveTimer - dt).coerceAtLeast(0f)
            if (p.stunTimer > 0f) {
                p.stunTimer = (p.stunTimer - dt).coerceAtLeast(0f)
                p.vx *= 0.85f; p.vz *= 0.85f
                continue
            }

            if (p.slideTimer > 0f) {
                p.x += p.vx * dt
                p.z += p.vz * dt
                p.vx *= (1f - 2.6f * dt).coerceAtLeast(0f)
                p.vz *= (1f - 2.6f * dt).coerceAtLeast(0f)
                clampPlayerToPitch(p)
                continue
            }

            if (p.position == PlayerPosition.GK) {
                updateGoalkeeperAI(p, dt)
            } else if (p.isHome && p.index == controlledHomeIndex && !config.isManagerSimOnly) {
                updateUserControlledPlayer(p, dt)
            } else {
                updateOutfieldAI(p, dt, diff.aiSpeedMul, trainingMode)
            }

            // Apply velocity & running stride animation
            p.x += p.vx * dt
            p.z += p.vz * dt
            clampPlayerToPitch(p)

            val speed = hypot(p.vx, p.vz)
            if (speed > 0.35f) {
                p.animPhase += speed * dt * 1.45f
                val targetAngle = atan2(p.vz, p.vx)
                p.facingAngle = FootballPhysicsAndRules.lerpAngle(p.facingAngle, targetAngle, dt * 12f)
            }

            // Keep ball naturally synchronized with dribbler's foot-to-ball stride contact (or GK's hands!)
            if (ball.ownerIndex == p.index) {
                val prevBx = ball.x
                val prevBz = ball.z
                if (p.position == PlayerPosition.GK) {
                    // Goalkeeper cradles the 22cm ball securely in gloved hands at chest height
                    val holdDist = 0.34f
                    val targetBx = p.x + cos(p.facingAngle) * holdDist
                    val targetBz = p.z + sin(p.facingAngle) * holdDist
                    ball.x += (targetBx - ball.x) * (dt * 20f).coerceAtMost(1f)
                    ball.z += (targetBz - ball.z) * (dt * 20f).coerceAtMost(1f)
                    ball.y += (1.16f - ball.y) * (dt * 18f).coerceAtMost(1f)
                    ball.vx = p.vx
                    ball.vz = p.vz
                    ball.vy = 0f
                } else {
                    // Realistic foot-to-ball dribbling cadence: subtle push forward on each stride strike
                    val speedNorm = (speed / 9.5f).coerceIn(0f, 1f)
                    val strideTouch = (0.5f + 0.5f * sin(p.animPhase)) * speedNorm
                    val leadDist = 0.38f + speedNorm * 0.16f + strideTouch * 0.18f
                    // Subtle right/left instep lateral weaving synced to stride
                    val lateralFoot = cos(p.animPhase * 0.5f) * 0.085f * speedNorm
                    val fwdX = cos(p.facingAngle)
                    val fwdZ = sin(p.facingAngle)
                    val rightX = -fwdZ
                    val rightZ = fwdX
                    val targetBx = p.x + fwdX * leadDist + rightX * lateralFoot
                    val targetBz = p.z + fwdZ * leadDist + rightZ * lateralFoot
                    val followRate = (16f + strideTouch * 12f) * dt
                    ball.x += (targetBx - ball.x) * followRate.coerceAtMost(1f)
                    ball.z += (targetBz - ball.z) * followRate.coerceAtMost(1f)
                    ball.y = PitchDimensions.BALL_RADIUS
                    ball.vx = p.vx
                    ball.vz = p.vz
                    ball.vy = 0f
                    val dxBall = ball.x - prevBx
                    val dzBall = ball.z - prevBz
                    ball.rotZ -= dxBall / PitchDimensions.BALL_RADIUS
                    ball.rotX += dzBall / PitchDimensions.BALL_RADIUS
                }
            }
        }
    }

    private fun updateUserControlledPlayer(p: MatchPlayer, dt: Float) {
        val joyX = input.moveX
        val joyZ = input.moveZ
        val mag = hypot(joyX, joyZ).coerceAtMost(1f)
        val sprinting = input.sprintHeld && mag > 0.2f && p.stamina > 0.08f
        if (sprinting) {
            p.stamina = (p.stamina - dt * 0.14f).coerceAtLeast(0.02f)
        } else {
            p.stamina = (p.stamina + dt * 0.08f).coerceAtMost(1f)
        }

        val paceBase = 6.2f + (p.pace / 100f) * 3.4f
        val fatigueMul = 0.78f + p.stamina * 0.22f
        val dribblePenalty = if (ball.ownerIndex == p.index) 0.93f else 1.0f
        val sprintMul = if (sprinting) 1.32f else 1.0f
        val maxSpeed = paceBase * fatigueMul * dribblePenalty * sprintMul

        val targetVx = if (mag > 0.08f) (joyX / max(mag, 0.001f)) * mag * maxSpeed else 0f
        val targetVz = if (mag > 0.08f) (joyZ / max(mag, 0.001f)) * mag * maxSpeed else 0f

        val accel = 11.5f * dt
        p.vx += (targetVx - p.vx) * accel.coerceAtMost(1f)
        p.vz += (targetVz - p.vz) * accel.coerceAtMost(1f)
    }

    private fun updateOutfieldAI(p: MatchPlayer, dt: Float, aiSpeedMul: Float, trainingMode: Boolean) {
        val teamHasBall = (ball.ownerIndex >= 0 && players[ball.ownerIndex].isHome == p.isHome)
        val attackSign = if (p.isHome) 1f else -1f

        // If this AI player currently holds the ball, execute intelligent football decisions!
        if (ball.ownerIndex == p.index) {
            updateBallCarrierAI(p, dt, aiSpeedMul)
            return
        }

        val tacticShiftX = if (p.isHome) {
            when (currentTactic) {
                TeamTactic.ATTACKING -> 8.5f
                TeamTactic.DEFENSIVE -> -8.5f
                TeamTactic.HIGH_PRESS -> 5.0f
                TeamTactic.BALANCED -> 0f
            }
        } else 0f

        // Compute dynamic formation anchor shifted toward ball position
        val anchorX = p.homeNormX * PitchDimensions.HALF_LENGTH + ball.x * 0.38f + tacticShiftX +
            if (teamHasBall) attackSign * 8.5f else -attackSign * 6.5f
        val anchorZ = p.homeNormZ * PitchDimensions.HALF_WIDTH + ball.z * 0.26f

        var targetX = anchorX.coerceIn(-PitchDimensions.HALF_LENGTH + 4f, PitchDimensions.HALF_LENGTH - 4f)
        var targetZ = anchorZ.coerceIn(-PitchDimensions.HALF_WIDTH + 3f, PitchDimensions.HALF_WIDTH - 3f)
        var wantsSprint = false

        val distToBall = hypot(ball.x - p.x, ball.z - p.z)
        val isClosestOnTeam = isClosestOutfielderOnTeam(p)

        if (trainingMode && p.isHome) {
            // Support teammates stay open for passes in Training Arena
            targetX = 28f
            targetZ = if (p.index == 8) -13f else 13f
        } else if (!teamHasBall && isClosestOnTeam) {
            // Active pressing defender chases the ball carrier or loose ball
            targetX = ball.x + ball.vx * 0.18f
            targetZ = ball.z + ball.vz * 0.18f
            wantsSprint = distToBall > 3.5f

            // AI tackles when close to opposing ball carrier
            p.aiDecisionCooldown -= dt
            if (ball.ownerIndex >= 0 && players[ball.ownerIndex].isHome != p.isHome && distToBall < 1.9f && p.aiDecisionCooldown <= 0f) {
                p.aiDecisionCooldown = 1.25f - config.difficulty.aiReaction * 0.55f
                if (Random.nextFloat() < config.difficulty.aiReaction) {
                    val useSlide = Random.nextFloat() < 0.22f
                    attemptTackle(p, isSlide = useSlide)
                }
            }
        } else if (teamHasBall && p.position.roleGroup == PositionGroup.FWD) {
            // Intelligent attacking runs into space behind defenders!
            val offsideLine = FootballPhysicsAndRules.computeSecondLastDefenderX(players, p.isHome)
            val runX = if (p.isHome) {
                min(offsideLine - 1.2f, PitchDimensions.HALF_LENGTH - 5f)
            } else {
                max(offsideLine + 1.2f, -PitchDimensions.HALF_LENGTH + 5f)
            }
            targetX = (anchorX * 0.45f + runX * 0.55f)
            wantsSprint = abs(ball.x - p.x) < 28f
        }

        val dx = targetX - p.x
        val dz = targetZ - p.z
        val dist = hypot(dx, dz)

        val baseSpeed = (5.6f + (p.pace / 100f) * 3.1f) * (if (p.isHome) 0.96f else aiSpeedMul)
        val speed = if (dist < 0.7f) 0f else if (wantsSprint && p.stamina > 0.15f) baseSpeed * 1.22f else baseSpeed * 0.88f

        if (wantsSprint && speed > 0.5f) {
            p.stamina = (p.stamina - dt * 0.08f).coerceAtLeast(0.1f)
        } else {
            p.stamina = (p.stamina + dt * 0.06f).coerceAtMost(1f)
        }

        val tvx = if (dist > 0.3f) (dx / dist) * speed else 0f
        val tvz = if (dist > 0.3f) (dz / dist) * speed else 0f
        val accel = (8.5f * dt).coerceAtMost(1f)
        p.vx += (tvx - p.vx) * accel
        p.vz += (tvz - p.vz) * accel
    }

    private fun updateBallCarrierAI(p: MatchPlayer, dt: Float, aiSpeedMul: Float) {
        val goalX = if (p.isHome) PitchDimensions.HALF_LENGTH else -PitchDimensions.HALF_LENGTH
        val dxGoal = goalX - p.x
        val dzGoal = -p.z * 0.45f
        val distGoal = hypot(dxGoal, dzGoal).coerceAtLeast(1f)

        // Move toward opponent goal while weaving slightly away from nearest defender
        var steerX = dxGoal / distGoal
        var steerZ = dzGoal / distGoal
        val nearestOpp = players.filter { it.isHome != p.isHome && !it.redCarded }
            .minByOrNull { hypot(it.x - p.x, it.z - p.z) }
        val oppDist = if (nearestOpp != null) hypot(nearestOpp.x - p.x, nearestOpp.z - p.z) else 99f
        if (nearestOpp != null && oppDist < 6.5f) {
            steerZ += sign(p.z - nearestOpp.z + 0.01f) * 0.65f
        }
        val norm = hypot(steerX, steerZ).coerceAtLeast(0.01f)
        val speed = (6.0f + (p.pace / 100f) * 2.8f) * (if (p.isHome) 0.98f else aiSpeedMul)
        p.vx += ((steerX / norm) * speed - p.vx) * (9f * dt).coerceAtMost(1f)
        p.vz += ((steerZ / norm) * speed - p.vz) * (9f * dt).coerceAtMost(1f)

        p.aiDecisionCooldown -= dt
        if (p.aiDecisionCooldown > 0f) return

        // Shoot when inside realistic striking zone
        if (distGoal < 23.5f && abs(p.z) < 17f) {
            p.aiDecisionCooldown = 0.9f
            val power = (0.55f + Random.nextFloat() * 0.35f) * config.difficulty.aiAccuracy.coerceIn(0.6f, 1.0f)
            performShot(p, power, isFinesse = Random.nextFloat() < 0.35f)
            return
        }

        // Intelligent passing decision when pressured or spotting a forward run
        if (oppDist < 4.8f || Random.nextFloat() < 0.045f) {
            p.aiDecisionCooldown = (1.15f - config.difficulty.aiReaction * 0.5f).coerceAtLeast(0.45f)
            val useThrough = distGoal < 38f && Random.nextFloat() < 0.38f
            performPass(p, power = 0.48f, isThrough = useThrough)
        }
    }

    private fun updateGoalkeeperAI(gk: MatchPlayer, dt: Float) {
        val ownGoalX = if (gk.isHome) -PitchDimensions.HALF_LENGTH else PitchDimensions.HALF_LENGTH
        val dirToPitch = if (gk.isHome) 1f else -1f

        // If GK catches/holds the ball, distribute upfield after brief beat!
        if (ball.ownerIndex == gk.index) {
            gk.vx *= 0.8f; gk.vz *= 0.8f
            gk.facingAngle = if (gk.isHome) 0f else Math.PI.toFloat()
            gk.aiDecisionCooldown -= dt
            if (gk.aiDecisionCooldown <= 0f) {
                gk.aiDecisionCooldown = 0.9f
                performPass(gk, power = 0.72f, isThrough = false)
            }
            return
        }

        val rushing = gk.isHome && input.gkRushHeld && ball.ownerIndex !in 0..10
        val targetX: Float
        val targetZ: Float
        if (rushing) {
            targetX = ball.x.coerceIn(ownGoalX, ownGoalX + dirToPitch * 18f).let {
                if (gk.isHome) ball.x.coerceIn(-PitchDimensions.HALF_LENGTH + 1f, -PitchDimensions.PENALTY_BOX_X + 2f)
                else ball.x.coerceIn(PitchDimensions.PENALTY_BOX_X - 2f, PitchDimensions.HALF_LENGTH - 1f)
            }
            targetZ = ball.z.coerceIn(-12f, 12f)
        } else {
            // Narrow shooting angle along goal mouth
            val ballDistFromGoal = abs(ball.x - ownGoalX)
            val stepOut = (1.6f + (1f - (ballDistFromGoal / 40f).coerceIn(0f, 1f)) * 2.8f)
            targetX = ownGoalX + dirToPitch * stepOut
            targetZ = (ball.z * 0.32f).coerceIn(-PitchDimensions.GOAL_HALF_WIDTH + 0.55f, PitchDimensions.GOAL_HALF_WIDTH - 0.55f)
        }

        // Check incoming fast shot to trigger cinematic GK dive!
        val ballComingAtGoal = if (gk.isHome) ball.vx < -9f else ball.vx > 9f
        val nearGoal = abs(ball.x - ownGoalX) < 15f
        if (ball.ownerIndex == -1 && ballComingAtGoal && nearGoal && gk.diveTimer <= 0f) {
            val timeToLine = abs((gk.x - ball.x) / ball.vx.coerceAtLeast(0.1f).let { if (abs(ball.vx) < 0.1f) 1f else ball.vx })
            val predictedZ = (ball.z + ball.vz * timeToLine).coerceIn(-PitchDimensions.GOAL_HALF_WIDTH, PitchDimensions.GOAL_HALF_WIDTH)
            val dz = predictedZ - gk.z
            val reflex = (gk.defending / 100f) * (if (gk.isHome) 0.92f else config.difficulty.gkReflex)
            if (abs(dz) > 0.65f && abs(dz) < 4.5f) {
                gk.diveTimer = 0.62f
                gk.diveDir = sign(dz)
                gk.diveHeight = ball.y.coerceIn(0.14f, 2.25f)
                gk.vz = gk.diveDir * (7.2f + reflex * 4.5f)
                gk.vx = 0f
            }
        }

        if (gk.diveTimer > 0f) {
            gk.vz *= (1f - 1.8f * dt).coerceAtLeast(0f)
        } else {
            val dx = targetX - gk.x
            val dz = targetZ - gk.z
            val dist = hypot(dx, dz)
            val speed = 7.4f + (gk.defending / 100f) * 2.4f
            gk.vx = if (dist > 0.15f) (dx / dist) * min(speed, dist * 8f) else 0f
            gk.vz = if (dist > 0.15f) (dz / dist) * min(speed, dist * 8f) else 0f
        }
        gk.facingAngle = atan2(ball.z - gk.z, ball.x - gk.x)
    }

    private fun handleBallPickupAndIntercepts() {
        if (ball.ownerIndex >= 0 || ball.pickupCooldown > 0f) return
        val ballSpeed = hypot(ball.vx, ball.vz)

        for (p in players) {
            if (p.redCarded || p.stunTimer > 0f) continue
            val isGk = p.position == PlayerPosition.GK
            val reach = if (isGk) (if (p.diveTimer > 0f) 1.95f else 1.45f) else 1.05f
            val maxHeight = if (isGk) 2.55f else 1.55f
            val dist = hypot(p.x - ball.x, p.z - ball.z)

            if (dist <= reach && ball.y <= maxHeight) {
                // Check Offside when an attacker receives teammate's forward pass
                if (config.mode != GameMode.TRAINING_ARENA && !isGk &&
                    ball.lastTouchPlayerIndex != p.index &&
                    FootballPhysicsAndRules.isReceiverOffside(p, ball)
                ) {
                    triggerOffside(p)
                    return
                }

                // Goalkeeper dramatic parry vs clean catch on blistering shots
                if (isGk && ballSpeed > 19f) {
                    val reflex = (p.defending / 100f) * (if (p.isHome) 0.94f else config.difficulty.gkReflex)
                    if (Random.nextFloat() < reflex * 0.78f) {
                        ball.vx = -ball.vx * 0.35f
                        ball.vz += (if (p.diveDir != 0f) p.diveDir else 1f) * 6.5f
                        ball.vy = 3.2f
                        ball.pickupCooldown = 0.28f
                        ball.lastTouchTeam = if (p.isHome) 0 else 1
                        p.matchRating = (p.matchRating + 0.35f).coerceAtMost(9.9f)
                        soundEngine.playKick(0.65f)
                        soundEngine.playCrowdOoh()
                        showBanner(MatchEventType.SAVE, "GREAT SAVE!", p.name, 1.4f)
                        commentaryEngine.announceSave()
                        return
                    } else {
                        continue // Shot beats the keeper!
                    }
                }

                // Record completed pass if teammate receives it
                if (ball.lastPasserIndex >= 0 && players[ball.lastPasserIndex].isHome == p.isHome && ball.lastPasserIndex != p.index) {
                    val passer = players[ball.lastPasserIndex]
                    passer.passesCompleted++
                    if (passer.isHome) homePassesCompleted++ else awayPassesCompleted++
                }

                ball.ownerIndex = p.index
                ball.lastTouchTeam = if (p.isHome) 0 else 1
                ball.lastTouchPlayerIndex = p.index
                ball.lastPassWasAttacking = false
                ball.spinY = 0f
                if (isGk) {
                    p.aiDecisionCooldown = 0.75f
                    if (ballSpeed > 11f) {
                        soundEngine.playCrowdOoh()
                        showBanner(MatchEventType.SAVE, "CAUGHT!", p.name, 1.2f)
                    }
                } else if (p.isHome) {
                    controlledHomeIndex = p.index
                }
                return
            }
        }
    }

    private fun triggerOffside(offender: MatchPlayer) {
        soundEngine.playWhistle(true)
        showBanner(MatchEventType.OFFSIDE, offender.name, "", 1.8f)
        commentaryEngine.announceOffside()
        phase = MatchPhase.SET_PIECE
        phaseTimer = 1.4f
        pendingSetPiece = SetPieceType.FREE_KICK
        setPieceForHome = !offender.isHome
        setPieceX = offender.x.coerceIn(-40f, 40f)
        setPieceZ = offender.z.coerceIn(-28f, 28f)
    }

    private fun handleBoundaryEvent(ev: FootballPhysicsAndRules.BallBoundaryEvent) {
        when (ev) {
            FootballPhysicsAndRules.BallBoundaryEvent.None -> Unit
            FootballPhysicsAndRules.BallBoundaryEvent.PostClang -> {
                soundEngine.playPostClang()
                soundEngine.playCrowdOoh()
                cameraShake = 0.28f
            }
            is FootballPhysicsAndRules.BallBoundaryEvent.GoalScored -> {
                onGoalScored(ev.scoringTeamIsHome)
            }
            is FootballPhysicsAndRules.BallBoundaryEvent.OutOfBounds -> {
                soundEngine.playWhistle(false)
                val eventLabel = when (ev.setPiece) {
                    SetPieceType.CORNER_KICK -> MatchEventType.CORNER_KICK
                    SetPieceType.THROW_IN -> MatchEventType.THROW_IN
                    SetPieceType.GOAL_KICK -> MatchEventType.GOAL_KICK
                    else -> MatchEventType.FREE_KICK
                }
                showBanner(
                    eventLabel,
                    if (ev.awardedToHome) config.homeClubName else config.awayClub.nameEn,
                    "",
                    1.5f
                )
                phase = MatchPhase.SET_PIECE
                phaseTimer = 1.25f
                pendingSetPiece = ev.setPiece
                setPieceX = ev.spotX
                setPieceZ = ev.spotZ
                setPieceForHome = ev.awardedToHome
            }
        }
    }

    private fun onGoalScored(homeScored: Boolean) {
        if (homeScored) homeScore++ else awayScore++
        crowdExcitement = 1.0f
        cameraShake = 0.55f
        soundEngine.playWhistle(false)
        soundEngine.playGoalCelebration()

        val scorer = players.getOrNull(ball.lastTouchPlayerIndex)
            ?.takeIf { it.isHome == homeScored }
            ?: players[if (homeScored) 9 else 20]
        scorer.goals++
        scorer.matchRating = (scorer.matchRating + 1.15f).coerceAtMost(9.9f)
        scorer.celebrateTimer = 3.2f
        celebrationScorerIndex = scorer.index

        val teamName = if (homeScored) config.homeClubName else config.awayClub.nameEn
        showBanner(MatchEventType.GOAL, "${scorer.name} (${currentMatchMinute()}')", teamName, 3.4f)
        commentaryEngine.announceGoal(scorer.name, teamName)

        // Freeze replay snapshot sequence
        replayPlaybackFrames = replayBuffer.toList()
        phase = MatchPhase.GOAL_CELEBRATION
        phaseTimer = 2.6f
    }

    private fun updateCelebration(dt: Float) {
        phaseTimer -= dt
        val scorer = players.getOrNull(celebrationScorerIndex)
        if (scorer != null) {
            scorer.celebrateTimer = (scorer.celebrateTimer - dt).coerceAtLeast(0f)
            // Scorer runs joyfully toward corner flag!
            val cornerX = if (scorer.isHome) 44f else -44f
            val cornerZ = 24f
            val dx = cornerX - scorer.x
            val dz = cornerZ - scorer.z
            val d = hypot(dx, dz).coerceAtLeast(0.1f)
            if (d > 2f) {
                scorer.x += (dx / d) * 6.2f * dt
                scorer.z += (dz / d) * 6.2f * dt
                scorer.facingAngle = atan2(dz, dx)
                scorer.animPhase += 10f * dt
            }
        }
        if (phaseTimer <= 0f) {
            if (replayPlaybackFrames.size > 15) {
                phase = MatchPhase.INSTANT_REPLAY
                replayCursor = 0f
                showBanner(MatchEventType.NONE, "", "", 0f)
            } else {
                finishGoalSequence()
            }
        }
    }

    private fun updateReplayPlayback(dt: Float) {
        // 0.55x cinematic slow-motion playback of the captured 30Hz keyframes
        replayCursor += dt * 16.5f
        val idx = replayCursor.toInt()
        if (idx >= replayPlaybackFrames.size) {
            activeReplayFrame = null
            finishGoalSequence()
        } else {
            activeReplayFrame = replayPlaybackFrames[idx]
        }
    }

    private fun finishGoalSequence() {
        val homeScoredLast = players.getOrNull(celebrationScorerIndex)?.isHome ?: true
        celebrationScorerIndex = -1
        replayBuffer.clear()
        placePlayersForKickoff(homeKickoff = !homeScoredLast)
        ball.x = 0f; ball.y = PitchDimensions.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f; ball.spinY = 0f
        ball.ownerIndex = if (homeScoredLast) 20 else 9
        if (!homeScoredLast) controlledHomeIndex = 9
        phase = MatchPhase.KICKOFF_WAIT
        phaseTimer = 0.85f
    }

    private fun executePendingSetPiece() {
        ball.x = setPieceX
        ball.y = PitchDimensions.BALL_RADIUS
        ball.z = setPieceZ
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f; ball.spinY = 0f
        ball.pickupCooldown = 0f

        val taker = when (pendingSetPiece) {
            SetPieceType.GOAL_KICK -> players[if (setPieceForHome) 0 else 11]
            SetPieceType.PENALTY_KICK -> players[if (setPieceForHome) 9 else 20]
            else -> findNearestOutfielder(setPieceForHome, -1) ?: players[if (setPieceForHome) 9 else 20]
        }

        // Clear opponents 9.15m back from set-piece spot
        for (p in players) {
            if (p.redCarded || p.index == taker.index) continue
            if (pendingSetPiece == SetPieceType.PENALTY_KICK && p.position == PlayerPosition.GK) {
                p.x = if (p.isHome) -PitchDimensions.HALF_LENGTH + 0.8f else PitchDimensions.HALF_LENGTH - 0.8f
                p.z = 0f
                continue
            }
            val dx = p.x - setPieceX
            val dz = p.z - setPieceZ
            val dist = hypot(dx, dz)
            if (dist < 8.5f) {
                val pushX = if (p.isHome) -1f else 1f
                p.x = (setPieceX + pushX * 9.5f).coerceIn(-PitchDimensions.HALF_LENGTH + 4f, PitchDimensions.HALF_LENGTH - 4f)
            }
        }

        taker.x = setPieceX + if (setPieceForHome) -0.8f else 0.8f
        taker.z = setPieceZ
        taker.facingAngle = if (setPieceForHome) 0f else Math.PI.toFloat()
        ball.ownerIndex = taker.index
        ball.lastTouchTeam = if (setPieceForHome) 0 else 1
        ball.lastTouchPlayerIndex = taker.index
        if (setPieceForHome && taker.position != PlayerPosition.GK) {
            controlledHomeIndex = taker.index
        }
        phase = MatchPhase.PLAYING
        soundEngine.playWhistle(false)
    }

    private fun startSecondHalf() {
        half = 2
        halfElapsedSec = 0f
        placePlayersForKickoff(homeKickoff = false)
        ball.x = 0f; ball.y = PitchDimensions.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f; ball.ownerIndex = 20
        phase = MatchPhase.KICKOFF_WAIT
        phaseTimer = 0.9f
        showBanner(MatchEventType.KICKOFF, "2ND HALF", "", 1.8f)
    }

    private fun placePlayersForKickoff(homeKickoff: Boolean) {
        for (p in players) {
            if (p.redCarded) continue
            val halfScale = 0.78f
            val baseX = p.homeNormX * PitchDimensions.HALF_LENGTH * halfScale
            p.x = if (p.isHome) min(baseX, -2.5f) else max(baseX, 2.5f)
            p.z = p.homeNormZ * PitchDimensions.HALF_WIDTH * 0.85f
            p.vx = 0f; p.vz = 0f
            p.facingAngle = if (p.isHome) 0f else Math.PI.toFloat()
            p.slideTimer = 0f; p.diveTimer = 0f; p.stunTimer = 0f
        }
        val kicker = players[if (homeKickoff) 9 else 20]
        kicker.x = if (homeKickoff) -0.9f else 0.9f
        kicker.z = 0f
        controlledHomeIndex = 9
    }

    // ==================== PENALTY SHOOTOUT ENGINE ====================

    private fun setupPenaltyTurn() {
        players.forEach { p ->
            p.redCarded = (p.index != 9 && p.index != 11 && p.index != 0 && p.index != 20)
            p.vx = 0f; p.vz = 0f; p.diveTimer = 0f; p.kickAnimTimer = 0f
        }
        val shooter = players[if (isUserPenaltyShooter) 9 else 20]
        val keeper = players[if (isUserPenaltyShooter) 11 else 0]
        players.forEach { if (it.index != shooter.index && it.index != keeper.index) it.redCarded = true }

        shooter.redCarded = false
        keeper.redCarded = false
        shooter.x = PitchDimensions.PENALTY_SPOT_X - 3.6f
        shooter.z = 0f
        shooter.facingAngle = 0f

        keeper.x = PitchDimensions.HALF_LENGTH - 0.55f
        keeper.z = 0f
        keeper.facingAngle = Math.PI.toFloat()

        ball.x = PitchDimensions.PENALTY_SPOT_X
        ball.y = PitchDimensions.BALL_RADIUS
        ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f; ball.spinY = 0f; ball.ownerIndex = -1
        shootCharge = 0f
        prevShootHeld = false
        penaltyAimZ = 0f
        penaltyGkDiveDir = 0f
        penaltyWaitTimer = 1.8f
        phase = MatchPhase.PENALTY_AIMING
    }

    private fun stepPenaltyShootout(dt: Float) {
        val shooter = players[if (isUserPenaltyShooter) 9 else 20]
        val keeper = players[if (isUserPenaltyShooter) 11 else 0]

        when (phase) {
            MatchPhase.PENALTY_AIMING -> {
                if (isUserPenaltyShooter) {
                    penaltyAimZ = (input.moveZ * 3.55f).coerceIn(-3.55f, 3.55f)
                    val holding = input.shootHeld || input.finesseHeld
                    if (holding) {
                        finesseMode = input.finesseHeld
                        shootCharge = (shootCharge + dt * 1.35f).coerceAtMost(1f)
                    } else if (prevShootHeld && shootCharge > 0.05f) {
                        launchPenaltyShot(shooter, keeper, penaltyAimZ, shootCharge, finesseMode)
                    }
                    prevShootHeld = holding
                } else {
                    // User controls goalkeeper dive direction with joystick!
                    if (abs(input.moveZ) > 0.25f) {
                        penaltyGkDiveDir = sign(input.moveZ)
                    }
                    penaltyWaitTimer -= dt
                    if (penaltyWaitTimer <= 0f) {
                        val aiAimZ = (Random.nextFloat() * 6.4f - 3.2f)
                        launchPenaltyShot(shooter, keeper, aiAimZ, power = 0.65f + Random.nextFloat() * 0.28f, isFinesse = Random.nextBoolean())
                    }
                }
            }
            MatchPhase.PENALTY_FLIGHT -> {
                // Move diving keeper
                if (keeper.diveTimer > 0f) {
                    keeper.diveTimer = (keeper.diveTimer - dt).coerceAtLeast(0f)
                    keeper.z = (keeper.z + keeper.vz * dt).coerceIn(-PitchDimensions.GOAL_HALF_WIDTH, PitchDimensions.GOAL_HALF_WIDTH)
                }
                val ev = FootballPhysicsAndRules.stepBallPhysics(ball, dt, config.weather, trainingMode = false)

                // Check GK save collision
                val distGk = hypot(ball.x - keeper.x, ball.z - keeper.z)
                if (distGk < 1.55f && ball.y < 2.4f && ball.vx > 0f) {
                    ball.vx = -ball.vx * 0.35f
                    ball.vz += keeper.diveDir * 5f
                    soundEngine.playKick(0.75f)
                    soundEngine.playCrowdOoh()
                    recordPenaltyOutcome(scored = false, label = "SAVED!")
                    return
                }

                when (ev) {
                    is FootballPhysicsAndRules.BallBoundaryEvent.GoalScored -> {
                        soundEngine.playGoalCelebration()
                        crowdExcitement = 1.0f
                        recordPenaltyOutcome(scored = true, label = "GOAL!")
                    }
                    FootballPhysicsAndRules.BallBoundaryEvent.PostClang -> {
                        soundEngine.playPostClang()
                        recordPenaltyOutcome(scored = false, label = "OFF THE WOODWORK!")
                    }
                    is FootballPhysicsAndRules.BallBoundaryEvent.OutOfBounds -> {
                        soundEngine.playCrowdOoh()
                        recordPenaltyOutcome(scored = false, label = "MISSED!")
                    }
                    else -> {
                        penaltyWaitTimer -= dt
                        if (penaltyWaitTimer <= 0f) recordPenaltyOutcome(scored = false, label = "SAVED!")
                    }
                }
            }
            MatchPhase.PENALTY_RESULT -> {
                penaltyWaitTimer -= dt
                if (penaltyWaitTimer <= 0f) advancePenaltyTurn()
            }
            else -> Unit
        }
    }

    private fun launchPenaltyShot(shooter: MatchPlayer, keeper: MatchPlayer, aimZ: Float, power: Float, isFinesse: Boolean) {
        shooter.x = PitchDimensions.PENALTY_SPOT_X - 0.5f
        shooter.kickAnimTimer = 0.4f
        val speed = 22f + power * 13f
        val dx = PitchDimensions.HALF_LENGTH - ball.x
        val dz = aimZ - ball.z
        val dist = hypot(dx, dz).coerceAtLeast(1f)
        ball.vx = (dx / dist) * speed
        ball.vz = (dz / dist) * speed
        ball.vy = 2.0f + power * 4.4f
        ball.spinY = if (isFinesse) -sign(aimZ + 0.01f) * 8.5f else 0f
        soundEngine.playKick(power)

        // Trigger keeper dive
        val diveDir = if (isUserPenaltyShooter) {
            val aiGuessCorrect = Random.nextFloat() < (0.30f + config.difficulty.gkReflex * 0.35f)
            if (aiGuessCorrect) sign(aimZ) else if (Random.nextBoolean()) 1f else -1f
        } else {
            if (penaltyGkDiveDir != 0f) penaltyGkDiveDir else 0f
        }
        keeper.diveTimer = 0.72f
        keeper.diveDir = diveDir
        keeper.vz = diveDir * 6.8f
        penaltyWaitTimer = 2.4f
        phase = MatchPhase.PENALTY_FLIGHT
    }

    private fun recordPenaltyOutcome(scored: Boolean, label: String) {
        if (isUserPenaltyShooter) {
            homePenalties.add(scored)
            if (scored) homeScore++
        } else {
            awayPenalties.add(scored)
            if (scored) awayScore++
        }
        showBanner(if (scored) MatchEventType.GOAL else MatchEventType.SAVE, label, "", 1.8f)
        phase = MatchPhase.PENALTY_RESULT
        penaltyWaitTimer = 1.9f
    }

    private fun advancePenaltyTurn() {
        if (isUserPenaltyShooter) {
            isUserPenaltyShooter = false
        } else {
            isUserPenaltyShooter = true
            penaltyRound++
        }

        // Check mathematical shootout winner after 5 kicks or sudden death
        val hTaken = homePenalties.size
        val aTaken = awayPenalties.size
        if (hTaken == aTaken && hTaken >= 5 && homeScore != awayScore) {
            concludeMatch()
            return
        }
        if (hTaken < 5 || aTaken < 5) {
            val hRem = (5 - hTaken).coerceAtLeast(0)
            val aRem = (5 - aTaken).coerceAtLeast(0)
            if (homeScore > awayScore + aRem || awayScore > homeScore + hRem) {
                concludeMatch()
                return
            }
        }
        setupPenaltyTurn()
    }

    // ==================== HELPERS & MATCH COMPLETION ====================

    private fun concludeMatch() {
        phase = MatchPhase.FULLTIME
        soundEngine.playWhistle(true)
        commentaryEngine.announceFulltime(config.homeClubName, homeScore, config.awayClub.nameEn, awayScore)
        showBanner(MatchEventType.FULLTIME, "$homeScore - $awayScore", config.homeClubName, 3.0f)
        publishHud()

        if (!matchFinishedCallbackSent) {
            matchFinishedCallbackSent = true
            val motm = players.maxByOrNull { it.matchRating } ?: players[9]
            val baseCoins = when {
                homeScore > awayScore -> 950
                homeScore == awayScore -> 500
                else -> 280
            }
            val goalBonus = homeScore * 120
            val totalPoss = (homePossessionSec + awayPossessionSec).coerceAtLeast(1f)
            val stats = MatchResultStats(
                mode = config.mode,
                homeTeamName = config.homeClubName,
                awayTeamName = config.awayClub.nameEn,
                homeGoals = homeScore,
                awayGoals = awayScore,
                homePossessionPct = ((homePossessionSec / totalPoss) * 100f).roundToInt().coerceIn(15, 85),
                homeShots = homeShots,
                awayShots = awayShots,
                homeShotsOnTarget = homeShotsOnTarget,
                awayShotsOnTarget = awayShotsOnTarget,
                homePassAccuracyPct = ((homePassesCompleted.toFloat() / homePassesAttempted) * 100f).roundToInt().coerceIn(40, 99),
                awayPassAccuracyPct = ((awayPassesCompleted.toFloat() / awayPassesAttempted) * 100f).roundToInt().coerceIn(40, 99),
                homeTackles = homeTackles,
                awayTackles = awayTackles,
                manOfTheMatchName = motm.name,
                manOfTheMatchRating = motm.matchRating,
                coinsEarned = baseCoins + goalBonus,
                playerRatings = players.filter { it.isHome }.map { it.name to it.matchRating },
                cupRoundIndex = config.cupRoundIndex
            )
            onMatchCompleted(stats)
        }
    }

    private fun captureReplayFrame(dt: Float) {
        replayCaptureAccum += dt
        if (replayCaptureAccum < (1f / 30f)) return
        replayCaptureAccum = 0f
        if (replayBuffer.size >= 135) replayBuffer.removeFirst()
        replayBuffer.addLast(
            ReplayFrame(
                ballX = ball.x,
                ballY = ball.y,
                ballZ = ball.z,
                ballRotX = ball.rotX,
                ballRotZ = ball.rotZ,
                players = players.map {
                    ReplayPlayerPose(
                        it.x, it.y, it.z, it.facingAngle, it.animPhase,
                        it.kickAnimTimer, it.slideTimer, it.diveTimer, it.diveDir, it.redCarded, it.diveHeight
                    )
                }
            )
        )
    }

    private fun switchToBestDefender() {
        val next = findNearestOutfielder(isHome = true, excludeIdx = controlledHomeIndex)
            ?: findNearestOutfielder(isHome = true, excludeIdx = -1)
        if (next != null) controlledHomeIndex = next.index
    }

    private fun findNearestOutfielder(isHome: Boolean, excludeIdx: Int): MatchPlayer? =
        players.filter {
            it.isHome == isHome && it.position != PlayerPosition.GK && !it.redCarded && it.index != excludeIdx
        }.minByOrNull { hypot(it.x - ball.x, it.z - ball.z) }

    private fun isClosestOutfielderOnTeam(player: MatchPlayer): Boolean {
        val myDist = hypot(player.x - ball.x, player.z - ball.z)
        for (other in players) {
            if (other.isHome != player.isHome || other.index == player.index || other.redCarded || other.position == PlayerPosition.GK) continue
            if (hypot(other.x - ball.x, other.z - ball.z) < myDist - 0.4f) return false
        }
        return true
    }

    private fun clampPlayerToPitch(p: MatchPlayer) {
        p.x = p.x.coerceIn(-PitchDimensions.HALF_LENGTH - 1.2f, PitchDimensions.HALF_LENGTH + 1.2f)
        p.z = p.z.coerceIn(-PitchDimensions.HALF_WIDTH - 1.2f, PitchDimensions.HALF_WIDTH + 1.2f)
    }

    private fun currentMatchMinute(): Int {
        val halfRatio = (halfElapsedSec / config.halfDurationSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
        return ((half - 1) * 45 + (halfRatio * 45f).toInt()).coerceIn(0, 90)
    }

    private fun showBanner(type: MatchEventType, title: String, subtitle: String, duration: Float) {
        eventType = type
        eventTitle = title
        eventSubtitle = subtitle
        eventBannerTimer = duration
    }

    private fun publishHud() {
        val controlled = players.getOrNull(controlledHomeIndex) ?: players.first()
        val totalPoss = (homePossessionSec + awayPossessionSec).coerceAtLeast(1f)
        val activeCharge = max(shootCharge, passCharge)
        val chargeLbl = when {
            shootCharge > 0.76f && !finesseMode -> "POWER!"
            shootCharge > 0.05f && finesseMode -> "FINESSE"
            shootCharge > 0.05f -> "SHOOT"
            passCharge > 0.58f -> "CROSS"
            passCharge > 0.05f -> "PASS"
            else -> ""
        }

        val dots = buildList(players.size + 1) {
            players.forEach { p ->
                if (!p.redCarded) {
                    add(
                        RadarDot(
                            normX = (p.x / PitchDimensions.HALF_LENGTH).coerceIn(-1f, 1f),
                            normZ = (p.z / PitchDimensions.HALF_WIDTH).coerceIn(-1f, 1f),
                            isHome = p.isHome,
                            isControlled = (p.index == controlledHomeIndex)
                        )
                    )
                }
            }
            add(
                RadarDot(
                    normX = (ball.x / PitchDimensions.HALF_LENGTH).coerceIn(-1f, 1f),
                    normZ = (ball.z / PitchDimensions.HALF_WIDTH).coerceIn(-1f, 1f),
                    isHome = true,
                    isControlled = false,
                    isBall = true
                )
            )
        }

        _hudState.value = MatchHudState(
            phase = phase,
            homeTeamName = config.homeClubName,
            awayTeamName = config.awayClub.nameEn,
            homeShortCode = config.homeShortCode,
            awayShortCode = config.awayClub.shortCode,
            homePrimaryHex = config.homeKit.primaryHex,
            awayPrimaryHex = config.awayClub.kit.primaryHex,
            homeScore = homeScore,
            awayScore = awayScore,
            homeRedCards = homeRedCards,
            awayRedCards = awayRedCards,
            matchMinute = currentMatchMinute(),
            half = half,
            isAttackingControlMode = (ball.ownerIndex in 0..10) || config.mode == GameMode.TRAINING_ARENA ||
                (config.mode == GameMode.PENALTY_SHOOTOUT && isUserPenaltyShooter),
            controlledPlayerName = controlled.name,
            controlledPlayerNumber = controlled.jerseyNumber,
            controlledPlayerStamina = controlled.stamina,
            powerCharge = activeCharge,
            powerChargeLabel = chargeLbl,
            eventType = eventType,
            eventTitle = eventTitle,
            eventSubtitle = eventSubtitle,
            isPaused = isPaused,
            currentTactic = currentTactic,
            radarDots = dots,
            homeLineupNames = players.filter { it.isHome }.map { "#${it.jerseyNumber} ${it.name}" },
            awayLineupNames = players.filter { !it.isHome }.map { "#${it.jerseyNumber} ${it.name}" },
            homePossessionPct = ((homePossessionSec / totalPoss) * 100f).roundToInt().coerceIn(15, 85),
            homeShots = homeShots,
            awayShots = awayShots,
            homeShotsOnTarget = homeShotsOnTarget,
            awayShotsOnTarget = awayShotsOnTarget,
            homePassAccuracy = ((homePassesCompleted.toFloat() / homePassesAttempted) * 100f).roundToInt().coerceIn(40, 99),
            awayPassAccuracy = ((awayPassesCompleted.toFloat() / awayPassesAttempted) * 100f).roundToInt().coerceIn(40, 99),
            homeTackles = homeTackles,
            awayTackles = awayTackles,
            penaltyRound = penaltyRound,
            isUserPenaltyShooter = isUserPenaltyShooter,
            homePenalties = homePenalties.toList(),
            awayPenalties = awayPenalties.toList(),
            trainingTargetsHit = trainingTargetsHit,
            trainingScore = trainingScore,
            fpsDisplay = measuredFps,
            isTrainingMode = config.mode == GameMode.TRAINING_ARENA,
            isPenaltyMode = config.mode == GameMode.PENALTY_SHOOTOUT
        )
    }

    fun release() {
        soundEngine.stopStadiumCrowdBed()
    }
}
