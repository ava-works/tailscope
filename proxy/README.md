# TailScope Proxy

A tiny, dependency-free (Python 3 stdlib only) backend that holds the
CoinGecko Pro API key **server-side** and forwards a whitelist of
endpoints for the TailScope Android app. The app ships with no API key;
it only knows this proxy's base URL. This satisfies the hackathon rule:
*no CoinGecko key in the APK, no key in any repo.*

## Run

```bash
export CG_API_KEY=<your CoinGecko Pro key>   # never commit this
python3 proxy.py                             # listens on :8787
# optional: PORT=9000 CG_BASE=https://pro-api.coingecko.com/api/v3
```

Health check: `GET /healthz` → `{"status":"ok",...}` (no key needed).

## What it does

- Adds the `x-cg-pro-api-key` header upstream; the key never leaves the host.
- **Whitelist only** — anything else returns `403`:
  - `GET /ping`
  - `GET /coins/markets`
  - `GET /coins/{id}` and `GET /coins/{id}/market_chart`
  - `GET /search`, `GET /search/trending`
  - `GET /simple/price`, `GET /simple/token_price/{platform}`
  - `GET /global`
  - `GET /onchain/simple/networks/{network}/token_price/{addresses}`
  - `GET /onchain/networks/{network}/tokens/multi/{addresses}` (token names/symbols/icons for the dust scan)
- **Short in-memory caching** to protect the rate limit: markets 60 s,
  simple/onchain price 30 s, trending 5 min, global/detail 120 s.
  Responses carry `X-TailScope-Cache: hit|miss`.
- Upstream errors (incl. CoinGecko 429s) are passed through with their
  status code so the app can back off and show cached data.

## Point the app at it

The app reads its proxy base URL from the `PROXY_BASE_URL` BuildConfig
field (Gradle property `tailscope.proxyBaseUrl`, default
`http://10.0.2.2:8787/` — the emulator's view of the host). For a real
device, run the proxy on a reachable host and rebuild with:

```bash
./gradlew assembleDebug -Ptailscope.proxyBaseUrl=https://your-proxy.example.com/
```

## Deployment status (Phase 3, 2026-12-05)

**Public deployment: BLOCKED on this VM — local-only for now.**

- The proxy itself runs on this VM under systemd
  (`tailscope-proxy.service`, enabled, `Restart=always`), listening on
  `:8787`, key supplied via an environment file outside any repo.
  Verified live: `/healthz` ok, `/coins/markets` returns real data,
  non-whitelisted paths return 403.
- A Cloudflare **quick tunnel** (`cloudflared tunnel --url
  http://localhost:8787`) was tried and **cannot work here**: the
  sandbox's egress is an HTTP CONNECT proxy only. Raw outbound TCP is
  intercepted and refused ("Other TCP connections is turned off for
  this assistant"), DNS resolves to fake IPs, and cloudflared's request
  to `api.trycloudflare.com` dies with "tls: first record does not
  look like a TLS handshake". The tunnel data plane (TCP/UDP 7844) has
  no path out. There is therefore **no public proxy URL** yet, and no
  cloudflared service was installed. (Note: even when a quick tunnel
  works, its `*.trycloudflare.com` URL lives only while that tunnel
  process runs.)
- **Best alternatives** (need an account / a normal-egress host — pick
  one before judges need access, i.e. well before Dec 15):
  1. **Free PaaS** (recommended): deploy this `proxy.py` (stdlib-only,
     zero dependencies) to Render / Fly.io / Railway as a tiny web
     service with `CG_API_KEY` set as a platform secret env var. Gives
     a stable `https://…` URL; rebuild the APK with
     `-Ptailscope.proxyBaseUrl=<that URL>`.
  2. **Named Cloudflare Tunnel** from a host with normal internet
     (e.g. Jason's Windows PC): stable URL, but the PC must stay on.
  3. Any small VPS: `python3 proxy.py` behind nginx/caddy + the same
     systemd unit pattern used here.
- Until one of those lands, builds bake in the emulator default
  `http://10.0.2.2:8787/` (host loopback), which is what the demo kit
  uses for recording.

## Test

```bash
curl localhost:8787/healthz
curl "localhost:8787/ping"
curl "localhost:8787/coins/markets?vs_currency=usd&per_page=3&page=6"
```
