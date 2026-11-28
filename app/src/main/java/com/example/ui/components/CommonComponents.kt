package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CardRarity
import com.example.data.PlayerCardEntity
import com.example.ui.theme.CardBronze
import com.example.ui.theme.CardIconViolet
import com.example.ui.theme.CardSilver
import com.example.ui.theme.ChampionshipGold
import com.example.ui.theme.ElectricEmerald
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    accentBorder: Color = GlassBorder,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = GlassSurface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, accentBorder.copy(alpha = 0.55f))
    ) {
        content()
    }
}

@Composable
fun CoinBadge(coins: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(GlassSurfaceElevated)
            .border(1.dp, ChampionshipGold.copy(alpha = 0.5f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.MonetizationOn,
            contentDescription = "Coins",
            tint = ChampionshipGold,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "%,d".format(coins),
            style = MaterialTheme.typography.labelLarge,
            color = ChampionshipGold
        )
    }
}

@Composable
fun PrimaryActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String = "primary_action_btn",
    containerColor: Color = ElectricEmerald,
    contentColor: Color = ObsidianBg,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = GlassSurfaceElevated,
            disabledContentColor = TextSecondary
        )
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun rarityColors(rarityName: String): Pair<Color, Color> =
    when (runCatching { CardRarity.valueOf(rarityName) }.getOrDefault(CardRarity.GOLD)) {
        CardRarity.ICON -> CardIconViolet to ChampionshipGold
        CardRarity.GOLD -> ChampionshipGold to Color(0xFF6B4F00)
        CardRarity.SILVER -> CardSilver to Color(0xFF42526B)
        CardRarity.BRONZE -> CardBronze to Color(0xFF5A321C)
    }

/**
 * Signature Ultimate Team Player Card with rarity metallic gradient, OVR, Position, and 6 attributes.
 */
@Composable
fun UltimatePlayerCard(
    player: PlayerCardEntity,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    compact: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val (accent, deep) = rarityColors(player.rarity)
    val borderCol = if (selected) ElectricEmerald else accent
    val cardWidth = if (compact) 114.dp else 142.dp

    Box(
        modifier = modifier
            .width(cardWidth)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(deep.copy(alpha = 0.92f), ObsidianBg.copy(alpha = 0.96f))
                )
            )
            .border(if (selected) 2.dp else 1.2.dp, borderCol, RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(if (compact) 8.dp else 10.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = player.ovr.toString(),
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = if (compact) 20.sp else 24.sp,
                            fontWeight = FontWeight.Black
                        ),
                        color = accent
                    )
                    Text(
                        text = player.position,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Box(
                        modifier = Modifier
                            .size(if (compact) 26.dp else 32.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.2f))
                            .border(1.dp, accent.copy(alpha = 0.65f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = player.clubTag,
                            tint = accent,
                            modifier = Modifier.size(if (compact) 15.dp else 18.dp)
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = player.nationCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = player.name,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = if (compact) 11.sp else 12.sp),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(6.dp))
            // 6 core Ultimate Team stats in 2x3 grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    StatMini("PAC", player.pace)
                    StatMini("SHO", player.shooting)
                    StatMini("PAS", player.passing)
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    StatMini("DRI", player.dribbling)
                    StatMini("DEF", player.defending)
                    StatMini("PHY", player.physical)
                }
            }
        }
    }
}

@Composable
private fun StatMini(label: String, value: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = if (value >= 85) ElectricEmerald else TextPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}

@Composable
fun ClubCrestDot(primaryHex: Long, shortCode: String, sizeDp: Int = 34) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Color(primaryHex))
            .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = shortCode.take(3),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Black),
            color = if (primaryHex == 0xFFF2F5FAL || primaryHex == 0xFFF59E0BL) ObsidianBg else Color.White
        )
    }
}
