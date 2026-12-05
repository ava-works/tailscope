package com.tailscope.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.tailscope.data.CoinMarket
import com.tailscope.data.formatPct
import com.tailscope.data.formatUsd

val UpColor = Color(0xFF2E9E5B)
val DownColor = Color(0xFFD64545)

/**
 * Token icon: CoinGecko image via Coil when a URL is available, with the
 * letter-avatar as the loading/error/no-URL fallback.
 */
@Composable
fun TokenIcon(symbol: String, imageUrl: String?, sizeDp: Int = 36) {
    var failed by remember(imageUrl) { mutableStateOf(false) }
    if (imageUrl.isNullOrBlank() || failed) {
        Box(
            modifier = Modifier
                .size(sizeDp.dp)
                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = symbol.take(3).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
            )
        }
    } else {
        AsyncImage(
            model = imageUrl,
            contentDescription = "$symbol icon",
            onError = { failed = true },
            modifier = Modifier
                .size(sizeDp.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
        )
    }
}

@Composable
fun Attribution(modifier: Modifier = Modifier) {
    Text(
        text = "Data by CoinGecko",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(vertical = 8.dp),
    )
}

@Composable
fun Sparkline(prices: List<Double>, modifier: Modifier = Modifier, heightDp: Int = 40) {
    if (prices.size < 2) {
        Spacer(modifier = modifier.height(heightDp.dp))
        return
    }
    val up = prices.last() >= prices.first()
    val color = if (up) UpColor else DownColor
    Canvas(modifier = modifier.height(heightDp.dp)) {
        val min = prices.min()
        val max = prices.max()
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val stepX = size.width / (prices.size - 1)
        val path = Path()
        prices.forEachIndexed { i, p ->
            val x = i * stepX
            val y = size.height - ((p - min) / range * size.height * 0.9f).toFloat() - size.height * 0.05f
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color = color, style = Stroke(width = 2f))
        val last = prices.last()
        val ly = size.height - ((last - min) / range * size.height * 0.9f).toFloat() - size.height * 0.05f
        drawCircle(color, radius = 3f, center = Offset(size.width - 1f, ly))
    }
}

@Composable
fun CoinRow(
    coin: CoinMarket,
    isWatched: Boolean,
    onClick: () -> Unit,
    onToggleWatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TokenIcon(coin.symbol, coin.image)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${coin.name}  ·  ${coin.symbol.uppercase()}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = "Rank ${coin.marketCapRank?.toString() ?: "—"} · MCap ${formatUsd(coin.marketCap)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(text = formatUsd(coin.currentPrice), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = formatPct(coin.priceChange24hPct),
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    coin.priceChange24hPct == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    coin.priceChange24hPct >= 0 -> UpColor
                    else -> DownColor
                },
            )
        }
        IconButton(onClick = onToggleWatch) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = if (isWatched) "Remove from watchlist" else "Add to watchlist",
                tint = if (isWatched) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            )
        }
    }
}
