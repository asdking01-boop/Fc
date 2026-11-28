package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "club_profile")
data class ClubProfileEntity(
    @PrimaryKey val id: Int = 1,
    val clubName: String = "KRAS FC",
    val coins: Int = 6500,
    val formationCode: String = Formation.F_433.code,
    val tacticName: String = TeamTactic.BALANCED.name,
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val goalsScored: Int = 0,
    val goalsConceded: Int = 0,
    val cupsWon: Int = 0,
    val leagueMatchday: Int = 0,
    val lastDailyClaimDay: Long = 0L
)

@Entity(tableName = "player_cards")
data class PlayerCardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val catalogId: String,
    val name: String,
    val nationCode: String,
    val clubTag: String,
    val position: String, // PlayerPosition.name
    val ovr: Int,
    val pace: Int,
    val shooting: Int,
    val passing: Int,
    val dribbling: Int,
    val defending: Int,
    val physical: Int,
    val rarity: String, // CardRarity.name
    val startingSlot: Int = -1, // 0..10 if in Starting XI, -1 if reserve
    val jerseyNumber: Int = 10,
    val trainingLevel: Int = 0
)

@Entity(tableName = "match_history")
data class MatchHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val modeName: String,
    val homeTeam: String,
    val awayTeam: String,
    val homeGoals: Int,
    val awayGoals: Int,
    val possessionPct: Int,
    val manOfTheMatch: String,
    val coinsEarned: Int
)

@Entity(tableName = "league_standings")
data class LeagueStandingEntity(
    @PrimaryKey val clubId: String,
    val clubNameEn: String,
    val clubNameAr: String,
    val played: Int = 0,
    val won: Int = 0,
    val drawn: Int = 0,
    val lost: Int = 0,
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0,
    val points: Int = 0,
    val isUserClub: Boolean = false
)

@Entity(tableName = "app_settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val languageCode: String = "en",
    val graphicsQuality: String = GraphicsQuality.HIGH.name,
    val targetFps: String = TargetFps.FPS_60.name,
    val difficulty: String = Difficulty.PROFESSIONAL.name,
    val cameraMode: String = CameraMode.BROADCAST.name,
    val joystickSize: String = ControlSize.MEDIUM.name,
    val buttonSize: String = ControlSize.MEDIUM.name,
    val joystickOffsetX: Float = 0f,
    val joystickOffsetY: Float = 0f,
    val buttonsOffsetX: Float = 0f,
    val buttonsOffsetY: Float = 0f,
    val sfxEnabled: Boolean = true,
    val commentaryEnabled: Boolean = true,
    val menuMusicEnabled: Boolean = true
)
