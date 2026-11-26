package com.example.poker.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.HandSettlementEntity
import com.example.data.HbarSafethTransactionEntity
import com.example.data.PlayerProfileEntity
import com.example.data.PokerRepository
import com.example.hedera.HederaNetwork
import com.example.hedera.HederaWalletManager
import com.example.hedera.HederaWalletState
import com.example.hedera.WagerAsset
import com.example.poker.engine.TableTier
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LobbyUiState(
    val profile: PlayerProfileEntity = PlayerProfileEntity(),
    val recentSettlements: List<HandSettlementEntity> = emptyList(),
    val hbarSafethTransactions: List<HbarSafethTransactionEntity> = emptyList(),
    val hederaWallet: HederaWalletState = HederaWalletState(),
    val isLoaded: Boolean = false,
)

class LobbyViewModel(
    private val repository: PokerRepository,
    private val hederaWalletManager: HederaWalletManager,
) : ViewModel() {

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
        viewModelScope.launch {
            hederaWalletManager.refreshHbarOraclePrice()
        }
    }

    val uiState: StateFlow<LobbyUiState> = combine(
        repository.profile,
        repository.recentSettlements,
        repository.hbarSafethTransactions,
        hederaWalletManager.state,
    ) { profile, settlements, conversionLogs, wallet ->
        LobbyUiState(
            profile = profile,
            recentSettlements = settlements,
            hbarSafethTransactions = conversionLogs,
            hederaWallet = wallet,
            isLoaded = true,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LobbyUiState(),
    )

    fun updateAlias(alias: String) {
        viewModelScope.launch {
            repository.updateAlias(alias)
        }
    }

    fun claimFreeRefill() {
        viewModelScope.launch {
            repository.claimFreePracticeRefill(2_500L)
        }
    }

    fun clearSettlementHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    fun clearConversionHistory() {
        viewModelScope.launch {
            repository.clearConversionHistory()
        }
    }

    fun connectHederaWallet(
        network: HederaNetwork,
        accountId: String,
        tokenId: String,
        contractId: String,
        privateKey: String,
    ) {
        viewModelScope.launch {
            hederaWalletManager.connectAndRefresh(
                network = network,
                accountIdInput = accountId,
                tokenIdInput = tokenId,
                contractIdInput = contractId,
                privateKeyInput = privateKey,
            )
        }
    }

    fun selectWagerAsset(asset: WagerAsset) {
        hederaWalletManager.selectActiveAsset(asset)
    }

    fun refreshHederaBalances() {
        viewModelScope.launch {
            hederaWalletManager.refreshBalances()
        }
    }

    fun generateHashPackPairingUri(network: HederaNetwork): String {
        return hederaWalletManager.generateHashPackPairingUri(network)
    }

    fun initiateWalletConnectSession(network: HederaNetwork = hederaWalletManager.state.value.network) {
        hederaWalletManager.initiateHashPackWalletConnectSession(network)
    }

    fun setAutoPairHashPack(enabled: Boolean) {
        hederaWalletManager.setAutoPairHashPackEnabled(enabled)
    }

    fun selectHederaNetwork(network: HederaNetwork) {
        hederaWalletManager.selectNetwork(network)
    }

    fun useOfficialMainnetSafethTokens() {
        hederaWalletManager.useOfficialMainnetSafethTokens()
    }

    fun generateHbarDepositAddress(requestedHbarAmount: Double, usePoolContract: Boolean = false) {
        hederaWalletManager.generateHbarDepositAddress(
            requestedHbarAmount = requestedHbarAmount,
            usePoolContract = usePoolContract,
        )
    }

    fun checkGeneratedDepositAndConvert() {
        viewModelScope.launch {
            val creditedSafeth = hederaWalletManager.checkGeneratedDepositAndConvert()
            if (creditedSafeth != null && creditedSafeth > 0L) {
                repository.creditSafethCashDeposit(creditedSafeth)
            }
        }
    }

    fun prepareDepositSigningRequest(hbarAmount: Double) {
        hederaWalletManager.prepareDepositSigningRequest(hbarAmount)
    }

    fun dismissPendingSignRequest() {
        hederaWalletManager.dismissPendingSignRequest()
    }

    fun deploySafethDAppToTestnet(contractBytecodeHex: String) {
        viewModelScope.launch {
            hederaWalletManager.deploySafethDAppToTestnet(contractBytecodeHex)
        }
    }

    fun disconnectHederaWallet() {
        hederaWalletManager.disconnect()
    }

    fun refreshOraclePrice() {
        viewModelScope.launch {
            hederaWalletManager.refreshHbarOraclePrice()
        }
    }

    fun depositHbarAndConvert(hbarAmount: Double) {
        viewModelScope.launch {
            val creditedSafeth = hederaWalletManager.depositHbarAndConvertToSafeth(hbarAmount)
            if (creditedSafeth != null && creditedSafeth > 0L) {
                repository.creditSafethCashDeposit(creditedSafeth)
            }
        }
    }

    fun convertSafethCashToHbar(safethAmount: Long) {
        viewModelScope.launch {
            val available = repository.ensureInitialized().practiceChips
            val redemption = hederaWalletManager.convertSafethCashToHbar(
                safethAmount = safethAmount,
                availableCardroomBalance = available,
            )
            if (redemption != null && redemption.safethRedeemed > 0L) {
                repository.deductSafethCashForHbarConversion(redemption.safethRedeemed)
            }
        }
    }

    fun setAutoConvertCashOutToHbar(enabled: Boolean) {
        hederaWalletManager.setAutoConvertCashOutToHbar(enabled)
    }

    fun enterTable(
        tier: TableTier,
        buyIn: Long,
        onResult: (entered: Boolean) -> Unit,
    ) {
        viewModelScope.launch {
            val ok = repository.deductBuyIn(buyIn)
            onResult(ok)
        }
    }

    class Factory(
        private val repository: PokerRepository,
        private val hederaWalletManager: HederaWalletManager,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LobbyViewModel(repository, hederaWalletManager) as T
        }
    }
}
