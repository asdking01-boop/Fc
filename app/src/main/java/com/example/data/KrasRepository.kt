package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.math.roundToInt
import kotlin.random.Random

class KrasRepository(private val dao: KrasDao) {

    val profile: Flow<ClubProfileEntity> = dao.observeProfile().map { it ?: ClubProfileEntity() }
    val squad: Flow<List<PlayerCardEntity>> = dao.observeSquad()
    val matchHistory: Flow<List<MatchHistoryEntity>> = dao.observeMatchHistory()
    val leagueStandings: Flow<List<LeagueStandingEntity>> = dao.observeLeagueStandings()
    val settings: Flow<SettingsEntity> = dao.observeSettings().map { it ?: SettingsEntity() }

    suspend fun ensureSeeded() {
        if (dao.getProfileOnce() == null) {
            dao.upsertProfile(ClubProfileEntity())
        }
        if (dao.getSettingsOnce() == null) {
            dao.upsertSettings(SettingsEntity())
        }
        if (dao.getSquadOnce().isEmpty()) {
            dao.insertPlayers(OriginalClubCatalog.starterEntities())
        }
        if (dao.getLeagueStandingsOnce().isEmpty()) {
            resetLeagueSeason(dao.getProfileOnce()?.clubName ?: "KRAS FC")
        }
    }

    suspend fun updateSettings(transform: (SettingsEntity) -> SettingsEntity) {
        val current = dao.getSettingsOnce() ?: SettingsEntity()
        dao.upsertSettings(transform(current))
    }

    suspend fun updateClubName(newName: String) {
        val clean = newName.trim().take(18).ifEmpty { "KRAS FC" }
        val profile = dao.getProfileOnce() ?: ClubProfileEntity()
        dao.upsertProfile(profile.copy(clubName = clean))
        val standings = dao.getLeagueStandingsOnce().map {
            if (it.isUserClub) it.copy(clubNameEn = clean, clubNameAr = clean) else it
        }
        if (standings.isNotEmpty()) dao.upsertLeagueStandings(standings)
    }

    suspend fun updateFormation(formation: Formation) {
        val profile = dao.getProfileOnce() ?: ClubProfileEntity()
        dao.upsertProfile(profile.copy(formationCode = formation.code))
    }

    suspend fun updateTactic(tactic: TeamTactic) {
        val profile = dao.getProfileOnce() ?: ClubProfileEntity()
        dao.upsertProfile(profile.copy(tacticName = tactic.name))
    }

    suspend fun swapSquadPlayers(first: PlayerCardEntity, second: PlayerCardEntity) {
        dao.updatePlayer(first.copy(startingSlot = second.startingSlot))
        dao.updatePlayer(second.copy(startingSlot = first.startingSlot))
    }

    suspend fun trainPlayer(player: PlayerCardEntity): Boolean {
        if (player.ovr >= 99) return false
        val cost = trainingCost(player)
        val profile = dao.getProfileOnce() ?: return false
        if (profile.coins < cost) return false
        dao.upsertProfile(profile.copy(coins = profile.coins - cost))
        val newOvr = (player.ovr + 1).coerceAtMost(99)
        val newRarity = when {
            newOvr >= 88 -> CardRarity.ICON.name
            newOvr >= 76 -> CardRarity.GOLD.name
            newOvr >= 65 -> CardRarity.SILVER.name
            else -> CardRarity.BRONZE.name
        }
        dao.updatePlayer(
            player.copy(
                ovr = newOvr,
                pace = (player.pace + 1).coerceAtMost(99),
                shooting = (player.shooting + 1).coerceAtMost(99),
                passing = (player.passing + 1).coerceAtMost(99),
                dribbling = (player.dribbling + 1).coerceAtMost(99),
                defending = (player.defending + 1).coerceAtMost(99),
                physical = (player.physical + 1).coerceAtMost(99),
                rarity = newRarity,
                trainingLevel = player.trainingLevel + 1
            )
        )
        return true
    }

    fun trainingCost(player: PlayerCardEntity): Int =
        (450 + (player.trainingLevel * 350) + ((player.ovr - 50).coerceAtLeast(0) * 35))

    suspend fun buyMarketPlayer(template: OriginalClubCatalog.PlayerTemplate): Boolean {
        val profile = dao.getProfileOnce() ?: return false
        val price = template.marketPrice
        if (profile.coins < price) return false
        dao.upsertProfile(profile.copy(coins = profile.coins - price))
        dao.insertPlayer(template.toEntity(startingSlot = -1))
        return true
    }

    suspend fun sellReservePlayer(player: PlayerCardEntity): Int {
        if (player.startingSlot >= 0) return 0
        val value = sellValue(player)
        val profile = dao.getProfileOnce() ?: return 0
        dao.deletePlayerById(player.id)
        dao.upsertProfile(profile.copy(coins = profile.coins + value))
        return value
    }

    fun sellValue(player: PlayerCardEntity): Int {
        val base = (player.ovr - 35).coerceAtLeast(10)
        val rarity = runCatching { CardRarity.valueOf(player.rarity) }.getOrDefault(CardRarity.BRONZE)
        return ((base * base) * rarity.priceMultiplier * 0.38f).roundToInt().coerceAtLeast(200)
    }

    suspend fun openPack(packType: PackType): List<PlayerCardEntity>? {
        val profile = dao.getProfileOnce() ?: return null
        if (profile.coins < packType.costCoins) return null
        dao.upsertProfile(profile.copy(coins = profile.coins - packType.costCoins))

        val eligible = OriginalClubCatalog.allPlayers.filter {
            it.ovr in packType.minOvr..packType.maxOvr
        }.ifEmpty { OriginalClubCatalog.allPlayers }

        val pulled = mutableListOf<PlayerCardEntity>()
        repeat(packType.cardCount) { idx ->
            val pool = if (idx == 0) {
                eligible.filter { it.ovr >= ((packType.minOvr + packType.maxOvr) / 2) }.ifEmpty { eligible }
            } else {
                eligible
            }
            val chosen = pool[Random.nextInt(pool.size)]
            val entity = chosen.toEntity(startingSlot = -1)
            val id = dao.insertPlayer(entity)
            pulled.add(entity.copy(id = id))
        }
        return pulled.sortedByDescending { it.ovr }
    }

    suspend fun claimDailyReward(currentDayEpoch: Long): Boolean {
        val profile = dao.getProfileOnce() ?: return false
        if (profile.lastDailyClaimDay >= currentDayEpoch) return false
        dao.upsertProfile(
            profile.copy(
                coins = profile.coins + 1500,
                lastDailyClaimDay = currentDayEpoch
            )
        )
        return true
    }

    suspend fun recordMatchResult(result: MatchResultStats, awayClubId: String?, cupWon: Boolean = false) {
        val profile = dao.getProfileOnce() ?: ClubProfileEntity()
        val isWin = result.homeGoals > result.awayGoals
        val isDraw = result.homeGoals == result.awayGoals
        val isLoss = result.homeGoals < result.awayGoals

        dao.upsertProfile(
            profile.copy(
                coins = profile.coins + result.coinsEarned,
                wins = profile.wins + if (isWin) 1 else 0,
                draws = profile.draws + if (isDraw) 1 else 0,
                losses = profile.losses + if (isLoss) 1 else 0,
                goalsScored = profile.goalsScored + result.homeGoals,
                goalsConceded = profile.goalsConceded + result.awayGoals,
                cupsWon = profile.cupsWon + if (cupWon) 1 else 0,
                leagueMatchday = if (result.mode == GameMode.CAREER_LEAGUE || result.mode == GameMode.MANAGER_MODE) {
                    profile.leagueMatchday + 1
                } else profile.leagueMatchday
            )
        )

        dao.insertMatchHistory(
            MatchHistoryEntity(
                modeName = result.mode.name,
                homeTeam = result.homeTeamName,
                awayTeam = result.awayTeamName,
                homeGoals = result.homeGoals,
                awayGoals = result.awayGoals,
                possessionPct = result.homePossessionPct,
                manOfTheMatch = result.manOfTheMatchName,
                coinsEarned = result.coinsEarned
            )
        )

        if ((result.mode == GameMode.CAREER_LEAGUE || result.mode == GameMode.MANAGER_MODE) && awayClubId != null) {
            updateLeagueTable(awayClubId, result.homeGoals, result.awayGoals)
        }
    }

    private suspend fun updateLeagueTable(opponentId: String, userGoals: Int, oppGoals: Int) {
        val current = dao.getLeagueStandingsOnce().toMutableList()
        if (current.isEmpty()) return

        fun applyResult(s: LeagueStandingEntity, gf: Int, ga: Int): LeagueStandingEntity {
            val w = if (gf > ga) 1 else 0
            val d = if (gf == ga) 1 else 0
            val l = if (gf < ga) 1 else 0
            return s.copy(
                played = s.played + 1,
                won = s.won + w,
                drawn = s.drawn + d,
                lost = s.lost + l,
                goalsFor = s.goalsFor + gf,
                goalsAgainst = s.goalsAgainst + ga,
                points = s.points + (w * 3) + d
            )
        }

        val updated = current.map { standing ->
            when {
                standing.isUserClub -> applyResult(standing, userGoals, oppGoals)
                standing.clubId == opponentId -> applyResult(standing, oppGoals, userGoals)
                else -> standing
            }
        }.toMutableList()

        // Simulate other AI clubs playing each other on the same matchday
        val others = updated.filter { !it.isUserClub && it.clubId != opponentId }.shuffled()
        var i = 0
        while (i + 1 < others.size) {
            val a = others[i]
            val b = others[i + 1]
            val ga = Random.nextInt(0, 4)
            val gb = Random.nextInt(0, 4)
            val idxA = updated.indexOfFirst { it.clubId == a.clubId }
            val idxB = updated.indexOfFirst { it.clubId == b.clubId }
            if (idxA >= 0) updated[idxA] = applyResult(updated[idxA], ga, gb)
            if (idxB >= 0) updated[idxB] = applyResult(updated[idxB], gb, ga)
            i += 2
        }

        dao.upsertLeagueStandings(updated)
    }

    suspend fun resetLeagueSeason(clubName: String) {
        dao.clearLeagueStandings()
        val clubs = mutableListOf(
            LeagueStandingEntity(
                clubId = "user_kras",
                clubNameEn = clubName,
                clubNameAr = clubName,
                isUserClub = true
            )
        )
        OriginalClubCatalog.opponentClubs.take(7).forEach { club ->
            clubs.add(
                LeagueStandingEntity(
                    clubId = club.id,
                    clubNameEn = club.nameEn,
                    clubNameAr = club.nameAr,
                    isUserClub = false
                )
            )
        }
        dao.upsertLeagueStandings(clubs)
        val profile = dao.getProfileOnce()
        if (profile != null) {
            dao.upsertProfile(profile.copy(leagueMatchday = 0))
        }
    }

    companion object {
        fun calculateTeamOvr(squad: List<PlayerCardEntity>): Int {
            val starters = squad.filter { it.startingSlot in 0..10 }
            if (starters.isEmpty()) return 75
            return (starters.sumOf { it.ovr }.toFloat() / starters.size).roundToInt()
        }

        fun calculateChemistry(squad: List<PlayerCardEntity>, formation: Formation): Int {
            val starters = squad.filter { it.startingSlot in 0..10 }
            if (starters.isEmpty()) return 70
            var score = 0
            starters.forEach { p ->
                val slot = formation.slots.getOrNull(p.startingSlot)
                val playerPos = runCatching { PlayerPosition.valueOf(p.position) }.getOrNull()
                score += when {
                    slot != null && playerPos == slot.position -> 9
                    slot != null && playerPos?.roleGroup == slot.position.roleGroup -> 7
                    else -> 4
                }
            }
            // Bonus for shared club/nation links
            val clubCounts = starters.groupingBy { it.clubTag }.eachCount()
            val clubBonus = clubCounts.values.sumOf { if (it >= 3) 4 else if (it >= 2) 2 else 0 }
            return (score + clubBonus).coerceIn(0, 100)
        }
    }
}
