package com.example.hedera

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

data class HbarOracleQuote(
    val hbarPriceUsd: Double,
    val hbarPriceMicroUsd: Long,
    val safethPerHbar: Long,
    val hbarPer100Safeth: Double,
    val sourceName: String,
    val fetchedAtMillis: Long,
)

/**
 * Built-in HBAR/USD price oracle backed by Retrofit public crypto market APIs
 * (CoinGecko primary, Coinbase spot fallback, Hedera Mirror Node fallback).
 *
 * Pegs non-traded Safeth Cash at a fixed price of 1 cent ($0.01 USD = 10,000 micro-USD)
 * per SAFETH token in both directions:
 * - Deposit HBAR -> Safeth Cash at current HBAR market price
 * - Convert Safeth Cash -> HBAR at current HBAR market price (acting as a $0.01 peg
 *   even when HBAR decreases in price)
 */
class HederaPriceOracle(
    private val coinGeckoApi: CoinGeckoMarketApi = CryptoMarketRetrofitClient.coinGeckoApi,
    private val coinbaseApi: CoinbaseSpotApi = CryptoMarketRetrofitClient.coinbaseApi,
    private val hederaMirrorApi: HederaMirrorExchangeApi = CryptoMarketRetrofitClient.hederaMirrorApi,
) {

    suspend fun fetchLiveQuote(): HbarOracleQuote = withContext(Dispatchers.IO) {
        val coinGeckoQuote = runCatching { fetchCoinGeckoSpotPrice() }.getOrNull()
        if (coinGeckoQuote != null && coinGeckoQuote.hbarPriceMicroUsd > 0L) {
            return@withContext coinGeckoQuote
        }

        val coinbaseQuote = runCatching { fetchCoinbaseSpotPrice() }.getOrNull()
        if (coinbaseQuote != null && coinbaseQuote.hbarPriceMicroUsd > 0L) {
            return@withContext coinbaseQuote
        }

        val mirrorQuote = fetchHederaMirrorExchangeRate()
        if (mirrorQuote.hbarPriceMicroUsd > 0L) {
            return@withContext mirrorQuote
        }

        throw IllegalStateException("Live HBAR price oracle returned an invalid rate.")
    }

    private suspend fun fetchCoinGeckoSpotPrice(): HbarOracleQuote {
        val response = coinGeckoApi.getHbarUsdPrice()
        return fromCoinGeckoResponse(response, System.currentTimeMillis())
    }

    private suspend fun fetchCoinbaseSpotPrice(): HbarOracleQuote {
        val response = coinbaseApi.getHbarSpotPrice()
        return fromCoinbaseResponse(response, System.currentTimeMillis())
    }

    private suspend fun fetchHederaMirrorExchangeRate(): HbarOracleQuote {
        val response = hederaMirrorApi.getNetworkExchangeRate()
        return fromMirrorResponse(response, System.currentTimeMillis())
    }

    companion object {
        // Non-traded fixed Safeth Cash peg: 1 cent = $0.01 USD = 10,000 micro-USD
        const val SAFETH_FIXED_PRICE_CENTS = 1.0
        const val SAFETH_FIXED_PRICE_USD = 0.01
        const val SAFETH_FIXED_PRICE_MICRO_USD = 10_000L
        const val TINYBARS_PER_HBAR = 100_000_000L

        fun buildQuote(
            hbarPriceUsd: Double,
            sourceName: String,
            fetchedAtMillis: Long = System.currentTimeMillis(),
        ): HbarOracleQuote {
            require(hbarPriceUsd > 0.0) { "HBAR price must be positive" }
            val priceMicroUsd = (hbarPriceUsd * 1_000_000.0).roundToLong().coerceAtLeast(1L)
            val safethPerHbar = convertTinybarsToSafethCash(TINYBARS_PER_HBAR, priceMicroUsd)
            val tinybarsFor100Safeth = convertSafethCashToTinybars(100L, priceMicroUsd)
            return HbarOracleQuote(
                hbarPriceUsd = hbarPriceUsd,
                hbarPriceMicroUsd = priceMicroUsd,
                safethPerHbar = safethPerHbar,
                hbarPer100Safeth = tinybarsToHbar(tinybarsFor100Safeth),
                sourceName = sourceName,
                fetchedAtMillis = fetchedAtMillis,
            )
        }

        fun hbarToTinybars(hbarAmount: Double): Long {
            if (hbarAmount <= 0.0 || hbarAmount.isNaN() || hbarAmount.isInfinite()) return 0L
            return (hbarAmount * TINYBARS_PER_HBAR.toDouble()).roundToLong().coerceAtLeast(0L)
        }

        fun tinybarsToHbar(tinybars: Long): Double {
            if (tinybars <= 0L) return 0.0
            return tinybars.toDouble() / TINYBARS_PER_HBAR.toDouble()
        }

        fun safethCashToUsd(safethUnits: Long): Double {
            if (safethUnits <= 0L) return 0.0
            return safethUnits.toDouble() * SAFETH_FIXED_PRICE_USD
        }

        /**
         * Converts tinybars into whole Safeth Cash units at the fixed 1c ($0.01) peg:
         * safethUnits = (tinybars * hbarPriceMicroUsd) / (TINYBARS_PER_HBAR * SAFETH_FIXED_PRICE_MICRO_USD)
         */
        fun convertTinybarsToSafethCash(tinybars: Long, hbarPriceMicroUsd: Long): Long {
            if (tinybars <= 0L || hbarPriceMicroUsd <= 0L) return 0L
            val numerator = tinybars.toBigInteger().multiply(hbarPriceMicroUsd.toBigInteger())
            val denominator = TINYBARS_PER_HBAR.toBigInteger()
                .multiply(SAFETH_FIXED_PRICE_MICRO_USD.toBigInteger())
            return numerator.divide(denominator).toLong()
        }

        /**
         * Converts Safeth Cash units back into tinybars at the live HBAR market price while
         * holding each Safeth Cash pegged at 1c ($0.01 USD):
         * tinybars = (safethUnits * SAFETH_FIXED_PRICE_MICRO_USD * TINYBARS_PER_HBAR) / hbarPriceMicroUsd
         */
        fun convertSafethCashToTinybars(safethUnits: Long, hbarPriceMicroUsd: Long): Long {
            if (safethUnits <= 0L || hbarPriceMicroUsd <= 0L) return 0L
            val numerator = safethUnits.toBigInteger()
                .multiply(SAFETH_FIXED_PRICE_MICRO_USD.toBigInteger())
                .multiply(TINYBARS_PER_HBAR.toBigInteger())
            return numerator.divide(hbarPriceMicroUsd.toBigInteger()).toLong()
        }

        fun fromCoinGeckoResponse(
            response: CoinGeckoSimplePriceResponse,
            fetchedAtMillis: Long = System.currentTimeMillis(),
        ): HbarOracleQuote {
            val usd = response.hederaHashgraph?.usd
                ?: throw IllegalStateException("Missing CoinGecko HBAR usd field")
            return buildQuote(usd, "CoinGecko Live Oracle", fetchedAtMillis)
        }

        fun fromCoinbaseResponse(
            response: CoinbaseSpotResponse,
            fetchedAtMillis: Long = System.currentTimeMillis(),
        ): HbarOracleQuote {
            val usd = response.data?.amount?.toDoubleOrNull()
                ?: throw IllegalStateException("Missing Coinbase HBAR spot amount")
            return buildQuote(usd, "Coinbase Spot Oracle", fetchedAtMillis)
        }

        fun fromMirrorResponse(
            response: HederaMirrorExchangeRateResponse,
            fetchedAtMillis: Long = System.currentTimeMillis(),
        ): HbarOracleQuote {
            val rate = response.currentRate
                ?: throw IllegalStateException("Missing Hedera current_rate block")
            val centEquiv = rate.centEquivalent
                ?: throw IllegalStateException("Missing cent_equivalent")
            val hbarEquiv = rate.hbarEquivalent
                ?: throw IllegalStateException("Missing hbar_equivalent")
            require(hbarEquiv > 0.0) { "Invalid mirror node hbar_equivalent" }
            val usdPerHbar = (centEquiv / hbarEquiv) / 100.0
            return buildQuote(usdPerHbar, "Hedera Network Oracle", fetchedAtMillis)
        }
    }
}
