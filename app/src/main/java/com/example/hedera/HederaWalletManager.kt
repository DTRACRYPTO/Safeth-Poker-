package com.example.hedera

import com.hedera.hashgraph.sdk.AccountBalanceQuery
import com.hedera.hashgraph.sdk.AccountId
import com.hedera.hashgraph.sdk.Client
import com.hedera.hashgraph.sdk.ContractCreateFlow
import com.hedera.hashgraph.sdk.ContractExecuteTransaction
import com.hedera.hashgraph.sdk.ContractFunctionParameters
import com.hedera.hashgraph.sdk.ContractId
import com.hedera.hashgraph.sdk.Hbar
import com.hedera.hashgraph.sdk.PrivateKey
import com.hedera.hashgraph.sdk.TokenCreateTransaction
import com.hedera.hashgraph.sdk.TokenId
import com.hedera.hashgraph.sdk.TokenSupplyType
import com.hedera.hashgraph.sdk.TokenType
import com.hedera.hashgraph.sdk.TransferTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.math.BigInteger
import java.time.Duration

enum class HederaNetwork(
    val label: String,
    val evmChainId: Long,
    val caip2Hedera: String,
    val caip2Evm: String,
    val jsonRpcUrl: String,
    val explorerBaseUrl: String,
) {
    TESTNET(
        label = "Hedera Testnet",
        evmChainId = 296L,
        caip2Hedera = "hedera:testnet",
        caip2Evm = "eip155:296",
        jsonRpcUrl = "https://testnet.hashio.io/api",
        explorerBaseUrl = "https://hashscan.io/testnet",
    ),
    MAINNET(
        label = "Hedera Mainnet",
        evmChainId = 295L,
        caip2Hedera = "hedera:mainnet",
        caip2Evm = "eip155:295",
        jsonRpcUrl = "https://mainnet.hashio.io/api",
        explorerBaseUrl = "https://hashscan.io/mainnet",
    ),
}

enum class WagerAsset(val label: String, val symbol: String) {
    PRACTICE("Safeth Cash", "SAFETH"),
    HBAR("HBAR", "ℏ"),
    SAFETH_CASH("Safeth HTS", "SAFETH"),
}

data class HbarDepositAddress(
    val hederaAccountId: String,
    val evmAddress: String,
    val depositMemo: String,
    val network: HederaNetwork,
    val evmChainId: Long,
    val requestedHbarAmount: Double,
    val estimatedSafethCash: Long,
    val hederaPayUri: String,
    val hashPackPayUrl: String,
    val eip681Web3Uri: String,
    val receivedTinybars: Long = 0L,
    val isFunded: Boolean = false,
    val isPoolContractAddress: Boolean = false,
    val generatedAtMillis: Long = System.currentTimeMillis(),
)

data class HederaWalletState(
    val network: HederaNetwork = HederaNetwork.TESTNET,
    val accountId: String = "",
    val pairedAccountEvmAddress: String? = null,
    val safethTokenId: String = HederaWalletManager.OFFICIAL_SAFETH_TOKEN_ID,
    val safethCashTokenId: String = "",
    val pokerContractId: String = "",
    val pokerContractEvmAddress: String? = null,
    val activeAsset: WagerAsset = WagerAsset.PRACTICE,
    val isConnected: Boolean = false,
    val hasSessionSigner: Boolean = false,
    val isBusy: Boolean = false,
    val hbarBalanceLabel: String? = null,
    val safethCashBalance: Long? = null,
    val lastTransactionId: String? = null,
    val autoPairHashPackEnabled: Boolean = true,
    val hashPackPairingUri: String? = null,
    val hashPackDeepLinkUrl: String? = null,
    val dAppCallbackUri: String = HederaWalletManager.DEFAULT_DAPP_CALLBACK_URI,
    val web3NamespaceSummary: String = "HIP-820 (${HederaNetwork.TESTNET.caip2Hedera}) • Web3 (${HederaNetwork.TESTNET.caip2Evm})",
    val activeDepositAddress: HbarDepositAddress? = null,
    val isCheckingDeposit: Boolean = false,
    val pendingSignRequest: WalletConnectSignRequest? = null,
    val lastDeployedExplorerUrl: String? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val oracleQuote: HbarOracleQuote? = null,
    val isOracleLoading: Boolean = false,
    val oracleError: String? = null,
    val lastConversionSummary: String? = null,
    val autoConvertCashOutToHbar: Boolean = false,
)

data class SafethToHbarRedemption(
    val safethRedeemed: Long,
    val tinybarsReturned: Long,
    val hbarReturned: Double,
    val hbarPriceUsd: Double,
    val txSummary: String,
)

interface HbarSafethTransactionLogger {
    suspend fun logPendingConversion(
        direction: String,
        hbarAmountTinybars: Long,
        safethCashAmount: Long,
        hbarUsdPriceMicros: Long,
        network: String,
        accountId: String,
        details: String,
    ): Long

    suspend fun completeConversionLog(
        rowId: Long,
        status: String,
        transactionId: String,
        hbarAmountTinybars: Long,
        safethCashAmount: Long,
        hbarUsdPriceMicros: Long,
        details: String,
    )
}

class HederaWalletManager(
    private val priceOracle: HederaPriceOracle = HederaPriceOracle(),
    private val transactionLogger: HbarSafethTransactionLogger? = null,
    private val testnetMirrorAccountApi: HederaMirrorAccountApi = CryptoMarketRetrofitClient.hederaTestnetAccountApi,
    private val mainnetMirrorAccountApi: HederaMirrorAccountApi = CryptoMarketRetrofitClient.hederaMainnetAccountApi,
    val hashPackConnector: HashPackConnector = HashPackConnector(),
    val testnetSafethClient: HederaTestnetSafethClient = HederaTestnetSafethClient(),
) {

    companion object {
        const val DEFAULT_DAPP_CALLBACK_URI = HashPackConnector.DEFAULT_DAPP_CALLBACK_URI
        const val OFFICIAL_SAFETH_TOKEN_ID = "0.0.2015654"
        const val OFFICIAL_SAFETH_TOKEN_URL = "https://app.dragonglass.me/hedera/tokens/0.0.2015654"
        const val OFFICIAL_SAFETH_CASH_TOKEN_ID = "0.0.1464649"
        const val OFFICIAL_SAFETH_CASH_URL = "https://app.dragonglass.me/hedera/tokens/0.0.1464649"
        private val EVM_HEX_REGEX = Regex("^0x[0-9a-fA-F]{40}$")
    }

    private val _state = MutableStateFlow(HederaWalletState())
    val state: StateFlow<HederaWalletState> = _state.asStateFlow()

    private var sessionAccountId: AccountId? = null
    private var sessionPrivateKey: PrivateKey? = null
    private var activeDepositPrivateKey: PrivateKey? = null
    private var activeDepositRequestId: Long = 0L

    init {
        generateHashPackPairingUri(HederaNetwork.TESTNET, isAutoPair = true)
        generateHbarDepositAddress(requestedHbarAmount = 5.0)
    }

    fun selectActiveAsset(asset: WagerAsset) {
        _state.update { it.copy(activeAsset = asset, errorMessage = null) }
    }

    fun setAutoConvertCashOutToHbar(enabled: Boolean) {
        _state.update { it.copy(autoConvertCashOutToHbar = enabled, errorMessage = null) }
    }

    fun setAutoPairHashPackEnabled(enabled: Boolean) {
        _state.update { it.copy(autoPairHashPackEnabled = enabled, errorMessage = null) }
        if (enabled && _state.value.hashPackPairingUri.isNullOrBlank()) {
            generateHashPackPairingUri(_state.value.network, isAutoPair = true)
        }
    }

    fun selectNetwork(network: HederaNetwork) {
        val current = _state.value
        val resolvedTokenId = when (network) {
            HederaNetwork.MAINNET -> current.safethCashTokenId.ifBlank { OFFICIAL_SAFETH_CASH_TOKEN_ID }
            HederaNetwork.TESTNET -> if (current.safethCashTokenId == OFFICIAL_SAFETH_CASH_TOKEN_ID) {
                ""
            } else {
                current.safethCashTokenId
            }
        }
        if (current.network == network &&
            current.safethCashTokenId == resolvedTokenId &&
            !current.hashPackPairingUri.isNullOrBlank()
        ) {
            return
        }
        _state.update {
            it.copy(
                network = network,
                safethCashTokenId = resolvedTokenId,
                web3NamespaceSummary = buildWeb3NamespaceSummary(network),
            )
        }
        if (_state.value.autoPairHashPackEnabled) {
            generateHashPackPairingUri(network, isAutoPair = true)
        }
        val currentAmount = current.activeDepositAddress?.requestedHbarAmount ?: 5.0
        generateHbarDepositAddress(requestedHbarAmount = currentAmount)
    }

    /**
     * Switches to Hedera Mainnet and loads the official Safeth Token (`0.0.2015654`)
     * and Safeth Cash (`0.0.1464649`) HTS token IDs.
     */
    fun useOfficialMainnetSafethTokens() {
        selectNetwork(HederaNetwork.MAINNET)
        _state.update {
            it.copy(
                network = HederaNetwork.MAINNET,
                safethTokenId = OFFICIAL_SAFETH_TOKEN_ID,
                safethCashTokenId = OFFICIAL_SAFETH_CASH_TOKEN_ID,
                statusMessage = "Loaded official Mainnet Safeth Cash ($OFFICIAL_SAFETH_CASH_TOKEN_ID) & Safeth Token ($OFFICIAL_SAFETH_TOKEN_ID).",
                errorMessage = null,
            )
        }
    }

    suspend fun refreshHbarOraclePrice(): HbarOracleQuote? {
        _state.update { it.copy(isOracleLoading = true, oracleError = null) }
        return try {
            val quote = priceOracle.fetchLiveQuote()
            _state.update { state ->
                val updatedDeposit = state.activeDepositAddress?.let { deposit ->
                    val tinybars = HederaPriceOracle.hbarToTinybars(deposit.requestedHbarAmount)
                    val estimated = HederaPriceOracle.convertTinybarsToSafethCash(tinybars, quote.hbarPriceMicroUsd)
                    deposit.copy(estimatedSafethCash = estimated)
                }
                state.copy(
                    oracleQuote = quote,
                    activeDepositAddress = updatedDeposit,
                    isOracleLoading = false,
                    oracleError = null,
                )
            }
            quote
        } catch (e: Exception) {
            _state.update {
                it.copy(
                    isOracleLoading = false,
                    oracleError = e.message ?: "Unable to fetch live HBAR price oracle.",
                )
            }
            null
        }
    }

    /**
     * Generates a dual-stack WalletConnect v2 pairing URI & HashPack universal auto-pair deep link
     * via [HashPackConnector] supporting Hedera HIP-820 (`hedera:*`) and Web3 EVM (`eip155:*`).
     */
    fun generateHashPackPairingUri(
        network: HederaNetwork,
        isAutoPair: Boolean = false,
    ): String {
        val session = hashPackConnector.createPairingSession(
            network = network,
            callbackUri = DEFAULT_DAPP_CALLBACK_URI,
        )
        val namespaceSummary = buildWeb3NamespaceSummary(network)
        val statusText = if (isAutoPair) {
            "HashPack dApp auto-pair ready (${network.caip2Hedera} & ${network.caip2Evm})."
        } else {
            "HashPack Web3 pairing URI ready for ${network.label}."
        }
        _state.update {
            it.copy(
                network = network,
                hashPackPairingUri = session.pairingUri,
                hashPackDeepLinkUrl = session.deepLinkUrl,
                web3NamespaceSummary = namespaceSummary,
                statusMessage = statusText,
                errorMessage = null,
            )
        }
        return session.pairingUri
    }

    /**
     * Generates a cryptographic HBAR & Web3 EVM deposit address via [HashPackConnector]
     * (HIP-32 ECDSA alias `0.0.<evmHex>` + `0x<evmHex>`, or the SafethPokerPool contract address
     * when `usePoolContract` is true) along with payment URIs for HashPack and EIP-681 Web3 wallets.
     */
    fun generateHbarDepositAddress(
        requestedHbarAmount: Double = 5.0,
        usePoolContract: Boolean = false,
    ): HbarDepositAddress {
        val current = _state.value
        val network = current.network
        val contractStr = current.pokerContractId.trim()
        val targetContract = if (usePoolContract && contractStr.isNotEmpty()) {
            runCatching { parseContractId(contractStr) }.getOrNull()
        } else {
            null
        }

        val generated = hashPackConnector.generateSecureDepositAddress(
            network = network,
            requestedHbarAmount = requestedHbarAmount,
            oracleQuote = current.oracleQuote,
            poolContractId = targetContract,
        )
        activeDepositPrivateKey = generated.ephemeralPrivateKey
        activeDepositRequestId += 1L
        _state.update {
            it.copy(
                activeDepositAddress = generated.depositAddress,
                errorMessage = null,
            )
        }
        return generated.depositAddress
    }

    /**
     * Initiates a WalletConnect v2 session via [HashPackConnector] for the active or requested network.
     */
    fun initiateHashPackWalletConnectSession(
        network: HederaNetwork = _state.value.network,
    ): HashPackPairingSession {
        val session = hashPackConnector.initiateWalletConnectSession(
            network = network,
            callbackUri = DEFAULT_DAPP_CALLBACK_URI,
        )
        _state.update {
            it.copy(
                network = network,
                hashPackPairingUri = session.pairingUri,
                hashPackDeepLinkUrl = session.deepLinkUrl,
                web3NamespaceSummary = buildWeb3NamespaceSummary(network),
                statusMessage = "WalletConnect session ready for HashPack (${network.caip2Hedera}).",
                errorMessage = null,
            )
        }
        return session
    }

    /**
     * Initiates WalletConnect if needed and builds a WalletConnect v2 + Web3 EVM signing payload
     * (`hedera_signAndExecuteTransaction` + `eth_sendTransaction`) for depositing HBAR during gameplay.
     */
    fun prepareDepositSigningRequest(requestedHbarAmount: Double): WalletConnectSignRequest {
        val current = _state.value
        val contractStr = current.pokerContractId.trim()
        val parsedContract = contractStr.takeIf { it.isNotEmpty() }?.let { runCatching { parseContractId(it) }.getOrNull() }

        val bundle = hashPackConnector.requestHbarDepositSignature(
            network = current.network,
            payerAccount = sessionAccountId,
            requestedHbarAmount = requestedHbarAmount,
            oracleQuote = current.oracleQuote,
            poolContractId = parsedContract,
            existingDepositAddress = current.activeDepositAddress,
        )
        if (bundle.ephemeralPrivateKey != null) {
            activeDepositPrivateKey = bundle.ephemeralPrivateKey
            activeDepositRequestId += 1L
        }

        _state.update {
            it.copy(
                hashPackPairingUri = bundle.session.pairingUri,
                hashPackDeepLinkUrl = bundle.session.deepLinkUrl,
                activeDepositAddress = bundle.depositAddress,
                pendingSignRequest = bundle.signRequest,
                statusMessage = "WalletConnect & Web3 HBAR deposit signing request ready for HashPack.",
                errorMessage = null,
            )
        }
        return bundle.signRequest
    }

    fun dismissPendingSignRequest() {
        hashPackConnector.clearPendingSignRequest()
        _state.update { it.copy(pendingSignRequest = null) }
    }

    /**
     * Checks live on-chain balance on the active generated HBAR deposit address via Hedera Mirror Node
     * (with SDK fallback). If funds arrived, converts them into Safeth Cash at the 1c peg via live oracle
     * and logs the deposit into Room.
     */
    suspend fun checkGeneratedDepositAndConvert(): Long? {
        val current = _state.value
        val deposit = current.activeDepositAddress ?: run {
            _state.update { it.copy(errorMessage = "Generate an HBAR deposit address first.") }
            return null
        }

        _state.update {
            it.copy(
                isCheckingDeposit = true,
                errorMessage = null,
                statusMessage = "Checking live Hedera & Web3 balance at ${deposit.hederaAccountId}...",
            )
        }

        val balanceTinybars = withContext(Dispatchers.IO) {
            fetchTinybarsForAddress(deposit.network, deposit.evmAddress, deposit.hederaAccountId)
        }

        if (balanceTinybars <= 0L) {
            _state.update { state ->
                state.copy(
                    isCheckingDeposit = false,
                    activeDepositAddress = state.activeDepositAddress?.copy(receivedTinybars = 0L, isFunded = false),
                    statusMessage = "Awaiting HBAR transfer to ${deposit.hederaAccountId} (${deposit.evmAddress}) — 0 ℏ detected yet.",
                )
            }
            return 0L
        }

        val quote = refreshHbarOraclePrice() ?: run {
            _state.update {
                it.copy(
                    isCheckingDeposit = false,
                    errorMessage = "Detected HBAR deposit, but live HBAR/USD oracle quote is unavailable.",
                )
            }
            return null
        }

        val creditedSafeth = HederaPriceOracle.convertTinybarsToSafethCash(
            tinybars = balanceTinybars,
            hbarPriceMicroUsd = quote.hbarPriceMicroUsd,
        )
        if (creditedSafeth <= 0L) {
            _state.update {
                it.copy(
                    isCheckingDeposit = false,
                    errorMessage = "Received tinybars are below 1 Safeth Cash ($0.01) threshold.",
                )
            }
            return 0L
        }

        val txRef = "${deposit.hederaAccountId}@${System.currentTimeMillis() / 1000L}"
        val hbarReceived = HederaPriceOracle.tinybarsToHbar(balanceTinybars)
        val hbarStr = "%.4f".format(hbarReceived).trimEnd('0').trimEnd('.')
        val rateStr = "%.4f".format(quote.hbarPriceUsd)
        val summary = "Deposit received ($hbarStr ℏ @ $$rateStr) → +%,d Safeth Cash".format(creditedSafeth)

        val logRowId = transactionLogger?.logPendingConversion(
            direction = "DEPOSIT",
            hbarAmountTinybars = balanceTinybars,
            safethCashAmount = creditedSafeth,
            hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
            network = deposit.network.name,
            accountId = deposit.hederaAccountId,
            details = "Inbound HBAR deposit to ${deposit.evmAddress} (${deposit.depositMemo})",
        ) ?: 0L

        if (logRowId > 0L) {
            transactionLogger?.completeConversionLog(
                rowId = logRowId,
                status = "CONFIRMED",
                transactionId = txRef,
                hbarAmountTinybars = balanceTinybars,
                safethCashAmount = creditedSafeth,
                hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
                details = summary,
            )
        }

        _state.update { state ->
            state.copy(
                isCheckingDeposit = false,
                activeDepositAddress = deposit.copy(
                    receivedTinybars = balanceTinybars,
                    isFunded = true,
                    estimatedSafethCash = creditedSafeth,
                ),
                lastTransactionId = txRef,
                lastConversionSummary = summary,
                statusMessage = "$summary • ${deposit.depositMemo}",
                errorMessage = null,
            )
        }
        return creditedSafeth
    }

    /**
     * Handles an inbound HashPack / WalletConnect callback URI (`safethpoker://hashpack/callback?...`
     * or `safethpoker://wc?...`) via [HashPackConnector] and syncs the paired account/tx state.
     */
    suspend fun processHashPackCallback(rawUri: String): Boolean {
        val callback = hashPackConnector.parseCallbackUri(rawUri, _state.value.network) ?: return false
        if (!callback.error.isNullOrBlank()) {
            _state.update {
                it.copy(
                    network = callback.network,
                    pendingSignRequest = null,
                    errorMessage = "HashPack returned an error: ${callback.error}",
                )
            }
            return true
        }

        val resolvedNetwork = callback.network
        val accountOrEvm = callback.accountOrEvmAddress
        val txId = callback.transactionId

        if (accountOrEvm.isNullOrBlank()) {
            _state.update {
                it.copy(
                    network = resolvedNetwork,
                    pendingSignRequest = null,
                    lastTransactionId = txId ?: it.lastTransactionId,
                    web3NamespaceSummary = buildWeb3NamespaceSummary(resolvedNetwork),
                    statusMessage = if (txId != null) {
                        "HashPack approved transaction $txId on ${resolvedNetwork.label}."
                    } else {
                        "HashPack session paired on ${resolvedNetwork.label} (${resolvedNetwork.caip2Evm})."
                    },
                    errorMessage = null,
                )
            }
            return true
        }

        val current = _state.value
        connectAndRefresh(
            network = resolvedNetwork,
            accountIdInput = accountOrEvm,
            tokenIdInput = current.safethCashTokenId,
            contractIdInput = current.pokerContractId,
            privateKeyInput = "",
        )
        if (txId != null) {
            _state.update { it.copy(pendingSignRequest = null, lastTransactionId = txId) }
        }
        return _state.value.isConnected
    }

    /**
     * Deploys the Safeth Cash HTS token (if not yet set) and the SafethPokerPool Web3 smart contract
     * onto Hedera Testnet (Chain ID 296 / `eip155:296`), then updates dApp pairing & deposit target.
     */
    suspend fun deploySafethDAppToTestnet(contractBytecodeHex: String): Boolean {
        val cleanBytecode = contractBytecodeHex.trim().removePrefix("0x")
        if (cleanBytecode.isEmpty()) {
            _state.update { it.copy(errorMessage = "Compiled SafethPokerPool bytecode is missing.") }
            return false
        }

        val current = _state.value
        val account = sessionAccountId
        val key = sessionPrivateKey
        if (!current.isConnected || account == null || key == null) {
            _state.update {
                it.copy(
                    network = HederaNetwork.TESTNET,
                    errorMessage = "Connect a Hedera Testnet account (0.0.x) with its DER session key from portal.hedera.com to deploy Safeth Cash & SafethPokerPool.",
                )
            }
            return false
        }

        _state.update {
            it.copy(
                network = HederaNetwork.TESTNET,
                isBusy = true,
                errorMessage = null,
                statusMessage = "Launching Safeth Cash HTS + SafethPokerPool Web3 contract on Hedera Testnet...",
            )
        }

        val quote = refreshHbarOraclePrice()
        val initialMicroUsd = quote?.hbarPriceMicroUsd ?: 150_000L

        return withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                client = createClient(HederaNetwork.TESTNET).apply { setOperator(account, key) }

                var tokenIdStr = current.safethCashTokenId.trim()
                if (tokenIdStr.isEmpty()) {
                    val tokenTx = TokenCreateTransaction()
                        .setTokenName("Safeth Cash")
                        .setTokenSymbol("SAFETH")
                        .setTokenType(TokenType.FUNGIBLE_COMMON)
                        .setDecimals(2)
                        .setInitialSupply(1_000_000_00L)
                        .setSupplyType(TokenSupplyType.INFINITE)
                        .setTreasuryAccountId(account)
                        .setAdminKey(key.publicKey)
                        .setSupplyKey(key.publicKey)
                        .execute(client)
                    val tokenReceipt = tokenTx.getReceipt(client)
                    tokenIdStr = tokenReceipt.tokenId?.toString().orEmpty()
                    if (tokenIdStr.isEmpty()) {
                        throw IllegalStateException("TokenCreateTransaction succeeded without a TokenId.")
                    }
                }

                val tokenSolidityAddr = TokenId.fromString(tokenIdStr).toSolidityAddress()
                val constructorParams = ContractFunctionParameters()
                    .addAddress(tokenSolidityAddr)
                    .addUint256(BigInteger.valueOf(initialMicroUsd))

                val contractTx = ContractCreateFlow()
                    .setGas(2_000_000L)
                    .setBytecode(cleanBytecode)
                    .setConstructorParameters(constructorParams)
                    .execute(client)
                val contractReceipt = contractTx.getReceipt(client)
                val deployedContractId = contractReceipt.contractId
                    ?: throw IllegalStateException("ContractCreateFlow succeeded without a ContractId.")
                val deployedContractStr = deployedContractId.toString()
                val contractEvmAddr = "0x${deployedContractId.toSolidityAddress().removePrefix("0x").lowercase()}"
                val explorerUrl = "${HederaNetwork.TESTNET.explorerBaseUrl}/contract/$deployedContractStr"
                val txSummary = "${contractTx.transactionId} (${contractReceipt.status})"

                val updatedBalance = AccountBalanceQuery().setAccountId(account).execute(client)
                val tokenUnits = updatedBalance.tokens[TokenId.fromString(tokenIdStr)] ?: 0L

                val session = hashPackConnector.createPairingSession(HederaNetwork.TESTNET, DEFAULT_DAPP_CALLBACK_URI)
                val generatedDeposit = hashPackConnector.generateSecureDepositAddress(
                    network = HederaNetwork.TESTNET,
                    requestedHbarAmount = current.activeDepositAddress?.requestedHbarAmount ?: 5.0,
                    oracleQuote = quote ?: current.oracleQuote,
                    poolContractId = deployedContractId,
                )
                activeDepositPrivateKey = generatedDeposit.ephemeralPrivateKey
                testnetSafethClient.configureOperator(account, key)
                testnetSafethClient.setTestnetSafethTokenIds(
                    safethCashToken = TokenId.fromString(tokenIdStr),
                )

                _state.update {
                    it.copy(
                        network = HederaNetwork.TESTNET,
                        safethCashTokenId = tokenIdStr,
                        pokerContractId = deployedContractStr,
                        pokerContractEvmAddress = contractEvmAddr,
                        hbarBalanceLabel = updatedBalance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        hashPackPairingUri = session.pairingUri,
                        hashPackDeepLinkUrl = session.deepLinkUrl,
                        web3NamespaceSummary = buildWeb3NamespaceSummary(HederaNetwork.TESTNET),
                        activeDepositAddress = generatedDeposit.depositAddress,
                        lastTransactionId = txSummary,
                        lastDeployedExplorerUrl = explorerUrl,
                        isBusy = false,
                        statusMessage = "Launched on Hedera Testnet! Token $tokenIdStr • Contract $deployedContractStr ($contractEvmAddr)",
                        errorMessage = null,
                    )
                }
                true
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Hedera Testnet smart contract deployment failed.",
                        statusMessage = null,
                    )
                }
                false
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    suspend fun refreshBalances() {
        val current = _state.value
        if (!current.isConnected || current.accountId.isBlank()) return
        connectAndRefresh(
            network = current.network,
            accountIdInput = current.accountId,
            tokenIdInput = current.safethCashTokenId,
            contractIdInput = current.pokerContractId,
            privateKeyInput = "",
        )
    }

    suspend fun connectAndRefresh(
        network: HederaNetwork,
        accountIdInput: String,
        tokenIdInput: String,
        contractIdInput: String,
        privateKeyInput: String,
    ) {
        _state.update {
            it.copy(
                isBusy = true,
                errorMessage = null,
                statusMessage = "Connecting to ${network.label} (${network.caip2Evm})...",
            )
        }

        withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                val (parsedAccount, resolvedEvmAddress) = resolveAccountAndEvmAddress(
                    network = network,
                    accountIdOrEvm = accountIdInput.trim(),
                )
                val effectiveTokenStr = tokenIdInput.trim().ifBlank {
                    if (network == HederaNetwork.MAINNET) OFFICIAL_SAFETH_CASH_TOKEN_ID else ""
                }
                val parsedToken = effectiveTokenStr.takeIf { it.isNotEmpty() }?.let { TokenId.fromString(it) }
                val parsedContract = contractIdInput.trim().takeIf { it.isNotEmpty() }?.let { parseContractId(it) }
                val contractEvmAddr = parsedContract?.let {
                    "0x${it.toSolidityAddress().removePrefix("0x").lowercase()}"
                }

                val trimmedKey = privateKeyInput.trim()
                val parsedKey = if (trimmedKey.isNotEmpty()) {
                    PrivateKey.fromString(trimmedKey)
                } else {
                    sessionPrivateKey
                }

                client = createClient(network).apply {
                    if (parsedKey != null) {
                        setOperator(parsedAccount, parsedKey)
                    }
                }

                val balance = AccountBalanceQuery()
                    .setAccountId(parsedAccount)
                    .execute(client)

                val tokenUnits = if (parsedToken != null) {
                    balance.tokens[parsedToken] ?: 0L
                } else {
                    null
                }

                sessionAccountId = parsedAccount
                sessionPrivateKey = parsedKey
                if (network == HederaNetwork.TESTNET) {
                    if (parsedKey != null) {
                        testnetSafethClient.configureOperator(parsedAccount, parsedKey)
                    }
                    testnetSafethClient.setTestnetSafethTokenIds(safethCashToken = parsedToken)
                }

                _state.update {
                    it.copy(
                        network = network,
                        accountId = parsedAccount.toString(),
                        pairedAccountEvmAddress = resolvedEvmAddress,
                        safethCashTokenId = parsedToken?.toString().orEmpty(),
                        pokerContractId = parsedContract?.toString().orEmpty(),
                        pokerContractEvmAddress = contractEvmAddr,
                        web3NamespaceSummary = buildWeb3NamespaceSummary(network),
                        isConnected = true,
                        hasSessionSigner = parsedKey != null,
                        isBusy = false,
                        hbarBalanceLabel = balance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        statusMessage = "Synced $parsedAccount ($resolvedEvmAddress) on ${network.label}",
                        errorMessage = null,
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Unable to connect to Hedera network.",
                        statusMessage = null,
                    )
                }
            } finally {
                runCatching { client?.close() }
            }
        }
        refreshHbarOraclePrice()
    }

    /**
     * Deposits HBAR into the SafethPokerPool contract and automatically converts it
     * to fixed-price Safeth Cash (1c / $0.01 USD per SAFETH) using the built-in
     * live HBAR/USD price oracle. Returns the credited Safeth Cash amount on success.
     */
    suspend fun depositHbarAndConvertToSafeth(hbarAmount: Double): Long? {
        val tinybars = HederaPriceOracle.hbarToTinybars(hbarAmount)
        if (tinybars <= 0L) {
            _state.update { it.copy(errorMessage = "Enter an HBAR deposit amount greater than 0.") }
            return null
        }

        val current = _state.value
        val account = sessionAccountId
        val key = sessionPrivateKey
        val contractStr = current.pokerContractId.trim()
        if (contractStr.isEmpty()) {
            _state.update {
                it.copy(errorMessage = "Enter or deploy a Poker Pool Contract ID (0.0.x or 0x...) first.")
            }
            return null
        }

        if (!current.isConnected || account == null || key == null) {
            val contractId = runCatching { parseContractId(contractStr) }.getOrNull()
            if (contractId != null) {
                val wcRequest = hashPackConnector.buildContractDepositSigningRequest(
                    network = current.network,
                    payerAccount = account,
                    contractId = contractId,
                    tinybars = tinybars,
                )
                _state.update {
                    it.copy(
                        pendingSignRequest = wcRequest,
                        statusMessage = "Approve HBAR deposit in HashPack or Web3 wallet.",
                        errorMessage = null,
                    )
                }
            } else {
                _state.update {
                    it.copy(errorMessage = "Connect an account or pair HashPack to deposit HBAR.")
                }
            }
            return null
        }

        _state.update {
            it.copy(
                isBusy = true,
                errorMessage = null,
                statusMessage = "Fetching live HBAR oracle rate & depositing ${"%.4f".format(hbarAmount).trimEnd('0').trimEnd('.')} ℏ...",
            )
        }

        val quote = refreshHbarOraclePrice() ?: run {
            _state.update {
                it.copy(
                    isBusy = false,
                    errorMessage = "Cannot convert deposit without a live HBAR/USD oracle quote.",
                    statusMessage = null,
                )
            }
            return null
        }

        val convertedSafeth = HederaPriceOracle.convertTinybarsToSafethCash(
            tinybars = tinybars,
            hbarPriceMicroUsd = quote.hbarPriceMicroUsd,
        )
        if (convertedSafeth <= 0L) {
            _state.update {
                it.copy(
                    isBusy = false,
                    errorMessage = "Deposit amount is too small to yield 1 Safeth Cash at $0.01 (1¢).",
                    statusMessage = null,
                )
            }
            return null
        }

        var logRowId = 0L
        var submittedTxId = ""
        logRowId = transactionLogger?.logPendingConversion(
            direction = "DEPOSIT",
            hbarAmountTinybars = tinybars,
            safethCashAmount = convertedSafeth,
            hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
            network = current.network.name,
            accountId = account.toString(),
            details = "Pending HBAR deposit conversion at $${"%.4f".format(quote.hbarPriceUsd)}/HBAR",
        ) ?: 0L

        return withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                client = createClient(current.network).apply { setOperator(account, key) }
                val contractId = parseContractId(contractStr)

                // Sync live oracle rate on-chain if caller is the contract oracle/dealer; ignore if player isn't oracle
                runCatching {
                    val oracleParams = ContractFunctionParameters()
                        .addUint256(BigInteger.valueOf(quote.hbarPriceMicroUsd))
                    ContractExecuteTransaction()
                        .setContractId(contractId)
                        .setGas(150_000L)
                        .setFunction("updateHbarUsdPrice", oracleParams)
                        .execute(client)
                        .getReceipt(client)
                }

                val depositTx = ContractExecuteTransaction()
                    .setContractId(contractId)
                    .setGas(450_000L)
                    .setPayableAmount(Hbar.fromTinybars(tinybars))
                    .setFunction("depositHbarAndConvertToSafeth")
                    .execute(client)
                submittedTxId = depositTx.transactionId.toString()
                val receipt = depositTx.getReceipt(client)
                val txSummary = "$submittedTxId (${receipt.status})"

                val updatedBalance = AccountBalanceQuery().setAccountId(account).execute(client)
                val tokenUnits = current.safethCashTokenId.takeIf { it.isNotBlank() }?.let {
                    updatedBalance.tokens[TokenId.fromString(it)] ?: 0L
                }
                val hbarStr = "%.4f".format(hbarAmount).trimEnd('0').trimEnd('.')
                val rateStr = "%.4f".format(quote.hbarPriceUsd)
                val summary = "Deposited $hbarStr ℏ (@ $$rateStr) → +%,d Safeth Cash".format(convertedSafeth)

                if (logRowId > 0L) {
                    transactionLogger?.completeConversionLog(
                        rowId = logRowId,
                        status = "CONFIRMED",
                        transactionId = submittedTxId,
                        hbarAmountTinybars = tinybars,
                        safethCashAmount = convertedSafeth,
                        hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
                        details = summary,
                    )
                }

                _state.update {
                    it.copy(
                        isBusy = false,
                        hbarBalanceLabel = updatedBalance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        lastTransactionId = txSummary,
                        lastConversionSummary = summary,
                        statusMessage = "$summary • $txSummary",
                        errorMessage = null,
                    )
                }
                convertedSafeth
            } catch (e: Exception) {
                val errMsg = e.message ?: "HBAR deposit conversion failed on Hedera."
                if (logRowId > 0L) {
                    runCatching {
                        transactionLogger?.completeConversionLog(
                            rowId = logRowId,
                            status = "FAILED",
                            transactionId = submittedTxId,
                            hbarAmountTinybars = tinybars,
                            safethCashAmount = convertedSafeth,
                            hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
                            details = errMsg,
                        )
                    }
                }
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = errMsg,
                        statusMessage = null,
                    )
                }
                null
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    /**
     * Automatically converts Safeth Cash back into HBAR at the current live market price
     * from the built-in oracle API so Safeth Cash always holds its 1c ($0.01 USD) peg,
     * delivering more HBAR if HBAR market price decreases.
     */
    suspend fun convertSafethCashToHbar(
        safethAmount: Long,
        availableCardroomBalance: Long,
    ): SafethToHbarRedemption? {
        if (safethAmount <= 0L) {
            _state.update { it.copy(errorMessage = "Enter a Safeth Cash amount greater than 0.") }
            return null
        }
        if (safethAmount > availableCardroomBalance) {
            _state.update {
                it.copy(errorMessage = "Insufficient Safeth Cash balance (available: %,d).".format(availableCardroomBalance))
            }
            return null
        }

        val current = _state.value
        val account = sessionAccountId
        val key = sessionPrivateKey
        if (!current.isConnected || account == null || key == null) {
            _state.update {
                it.copy(errorMessage = "Connect an account with a session signer key to convert Safeth Cash to HBAR.")
            }
            return null
        }
        val contractStr = current.pokerContractId.trim()
        if (contractStr.isEmpty()) {
            _state.update {
                it.copy(errorMessage = "Enter a Poker Pool Contract ID (0.0.x or 0x...) to redeem Safeth Cash for HBAR.")
            }
            return null
        }

        _state.update {
            it.copy(
                isBusy = true,
                errorMessage = null,
                statusMessage = "Fetching live HBAR market API & converting %,d Safeth Cash to HBAR...".format(safethAmount),
            )
        }

        val quote = refreshHbarOraclePrice() ?: run {
            _state.update {
                it.copy(
                    isBusy = false,
                    errorMessage = "Cannot convert Safeth Cash without a live HBAR/USD market price quote.",
                    statusMessage = null,
                )
            }
            return null
        }

        val tinybarsReturned = HederaPriceOracle.convertSafethCashToTinybars(
            safethUnits = safethAmount,
            hbarPriceMicroUsd = quote.hbarPriceMicroUsd,
        )
        if (tinybarsReturned <= 0L) {
            _state.update {
                it.copy(
                    isBusy = false,
                    errorMessage = "Safeth Cash amount is too small to convert at current HBAR price.",
                    statusMessage = null,
                )
            }
            return null
        }

        var submittedTxId = ""
        val logRowId = transactionLogger?.logPendingConversion(
            direction = "WITHDRAWAL",
            hbarAmountTinybars = tinybarsReturned,
            safethCashAmount = safethAmount,
            hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
            network = current.network.name,
            accountId = account.toString(),
            details = "Pending Safeth Cash withdrawal to HBAR at $${"%.4f".format(quote.hbarPriceUsd)}/HBAR",
        ) ?: 0L

        return withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                client = createClient(current.network).apply { setOperator(account, key) }
                val contractId = parseContractId(contractStr)

                // Sync current live oracle price on-chain if caller is authorized oracle/dealer
                runCatching {
                    val oracleParams = ContractFunctionParameters()
                        .addUint256(BigInteger.valueOf(quote.hbarPriceMicroUsd))
                    ContractExecuteTransaction()
                        .setContractId(contractId)
                        .setGas(150_000L)
                        .setFunction("updateHbarUsdPrice", oracleParams)
                        .execute(client)
                        .getReceipt(client)
                }

                val redeemParams = ContractFunctionParameters()
                    .addUint256(BigInteger.valueOf(safethAmount))
                val redeemTx = ContractExecuteTransaction()
                    .setContractId(contractId)
                    .setGas(450_000L)
                    .setFunction("redeemSafethCashForHbar", redeemParams)
                    .execute(client)
                submittedTxId = redeemTx.transactionId.toString()
                val receipt = redeemTx.getReceipt(client)
                val txSummary = "$submittedTxId (${receipt.status})"

                val updatedBalance = AccountBalanceQuery().setAccountId(account).execute(client)
                val tokenUnits = current.safethCashTokenId.takeIf { it.isNotBlank() }?.let {
                    updatedBalance.tokens[TokenId.fromString(it)] ?: 0L
                }
                val hbarReturned = HederaPriceOracle.tinybarsToHbar(tinybarsReturned)
                val usdValue = HederaPriceOracle.safethCashToUsd(safethAmount)
                val rateStr = "%.4f".format(quote.hbarPriceUsd)
                val hbarStr = "%.4f".format(hbarReturned).trimEnd('0').trimEnd('.')
                val summary = "Converted %,d Safeth Cash ($%.2f @ 1¢ peg) → +%s ℏ (@ $%s/ℏ)"
                    .format(safethAmount, usdValue, hbarStr, rateStr)

                if (logRowId > 0L) {
                    transactionLogger?.completeConversionLog(
                        rowId = logRowId,
                        status = "CONFIRMED",
                        transactionId = submittedTxId,
                        hbarAmountTinybars = tinybarsReturned,
                        safethCashAmount = safethAmount,
                        hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
                        details = summary,
                    )
                }

                _state.update {
                    it.copy(
                        isBusy = false,
                        hbarBalanceLabel = updatedBalance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        lastTransactionId = txSummary,
                        lastConversionSummary = summary,
                        statusMessage = "$summary • $txSummary",
                        errorMessage = null,
                    )
                }
                SafethToHbarRedemption(
                    safethRedeemed = safethAmount,
                    tinybarsReturned = tinybarsReturned,
                    hbarReturned = hbarReturned,
                    hbarPriceUsd = quote.hbarPriceUsd,
                    txSummary = txSummary,
                )
            } catch (e: Exception) {
                val errMsg = e.message ?: "Safeth Cash to HBAR conversion failed on Hedera."
                if (logRowId > 0L) {
                    runCatching {
                        transactionLogger?.completeConversionLog(
                            rowId = logRowId,
                            status = "FAILED",
                            transactionId = submittedTxId,
                            hbarAmountTinybars = tinybarsReturned,
                            safethCashAmount = safethAmount,
                            hbarUsdPriceMicros = quote.hbarPriceMicroUsd,
                            details = errMsg,
                        )
                    }
                }
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = errMsg,
                        statusMessage = null,
                    )
                }
                null
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    suspend fun submitPoolMicroBet(amountUnits: Long, asset: WagerAsset) {
        val current = _state.value
        val account = sessionAccountId
        val key = sessionPrivateKey
        if (!current.isConnected || account == null || key == null) {
            val contractStr = current.pokerContractId.trim()
            val parsedContract = contractStr.takeIf { it.isNotEmpty() }?.let { runCatching { parseContractId(it) }.getOrNull() }
            if (parsedContract != null) {
                val signReq = hashPackConnector.buildMicroBetSigningRequest(
                    network = current.network,
                    payerAccount = account,
                    contractId = parsedContract,
                    amountUnits = amountUnits,
                    asset = asset,
                )
                _state.update {
                    it.copy(
                        pendingSignRequest = signReq,
                        statusMessage = "Micro-bet signing request ready for HashPack via WalletConnect.",
                        errorMessage = null,
                    )
                }
            } else {
                _state.update {
                    it.copy(errorMessage = "Connect an account or configure a Pool Contract ID to sign micro-bets.")
                }
            }
            return
        }

        _state.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Submitting micro-bet to Hedera...") }

        withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                client = createClient(current.network).apply { setOperator(account, key) }
                val contractStr = current.pokerContractId.trim()
                val txId = if (contractStr.isNotEmpty()) {
                    val contractId = parseContractId(contractStr)
                    val params = ContractFunctionParameters()
                        .addUint64(amountUnits)
                        .addString(asset.symbol)

                    val tx = ContractExecuteTransaction()
                        .setContractId(contractId)
                        .setGas(300_000L)
                        .setFunction("placeMicroBet", params)

                    if (asset == WagerAsset.HBAR) {
                        tx.setPayableAmount(Hbar.fromTinybars(amountUnits))
                    }
                    val response = tx.execute(client)
                    val receipt = response.getReceipt(client)
                    "${response.transactionId} (${receipt.status})"
                } else {
                    val tokenStr = current.safethCashTokenId.trim()
                    if (asset == WagerAsset.SAFETH_CASH && tokenStr.isEmpty()) {
                        throw IllegalStateException("Configure a Safeth Cash Token ID or Poker Contract ID first.")
                    }
                    val tx = TransferTransaction()
                    if (asset == WagerAsset.SAFETH_CASH) {
                        val tokenId = TokenId.fromString(tokenStr)
                        tx.addTokenTransfer(tokenId, account, 0L)
                    } else {
                        tx.addHbarTransfer(account, Hbar.fromTinybars(0L))
                    }
                    val response = tx.execute(client)
                    val receipt = response.getReceipt(client)
                    "${response.transactionId} (${receipt.status})"
                }

                val updatedBalance = AccountBalanceQuery().setAccountId(account).execute(client)
                val tokenUnits = current.safethCashTokenId.takeIf { it.isNotBlank() }?.let {
                    updatedBalance.tokens[TokenId.fromString(it)] ?: 0L
                }

                _state.update {
                    it.copy(
                        isBusy = false,
                        hbarBalanceLabel = updatedBalance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        lastTransactionId = txId,
                        statusMessage = "Micro-bet confirmed: $txId",
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Transaction failed on Hedera.",
                        statusMessage = null,
                    )
                }
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    suspend fun settlePotThroughContract(winnerAccountIdInput: String, poolAmountUnits: Long) {
        val current = _state.value
        val account = sessionAccountId
        val key = sessionPrivateKey
        if (!current.isConnected || account == null || key == null) {
            _state.update {
                it.copy(errorMessage = "Connect an account with a session signer key to execute smart contract payouts.")
            }
            return
        }
        val contractStr = current.pokerContractId.trim()
        if (contractStr.isEmpty()) {
            _state.update { it.copy(errorMessage = "Enter a Poker Pool Contract ID (0.0.x or 0x...) in Wallet Settings.") }
            return
        }

        _state.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Settling pot via smart contract...") }

        withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                client = createClient(current.network).apply { setOperator(account, key) }
                val contractId = parseContractId(contractStr)
                val winnerTrimmed = winnerAccountIdInput.trim()
                val winnerSolidityAddress = when {
                    winnerTrimmed.isEmpty() -> account.toSolidityAddress()
                    EVM_HEX_REGEX.matches(winnerTrimmed) -> winnerTrimmed.removePrefix("0x").lowercase()
                    else -> AccountId.fromString(winnerTrimmed).toSolidityAddress()
                }
                val params = ContractFunctionParameters()
                    .addAddress(winnerSolidityAddress)
                    .addUint256(BigInteger.valueOf(poolAmountUnits))

                val response = ContractExecuteTransaction()
                    .setContractId(contractId)
                    .setGas(400_000L)
                    .setFunction("settleWinnerPayout", params)
                    .execute(client)
                val receipt = response.getReceipt(client)
                val txSummary = "${response.transactionId} (${receipt.status})"

                val updatedBalance = AccountBalanceQuery().setAccountId(account).execute(client)
                val tokenUnits = current.safethCashTokenId.takeIf { it.isNotBlank() }?.let {
                    updatedBalance.tokens[TokenId.fromString(it)] ?: 0L
                }

                _state.update {
                    it.copy(
                        isBusy = false,
                        hbarBalanceLabel = updatedBalance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        lastTransactionId = txSummary,
                        statusMessage = "Smart contract payout executed: $txSummary",
                    )
                }
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        isBusy = false,
                        errorMessage = e.message ?: "Smart contract execution failed.",
                        statusMessage = null,
                    )
                }
            } finally {
                runCatching { client?.close() }
            }
        }
    }

    fun disconnect() {
        sessionAccountId = null
        sessionPrivateKey = null
        testnetSafethClient.clearOperator()
        _state.update { prev ->
            HederaWalletState(
                network = prev.network,
                safethTokenId = prev.safethTokenId,
                safethCashTokenId = prev.safethCashTokenId,
                pokerContractId = prev.pokerContractId,
                pokerContractEvmAddress = prev.pokerContractEvmAddress,
                activeAsset = WagerAsset.PRACTICE,
                autoPairHashPackEnabled = prev.autoPairHashPackEnabled,
                hashPackPairingUri = prev.hashPackPairingUri,
                hashPackDeepLinkUrl = prev.hashPackDeepLinkUrl,
                web3NamespaceSummary = prev.web3NamespaceSummary,
                activeDepositAddress = prev.activeDepositAddress,
                oracleQuote = prev.oracleQuote,
            )
        }
        if (_state.value.autoPairHashPackEnabled) {
            generateHashPackPairingUri(_state.value.network, isAutoPair = true)
        }
    }

    private suspend fun resolveAccountAndEvmAddress(
        network: HederaNetwork,
        accountIdOrEvm: String,
    ): Pair<AccountId, String> {
        val mirrorApi = if (network == HederaNetwork.MAINNET) mainnetMirrorAccountApi else testnetMirrorAccountApi
        if (EVM_HEX_REGEX.matches(accountIdOrEvm)) {
            val cleanHex = accountIdOrEvm.removePrefix("0x").lowercase()
            val mirrorInfo = runCatching { mirrorApi.getAccountInfo("0x$cleanHex") }.getOrNull()
            val resolvedAccount = mirrorInfo?.account?.let { runCatching { AccountId.fromString(it) }.getOrNull() }
                ?: runCatching { AccountId.fromSolidityAddress(cleanHex) }.getOrNull()
                ?: AccountId.fromEvmAddress(cleanHex, 0L, 0L)
            val evmAddr = mirrorInfo?.evmAddress?.let { normalizeEvmAddress(it) } ?: "0x$cleanHex"
            return resolvedAccount to evmAddr
        }

        val parsed = AccountId.fromString(accountIdOrEvm)
        val mirrorInfo = runCatching { mirrorApi.getAccountInfo(parsed.toString()) }.getOrNull()
        val evmAddr = mirrorInfo?.evmAddress?.let { normalizeEvmAddress(it) }
            ?: normalizeEvmAddress(parsed.toSolidityAddress())
        return parsed to evmAddr
    }

    private suspend fun fetchTinybarsForAddress(
        network: HederaNetwork,
        evmAddress: String,
        hederaAccountId: String,
    ): Long {
        val mirrorApi = if (network == HederaNetwork.MAINNET) mainnetMirrorAccountApi else testnetMirrorAccountApi
        val mirrorInfo = runCatching { mirrorApi.getAccountInfo(evmAddress) }.getOrNull()
            ?: runCatching { mirrorApi.getAccountInfo(hederaAccountId) }.getOrNull()
        val mirrorBalance = mirrorInfo?.balance?.balanceTinybars
        if (mirrorBalance != null && mirrorBalance > 0L) {
            return mirrorBalance
        }

        var client: Client? = null
        return try {
            client = createClient(network)
            val parsedAccount = mirrorInfo?.account?.let { AccountId.fromString(it) }
                ?: AccountId.fromString(hederaAccountId)
            val balance = AccountBalanceQuery().setAccountId(parsedAccount).execute(client)
            balance.hbars.toTinybars()
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { client?.close() }
        }
    }

    private fun parseContractId(input: String): ContractId {
        val trimmed = input.trim()
        return if (EVM_HEX_REGEX.matches(trimmed)) {
            ContractId.fromEvmAddress(0L, 0L, trimmed.removePrefix("0x").lowercase())
        } else {
            ContractId.fromString(trimmed)
        }
    }

    private fun normalizeEvmAddress(raw: String): String {
        val hex = raw.removePrefix("0x").lowercase()
        return "0x$hex"
    }

    private fun buildWeb3NamespaceSummary(network: HederaNetwork): String {
        return "HIP-820 (${network.caip2Hedera}) • Web3 (${network.caip2Evm})"
    }

    private fun createClient(network: HederaNetwork): Client {
        val client = when (network) {
            HederaNetwork.TESTNET -> Client.forTestnet()
            HederaNetwork.MAINNET -> Client.forMainnet()
        }
        client.setRequestTimeout(Duration.ofSeconds(12))
        return client
    }
}
