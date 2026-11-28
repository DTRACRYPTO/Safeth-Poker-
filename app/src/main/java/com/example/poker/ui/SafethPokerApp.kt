package com.example.poker.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.casino.ui.BlackjackScreen
import com.example.casino.ui.RouletteScreen
import com.example.casino.ui.SlotsMachineScreen
import com.example.casino.viewmodel.BlackjackViewModel
import com.example.casino.viewmodel.RouletteViewModel
import com.example.casino.viewmodel.SlotsViewModel
import com.example.data.PokerRepository
import com.example.hedera.HederaWalletManager
import com.example.poker.audio.NoOpSoundPlayer
import com.example.poker.audio.PokerSoundPlayer
import com.example.poker.engine.TableTier
import com.example.poker.ui.screens.LedgerScreen
import com.example.poker.ui.screens.LobbyScreen
import com.example.poker.ui.screens.PokerTableScreen
import com.example.poker.ui.screens.TransactionHistoryScreen
import com.example.poker.ui.screens.WalletConnectionScreen
import com.example.poker.ui.viewmodel.LobbyViewModel
import com.example.poker.ui.viewmodel.LocalWalletBalanceViewModel
import com.example.poker.ui.viewmodel.PokerGameViewModel
import com.example.poker.ui.viewmodel.TransactionHistoryViewModel
import com.example.poker.ui.viewmodel.WalletBalanceViewModel
import com.example.ui.theme.CardroomSurface
import com.example.ui.theme.GoldContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.TextSecondary

private const val ROUTE_LOBBY = "lobby"
private const val ROUTE_WALLET = "wallet"
private const val ROUTE_LEDGER = "ledger"
private const val ROUTE_TRANSACTION_HISTORY = "transaction_history"
private const val ROUTE_TABLE = "table/{tierId}/{buyIn}"
private const val ROUTE_BLACKJACK = "casino/blackjack"
private const val ROUTE_ROULETTE = "casino/roulette"
private const val ROUTE_SLOTS = "casino/slots"

@Composable
fun SafethPokerApp(
    repository: PokerRepository,
    hederaWalletManager: HederaWalletManager,
    soundManager: PokerSoundPlayer = NoOpSoundPlayer,
) {
    val navController = rememberNavController()
    val lobbyViewModel: LobbyViewModel = viewModel(
        factory = LobbyViewModel.Factory(repository, hederaWalletManager),
    )
    val walletBalanceViewModel: WalletBalanceViewModel = viewModel(
        factory = WalletBalanceViewModel.Factory(repository, hederaWalletManager),
    )
    val lobbyUiState by lobbyViewModel.uiState.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showBottomBar = currentRoute == ROUTE_LOBBY ||
        currentRoute == ROUTE_WALLET ||
        currentRoute == ROUTE_LEDGER ||
        currentRoute == ROUTE_TRANSACTION_HISTORY

    CompositionLocalProvider(LocalWalletBalanceViewModel provides walletBalanceViewModel) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar(containerColor = CardroomSurface) {
                    val lobbySelected = currentRoute == ROUTE_LOBBY
                    NavigationBarItem(
                        selected = lobbySelected,
                        onClick = {
                            navController.navigate(ROUTE_LOBBY) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (lobbySelected) Icons.Filled.Casino else Icons.Outlined.Casino,
                                contentDescription = "Cardroom lobby",
                            )
                        },
                        label = { Text("Cardroom") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GoldPrimary,
                            selectedTextColor = GoldPrimary,
                            indicatorColor = GoldContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                        modifier = Modifier.testTag("nav_lobby"),
                    )

                    val walletSelected = currentRoute == ROUTE_WALLET
                    NavigationBarItem(
                        selected = walletSelected,
                        onClick = {
                            navController.navigate(ROUTE_WALLET) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (walletSelected) Icons.Filled.AccountBalanceWallet else Icons.Outlined.AccountBalanceWallet,
                                contentDescription = "Hedera wallet connection",
                            )
                        },
                        label = { Text("Wallet") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GoldPrimary,
                            selectedTextColor = GoldPrimary,
                            indicatorColor = GoldContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                        modifier = Modifier.testTag("nav_wallet"),
                    )

                    val ledgerSelected = currentRoute == ROUTE_LEDGER
                    NavigationBarItem(
                        selected = ledgerSelected,
                        onClick = {
                            navController.navigate(ROUTE_LEDGER) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (ledgerSelected) Icons.AutoMirrored.Filled.ReceiptLong else Icons.AutoMirrored.Outlined.ReceiptLong,
                                contentDescription = "Pot settlement ledger",
                            )
                        },
                        label = { Text("Ledger") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GoldPrimary,
                            selectedTextColor = GoldPrimary,
                            indicatorColor = GoldContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                        modifier = Modifier.testTag("nav_ledger"),
                    )

                    val historySelected = currentRoute == ROUTE_TRANSACTION_HISTORY
                    NavigationBarItem(
                        selected = historySelected,
                        onClick = {
                            navController.navigate(ROUTE_TRANSACTION_HISTORY) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (historySelected) Icons.Filled.History else Icons.Outlined.History,
                                contentDescription = "Conversion transaction history",
                            )
                        },
                        label = { Text("History") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GoldPrimary,
                            selectedTextColor = GoldPrimary,
                            indicatorColor = GoldContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                        modifier = Modifier.testTag("nav_history"),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = ROUTE_LOBBY,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(ROUTE_LOBBY) {
                LobbyScreen(
                    uiState = lobbyUiState,
                    onClaimFreeRefill = lobbyViewModel::claimFreeRefill,
                    onUpdateAlias = lobbyViewModel::updateAlias,
                    onOpenWalletScreen = {
                        navController.navigate(ROUTE_WALLET) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onEnterTable = { tier, buyIn ->
                        lobbyViewModel.enterTable(tier, buyIn) { ok ->
                            if (ok) {
                                navController.navigate("table/${tier.id}/$buyIn")
                            }
                        }
                    },
                    onEnterBlackjack = {
                        navController.navigate(ROUTE_BLACKJACK)
                    },
                    onEnterRoulette = {
                        navController.navigate(ROUTE_ROULETTE)
                    },
                    onEnterSlots = {
                        navController.navigate(ROUTE_SLOTS)
                    },
                    onInitiateWalletConnect = { lobbyViewModel.initiateWalletConnectSession() },
                    onRequestHbarDepositSign = lobbyViewModel::prepareDepositSigningRequest,
                    onVerifyHbarDeposit = lobbyViewModel::checkGeneratedDepositAndConvert,
                )
            }

            composable(ROUTE_WALLET) {
                WalletConnectionScreen(
                    inAppSafethCash = lobbyUiState.profile.practiceChips,
                    walletState = lobbyUiState.hederaWallet,
                    onConnectAndSync = lobbyViewModel::connectHederaWallet,
                    onRefreshBalances = lobbyViewModel::refreshHederaBalances,
                    onSelectAsset = lobbyViewModel::selectWagerAsset,
                    onSelectNetwork = lobbyViewModel::selectHederaNetwork,
                    onToggleAutoPairHashPack = lobbyViewModel::setAutoPairHashPack,
                    onGenerateHashPackPairing = lobbyViewModel::generateHashPackPairingUri,
                    onGenerateDepositAddress = lobbyViewModel::generateHbarDepositAddress,
                    onCheckGeneratedDeposit = lobbyViewModel::checkGeneratedDepositAndConvert,
                    onPrepareDepositSignRequest = lobbyViewModel::prepareDepositSigningRequest,
                    onDismissPendingSignRequest = lobbyViewModel::dismissPendingSignRequest,
                    onDeployTestnetContracts = lobbyViewModel::deploySafethDAppToTestnet,
                    onUseOfficialMainnetTokens = lobbyViewModel::useOfficialMainnetSafethTokens,
                    onRefreshOracle = lobbyViewModel::refreshOraclePrice,
                    onDepositHbarAndConvert = lobbyViewModel::depositHbarAndConvert,
                    onConvertSafethCashToHbar = lobbyViewModel::convertSafethCashToHbar,
                    onToggleAutoConvertCashOut = lobbyViewModel::setAutoConvertCashOutToHbar,
                    onDisconnect = lobbyViewModel::disconnectHederaWallet,
                )
            }

            composable(ROUTE_LEDGER) {
                LedgerScreen(
                    uiState = lobbyUiState,
                    onClaimFreeRefill = lobbyViewModel::claimFreeRefill,
                    onClearHistory = lobbyViewModel::clearSettlementHistory,
                    onClearConversionHistory = lobbyViewModel::clearConversionHistory,
                )
            }

            composable(ROUTE_TRANSACTION_HISTORY) {
                val historyViewModel: TransactionHistoryViewModel = viewModel(
                    factory = TransactionHistoryViewModel.Factory(repository),
                )
                val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
                TransactionHistoryScreen(
                    uiState = historyState,
                    onSelectFilter = historyViewModel::selectFilter,
                    onClearHistory = historyViewModel::clearHistory,
                )
            }

            composable(
                route = ROUTE_TABLE,
                arguments = listOf(
                    navArgument("tierId") { type = NavType.StringType },
                    navArgument("buyIn") { type = NavType.LongType },
                ),
            ) { entry ->
                val tierId = entry.arguments?.getString("tierId") ?: TableTier.MICRO_VELVET.id
                val buyIn = entry.arguments?.getLong("buyIn") ?: TableTier.MICRO_VELVET.defaultBuyIn
                val tableViewModel: PokerGameViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = PokerGameViewModel.Factory(repository, hederaWalletManager, soundManager),
                )
                val tableState by tableViewModel.uiState.collectAsStateWithLifecycle()
                val isAudioMuted by tableViewModel.isAudioMuted.collectAsStateWithLifecycle()

                LaunchedEffect(tierId, buyIn) {
                    tableViewModel.initializeTableIfNeeded(
                        tier = TableTier.fromId(tierId),
                        buyIn = buyIn,
                        playerAlias = lobbyUiState.profile.alias,
                    )
                }

                PokerTableScreen(
                    uiState = tableState,
                    onFold = tableViewModel::onHumanFold,
                    onCheckOrCall = tableViewModel::onHumanCheckOrCall,
                    onRaiseTo = tableViewModel::onHumanRaiseTo,
                    onAllIn = tableViewModel::onHumanAllIn,
                    onDealNextHand = tableViewModel::dealNextHand,
                    onRebuyFromBankroll = tableViewModel::rebuyFromBankroll,
                    onClaimRefillAndRebuy = tableViewModel::claimRefillAndRebuy,
                    onSubmitOnChainMicroBet = tableViewModel::submitOnChainMicroBet,
                    onExecuteSmartContractPayout = tableViewModel::executeSmartContractPayout,
                    onLeaveTable = {
                        tableViewModel.cashOutAndLeave {
                            navController.popBackStack()
                        }
                    },
                    isAudioMuted = isAudioMuted,
                    onToggleAudio = tableViewModel::toggleAudioMute,
                    onInitiateWalletConnect = tableViewModel::initiateWalletConnectSession,
                    onRequestHbarDepositSign = tableViewModel::requestHbarDepositSigning,
                    onVerifyHbarDepositAndCredit = { tableViewModel.verifyHbarDepositAndCreditTable(autoTopUpHeroStack = true) },
                )
            }

            composable(ROUTE_BLACKJACK) { entry ->
                val vm: BlackjackViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = BlackjackViewModel.Factory(repository, hederaWalletManager, soundManager),
                )
                val state by vm.uiState.collectAsStateWithLifecycle()
                val isMuted by vm.isAudioMuted.collectAsStateWithLifecycle()
                BlackjackScreen(
                    uiState = state,
                    isAudioMuted = isMuted,
                    onToggleAudio = vm::toggleAudioMute,
                    onSelectMode = vm::selectRoomMode,
                    onSelectBet = vm::selectBet,
                    onDeal = vm::dealNewHand,
                    onHit = vm::hit,
                    onStand = vm::stand,
                    onDoubleDown = vm::doubleDown,
                    onInitiateWalletConnect = vm::initiateWalletConnectSession,
                    onRequestHbarDepositSign = vm::requestHbarDepositSigning,
                    onVerifyHbarDepositAndCredit = vm::verifyHbarDepositAndCredit,
                    onLeave = { navController.popBackStack() },
                )
            }

            composable(ROUTE_ROULETTE) { entry ->
                val vm: RouletteViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = RouletteViewModel.Factory(repository, hederaWalletManager, soundManager),
                )
                val state by vm.uiState.collectAsStateWithLifecycle()
                val isMuted by vm.isAudioMuted.collectAsStateWithLifecycle()
                RouletteScreen(
                    uiState = state,
                    isAudioMuted = isMuted,
                    onToggleAudio = vm::toggleAudioMute,
                    onSelectMode = vm::selectRoomMode,
                    onSelectChip = vm::selectChip,
                    onPlaceBet = vm::placeBet,
                    onClearBets = vm::clearBets,
                    onRebetLast = vm::rebetLast,
                    onSpinWheel = vm::spinWheel,
                    onInitiateWalletConnect = vm::initiateWalletConnectSession,
                    onRequestHbarDepositSign = vm::requestHbarDepositSigning,
                    onVerifyHbarDepositAndCredit = vm::verifyHbarDepositAndCredit,
                    onLeave = { navController.popBackStack() },
                )
            }

            composable(ROUTE_SLOTS) { entry ->
                val vm: SlotsViewModel = viewModel(
                    viewModelStoreOwner = entry,
                    factory = SlotsViewModel.Factory(repository, hederaWalletManager, soundManager),
                )
                val state by vm.uiState.collectAsStateWithLifecycle()
                val isMuted by vm.isAudioMuted.collectAsStateWithLifecycle()
                val isMusicPlaying by vm.isSlotsMusicPlaying.collectAsStateWithLifecycle()
                SlotsMachineScreen(
                    uiState = state,
                    isAudioMuted = isMuted,
                    isMusicPlaying = isMusicPlaying,
                    onStartMusic = vm::startBackgroundMusic,
                    onStopMusic = vm::stopBackgroundMusic,
                    onToggleMusic = vm::toggleBackgroundMusic,
                    onToggleAudio = vm::toggleAudioMute,
                    onSelectMode = vm::selectRoomMode,
                    onSelectBet = vm::selectBet,
                    onToggleTurbo = vm::toggleTurboMode,
                    onSpin = vm::spin,
                    onInitiateWalletConnect = vm::initiateWalletConnectSession,
                    onRequestHbarDepositSign = vm::requestHbarDepositSigning,
                    onVerifyHbarDepositAndCredit = vm::verifyHbarDepositAndCredit,
                    onLeave = { navController.popBackStack() },
                )
            }
        }
    }
    }
}
