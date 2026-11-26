package com.example.hedera

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

/**
 * Public CoinGecko market API for real-time HBAR/USD pricing (no API key required).
 * GET https://api.coingecko.com/api/v3/simple/price?ids=hedera-hashgraph&vs_currencies=usd
 */
interface CoinGeckoMarketApi {
    @GET("api/v3/simple/price")
    suspend fun getHbarUsdPrice(
        @Query("ids") ids: String = "hedera-hashgraph",
        @Query("vs_currencies") vsCurrencies: String = "usd",
        @Query("include_last_updated_at") includeLastUpdatedAt: Boolean = true,
    ): CoinGeckoSimplePriceResponse
}

data class CoinGeckoSimplePriceResponse(
    @Json(name = "hedera-hashgraph") val hederaHashgraph: CoinGeckoAssetQuote? = null,
)

data class CoinGeckoAssetQuote(
    @Json(name = "usd") val usd: Double? = null,
    @Json(name = "last_updated_at") val lastUpdatedAt: Long? = null,
)

/**
 * Public Coinbase spot market API fallback for HBAR-USD.
 * GET https://api.coinbase.com/v2/prices/HBAR-USD/spot
 */
interface CoinbaseSpotApi {
    @GET("v2/prices/HBAR-USD/spot")
    suspend fun getHbarSpotPrice(): CoinbaseSpotResponse
}

data class CoinbaseSpotResponse(
    @Json(name = "data") val data: CoinbaseSpotData? = null,
)

data class CoinbaseSpotData(
    @Json(name = "base") val base: String? = null,
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "amount") val amount: String? = null,
)

/**
 * Public Hedera Mainnet Mirror Node exchange rate API fallback.
 * GET https://mainnet.mirrornode.hedera.com/api/v1/network/exchangerate
 */
interface HederaMirrorExchangeApi {
    @GET("api/v1/network/exchangerate")
    suspend fun getNetworkExchangeRate(): HederaMirrorExchangeRateResponse
}

data class HederaMirrorExchangeRateResponse(
    @Json(name = "current_rate") val currentRate: HederaExchangeRateDetail? = null,
)

data class HederaExchangeRateDetail(
    @Json(name = "cent_equivalent") val centEquivalent: Double? = null,
    @Json(name = "hbar_equivalent") val hbarEquivalent: Double? = null,
    @Json(name = "expiration_time") val expirationTime: Long? = null,
)

/**
 * Public Hedera Mirror Node account lookup supporting both Hedera IDs (0.0.x)
 * and Web3 EVM addresses (0x...) for dual-stack Web3 compatibility.
 */
interface HederaMirrorAccountApi {
    @GET("api/v1/accounts/{idOrAddress}")
    suspend fun getAccountInfo(
        @Path("idOrAddress") idOrAddress: String,
    ): HederaMirrorAccountResponse
}

data class HederaMirrorAccountResponse(
    @Json(name = "account") val account: String? = null,
    @Json(name = "evm_address") val evmAddress: String? = null,
    @Json(name = "balance") val balance: HederaMirrorAccountBalance? = null,
)

data class HederaMirrorAccountBalance(
    @Json(name = "balance") val balanceTinybars: Long? = null,
)

object CryptoMarketRetrofitClient {
    const val COINGECKO_BASE_URL = "https://api.coingecko.com/"
    const val COINBASE_BASE_URL = "https://api.coinbase.com/"
    const val HEDERA_MIRROR_BASE_URL = "https://mainnet.mirrornode.hedera.com/"
    const val HEDERA_TESTNET_MIRROR_BASE_URL = "https://testnet.mirrornode.hedera.com/"

    val defaultMoshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    val defaultOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    fun createCoinGeckoApi(
        baseUrl: String = COINGECKO_BASE_URL,
        client: OkHttpClient = defaultOkHttpClient,
        moshi: Moshi = defaultMoshi,
    ): CoinGeckoMarketApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CoinGeckoMarketApi::class.java)
    }

    fun createCoinbaseApi(
        baseUrl: String = COINBASE_BASE_URL,
        client: OkHttpClient = defaultOkHttpClient,
        moshi: Moshi = defaultMoshi,
    ): CoinbaseSpotApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(CoinbaseSpotApi::class.java)
    }

    fun createHederaMirrorApi(
        baseUrl: String = HEDERA_MIRROR_BASE_URL,
        client: OkHttpClient = defaultOkHttpClient,
        moshi: Moshi = defaultMoshi,
    ): HederaMirrorExchangeApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(HederaMirrorExchangeApi::class.java)
    }

    fun createHederaMirrorAccountApi(
        baseUrl: String = HEDERA_TESTNET_MIRROR_BASE_URL,
        client: OkHttpClient = defaultOkHttpClient,
        moshi: Moshi = defaultMoshi,
    ): HederaMirrorAccountApi {
        return Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(HederaMirrorAccountApi::class.java)
    }

    val coinGeckoApi: CoinGeckoMarketApi by lazy { createCoinGeckoApi() }
    val coinbaseApi: CoinbaseSpotApi by lazy { createCoinbaseApi() }
    val hederaMirrorApi: HederaMirrorExchangeApi by lazy { createHederaMirrorApi() }
    val hederaTestnetAccountApi: HederaMirrorAccountApi by lazy { createHederaMirrorAccountApi(HEDERA_TESTNET_MIRROR_BASE_URL) }
    val hederaMainnetAccountApi: HederaMirrorAccountApi by lazy { createHederaMirrorAccountApi(HEDERA_MIRROR_BASE_URL) }
}
