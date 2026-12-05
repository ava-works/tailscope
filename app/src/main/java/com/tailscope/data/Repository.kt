package com.tailscope.data

import android.content.Context
import androidx.room.Room
import com.tailscope.db.CachedCoinEntity
import com.tailscope.db.TailScopeDb
import com.tailscope.db.WatchlistEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Repository: proxy (CoinGecko) + public Solana RPC, cached in Room. */
class TailScopeRepository(context: Context) {

    private val db = Room.databaseBuilder(
        context.applicationContext, TailScopeDb::class.java, "tailscope.db"
    ).fallbackToDestructiveMigration(dropAllTables = true).build()

    private val api = CoinGeckoClient()
    private val solana = SolanaRpc()

    // ---------- Discover feed ----------

    val cachedFeed: Flow<List<CoinMarket>> = db.cachedCoins().observeAll().map { rows ->
        rows.map { it.toModel() }.filter { (it.marketCapRank ?: 0) in RANK_MIN..RANK_MAX }
    }

    suspend fun cachedFeedSnapshot(): List<CoinMarket> =
        db.cachedCoins().getAll().map { it.toModel() }

    /**
     * Refresh the long-tail feed: deep-page /coins/markets
     * (per_page=250, pages 1..8 covers ranks 1..2000), cache everything
     * in Room, return only the long-tail slice (rank 100..2000).
     */
    suspend fun refreshFeed(): List<CoinMarket> {
        val all = mutableListOf<CoinMarket>()
        for (page in 1..8) {
            val rows = api.markets(page = page, perPage = 250)
            if (rows.isEmpty()) break
            all += rows
        }
        val now = System.currentTimeMillis()
        db.cachedCoins().upsertAll(all.map { it.copy(fetchedAt = now).toEntity() })
        return all.filter { (it.marketCapRank ?: 0) in RANK_MIN..RANK_MAX }
    }

    suspend fun globalSummary(): String? = api.globalSummary()
    suspend fun trendingIds(): List<String> = runCatching { api.trendingIds() }.getOrDefault(emptyList())
    suspend fun search(query: String): List<CoinMarket> = api.search(query)
    suspend fun coinDetail(id: String): CoinDetail {
        val detail = api.coinDetail(id)
        val chart = runCatching { api.marketChart(id, days = 7) }.getOrDefault(emptyList())
        return if (chart.isNotEmpty()) detail.copy(chartPrices = chart) else detail
    }

    // ---------- Watchlist + alerts ----------

    val watchlist: Flow<List<WatchlistEntity>> = db.watchlist().observeAll()

    suspend fun isWatched(coinId: String): Boolean = db.watchlist().get(coinId) != null

    suspend fun toggleWatch(coin: CoinMarket) {
        if (db.watchlist().get(coin.id) != null) {
            db.watchlist().remove(coin.id)
        } else {
            db.watchlist().upsert(
                WatchlistEntity(
                    coinId = coin.id, symbol = coin.symbol, name = coin.name,
                    addedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun setAlert(coinId: String, above: Double?, below: Double?) {
        val existing = db.watchlist().get(coinId) ?: return
        db.watchlist().upsert(existing.copy(alertAbove = above, alertBelow = below))
    }

    suspend fun watchlistPrices(): Map<String, Double> {
        val items = db.watchlist().getAll()
        if (items.isEmpty()) return emptyMap()
        val fromCache = db.cachedCoins().getAll().associate { it.id to it.currentPrice }
        val missing = items.map { it.coinId }.filter { fromCache[it] == null }
        val fresh = if (missing.isEmpty()) emptyMap() else runCatching {
            api.simplePrices(missing)
        }.getOrDefault(emptyMap())
        return items.mapNotNull { item ->
            (fresh[item.coinId] ?: fromCache[item.coinId])?.let { item.coinId to it }
        }.toMap()
    }

    /** One alert pass (used by the WorkManager worker): returns triggered alerts. */
    suspend fun checkAlerts(): List<TriggeredAlert> {
        val items = db.watchlist().getAll().filter { it.alertAbove != null || it.alertBelow != null }
        if (items.isEmpty()) return emptyList()
        val prices = runCatching { api.simplePrices(items.map { it.coinId }) }.getOrDefault(emptyMap())
        val now = System.currentTimeMillis()
        val triggered = mutableListOf<TriggeredAlert>()
        for (item in items) {
            val price = prices[item.coinId] ?: continue
            if (now - item.lastAlertedAt < ALERT_COOLDOWN_MS) continue
            item.alertAbove?.let { t ->
                if (price >= t) triggered += TriggeredAlert(item.coinId, item.symbol, price, t, above = true)
            }
            item.alertBelow?.let { t ->
                if (price <= t) triggered += TriggeredAlert(item.coinId, item.symbol, price, t, above = false)
            }
            if (triggered.any { it.coinId == item.coinId }) db.watchlist().markAlerted(item.coinId, now)
        }
        return triggered
    }

    // ---------- Wallet dust scan ----------

    suspend fun dustScan(ownerAddress: String): List<Holding> {
        val holdings = mutableListOf<Holding>()
        // Native SOL
        val lamports = runCatching { solana.solBalanceLamports(ownerAddress) }.getOrDefault(0L)
        if (lamports > 0) {
            val sol = lamports / 1_000_000_000.0
            val solPrice = runCatching { api.simplePrices(listOf("solana"))["solana"] }.getOrNull()
            holdings += Holding(
                mint = "So11111111111111111111111111111111111111112",
                label = "SOL", amount = sol, priceUsd = solPrice,
                valueUsd = solPrice?.let { it * sol }, isNativeSol = true,
            )
        }
        // SPL token accounts, priced by mint via the proxy's onchain endpoint
        val accounts = runCatching { solana.tokenAccounts(ownerAddress) }.getOrDefault(emptyList())
        val prices = runCatching { api.solanaTokenPrices(accounts.map { it.mint }) }.getOrDefault(emptyMap())
        // Names/symbols/icons by mint (CoinGecko onchain token info); graceful
        // fallback to the truncated mint when a token is unknown.
        val infos = runCatching { api.solanaTokenInfos(accounts.map { it.mint }) }.getOrDefault(emptyMap())
        for (acct in accounts) {
            val price = prices[acct.mint]
            val info = infos[acct.mint]
            holdings += Holding(
                mint = acct.mint,
                label = info?.takeIf { it.name.isNotBlank() }
                    ?.let { "${it.name} (${it.symbol.uppercase()})" }
                    ?: shortAddress(acct.mint),
                amount = acct.uiAmount,
                priceUsd = price,
                valueUsd = price?.let { it * acct.uiAmount },
                image = info?.image,
            )
        }
        return holdings.sortedByDescending { it.valueUsd ?: -1.0 }
    }

    companion object {
        const val RANK_MIN = 100
        const val RANK_MAX = 2000
        private const val ALERT_COOLDOWN_MS = 6 * 60 * 60 * 1000L
    }
}

private fun CoinMarket.toEntity() = CachedCoinEntity(
    id = id, symbol = symbol, name = name, image = image,
    currentPrice = currentPrice, marketCap = marketCap, marketCapRank = marketCapRank,
    priceChange24hPct = priceChange24hPct, totalVolume = totalVolume,
    sparklineCsv = sparkline.joinToString(","),
    fetchedAt = fetchedAt,
)

private fun CachedCoinEntity.toModel() = CoinMarket(
    id = id, symbol = symbol, name = name, image = image,
    currentPrice = currentPrice, marketCap = marketCap, marketCapRank = marketCapRank,
    priceChange24hPct = priceChange24hPct, totalVolume = totalVolume,
    sparkline = if (sparklineCsv.isEmpty()) emptyList()
        else sparklineCsv.split(",").mapNotNull { it.toDoubleOrNull() },
    fetchedAt = fetchedAt,
)
