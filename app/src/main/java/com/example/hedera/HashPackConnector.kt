package com.example.hedera

import com.hedera.hashgraph.sdk.AccountId
import com.hedera.hashgraph.sdk.Client
import com.hedera.hashgraph.sdk.ContractExecuteTransaction
import com.hedera.hashgraph.sdk.ContractFunctionParameters
import com.hedera.hashgraph.sdk.ContractId
import com.hedera.hashgraph.sdk.Hbar
import com.hedera.hashgraph.sdk.PrivateKey
import com.hedera.hashgraph.sdk.Transaction
import com.hedera.hashgraph.sdk.TransactionId
import com.hedera.hashgraph.sdk.TransferTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.math.BigInteger
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.time.Duration
import java.util.Base64
import java.util.concurrent.atomic.AtomicLong

data class HashPackPairingSession(
    val topic: String,
    val symKey: String,
    val network: HederaNetwork,
    val pairingUri: String,
    val deepLinkUrl: String,
    val nativeDeepLinkUrl: String,
    val caip2Hedera: String,
    val caip2Evm: String,
    val evmChainId: Long,
    val methods: List<String>,
    val dAppMetadataJson: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

data class HashPackCallbackPayload(
    val network: HederaNetwork,
    val accountOrEvmAddress: String?,
    val transactionId: String?,
    val pairingTopic: String?,
    val error: String?,
)

data class WalletConnectSignRequest(
    val requestId: Long,
    val network: HederaNetwork,
    val hederaMethod: String,
    val hederaTxBytesBase64: String,
    val web3Method: String,
    val web3ChainIdHex: String,
    val web3ToEvmAddress: String,
    val web3ValueWeibarsHex: String,
    val web3CalldataHex: String,
    val walletConnectRequestJson: String,
    val hashPackDeepLinkUrl: String,
    val eip681Web3Uri: String,
)

sealed class HashPackTransactionResult {
    data class ExecutedOnChain(
        val transactionId: String,
        val receiptStatus: String,
        val evmAddress: String? = null,
    ) : HashPackTransactionResult()

    data class AwaitingWalletConnectSignature(
        val signRequest: WalletConnectSignRequest,
    ) : HashPackTransactionResult()
}

data class GeneratedDepositAddressResult(
    val depositAddress: HbarDepositAddress,
    val ephemeralPrivateKey: PrivateKey?,
)

data class HbarDepositSignBundle(
    val session: HashPackPairingSession,
    val depositAddress: HbarDepositAddress,
    val signRequest: WalletConnectSignRequest,
    val ephemeralPrivateKey: PrivateKey?,
)

/**
 * Handles WalletConnect v2 pairing, HIP-820 + Web3 EVM transaction signing payloads,
 * HashPack deep-link callbacks, and cryptographically secure HBAR deposit address generation.
 */
class HashPackConnector(
    private val defaultCallbackUri: String = DEFAULT_DAPP_CALLBACK_URI,
    private val dAppName: String = "Safeth Poker",
    private val dAppDescription: String = "Hedera Texas Hold'em & 1c Pegged Safeth Cash Pool",
    private val dAppUrl: String = "https://safethpoker.app",
) {
    companion object {
        const val DEFAULT_DAPP_CALLBACK_URI = "safethpoker://hashpack/callback"
        private const val WEIBARS_PER_TINYBAR = 10_000_000_000L
        private val DEFAULT_NODE_ACCOUNT_ID = AccountId.fromString("0.0.3")

        val SUPPORTED_METHODS = listOf(
            "hedera_getNodeAddresses",
            "hedera_executeTransaction",
            "hedera_signMessage",
            "hedera_signAndExecuteTransaction",
            "hedera_signTransaction",
            "eth_sendTransaction",
            "personal_sign",
            "eth_signTypedData_v4",
            "wallet_switchEthereumChain",
        )
    }

    private val secureRandom = SecureRandom()
    private val requestIdCounter = AtomicLong(1L)

    private val _sessionFlow = MutableStateFlow<HashPackPairingSession?>(null)
    val sessionFlow: StateFlow<HashPackPairingSession?> = _sessionFlow.asStateFlow()

    private val _pendingSignRequestFlow = MutableStateFlow<WalletConnectSignRequest?>(null)
    val pendingSignRequestFlow: StateFlow<WalletConnectSignRequest?> = _pendingSignRequestFlow.asStateFlow()

    var activeSession: HashPackPairingSession? = null
        private set

    /**
     * Initiates (or refreshes) the Hedera WalletConnect v2 session for HashPack & Web3 EVM wallets,
     * publishing the active session to [sessionFlow].
     */
    fun initiateWalletConnectSession(
        network: HederaNetwork = HederaNetwork.TESTNET,
        callbackUri: String = defaultCallbackUri,
    ): HashPackPairingSession {
        val topic = ByteArray(32).also { secureRandom.nextBytes(it) }.toHexString()
        val symKey = ByteArray(32).also { secureRandom.nextBytes(it) }.toHexString()
        val chains = "${network.caip2Hedera},${network.caip2Evm}"
        val methodsJoined = SUPPORTED_METHODS.joinToString(",")
        val encodedRedirect = urlEncode(callbackUri)
        val pairingUri =
            "wc:$topic@2?relay-protocol=irn&symKey=$symKey&methods=$methodsJoined&chains=$chains&chain=${network.caip2Hedera}"
        val deepLinkUrl = "https://link.hashpack.app/wc?uri=${urlEncode(pairingUri)}&redirect=$encodedRedirect"
        val nativeDeepLinkUrl = "hashpack://wc?uri=${urlEncode(pairingUri)}&redirect=$encodedRedirect"

        val metadataJson = buildString {
            append('{')
            append("\"name\":\"${escapeJson(dAppName)}\",")
            append("\"description\":\"${escapeJson(dAppDescription)}\",")
            append("\"url\":\"${escapeJson(dAppUrl)}\",")
            append("\"redirect\":{\"native\":\"${escapeJson(callbackUri)}\"},")
            append("\"namespaces\":{\"hedera\":\"${network.caip2Hedera}\",\"eip155\":\"${network.caip2Evm}\"}")
            append('}')
        }

        return HashPackPairingSession(
            topic = topic,
            symKey = symKey,
            network = network,
            pairingUri = pairingUri,
            deepLinkUrl = deepLinkUrl,
            nativeDeepLinkUrl = nativeDeepLinkUrl,
            caip2Hedera = network.caip2Hedera,
            caip2Evm = network.caip2Evm,
            evmChainId = network.evmChainId,
            methods = SUPPORTED_METHODS,
            dAppMetadataJson = metadataJson,
        ).also { session ->
            activeSession = session
            _sessionFlow.value = session
        }
    }

    fun createPairingSession(
        network: HederaNetwork,
        callbackUri: String = defaultCallbackUri,
    ): HashPackPairingSession = initiateWalletConnectSession(network, callbackUri)

    fun parseCallbackUri(
        rawUri: String,
        fallbackNetwork: HederaNetwork = HederaNetwork.TESTNET,
    ): HashPackCallbackPayload? {
        val params = parseQueryParameters(rawUri)
        val isAppScheme = rawUri.startsWith("safethpoker://", ignoreCase = true)
        if (params.isEmpty() && !isAppScheme) {
            return null
        }

        val networkParam = params["network"]?.lowercase()
        val chainIdParam = params["chainId"]?.toLongOrNull()
            ?: params["chain"]?.substringAfter(":")?.toLongOrNull()
        val resolvedNetwork = when {
            networkParam == "mainnet" || chainIdParam == HederaNetwork.MAINNET.evmChainId -> HederaNetwork.MAINNET
            networkParam == "testnet" || chainIdParam == HederaNetwork.TESTNET.evmChainId -> HederaNetwork.TESTNET
            else -> fallbackNetwork
        }

        val accountOrEvm = params["accountId"]
            ?: params["account"]
            ?: params["evmAddress"]
            ?: params["address"]

        return HashPackCallbackPayload(
            network = resolvedNetwork,
            accountOrEvmAddress = accountOrEvm,
            transactionId = params["transactionId"] ?: params["txId"] ?: params["txHash"],
            pairingTopic = params["topic"],
            error = params["error"],
        )
    }

    /**
     * Generates a cryptographically secure HIP-32 ECDSA HBAR & Web3 EVM deposit address
     * (or uses the SafethPokerPool contract address when `poolContractId` is provided)
     * plus HashPack and EIP-681 payment URIs.
     */
    fun generateSecureDepositAddress(
        network: HederaNetwork,
        requestedHbarAmount: Double = 5.0,
        oracleQuote: HbarOracleQuote? = null,
        poolContractId: ContractId? = null,
    ): GeneratedDepositAddressResult {
        val safeHbar = requestedHbarAmount.takeIf { it > 0.0 && !it.isNaN() && !it.isInfinite() } ?: 5.0
        val memoSuffix = ByteArray(4).also { secureRandom.nextBytes(it) }.toHexString().uppercase()
        val depositMemo = "SAFETH-DEP-$memoSuffix"

        val hederaAccountId: String
        val evmAddress: String
        val isPoolContract: Boolean
        val ephemeralKey: PrivateKey?

        if (poolContractId != null) {
            hederaAccountId = poolContractId.toString()
            evmAddress = "0x${poolContractId.toEvmAddress().removePrefix("0x").lowercase()}"
            isPoolContract = true
            ephemeralKey = null
        } else {
            val depositKey = PrivateKey.generateECDSA()
            ephemeralKey = depositKey
            val evmRaw = depositKey.publicKey.toEvmAddress().toString().removePrefix("0x").lowercase()
            evmAddress = "0x$evmRaw"
            hederaAccountId = AccountId.fromEvmAddress(evmRaw, 0L, 0L).toString()
            isPoolContract = false
        }

        val tinybars = HederaPriceOracle.hbarToTinybars(safeHbar)
        val estimatedSafeth = oracleQuote?.let { quote ->
            HederaPriceOracle.convertTinybarsToSafethCash(tinybars, quote.hbarPriceMicroUsd)
        } ?: 0L
        val weibars = BigInteger.valueOf(tinybars).multiply(BigInteger.valueOf(WEIBARS_PER_TINYBAR))
        val hbarParam = formatHbarParam(safeHbar)

        val hederaPayUri =
            "${network.caip2Hedera}/transfer?to=${urlEncode(hederaAccountId)}&amount=$hbarParam&memo=${urlEncode(depositMemo)}"
        val hashPackPayUrl =
            "https://link.hashpack.app/transfer?to=${urlEncode(hederaAccountId)}&amount=$hbarParam&memo=${urlEncode(depositMemo)}&network=${network.name.lowercase()}"
        val eip681Web3Uri = "ethereum:$evmAddress@${network.evmChainId}?value=$weibars"

        val deposit = HbarDepositAddress(
            hederaAccountId = hederaAccountId,
            evmAddress = evmAddress,
            depositMemo = depositMemo,
            network = network,
            evmChainId = network.evmChainId,
            requestedHbarAmount = safeHbar,
            estimatedSafethCash = estimatedSafeth,
            hederaPayUri = hederaPayUri,
            hashPackPayUrl = hashPackPayUrl,
            eip681Web3Uri = eip681Web3Uri,
            receivedTinybars = 0L,
            isFunded = false,
            isPoolContractAddress = isPoolContract,
        )

        return GeneratedDepositAddressResult(
            depositAddress = deposit,
            ephemeralPrivateKey = ephemeralKey,
        )
    }

    /**
     * Initiates a WalletConnect session (if needed for [network]) and prepares a transaction signing
     * request (`hedera_signAndExecuteTransaction` + Web3 `eth_sendTransaction`) for an HBAR deposit
     * during gameplay (table buy-in, in-game top-up, or rebuy).
     */
    fun requestHbarDepositSignature(
        network: HederaNetwork,
        payerAccount: AccountId?,
        requestedHbarAmount: Double,
        oracleQuote: HbarOracleQuote? = null,
        poolContractId: ContractId? = null,
        existingDepositAddress: HbarDepositAddress? = null,
    ): HbarDepositSignBundle {
        val session = activeSession?.takeIf { it.network == network }
            ?: initiateWalletConnectSession(network)

        val safeHbar = requestedHbarAmount.takeIf { it > 0.0 && !it.isNaN() && !it.isInfinite() } ?: 5.0
        val tinybars = HederaPriceOracle.hbarToTinybars(safeHbar)

        val depositResult = if (existingDepositAddress != null && existingDepositAddress.network == network) {
            GeneratedDepositAddressResult(
                depositAddress = existingDepositAddress.copy(
                    requestedHbarAmount = safeHbar,
                    estimatedSafethCash = oracleQuote?.let {
                        HederaPriceOracle.convertTinybarsToSafethCash(tinybars, it.hbarPriceMicroUsd)
                    } ?: existingDepositAddress.estimatedSafethCash,
                ),
                ephemeralPrivateKey = null,
            )
        } else {
            generateSecureDepositAddress(
                network = network,
                requestedHbarAmount = safeHbar,
                oracleQuote = oracleQuote,
                poolContractId = poolContractId,
            )
        }

        val deposit = depositResult.depositAddress
        val signRequest = if (poolContractId != null) {
            buildContractDepositSigningRequest(
                network = network,
                payerAccount = payerAccount,
                contractId = poolContractId,
                tinybars = tinybars,
            )
        } else {
            buildHbarTransferSigningRequest(
                network = network,
                payerAccount = payerAccount,
                destinationAccount = AccountId.fromString(deposit.hederaAccountId),
                destinationEvmAddress = deposit.evmAddress,
                tinybars = tinybars,
                memo = deposit.depositMemo,
            )
        }

        _pendingSignRequestFlow.value = signRequest
        return HbarDepositSignBundle(
            session = session,
            depositAddress = deposit,
            signRequest = signRequest,
            ephemeralPrivateKey = depositResult.ephemeralPrivateKey,
        )
    }

    fun clearPendingSignRequest() {
        _pendingSignRequestFlow.value = null
    }

    /**
     * Builds a WalletConnect v2 + Web3 EVM signing request for depositing HBAR to a generated
     * deposit address (HIP-32 Hedera ID & 0x EVM address).
     */
    fun buildHbarTransferSigningRequest(
        network: HederaNetwork,
        payerAccount: AccountId?,
        destinationAccount: AccountId,
        destinationEvmAddress: String,
        tinybars: Long,
        memo: String,
    ): WalletConnectSignRequest {
        val hbarAmount = Hbar.fromTinybars(tinybars)
        val transferTx = TransferTransaction()
            .addHbarTransfer(payerAccount ?: DEFAULT_NODE_ACCOUNT_ID, hbarAmount.negated())
            .addHbarTransfer(destinationAccount, hbarAmount)
            .setTransactionMemo(memo)

        val weibars = BigInteger.valueOf(tinybars).multiply(BigInteger.valueOf(WEIBARS_PER_TINYBAR))
        val hbarParam = formatHbarParam(HederaPriceOracle.tinybarsToHbar(tinybars))
        val hashPackUrl =
            "https://link.hashpack.app/transfer?to=${urlEncode(destinationAccount.toString())}&amount=$hbarParam&memo=${urlEncode(memo)}&network=${network.name.lowercase()}"
        val eip681 = "ethereum:${normalizeEvmAddress(destinationEvmAddress)}@${network.evmChainId}?value=$weibars"

        return createSignRequest(
            network = network,
            transaction = transferTx,
            payerAccount = payerAccount,
            hederaMethod = "hedera_signAndExecuteTransaction",
            web3ToEvmAddress = normalizeEvmAddress(destinationEvmAddress),
            web3ValueWeibars = weibars,
            web3CalldataHex = "0x",
            hashPackDeepLinkUrl = hashPackUrl,
            eip681Web3Uri = eip681,
        ).also { _pendingSignRequestFlow.value = it }
    }

    /**
     * Builds a WalletConnect v2 + Web3 EVM signing request for `SafethPokerPool.depositHbarAndConvertToSafeth()`.
     */
    fun buildContractDepositSigningRequest(
        network: HederaNetwork,
        payerAccount: AccountId?,
        contractId: ContractId,
        tinybars: Long,
    ): WalletConnectSignRequest {
        val contractEvm = "0x${contractId.toEvmAddress().removePrefix("0x").lowercase()}"
        val tx = ContractExecuteTransaction()
            .setContractId(contractId)
            .setGas(450_000L)
            .setPayableAmount(Hbar.fromTinybars(tinybars))
            .setFunction("depositHbarAndConvertToSafeth")

        val weibars = BigInteger.valueOf(tinybars).multiply(BigInteger.valueOf(WEIBARS_PER_TINYBAR))
        val calldata = encodeEvmCalldata("depositHbarAndConvertToSafeth()")
        val eip681 = "ethereum:$contractEvm@${network.evmChainId}?value=$weibars"
        val sessionDeepLink = activeSession?.deepLinkUrl
            ?: createPairingSession(network).deepLinkUrl

        return createSignRequest(
            network = network,
            transaction = tx,
            payerAccount = payerAccount,
            hederaMethod = "hedera_signAndExecuteTransaction",
            web3ToEvmAddress = contractEvm,
            web3ValueWeibars = weibars,
            web3CalldataHex = calldata,
            hashPackDeepLinkUrl = sessionDeepLink,
            eip681Web3Uri = eip681,
        )
    }

    /**
     * Builds a WalletConnect v2 + Web3 EVM signing request for `SafethPokerPool.redeemSafethCashForHbar(uint256)`.
     */
    fun buildRedeemSafethSigningRequest(
        network: HederaNetwork,
        payerAccount: AccountId?,
        contractId: ContractId,
        safethUnits: Long,
    ): WalletConnectSignRequest {
        val contractEvm = "0x${contractId.toEvmAddress().removePrefix("0x").lowercase()}"
        val params = ContractFunctionParameters().addUint256(BigInteger.valueOf(safethUnits))
        val tx = ContractExecuteTransaction()
            .setContractId(contractId)
            .setGas(450_000L)
            .setFunction("redeemSafethCashForHbar", params)

        val uint256Arg = encodeUint256Hex(BigInteger.valueOf(safethUnits))
        val calldata = encodeEvmCalldata("redeemSafethCashForHbar(uint256)", uint256Arg)
        val sessionDeepLink = activeSession?.deepLinkUrl
            ?: createPairingSession(network).deepLinkUrl

        return createSignRequest(
            network = network,
            transaction = tx,
            payerAccount = payerAccount,
            hederaMethod = "hedera_signAndExecuteTransaction",
            web3ToEvmAddress = contractEvm,
            web3ValueWeibars = BigInteger.ZERO,
            web3CalldataHex = calldata,
            hashPackDeepLinkUrl = sessionDeepLink,
            eip681Web3Uri = "ethereum:$contractEvm@${network.evmChainId}?value=0",
        )
    }

    /**
     * Builds a WalletConnect v2 + Web3 EVM signing request for `SafethPokerPool.placeMicroBet(uint64,string)`.
     */
    fun buildMicroBetSigningRequest(
        network: HederaNetwork,
        payerAccount: AccountId?,
        contractId: ContractId,
        amountUnits: Long,
        asset: WagerAsset,
    ): WalletConnectSignRequest {
        val contractEvm = "0x${contractId.toEvmAddress().removePrefix("0x").lowercase()}"
        val params = ContractFunctionParameters()
            .addUint64(amountUnits)
            .addString(asset.symbol)
        val tx = ContractExecuteTransaction()
            .setContractId(contractId)
            .setGas(300_000L)
            .setFunction("placeMicroBet", params)
        val weibars = if (asset == WagerAsset.HBAR) {
            tx.setPayableAmount(Hbar.fromTinybars(amountUnits))
            BigInteger.valueOf(amountUnits).multiply(BigInteger.valueOf(WEIBARS_PER_TINYBAR))
        } else {
            BigInteger.ZERO
        }

        val calldata = encodePlaceMicroBetCalldata(amountUnits, asset.symbol)
        val sessionDeepLink = activeSession?.deepLinkUrl
            ?: createPairingSession(network).deepLinkUrl

        return createSignRequest(
            network = network,
            transaction = tx,
            payerAccount = payerAccount,
            hederaMethod = "hedera_signAndExecuteTransaction",
            web3ToEvmAddress = contractEvm,
            web3ValueWeibars = weibars,
            web3CalldataHex = calldata,
            hashPackDeepLinkUrl = sessionDeepLink,
            eip681Web3Uri = "ethereum:$contractEvm@${network.evmChainId}?value=$weibars",
        )
    }

    /**
     * Executes the transaction on-chain when a local session signer (`sessionAccount` + `sessionKey`)
     * is active, or prepares a WalletConnect v2 + Web3 EVM approval payload (`AwaitingWalletConnectSignature`)
     * when the user prefers external HashPack signing without entering a private key.
     */
    suspend fun signAndExecuteOrPrepareWalletConnect(
        network: HederaNetwork,
        transaction: Transaction<*>,
        sessionAccount: AccountId?,
        sessionKey: PrivateKey?,
        web3ToEvmAddress: String,
        web3ValueWeibars: BigInteger = BigInteger.ZERO,
        web3CalldataHex: String = "0x",
        eip681Uri: String = "ethereum:${normalizeEvmAddress(web3ToEvmAddress)}@${network.evmChainId}?value=$web3ValueWeibars",
    ): HashPackTransactionResult {
        if (sessionAccount != null && sessionKey != null) {
            return withContext(Dispatchers.IO) {
                var client: Client? = null
                try {
                    client = createClient(network).apply { setOperator(sessionAccount, sessionKey) }
                    val response = transaction.execute(client)
                    val receipt = response.getReceipt(client)
                    HashPackTransactionResult.ExecutedOnChain(
                        transactionId = response.transactionId.toString(),
                        receiptStatus = receipt.status.toString(),
                        evmAddress = normalizeEvmAddress(web3ToEvmAddress),
                    )
                } finally {
                    runCatching { client?.close() }
                }
            }
        }

        val deepLink = activeSession?.deepLinkUrl ?: createPairingSession(network).deepLinkUrl
        val signRequest = createSignRequest(
            network = network,
            transaction = transaction,
            payerAccount = sessionAccount,
            hederaMethod = "hedera_signAndExecuteTransaction",
            web3ToEvmAddress = normalizeEvmAddress(web3ToEvmAddress),
            web3ValueWeibars = web3ValueWeibars,
            web3CalldataHex = web3CalldataHex,
            hashPackDeepLinkUrl = deepLink,
            eip681Web3Uri = eip681Uri,
        )
        return HashPackTransactionResult.AwaitingWalletConnectSignature(signRequest)
    }

    /**
     * Computes Solidity Keccak-256 4-byte function selector + hex-encoded ABI arguments.
     */
    fun encodeEvmCalldata(functionSignature: String, encodedArgsHex: String = ""): String {
        val hash = keccak256(functionSignature.toByteArray(StandardCharsets.UTF_8))
        val selectorHex = hash.take(4).joinToString("") { "%02x".format(it) }
        val cleanArgs = encodedArgsHex.removePrefix("0x").lowercase()
        return "0x$selectorHex$cleanArgs"
    }

    private fun encodePlaceMicroBetCalldata(amountUnits: Long, assetSymbol: String): String {
        val arg0 = encodeUint256Hex(BigInteger.valueOf(amountUnits))
        val arg1Offset = encodeUint256Hex(BigInteger.valueOf(64L))
        val symbolBytes = assetSymbol.toByteArray(StandardCharsets.UTF_8)
        val arg1Len = encodeUint256Hex(BigInteger.valueOf(symbolBytes.size.toLong()))
        val paddedLen = ((symbolBytes.size + 31) / 32).coerceAtLeast(1) * 32
        val paddedBytes = ByteArray(paddedLen)
        symbolBytes.copyInto(paddedBytes)
        val arg1Data = paddedBytes.toHexString()
        return encodeEvmCalldata("placeMicroBet(uint64,string)", arg0 + arg1Offset + arg1Len + arg1Data)
    }

    private fun encodeUint256Hex(value: BigInteger): String {
        return value.toString(16).padStart(64, '0').takeLast(64)
    }

    private fun createSignRequest(
        network: HederaNetwork,
        transaction: Transaction<*>,
        payerAccount: AccountId?,
        hederaMethod: String,
        web3ToEvmAddress: String,
        web3ValueWeibars: BigInteger,
        web3CalldataHex: String,
        hashPackDeepLinkUrl: String,
        eip681Web3Uri: String,
    ): WalletConnectSignRequest {
        val requestId = requestIdCounter.getAndIncrement()
        val txBytesBase64 = serializeTransactionToBase64(network, transaction, payerAccount)
        val chainIdHex = "0x${network.evmChainId.toString(16)}"
        val valueHex = if (web3ValueWeibars <= BigInteger.ZERO) {
            "0x0"
        } else {
            "0x${web3ValueWeibars.toString(16)}"
        }
        val cleanEvmTo = normalizeEvmAddress(web3ToEvmAddress)
        val cleanCalldata = if (web3CalldataHex.startsWith("0x")) {
            web3CalldataHex.lowercase()
        } else {
            "0x${web3CalldataHex.lowercase()}"
        }

        val wcJson = buildString {
            append('{')
            append("\"id\":$requestId,")
            append("\"jsonrpc\":\"2.0\",")
            append("\"method\":\"$hederaMethod\",")
            append("\"params\":{")
            append("\"signerAccountId\":\"${network.caip2Hedera}:${payerAccount ?: DEFAULT_NODE_ACCOUNT_ID}\",")
            append("\"transactionList\":\"$txBytesBase64\",")
            append("\"web3Fallback\":{")
            append("\"method\":\"eth_sendTransaction\",")
            append("\"chainId\":\"$chainIdHex\",")
            append("\"params\":[{\"to\":\"$cleanEvmTo\",\"value\":\"$valueHex\",\"data\":\"$cleanCalldata\"}]")
            append('}')
            append("}}")
        }

        return WalletConnectSignRequest(
            requestId = requestId,
            network = network,
            hederaMethod = hederaMethod,
            hederaTxBytesBase64 = txBytesBase64,
            web3Method = "eth_sendTransaction",
            web3ChainIdHex = chainIdHex,
            web3ToEvmAddress = cleanEvmTo,
            web3ValueWeibarsHex = valueHex,
            web3CalldataHex = cleanCalldata,
            walletConnectRequestJson = wcJson,
            hashPackDeepLinkUrl = hashPackDeepLinkUrl,
            eip681Web3Uri = eip681Web3Uri,
        )
    }

    private fun serializeTransactionToBase64(
        network: HederaNetwork,
        transaction: Transaction<*>,
        payerAccount: AccountId?,
    ): String {
        var client: Client? = null
        return try {
            client = createClient(network)
            transaction.setNodeAccountIds(listOf(DEFAULT_NODE_ACCOUNT_ID))
            transaction.setTransactionId(TransactionId.generate(payerAccount ?: DEFAULT_NODE_ACCOUNT_ID))
            transaction.freezeWith(client)
            Base64.getEncoder().encodeToString(transaction.toBytes())
        } finally {
            runCatching { client?.close() }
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

    private fun normalizeEvmAddress(raw: String): String {
        val hex = raw.removePrefix("0x").lowercase()
        return "0x$hex"
    }

    private fun formatHbarParam(amount: Double): String {
        return "%.4f".format(amount).trimEnd('0').trimEnd('.')
    }

    private fun parseQueryParameters(rawUri: String): Map<String, String> {
        val query = runCatching { URI(rawUri).rawQuery }.getOrNull()
            ?: rawUri.substringAfter("?", missingDelimiterValue = "")
        if (query.isBlank()) return emptyMap()
        return query.split("&")
            .mapNotNull { pair ->
                val parts = pair.split("=", limit = 2)
                val key = URLDecoder.decode(parts[0], StandardCharsets.UTF_8.name())
                if (key.isBlank()) return@mapNotNull null
                val value = if (parts.size > 1) {
                    URLDecoder.decode(parts[1], StandardCharsets.UTF_8.name())
                } else {
                    ""
                }
                key to value
            }
            .toMap()
    }

    private fun urlEncode(value: String): String {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    }

    private fun escapeJson(value: String): String {
        return value.replace("\\", "\\\\").replace("\"", "\\\"")
    }

    private fun ByteArray.toHexString(): String {
        return joinToString("") { "%02x".format(it) }
    }

    private fun keccak256(input: ByteArray): ByteArray {
        val rateBytes = 136 // 1088 bits for Keccak-256
        val padLen = rateBytes - (input.size % rateBytes)
        val padded = ByteArray(input.size + padLen)
        input.copyInto(padded)
        padded[input.size] = padded[input.size].toInt().xor(0x01).toByte()
        padded[padded.lastIndex] = padded[padded.lastIndex].toInt().xor(0x80).toByte()

        val state = LongArray(25)
        var offset = 0
        while (offset < padded.size) {
            for (i in 0 until rateBytes / 8) {
                val base = offset + i * 8
                var lane = 0L
                for (b in 0 until 8) {
                    lane = lane or ((padded[base + b].toLong() and 0xFFL) shl (8 * b))
                }
                state[i] = state[i] xor lane
            }
            keccakF1600(state)
            offset += rateBytes
        }

        val out = ByteArray(32)
        for (i in 0 until 4) {
            val lane = state[i]
            for (b in 0 until 8) {
                out[i * 8 + b] = ((lane ushr (8 * b)) and 0xFFL).toByte()
            }
        }
        return out
    }

    private fun keccakF1600(state: LongArray) {
        val rc = longArrayOf(
            0x0000000000000001UL.toLong(),
            0x0000000000008082UL.toLong(),
            0x800000000000808AUL.toLong(),
            0x8000000080008000UL.toLong(),
            0x000000000000808BUL.toLong(),
            0x0000000080000001UL.toLong(),
            0x8000000080008081UL.toLong(),
            0x8000000000008009UL.toLong(),
            0x000000000000008AUL.toLong(),
            0x0000000000000088UL.toLong(),
            0x0000000080008009UL.toLong(),
            0x000000008000000AUL.toLong(),
            0x000000008000808BUL.toLong(),
            0x800000000000008BUL.toLong(),
            0x8000000000008089UL.toLong(),
            0x8000000000008003UL.toLong(),
            0x8000000000008002UL.toLong(),
            0x8000000000000080UL.toLong(),
            0x000000000000800AUL.toLong(),
            0x800000008000000AUL.toLong(),
            0x8000000080008081UL.toLong(),
            0x8000000000008080UL.toLong(),
            0x0000000080000001UL.toLong(),
            0x8000000080008008UL.toLong(),
        )
        val rot = intArrayOf(
            0, 1, 62, 28, 27,
            36, 44, 6, 55, 20,
            3, 10, 43, 25, 39,
            41, 45, 15, 21, 8,
            18, 2, 61, 56, 14,
        )
        val c = LongArray(5)
        val d = LongArray(5)
        val b = LongArray(25)

        for (round in 0 until 24) {
            for (x in 0 until 5) {
                c[x] = state[x] xor state[x + 5] xor state[x + 10] xor state[x + 15] xor state[x + 20]
            }
            for (x in 0 until 5) {
                d[x] = c[(x + 4) % 5] xor java.lang.Long.rotateLeft(c[(x + 1) % 5], 1)
            }
            for (y in 0 until 5) {
                for (x in 0 until 5) {
                    state[x + 5 * y] = state[x + 5 * y] xor d[x]
                }
            }
            for (y in 0 until 5) {
                for (x in 0 until 5) {
                    val idx = x + 5 * y
                    val newX = y
                    val newY = (2 * x + 3 * y) % 5
                    b[newX + 5 * newY] = java.lang.Long.rotateLeft(state[idx], rot[idx])
                }
            }
            for (y in 0 until 5) {
                for (x in 0 until 5) {
                    val idx = x + 5 * y
                    state[idx] = b[idx] xor (b[(x + 1) % 5 + 5 * y].inv() and b[(x + 2) % 5 + 5 * y])
                }
            }
            state[0] = state[0] xor rc[round]
        }
    }
}
