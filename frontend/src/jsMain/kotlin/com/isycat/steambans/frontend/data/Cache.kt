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

    private fun readIndex(key: String): List<CacheIndexEntry> {
        return try {
            val raw = localStorage.getItem(key) ?: return emptyList()
            SteamJson.decodeFromString<List<CacheIndexEntry>>(raw)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun writeIndex(key: String, entries: List<CacheIndexEntry>) {
        try {
            localStorage.setItem(key, SteamJson.encodeToString(entries))
        } catch (_: Throwable) {
            // Ignore quota errors
        }
    }

    private fun addToIndex(indexKey: String, steamId: String, timestamp: Double) {
        val filtered = readIndex(indexKey).filter { it.id != steamId } + CacheIndexEntry(steamId, timestamp)
        writeIndex(indexKey, filtered)
    }

    private fun removeFromIndex(indexKey: String, steamId: String) {
        val filtered = readIndex(indexKey).filter { it.id != steamId }
        writeIndex(indexKey, filtered)
    }

    private fun evictOldest(indexKey: String, keyPrefix: String, count: Int) {
        try {
            val sorted = readIndex(indexKey).sortedBy { it.timestamp }
            val removeCount = min(count, sorted.size)
            for (i in 0 until removeCount) {
                localStorage.removeItem(keyPrefix + sorted[i].id)
            }
            writeIndex(indexKey, sorted.drop(removeCount))
        } catch (_: Throwable) {
            // Ignore
        }
    }

    fun setFriend(steamId64: String, friendData: FriendData) {
        try {
            val now = Date.now()
            val index = readIndex(CACHE_INDEX_KEY)
            if (index.size >= MAX_CACHE_ENTRIES) {
                val toEvict = max(1, floor(MAX_CACHE_ENTRIES * 0.1).toInt())
                evictOldest(CACHE_INDEX_KEY, CACHE_KEY_PREFIX, toEvict)
            }
            val entry = FriendCacheEntry(timestamp = now, data = friendData)
            localStorage.setItem(CACHE_KEY_PREFIX + steamId64, SteamJson.encodeToString(entry))
            addToIndex(CACHE_INDEX_KEY, steamId64, now)
        } catch (_: Throwable) {
            // Ignore storage errors
        }
    }

    fun getFriend(steamId64: String): FriendData? {
        return try {
            val raw = localStorage.getItem(CACHE_KEY_PREFIX + steamId64) ?: return null
            val entry = SteamJson.decodeFromString<FriendCacheEntry>(raw)
            if (Date.now() - entry.timestamp > CACHE_TTL_MS) {
                localStorage.removeItem(CACHE_KEY_PREFIX + steamId64)
                removeFromIndex(CACHE_INDEX_KEY, steamId64)
                return null
            }
            entry.data
        } catch (_: Throwable) {
            null
        }
    }

    fun getFriends(steamIds: List<String>): CachedFriendsLookup {
        val cached = linkedMapOf<String, FriendData>()
        val missing = mutableListOf<String>()
        for (id in steamIds) {
            val data = getFriend(id)
            if (data != null) {
                cached[id] = data
            } else {
                missing.add(id)
            }
        }
        return CachedFriendsLookup(cached = cached, missing = missing)
    }

    fun setFriendsList(steamId64: String, friends: List<Friend>) {
        try {
            val now = Date.now()
            val index = readIndex(CACHE_FRIENDSLIST_INDEX_KEY)
            if (index.size >= MAX_CACHE_ENTRIES) {
                val toEvict = max(1, floor(MAX_CACHE_ENTRIES * 0.1).toInt())
                evictOldest(CACHE_FRIENDSLIST_INDEX_KEY, CACHE_FRIENDSLIST_KEY_PREFIX, toEvict)
            }
            val entry = FriendsListCacheEntry(timestamp = now, data = friends)
            localStorage.setItem(CACHE_FRIENDSLIST_KEY_PREFIX + steamId64, SteamJson.encodeToString(entry))
            addToIndex(CACHE_FRIENDSLIST_INDEX_KEY, steamId64, now)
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
                removeFromIndex(CACHE_FRIENDSLIST_INDEX_KEY, steamId64)
                return null
            }
            entry.data
        } catch (_: Throwable) {
            null
        }
    }

    fun clearCache(): Int {
        return try {
            val friendIndex = readIndex(CACHE_INDEX_KEY)
            for (entry in friendIndex) {
                localStorage.removeItem(CACHE_KEY_PREFIX + entry.id)
            }
            localStorage.removeItem(CACHE_INDEX_KEY)

            val listIndex = readIndex(CACHE_FRIENDSLIST_INDEX_KEY)
            for (entry in listIndex) {
                localStorage.removeItem(CACHE_FRIENDSLIST_KEY_PREFIX + entry.id)
            }
            localStorage.removeItem(CACHE_FRIENDSLIST_INDEX_KEY)

            friendIndex.size + listIndex.size
        } catch (_: Throwable) {
            0
        }
    }
}
