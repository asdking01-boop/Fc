package com.example.data

enum class GameMode {
    QUICK_MATCH,
    CAREER_LEAGUE,
    CUP_TOURNAMENT,
    PENALTY_SHOOTOUT,
    TRAINING_ARENA,
    MANAGER_MODE
}

enum class Difficulty(val aiSpeedMul: Float, val aiReaction: Float, val aiAccuracy: Float, val gkReflex: Float) {
    BEGINNER(0.74f, 0.45f, 0.52f, 0.55f),
    AMATEUR(0.84f, 0.62f, 0.68f, 0.68f),
    PROFESSIONAL(0.94f, 0.78f, 0.80f, 0.80f),
    WORLD_CLASS(1.02f, 0.90f, 0.90f, 0.90f),
    LEGENDARY(1.08f, 0.98f, 0.96f, 0.97f)
}

enum class GraphicsQuality(val crowdDensity: Int, val rainCount: Int, val resolutionScale: Float) {
    LOW(1, 50, 0.72f),
    MEDIUM(2, 110, 0.85f),
    HIGH(3, 200, 1.0f),
    ULTRA(4, 320, 1.0f)
}

enum class TargetFps(val fps: Int) {
    FPS_30(30),
    FPS_60(60),
    FPS_90(90),
    FPS_120(120)
}

enum class CameraMode {
    BROADCAST,
    TELE,
    DYNAMIC,
    PRO_CAM,
    END_TO_END
}

enum class MatchWeather {
    CLEAR,
    RAIN
}

enum class MatchTimeOfDay {
    DAY,
    SUNSET,
    NIGHT
}

enum class TeamTactic {
    BALANCED,
    ATTACKING,
    DEFENSIVE,
    HIGH_PRESS
}

enum class ControlSize(val scale: Float) {
    SMALL(0.85f),
    MEDIUM(1.0f),
    LARGE(1.18f)
}

enum class PlayerPosition(val roleGroup: PositionGroup) {
    GK(PositionGroup.GK),
    LB(PositionGroup.DEF),
    CB(PositionGroup.DEF),
    RB(PositionGroup.DEF),
    CDM(PositionGroup.MID),
    CM(PositionGroup.MID),
    CAM(PositionGroup.MID),
    LM(PositionGroup.MID),
    RM(PositionGroup.MID),
    LW(PositionGroup.FWD),
    RW(PositionGroup.FWD),
    ST(PositionGroup.FWD)
}

enum class PositionGroup {
    GK, DEF, MID, FWD
}

enum class CardRarity(val minOvr: Int, val priceMultiplier: Float) {
    BRONZE(40, 1.0f),
    SILVER(65, 2.2f),
    GOLD(76, 4.5f),
    ICON(88, 9.0f)
}

enum class PackType(val costCoins: Int, val minOvr: Int, val maxOvr: Int, val cardCount: Int) {
    BRONZE(800, 55, 72, 3),
    SILVER(2200, 68, 82, 3),
    GOLD(5000, 77, 91, 3),
    ELITE(11000, 85, 97, 3)
}

/**
 * Formation coordinates are normalized for a team attacking toward +X (left-to-right):
 * x in [-0.95..+0.85] (fraction of half-length), z in [-0.82..+0.82] (fraction of half-width).
 */
data class FormationSlot(
    val slotIndex: Int,
    val position: PlayerPosition,
    val normX: Float,
    val normZ: Float
)

enum class Formation(val code: String, val slots: List<FormationSlot>) {
    F_433(
        "4-3-3",
        listOf(
            FormationSlot(0, PlayerPosition.GK, -0.92f, 0.0f),
            FormationSlot(1, PlayerPosition.LB, -0.58f, -0.68f),
            FormationSlot(2, PlayerPosition.CB, -0.64f, -0.24f),
            FormationSlot(3, PlayerPosition.CB, -0.64f, 0.24f),
            FormationSlot(4, PlayerPosition.RB, -0.58f, 0.68f),
            FormationSlot(5, PlayerPosition.CM, -0.20f, -0.44f),
            FormationSlot(6, PlayerPosition.CDM, -0.32f, 0.0f),
            FormationSlot(7, PlayerPosition.CM, -0.20f, 0.44f),
            FormationSlot(8, PlayerPosition.LW, 0.42f, -0.62f),
            FormationSlot(9, PlayerPosition.ST, 0.56f, 0.0f),
            FormationSlot(10, PlayerPosition.RW, 0.42f, 0.62f)
        )
    ),
    F_442(
        "4-4-2",
        listOf(
            FormationSlot(0, PlayerPosition.GK, -0.92f, 0.0f),
            FormationSlot(1, PlayerPosition.LB, -0.58f, -0.68f),
            FormationSlot(2, PlayerPosition.CB, -0.64f, -0.24f),
            FormationSlot(3, PlayerPosition.CB, -0.64f, 0.24f),
            FormationSlot(4, PlayerPosition.RB, -0.58f, 0.68f),
            FormationSlot(5, PlayerPosition.LM, -0.10f, -0.66f),
            FormationSlot(6, PlayerPosition.CM, -0.22f, -0.22f),
            FormationSlot(7, PlayerPosition.CM, -0.22f, 0.22f),
            FormationSlot(8, PlayerPosition.RM, -0.10f, 0.66f),
            FormationSlot(9, PlayerPosition.ST, 0.52f, -0.24f),
            FormationSlot(10, PlayerPosition.ST, 0.52f, 0.24f)
        )
    ),
    F_4231(
        "4-2-3-1",
        listOf(
            FormationSlot(0, PlayerPosition.GK, -0.92f, 0.0f),
            FormationSlot(1, PlayerPosition.LB, -0.58f, -0.68f),
            FormationSlot(2, PlayerPosition.CB, -0.64f, -0.24f),
            FormationSlot(3, PlayerPosition.CB, -0.64f, 0.24f),
            FormationSlot(4, PlayerPosition.RB, -0.58f, 0.68f),
            FormationSlot(5, PlayerPosition.CDM, -0.34f, -0.24f),
            FormationSlot(6, PlayerPosition.CDM, -0.34f, 0.24f),
            FormationSlot(7, PlayerPosition.LM, 0.14f, -0.60f),
            FormationSlot(8, PlayerPosition.CAM, 0.18f, 0.0f),
            FormationSlot(9, PlayerPosition.RM, 0.14f, 0.60f),
            FormationSlot(10, PlayerPosition.ST, 0.58f, 0.0f)
        )
    ),
    F_352(
        "3-5-2",
        listOf(
            FormationSlot(0, PlayerPosition.GK, -0.92f, 0.0f),
            FormationSlot(1, PlayerPosition.CB, -0.62f, -0.50f),
            FormationSlot(2, PlayerPosition.CB, -0.66f, 0.0f),
            FormationSlot(3, PlayerPosition.CB, -0.62f, 0.50f),
            FormationSlot(4, PlayerPosition.LM, -0.06f, -0.72f),
            FormationSlot(5, PlayerPosition.CDM, -0.30f, -0.24f),
            FormationSlot(6, PlayerPosition.CAM, 0.12f, 0.0f),
            FormationSlot(7, PlayerPosition.CDM, -0.30f, 0.24f),
            FormationSlot(8, PlayerPosition.RM, -0.06f, 0.72f),
            FormationSlot(9, PlayerPosition.ST, 0.52f, -0.26f),
            FormationSlot(10, PlayerPosition.ST, 0.52f, 0.26f)
        )
    ),
    F_532(
        "5-3-2",
        listOf(
            FormationSlot(0, PlayerPosition.GK, -0.92f, 0.0f),
            FormationSlot(1, PlayerPosition.LB, -0.52f, -0.74f),
            FormationSlot(2, PlayerPosition.CB, -0.65f, -0.38f),
            FormationSlot(3, PlayerPosition.CB, -0.68f, 0.0f),
            FormationSlot(4, PlayerPosition.CB, -0.65f, 0.38f),
            FormationSlot(5, PlayerPosition.RB, -0.52f, 0.74f),
            FormationSlot(6, PlayerPosition.CM, -0.18f, -0.40f),
            FormationSlot(7, PlayerPosition.CDM, -0.26f, 0.0f),
            FormationSlot(8, PlayerPosition.CM, -0.18f, 0.40f),
            FormationSlot(9, PlayerPosition.ST, 0.50f, -0.26f),
            FormationSlot(10, PlayerPosition.ST, 0.50f, 0.26f)
        )
    )
}

data class KitColors(
    val primaryHex: Long,
    val secondaryHex: Long,
    val shortsHex: Long,
    val gkHex: Long
)

data class OpponentClub(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val shortCode: String,
    val rating: Int,
    val formation: Formation,
    val kit: KitColors,
    val starPlayer: String
)

data class MatchConfig(
    val mode: GameMode = GameMode.QUICK_MATCH,
    val homeClubName: String = "KRAS FC",
    val homeShortCode: String = "KRS",
    val homeKit: KitColors = KitColors(0xFF00C864, 0xFF0B131F, 0xFF0E1B2A, 0xFFFFC107),
    val awayClub: OpponentClub,
    val homeFormation: Formation = Formation.F_433,
    val homeTactic: TeamTactic = TeamTactic.BALANCED,
    val difficulty: Difficulty = Difficulty.PROFESSIONAL,
    val weather: MatchWeather = MatchWeather.CLEAR,
    val timeOfDay: MatchTimeOfDay = MatchTimeOfDay.NIGHT,
    val halfDurationSeconds: Int = 90,
    val cameraMode: CameraMode = CameraMode.BROADCAST,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val targetFps: TargetFps = TargetFps.FPS_60,
    val homeSquad: List<PlayerCardEntity> = emptyList(),
    val isManagerSimOnly: Boolean = false,
    val cupRoundIndex: Int = -1
)

data class MatchResultStats(
    val mode: GameMode,
    val homeTeamName: String,
    val awayTeamName: String,
    val homeGoals: Int,
    val awayGoals: Int,
    val homePossessionPct: Int,
    val homeShots: Int,
    val awayShots: Int,
    val homeShotsOnTarget: Int,
    val awayShotsOnTarget: Int,
    val homePassAccuracyPct: Int,
    val awayPassAccuracyPct: Int,
    val homeTackles: Int,
    val awayTackles: Int,
    val manOfTheMatchName: String,
    val manOfTheMatchRating: Float,
    val coinsEarned: Int,
    val playerRatings: List<Pair<String, Float>>,
    val cupRoundIndex: Int = -1
)

data class CupMatchup(
    val round: Int, // 0 = QF, 1 = SF, 2 = Final
    val homeName: String,
    val awayName: String,
    val homeClubId: String,
    val awayClubId: String,
    val homeGoals: Int? = null,
    val awayGoals: Int? = null
)
