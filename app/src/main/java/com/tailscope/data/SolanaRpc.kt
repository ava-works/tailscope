package com.tailscope.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class TokenAccount(val mint: String, val uiAmount: Double, val decimals: Int)

/**
 * Minimal Solana JSON-RPC client (public mainnet endpoint) used by the
 * wallet dust scan: native SOL balance + SPL token accounts by owner.
 */
class SolanaRpc(private val endpoint: String = "https://api.mainnet-beta.solana.com") {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private suspend fun rpc(method: String, params: JSONArray): JSONObject = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", method)
            .put("params", params)
        val req = Request.Builder().url(endpoint)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw IllegalStateException("Solana RPC HTTP ${resp.code}")
            JSONObject(body)
        }
    }

    suspend fun solBalanceLamports(owner: String): Long {
        val result = rpc("getBalance", JSONArray().put(owner))
        return result.optJSONObject("result")?.optLong("value") ?: 0L
    }

    suspend fun tokenAccounts(owner: String): List<TokenAccount> {
        val filter = JSONObject().put(
            "programId", "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
        )
        val config = JSONObject()
            .put("encoding", "jsonParsed")
        val params = JSONArray().put(owner).put(filter).put(config)
        val result = rpc("getTokenAccountsByOwner", params)
        val values = result.optJSONObject("result")?.optJSONArray("value") ?: return emptyList()
        val out = mutableListOf<TokenAccount>()
        for (i in 0 until values.length()) {
            val parsed = values.optJSONObject(i)
                ?.optJSONObject("account")?.optJSONObject("data")?.optJSONObject("parsed")
                ?.optJSONObject("info") ?: continue
            val amount = parsed.optJSONObject("tokenAmount") ?: continue
            val ui = amount.optDouble("uiAmount", 0.0)
            if (ui <= 0.0) continue
            out += TokenAccount(
                mint = parsed.optString("mint"),
                uiAmount = ui,
                decimals = amount.optInt("decimals"),
            )
        }
        return out
    }
}
