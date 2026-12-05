# TailScope

**The long-tail token radar for Solana Seeker.**
Majors apps show you the top 100. TailScope watches the other 17,900 —
discovery, wallet dust-scan and alerts for obscure Solana tokens, powered
by CoinGecko's coverage and signed in with your Solana wallet.

> Status: Day-1 scaffold. Scaffolded from the official Solana Mobile
> `kotlin-compose-minimal` template (native Kotlin + Jetpack Compose +
> Seeker Connect / Mobile Wallet Adapter). Wallet connect + sign-message
> flow is wired; CoinGecko features are under construction.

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

_(Placeholder — being built.)_

TailScope exists to surface CoinGecko's long-tail coverage on a phone:

- `GET /coins/markets` with deep paging (market-cap ranks ~100–2,000) for
  the long-tail discovery feed
- `GET /search/trending` and `GET /search` for discovery and search
- `GET /coins/{id}` and `GET /coins/{id}/market_chart` for token detail
  screens and sparklines
- `GET /simple/token_price/solana` (by contract/mint address) to price
  obscure SPL tokens found in the connected wallet ("dust scan")
- `GET /global` for the market header strip

**Key hygiene:** the CoinGecko API key never ships in the APK and is never
committed to this repo. The app calls a small TailScope proxy/backend we
control; the proxy holds the key (see `COINGECKO_API_KEY` in
`.env.example`) and forwards requests to CoinGecko. CoinGecko is
attributed wherever its data is shown.

## How Solana Mobile is used

_(Placeholder — wallet flow already wired from the template.)_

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
  - `app/src/main/java/com/tailscope/MainActivity.kt` — the
    `SeekerConnectButton` + `SeekerConnectDialogs` Compose UI.
- No transactions are sent in v1: sign-in + sign-message only. The wallet
  address is the user's identity; watchlist data stays local-first.

## Screenshots

_(Placeholder — 2–4 screenshots/GIFs to be added before submission.)_
