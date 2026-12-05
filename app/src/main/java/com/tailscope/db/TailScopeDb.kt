package com.tailscope.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

/** Cached `/coins/markets` row (Room is the offline source for the feed). */
@Entity(tableName = "cached_coins")
data class CachedCoinEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val name: String,
    val image: String?,
    val currentPrice: Double?,
    val marketCap: Double?,
    val marketCapRank: Int?,
    val priceChange24hPct: Double?,
    val totalVolume: Double?,
    val sparklineCsv: String,
    val fetchedAt: Long,
)

/** A starred coin, optionally with price-alert thresholds. */
@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val coinId: String,
    val symbol: String,
    val name: String,
    val addedAt: Long,
    val alertAbove: Double? = null,
    val alertBelow: Double? = null,
    val lastAlertedAt: Long = 0L,
)

@Dao
interface CachedCoinDao {
    @Query("SELECT * FROM cached_coins ORDER BY marketCapRank ASC")
    fun observeAll(): Flow<List<CachedCoinEntity>>

    @Query("SELECT * FROM cached_coins ORDER BY marketCapRank ASC")
    suspend fun getAll(): List<CachedCoinEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(coins: List<CachedCoinEntity>)

    @Query("DELETE FROM cached_coins")
    suspend fun clear()
}

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlist")
    suspend fun getAll(): List<WatchlistEntity>

    @Query("SELECT * FROM watchlist WHERE coinId = :coinId")
    suspend fun get(coinId: String): WatchlistEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE coinId = :coinId")
    suspend fun remove(coinId: String)

    @Query("UPDATE watchlist SET lastAlertedAt = :ts WHERE coinId = :coinId")
    suspend fun markAlerted(coinId: String, ts: Long)
}

@Database(
    entities = [CachedCoinEntity::class, WatchlistEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class TailScopeDb : RoomDatabase() {
    abstract fun cachedCoins(): CachedCoinDao
    abstract fun watchlist(): WatchlistDao
}
