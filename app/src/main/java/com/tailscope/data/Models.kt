package com.tailscope.data

/** A row from CoinGecko `GET /coins/markets`. */
data class CoinMarket(
    val id: String,
    val symbol: String,
    val name: String,
    val image: String?,
    val currentPrice: Double?,
    val marketCap: Double?,
    val marketCapRank: Int?,
    val priceChange24hPct: Double?,
    val totalVolume: Double?,
    val sparkline: List<Double> = emptyList(),
    val fetchedAt: Long = 0L,
)

/** Detail payload assembled from `GET /coins/{id}` + `GET /coins/{id}/market_chart`. */
data class CoinDetail(
    val id: String,
    val symbol: String,
    val name: String,
    val image: String?,
    val currentPrice: Double?,
    val marketCap: Double?,
    val marketCapRank: Int?,
    val priceChange24hPct: Double?,
    val ath: Double?,
    val athChangePct: Double?,
    val totalVolume: Double?,
    val circulatingSupply: Double?,
    val description: String,
    val chartPrices: List<Double> = emptyList(),
)

/** One token holding found by the wallet dust scan. */
data class Holding(
    val mint: String,
    val label: String,
    val amount: Double,
    val priceUsd: Double?,
    val valueUsd: Double?,
    val isNativeSol: Boolean = false,
    val image: String? = null,
)

/** Token identity info from CoinGecko's onchain multi-token endpoint. */
data class TokenInfo(
    val address: String,
    val name: String,
    val symbol: String,
    val image: String?,
)

/** A triggered price alert, returned by the repository alert check. */
data class TriggeredAlert(
    val coinId: String,
    val symbol: String,
    val price: Double,
    val threshold: Double,
    val above: Boolean,
)

fun formatUsd(v: Double?): String = when {
    v == null -> "—"
    v >= 1.0 -> "$%,.2f".format(v)
    v >= 0.01 -> "$%.4f".format(v)
    else -> "$%.6f".format(v)
}

fun formatPct(v: Double?): String = if (v == null) "—" else "%+.2f%%".format(v)

fun shortAddress(addr: String): String =
    if (addr.length <= 10) addr else "${addr.take(4)}…${addr.takeLast(4)}"
