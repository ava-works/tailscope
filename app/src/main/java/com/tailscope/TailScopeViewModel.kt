package com.tailscope

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.tailscope.alerts.PriceAlertWorker
import com.tailscope.data.CoinDetail
import com.tailscope.data.CoinMarket
import com.tailscope.data.Holding
import com.tailscope.data.TailScopeRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiscoverUiState(
    val isLoading: Boolean = false,
    val coins: List<CoinMarket> = emptyList(),
    val globalSummary: String? = null,
    val trendingIds: List<String> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<CoinMarket>? = null,
    val isStale: Boolean = false,
    val error: String? = null,
)

data class DetailUiState(
    val isLoading: Boolean = false,
    val detail: CoinDetail? = null,
    val isWatched: Boolean = false,
    val error: String? = null,
)

data class DustUiState(
    val isScanning: Boolean = false,
    val holdings: List<Holding>? = null,
    val totalUsd: Double? = null,
    val unpricedCount: Int = 0,
    val error: String? = null,
)

class TailScopeViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = TailScopeRepository(application)

    private val _discover = MutableStateFlow(DiscoverUiState())
    val discover: StateFlow<DiscoverUiState> = _discover.asStateFlow()

    private val _detail = MutableStateFlow<DetailUiState?>(null)
    val detail: StateFlow<DetailUiState?> = _detail.asStateFlow()

    private val _dust = MutableStateFlow(DustUiState())
    val dust: StateFlow<DustUiState> = _dust.asStateFlow()

    val watchlist = repo.watchlist.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val watchPrices = MutableStateFlow<Map<String, Double>>(emptyMap())

    init {
        // Show whatever Room has immediately, then refresh from the proxy.
        viewModelScope.launch {
            val cached = repo.cachedFeedSnapshot()
            if (cached.isNotEmpty()) {
                _discover.update { it.copy(coins = cached, isStale = true) }
            }
            refresh()
        }
        viewModelScope.launch {
            repo.cachedFeed.collect { coins ->
                _discover.update { state ->
                    if (state.searchResults == null) state.copy(coins = coins) else state
                }
            }
        }
    }

    fun refresh() {
        _discover.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            runCatching {
                val fresh = repo.refreshFeed()
                val summary = repo.globalSummary()
                val trending = repo.trendingIds()
                _discover.update {
                    it.copy(
                        isLoading = false, coins = fresh, isStale = false,
                        globalSummary = summary, trendingIds = trending,
                    )
                }
            }.onFailure { e ->
                _discover.update {
                    it.copy(isLoading = false, isStale = it.coins.isNotEmpty(),
                        error = if (it.coins.isEmpty()) "Couldn't reach the TailScope proxy. " +
                            "Check PROXY_BASE_URL and that the proxy is running." else null)
                }
                if (_discover.value.coins.isEmpty()) {
                    _discover.update { it.copy(error = "Load failed: ${e.message}") }
                }
            }
            refreshWatchPrices()
        }
    }

    fun onSearchQueryChange(query: String) {
        _discover.update { it.copy(searchQuery = query) }
        if (query.isBlank()) {
            _discover.update { it.copy(searchResults = null) }
            return
        }
        viewModelScope.launch {
            runCatching { repo.search(query) }.onSuccess { results ->
                if (_discover.value.searchQuery == query) {
                    _discover.update { it.copy(searchResults = results) }
                }
            }
        }
    }

    fun openDetail(coinId: String) {
        _detail.value = DetailUiState(isLoading = true)
        viewModelScope.launch {
            val watched = repo.isWatched(coinId)
            runCatching { repo.coinDetail(coinId) }
                .onSuccess { d -> _detail.update { DetailUiState(detail = d, isWatched = watched) } }
                .onFailure { e -> _detail.update { DetailUiState(isWatched = watched, error = "Load failed: ${e.message}") } }
        }
    }

    fun closeDetail() { _detail.value = null }

    fun toggleWatch(coin: CoinMarket) {
        viewModelScope.launch {
            repo.toggleWatch(coin)
            _detail.update { st ->
                if (st?.detail?.id == coin.id) st.copy(isWatched = !st.isWatched) else st
            }
            refreshWatchPrices()
        }
    }

    fun setAlert(coinId: String, above: Double?, below: Double?) {
        viewModelScope.launch {
            repo.setAlert(coinId, above, below)
            PriceAlertWorker.schedule(getApplication())
        }
    }

    fun refreshWatchPrices() {
        viewModelScope.launch {
            runCatching { repo.watchlistPrices() }.onSuccess { watchPrices.value = it }
        }
    }

    fun scanWallet(address: String) {
        _dust.update { it.copy(isScanning = true, error = null) }
        viewModelScope.launch {
            runCatching { repo.dustScan(address) }
                .onSuccess { holdings ->
                    _dust.update {
                        DustUiState(
                            holdings = holdings,
                            totalUsd = holdings.sumOf { h -> h.valueUsd ?: 0.0 },
                            unpricedCount = holdings.count { h -> h.priceUsd == null },
                        )
                    }
                }
                .onFailure { e ->
                    _dust.update { DustUiState(error = "Dust scan failed: ${e.message}") }
                }
        }
    }
}
