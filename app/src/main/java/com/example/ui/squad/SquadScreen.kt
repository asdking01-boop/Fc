package com.example.ui.squad

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Formation
import com.example.data.PlayerCardEntity
import com.example.data.TeamTactic
import com.example.i18n.KrasStrings
import com.example.ui.MainUiState
import com.example.ui.components.CoinBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.rarityColors
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PitchGreenDark
import com.example.ui.theme.PitchGreenLight
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VelocityCyan

@Composable
fun SquadScreen(
    state: MainUiState,
    strings: KrasStrings,
    trainingCostOf: (PlayerCardEntity) -> Int,
    onFormationSelected: (Formation) -> Unit,
    onTacticSelected: (TeamTactic) -> Unit,
    onSwapPlayers: (PlayerCardEntity, PlayerCardEntity) -> Unit,
    onTrainPlayer: (PlayerCardEntity) -> Unit
) {
    val activeFormation = Formation.entries.firstOrNull { it.code == state.profile.formationCode } ?: Formation.F_433
    val activeTactic = runCatching { TeamTactic.valueOf(state.profile.tacticName) }.getOrDefault(TeamTactic.BALANCED)
    val starters = state.squad.filter { it.startingSlot in 0..10 }.sortedBy { it.startingSlot }
    val reserves = state.squad.filter { it.startingSlot < 0 }.sortedByDescending { it.ovr }

    var selectedPlayer by remember { mutableStateOf<PlayerCardEntity?>(null) }

    // Refresh selectedPlayer reference when squad updates (e.g. after training)
    val currentSelected = selectedPlayer?.let { sel -> state.squad.firstOrNull { it.id == sel.id } }

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Left 58%: Formation selector + Interactive Tactical Pitch
        Column(
            modifier = Modifier
                .weight(0.58f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${strings.clubOvr}: ${state.teamOvr}", style = MaterialTheme.typography.titleMedium, color = ElectricEmerald)
                    Text("${strings.chemistry}: ${state.teamChemistry}", style = MaterialTheme.typography.titleMedium, color = VelocityCyan)
                }
                CoinBadge(coins = state.profile.coins)
            }

            // Formation chips
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Formation.entries.forEach { f ->
                    FilterChip(
                        selected = activeFormation == f,
                        onClick = { onFormationSelected(f) },
                        label = { Text(f.code) },
                        modifier = Modifier.testTag("formation_${f.code}")
                    )
                }
            }

            // Visual Tactical Pitch displaying all 11 starters at exact formation coordinates
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(PitchGreenDark, PitchGreenLight, PitchGreenDark)))
                    .border(1.5.dp, ElectricEmerald.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
            ) {
                val pitchW = maxWidth
                val pitchH = maxHeight

                // Pitch lines
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val lineCol = Color.White.copy(alpha = 0.35f)
                    drawLine(lineCol, Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height), 2f)
                    drawCircle(lineCol, radius = size.height * 0.18f, center = Offset(size.width / 2f, size.height / 2f), style = Stroke(2f))
                    drawRect(lineCol, topLeft = Offset(0f, size.height * 0.22f), size = androidx.compose.ui.geometry.Size(size.width * 0.16f, size.height * 0.56f), style = Stroke(2f))
                    drawRect(lineCol, topLeft = Offset(size.width * 0.84f, size.height * 0.22f), size = androidx.compose.ui.geometry.Size(size.width * 0.16f, size.height * 0.56f), style = Stroke(2f))
                }

                activeFormation.slots.forEach { slot ->
                    val player = starters.firstOrNull { it.startingSlot == slot.slotIndex }
                    if (player != null) {
                        val isSelected = currentSelected?.id == player.id
                        val (accent, _) = rarityColors(player.rarity)
                        val xFrac = ((slot.normX + 1.0f) * 0.48f + 0.04f).coerceIn(0.06f, 0.90f)
                        val yFrac = ((slot.normZ + 0.85f) / 1.70f).coerceIn(0.08f, 0.86f)

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .offset(x = pitchW * xFrac - 28.dp, y = pitchH * yFrac - 24.dp)
                                .width(64.dp)
                                .clickable {
                                    if (currentSelected == null) {
                                        selectedPlayer = player
                                    } else if (currentSelected.id == player.id) {
                                        selectedPlayer = null
                                    } else {
                                        onSwapPlayers(currentSelected, player)
                                        selectedPlayer = null
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) ElectricEmerald else ObsidianBg.copy(alpha = 0.88f))
                                    .border(2.dp, if (isSelected) Color.White else accent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = player.ovr.toString(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Black),
                                    color = if (isSelected) ObsidianBg else accent
                                )
                            }
                            Text(
                                text = "${slot.position.name} ${player.name.substringAfterLast(' ')}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(ObsidianBg.copy(alpha = 0.72f))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }

        // Right 42%: Selected Player Training Panel + Team Mentality + Reserves List
        Column(
            modifier = Modifier
                .weight(0.42f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Tactics selector
            GlassCard {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.teamTactics, style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TeamTactic.entries.forEach { t ->
                            val lbl = when (t) {
                                TeamTactic.BALANCED -> strings.balanced
                                TeamTactic.ATTACKING -> strings.attacking
                                TeamTactic.DEFENSIVE -> strings.defensive
                                TeamTactic.HIGH_PRESS -> strings.highPress
                            }
                            FilterChip(
                                selected = activeTactic == t,
                                onClick = { onTacticSelected(t) },
                                label = { Text(lbl, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }

            // Selected Player Upgrade & Training Panel
            if (currentSelected != null) {
                val cost = trainingCostOf(currentSelected)
                GlassCard(accentBorder = ChampionshipGold) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${currentSelected.name} (${currentSelected.position})",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                "OVR ${currentSelected.ovr} • PAC ${currentSelected.pace} • SHO ${currentSelected.shooting} • PAS ${currentSelected.passing}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Text(
                                if (currentSelected.ovr >= 99) strings.maxLevel else "${strings.upgradeCost}: $cost",
                                style = MaterialTheme.typography.labelSmall,
                                color = ChampionshipGold
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        PrimaryActionButton(
                            text = strings.trainPlayer,
                            onClick = { onTrainPlayer(currentSelected) },
                            enabled = currentSelected.ovr < 99 && state.profile.coins >= cost,
                            testTag = "train_player_btn",
                            containerColor = ChampionshipGold
                        )
                    }
                }
            }

            // Reserves list (tap to swap with selected starter!)
            GlassCard(modifier = Modifier.weight(1f).fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(strings.benchAndClub, style = MaterialTheme.typography.titleSmall, color = ElectricEmerald)
                    Text(strings.tapToSwap, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(reserves, key = { it.id }) { res ->
                            val isSel = currentSelected?.id == res.id
                            val (accent, _) = rarityColors(res.rarity)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSel) ElectricEmerald.copy(alpha = 0.16f) else ObsidianBg.copy(alpha = 0.65f))
                                    .border(1.dp, if (isSel) ElectricEmerald else GlassBorder, RoundedCornerShape(10.dp))
                                    .clickable {
                                        if (currentSelected == null) {
                                            selectedPlayer = res
                                        } else if (currentSelected.id == res.id) {
                                            selectedPlayer = null
                                        } else {
                                            onSwapPlayers(currentSelected, res)
                                            selectedPlayer = null
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("${res.ovr}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black), color = accent)
                                    Column {
                                        Text(res.name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                                        Text("${res.position} • ${res.nationCode} • PAC ${res.pace} SHO ${res.shooting}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                    }
                                }
                                Text(res.clubTag, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
