package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KrasDao {
    @Query("SELECT * FROM club_profile WHERE id = 1")
    fun observeProfile(): Flow<ClubProfileEntity?>

    @Query("SELECT * FROM club_profile WHERE id = 1")
    suspend fun getProfileOnce(): ClubProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: ClubProfileEntity)

    @Query("SELECT * FROM player_cards ORDER BY CASE WHEN startingSlot >= 0 THEN 0 ELSE 1 END, startingSlot ASC, ovr DESC")
    fun observeSquad(): Flow<List<PlayerCardEntity>>

    @Query("SELECT * FROM player_cards")
    suspend fun getSquadOnce(): List<PlayerCardEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayer(player: PlayerCardEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlayers(players: List<PlayerCardEntity>)

    @Update
    suspend fun updatePlayer(player: PlayerCardEntity)

    @Query("DELETE FROM player_cards WHERE id = :playerId")
    suspend fun deletePlayerById(playerId: Long)

    @Query("SELECT * FROM match_history ORDER BY timestamp DESC LIMIT 20")
    fun observeMatchHistory(): Flow<List<MatchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMatchHistory(entry: MatchHistoryEntity)

    @Query("SELECT * FROM league_standings ORDER BY points DESC, (goalsFor - goalsAgainst) DESC, goalsFor DESC")
    fun observeLeagueStandings(): Flow<List<LeagueStandingEntity>>

    @Query("SELECT * FROM league_standings")
    suspend fun getLeagueStandingsOnce(): List<LeagueStandingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLeagueStandings(standings: List<LeagueStandingEntity>)

    @Query("DELETE FROM league_standings")
    suspend fun clearLeagueStandings()

    @Query("SELECT * FROM app_settings WHERE id = 1")
    fun observeSettings(): Flow<SettingsEntity?>

    @Query("SELECT * FROM app_settings WHERE id = 1")
    suspend fun getSettingsOnce(): SettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: SettingsEntity)
}
