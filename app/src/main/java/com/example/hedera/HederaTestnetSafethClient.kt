package com.example.hedera

import com.hedera.hashgraph.sdk.AccountBalanceQuery
import com.hedera.hashgraph.sdk.AccountId
import com.hedera.hashgraph.sdk.Client
import com.hedera.hashgraph.sdk.Hbar
import com.hedera.hashgraph.sdk.LedgerId
import com.hedera.hashgraph.sdk.PrivateKey
import com.hedera.hashgraph.sdk.TokenAssociateTransaction
import com.hedera.hashgraph.sdk.TokenCreateTransaction
import com.hedera.hashgraph.sdk.TokenId
import com.hedera.hashgraph.sdk.TokenInfoQuery
import com.hedera.hashgraph.sdk.TokenMintTransaction
import com.hedera.hashgraph.sdk.TokenSupplyType
import com.hedera.hashgraph.sdk.TokenType
import com.hedera.hashgraph.sdk.TransactionId
import com.hedera.hashgraph.sdk.TransferTransaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.time.Duration

data class SafethTokenMetadata(
    val tokenId: String,
    val name: String,
    val symbol: String,
    val decimals: Int,
    val totalSupply: Long,
    val treasuryAccountId: String?,
    val isDeleted: Boolean,
)

data class SafethTestnetAccountBalances(
    val accountId: String,
    val hbarBalance: String,
    val tinybars: Long,
    val safethTokenBalance: Long?,
    val safethCashBalance: Long?,
    val tokenBalances: Map<String, Long>,
)

data class SafethTestnetTxResult(
    val transactionId: String,
    val status: String,
    val tokenId: String? = null,
)

/**
 * Dedicated Hedera Testnet SDK client (`Client.forTestnet()`) for initializing a Hedera
 * Testnet connection and interacting with **Safeth Token** and **Safeth Cash** HTS assets
 * (querying token info/balances, creating Testnet mirror tokens, associating accounts,
 * minting, and transferring HTS tokens).
 *
 * Call [close] when finished if created outside a singleton lifecycle.
 */
class HederaTestnetSafethClient(
    operatorAccountIdInput: String? = null,
    operatorPrivateKeyInput: String? = null,
    initialSafethTokenId: String? = null,
    initialSafethCashTokenId: String? = null,
    private val requestTimeout: Duration = Duration.ofSeconds(15),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    clientFactory: () -> Client = { Client.forTestnet() },
) : Closeable {

    companion object {
        const val NETWORK_NAME = "testnet"
        const val CAIP2_CHAIN_ID = "hedera:testnet"
        const val EVM_CHAIN_ID = 296L
        const val REFERENCE_MAINNET_SAFETH_TOKEN_ID = "0.0.2015654"
        const val REFERENCE_MAINNET_SAFETH_CASH_ID = "0.0.1464649"
    }

    val client: Client = clientFactory().apply {
        setRequestTimeout(requestTimeout)
        setDefaultMaxTransactionFee(Hbar.from(5))
        setDefaultMaxQueryPayment(Hbar.from(2))
    }

    var operatorAccountId: AccountId? = null
        private set

    private var operatorPrivateKey: PrivateKey? = null

    var safethTokenId: TokenId? = initialSafethTokenId?.trim()?.takeIf { it.isNotEmpty() }?.let { TokenId.fromString(it) }
        private set

    var safethCashTokenId: TokenId? = initialSafethCashTokenId?.trim()?.takeIf { it.isNotEmpty() }?.let { TokenId.fromString(it) }
        private set

    var isClosed: Boolean = false
        private set

    val isOperatorConfigured: Boolean
        get() = operatorAccountId != null && operatorPrivateKey != null

    val ledgerId: LedgerId?
        get() = client.ledgerId

    init {
        val trimmedAccount = operatorAccountIdInput?.trim().orEmpty()
        val trimmedKey = operatorPrivateKeyInput?.trim().orEmpty()
        if (trimmedAccount.isNotEmpty() && trimmedKey.isNotEmpty()) {
            configureOperator(trimmedAccount, trimmedKey)
        }
    }

    /**
     * Attaches an operator account and DER/hex private key to the Testnet [client]
     * strictly in memory so Testnet transactions and paid queries can execute.
     */
    fun configureOperator(accountIdInput: String, privateKeyInput: String) {
        val accountId = AccountId.fromString(accountIdInput.trim())
        val privateKey = PrivateKey.fromString(privateKeyInput.trim())
        configureOperator(accountId, privateKey)
    }

    fun configureOperator(accountId: AccountId, privateKey: PrivateKey) {
        checkNotClosed()
        operatorAccountId = accountId
        operatorPrivateKey = privateKey
        client.setOperator(accountId, privateKey)
    }

    /**
     * Clears the in-memory operator credentials from this Testnet client instance.
     */
    fun clearOperator() {
        operatorAccountId = null
        operatorPrivateKey = null
    }

    /**
     * Sets the Hedera Testnet HTS token IDs for **Safeth Token** and **Safeth Cash**.
     */
    fun setTestnetSafethTokens(
        safethTokenIdInput: String? = null,
        safethCashTokenIdInput: String? = null,
    ) {
        if (safethTokenIdInput != null) {
            safethTokenId = safethTokenIdInput.trim().takeIf { it.isNotEmpty() }?.let { TokenId.fromString(it) }
        }
        if (safethCashTokenIdInput != null) {
            safethCashTokenId = safethCashTokenIdInput.trim().takeIf { it.isNotEmpty() }?.let { TokenId.fromString(it) }
        }
    }

    fun setTestnetSafethTokenIds(
        safethToken: TokenId? = this.safethTokenId,
        safethCashToken: TokenId? = this.safethCashTokenId,
    ) {
        safethTokenId = safethToken
        safethCashTokenId = safethCashToken
    }

    /**
     * Queries on-chain HTS token metadata from Hedera Testnet for [tokenId].
     */
    suspend fun fetchTokenInfo(tokenId: TokenId): SafethTokenMetadata = withContext(ioDispatcher) {
        checkNotClosed()
        val info = TokenInfoQuery()
            .setTokenId(tokenId)
            .execute(client)
        SafethTokenMetadata(
            tokenId = info.tokenId.toString(),
            name = info.name,
            symbol = info.symbol,
            decimals = info.decimals,
            totalSupply = info.totalSupply,
            treasuryAccountId = info.treasuryAccountId.toString(),
            isDeleted = info.isDeleted,
        )
    }

    /**
     * Queries HBAR and HTS token balances on Hedera Testnet for [accountIdInput], extracting
     * any configured [safethTokenId] and [safethCashTokenId] balances.
     */
    suspend fun fetchAccountSafethBalances(
        accountIdInput: String,
    ): SafethTestnetAccountBalances = withContext(ioDispatcher) {
        checkNotClosed()
        val targetAccount = AccountId.fromString(accountIdInput.trim())
        val balance = AccountBalanceQuery()
            .setAccountId(targetAccount)
            .execute(client)

        val allTokens = balance.tokens.entries.associate { (id, amount) ->
            id.toString() to amount
        }
        SafethTestnetAccountBalances(
            accountId = targetAccount.toString(),
            hbarBalance = balance.hbars.toString(),
            tinybars = balance.hbars.toTinybars(),
            safethTokenBalance = safethTokenId?.let { balance.tokens[it] ?: 0L },
            safethCashBalance = safethCashTokenId?.let { balance.tokens[it] ?: 0L },
            tokenBalances = allTokens,
        )
    }

    /**
     * Creates a fungible HTS Safeth token on Hedera Testnet using the configured operator
     * as treasury, admin, and supply key, and registers it on this client instance.
     */
    suspend fun createTestnetSafethToken(
        tokenName: String = "Safeth Cash",
        tokenSymbol: String = "SAFETH",
        decimals: Int = 2,
        initialSupplyUnits: Long = 1_000_000_00L,
        isSafethCash: Boolean = true,
    ): SafethTestnetTxResult = withContext(ioDispatcher) {
        val (operatorId, operatorKey) = requireOperator()
        val tx = TokenCreateTransaction()
            .setTokenName(tokenName)
            .setTokenSymbol(tokenSymbol)
            .setTokenType(TokenType.FUNGIBLE_COMMON)
            .setDecimals(decimals)
            .setInitialSupply(initialSupplyUnits)
            .setSupplyType(TokenSupplyType.INFINITE)
            .setTreasuryAccountId(operatorId)
            .setAdminKey(operatorKey.publicKey)
            .setSupplyKey(operatorKey.publicKey)
            .execute(client)
        val receipt = tx.getReceipt(client)
        val createdToken = receipt.tokenId
            ?: throw IllegalStateException("Testnet TokenCreateTransaction completed without a TokenId.")

        if (isSafethCash) {
            safethCashTokenId = createdToken
        } else {
            safethTokenId = createdToken
        }

        SafethTestnetTxResult(
            transactionId = tx.transactionId.toString(),
            status = receipt.status.toString(),
            tokenId = createdToken.toString(),
        )
    }

    /**
     * Builds an unsigned [TokenAssociateTransaction] for associating [accountId] with [tokenIds]
     * (defaults to the configured Testnet [safethTokenId] and [safethCashTokenId]).
     */
    fun buildAssociateTokensTransaction(
        accountId: AccountId,
        tokenIds: List<TokenId> = listOfNotNull(safethTokenId, safethCashTokenId),
    ): TokenAssociateTransaction {
        require(tokenIds.isNotEmpty()) {
            "Configure at least one Testnet Safeth Token ID before building association."
        }
        return TokenAssociateTransaction()
            .setAccountId(accountId)
            .setTokenIds(tokenIds)
            .setTransactionId(TransactionId.generate(accountId))
    }

    /**
     * Associates [accountId] with [tokenIds] on Hedera Testnet, signing with [accountKey]
     * (or the configured operator key when [accountKey] is omitted and matches [operatorAccountId]).
     */
    suspend fun associateSafethTokens(
        accountId: AccountId,
        accountKey: PrivateKey? = null,
        tokenIds: List<TokenId> = listOfNotNull(safethTokenId, safethCashTokenId),
    ): SafethTestnetTxResult = withContext(ioDispatcher) {
        requireOperator()
        val signingKey = accountKey
            ?: operatorPrivateKey.takeIf { operatorAccountId == accountId }
            ?: throw IllegalStateException("An account private key is required to sign TokenAssociateTransaction for $accountId.")

        val tx = buildAssociateTokensTransaction(accountId, tokenIds)
            .freezeWith(client)
            .sign(signingKey)
        val response = tx.execute(client)
        val receipt = response.getReceipt(client)
        SafethTestnetTxResult(
            transactionId = response.transactionId.toString(),
            status = receipt.status.toString(),
            tokenId = tokenIds.joinToString(",") { it.toString() },
        )
    }

    /**
     * Builds an HTS [TransferTransaction] transferring [rawUnits] of [tokenId] from [sender]
     * to [recipient] on Hedera Testnet.
     */
    fun buildTransferSafethTokenTransaction(
        tokenId: TokenId,
        sender: AccountId,
        recipient: AccountId,
        rawUnits: Long,
        memo: String = "Safeth Poker Testnet HTS Transfer",
    ): TransferTransaction {
        require(rawUnits > 0L) { "Transfer units must be positive." }
        return TransferTransaction()
            .addTokenTransfer(tokenId, sender, -rawUnits)
            .addTokenTransfer(tokenId, recipient, rawUnits)
            .setTransactionMemo(memo)
            .setTransactionId(TransactionId.generate(sender))
    }

    /**
     * Transfers [rawUnits] of the configured Testnet Safeth HTS [tokenId] from the operator
     * account to [recipientAccountId] on Hedera Testnet.
     */
    suspend fun transferSafethToken(
        tokenId: TokenId,
        recipientAccountId: String,
        rawUnits: Long,
        memo: String = "Safeth Poker Testnet HTS Transfer",
    ): SafethTestnetTxResult = withContext(ioDispatcher) {
        val (operatorId, _) = requireOperator()
        val recipient = AccountId.fromString(recipientAccountId.trim())
        val response = buildTransferSafethTokenTransaction(
            tokenId = tokenId,
            sender = operatorId,
            recipient = recipient,
            rawUnits = rawUnits,
            memo = memo,
        ).execute(client)
        val receipt = response.getReceipt(client)
        SafethTestnetTxResult(
            transactionId = response.transactionId.toString(),
            status = receipt.status.toString(),
            tokenId = tokenId.toString(),
        )
    }

    /**
     * Mints additional supply of a Testnet Safeth token ([tokenId]) using the operator's supply key.
     */
    suspend fun mintSafethToken(
        tokenId: TokenId,
        rawAmount: Long,
    ): SafethTestnetTxResult = withContext(ioDispatcher) {
        require(rawAmount > 0L) { "Mint amount must be positive." }
        requireOperator()
        val response = TokenMintTransaction()
            .setTokenId(tokenId)
            .setAmount(rawAmount)
            .execute(client)
        val receipt = response.getReceipt(client)
        SafethTestnetTxResult(
            transactionId = response.transactionId.toString(),
            status = receipt.status.toString(),
            tokenId = tokenId.toString(),
        )
    }

    private fun requireOperator(): Pair<AccountId, PrivateKey> {
        checkNotClosed()
        val account = operatorAccountId
        val key = operatorPrivateKey
        if (account == null || key == null) {
            throw IllegalStateException(
                "Hedera Testnet operator account ID and private key must be configured before executing transactions.",
            )
        }
        return account to key
    }

    private fun checkNotClosed() {
        check(!isClosed) { "HederaTestnetSafethClient has already been closed." }
    }

    override fun close() {
        if (!isClosed) {
            isClosed = true
            clearOperator()
            runCatching { client.close() }
        }
    }
}
