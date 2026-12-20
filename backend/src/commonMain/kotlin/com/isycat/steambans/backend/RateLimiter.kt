package com.isycat.steambans.backend

import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.ceil
import kotlin.math.min

internal data class RateLimitDecision(
    val allowed: Boolean,
    val retryAfterSeconds: Int = 0,
)

/**
 * Coroutine-safe, bounded-memory per-IP token bucket rate limiter to protect the backend's
 * Steam API key quota against scraping and burst abuse on unauthenticated Cloud Run instances.
 */
internal class IpRateLimiter(
    private val burst: Int,
    private val refillPerSecond: Double,
    private val maxTrackedIps: Int = 2048,
    private val clockMs: () -> Long = { getTimeMillis() },
) {
    private data class Bucket(
        var tokens: Double,
        var lastRefillMs: Long,
    )

    private val mutex = Mutex()
    private val buckets = LinkedHashMap<String, Bucket>()

    suspend fun tryAcquire(clientKey: String): RateLimitDecision {
        if (burst <= 0 || refillPerSecond <= 0.0) {
            return RateLimitDecision(allowed = true)
        }

        val now = clockMs()
        return mutex.withLock {
            val existing = buckets.remove(clientKey)
            val bucket = if (existing != null) {
                val elapsedSec = ((now - existing.lastRefillMs).coerceAtLeast(0L)).toDouble() / 1000.0
                if (elapsedSec > 0.0) {
                    existing.tokens = min(burst.toDouble(), existing.tokens + elapsedSec * refillPerSecond)
                    existing.lastRefillMs = now
                }
                existing
            } else {
                if (buckets.size >= maxTrackedIps) {
                    val oldestKey = buckets.keys.firstOrNull()
                    if (oldestKey != null) buckets.remove(oldestKey)
                }
                Bucket(tokens = burst.toDouble(), lastRefillMs = now)
            }

            val decision = if (bucket.tokens >= 1.0) {
                bucket.tokens -= 1.0
                RateLimitDecision(allowed = true)
            } else {
                val deficit = 1.0 - bucket.tokens
                val retrySec = ceil(deficit / refillPerSecond).toInt().coerceAtLeast(1)
                RateLimitDecision(allowed = false, retryAfterSeconds = retrySec)
            }

            buckets[clientKey] = bucket
            decision
        }
    }
}
