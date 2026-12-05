package com.tailscope.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tailscope.DetailUiState
import com.tailscope.DiscoverUiState
import com.tailscope.DustUiState
import com.tailscope.data.CoinMarket
import com.tailscope.data.formatPct
import com.tailscope.data.formatUsd
import com.tailscope.data.shortAddress
import com.tailscope.db.WatchlistEntity

// ---------------- Discover ----------------

@Composable
fun DiscoverScreen(
    state: DiscoverUiState,
    watchedIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onCoinClick: (CoinMarket) -> Unit,
    onToggleWatch: (CoinMarket) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text("Long-tail radar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Market-cap ranks 100–2,000 — the tokens the top-100 apps ignore.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.globalSummary?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
            }
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange,
                label = { Text("Search any coin (CoinGecko /search)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (state.isStale) {
                    Text("Showing cached data (proxy unreachable or refreshing)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error)
                } else {
                    Text(if (state.trendingIds.isNotEmpty()) "Trending now: ${state.trendingIds.take(3).joinToString(", ")}" else "",
                        style = MaterialTheme.typography.labelSmall)
                }
                OutlinedButton(onClick = onRefresh, enabled = !state.isLoading) { Text("Refresh") }
            }
        }
        when {
            state.isLoading && state.coins.isEmpty() && state.searchResults == null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            state.error != null && state.coins.isEmpty() && state.searchResults == null -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(state.error, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onRefresh) { Text("Retry") }
                    }
                }
            }
            else -> {
                val list = state.searchResults ?: state.coins
                LazyColumn(Modifier.fillMaxSize()) {
                    items(list, key = { it.id }) { coin ->
                        CoinRow(
                            coin = coin,
                            isWatched = coin.id in watchedIds,
                            onClick = { onCoinClick(coin) },
                            onToggleWatch = { onToggleWatch(coin) },
                        )
                        HorizontalDivider()
                    }
                    item { Attribution(Modifier.padding(horizontal = 16.dp)) }
                }
            }
        }
    }
}

// ---------------- Token detail ----------------

@Composable
fun TokenDetailScreen(
    state: DetailUiState,
    onBack: () -> Unit,
    onToggleWatch: (CoinMarket) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Text("Token detail", style = MaterialTheme.typography.titleMedium)
        }
        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.error != null -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(state.error)
            }
            state.detail != null -> {
                val d = state.detail
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TokenIcon(d.symbol, d.image, sizeDp = 40)
                            Spacer(Modifier.width(12.dp))
                            Text("${d.name} (${d.symbol.uppercase()})",
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        }
                        Text(formatUsd(d.currentPrice), style = MaterialTheme.typography.headlineMedium)
                        Text("24h ${formatPct(d.priceChange24hPct)}",
                            color = if ((d.priceChange24hPct ?: 0.0) >= 0) UpColor else DownColor)
                        Spacer(Modifier.height(8.dp))
                        Sparkline(d.chartPrices, modifier = Modifier.fillMaxWidth(), heightDp = 90)
                        Text("7-day chart · CoinGecko market_chart", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(12.dp))
                        StatRow("Market cap rank", d.marketCapRank?.toString() ?: "—")
                        StatRow("Market cap", formatUsd(d.marketCap))
                        StatRow("24h volume", formatUsd(d.totalVolume))
                        StatRow("All-time high", "${formatUsd(d.ath)} (${formatPct(d.athChangePct)} from ATH)")
                        StatRow("Circulating supply", d.circulatingSupply?.let { "%,.0f".format(it) } ?: "—")
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                onToggleWatch(
                                    CoinMarket(d.id, d.symbol, d.name, d.image, d.currentPrice,
                                        d.marketCap, d.marketCapRank, d.priceChange24hPct, d.totalVolume)
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(if (state.isWatched) "★ Watching — tap to remove" else "☆ Add to watchlist")
                        }
                        if (d.description.isNotBlank()) {
                            Spacer(Modifier.height(16.dp))
                            Text("About", style = MaterialTheme.typography.titleSmall)
                            Text(d.description.take(600), style = MaterialTheme.typography.bodySmall)
                        }
                        Attribution()
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

// ---------------- Watchlist ----------------

@Composable
fun WatchlistScreen(
    items: List<WatchlistEntity>,
    prices: Map<String, Double>,
    onCoinClick: (String) -> Unit,
    onRemove: (WatchlistEntity) -> Unit,
    onSetAlert: (coinId: String, above: Double?, below: Double?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Text("Watchlist", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Nothing here yet. Star a token in Discover and it will live here — " +
                    "with price alerts checked hourly in the background.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            return
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(items, key = { it.coinId }) { item ->
                var aboveText by remember(item.coinId) {
                    mutableStateOf(item.alertAbove?.toString() ?: "")
                }
                var belowText by remember(item.coinId) {
                    mutableStateOf(item.alertBelow?.toString() ?: "")
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${item.name} · ${item.symbol.uppercase()}",
                                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("Now ${formatUsd(prices[item.coinId])}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        OutlinedButton(onClick = { onCoinClick(item.coinId) }) { Text("Open") }
                        OutlinedButton(onClick = { onRemove(item) }) { Text("Remove") }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = aboveText, onValueChange = { aboveText = it },
                            label = { Text("Alert above $") }, singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = belowText, onValueChange = { belowText = it },
                            label = { Text("Alert below $") }, singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = {
                            onSetAlert(item.coinId, aboveText.toDoubleOrNull(), belowText.toDoubleOrNull())
                        }) { Text("Save alert") }
                    }
                    if (item.alertAbove != null || item.alertBelow != null) {
                        Text(
                            "Active: ${item.alertAbove?.let { "above ${formatUsd(it)}" } ?: ""}" +
                                "${item.alertBelow?.let { " · below ${formatUsd(it)}" } ?: ""} · checked hourly",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                HorizontalDivider()
            }
            item { Attribution(Modifier.padding(horizontal = 16.dp)) }
        }
    }
}

// ---------------- Wallet dust scan ----------------

@Composable
fun DustScanSection(
    walletAddress: String?,
    dust: DustUiState,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text("Wallet dust scan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Reads this wallet's Solana token accounts and prices every mint with CoinGecko — " +
                "including the long-tail tokens portfolio apps ignore.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        if (walletAddress == null) {
            Text("Connect your wallet above to run a dust scan.",
                style = MaterialTheme.typography.bodyMedium)
            return
        }
        Button(onClick = onScan, enabled = !dust.isScanning) {
            Text(if (dust.isScanning) "Scanning…" else "Scan ${shortAddress(walletAddress)}")
        }
        dust.error?.let {
            Text(it, color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        dust.holdings?.let { holdings ->
            if (holdings.isEmpty()) {
                Text("No SOL or token balances found for this wallet on mainnet.",
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            } else {
                Text("Total priced value: ${formatUsd(dust.totalUsd)}" +
                    if (dust.unpricedCount > 0) " · ${dust.unpricedCount} token(s) CoinGecko doesn't price" else "",
                    style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(top = 8.dp))
                holdings.forEach { h ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TokenIcon(h.label, h.image, sizeDp = 32)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                            Text("%,.4f".format(h.amount), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            if (h.valueUsd != null) "${formatUsd(h.valueUsd)} @ ${formatUsd(h.priceUsd)}" else "unpriced",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                Attribution()
            }
        }
    }
}
