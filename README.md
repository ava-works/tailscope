# TailScope

**The long-tail token radar for Solana Seeker.**
Majors apps show you the top 100. TailScope watches the other 17,900 —
discovery, wallet dust-scan and alerts for obscure Solana tokens, powered
by CoinGecko's coverage and signed in with your Solana wallet.

> Status: **v1.0 release ready** — scaffolded from the official Solana
> Mobile `kotlin-compose-minimal` template (native Kotlin + Jetpack
> Compose + Seeker Connect / Mobile Wallet Adapter). Discover feed,
> token detail, watchlist with price alerts, and the wallet dust scan
> are implemented; dApp identity is `https://ava-works.github.io/tailscope/`
> with a hosted Digital Asset Links file, and the signed release APK is
> built against the live public proxy. See the sections below.

## Download

- **Release APK (v1.0):** https://github.com/ava-works/tailscope/releases/tag/v1.0
  (`tailscope-release.apk`, ~1.7 MB, signed) — install on a Seeker,
  Android device, or emulator; it talks to the public proxy, no key
  or setup needed.
- **Demo video (≤3 min):** _to be added before submission — see
  `demo-kit.md` in the project workspace for the shooting script._

## Setup

Prerequisites: JDK 21, Android SDK (platform 37, build-tools 37.0.0),
Node 18+ (only for the Solana Mobile CLI).

```bash
# 1. (Re)generate the scaffold provenance — this project was created with:
npx solana-mobile@latest create tailscope -t kotlin-compose-minimal

# 2. Point the build at your SDK/JDK
export JAVA_HOME=<path-to-jdk-21>
export ANDROID_HOME=<path-to-android-sdk>
#    and create local.properties with:  sdk.dir=<path-to-android-sdk>

# 3. If your network goes through an HTTP(S) proxy (Java/Gradle ignore the
#    http_proxy env vars), generate the Gradle proxy config once:
python3 setup-gradle-proxy.py     # writes ~/.gradle/gradle.properties

# 4. Build a debug APK
./gradlew assembleDebug
#    -> app/build/outputs/apk/debug/app-debug.apk

# 5. Copy the env template and fill it in (never commit a real key)
cp .env.example .env
```

## How CoinGecko API is used

TailScope exists to surface CoinGecko's long-tail coverage on a phone.
The app never calls CoinGecko directly: every request goes to the
**TailScope proxy** (see "Key hygiene" below), which forwards a
whitelist of Pro API endpoints. Exact endpoints used by the app
(`app/src/main/java/com/tailscope/data/CoinGeckoClient.kt`):

- `GET /coins/markets` — deep paging (`per_page=250`, pages 1–8) to
  build the long-tail discovery feed, filtered client-side to
  market-cap ranks **100–2,000**; rows are cached in Room and rendered
  with their 7-day sparklines.
- `GET /global` — global market-cap / BTC-dominance header strip on
  the Discover screen.
- `GET /search/trending` — trending coin ids shown on Discover.
- `GET /search` — full search across CoinGecko's catalog (this is how
  obscure long-tail tokens are findable by name/symbol).
- `GET /coins/{id}` — token detail: price, market cap, rank, ATH,
  supply, description, embedded 7-day sparkline.
- `GET /coins/{id}/market_chart` — 7-day price series drawn as the
  detail-screen chart.
- `GET /simple/price` — batch price checks for the watchlist and the
  hourly WorkManager price-alert pass.
- `GET /onchain/simple/networks/solana/token_price/{addresses}` —
  prices Solana tokens **by mint address**; this powers the wallet
  dust scan, valuing SPL tokens that portfolio apps don't list.

**Key hygiene:** the CoinGecko API key never ships in the APK and is
never committed to this repo. The app is built with only a proxy base
URL (`PROXY_BASE_URL` BuildConfig field, Gradle property
`tailscope.proxyBaseUrl`, default `https://tailscope-proxy.onrender.com/`). The proxy
(`proxy/` in the project workspace) holds the key in its environment,
adds the `x-cg-pro-api-key` header, whitelists only the endpoints
above, and caches briefly (markets 60 s) to protect the rate limit.
CoinGecko is attributed ("Data by CoinGecko") on every screen that
shows its data.

## How Solana Mobile is used

- Scaffolded from the official `kotlin-compose-minimal` Solana Mobile
  template via `npx solana-mobile@latest create`.
- Wallet connect + sign-in uses **Seeker Connect**
  (`com.solanamobile:seeker-connect` + `seeker-connect-compose`), the
  Solana Mobile UX layer over **Mobile Wallet Adapter (MWA)**. On a real
  Seeker the counterparty is the built-in Seed Vault Wallet, so keys stay
  in the device's secure environment; in development the official Mock MWA
  Wallet / Fake Wallet simulates the same flow.
  - `app/src/main/java/com/tailscope/MainViewModel.kt` — configures
    `SeekerConnect` (`DappIdentity`, `solana:devnet`), connect,
    sign-message, disconnect, authorization restore/cache.
  - `app/src/main/java/com/tailscope/MainActivity.kt` — bottom-nav app
    shell (Discover / Watchlist / Wallet tabs) hosting the
    `SeekerConnectButton` + `SeekerConnectDialogs` Compose UI on the
    Wallet tab.
- The connected wallet address is more than an identity: the **dust
  scan** (`data/SolanaRpc.kt`) reads the wallet's SPL token accounts
  and native SOL balance from public Solana mainnet RPC
  (`getTokenAccountsByOwner`, `getBalance`) and prices every mint
  through CoinGecko's onchain token-price endpoint — a Solana-native
  feature that only makes sense with a mobile wallet connected.
- No transactions are sent in v1: sign-in + sign-message only.
  Watchlist and cached market data stay local-first in Room.
- dApp identity is `https://ava-works.github.io/tailscope/` with a
  hosted Digital Asset Links file (`docs/.well-known/assetlinks.json`,
  fingerprint matches the release signing cert).

## Demo video

[▶ TailScope demo (2:21)](https://github.com/ava-works/tailscope/releases/download/v1.0/tailscope-demo.mp4)
— Discover feed, token detail, Seeker Connect wallet authorization,
sign-message, dust scan, and a watchlist price alert, recorded on an
Android emulator with Solana Mobile's Fake Wallet as the MWA counterparty
(on a real Seeker this is the Seed Vault wallet).

## Screenshots

| Discover | Token detail | Wallet + dust scan | Watchlist alert |
|---|---|---|---|
| ![Discover feed](docs/screenshots/s1-discover.png) | ![Token detail](docs/screenshots/s2-detail.png) | ![Wallet dust scan](docs/screenshots/s3-dust.png) | ![Watchlist alert](docs/screenshots/s4-watchlist.png) |
