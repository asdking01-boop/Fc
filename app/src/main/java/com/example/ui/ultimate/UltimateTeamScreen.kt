package com.example.ui.ultimate

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OriginalClubCatalog
import com.example.data.PackType
import com.example.data.PlayerCardEntity
import com.example.data.PositionGroup
import com.example.i18n.KrasStrings
import com.example.ui.MainUiState
import com.example.ui.components.CoinBadge
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryActionButton
import com.example.ui.components.UltimatePlayerCard
import com.example.ui.theme.CardBronze
import com.example.ui.theme.CardIconViolet
import com.example.ui.theme.CardSilver
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun UltimateTeamScreen(
    state: MainUiState,
    strings: KrasStrings,
    sellValueOf: (PlayerCardEntity) -> Int,
    onBuyPlayer: (OriginalClubCatalog.PlayerTemplate) -> Unit,
    onSellReserve: (PlayerCardEntity) -> Unit,
    onOpenPack: (PackType) -> Unit,
    onDismissPackReveal: () -> Unit
) {
    var subTab by remember { mutableIntStateOf(0) } // 0 = Pack Store, 1 = Transfer Market, 2 = Sell Reserves
    var searchQuery by remember { mutableStateOf("") }
    var posFilter by remember { mutableStateOf<PositionGroup?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = subTab == 0,
                        onClick = { subTab = 0 },
                        label = { Text(strings.packStore) },
                        modifier = Modifier.testTag("ut_tab_store")
                    )
                    FilterChip(
                        selected = subTab == 1,
                        onClick = { subTab = 1 },
                        label = { Text(strings.transferMarket) },
                        modifier = Modifier.testTag("ut_tab_market")
                    )
                    FilterChip(
                        selected = subTab == 2,
                        onClick = { subTab = 2 },
                        label = { Text(strings.sellPlayer) },
                        modifier = Modifier.testTag("ut_tab_sell")
                    )
                }
                CoinBadge(coins = state.profile.coins)
            }

            when (subTab) {
                0 -> {
                    // Animated Pack Store
                    LazyRow(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val packs = listOf(
                            Triple(PackType.BRONZE, strings.bronzePack, CardBronze),
                            Triple(PackType.SILVER, strings.silverPack, CardSilver),
                            Triple(PackType.GOLD, strings.goldPack, ChampionshipGold),
                            Triple(PackType.ELITE, strings.elitePack, CardIconViolet)
                        )
                        items(packs) { (packType, title, accent) ->
                            GlassCard(
                                accentBorder = accent,
                                modifier = Modifier
                                    .width(210.dp)
                                    .height(276.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize().padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(145.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .border(1.dp, accent.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                    ) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_pack_gold),
                                            contentDescription = title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Brush.verticalGradient(
                                                        listOf(Color.Transparent, accent.copy(alpha = 0.35f), ObsidianBg.copy(alpha = 0.85f))
                                                    )
                                                )
                                        )
                                        Text(
                                            text = "${packType.minOvr}–${packType.maxOvr} OVR • ${packType.cardCount}x",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Color.White,
                                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp)
                                        )
                                    }
                                    Text(title, style = MaterialTheme.typography.titleSmall, color = accent, maxLines = 1)
                                    PrimaryActionButton(
                                        text = "${strings.openPack} (%,d)".format(packType.costCoins),
                                        onClick = { onOpenPack(packType) },
                                        enabled = state.profile.coins >= packType.costCoins,
                                        testTag = "open_pack_${packType.name.lowercase()}",
                                        containerColor = accent,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Transfer Market
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(strings.searchPlayers) },
                            singleLine = true,
                            modifier = Modifier.width(210.dp).height(52.dp)
                        )
                        FilterChip(selected = posFilter == null, onClick = { posFilter = null }, label = { Text(strings.allPositions) })
                        PositionGroup.entries.forEach { grp ->
                            FilterChip(selected = posFilter == grp, onClick = { posFilter = grp }, label = { Text(grp.name) })
                        }
                    }

                    val ownedIds = remember(state.squad) { state.squad.map { it.catalogId }.toSet() }
                    val marketPlayers = remember(searchQuery, posFilter) {
                        OriginalClubCatalog.allPlayers
                            .filter { p ->
                                (posFilter == null || p.position.roleGroup == posFilter) &&
                                    (searchQuery.isBlank() || p.name.contains(searchQuery, ignoreCase = true))
                            }
                            .sortedByDescending { it.ovr }
                    }

                    LazyRow(
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(marketPlayers, key = { it.catalogId }) { tmpl ->
                            val isOwned = ownedIds.contains(tmpl.catalogId)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                UltimatePlayerCard(player = tmpl.toEntity(), compact = false)
                                PrimaryActionButton(
                                    text = if (isOwned) strings.owned else "${strings.buyNow} %,d".format(tmpl.marketPrice),
                                    onClick = { onBuyPlayer(tmpl) },
                                    enabled = !isOwned && state.profile.coins >= tmpl.marketPrice,
                                    testTag = "buy_${tmpl.catalogId}",
                                    containerColor = if (isOwned) ObsidianBg else ElectricEmerald,
                                    modifier = Modifier.width(142.dp)
                                )
                            }
                        }
                    }
                }

                2 -> {
                    // Sell Reserves
                    val reserves = state.squad.filter { it.startingSlot < 0 }.sortedByDescending { it.ovr }
                    if (reserves.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No reserve players available to sell.", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                        }
                    } else {
                        LazyRow(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(reserves, key = { it.id }) { player ->
                                val valCoins = sellValueOf(player)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    UltimatePlayerCard(player = player, compact = false)
                                    OutlinedButton(
                                        onClick = { onSellReserve(player) },
                                        modifier = Modifier.width(142.dp).height(44.dp)
                                    ) {
                                        Text("${strings.sellPlayer} +$valCoins", color = ChampionshipGold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Animated Pack Opening Cinematic Walkout Modal!
        val pulled = state.revealedPackCards
        if (pulled != null && pulled.isNotEmpty()) {
            PackRevealWalkoutOverlay(
                cards = pulled,
                strings = strings,
                onDismiss = onDismissPackReveal
            )
        }
    }
}

@Composable
private fun PackRevealWalkoutOverlay(
    cards: List<PlayerCardEntity>,
    strings: KrasStrings,
    onDismiss: () -> Unit
) {
    val revealScale = remember(cards) { Animatable(0.35f) }
    LaunchedEffect(cards) {
        revealScale.animateTo(
            targetValue = 1.0f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    listOf(ChampionshipGold.copy(alpha = 0.28f), ObsidianBg.copy(alpha = 0.94f), ObsidianBg)
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.scale(revealScale.value)
        ) {
            Text(strings.packRevealTitle, style = MaterialTheme.typography.displayMedium, color = ChampionshipGold)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                cards.forEach { card ->
                    UltimatePlayerCard(player = card, compact = false)
                }
            }
            Spacer(Modifier.height(6.dp))
            PrimaryActionButton(
                text = strings.addToClub,
                onClick = onDismiss,
                testTag = "dismiss_pack_reveal_btn",
                containerColor = ElectricEmerald,
                modifier = Modifier.width(220.dp)
            )
        }
    }
}
