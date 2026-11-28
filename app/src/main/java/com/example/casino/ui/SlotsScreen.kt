package com.example.casino.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.casino.engine.SlotsRoomMode
import com.example.casino.viewmodel.SlotsUiState

@Composable
fun SlotsScreen(
    uiState: SlotsUiState,
    isAudioMuted: Boolean,
    isMusicPlaying: Boolean,
    onStartMusic: () -> Unit,
    onStopMusic: () -> Unit,
    onToggleMusic: () -> Unit,
    onToggleAudio: () -> Unit,
    onSelectMode: (SlotsRoomMode) -> Unit,
    onSelectBet: (Long) -> Unit,
    onToggleTurbo: () -> Unit,
    onSpin: () -> Unit,
    onInitiateWalletConnect: () -> Unit,
    onRequestHbarDepositSign: (Double) -> Unit,
    onVerifyHbarDepositAndCredit: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SlotsMachineScreen(
        uiState = uiState,
        isAudioMuted = isAudioMuted,
        isMusicPlaying = isMusicPlaying,
        onStartMusic = onStartMusic,
        onStopMusic = onStopMusic,
        onToggleMusic = onToggleMusic,
        onToggleAudio = onToggleAudio,
        onSelectMode = onSelectMode,
        onSelectBet = onSelectBet,
        onToggleTurbo = onToggleTurbo,
        onSpin = onSpin,
        onInitiateWalletConnect = onInitiateWalletConnect,
        onRequestHbarDepositSign = onRequestHbarDepositSign,
        onVerifyHbarDepositAndCredit = onVerifyHbarDepositAndCredit,
        onLeave = onLeave,
        modifier = modifier,
    )
}
