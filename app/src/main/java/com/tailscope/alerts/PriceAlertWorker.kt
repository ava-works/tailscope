package com.tailscope.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.tailscope.MainActivity
import com.tailscope.data.TailScopeRepository
import com.tailscope.data.formatUsd
import java.util.concurrent.TimeUnit

/**
 * Periodic background price check: asks the repository whether any
 * watchlist alert thresholds were crossed (prices via the TailScope
 * proxy → CoinGecko) and posts a local notification per trigger.
 * Runs roughly hourly; failures (proxy offline etc.) retry quietly.
 */
class PriceAlertWorker(appContext: Context, params: WorkerParameters) :
    CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = TailScopeRepository(applicationContext)
        val triggered = runCatching { repo.checkAlerts() }.getOrElse { return Result.retry() }
        for (alert in triggered) {
            val direction = if (alert.above) "rose above" else "fell below"
            notify(
                id = alert.coinId.hashCode(),
                title = "${alert.symbol.uppercase()} alert",
                text = "${alert.symbol.uppercase()} $direction ${formatUsd(alert.threshold)} " +
                    "— now ${formatUsd(alert.price)}. Data by CoinGecko.",
            )
        }
        return Result.success()
    }

    private fun notify(id: Int, title: String, text: String) {
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Price alerts", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "TailScope watchlist price alerts" }
            )
        }
        val intent = Intent(applicationContext, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            applicationContext, id, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(id, notification) }
    }

    companion object {
        const val CHANNEL_ID = "tailscope_price_alerts"
        private const val WORK_NAME = "tailscope_price_alerts"

        /** Enqueue the hourly check (idempotent). Call when an alert is set. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<PriceAlertWorker>(1, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
        }
    }
}
