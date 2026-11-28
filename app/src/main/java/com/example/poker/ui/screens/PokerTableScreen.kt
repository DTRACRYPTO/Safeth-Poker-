package com.example.poker.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.poker.engine.AiPersona
import com.example.poker.engine.Card
import com.example.poker.engine.Rank
import com.example.poker.engine.Suit
import com.example.poker.engine.TableTier
import com.example.poker.ui.components.InGameHbarDepositSheet
import com.example.poker.ui.components.PokerTable
import com.example.poker.ui.components.formatChips
import com.example.poker.ui.viewmodel.BettingRoundPhase
import com.example.poker.ui.viewmodel.PokerGameUiState
import com.example.poker.ui.viewmodel.PokerGameViewModel
import com.example.poker.ui.viewmodel.SeatState
import com.example.poker.ui.viewmodel.Street
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.CardroomSurfaceHigh
import com.example.ui.theme.CrimsonError
import com.example.ui.theme.CrimsonOnContainer
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldOnContainer
import com.example.ui.theme.EmeraldSecondary
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldOnPrimary
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.OutlineSubtle
import com.example.ui.theme.SafethPokerTheme
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PokerTableScreen(
    viewModel: PokerGameViewModel,
    onLeaveTable: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isAudioMuted by viewModel.isAudioMuted.collectAsStateWithLifecycle()
    PokerTableScreen(
        uiState = uiState,
        onFold = viewModel::onHumanFold,
        onCheckOrCall = viewModel::onHumanCheckOrCall,
        onRaiseTo = viewModel::onHumanRaiseTo,
        onAllIn = viewModel::onHumanAllIn,
        onDealNextHand = viewModel::dealNextHand,
        onRebuyFromBankroll = viewModel::rebuyFromBankroll,
        onClaimRefillAndRebuy = viewModel::claimRefillAndRebuy,
        onSubmitOnChainMicroBet = viewModel::submitOnChainMicroBet,
        onExecuteSmartContractPayout = viewModel::executeSmartContractPayout,
        onLeaveTable = { viewModel.cashOutAndLeave(onLeaveTable) },
        isAudioMuted = isAudioMuted,
        onToggleAudio = viewModel::toggleAudioMute,
        onInitiateWalletConnect = viewModel::initiateWalletConnectSession,
        onRequestHbarDepositSign = viewModel::requestHbarDepositSigning,
        onVerifyHbarDepositAndCredit = { viewModel.verifyHbarDepositAndCreditTable(autoTopUpHeroStack = true) },
        modifier = modifier,
    )
}

@Composable
fun PokerTableScreen(
    uiState: PokerGameUiState,
    onFold: () -> Unit,
    onCheckOrCall: () -> Unit,
    onRaiseTo: (Long) -> Unit,
    onAllIn: () -> Unit,
    onDealNextHand: () -> Unit,
    onRebuyFromBankroll: (Long) -> Unit,
    onClaimRefillAndRebuy: (Long) -> Unit,
    onSubmitOnChainMicroBet: (Long) -> Unit,
    onExecuteSmartContractPayout: () -> Unit,
    onLeaveTable: () -> Unit,
    isAudioMuted: Boolean = false,
    onToggleAudio: () -> Unit = {},
    onInitiateWalletConnect: () -> Unit = {},
    onRequestHbarDepositSign: (Double) -> Unit = {},
    onVerifyHbarDepositAndCredit: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var showLeaveDialog by remember { mutableStateOf(false) }
    var showLedgerSheet by remember { mutableStateOf(false) }
    var showRankingsSheet by remember { mutableStateOf(false) }
    var showHbarDepositSheet by remember { mutableStateOf(false) }

    val handleLeaveRequest = {
        if (uiState.isHandComplete || uiState.heroSeat?.folded == true) {
            onLeaveTable()
        } else {
            showLeaveDialog = true
        }
    }

    BackHandler { handleLeaveRequest() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding(),
    ) {
        // Top Table Header
        TopTableHeader(
            uiState = uiState,
            isAudioMuted = isAudioMuted,
            onToggleAudio = onToggleAudio,
            onBackClick = handleLeaveRequest,
            onOpenHbarDeposit = {
                onInitiateWalletConnect()
                showHbarDepositSheet = true
            },
            onOpenLedger = { showLedgerSheet = true },
            onOpenGuide = { showRankingsSheet = true },
        )

        // Central Poker Table (Center Pot, 5 Community Card Slots, and Perimeter Player Avatars)
        val winningCardSet: Set<Card> = remember(uiState.settlementBreakdown, uiState.seats) {
            if (!uiState.isHandComplete) emptySet()
            else uiState.seats
                .filter { it.isWinner }
                .flatMap { it.showdownEvaluation?.bestFive.orEmpty() }
                .toSet()
        }

        PokerTable(
            seats = uiState.seats,
            communityCards = uiState.communityCards,
            potTotal = uiState.potTotal,
            potSlices = uiState.potSlicesPreview,
            streetLabel = uiState.street.label,
            dealerSeatIndex = uiState.dealerSeatIndex,
            activeTurnSeatIndex = uiState.activeTurnSeatIndex,
            revealOpponentCards = uiState.revealOpponentCards,
            winningCards = winningCardSet,
            heroBestHandLabel = uiState.heroBestHandLabel,
            assetSymbol = uiState.hederaWallet.activeAsset.symbol,
            onPotClick = { showLedgerSheet = true },
            handNumber = uiState.handNumber,
            isHandComplete = uiState.isHandComplete,
            tier = uiState.tier,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )

        // Bottom Intuitive Control Deck
        Surface(
            color = CardroomSurface,
            border = BorderStroke(1.dp, OutlineSubtle),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Box(modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth()) {
                    when {
                        uiState.heroNeedsRebuy -> {
                            RebuyActionDeck(
                                uiState = uiState,
                                onRebuyFromBankroll = onRebuyFromBankroll,
                                onClaimRefillAndRebuy = onClaimRefillAndRebuy,
                                onDepositHbarViaHashPack = {
                                    onInitiateWalletConnect()
                                    showHbarDepositSheet = true
                                },
                                onLeaveTable = onLeaveTable,
                            )
                        }
                        uiState.isHandComplete -> {
                            SettlementActionDeck(
                                uiState = uiState,
                                onInspectPot = { showLedgerSheet = true },
                                onDealNextHand = onDealNextHand,
                            )
                        }
                        else -> {
                            HeroBettingDeck(
                                uiState = uiState,
                                onFold = onFold,
                                onCheckOrCall = onCheckOrCall,
                                onRaiseTo = onRaiseTo,
                                onAllIn = onAllIn,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLeaveDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveDialog = false },
            containerColor = CardroomSurface,
            title = { Text("Leave Table?", color = TextPrimary) },
            text = {
                Text(
                    "Your current hand will fold and your remaining ${formatChips(uiState.heroSeat?.stack ?: 0L)} Safeth Cash will be returned to your wallet.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLeaveDialog = false
                        onLeaveTable()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = GoldOnPrimary),
                    modifier = Modifier.testTag("confirm_leave_button"),
                ) {
                    Text("Cash Out & Leave")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveDialog = false }) {
                    Text("Stay at Table", color = TextSecondary)
                }
            },
        )
    }

    if (showLedgerSheet) {
        PotInspectorBottomSheet(
            uiState = uiState,
            onSubmitOnChainMicroBet = onSubmitOnChainMicroBet,
            onExecuteSmartContractPayout = onExecuteSmartContractPayout,
            onOpenHbarDeposit = {
                showLedgerSheet = false
                onInitiateWalletConnect()
                showHbarDepositSheet = true
            },
            onDismiss = { showLedgerSheet = false },
        )
    }

    if (showHbarDepositSheet) {
        InGameHbarDepositSheet(
            walletState = uiState.hederaWallet,
            onInitiateWalletConnect = onInitiateWalletConnect,
            onRequestHbarDepositSign = onRequestHbarDepositSign,
            onVerifyAndCredit = onVerifyHbarDepositAndCredit,
            onDismiss = { showHbarDepositSheet = false },
        )
    }

    if (showRankingsSheet) {
        HandRankingsBottomSheet(onDismiss = { showRankingsSheet = false })
    }
}

@Composable
private fun TopTableHeader(
    uiState: PokerGameUiState,
    isAudioMuted: Boolean,
    onToggleAudio: () -> Unit,
    onBackClick: () -> Unit,
    onOpenHbarDeposit: () -> Unit,
    onOpenLedger: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("leave_table_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Leave poker table",
                    tint = TextPrimary,
                )
            }
            Column {
                Text(
                    text = uiState.tier.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Hand #${uiState.handNumber} • ${uiState.street.label} • Blinds ${uiState.tier.blindsLabel} • ${uiState.tier.oddsBadge}",
                    style = MaterialTheme.typography.bodySmall,
                    color = androidx.compose.ui.graphics.Color(uiState.tier.accentColorArgb),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onToggleAudio,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("toggle_audio_button"),
            ) {
                Icon(
                    imageVector = if (isAudioMuted) {
                        Icons.AutoMirrored.Filled.VolumeOff
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = if (isAudioMuted) "Unmute table audio" else "Mute table audio",
                    tint = if (isAudioMuted) TextSecondary else GoldPrimary,
                )
            }
            IconButton(
                onClick = onOpenHbarDeposit,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("table_hbar_deposit_button"),
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = "Deposit HBAR via HashPack WalletConnect",
                    tint = EmeraldSecondary,
                )
            }
            IconButton(
                onClick = onOpenLedger,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("table_pot_ledger_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                    contentDescription = "Inspect pot and payout breakdown",
                    tint = GoldPrimary,
                )
            }
            IconButton(
                onClick = onOpenGuide,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("hand_rankings_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = "Poker hand rankings guide",
                    tint = TextSecondary,
                )
            }
        }
    }
}



@Composable
private fun HeroBettingDeck(
    uiState: PokerGameUiState,
    onFold: () -> Unit,
    onCheckOrCall: () -> Unit,
    onRaiseTo: (Long) -> Unit,
    onAllIn: () -> Unit,
) {
    val hero = uiState.heroSeat ?: return
    val isHeroTurn = uiState.isHeroTurn
    val activeOpponent = uiState.activeTurnSeatIndex?.let { uiState.seats.getOrNull(it) }
    val assetSymbol = uiState.hederaWallet.activeAsset.symbol

    val toCall = uiState.heroToCall
    val maxTotal = uiState.heroMaxTotalStreetBet
    val minRaiseTo = minOf(uiState.heroMinRaiseTo, maxTotal)
    val canRaise = maxTotal > uiState.currentHighBet && hero.stack > toCall

    var raiseSliderTarget by remember(uiState.handNumber, uiState.street, uiState.currentHighBet) {
        mutableFloatStateOf(minRaiseTo.toFloat())
    }
    val step = maxOf(1L, uiState.tier.smallBlind)
    val snappedTarget = if (canRaise) {
        (((raiseSliderTarget.toLong() + step / 2) / step) * step).coerceIn(minRaiseTo, maxTotal)
    } else {
        maxTotal
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Turn status or Bet-Sizing header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = when {
                    isHeroTurn -> "Your Action"
                    activeOpponent != null -> "${activeOpponent.name} is deciding..."
                    else -> "Dealing next street..."
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (isHeroTurn) GoldPrimary else TextSecondary,
            )
            if (canRaise) {
                Text(
                    text = "Bet Size: ${formatChips(snappedTarget)} $assetSymbol",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isHeroTurn) EmeraldSecondary else TextSecondary,
                    modifier = Modifier.testTag("bet_size_readout"),
                )
            }
        }

        // Quick-Bet Presets + Slider
        if (canRaise) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val halfPotTarget = (uiState.currentHighBet + maxOf(uiState.potTotal / 2, uiState.tier.bigBlind))
                    .coerceIn(minRaiseTo, maxTotal)
                val fullPotTarget = (uiState.currentHighBet + maxOf(uiState.potTotal, uiState.tier.bigBlind))
                    .coerceIn(minRaiseTo, maxTotal)

                PresetBetChip("Min", snappedTarget == minRaiseTo, enabled = isHeroTurn) {
                    raiseSliderTarget = minRaiseTo.toFloat()
                }
                PresetBetChip("½ Pot", snappedTarget == halfPotTarget, enabled = isHeroTurn) {
                    raiseSliderTarget = halfPotTarget.toFloat()
                }
                PresetBetChip("Pot", snappedTarget == fullPotTarget, enabled = isHeroTurn) {
                    raiseSliderTarget = fullPotTarget.toFloat()
                }
                PresetBetChip("All-In", snappedTarget == maxTotal, enabled = isHeroTurn) {
                    raiseSliderTarget = maxTotal.toFloat()
                }
            }

            if (maxTotal > minRaiseTo) {
                Slider(
                    value = raiseSliderTarget.coerceIn(minRaiseTo.toFloat(), maxTotal.toFloat()),
                    onValueChange = { raiseSliderTarget = it },
                    enabled = isHeroTurn,
                    valueRange = minRaiseTo.toFloat()..maxTotal.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = GoldPrimary,
                        activeTrackColor = GoldPrimary,
                        inactiveTrackColor = OutlineSubtle,
                        disabledThumbColor = OutlineSubtle,
                        disabledActiveTrackColor = OutlineSubtle,
                    ),
                    modifier = Modifier.height(30.dp).testTag("bet_slider"),
                )
            }
        }

        // Primary Fold / Call / Raise Action Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onFold,
                enabled = isHeroTurn,
                border = BorderStroke(
                    1.dp,
                    if (isHeroTurn) CrimsonError.copy(alpha = 0.65f) else OutlineSubtle,
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = CrimsonError,
                    disabledContentColor = TextSecondary.copy(alpha = 0.5f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("fold_button"),
            ) {
                Text("Fold", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onCheckOrCall,
                enabled = isHeroTurn,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldContainer,
                    contentColor = EmeraldOnContainer,
                    disabledContainerColor = CardroomSurfaceHigh,
                    disabledContentColor = TextSecondary.copy(alpha = 0.5f),
                ),
                border = BorderStroke(
                    1.dp,
                    if (isHeroTurn) EmeraldSecondary.copy(alpha = 0.5f) else OutlineSubtle,
                ),
                modifier = Modifier
                    .weight(1.25f)
                    .heightIn(min = 48.dp)
                    .testTag("check_call_button"),
            ) {
                val label = when {
                    toCall == 0L -> "Check"
                    toCall >= hero.stack -> "Call All-In (${formatChips(hero.stack)})"
                    else -> "Call ${formatChips(toCall)}"
                }
                Text(label, fontWeight = FontWeight.Bold, maxLines = 1)
            }

            Button(
                onClick = {
                    if (snappedTarget >= maxTotal) onAllIn() else onRaiseTo(snappedTarget)
                },
                enabled = isHeroTurn && canRaise,
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = GoldOnPrimary,
                    disabledContainerColor = CardroomSurfaceHigh,
                    disabledContentColor = TextSecondary.copy(alpha = 0.5f),
                ),
                modifier = Modifier
                    .weight(1.35f)
                    .heightIn(min = 48.dp)
                    .testTag("raise_button"),
            ) {
                val actionWord = when {
                    !canRaise -> "Raise"
                    snappedTarget >= maxTotal -> "All-In"
                    uiState.currentHighBet == 0L -> "Bet"
                    else -> "Raise"
                }
                Text(
                    text = if (canRaise) "$actionWord ${formatChips(snappedTarget)}" else "Raise",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PresetBetChip(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = GoldContainer,
            selectedLabelColor = GoldPrimary,
            containerColor = CardroomSurfaceHigh,
            labelColor = TextSecondary,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = OutlineSubtle,
            selectedBorderColor = GoldPrimary,
        ),
    )
}

@Composable
private fun SettlementActionDeck(
    uiState: PokerGameUiState,
    onInspectPot: () -> Unit,
    onDealNextHand: () -> Unit,
) {
    val breakdown = uiState.settlementBreakdown
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = breakdown?.primaryWinnerSummary ?: "Hand Settled",
                    style = MaterialTheme.typography.titleMedium,
                    color = GoldPrimary,
                )
                if (breakdown != null && breakdown.primaryWinningHand.isNotBlank()) {
                    Text(
                        text = breakdown.primaryWinningHand,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            TextButton(
                onClick = onInspectPot,
                modifier = Modifier.testTag("inspect_settlement_button"),
            ) {
                Text("Pot Split", color = EmeraldSecondary)
            }
        }

        Button(
            onClick = onDealNextHand,
            colors = ButtonDefaults.buttonColors(
                containerColor = GoldPrimary,
                contentColor = GoldOnPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("deal_next_hand_button"),
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Deal Next Hand", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun RebuyActionDeck(
    uiState: PokerGameUiState,
    onRebuyFromBankroll: (Long) -> Unit,
    onClaimRefillAndRebuy: (Long) -> Unit,
    onDepositHbarViaHashPack: () -> Unit,
    onLeaveTable: () -> Unit,
) {
    val tier = uiState.tier
    val canRebuy = uiState.bankrollChips >= tier.minBuyIn
    val rebuyAmount = minOf(tier.defaultBuyIn, uiState.bankrollChips).coerceAtLeast(tier.minBuyIn)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = "Out of table tokens — reload your Safeth Cash stack or deposit HBAR via HashPack.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onLeaveTable,
                border = BorderStroke(1.dp, OutlineSubtle),
                modifier = Modifier
                    .weight(0.9f)
                    .heightIn(min = 48.dp),
            ) {
                Text("Leave", color = TextSecondary, maxLines = 1)
            }
            OutlinedButton(
                onClick = onDepositHbarViaHashPack,
                border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.65f)),
                modifier = Modifier
                    .weight(1.2f)
                    .heightIn(min = 48.dp)
                    .testTag("rebuy_hbar_hashpack_button"),
            ) {
                Text("HBAR Deposit", color = EmeraldSecondary, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
            Button(
                onClick = {
                    if (canRebuy) {
                        onRebuyFromBankroll(rebuyAmount)
                    } else {
                        onClaimRefillAndRebuy(tier.defaultBuyIn)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = GoldPrimary,
                    contentColor = GoldOnPrimary,
                ),
                modifier = Modifier
                    .weight(1.3f)
                    .heightIn(min = 48.dp)
                    .testTag("rebuy_table_button"),
            ) {
                Text(
                    text = if (canRebuy) "Rebuy ${formatChips(rebuyAmount)}" else "Free Refill",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PotInspectorBottomSheet(
    uiState: PokerGameUiState,
    onSubmitOnChainMicroBet: (Long) -> Unit,
    onExecuteSmartContractPayout: () -> Unit,
    onOpenHbarDeposit: () -> Unit,
    onDismiss: () -> Unit,
) {
    val wallet = uiState.hederaWallet
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardroomSurface,
        contentColor = TextPrimary,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = "Automated Pot & Payout Audit",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
                Text(
                    text = "Total Pool: ${formatChips(uiState.potTotal)} ${wallet.activeAsset.symbol}",
                    style = MaterialTheme.typography.labelLarge,
                    color = GoldPrimary,
                )
            }

            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = EmeraldContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = if (wallet.isConnected) {
                                "Hedera ${wallet.network.label.removePrefix("Hedera ")} • ${wallet.accountId}"
                            } else {
                                "HashPack WalletConnect (${wallet.network.label})"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = EmeraldOnContainer,
                        )
                        wallet.statusMessage?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = EmeraldSecondary)
                        }
                        wallet.errorMessage?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = CrimsonOnContainer)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = onOpenHbarDeposit,
                                border = BorderStroke(1.dp, EmeraldSecondary.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Text("Deposit HBAR", color = EmeraldSecondary, maxLines = 1)
                            }
                            Button(
                                onClick = { onSubmitOnChainMicroBet(uiState.tier.bigBlind) },
                                enabled = !wallet.isBusy && (wallet.hasSessionSigner || wallet.pokerContractId.isNotBlank()),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldSecondary,
                                    contentColor = ObsidianBg,
                                ),
                                modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                            ) {
                                Text(
                                    text = if (wallet.hasSessionSigner) "Bet On-Chain" else "Sign Bet (WC)",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                )
                            }
                            if (uiState.isHandComplete && wallet.isConnected) {
                                Button(
                                    onClick = onExecuteSmartContractPayout,
                                    enabled = !wallet.isBusy && wallet.hasSessionSigner && wallet.pokerContractId.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = GoldPrimary,
                                        contentColor = GoldOnPrimary,
                                    ),
                                    modifier = Modifier.weight(1f).minimumInteractiveComponentSize(),
                                ) {
                                    Text("Payout", fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            val breakdown = uiState.settlementBreakdown
            if (breakdown != null && breakdown.potSlices.isNotEmpty()) {
                items(breakdown.potSlices) { slice ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CardroomSurfaceHigh,
                        border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(slice.potLabel, style = MaterialTheme.typography.titleSmall, color = GoldPrimary)
                                Text(
                                    "${formatChips(slice.potAmount)} Safeth Cash",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                )
                            }
                            Text(
                                text = "Winning Hand: ${slice.winningHandLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmeraldSecondary,
                            )
                            slice.payoutPerSeat.forEach { (seatIdx, amt) ->
                                val seatName = uiState.seats.getOrNull(seatIdx)?.name ?: "Seat $seatIdx"
                                Text(
                                    text = "Payout -> $seatName: +${formatChips(amt)} Safeth Cash",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                )
                            }
                        }
                    }
                }
            } else {
                items(uiState.potSlicesPreview) { (label, amount) ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CardroomSurfaceHigh,
                        border = BorderStroke(1.dp, OutlineSubtle),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(label, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                            Text(
                                "${formatChips(amount)} Safeth Cash",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldPrimary,
                            )
                        }
                    }
                }
            }

            item {
                HorizontalDivider(color = OutlineSubtle)
                Text("Seat Contributions (This Hand)", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
            }

            items(uiState.seats.filter { it.sittingInHand }) { seat ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${seat.name}${if (seat.folded) " (Folded)" else ""}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (seat.folded) TextSecondary else TextPrimary,
                    )
                    Text(
                        text = "${formatChips(seat.totalHandContribution)} Safeth Cash",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldPrimary,
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HandRankingsBottomSheet(onDismiss: () -> Unit) {
    val rankings = remember {
        listOf(
            "1. Royal Flush" to "A K Q J 10 of the same suit",
            "2. Straight Flush" to "Five sequential cards of the same suit",
            "3. Four of a Kind" to "Four cards of the same rank",
            "4. Full House" to "Three of a kind plus a pair",
            "5. Flush" to "Any five cards of the same suit",
            "6. Straight" to "Five sequential cards of mixed suits",
            "7. Three of a Kind" to "Three cards of the same rank",
            "8. Two Pair" to "Two different pairs plus a kicker",
            "9. One Pair" to "Two cards of matching rank",
            "10. High Card" to "Highest card plays when no hand is made",
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CardroomSurface,
        contentColor = TextPrimary,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    text = "Texas Hold'em Hand Rankings",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
            }
            items(rankings) { (title, desc) ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = CardroomSurfaceHigh,
                    border = BorderStroke(1.dp, OutlineSubtle),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, color = GoldPrimary)
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(18.dp)) }
        }
    }
}

@Preview(showBackground = true, widthDp = 392, heightDp = 800)
@Composable
private fun PokerTableScreenPreview() {
    val sampleSeats = listOf(
        SeatState(
            seatIndex = 0,
            name = "You",
            isHuman = true,
            persona = null,
            stack = 940L,
            holeCards = listOf(Card(Rank.ACE, Suit.SPADES), Card(Rank.KING, Suit.SPADES)),
            streetBet = 40L,
            totalHandContribution = 60L,
        ),
        SeatState(
            seatIndex = 1,
            name = "Aria",
            isHuman = false,
            persona = AiPersona.ARIA,
            stack = 460L,
            holeCards = listOf(Card(Rank.QUEEN, Suit.HEARTS), Card(Rank.JACK, Suit.CLUBS)),
            streetBet = 40L,
            totalHandContribution = 60L,
            lastActionLabel = "Call 40",
        ),
        SeatState(
            seatIndex = 2,
            name = "Marcus",
            isHuman = false,
            persona = AiPersona.MARCUS,
            stack = 500L,
            holeCards = listOf(Card(Rank.TEN, Suit.DIAMONDS), Card(Rank.NINE, Suit.DIAMONDS)),
            folded = true,
            lastActionLabel = "Fold",
        ),
        SeatState(
            seatIndex = 3,
            name = "Elena",
            isHuman = false,
            persona = AiPersona.ELENA,
            stack = 440L,
            holeCards = listOf(Card(Rank.SEVEN, Suit.SPADES), Card(Rank.SEVEN, Suit.HEARTS)),
            streetBet = 40L,
            totalHandContribution = 60L,
            blindTag = "SB",
            lastActionLabel = "Call 40",
        ),
        SeatState(
            seatIndex = 4,
            name = "Viktor",
            isHuman = false,
            persona = AiPersona.VIKTOR,
            stack = 480L,
            holeCards = listOf(Card(Rank.FIVE, Suit.CLUBS), Card(Rank.FIVE, Suit.DIAMONDS)),
            blindTag = "BB",
        ),
    )
    val previewState = PokerGameUiState(
        phase = BettingRoundPhase.PlayerTurn(0, isHuman = true),
        tier = TableTier.MICRO_VELVET,
        handNumber = 3,
        street = Street.FLOP,
        seats = sampleSeats,
        communityCards = listOf(
            Card(Rank.QUEEN, Suit.SPADES),
            Card(Rank.JACK, Suit.SPADES),
            Card(Rank.FOUR, Suit.HEARTS),
        ),
        dealerSeatIndex = 2,
        activeTurnSeatIndex = 0,
        currentHighBet = 40L,
        minRaiseDelta = 20L,
        potTotal = 180L,
        potSlicesPreview = listOf("Main Pot" to 180L),
        heroBestHandLabel = "High Card • Ace",
    )
    SafethPokerTheme {
        PokerTableScreen(
            uiState = previewState,
            onFold = {},
            onCheckOrCall = {},
            onRaiseTo = {},
            onAllIn = {},
            onDealNextHand = {},
            onRebuyFromBankroll = {},
            onClaimRefillAndRebuy = {},
            onSubmitOnChainMicroBet = {},
            onExecuteSmartContractPayout = {},
            onLeaveTable = {},
        )
    }
}
