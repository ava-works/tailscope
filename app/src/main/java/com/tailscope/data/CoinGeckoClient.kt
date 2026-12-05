package com.tailscope.data

import com.tailscope.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * CoinGecko client that talks ONLY to the TailScope proxy
 * (BuildConfig.PROXY_BASE_URL). The proxy holds the API key
 * server-side; this app contains no key. Responses are parsed with
 * org.json to keep the dependency surface small.
 */
class CoinGeckoClient(
    private val baseUrl: String = BuildConfig.PROXY_BASE_URL,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        val url = baseUrl.trimEnd('/') + "/" + path.trimStart('/')
        val req = Request.Builder().url(url).header("Accept", "application/json").build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw CoinGeckoException(resp.code, body.take(200))
            body
        }
    }

    /** Deep-paged markets table (the long tail lives on pages 2+). */
    suspend fun markets(page: Int, perPage: Int = 250): List<CoinMarket> {
        val json = get(
            "coins/markets?vs_currency=usd&order=market_cap_desc&per_page=$perPage&page=$page" +
                "&sparkline=true&price_change_percentage=24h"
        )
        return parseMarkets(JSONArray(json))
    }

    suspend fun trendingIds(): List<String> {
        val root = JSONObject(get("search/trending"))
        val coins = root.optJSONArray("coins") ?: return emptyList()
        return (0 until coins.length()).mapNotNull { i ->
            coins.optJSONObject(i)?.optJSONObject("item")?.optString("id")?.takeIf { it.isNotEmpty() }
        }
    }

    suspend fun search(query: String): List<CoinMarket> {
        val root = JSONObject(get("search?query=${java.net.URLEncoder.encode(query, "UTF-8")}"))
        val coins = root.optJSONArray("coins") ?: return emptyList()
        return (0 until coins.length()).mapNotNull { i ->
            val o = coins.optJSONObject(i) ?: return@mapNotNull null
            CoinMarket(
                id = o.optString("id"),
                symbol = o.optString("symbol"),
                name = o.optString("name"),
                image = o.optString("large").takeIf { it.isNotEmpty() },
                currentPrice = null,
                marketCap = null,
                marketCapRank = if (o.isNull("market_cap_rank")) null else o.optInt("market_cap_rank"),
                priceChange24hPct = null,
                totalVolume = null,
            )
        }.filter { it.id.isNotEmpty() }
    }

    suspend fun coinDetail(id: String): CoinDetail {
        val o = JSONObject(
            get("coins/$id?localization=false&tickers=false&market_data=true" +
                "&community_data=false&developer_data=false&sparkline=true")
        )
        val md = o.optJSONObject("market_data")
        val spark = md?.optJSONObject("sparkline_7d")?.optJSONArray("price").toDoubleList()
        return CoinDetail(
            id = o.optString("id"),
            symbol = o.optString("symbol"),
            name = o.optString("name"),
            image = o.optJSONObject("image")?.optString("large"),
            currentPrice = md?.optJSONObject("current_price")?.optDoubleOrNull("usd"),
            marketCap = md?.optJSONObject("market_cap")?.optDoubleOrNull("usd"),
            marketCapRank = if (o.isNull("market_cap_rank")) null else o.optInt("market_cap_rank"),
            priceChange24hPct = md?.optDoubleOrNull("price_change_percentage_24h"),
            ath = md?.optJSONObject("ath")?.optDoubleOrNull("usd"),
            athChangePct = md?.optJSONObject("ath_change_percentage")?.optDoubleOrNull("usd"),
            totalVolume = md?.optJSONObject("total_volume")?.optDoubleOrNull("usd"),
            circulatingSupply = md?.optDoubleOrNull("circulating_supply"),
            description = o.optJSONObject("description")?.optString("en")
                ?.replace(Regex("<[^>]*>"), "")?.trim().orEmpty(),
            chartPrices = spark,
        )
    }

    suspend fun marketChart(id: String, days: Int = 7): List<Double> {
        val o = JSONObject(get("coins/$id/market_chart?vs_currency=usd&days=$days"))
        val prices = o.optJSONArray("prices") ?: return emptyList()
        return (0 until prices.length()).mapNotNull { i ->
            prices.optJSONArray(i)?.optDouble(1)
        }
    }

    suspend fun globalSummary(): String? = runCatching {
        val data = JSONObject(get("global")).optJSONObject("data") ?: return null
        val mcap = data.optJSONObject("total_market_cap")?.optDoubleOrNull("usd")
        val btcDom = data.optJSONObject("market_cap_percentage")?.optDoubleOrNull("btc")
        val change = data.optDoubleOrNull("market_cap_change_percentage_24h_usd")
        "Global mcap ${formatUsd(mcap)} · BTC dom ${btcDom?.let { "%.1f%%".format(it) } ?: "—"} · 24h ${formatPct(change)}"
    }.getOrNull()

    /** Batch USD prices by CoinGecko id (`GET /simple/price`). */
    suspend fun simplePrices(ids: List<String>): Map<String, Double> {
        if (ids.isEmpty()) return emptyMap()
        val o = JSONObject(get("simple/price?ids=${ids.joinToString(",")}&vs_currencies=usd"))
        return ids.mapNotNull { id ->
            o.optJSONObject(id)?.optDoubleOrNull("usd")?.let { id to it }
        }.toMap()
    }

    /** USD prices for Solana tokens by mint/contract address (onchain endpoint via proxy). */
    suspend fun solanaTokenPrices(addresses: List<String>): Map<String, Double> {
        if (addresses.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, Double>()
        for (chunk in addresses.chunked(30)) {
            runCatching {
                val csv = chunk.joinToString(",")
                val root = JSONObject(get("onchain/simple/networks/solana/token_price/$csv?vs_currencies=usd"))
                val prices = root.optJSONObject("data")?.optJSONObject("attributes")
                    ?.optJSONObject("token_prices")
                if (prices != null) {
                    for (addr in chunk) {
                        prices.optString(addr, "").toDoubleOrNull()?.let { out[addr] = it }
                    }
                }
            }
        }
        return out
    }

    /**
     * Token identity (name / symbol / icon) for Solana mints, via the
     * onchain multi-token endpoint (`GET /onchain/networks/solana/tokens/multi/{addresses}`).
     * Best-effort: any failure returns what was fetched so far (possibly empty).
     */
    suspend fun solanaTokenInfos(addresses: List<String>): Map<String, TokenInfo> {
        if (addresses.isEmpty()) return emptyMap()
        val out = mutableMapOf<String, TokenInfo>()
        for (chunk in addresses.chunked(30)) {
            runCatching {
                val csv = chunk.joinToString(",")
                val data = JSONObject(get("onchain/networks/solana/tokens/multi/$csv"))
                    .optJSONArray("data") ?: return@runCatching
                for (i in 0 until data.length()) {
                    val attrs = data.optJSONObject(i)?.optJSONObject("attributes") ?: continue
                    val addr = attrs.optString("address", "")
                    if (addr.isNotEmpty()) {
                        out[addr] = TokenInfo(
                            address = addr,
                            name = attrs.optString("name", ""),
                            symbol = attrs.optString("symbol", ""),
                            image = attrs.optString("image_url", "").takeIf { it.isNotEmpty() },
                        )
                    }
                }
            }
        }
        return out
    }

    companion object {
        fun parseMarkets(arr: JSONArray): List<CoinMarket> = (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            CoinMarket(
                id = o.optString("id"),
                symbol = o.optString("symbol"),
                name = o.optString("name"),
                image = o.optString("image").takeIf { it.isNotEmpty() },
                currentPrice = o.optDoubleOrNull("current_price"),
                marketCap = o.optDoubleOrNull("market_cap"),
                marketCapRank = if (o.isNull("market_cap_rank")) null else o.optInt("market_cap_rank"),
                priceChange24hPct = o.optDoubleOrNull("price_change_percentage_24h"),
                totalVolume = o.optDoubleOrNull("total_volume"),
                sparkline = o.optJSONObject("sparkline_in_7d")?.optJSONArray("price").toDoubleList(),
            )
        }
    }
}

class CoinGeckoException(val code: Int, message: String) : Exception("CoinGecko HTTP $code: $message")

fun JSONObject.optDoubleOrNull(name: String): Double? =
    if (isNull(name)) null else optDouble(name).takeIf { !it.isNaN() }

fun JSONArray?.toDoubleList(): List<Double> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optDouble(it).takeIf { d -> !d.isNaN() } }
}
