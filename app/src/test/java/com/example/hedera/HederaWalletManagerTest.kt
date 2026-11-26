package com.example.hedera

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HederaWalletManagerTest {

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
    }

    @Test
    fun `refreshHbarOraclePrice updates wallet state and adjusts Safeth Cash rate when HBAR fluctuates`() = runBlocking {
        var currentUsdPrice = 0.12
        val stubCoinGeckoApi = object : CoinGeckoMarketApi {
            override suspend fun getHbarUsdPrice(
                ids: String,
                vsCurrencies: String,
                includeLastUpdatedAt: Boolean,
            ): CoinGeckoSimplePriceResponse {
                return CoinGeckoSimplePriceResponse(
                    hederaHashgraph = CoinGeckoAssetQuote(usd = currentUsdPrice),
                )
            }
        }
        val stubOracle = HederaPriceOracle(coinGeckoApi = stubCoinGeckoApi)
        val manager = HederaWalletManager(priceOracle = stubOracle)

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
}
