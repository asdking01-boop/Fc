package com.example.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.i18n.KrasStrings
import com.example.ui.MainUiState
import com.example.ui.components.CoinBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelocityCyan

@Composable
fun HomeScreen(
    state: MainUiState,
    strings: KrasStrings,
    onQuickKickoff: () -> Unit,
    onOpenPlayModes: () -> Unit,
    onOpenSquad: () -> Unit,
    onOpenPacks: () -> Unit,
    onClaimDaily: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Left 62%: Stadium Hero Banner + Quick Action Cards
        Column(
            modifier = Modifier
                .weight(0.62f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top bar with Club Name + Coins
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = state.profile.clubName,
                        style = MaterialTheme.typography.headlineLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = strings.tagline,
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricEmerald
                    )
                }
                CoinBadge(coins = state.profile.coins)
            }

            // Cinematic Stadium Hero Play Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .border(1.2.dp, ElectricEmerald.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_stadium_hero),
                    contentDescription = strings.quickKickoff,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    ObsidianBg.copy(alpha = 0.92f),
                                    ObsidianBg.copy(alpha = 0.58f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Filled.SportsSoccer, contentDescription = null, tint = ElectricEmerald, modifier = Modifier.size(18.dp))
                        Text("3D STADIUM MATCH", style = MaterialTheme.typography.labelMedium, color = ElectricEmerald)
                    }
                    Text(
                        text = strings.quickKickoff,
                        style = MaterialTheme.typography.displayMedium,
                        color = Color.White
                    )
                    Text(
                        text = strings.quickKickoffSub,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PrimaryActionButton(
                            text = strings.startMatch,
                            onClick = onQuickKickoff,
                            testTag = "home_quick_kickoff_btn"
                        )
                        PrimaryActionButton(
                            text = strings.playMatch,
                            onClick = onOpenPlayModes,
                            testTag = "home_all_modes_btn",
                            containerColor = ObsidianBg.copy(alpha = 0.85f),
                            contentColor = TextPrimary
                        )
                    }
                }
            }

            // Bottom quick tiles: Club OVR/Chem & Pack Store
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassCard(
                    accentBorder = ElectricEmerald,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(strings.clubOvr, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text("${state.teamOvr}", style = MaterialTheme.typography.headlineLarge, color = ElectricEmerald)
                        }
                        Column {
                            Text(strings.chemistry, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            Text("${state.teamChemistry}", style = MaterialTheme.typography.headlineLarge, color = VelocityCyan)
                        }
                        PrimaryActionButton(
                            text = strings.navMyTeam,
                            onClick = onOpenSquad,
                            testTag = "home_squad_btn",
                            containerColor = ElectricEmerald.copy(alpha = 0.18f),
                            contentColor = ElectricEmerald
                        )
                    }
                }

                GlassCard(
                    accentBorder = ChampionshipGold,
                    modifier = Modifier.weight(0.85f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(strings.packStore, style = MaterialTheme.typography.labelSmall, color = ChampionshipGold)
                            Text("40–99 OVR", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        }
                        PrimaryActionButton(
                            text = strings.openPack,
                            onClick = onOpenPacks,
                            testTag = "home_packs_btn",
                            containerColor = ChampionshipGold,
                            contentColor = ObsidianBg
                        )
                    }
                }
            }
        }

        // Right 38%: Daily Reward + Club Career Record + Recent Match Ticker
        Column(
            modifier = Modifier
                .weight(0.38f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Daily Reward Card
            GlassCard(accentBorder = if (state.canClaimDaily) ChampionshipGold else GlassBorder) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            imageVector = Icons.Filled.CardGiftcard,
                            contentDescription = strings.dailyReward,
                            tint = ChampionshipGold,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text(strings.dailyReward, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                text = if (state.canClaimDaily) "+1,500 ${strings.coins}" else strings.claimedToday,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (state.canClaimDaily) ChampionshipGold else TextSecondary
                            )
                        }
                    }
                    PrimaryActionButton(
                        text = if (state.canClaimDaily) strings.claimReward else "✓",
                        onClick = onClaimDaily,
                        enabled = state.canClaimDaily,
                        testTag = "claim_daily_reward_btn",
                        containerColor = ChampionshipGold,
                        contentColor = ObsidianBg
                    )
                }
            }

            // Career Record Card
            GlassCard {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = ChampionshipGold, modifier = Modifier.size(18.dp))
                        Text(strings.careerSnapshot, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        RecordPill(strings.wins, state.profile.wins, ElectricEmerald)
                        RecordPill(strings.draws, state.profile.draws, VelocityCyan)
                        RecordPill(strings.losses, state.profile.losses, Color(0xFFFF6B81))
                        RecordPill(strings.goals, state.profile.goalsScored, TextPrimary)
                        RecordPill(strings.trophies, state.profile.cupsWon, ChampionshipGold)
                    }
                }
            }

            // Recent Match History
            GlassCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(strings.recentMatches, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    if (state.matchHistory.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = strings.noMatchesYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(state.matchHistory.take(6)) { match ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ObsidianBg.copy(alpha = 0.65f))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${match.homeTeam} vs ${match.awayTeam}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    val scoreColor = when {
                                        match.homeGoals > match.awayGoals -> ElectricEmerald
                                        match.homeGoals < match.awayGoals -> Color(0xFFFF6B81)
                                        else -> ChampionshipGold
                                    }
                                    Text(
                                        text = "${match.homeGoals}-${match.awayGoals}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Black),
                                        color = scoreColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordPill(label: String, value: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
