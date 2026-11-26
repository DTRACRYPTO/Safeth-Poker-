package com.example.hedera

import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Test

class HederaPriceOracleTest {

    @Test
    fun `converts HBAR deposits to Safeth Cash at fixed 1c peg across price fluctuations`() {
        val at15Cents = HederaPriceOracle.buildQuote(0.15, "TestOracle")
        assertEquals(150_000L, at15Cents.hbarPriceMicroUsd)
        assertEquals(15L, at15Cents.safethPerHbar)
        assertEquals(
            75L,
            HederaPriceOracle.convertTinybarsToSafethCash(
                HederaPriceOracle.hbarToTinybars(5.0),
                at15Cents.hbarPriceMicroUsd,
            ),
        )

        val at25Cents = HederaPriceOracle.buildQuote(0.25, "TestOracle")
        assertEquals(25L, at25Cents.safethPerHbar)
        assertEquals(
            250L,
            HederaPriceOracle.convertTinybarsToSafethCash(
                HederaPriceOracle.hbarToTinybars(10.0),
                at25Cents.hbarPriceMicroUsd,
            ),
        )

        val at5Cents = HederaPriceOracle.buildQuote(0.05, "TestOracle")
        assertEquals(5L, at5Cents.safethPerHbar)
    }

    @Test
    fun `converts Safeth Cash back to HBAR at live market price preserving 1c USD peg when HBAR decreases`() {
        val depositQuote = HederaPriceOracle.buildQuote(0.20, "TestOracle")
        val depositedSafeth = HederaPriceOracle.convertTinybarsToSafethCash(
            HederaPriceOracle.hbarToTinybars(100.0),
            depositQuote.hbarPriceMicroUsd,
        )
        assertEquals(2_000L, depositedSafeth)
        assertEquals(20.0, HederaPriceOracle.safethCashToUsd(depositedSafeth), 0.0001)

        // HBAR decreases 50% to $0.10/HBAR -> 2,000 Safeth Cash ($20.00) converts back to 200 HBAR
        val dropQuote = HederaPriceOracle.buildQuote(0.10, "TestOracle")
        val tinybarsAfterDrop = HederaPriceOracle.convertSafethCashToTinybars(
            safethUnits = depositedSafeth,
            hbarPriceMicroUsd = dropQuote.hbarPriceMicroUsd,
        )
        assertEquals(200.0, HederaPriceOracle.tinybarsToHbar(tinybarsAfterDrop), 0.000001)

        // HBAR increases to $0.40/HBAR -> 2,000 Safeth Cash ($20.00) converts back to 50 HBAR
        val rallyQuote = HederaPriceOracle.buildQuote(0.40, "TestOracle")
        val tinybarsAfterRally = HederaPriceOracle.convertSafethCashToTinybars(
            safethUnits = depositedSafeth,
            hbarPriceMicroUsd = rallyQuote.hbarPriceMicroUsd,
        )
        assertEquals(50.0, HederaPriceOracle.tinybarsToHbar(tinybarsAfterRally), 0.000001)
    }

    @Test
    fun `retrofit services deserialize CoinGecko, Coinbase, and Hedera Mirror payloads with automatic fallback`() = runBlocking {
        var failCoinGecko = false
        var failCoinbase = false

        val mockInterceptor = Interceptor { chain ->
            val request = chain.request()
            val url = request.url.toString()
            val (code, body) = when {
                url.contains("api.coingecko.com") -> {
                    if (failCoinGecko) {
                        503 to """{"error":"rate limited"}"""
                    } else {
                        200 to """{"hedera-hashgraph":{"usd":0.1842,"last_updated_at":1732550000}}"""
                    }
                }
                url.contains("api.coinbase.com") -> {
                    if (failCoinbase) {
                        503 to """{"errors":[]}"""
                    } else {
                        200 to """{"data":{"base":"HBAR","currency":"USD","amount":"0.2150"}}"""
                    }
                }
                url.contains("mirrornode.hedera.com") -> {
                    200 to """{"current_rate":{"cent_equivalent":30000,"hbar_equivalent":2000,"expiration_time":1732553600}}"""
                }
                else -> 404 to "{}"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("OK")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }

        val testClient = OkHttpClient.Builder()
            .addInterceptor(mockInterceptor)
            .build()

        val oracle = HederaPriceOracle(
            coinGeckoApi = CryptoMarketRetrofitClient.createCoinGeckoApi(client = testClient),
            coinbaseApi = CryptoMarketRetrofitClient.createCoinbaseApi(client = testClient),
            hederaMirrorApi = CryptoMarketRetrofitClient.createHederaMirrorApi(client = testClient),
        )

        // 1. Primary CoinGecko Retrofit call
        val cgQuote = oracle.fetchLiveQuote()
        assertEquals(184_200L, cgQuote.hbarPriceMicroUsd)
        assertEquals(18L, cgQuote.safethPerHbar)
        assertEquals("CoinGecko Live Oracle", cgQuote.sourceName)

        // 2. Fallback to Coinbase Spot Retrofit API when CoinGecko returns 503
        failCoinGecko = true
        val cbQuote = oracle.fetchLiveQuote()
        assertEquals(215_000L, cbQuote.hbarPriceMicroUsd)
        assertEquals(21L, cbQuote.safethPerHbar)
        assertEquals("Coinbase Spot Oracle", cbQuote.sourceName)

        // 3. Fallback to Hedera Mirror Node Retrofit API when CoinGecko and Coinbase fail
        failCoinbase = true
        val mirrorQuote = oracle.fetchLiveQuote()
        assertEquals(150_000L, mirrorQuote.hbarPriceMicroUsd)
        assertEquals(15L, mirrorQuote.safethPerHbar)
        assertEquals(6.66666666, mirrorQuote.hbarPer100Safeth, 0.0001)
        assertEquals("Hedera Network Oracle", mirrorQuote.sourceName)
    }
}
