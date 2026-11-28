package com.example.ui.modes

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GameMode
import com.example.data.MatchTimeOfDay
import com.example.data.MatchWeather
import com.example.data.OpponentClub
import com.example.data.OriginalClubCatalog
import com.example.i18n.KrasStrings
import com.example.ui.MainUiState
import com.example.ui.components.ClubCrestDot
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelocityCyan

@Composable
fun ModesScreen(
    state: MainUiState,
    strings: KrasStrings,
    isArabic: Boolean,
    onLaunchMatch: (
        mode: GameMode,
        opponent: OpponentClub,
        weather: MatchWeather,
        timeOfDay: MatchTimeOfDay,
        halfDurationSec: Int,
        isManagerSim: Boolean,
        cupRoundIndex: Int
    ) -> Unit,
    onSimulateManagerMatch: (OpponentClub) -> Unit,
    onResetLeague: () -> Unit,
    onStartNewCup: () -> Unit,
    onCurrentCupOpponent: () -> OpponentClub
) {
    var selectedMode by remember { mutableStateOf(GameMode.QUICK_MATCH) }
    var selectedOpponent by remember { mutableStateOf(OriginalClubCatalog.opponentClubs.first()) }
    var weather by remember { mutableStateOf(MatchWeather.CLEAR) }
    var timeOfDay by remember { mutableStateOf(MatchTimeOfDay.NIGHT) }
    var halfSeconds by remember { mutableIntStateOf(90) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Mode Tabs Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val modes = listOf(
                GameMode.QUICK_MATCH to strings.quickMatch,
                GameMode.CAREER_LEAGUE to strings.careerLeague,
                GameMode.CUP_TOURNAMENT to strings.cupTournament,
                GameMode.PENALTY_SHOOTOUT to strings.penaltyShootout,
                GameMode.TRAINING_ARENA to strings.trainingArena,
                GameMode.MANAGER_MODE to strings.managerMode
            )
            modes.forEach { (mode, label) ->
                FilterChip(
                    selected = selectedMode == mode,
                    onClick = { selectedMode = mode },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("mode_tab_${mode.name.lowercase()}")
                )
            }
        }

        // Mode Content Area
        when (selectedMode) {
            GameMode.QUICK_MATCH, GameMode.MANAGER_MODE -> {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Opponent Club Selector List
                    GlassCard(modifier = Modifier.weight(0.54f).fillMaxHeight()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(strings.selectOpponent, style = MaterialTheme.typography.titleMedium, color = ElectricEmerald)
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(OriginalClubCatalog.opponentClubs) { _, club ->
                                    val chosen = selectedOpponent.id == club.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (chosen) ElectricEmerald.copy(alpha = 0.16f) else ObsidianBg.copy(alpha = 0.65f))
                                            .border(1.dp, if (chosen) ElectricEmerald else GlassBorder, RoundedCornerShape(10.dp))
                                            .clickable { selectedOpponent = club }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            ClubCrestDot(club.kit.primaryHex, club.shortCode)
                                            Column {
                                                Text(
                                                    text = if (isArabic) club.nameAr else club.nameEn,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = TextPrimary
                                                )
                                                Text(
                                                    text = "${club.formation.code} • ★ ${club.starPlayer}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = TextSecondary
                                                )
                                            }
                                        }
                                        Text(
                                            text = "${club.rating} OVR",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ChampionshipGold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Match Setup Panel
                    GlassCard(accentBorder = ElectricEmerald, modifier = Modifier.weight(0.46f).fillMaxHeight()) {
                        Column(
                            modifier = Modifier
                                .padding(14.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (selectedMode == GameMode.MANAGER_MODE) strings.managerMode else strings.matchSettings,
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricEmerald
                            )
                            if (selectedMode == GameMode.MANAGER_MODE) {
                                Text(strings.managerDesc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }

                            Text(strings.weather, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = weather == MatchWeather.CLEAR, onClick = { weather = MatchWeather.CLEAR }, label = { Text(strings.clear) })
                                FilterChip(selected = weather == MatchWeather.RAIN, onClick = { weather = MatchWeather.RAIN }, label = { Text(strings.rain) })
                            }

                            Text(strings.timeOfDay, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = timeOfDay == MatchTimeOfDay.DAY, onClick = { timeOfDay = MatchTimeOfDay.DAY }, label = { Text(strings.day) })
                                FilterChip(selected = timeOfDay == MatchTimeOfDay.SUNSET, onClick = { timeOfDay = MatchTimeOfDay.SUNSET }, label = { Text(strings.sunset) })
                                FilterChip(selected = timeOfDay == MatchTimeOfDay.NIGHT, onClick = { timeOfDay = MatchTimeOfDay.NIGHT }, label = { Text(strings.night) })
                            }

                            Text(strings.halfLength, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(60 to "1 ${strings.minutesShort}", 90 to "1.5 ${strings.minutesShort}", 120 to "2 ${strings.minutesShort}", 180 to "3 ${strings.minutesShort}").forEach { (sec, lbl) ->
                                    FilterChip(selected = halfSeconds == sec, onClick = { halfSeconds = sec }, label = { Text(lbl) })
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            if (selectedMode == GameMode.MANAGER_MODE) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    PrimaryActionButton(
                                        text = strings.simulateMatch,
                                        onClick = { onSimulateManagerMatch(selectedOpponent) },
                                        testTag = "manager_sim_btn",
                                        containerColor = ChampionshipGold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    PrimaryActionButton(
                                        text = strings.startMatch,
                                        onClick = {
                                            onLaunchMatch(GameMode.MANAGER_MODE, selectedOpponent, weather, timeOfDay, halfSeconds, true, -1)
                                        },
                                        testTag = "manager_watch_3d_btn",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                PrimaryActionButton(
                                    text = strings.startMatch,
                                    onClick = {
                                        onLaunchMatch(GameMode.QUICK_MATCH, selectedOpponent, weather, timeOfDay, halfSeconds, false, -1)
                                    },
                                    testTag = "launch_quick_match_btn",
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            GameMode.CAREER_LEAGUE -> {
                val nextOpp = OriginalClubCatalog.opponentClubs[state.profile.leagueMatchday % OriginalClubCatalog.opponentClubs.size]
                Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GlassCard(modifier = Modifier.weight(0.62f).fillMaxHeight()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(strings.leagueTable, style = MaterialTheme.typography.titleMedium, color = ElectricEmerald)
                                OutlinedButton(onClick = onResetLeague, modifier = Modifier.height(36.dp)) {
                                    Text(strings.resetLeague, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                itemsIndexed(state.leagueStandings) { idx, row ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (row.isUserClub) ElectricEmerald.copy(alpha = 0.16f) else ObsidianBg.copy(alpha = 0.58f))
                                            .padding(horizontal = 10.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${if (isArabic) row.clubNameAr else row.clubNameEn}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = if (row.isUserClub) FontWeight.Bold else FontWeight.Normal),
                                            color = if (row.isUserClub) ElectricEmerald else TextPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text("P:${row.played}  W:${row.won}  GD:${row.goalsFor - row.goalsAgainst}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                        Spacer(Modifier.width(10.dp))
                                        Text("${row.points} PTS", style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                                    }
                                }
                            }
                        }
                    }

                    GlassCard(accentBorder = ChampionshipGold, modifier = Modifier.weight(0.38f).fillMaxHeight()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("MATCHDAY ${state.profile.leagueMatchday + 1}", style = MaterialTheme.typography.labelMedium, color = ChampionshipGold)
                                Text(
                                    text = "${state.profile.clubName} vs ${if (isArabic) nextOpp.nameAr else nextOpp.nameEn}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = TextPrimary
                                )
                                Text("Opponent OVR: ${nextOpp.rating} • ${nextOpp.formation.code}", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                PrimaryActionButton(
                                    text = strings.playNextFixture,
                                    onClick = {
                                        onLaunchMatch(GameMode.CAREER_LEAGUE, nextOpp, weather, timeOfDay, halfSeconds, false, -1)
                                    },
                                    testTag = "play_league_fixture_btn",
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedButton(
                                    onClick = { onSimulateManagerMatch(nextOpp) },
                                    modifier = Modifier.fillMaxWidth().height(46.dp)
                                ) {
                                    Text(strings.simulateMatch)
                                }
                            }
                        }
                    }
                }
            }

            GameMode.CUP_TOURNAMENT -> {
                val cup = state.cupState
                val cupOpp = onCurrentCupOpponent()
                GlassCard(accentBorder = ChampionshipGold, modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_trophy_banner),
                            contentDescription = strings.cupTournament,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().alpha(0.28f)
                        )
                        Row(
                            modifier = Modifier.fillMaxSize().padding(18.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(0.58f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(strings.cupTournament, style = MaterialTheme.typography.headlineLarge, color = ChampionshipGold)
                                cup.matchups.forEach { m ->
                                    val stage = when (m.round) {
                                        0 -> strings.quarterFinals
                                        1 -> strings.semiFinals
                                        else -> strings.cupFinal
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ObsidianBg.copy(alpha = 0.82f))
                                            .border(1.dp, ChampionshipGold.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("$stage: ${m.homeName} vs ${m.awayName}", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                                        val score = if (m.homeGoals != null && m.awayGoals != null) "${m.homeGoals}-${m.awayGoals}" else "LIVE"
                                        Text(score, style = MaterialTheme.typography.labelLarge, color = ElectricEmerald)
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.weight(0.36f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (cup.championName != null) {
                                    Text(strings.champion, style = MaterialTheme.typography.labelLarge, color = ChampionshipGold)
                                    Text(cup.championName, style = MaterialTheme.typography.headlineLarge, color = ElectricEmerald)
                                    PrimaryActionButton(text = strings.startNewCup, onClick = onStartNewCup, testTag = "new_cup_btn", containerColor = ChampionshipGold)
                                } else if (cup.eliminated) {
                                    Text("ELIMINATED", style = MaterialTheme.typography.headlineMedium, color = Color(0xFFFF6B81))
                                    PrimaryActionButton(text = strings.startNewCup, onClick = onStartNewCup, testTag = "retry_cup_btn", containerColor = ChampionshipGold)
                                } else {
                                    Text(
                                        text = when (cup.currentRound) {
                                            0 -> strings.quarterFinals
                                            1 -> strings.semiFinals
                                            else -> strings.cupFinal
                                        },
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = ChampionshipGold
                                    )
                                    Text("vs ${if (isArabic) cupOpp.nameAr else cupOpp.nameEn}", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                    PrimaryActionButton(
                                        text = strings.playCupMatch,
                                        onClick = {
                                            onLaunchMatch(GameMode.CUP_TOURNAMENT, cupOpp, MatchWeather.CLEAR, MatchTimeOfDay.NIGHT, halfSeconds, false, cup.currentRound)
                                        },
                                        testTag = "play_cup_tie_btn",
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            GameMode.PENALTY_SHOOTOUT -> {
                GlassCard(accentBorder = VelocityCyan, modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(0.62f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(strings.penaltyShootout, style = MaterialTheme.typography.displayMedium, color = VelocityCyan)
                            Text(strings.penaltyDesc, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                        }
                        PrimaryActionButton(
                            text = strings.startMatch,
                            onClick = {
                                onLaunchMatch(GameMode.PENALTY_SHOOTOUT, selectedOpponent, weather, timeOfDay, 60, false, -1)
                            },
                            testTag = "launch_penalty_btn",
                            containerColor = VelocityCyan,
                            modifier = Modifier.width(210.dp)
                        )
                    }
                }
            }

            GameMode.TRAINING_ARENA -> {
                GlassCard(accentBorder = ElectricEmerald, modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(22.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(0.62f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(strings.trainingArena, style = MaterialTheme.typography.displayMedium, color = ElectricEmerald)
                            Text(strings.trainingDesc, style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                        }
                        PrimaryActionButton(
                            text = strings.startMatch,
                            onClick = {
                                onLaunchMatch(GameMode.TRAINING_ARENA, selectedOpponent, MatchWeather.CLEAR, MatchTimeOfDay.DAY, 120, false, -1)
                            },
                            testTag = "launch_training_btn",
                            modifier = Modifier.width(210.dp)
                        )
                    }
                }
            }
        }
    }
}
