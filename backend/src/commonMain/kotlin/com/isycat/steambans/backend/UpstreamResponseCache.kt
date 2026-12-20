package com.isycat.steambans.backend

import io.ktor.http.HttpStatusCode
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bounded, coroutine-safe in-memory LRU cache with singleflight (in-flight request coalescing)
 * for upstream Steam API / Steam Community HTTP responses.
 *
 * Designed for low-memory Cloud Run instances (128 MiB): caps both entry count and body length.
 */
class UpstreamResponseCache(
    private val maxEntries: Int = 512,
    private val maxBodyChars: Int = 131_072, // 128 KiB per entry
    private val clockMs: () -> Long = { getTimeMillis() },
) {
    private data class CacheEntry(
        val result: UpstreamResult.HttpResult,
        val expiresAtMs: Long,
    )

    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, CacheEntry>()
    private val inFlight = HashMap<String, CompletableDeferred<UpstreamResult>>()

    suspend fun getOrFetch(
        key: String,
        ttlMs: Long,
        isCacheable: (UpstreamResult.HttpResult) -> Boolean = { it.status == HttpStatusCode.OK },
        fetcher: suspend () -> UpstreamResult,
    ): UpstreamResult {
        val now = clockMs()
        var isOwner = false

        val deferred: CompletableDeferred<UpstreamResult> = mutex.withLock {
            if (ttlMs > 0L) {
                val cached = entries[key]
                if (cached != null) {
                    if (now < cached.expiresAtMs) {
                        // Move to most-recently-used position
                        entries.remove(key)
                        entries[key] = cached
                        return cached.result
                    } else {
                        entries.remove(key)
                    }
                }
            }

            val existing = inFlight[key]
            if (existing != null) {
                existing
            } else {
                isOwner = true
                CompletableDeferred<UpstreamResult>().also { inFlight[key] = it }
            }
        }

        if (!isOwner) {
            return deferred.await()
        }

        return try {
            val result = fetcher()
            mutex.withLock {
                inFlight.remove(key)
                if (ttlMs > 0L && result is UpstreamResult.HttpResult && isCacheable(result)) {
                    if (result.body.length <= maxBodyChars && maxEntries > 0) {
                        val nowStore = clockMs()
                        // Evict expired entries first, then oldest LRU entry if still at capacity
                        if (entries.size >= maxEntries && !entries.containsKey(key)) {
                            val expiredKeys = entries.entries
                                .filter { nowStore >= it.value.expiresAtMs }
                                .map { it.key }
                            for (expired in expiredKeys) {
                                entries.remove(expired)
                            }
                            while (entries.size >= maxEntries) {
                                val oldestKey = entries.keys.firstOrNull() ?: break
                                entries.remove(oldestKey)
                            }
                        }
                        entries.remove(key)
                        entries[key] = CacheEntry(result, nowStore + ttlMs)
                    }
                }
            }
            deferred.complete(result)
            result
        } catch (e: Throwable) {
            mutex.withLock {
                inFlight.remove(key)
            }
            deferred.completeExceptionally(e)
            throw e
        }
    }
}

internal data class CachedStaticAsset(
    val bytes: ByteArray,
    val etag: String,
)

/**
 * Bounded, coroutine-safe in-memory cache for static assets served from `STATIC_DIR`.
 * Eliminates per-request disk I/O and computes strong FNV-1a ETags for 304 revalidation.
 */
internal class StaticAssetCache(
    private val maxEntries: Int = 64,
    private val maxFileBytes: Int = 4 * 1024 * 1024, // 4 MiB
) {
    private val mutex = Mutex()
    private val assets = LinkedHashMap<String, CachedStaticAsset>()

    suspend fun getOrLoad(fullPath: String): CachedStaticAsset? {
        mutex.withLock {
            assets[fullPath]?.let { return it }
        }
        val bytes = readFileBytes(fullPath) ?: return null
        val asset = CachedStaticAsset(
            bytes = bytes,
            etag = computeEtag(bytes),
        )
        if (bytes.size <= maxFileBytes && maxEntries > 0) {
            mutex.withLock {
                if (assets.size >= maxEntries && !assets.containsKey(fullPath)) {
                    val oldestKey = assets.keys.firstOrNull()
                    if (oldestKey != null) assets.remove(oldestKey)
                }
                assets[fullPath] = asset
            }
        }
        return asset
    }

    companion object {
        private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325
        private const val FNV_PRIME: Long = 1099511628211L // 0x100000001b3

        internal fun computeEtag(bytes: ByteArray): String {
            var hash = FNV_OFFSET_BASIS
            for (b in bytes) {
                hash = hash xor (b.toLong() and 0xFFL)
                hash *= FNV_PRIME
            }
            val hex = hash.toULong().toString(16)
            return "\"${bytes.size.toString(16)}-$hex\""
        }

        internal fun matchesIfNoneMatch(headerValue: String?, etag: String): Boolean {
            if (headerValue.isNullOrBlank()) return false
            val trimmed = headerValue.trim()
            if (trimmed == "*") return true
            return trimmed.split(',').any { candidate ->
                val token = candidate.trim().removePrefix("W/").trim()
                token == etag
            }
        }
    }
}
