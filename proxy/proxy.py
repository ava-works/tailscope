#!/usr/bin/env python3
"""TailScope CoinGecko proxy.

A tiny, dependency-free (Python stdlib only) backend that holds the
CoinGecko Pro API key server-side and forwards a whitelist of endpoints
for the TailScope Android app. The app ships with NO API key; it only
knows this proxy's base URL.

Config (environment):
  CG_API_KEY   CoinGecko Pro API key (required). Never hardcode it.
  PORT         Listen port (default 8787).
  CG_BASE      Upstream base (default https://pro-api.coingecko.com/api/v3)

Run:
  CG_API_KEY=... python3 proxy.py
"""
import hashlib
import json
import os
import re
import sys
import time
import urllib.request
import urllib.error
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

API_KEY = os.environ.get("CG_API_KEY", "")
PORT = int(os.environ.get("PORT", "8787"))
CG_BASE = os.environ.get("CG_BASE", "https://pro-api.coingecko.com/api/v3").rstrip("/")

if not API_KEY:
    print("ERROR: CG_API_KEY environment variable is required.", file=sys.stderr)
    sys.exit(1)

# Whitelist of upstream paths (regex, matched against the path after /api/v3).
# Anything not listed gets a 403 from the proxy.
ALLOWED = [
    re.compile(r"^/ping$"),
    re.compile(r"^/coins/markets$"),
    re.compile(r"^/coins/[a-z0-9\-_]+$"),                       # /coins/{id}
    re.compile(r"^/coins/[a-z0-9\-_]+/market_chart$"),          # /coins/{id}/market_chart
    re.compile(r"^/search$"),
    re.compile(r"^/search/trending$"),
    re.compile(r"^/simple/price$"),
    re.compile(r"^/simple/token_price/[a-z0-9\-_]+$"),          # /simple/token_price/{platform}
    re.compile(r"^/global$"),
    re.compile(r"^/onchain/simple/networks/[a-z0-9\-_]+/token_price/[A-Za-z0-9%,]+$"),
    re.compile(r"^/onchain/networks/[a-z0-9\-_]+/tokens/multi/[A-Za-z0-9%,]+$"),  # token info (names/symbols/icons) for up to 30 addresses
]

# Per-path cache TTLs (seconds). Markets move fast; detail slower.
def ttl_for(path: str) -> int:
    if path.startswith("/coins/markets"):
        return 60
    if path.startswith("/simple/"):
        return 30
    if path.startswith("/onchain/simple/"):
        return 30
    if path.startswith("/search/trending"):
        return 300
    if "/tokens/multi/" in path:
        return 300
    if path.startswith("/global"):
        return 120
    return 120

_cache: dict[str, tuple[float, int, bytes]] = {}

def cache_key(path: str, query: str) -> str:
    return hashlib.sha256(f"{path}?{query}".encode()).hexdigest()

def fetch_upstream(path: str, query: str) -> tuple[int, bytes]:
    url = f"{CG_BASE}{path}"
    if query:
        url += f"?{query}"
    req = urllib.request.Request(url, headers={
        "x-cg-pro-api-key": API_KEY,
        "Accept": "application/json",
        "User-Agent": "TailScopeProxy/1.0",
    })
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as e:
        return e.code, e.read()
    except Exception as e:  # network hiccup etc.
        body = json.dumps({"error": "upstream_unreachable", "detail": str(e)}).encode()
        return 502, body

class Handler(BaseHTTPRequestHandler):
    def log_message(self, fmt, *args):  # quieter logs, no query secrets anyway
        sys.stderr.write("%s - %s\n" % (self.address_string(), fmt % args))

    def do_GET(self):
        parsed = urlparse(self.path)
        path, query = parsed.path, parsed.query
        if path == "/healthz":
            return self._send(200, b'{"status":"ok","service":"tailscope-proxy"}')
        if not any(rx.match(path) for rx in ALLOWED):
            return self._send(403, json.dumps(
                {"error": "endpoint_not_whitelisted", "path": path}).encode())
        key = cache_key(path, query)
        now = time.time()
        hit = _cache.get(key)
        if hit and now - hit[0] < ttl_for(path):
            return self._send(hit[1], hit[2], cached=True)
        status, body = fetch_upstream(path, query)
        if status == 200:
            _cache[key] = (now, status, body)
        return self._send(status, body, cached=False)

    def _send(self, status: int, body: bytes, cached: bool = False):
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("X-TailScope-Cache", "hit" if cached else "miss")
        self.end_headers()
        self.wfile.write(body)

if __name__ == "__main__":
    server = ThreadingHTTPServer(("0.0.0.0", PORT), Handler)
    print(f"TailScope proxy listening on :{PORT}, upstream {CG_BASE}")
    server.serve_forever()
