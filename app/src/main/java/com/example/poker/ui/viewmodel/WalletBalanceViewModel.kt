package com.example.poker.ui.viewmodel

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.PokerRepository
import com.example.hedera.HederaNetwork
import com.example.hedera.HederaPriceOracle
import com.example.hedera.HederaWalletManager
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WalletBalanceUiState(
    val isConnected: Boolean = false,
    val hasSessionSigner: Boolean = false,
    val networkLabel: String = HederaNetwork.TESTNET.label,
    val accountId: String = "",
    val hbarBalanceLabel: String = "— ℏ",
    val safethCashBalance: Long = 0L,
    val safethCashUsdValue: Double = 0.0,
    val safethCashHtsBalance: Long? = null,
    val safethCashTokenId: String = "",
    val hbarUsdPrice: Double? = null,
    val isRefreshing: Boolean = false,
    val lastUpdatedSummary: String? = null,
)

val LocalWalletBalanceViewModel = staticCompositionLocalOf<WalletBalanceViewModel?> { null }

class WalletBalanceViewModel(
    private val repository: PokerRepository,
    private val hederaWalletManager: HederaWalletManager,
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    val uiState: StateFlow<WalletBalanceUiState> = combine(
        repository.profile,
        hederaWalletManager.state,
    ) { profile, wallet ->
        val hbarDisplay = wallet.hbarBalanceLabel
            ?: if (wallet.isConnected) "0 ℏ" else "— ℏ"

        WalletBalanceUiState(
            isConnected = wallet.isConnected,
            hasSessionSigner = wallet.hasSessionSigner,
            networkLabel = wallet.network.label,
            accountId = wallet.accountId,
            hbarBalanceLabel = hbarDisplay,
            safethCashBalance = profile.practiceChips,
            safethCashUsdValue = HederaPriceOracle.safethCashToUsd(profile.practiceChips),
            safethCashHtsBalance = wallet.safethCashBalance,
            safethCashTokenId = wallet.safethCashTokenId,
            hbarUsdPrice = wallet.oracleQuote?.hbarPriceUsd,
            isRefreshing = wallet.isBusy,
            lastUpdatedSummary = wallet.lastConversionSummary ?: wallet.statusMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WalletBalanceUiState(),
    )

    fun refreshBalances() {
        viewModelScope.launch {
            hederaWalletManager.refreshBalances()
            hederaWalletManager.refreshHbarOraclePrice()
        }
    }

    class Factory(
        private val repository: PokerRepository,
        private val hederaWalletManager: HederaWalletManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return WalletBalanceViewModel(repository, hederaWalletManager) as T
        }
    }
}
