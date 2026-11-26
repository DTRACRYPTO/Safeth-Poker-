package com.example.hedera

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HederaWalletManagerTest {

    private fun createStubOracle(usdPrice: () -> Double): HederaPriceOracle {
        val stubCoinGeckoApi = object : CoinGeckoMarketApi {
            override suspend fun getHbarUsdPrice(
                ids: String,
                vsCurrencies: String,
                includeLastUpdatedAt: Boolean,
            ): CoinGeckoSimplePriceResponse {
                return CoinGeckoSimplePriceResponse(
                    hederaHashgraph = CoinGeckoAssetQuote(usd = usdPrice()),
                )
            }
        }
        return HederaPriceOracle(coinGeckoApi = stubCoinGeckoApi)
    }

    @Test
    fun `auto initialization pairs HashPack dApp with dual Hedera and Web3 EVM namespaces`() {
        val manager = HederaWalletManager()
        val state = manager.state.value

        assertTrue(state.autoPairHashPackEnabled)
        assertEquals(HederaNetwork.TESTNET, state.network)
        val pairingUri = state.hashPackPairingUri
        assertNotNull(pairingUri)
        assertTrue(pairingUri!!.startsWith("wc:"))
        assertTrue(pairingUri.contains("@2?"))
        assertTrue(pairingUri.contains("chain=hedera:testnet"))
        assertTrue(pairingUri.contains("chains=hedera:testnet,eip155:296"))
        assertTrue(pairingUri.contains("hedera_signAndExecuteTransaction"))
        assertTrue(pairingUri.contains("eth_sendTransaction"))

        val deepLink = state.hashPackDeepLinkUrl
        assertNotNull(deepLink)
        assertTrue(deepLink!!.startsWith("https://link.hashpack.app/wc?uri="))
        assertTrue(deepLink.contains("redirect="))

        assertTrue(state.web3NamespaceSummary.contains("hedera:testnet"))
        assertTrue(state.web3NamespaceSummary.contains("eip155:296"))
        assertNotNull(state.activeDepositAddress)
    }

    @Test
    fun `generateHashPackPairingUri produces valid walletconnect v2 uri`() {
        val manager = HederaWalletManager()
        val testnetUri = manager.generateHashPackPairingUri(HederaNetwork.TESTNET)
        assertTrue(testnetUri.startsWith("wc:"))
        assertTrue(testnetUri.contains("@2?"))
        assertTrue(testnetUri.contains("chain=hedera:testnet"))
        assertTrue(manager.state.value.hashPackPairingUri == testnetUri)

        val mainnetUri = manager.generateHashPackPairingUri(HederaNetwork.MAINNET)
        assertTrue(mainnetUri.contains("chain=hedera:mainnet"))
        assertTrue(mainnetUri.contains("chains=hedera:mainnet,eip155:295"))
    }

    @Test
    fun `selectNetwork switches Web3 EVM chain ID and regenerates deposit address`() {
        val manager = HederaWalletManager()
        val initialDeposit = manager.state.value.activeDepositAddress!!
        assertEquals(296L, initialDeposit.evmChainId)

        manager.selectNetwork(HederaNetwork.MAINNET)
        val state = manager.state.value

        assertEquals(HederaNetwork.MAINNET, state.network)
        assertTrue(state.hashPackPairingUri!!.contains("chain=hedera:mainnet"))
        assertTrue(state.hashPackPairingUri.orEmpty().contains("chains=hedera:mainnet,eip155:295"))
        assertTrue(state.web3NamespaceSummary.contains("eip155:295"))
        val updatedDeposit = state.activeDepositAddress!!
        assertEquals(HederaNetwork.MAINNET, updatedDeposit.network)
        assertEquals(295L, updatedDeposit.evmChainId)
        assertTrue(updatedDeposit.eip681Web3Uri.contains("@295?value="))
        assertNotEquals(initialDeposit.evmAddress, updatedDeposit.evmAddress)
    }

    @Test
    fun `generateHbarDepositAddress creates valid HIP-32 Hedera alias and Web3 EIP-681 URI`() = runBlocking {
        val manager = HederaWalletManager(priceOracle = createStubOracle { 0.25 })
        manager.refreshHbarOraclePrice()

        val deposit = manager.generateHbarDepositAddress(requestedHbarAmount = 10.0)
        assertTrue(deposit.hederaAccountId.matches(Regex("^0\\.0\\.[0-9a-fA-F]{40}$")))
        assertTrue(deposit.evmAddress.matches(Regex("^0x[0-9a-f]{40}$")))
        assertTrue(deposit.depositMemo.startsWith("SAFETH-DEP-"))
        assertEquals(296L, deposit.evmChainId)
        assertEquals(250L, deposit.estimatedSafethCash)
        assertTrue(deposit.hederaPayUri.startsWith("hedera:testnet/transfer?to="))
        assertTrue(deposit.hashPackPayUrl.startsWith("https://link.hashpack.app/transfer?to="))
        assertTrue(deposit.eip681Web3Uri.startsWith("ethereum:${deposit.evmAddress}@296?value=10000000000000000000"))
        assertFalse(deposit.isFunded)
    }

    @Test
    fun `checkGeneratedDepositAndConvert detects funded balance via Mirror Node and logs conversion`() = runBlocking {
        var pendingLogged = 0
        var completedLogged = 0
        var lastLoggedDirection = ""
        var lastCompletedStatus = ""
        var lastCompletedSafeth = 0L

        val stubLogger = object : HbarSafethTransactionLogger {
            override suspend fun logPendingConversion(
                direction: String,
                hbarAmountTinybars: Long,
                safethCashAmount: Long,
                hbarUsdPriceMicros: Long,
                network: String,
                accountId: String,
                details: String,
            ): Long {
                pendingLogged++
                lastLoggedDirection = direction
                return 42L
            }

            override suspend fun completeConversionLog(
                rowId: Long,
                status: String,
                transactionId: String,
                hbarAmountTinybars: Long,
                safethCashAmount: Long,
                hbarUsdPriceMicros: Long,
                details: String,
            ) {
                completedLogged++
                lastCompletedStatus = status
                lastCompletedSafeth = safethCashAmount
            }
        }

        val stubMirrorAccountApi = object : HederaMirrorAccountApi {
            override suspend fun getAccountInfo(idOrAddress: String): HederaMirrorAccountResponse {
                return HederaMirrorAccountResponse(
                    account = "0.0.998877",
                    evmAddress = idOrAddress,
                    balance = HederaMirrorAccountBalance(balanceTinybars = 500_000_000L), // 5 HBAR
                )
            }
        }

        val manager = HederaWalletManager(
            priceOracle = createStubOracle { 0.20 },
            transactionLogger = stubLogger,
            testnetMirrorAccountApi = stubMirrorAccountApi,
            mainnetMirrorAccountApi = stubMirrorAccountApi,
        )

        val credited = manager.checkGeneratedDepositAndConvert()
        assertEquals(100L, credited) // 5 HBAR * $0.20 / $0.01 = 100 Safeth Cash
        val state = manager.state.value
        assertTrue(state.activeDepositAddress?.isFunded == true)
        assertEquals(500_000_000L, state.activeDepositAddress?.receivedTinybars)
        assertEquals(100L, state.activeDepositAddress?.estimatedSafethCash)
        assertEquals(1, pendingLogged)
        assertEquals(1, completedLogged)
        assertEquals("DEPOSIT", lastLoggedDirection)
        assertEquals("CONFIRMED", lastCompletedStatus)
        assertEquals(100L, lastCompletedSafeth)
    }

    @Test
    fun `processHashPackCallback updates network and Web3 pairing state cleanly`() = runBlocking {
        val manager = HederaWalletManager()
        val handled = manager.processHashPackCallback("safethpoker://hashpack/callback?network=mainnet")
        assertTrue(handled)
        val state = manager.state.value
        assertEquals(HederaNetwork.MAINNET, state.network)
        assertTrue(state.web3NamespaceSummary.contains("eip155:295"))
        assertTrue(state.statusMessage?.contains("Hedera Mainnet") == true)
    }

    @Test
    fun `refreshHbarOraclePrice updates wallet state and adjusts Safeth Cash rate when HBAR fluctuates`() = runBlocking {
        var currentUsdPrice = 0.12
        val manager = HederaWalletManager(priceOracle = createStubOracle { currentUsdPrice })

        val firstQuote = manager.refreshHbarOraclePrice()
        assertEquals(12L, firstQuote?.safethPerHbar)
        assertEquals(120_000L, manager.state.value.oracleQuote?.hbarPriceMicroUsd)
        assertNull(manager.state.value.oracleError)

        // Simulate HBAR market price jump to $0.30 -> 30 Safeth Cash per HBAR (fixed 1c peg)
        currentUsdPrice = 0.30
        val secondQuote = manager.refreshHbarOraclePrice()
        assertEquals(30L, secondQuote?.safethPerHbar)
        assertEquals(30L, manager.state.value.oracleQuote?.safethPerHbar)

        manager.setAutoConvertCashOutToHbar(true)
        assertTrue(manager.state.value.autoConvertCashOutToHbar)
    }

    @Test
    fun `official Safeth Token and Safeth Cash Mainnet HTS IDs apply cleanly per network`() {
        val manager = HederaWalletManager()
        assertEquals(HederaWalletManager.OFFICIAL_SAFETH_TOKEN_ID, manager.state.value.safethTokenId)
        assertEquals("", manager.state.value.safethCashTokenId)

        manager.useOfficialMainnetSafethTokens()
        assertEquals(HederaNetwork.MAINNET, manager.state.value.network)
        assertEquals("0.0.2015654", manager.state.value.safethTokenId)
        assertEquals("0.0.1464649", manager.state.value.safethCashTokenId)

        manager.selectNetwork(HederaNetwork.TESTNET)
        assertEquals(HederaNetwork.TESTNET, manager.state.value.network)
        assertEquals("", manager.state.value.safethCashTokenId)

        manager.selectNetwork(HederaNetwork.MAINNET)
        assertEquals("0.0.1464649", manager.state.value.safethCashTokenId)
    }
}


