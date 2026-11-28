package com.example.casino.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.casino.engine.BlackjackOutcome
import com.example.casino.engine.BlackjackRoomMode
import com.example.casino.viewmodel.BlackjackUiState
import com.example.poker.ui.components.ChipStackBadge
import com.example.poker.ui.components.InGameHbarDepositSheet
import com.example.poker.ui.components.PlayingCardView
import com.example.poker.ui.components.formatChips
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun BlackjackScreen(
    uiState: BlackjackUiState,
    isAudioMuted: Boolean,
    onToggleAudio: () -> Unit,
    onSelectMode: (BlackjackRoomMode) -> Unit,
    onSelectBet: (Long) -> Unit,
    onDeal: () -> Unit,
    onHit: () -> Unit,
    onStand: () -> Unit,
    onDoubleDown: () -> Unit,
    onInitiateWalletConnect: () -> Unit,
    onRequestHbarDepositSign: (Double) -> Unit,
    onVerifyHbarDepositAndCredit: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onLeave() }
    var showDepositSheet by remember { mutableStateOf(false) }

    val mode = uiState.mode
    val accent = Color(mode.accentArgb)
    val feltCenter = Color(mode.feltCenterArgb)
    val feltMid = Color(mode.feltMidArgb)
    val feltEdge = Color(mode.feltEdgeArgb)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    IconButton(
                        onClick = onLeave,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("blackjack_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to lobby",
                            tint = TextPrimary,
                        )
                    }
                    Column {
                        Text(
                            text = "Blackjack • Safeth Cash",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${mode.title} • ${mode.oddsBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = {
                            onInitiateWalletConnect()
                            showDepositSheet = true
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("blackjack_deposit_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountBalanceWallet,
                            contentDescription = "Deposit HBAR for Safeth Cash",
                            tint = EmeraldSecondary,
                        )
                    }
                    IconButton(
                        onClick = onToggleAudio,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("blackjack_audio_toggle"),
                    ) {
                        Icon(
                            imageVector = if (isAudioMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = if (isAudioMuted) "Unmute audio" else "Mute audio",
                            tint = if (isAudioMuted) TextSecondary else accent,
                        )
                    }
                    ChipStackBadge(
                        amount = uiState.safethCashBalance,
                        suffix = "SAFETH",
                        accentColor = accent,
                    )
                }
            }

            // Room Graphic Header
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                color = CardroomSurface,
                modifier = Modifier.fillMaxWidth().height(94.dp),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_room_blackjack),
                        contentDescription = "Blackjack room banner artwork",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(Color(0xDC081210), Color(0x88081210)),
                                ),
                            ),
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = mode.title.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                    }
                }
            }

            // Room Odds Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BlackjackRoomMode.entries.forEach { roomMode ->
                    val selected = roomMode == mode
                    val roomAccent = Color(roomMode.accentArgb)
                    FilterChip(
                        selected = selected,
                        enabled = !uiState.isRoundActive,
                        onClick = { onSelectMode(roomMode) },
                        label = {
                            Text(
                                text = "${roomMode.title} (${roomMode.oddsBadge})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = roomAccent.copy(alpha = 0.22f),
                            selectedLabelColor = roomAccent,
                            containerColor = CardroomSurfaceHigh,
                            labelColor = TextSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("blackjack_mode_${roomMode.id}"),
                    )
                }
            }

            // Blackjack Felt Table
            Surface(
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(2.dp, accent.copy(alpha = 0.55f)),
                color = feltEdge,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 14.dp),
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(feltCenter, feltMid, feltEdge),
                                center = Offset(size.width * 0.5f, size.height * 0.45f),
                                radius = maxOf(size.width, size.height) * 0.72f,
                            ),
                        )
                        drawCircle(
                            color = accent.copy(alpha = 0.22f),
                            radius = size.minDimension * 0.58f,
                            center = Offset(size.width * 0.5f, -size.height * 0.1f),
                            style = Stroke(width = 3f),
                        )
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        // Dealer Zone
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            ) {
                                val dealerLabel = if (uiState.dealerCards.isEmpty()) {
                                    "DEALER"
                                } else {
                                    "DEALER • ${uiState.visibleDealerScore}"
                                }
                                Text(
                                    text = dealerLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (uiState.dealerCards.isEmpty()) {
                                    repeat(2) { idx ->
                                        PlayingCardView(
                                            card = null,
                                            faceUp = false,
                                            slotLabel = if (idx == 0) "D1" else "D2",
                                            modifier = Modifier.width(66.dp),
                                        )
                                    }
                                } else {
                                    uiState.dealerCards.forEachIndexed { idx, card ->
                                        val faceUp = !(uiState.dealerHoleHidden && idx == 1)
                                        AnimatedVisibility(
                                            visible = true,
                                            enter = fadeIn() + scaleIn(
                                                initialScale = 0.8f,
                                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                            ),
                                        ) {
                                            PlayingCardView(
                                                card = card,
                                                faceUp = faceUp,
                                                highlighted = !uiState.isRoundActive &&
                                                    uiState.outcome == BlackjackOutcome.DEALER_WIN,
                                                modifier = Modifier.width(66.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Felt Center Banner
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.48f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = "BLACKJACK PAYS ${mode.blackjackNumerator}:${mode.blackjackDenominator} • INSURANCE CLOSED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                )
                                Text(
                                    text = uiState.statusBanner,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.testTag("blackjack_status_banner"),
                                )
                            }
                        }

                        // Player Zone
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (uiState.playerCards.isEmpty()) {
                                    repeat(2) { idx ->
                                        PlayingCardView(
                                            card = null,
                                            faceUp = true,
                                            slotLabel = if (idx == 0) "P1" else "P2",
                                            modifier = Modifier.width(72.dp),
                                        )
                                    }
                                } else {
                                    uiState.playerCards.forEach { card ->
                                        AnimatedVisibility(
                                            visible = true,
                                            enter = fadeIn() + slideInVertically { it / 3 },
                                        ) {
                                            PlayingCardView(
                                                card = card,
                                                faceUp = true,
                                                highlighted = uiState.lastPayout > uiState.activeWager,
                                                modifier = Modifier.width(72.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                            ) {
                                val softLabel = if (uiState.playerIsSoft && uiState.playerScore <= 21) " (Soft)" else ""
                                val playerText = if (uiState.playerCards.isEmpty()) {
                                    "YOUR HAND • STAKE ${formatChips(uiState.selectedBet)} SAFETH"
                                } else {
                                    "YOUR HAND • ${uiState.playerScore}$softLabel • WAGER ${formatChips(uiState.activeWager)}"
                                }
                                Text(
                                    text = playerText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Stake Chips Selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(25L, 50L, 100L, 250L, 500L).forEach { chip ->
                    val selected = uiState.selectedBet == chip
                    FilterChip(
                        selected = selected,
                        enabled = !uiState.isRoundActive,
                        onClick = { onSelectBet(chip) },
                        label = {
                            Text(
                                text = "$chip",
                                fontFamily = JetBrainsMonoFontFamily,
                                maxLines = 1,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = GoldContainer,
                            selectedLabelColor = GoldPrimary,
                            containerColor = CardroomSurfaceHigh,
                            labelColor = TextSecondary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("blackjack_chip_$chip"),
                    )
                }
            }

            // Action Buttons
            if (!uiState.isRoundActive) {
                Button(
                    onClick = onDeal,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = GoldPrimary,
                        contentColor = GoldOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .height(54.dp)
                        .testTag("blackjack_deal_button"),
                ) {
                    Icon(
                        imageVector = Icons.Default.Casino,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Deal Hand (${formatChips(uiState.selectedBet)} Safeth Cash)",
                        fontWeight = FontWeight.Bold,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onHit,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSecondary,
                            contentColor = ObsidianBg,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(52.dp)
                            .testTag("blackjack_hit_button"),
                    ) {
                        Text("Hit", fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = onStand,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = GoldPrimary,
                            contentColor = GoldOnPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(52.dp)
                            .testTag("blackjack_stand_button"),
                    ) {
                        Text("Stand", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = onDoubleDown,
                        enabled = uiState.canDoubleDown,
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .height(52.dp)
                            .testTag("blackjack_double_button"),
                    ) {
                        Text(
                            text = "2× Double",
                            color = if (uiState.canDoubleDown) accent else TextSecondary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showDepositSheet) {
        InGameHbarDepositSheet(
            walletState = uiState.hederaWallet,
            onInitiateWalletConnect = onInitiateWalletConnect,
            onRequestHbarDepositSign = onRequestHbarDepositSign,
            onVerifyAndCredit = onVerifyHbarDepositAndCredit,
            onDismiss = { showDepositSheet = false },
            title = "Deposit HBAR for Blackjack",
            verifyButtonLabel = "Verify Deposit & Credit Safeth Cash",
        )
    }
}
