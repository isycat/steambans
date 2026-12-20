package com.isycat.steambans.frontend.data

import com.isycat.steambans.shared.model.Friend
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.SteamJson
import kotlinx.browser.localStorage
import kotlinx.serialization.Serializable
import kotlin.js.Date
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

@Serializable
private data class FriendCacheEntry(
    val timestamp: Double,
    val data: FriendData,
)

@Serializable
private data class FriendsListCacheEntry(
    val timestamp: Double,
    val data: List<Friend>,
)

@Serializable
private data class CacheIndexEntry(
    val id: String,
    val timestamp: Double,
)

data class CachedFriendsLookup(
    val cached: Map<String, FriendData>,
    val missing: List<String>,
)

/**
 * Client-side localStorage cache with 24-hour TTL, 5000 entry LRU cap, and automatic versioning.
 * Increment CACHE_VERSION whenever the cache schema changes.
 */
object SteamCache {
    // Version 3: matches existing schema (friends + friends lists caching)
    // Version 4: Added friend recentNames and aliasesLoaded for two-way smurf matching
    private const val CACHE_VERSION = 4
    private const val CACHE_VERSION_KEY = "steamcache_version"
    private const val CACHE_KEY_PREFIX = "steamcache_friend_"
    private const val CACHE_FRIENDSLIST_KEY_PREFIX = "steamcache_friendslist_"
    private const val CACHE_INDEX_KEY = "steamcache_index"
    private const val CACHE_FRIENDSLIST_INDEX_KEY = "steamcache_friendslist_index"
    private const val CACHE_TTL_MS = 24.0 * 60.0 * 60.0 * 1000.0
    private const val MAX_CACHE_ENTRIES = 5000

    private var friendIndexCache: LinkedHashMap<String, Double>? = null
    private var friendsListIndexCache: LinkedHashMap<String, Double>? = null

    init {
        checkCacheVersion()
    }

    private fun checkCacheVersion() {
        try {
            val stored = localStorage.getItem(CACHE_VERSION_KEY)
            val current = CACHE_VERSION.toString()
            if (stored != current) {
                clearCache()
                localStorage.setItem(CACHE_VERSION_KEY, current)
            }
        } catch (_: Throwable) {
            // Ignore localStorage restrictions
        }
    }

    private fun readIndexFromStorage(key: String): LinkedHashMap<String, Double> {
        val map = LinkedHashMap<String, Double>()
        try {
            val raw = localStorage.getItem(key) ?: return map
            val entries = SteamJson.decodeFromString<List<CacheIndexEntry>>(raw)
            for (entry in entries.sortedBy { it.timestamp }) {
                map[entry.id] = entry.timestamp
            }
        } catch (_: Throwable) {
            // Ignore corrupt index
        }
        return map
    }

    private fun getFriendIndex(): LinkedHashMap<String, Double> {
        return friendIndexCache ?: readIndexFromStorage(CACHE_INDEX_KEY).also { friendIndexCache = it }
    }

    private fun getFriendsListIndex(): LinkedHashMap<String, Double> {
        return friendsListIndexCache
            ?: readIndexFromStorage(CACHE_FRIENDSLIST_INDEX_KEY).also { friendsListIndexCache = it }
    }

    private fun flushIndex(key: String, index: LinkedHashMap<String, Double>) {
        try {
            val serialized = index.entries.map { CacheIndexEntry(it.key, it.value) }
            localStorage.setItem(key, SteamJson.encodeToString(serialized))
        } catch (_: Throwable) {
            // Ignore quota errors
        }
    }

    private fun evictOldest(index: LinkedHashMap<String, Double>, keyPrefix: String, count: Int) {
        val removeCount = min(count, index.size)
        if (removeCount <= 0) return
        val iter = index.entries.iterator()
        var removed = 0
        while (iter.hasNext() && removed < removeCount) {
            val entry = iter.next()
            try {
                localStorage.removeItem(keyPrefix + entry.key)
            } catch (_: Throwable) {
                // Ignore
            }
            iter.remove()
            removed++
        }
    }

    private fun writeItemWithQuotaRecovery(
        storageKey: String,
        payload: String,
        index: LinkedHashMap<String, Double>,
        indexKey: String,
        keyPrefix: String,
    ): Boolean {
        return try {
            localStorage.setItem(storageKey, payload)
            true
        } catch (_: Throwable) {
            // Quota likely exceeded — evict oldest 10% and retry once
            val toEvict = max(1, floor(max(10, index.size) * 0.1).toInt())
            evictOldest(index, keyPrefix, toEvict)
            flushIndex(indexKey, index)
            try {
                localStorage.setItem(storageKey, payload)
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    fun setFriend(steamId64: String, friendData: FriendData) {
        setFriends(mapOf(steamId64 to friendData))
    }

    /**
     * Batch-writes multiple friends into localStorage while updating and flushing the LRU index once.
     */
    fun setFriends(entries: Map<String, FriendData>) {
        if (entries.isEmpty()) return
        try {
            val now = Date.now()
            val index = getFriendIndex()
            val projectedSize = index.size + entries.size
            if (projectedSize > MAX_CACHE_ENTRIES) {
                val minEvict = max(1, floor(MAX_CACHE_ENTRIES * 0.1).toInt())
                val overflow = projectedSize - MAX_CACHE_ENTRIES
                evictOldest(index, CACHE_KEY_PREFIX, max(minEvict, overflow))
            }

            var anyWritten = false
            for ((steamId64, friendData) in entries) {
                val entry = FriendCacheEntry(timestamp = now, data = friendData)
                val payload = SteamJson.encodeToString(entry)
                val stored = writeItemWithQuotaRecovery(
                    storageKey = CACHE_KEY_PREFIX + steamId64,
                    payload = payload,
                    index = index,
                    indexKey = CACHE_INDEX_KEY,
                    keyPrefix = CACHE_KEY_PREFIX,
                )
                if (stored) {
                    index.remove(steamId64)
                    index[steamId64] = now
                    anyWritten = true
                }
            }
            if (anyWritten) {
                flushIndex(CACHE_INDEX_KEY, index)
            }
        } catch (_: Throwable) {
            // Ignore storage errors
        }
    }

    fun getFriend(steamId64: String): FriendData? {
        val now = Date.now()
        val result = readFriendUnflushed(steamId64, now)
        if (result.expired) {
            val index = getFriendIndex()
            if (index.remove(steamId64) != null) {
                flushIndex(CACHE_INDEX_KEY, index)
            }
        }
        return result.data
    }

    private data class FriendReadResult(
        val data: FriendData?,
        val expired: Boolean = false,
    )

    private fun readFriendUnflushed(steamId64: String, now: Double): FriendReadResult {
        return try {
            val raw = localStorage.getItem(CACHE_KEY_PREFIX + steamId64) ?: return FriendReadResult(null)
            val entry = SteamJson.decodeFromString<FriendCacheEntry>(raw)
            if (now - entry.timestamp > CACHE_TTL_MS) {
                localStorage.removeItem(CACHE_KEY_PREFIX + steamId64)
                return FriendReadResult(null, expired = true)
            }
            FriendReadResult(entry.data)
        } catch (_: Throwable) {
            FriendReadResult(null)
        }
    }

    fun getFriends(steamIds: List<String>): CachedFriendsLookup {
        val cached = linkedMapOf<String, FriendData>()
        val missing = mutableListOf<String>()
        val now = Date.now()
        var indexDirty = false

        for (id in steamIds) {
            val result = readFriendUnflushed(id, now)
            if (result.data != null) {
                cached[id] = result.data
            } else {
                missing.add(id)
                if (result.expired) {
                    if (getFriendIndex().remove(id) != null) {
                        indexDirty = true
                    }
                }
            }
        }
        if (indexDirty) {
            flushIndex(CACHE_INDEX_KEY, getFriendIndex())
        }
        return CachedFriendsLookup(cached = cached, missing = missing)
    }

    fun setFriendsList(steamId64: String, friends: List<Friend>) {
        try {
            val now = Date.now()
            val index = getFriendsListIndex()
            if (index.size >= MAX_CACHE_ENTRIES && !index.containsKey(steamId64)) {
                val toEvict = max(1, floor(MAX_CACHE_ENTRIES * 0.1).toInt())
                evictOldest(index, CACHE_FRIENDSLIST_KEY_PREFIX, toEvict)
            }
            val entry = FriendsListCacheEntry(timestamp = now, data = friends)
            val payload = SteamJson.encodeToString(entry)
            val stored = writeItemWithQuotaRecovery(
                storageKey = CACHE_FRIENDSLIST_KEY_PREFIX + steamId64,
                payload = payload,
                index = index,
                indexKey = CACHE_FRIENDSLIST_INDEX_KEY,
                keyPrefix = CACHE_FRIENDSLIST_KEY_PREFIX,
            )
            if (stored) {
                index.remove(steamId64)
                index[steamId64] = now
                flushIndex(CACHE_FRIENDSLIST_INDEX_KEY, index)
            }
        } catch (_: Throwable) {
            // Ignore storage errors
        }
    }

    fun getFriendsList(steamId64: String): List<Friend>? {
        return try {
            val raw = localStorage.getItem(CACHE_FRIENDSLIST_KEY_PREFIX + steamId64) ?: return null
            val entry = SteamJson.decodeFromString<FriendsListCacheEntry>(raw)
            if (Date.now() - entry.timestamp > CACHE_TTL_MS) {
                localStorage.removeItem(CACHE_FRIENDSLIST_KEY_PREFIX + steamId64)
                val index = getFriendsListIndex()
                if (index.remove(steamId64) != null) {
                    flushIndex(CACHE_FRIENDSLIST_INDEX_KEY, index)
                }
                return null
            }
            entry.data
        } catch (_: Throwable) {
            null
        }
    }

    fun clearCache(): Int {
        return try {
            val friendIndex = getFriendIndex()
            val friendCount = friendIndex.size
            for (id in friendIndex.keys) {
                localStorage.removeItem(CACHE_KEY_PREFIX + id)
            }
            friendIndex.clear()
            localStorage.removeItem(CACHE_INDEX_KEY)

            val listIndex = getFriendsListIndex()
            val listCount = listIndex.size
            for (id in listIndex.keys) {
                localStorage.removeItem(CACHE_FRIENDSLIST_KEY_PREFIX + id)
            }
            listIndex.clear()
            localStorage.removeItem(CACHE_FRIENDSLIST_INDEX_KEY)

            friendCount + listCount
        } catch (_: Throwable) {
            0
        }
    }
}
