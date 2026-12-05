package com.tailscope

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.solanamobile.seekerconnect.compose.SeekerConnectButton
import com.solanamobile.seekerconnect.compose.SeekerConnectDialogs
import com.tailscope.ui.DiscoverScreen
import com.tailscope.ui.DustScanSection
import com.tailscope.ui.TokenDetailScreen
import com.tailscope.ui.WatchlistScreen
import com.tailscope.ui.theme.TailscopeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            TailscopeTheme {
                val walletVm: MainViewModel = viewModel()
                val dataVm: TailScopeViewModel = viewModel()
                val walletState by walletVm.uiState.collectAsStateWithLifecycle()
                val discoverState by dataVm.discover.collectAsStateWithLifecycle()
                val detailState by dataVm.detail.collectAsStateWithLifecycle()
                val watchlist by dataVm.watchlist.collectAsStateWithLifecycle()
                val watchPrices by dataVm.watchPrices.collectAsStateWithLifecycle()
                val dustState by dataVm.dust.collectAsStateWithLifecycle()

                // Ask for notification permission (price alerts) on Android 13+.
                val context = LocalContext.current
                val notifLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { /* alerts degrade silently if denied */ }
                LaunchedEffect(Unit) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    dataVm.refreshWatchPrices()
                }

                var tab by remember { mutableIntStateOf(0) }
                val watchedIds = watchlist.map { it.coinId }.toSet()

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    bottomBar = {
                        if (detailState == null) {
                            NavigationBar {
                                NavigationBarItem(
                                    selected = tab == 0, onClick = { tab = 0 },
                                    icon = { Icon(Icons.Filled.Home, contentDescription = "Discover") },
                                    label = { Text("Discover") },
                                )
                                NavigationBarItem(
                                    selected = tab == 1, onClick = { tab = 1 },
                                    icon = { Icon(Icons.Filled.Star, contentDescription = "Watchlist") },
                                    label = { Text("Watchlist") },
                                )
                                NavigationBarItem(
                                    selected = tab == 2, onClick = { tab = 2 },
                                    icon = { Icon(Icons.Filled.Person, contentDescription = "Wallet") },
                                    label = { Text("Wallet") },
                                )
                            }
                        }
                    },
                ) { innerPadding ->
                    val detail = detailState
                    if (detail != null) {
                        TokenDetailScreen(
                            state = detail,
                            onBack = { dataVm.closeDetail() },
                            onToggleWatch = { coin -> dataVm.toggleWatch(coin) },
                            modifier = Modifier.padding(innerPadding),
                        )
                    } else {
                        when (tab) {
                            0 -> DiscoverScreen(
                                state = discoverState,
                                watchedIds = watchedIds,
                                onQueryChange = { dataVm.onSearchQueryChange(it) },
                                onRefresh = { dataVm.refresh() },
                                onCoinClick = { coin -> dataVm.openDetail(coin.id) },
                                onToggleWatch = { coin -> dataVm.toggleWatch(coin) },
                                modifier = Modifier.padding(innerPadding),
                            )
                            1 -> WatchlistScreen(
                                items = watchlist,
                                prices = watchPrices,
                                onCoinClick = { coinId -> dataVm.openDetail(coinId) },
                                onRemove = { item ->
                                    dataVm.toggleWatch(
                                        com.tailscope.data.CoinMarket(
                                            item.coinId, item.symbol, item.name, null,
                                            null, null, null, null, null,
                                        )
                                    )
                                },
                                onSetAlert = { coinId, above, below ->
                                    dataVm.setAlert(coinId, above, below)
                                },
                                modifier = Modifier.padding(innerPadding),
                            )
                            else -> WalletTab(
                                walletState = walletState,
                                dustState = dustState,
                                onConnect = { walletVm.connect(this@MainActivity) },
                                onSignMessage = {
                                    walletVm.signMessage(this@MainActivity, "Hello from Tailscope!")
                                },
                                onDisconnect = { walletVm.disconnect() },
                                onScan = {
                                    walletState.address?.let { dataVm.scanWallet(it) }
                                },
                                modifier = Modifier.padding(innerPadding),
                            )
                        }
                    }
                }
                SeekerConnectDialogs(walletVm.dialogs)
            }
        }
    }
}

@Composable
private fun WalletTab(
    walletState: WalletUiState,
    dustState: DustUiState,
    onConnect: () -> Unit,
    onSignMessage: () -> Unit,
    onDisconnect: () -> Unit,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        Text("Wallet", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
        Text(
            "Sign in with Seeker Connect (Mobile Wallet Adapter). On a Seeker, " +
                "the counterparty is the built-in Seed Vault Wallet.",
            style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(Modifier.padding(top = 16.dp)) {
            if (walletState.address == null) {
                SeekerConnectButton(onClick = onConnect, enabled = !walletState.isLoading)
            } else {
                Text(
                    "Connected: ${walletState.address}",
                    style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                )
                androidx.compose.material3.Button(
                    onClick = onSignMessage, enabled = !walletState.isLoading,
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text("Sign message") }
                androidx.compose.material3.OutlinedButton(
                    onClick = onDisconnect, enabled = !walletState.isLoading,
                ) { Text("Disconnect") }
            }
            walletState.message?.let {
                Text(it, style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp))
            }
        }
        DustScanSection(
            walletAddress = walletState.address,
            dust = dustState,
            onScan = onScan,
        )
    }
}
