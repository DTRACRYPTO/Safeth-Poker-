package com.example.poker.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.annotation.DrawableRes
import com.example.R
import com.example.poker.engine.TableTier
import com.example.poker.ui.components.ChipStackBadge
import com.example.poker.ui.components.InGameHbarDepositSheet
import com.example.poker.ui.components.PracticeDisclaimerPill
import com.example.poker.ui.components.SafethTokenLogo
import com.example.poker.ui.components.WalletBalanceComponent
import com.example.poker.ui.components.formatChips
import com.example.poker.ui.viewmodel.LobbyUiState
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.CardroomSurfaceHighest
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LobbyScreen(
    uiState: LobbyUiState,
    onClaimFreeRefill: () -> Unit,
    onUpdateAlias: (String) -> Unit,
    onOpenWalletScreen: () -> Unit,
    onEnterTable: (TableTier, Long) -> Unit,
    onEnterBlackjack: () -> Unit = {},
    onEnterRoulette: () -> Unit = {},
    onEnterSlots: () -> Unit = {},
    onInitiateWalletConnect: () -> Unit = {},
    onRequestHbarDepositSign: (Double) -> Unit = {},
    onVerifyHbarDeposit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val profile = uiState.profile
    val wallet = uiState.hederaWallet
    var selectedTierForBuyIn by remember { mutableStateOf<TableTier?>(null) }
    var showAliasDialog by remember { mutableStateOf(false) }
    var showBuyInHbarDepositSheet by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header: Avatar, Alias, Practice Chip Bankroll
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        SafethTokenLogo(size = 44.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Image(
                            painter = painterResource(id = R.drawable.img_avatar_strategist),
                            contentDescription = "Player avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "SAFETH POKER",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = profile.alias,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(
                                    onClick = { showAliasDialog = true },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("edit_alias_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit player alias",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ChipStackBadge(
                            amount = profile.practiceChips,
                            suffix = "SAFETH",
                            modifier = Modifier.testTag("bankroll_badge"),
                        )
                        if (profile.practiceChips < 1_000L) {
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = onClaimFreeRefill,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quick_refill_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AddCircleOutline,
                                    contentDescription = "Claim free practice chip refill",
                                    tint = EmeraldSecondary,
                                )
                            }
                        }
                    }
                }
            }

            // Live Hedera & Safeth Cash Balance Summary
            item {
                WalletBalanceComponent(
                    compact = true,
                    onOpenWallet = onOpenWalletScreen,
                )
            }

            // Compliance / Mode Pill
            if (!wallet.isConnected) {
                item {
                    PracticeDisclaimerPill(modifier = Modifier.fillMaxWidth())
                }
            }

            // Hero Cardroom Banner
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.35f)),
                    colors = CardDefaults.cardColors(containerColor = CardroomSurface),
                ) {
                    Box(modifier = Modifier.fillMaxWidth().height(210.dp)) {
                        Image(
                            painter = painterResource(id = R.drawable.img_cardroom_hero),
                            contentDescription = "Emerald felt poker table and chips",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.25f),
                                            Color(0xE607110D),
                                        ),
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Texas Hold'em Lounge",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Automated pot pooling, side-pot math & deterministic showdown settlement in virtual practice chips.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Button(
                                onClick = { selectedTierForBuyIn = TableTier.MICRO_VELVET },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = GoldPrimary,
                                    contentColor = GoldOnPrimary,
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quick_seat_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Take a Seat", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            // Quick Stats Strip
            item {
                val winRate = if (profile.handsPlayed == 0) 0 else {
                    (profile.handsWon * 100) / profile.handsPlayed
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StatTile(
                        label = "Hands Played",
                        value = "${profile.handsPlayed}",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Win Rate",
                        value = "$winRate%",
                        modifier = Modifier.weight(1f),
                    )
                    StatTile(
                        label = "Best Pot",
                        value = formatChips(profile.biggestPotWon),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Table Stakes Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Safeth Cash Tables",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    TextButton(
                        onClick = onClaimFreeRefill,
                        modifier = Modifier.testTag("claim_refill_text_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddCircleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = EmeraldSecondary,
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Free +2,500 Safeth Cash", color = EmeraldSecondary)
                    }
                }
            }

            // 4 Colored Poker Stake Rooms with Distinct Odds
            items(TableTier.entries, key = { it.id }) { tier ->
                TableTierCard(
                    tier = tier,
                    canAffordMin = profile.practiceChips >= tier.minBuyIn,
                    onClick = { selectedTierForBuyIn = tier },
                )
            }

            // Casino Arcade Rooms for Safeth Cash
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Safeth Cash Casino Rooms",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Unique table themes, custom odds modes, and dedicated room audio",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            item {
                CasinoArcadeRoomCard(
                    title = "Blackjack",
                    subtitle = "Teal Classic 3:2 or Gold Boosted 2:1 (with 5-Card Charlie)",
                    badge = "3:2 & 2:1 Odds",
                    accentColor = Color(0xFF5AD2A0),
                    imageRes = R.drawable.img_room_blackjack,
                    contentDesc = "Safeth Cash Blackjack room card",
                    testTag = "casino_room_blackjack",
                    onClick = onEnterBlackjack,
                )
            }

            item {
                CasinoArcadeRoomCard(
                    title = "European Roulette",
                    subtitle = "Crimson 35:1 Classic & Royal Emerald 40:1 Straight Boost",
                    badge = "35:1 & 40:1",
                    accentColor = Color(0xFFFF8A8A),
                    imageRes = R.drawable.img_room_roulette,
                    contentDesc = "Safeth Cash Roulette room card",
                    testTag = "casino_room_roulette",
                    onClick = onEnterRoulette,
                )
            }

            item {
                CasinoArcadeRoomCard(
                    title = "Safeth 777 Slots",
                    subtitle = "Amethyst Lounge & 2× Jackpot Vault • Looping Lounge Music",
                    badge = "Up to 98% RTP",
                    accentColor = Color(0xFFBA7AFF),
                    imageRes = R.drawable.img_room_slots,
                    contentDesc = "Safeth Cash Slots room card",
                    testTag = "casino_room_slots",
                    showMusicPill = true,
                    onClick = onEnterSlots,
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    // Buy-In Modal Bottom Sheet
    selectedTierForBuyIn?.let { tier ->
        BuyInBottomSheet(
            tier = tier,
            availableChips = profile.practiceChips,
            onDismiss = { selectedTierForBuyIn = null },
            onClaimFreeRefill = onClaimFreeRefill,
            onDepositHbarViaHashPack = {
                onInitiateWalletConnect()
                showBuyInHbarDepositSheet = true
            },
            onConfirmBuyIn = { amount ->
                selectedTierForBuyIn = null
                onEnterTable(tier, amount)
            },
        )
    }

    if (showBuyInHbarDepositSheet) {
        InGameHbarDepositSheet(
            walletState = wallet,
            onInitiateWalletConnect = onInitiateWalletConnect,
            onRequestHbarDepositSign = onRequestHbarDepositSign,
            onVerifyAndCredit = onVerifyHbarDeposit,
            onDismiss = { showBuyInHbarDepositSheet = false },
            title = "Deposit HBAR for Table Buy-In",
            verifyButtonLabel = "Verify Deposit & Credit Safeth Cash",
        )
    }

    if (showAliasDialog) {
        AliasEditDialog(
            currentAlias = profile.alias,
            onDismiss = { showAliasDialog = false },
            onSave = { newAlias ->
                onUpdateAlias(newAlias)
                showAliasDialog = false
            },
        )
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = CardroomSurfaceHigh,
        border = BorderStroke(1.dp, OutlineSubtle),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun TableTierCard(
    tier: TableTier,
    canAffordMin: Boolean,
    onClick: () -> Unit,
) {
    val accent = Color(tier.accentColorArgb)
    val feltSwatch = Color(tier.feltCenterArgb)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag("tier_card_${tier.id}"),
        shape = MaterialTheme.shapes.medium,
        color = CardroomSurfaceHigh,
        border = BorderStroke(1.2.dp, accent.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Surface(
                    shape = CircleShape,
                    color = feltSwatch,
                    border = BorderStroke(1.5.dp, accent),
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when (tier) {
                                TableTier.MICRO_VELVET -> Icons.Default.Casino
                                TableTier.EMERALD_CLUB -> Icons.Outlined.Groups
                                TableTier.GOLD_SALON -> Icons.Default.EmojiEvents
                                TableTier.CRIMSON_ROYALE -> Icons.Default.LocalFireDepartment
                            },
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = tier.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                        ) {
                            Text(
                                text = tier.oddsBadge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = "${tier.subtitle} • ${tier.oddsLabel}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CardroomSurfaceHighest,
                        ) {
                            Text(
                                text = "Blinds ${tier.blindsLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = CardroomSurfaceHighest,
                        ) {
                            Text(
                                text = "Buy-in ${formatChips(tier.minBuyIn)}–${formatChips(tier.maxBuyIn)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = if (canAffordMin) "Open ${tier.title} buy-in" else "Refill needed",
                tint = accent,
            )
        }
    }
}

@Composable
private fun CasinoArcadeRoomCard(
    title: String,
    subtitle: String,
    badge: String,
    accentColor: Color,
    @DrawableRes imageRes: Int,
    contentDesc: String,
    testTag: String,
    showMusicPill: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(112.dp)
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = MaterialTheme.shapes.large,
        color = CardroomSurfaceHigh,
        border = BorderStroke(1.2.dp, accentColor.copy(alpha = 0.5f)),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = imageRes),
                contentDescription = contentDesc,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xEB080C10), Color(0x99080C10)),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = accentColor.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.65f)),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        if (showMusicPill) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Includes background music",
                                tint = GoldPrimary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Enter $title room",
                            tint = ObsidianBg,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BuyInBottomSheet(
    tier: TableTier,
    availableChips: Long,
    onDismiss: () -> Unit,
    onClaimFreeRefill: () -> Unit,
    onDepositHbarViaHashPack: () -> Unit,
    onConfirmBuyIn: (Long) -> Unit,
) {
    val maxPossible = minOf(tier.maxBuyIn, availableChips)
    val canBuyIn = availableChips >= tier.minBuyIn
    var sliderValue by remember(availableChips, tier) {
        val initial = tier.defaultBuyIn.coerceIn(tier.minBuyIn, maxOf(tier.minBuyIn, maxPossible))
        mutableFloatStateOf(initial.toFloat())
    }
    val chosenAmount = if (canBuyIn) {
        ((sliderValue.toLong() / 50L) * 50L).coerceIn(tier.minBuyIn, maxPossible)
    } else {
        tier.minBuyIn
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardroomSurface,
        contentColor = TextPrimary,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Sit at ${tier.title}",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
            )
            Text(
                text = "Blinds ${tier.blindsLabel} • 5-Seat Texas Hold'em • Safeth Cash",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = CardroomSurfaceHigh,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Table Buy-In", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                        Text(
                            text = "${formatChips(chosenAmount)} Safeth Cash",
                            style = MaterialTheme.typography.titleLarge,
                            color = GoldPrimary,
                        )
                    }

                    if (canBuyIn && maxPossible > tier.minBuyIn) {
                        Slider(
                            value = sliderValue,
                            onValueChange = { sliderValue = it },
                            valueRange = tier.minBuyIn.toFloat()..maxPossible.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = GoldPrimary,
                                activeTrackColor = GoldPrimary,
                                inactiveTrackColor = OutlineSubtle,
                            ),
                            modifier = Modifier.testTag("buyin_slider"),
                        )
                    }

                    Text(
                        text = "Available Safeth Cash Wallet: ${formatChips(availableChips)} SAFETH",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }

            if (!canBuyIn) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = EmeraldContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Your Safeth Cash balance is below the ${formatChips(tier.minBuyIn)} table minimum. Claim a free top-up to join!",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Button(
                    onClick = onClaimFreeRefill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldSecondary,
                        contentColor = ObsidianBg,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("sheet_refill_button"),
                ) {
                    Text("Claim Free +2,500 Safeth Cash", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = { onConfirmBuyIn(chosenAmount) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldPrimary,
                        contentColor = GoldOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("confirm_buyin_button"),
                ) {
                    Text("Join Table (${formatChips(chosenAmount)} Safeth Cash)", fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = onDepositHbarViaHashPack,
                border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("buyin_deposit_hbar_button"),
            ) {
                Text("Deposit HBAR via HashPack (WalletConnect)", color = EmeraldSecondary, fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = onDismiss,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize(),
            ) {
                Text("Cancel", color = TextSecondary)
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun AliasEditDialog(
    currentAlias: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(currentAlias) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardroomSurface,
        title = { Text("Player Table Alias", color = TextPrimary) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.length <= 18) text = it },
                label = { Text("Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("alias_input"),
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(text) },
                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = GoldOnPrimary),
                modifier = Modifier.testTag("save_alias_button"),
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}
