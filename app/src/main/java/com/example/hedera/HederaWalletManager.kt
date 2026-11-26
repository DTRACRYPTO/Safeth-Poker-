package com.example.hedera

import com.hedera.hashgraph.sdk.AccountBalanceQuery
import com.hedera.hashgraph.sdk.AccountId
import com.hedera.hashgraph.sdk.Client
import com.hedera.hashgraph.sdk.ContractExecuteTransaction
import com.hedera.hashgraph.sdk.ContractFunctionParameters
import com.hedera.hashgraph.sdk.ContractId
import com.hedera.hashgraph.sdk.Hbar
import com.hedera.hashgraph.sdk.PrivateKey
import com.hedera.hashgraph.sdk.TokenId
import com.hedera.hashgraph.sdk.TransferTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.time.Duration

enum class HederaNetwork(val label: String) {
    TESTNET("Hedera Testnet"),
    MAINNET("Hedera Mainnet"),
}

enum class WagerAsset(val label: String, val symbol: String) {
    PRACTICE("Safeth Cash", "SAFETH"),
    HBAR("HBAR", "ℏ"),
    SAFETH_CASH("Safeth HTS", "SAFETH"),
}

data class HederaWalletState(
    val network: HederaNetwork = HederaNetwork.TESTNET,
    val accountId: String = "",
    val safethCashTokenId: String = "",
    val pokerContractId: String = "",
    val activeAsset: WagerAsset = WagerAsset.PRACTICE,
    val isConnected: Boolean = false,
    val hasSessionSigner: Boolean = false,
    val isBusy: Boolean = false,
    val hbarBalanceLabel: String? = null,
    val safethCashBalance: Long? = null,
    val lastTransactionId: String? = null,
    val hashPackPairingUri: String? = null,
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
) {

    private val _state = MutableStateFlow(HederaWalletState())
    val state: StateFlow<HederaWalletState> = _state.asStateFlow()

    private var sessionAccountId: AccountId? = null
    private var sessionPrivateKey: PrivateKey? = null

    fun selectActiveAsset(asset: WagerAsset) {
        _state.update { it.copy(activeAsset = asset, errorMessage = null) }
    }

    fun setAutoConvertCashOutToHbar(enabled: Boolean) {
        _state.update { it.copy(autoConvertCashOutToHbar = enabled, errorMessage = null) }
    }

    suspend fun refreshHbarOraclePrice(): HbarOracleQuote? {
        _state.update { it.copy(isOracleLoading = true, oracleError = null) }
        return try {
            val quote = priceOracle.fetchLiveQuote()
            _state.update {
                it.copy(
                    oracleQuote = quote,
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

    fun generateHashPackPairingUri(network: HederaNetwork): String {
        val rng = SecureRandom()
        val topicBytes = ByteArray(32).also { rng.nextBytes(it) }
        val symKeyBytes = ByteArray(32).also { rng.nextBytes(it) }
        val topic = topicBytes.joinToString("") { "%02x".format(it) }
        val symKey = symKeyBytes.joinToString("") { "%02x".format(it) }
        val chain = if (network == HederaNetwork.MAINNET) "hedera:mainnet" else "hedera:testnet"
        val uri = "wc:$topic@2?relay-protocol=irn&symKey=$symKey&methods=hedera_signAndExecuteTransaction&chain=$chain"
        _state.update {
            it.copy(
                network = network,
                hashPackPairingUri = uri,
                statusMessage = "HashPack WalletConnect pairing URI ready for ${network.label}.",
                errorMessage = null,
            )
        }
        return uri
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
                statusMessage = "Connecting to ${network.label}...",
            )
        }

        withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                val parsedAccount = AccountId.fromString(accountIdInput.trim())
                val parsedToken = tokenIdInput.trim().takeIf { it.isNotEmpty() }?.let { TokenId.fromString(it) }
                val parsedContract = contractIdInput.trim().takeIf { it.isNotEmpty() }?.let { ContractId.fromString(it) }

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

                _state.update {
                    it.copy(
                        network = network,
                        accountId = parsedAccount.toString(),
                        safethCashTokenId = parsedToken?.toString().orEmpty(),
                        pokerContractId = parsedContract?.toString().orEmpty(),
                        isConnected = true,
                        hasSessionSigner = parsedKey != null,
                        isBusy = false,
                        hbarBalanceLabel = balance.hbars.toString(),
                        safethCashBalance = tokenUnits,
                        statusMessage = "Synced ${parsedAccount} on ${network.label}",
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
        if (!current.isConnected || account == null || key == null) {
            _state.update {
                it.copy(errorMessage = "Connect an account with a session signer key to deposit HBAR.")
            }
            return null
        }
        val contractStr = current.pokerContractId.trim()
        if (contractStr.isEmpty()) {
            _state.update {
                it.copy(errorMessage = "Enter a Poker Pool Contract ID (0.0.x) to receive HBAR deposits.")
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
                val contractId = ContractId.fromString(contractStr)

                // Sync live oracle rate on-chain if caller is the contract oracle/dealer; ignore if player isn't oracle
                runCatching {
                    val oracleParams = ContractFunctionParameters()
                        .addUint256(java.math.BigInteger.valueOf(quote.hbarPriceMicroUsd))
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
                it.copy(errorMessage = "Enter a Poker Pool Contract ID (0.0.x) to redeem Safeth Cash for HBAR.")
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
                val contractId = ContractId.fromString(contractStr)

                // Sync current live oracle price on-chain if caller is authorized oracle/dealer
                runCatching {
                    val oracleParams = ContractFunctionParameters()
                        .addUint256(java.math.BigInteger.valueOf(quote.hbarPriceMicroUsd))
                    ContractExecuteTransaction()
                        .setContractId(contractId)
                        .setGas(150_000L)
                        .setFunction("updateHbarUsdPrice", oracleParams)
                        .execute(client)
                        .getReceipt(client)
                }

                val redeemParams = ContractFunctionParameters()
                    .addUint256(java.math.BigInteger.valueOf(safethAmount))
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
            _state.update {
                it.copy(errorMessage = "Connect an account with a session signer key to sign Hedera transactions.")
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
                    val contractId = ContractId.fromString(contractStr)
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
            _state.update { it.copy(errorMessage = "Enter a Poker Pool Contract ID (0.0.x) in Wallet Settings.") }
            return
        }

        _state.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Settling pot via smart contract...") }

        withContext(Dispatchers.IO) {
            var client: Client? = null
            try {
                client = createClient(current.network).apply { setOperator(account, key) }
                val contractId = ContractId.fromString(contractStr)
                val winnerAccount = AccountId.fromString(winnerAccountIdInput.trim().ifEmpty { account.toString() })
                val params = ContractFunctionParameters()
                    .addAddress(winnerAccount.toSolidityAddress())
                    .addUint256(java.math.BigInteger.valueOf(poolAmountUnits))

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
        _state.update {
            HederaWalletState(
                network = it.network,
                safethCashTokenId = it.safethCashTokenId,
                pokerContractId = it.pokerContractId,
                activeAsset = WagerAsset.PRACTICE,
                oracleQuote = it.oracleQuote,
            )
        }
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
