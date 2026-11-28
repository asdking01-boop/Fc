package com.example.engine

import com.example.data.PlayerPosition
import com.example.data.TeamTactic

object PitchDimensions {
    const val HALF_LENGTH = 52.5f     // X in [-52.5, +52.5] (105m FIFA regulation length)
    const val HALF_WIDTH = 34.0f      // Z in [-34.0, +34.0] (68m FIFA regulation width)
    const val GOAL_HALF_WIDTH = 3.66f // 7.32m official FIFA goal width
    const val GOAL_HEIGHT = 2.44f     // 2.44m official FIFA crossbar height
    const val GOAL_DEPTH = 2.4f
    const val PENALTY_BOX_X = 36.0f   // 16.5m from goal line
    const val PENALTY_BOX_Z = 20.16f
    const val PENALTY_SPOT_X = 41.5f  // 11m from goal line
    const val BALL_RADIUS = 0.11f     // 22cm official FIFA Size 5 football diameter
    const val PLAYER_RADIUS = 0.42f   // Realistic 1.82m human athlete shoulder/body radius
}

enum class MatchPhase {
    STADIUM_INTRO,
    KICKOFF_WAIT,
    PLAYING,
    SET_PIECE,
    GOAL_CELEBRATION,
    INSTANT_REPLAY,
    HALFTIME,
    FULLTIME,
    PENALTY_AIMING,
    PENALTY_FLIGHT,
    PENALTY_RESULT
}

enum class MatchEventType {
    NONE,
    KICKOFF,
    GOAL,
    OFFSIDE,
    FOUL,
    YELLOW_CARD,
    RED_CARD,
    CORNER_KICK,
    THROW_IN,
    FREE_KICK,
    PENALTY_KICK,
    GOAL_KICK,
    HALFTIME,
    FULLTIME,
    SAVE,
    SKILL_MOVE
}

enum class SetPieceType {
    KICKOFF,
    THROW_IN,
    CORNER_KICK,
    GOAL_KICK,
    FREE_KICK,
    PENALTY_KICK
}

data class ControlInput(
    @Volatile var moveX: Float = 0f,     // Screen right = +X on broadcast pitch
    @Volatile var moveZ: Float = 0f,     // Screen down = +Z on broadcast pitch
    @Volatile var sprintHeld: Boolean = false,
    @Volatile var shootHeld: Boolean = false,
    @Volatile var finesseHeld: Boolean = false,
    @Volatile var passHeld: Boolean = false,
    @Volatile var throughPressed: Boolean = false,
    @Volatile var switchPressed: Boolean = false,
    @Volatile var tacklePressed: Boolean = false,
    @Volatile var slidePressed: Boolean = false,
    @Volatile var skillPressed: Boolean = false,
    @Volatile var gkRushHeld: Boolean = false
)

class BallState {
    var x = 0f
    var y = PitchDimensions.BALL_RADIUS
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var spinY = 0f // Sidespin for Magnus finesse curve
    var rotX = 0f
    var rotZ = 0f
    var ownerIndex = -1 // Index in players array, or -1 if loose
    var lastTouchTeam = 0 // 0 = home, 1 = away
    var lastTouchPlayerIndex = -1
    var lastPasserIndex = -1
    var lastPassWasAttacking = false
    var offsideDefenderX = 0f
    var pickupCooldown = 0f
}

class MatchPlayer(
    val index: Int,
    val isHome: Boolean,
    val slotIndex: Int,
    val name: String,
    val jerseyNumber: Int,
    val position: PlayerPosition,
    val ovr: Int,
    val pace: Int,
    val shooting: Int,
    val passing: Int,
    val dribbling: Int,
    val defending: Int,
    val physical: Int,
    val homeNormX: Float,
    val homeNormZ: Float,
    val skinToneIndex: Int
) {
    var x = 0f
    var y = 0f
    var z = 0f
    var vx = 0f
    var vz = 0f
    var facingAngle = 0f // radians; 0 = +X, PI/2 = +Z
    var stamina = 1.0f   // 0..1
    var animPhase = 0f
    var kickAnimTimer = 0f
    var slideTimer = 0f
    var skillTimer = 0f
    var diveTimer = 0f
    var diveDir = 0f     // -1 left, +1 right
    var diveHeight = 0.45f // Target ball height during dive for low vs top-corner animation
    var celebrateTimer = 0f
    var stunTimer = 0f
    var yellowCards = 0
    var redCarded = false
    var goals = 0
    var assists = 0
    var tacklesWon = 0
    var passesCompleted = 0
    var matchRating = 6.5f
    var aiDecisionCooldown = 0f
}

data class ReplayPlayerPose(
    val x: Float,
    val y: Float,
    val z: Float,
    val facing: Float,
    val animPhase: Float,
    val kickTimer: Float,
    val slideTimer: Float,
    val diveTimer: Float,
    val diveDir: Float,
    val redCarded: Boolean,
    val diveHeight: Float = 0.45f
)

data class ReplayFrame(
    val ballX: Float,
    val ballY: Float,
    val ballZ: Float,
    val ballRotX: Float,
    val ballRotZ: Float,
    val players: List<ReplayPlayerPose>
)

data class TrainingTarget(
    val id: Int,
    val x: Float,
    val y: Float,
    val z: Float,
    val radius: Float,
    val hit: Boolean = false
)

data class RadarDot(
    val normX: Float, // -1..1
    val normZ: Float, // -1..1
    val isHome: Boolean,
    val isControlled: Boolean,
    val isBall: Boolean = false
)

data class MatchHudState(
    val phase: MatchPhase = MatchPhase.STADIUM_INTRO,
    val homeTeamName: String = "KRAS FC",
    val awayTeamName: String = "Neo Madrid CF",
    val homeShortCode: String = "KRS",
    val awayShortCode: String = "NMD",
    val homePrimaryHex: Long = 0xFF00C864,
    val awayPrimaryHex: Long = 0xFFF2F5FA,
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val homeRedCards: Int = 0,
    val awayRedCards: Int = 0,
    val matchMinute: Int = 0,
    val half: Int = 1,
    val isAttackingControlMode: Boolean = true,
    val controlledPlayerName: String = "",
    val controlledPlayerNumber: Int = 9,
    val controlledPlayerStamina: Float = 1f,
    val powerCharge: Float = 0f,
    val powerChargeLabel: String = "",
    val eventType: MatchEventType = MatchEventType.NONE,
    val eventTitle: String = "",
    val eventSubtitle: String = "",
    val isPaused: Boolean = false,
    val currentTactic: TeamTactic = TeamTactic.BALANCED,
    val radarDots: List<RadarDot> = emptyList(),
    val homeLineupNames: List<String> = emptyList(),
    val awayLineupNames: List<String> = emptyList(),
    val homePossessionPct: Int = 50,
    val homeShots: Int = 0,
    val awayShots: Int = 0,
    val homeShotsOnTarget: Int = 0,
    val awayShotsOnTarget: Int = 0,
    val homePassAccuracy: Int = 85,
    val awayPassAccuracy: Int = 82,
    val homeTackles: Int = 0,
    val awayTackles: Int = 0,
    val penaltyRound: Int = 1,
    val isUserPenaltyShooter: Boolean = true,
    val homePenalties: List<Boolean?> = emptyList(),
    val awayPenalties: List<Boolean?> = emptyList(),
    val trainingTargetsHit: Int = 0,
    val trainingScore: Int = 0,
    val fpsDisplay: Int = 60,
    val isTrainingMode: Boolean = false,
    val isPenaltyMode: Boolean = false
)
