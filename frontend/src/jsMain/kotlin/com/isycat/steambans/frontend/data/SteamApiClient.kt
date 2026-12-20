package com.isycat.steambans.frontend.data

import com.isycat.steambans.shared.model.AliasesResponse
import com.isycat.steambans.shared.model.BanInfo
import com.isycat.steambans.shared.model.Friend
import com.isycat.steambans.shared.model.FriendsListResponse
import com.isycat.steambans.shared.model.OwnedGamesResponse
import com.isycat.steambans.shared.model.PlayerBansResponse
import com.isycat.steambans.shared.model.PlayerSummariesResponse
import com.isycat.steambans.shared.model.ResolveVanityResponse
import com.isycat.steambans.shared.model.SteamJson
import com.isycat.steambans.shared.model.SteamPlayer
import kotlinx.browser.window
import kotlinx.coroutines.async
import kotlinx.coroutines.await
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.w3c.fetch.Response

private external fun encodeURIComponent(str: String): String

object SteamApiClient {
    private const val API_BASE = "/steamapi"
    // Valve's GetPlayerSummaries/v0002 and GetPlayerBans/v1 both accept up to 100 SteamIDs per request.
    private const val BATCH_SIZE = 100
    private const val MAX_CONCURRENT_BATCHES = 4
    private const val CS2_APP_ID = 730

    private suspend fun safeFetch(url: String): Response {
        return try {
            window.fetch(url).await()
        } catch (err: Throwable) {
            val msg = err.message ?: ""
            if (msg.contains("fetch", ignoreCase = true) || msg.contains("network", ignoreCase = true)) {
                throw IllegalStateException(
                    "Unable to connect to backend server. Please check if the server is running.",
                )
            }
            throw err
        }
    }

    private fun checkBackendAvailability(res: Response) {
        val status = res.status.toInt()
        if (!res.ok && status == 429) {
            throw IllegalStateException(
                "Too many requests. Please wait a moment and try again.",
            )
        }
        if (!res.ok && (status == 502 || status == 503 || status == 504)) {
            throw IllegalStateException(
                "Unable to connect to backend server. The server may be down or unavailable.",
            )
        }
    }

    data class AliasesFetchResult(
        val aliases: List<String>,
        val ok: Boolean = true,
        val rateLimited: Boolean = false,
    )

    suspend fun resolveVanityUrlOrNull(vanityName: String): String? {
        val res = safeFetch("$API_BASE/ISteamUser/ResolveVanityURL/v0001/?vanityurl=${encodeURIComponent(vanityName)}")
        checkBackendAvailability(res)
        if (!res.ok) throw IllegalStateException("Failed to resolve vanity name: ${res.statusText}")

        val data = SteamJson.decodeFromString<ResolveVanityResponse>(res.text().await())
        val resolvedId = data.response.steamid
        if (data.response.success != 1 || resolvedId.isNullOrEmpty()) {
            return null
        }
        return resolvedId
    }

    suspend fun resolveVanityUrl(vanityName: String): String {
        return resolveVanityUrlOrNull(vanityName)
            ?: throw IllegalStateException("Vanity name not found")
    }

    suspend fun getPlayerSummaryOrNull(steamId64: String): SteamPlayer? {
        val res = safeFetch("$API_BASE/ISteamUser/GetPlayerSummaries/v0002/?steamids=${encodeURIComponent(steamId64)}")
        checkBackendAvailability(res)
        if (!res.ok) throw IllegalStateException("Failed to fetch player summary: ${res.statusText}")

        val data = SteamJson.decodeFromString<PlayerSummariesResponse>(res.text().await())
        return data.response.players.firstOrNull()
    }

    suspend fun getPlayerSummary(steamId64: String): SteamPlayer {
        return getPlayerSummaryOrNull(steamId64)
            ?: throw IllegalStateException("Player not found")
    }

    suspend fun getRecentNamesResult(steamId64: String): AliasesFetchResult {
        return try {
            val res = safeFetch("$API_BASE/ISteamUser/GetPlayerAliases/v1/?steamid=${encodeURIComponent(steamId64)}")
            val status = res.status.toInt()
            if (status == 429) {
                return AliasesFetchResult(emptyList(), ok = false, rateLimited = true)
            }
            if (!res.ok) {
                return AliasesFetchResult(emptyList(), ok = false)
            }
            val data = SteamJson.decodeFromString<AliasesResponse>(res.text().await())
            AliasesFetchResult(aliases = data.response.aliases, ok = true)
        } catch (_: Throwable) {
            AliasesFetchResult(emptyList(), ok = false)
        }
    }

    suspend fun getRecentNames(steamId64: String): List<String> {
        return getRecentNamesResult(steamId64).aliases
    }

    suspend fun getPlayerBans(steamId64: String): BanInfo {
        val res = safeFetch("$API_BASE/ISteamUser/GetPlayerBans/v1/?steamids=${encodeURIComponent(steamId64)}")
        checkBackendAvailability(res)
        if (!res.ok) throw IllegalStateException("Failed to fetch player bans: ${res.statusText}")

        val data = SteamJson.decodeFromString<PlayerBansResponse>(res.text().await())
        return data.players.firstOrNull()
            ?: throw IllegalStateException("Ban info not found")
    }

    suspend fun getFriendsList(steamId64: String): List<Friend> {
        val cached = SteamCache.getFriendsList(steamId64)
        if (cached != null) return cached

        val res = safeFetch("$API_BASE/ISteamUser/GetFriendList/v0001/?steamid=${encodeURIComponent(steamId64)}&relationship=friend")
        checkBackendAvailability(res)

        if (!res.ok) {
            if (res.status.toInt() == 401) {
                SteamCache.setFriendsList(steamId64, emptyList())
                throw IllegalStateException("Friends list is private")
            }
            throw IllegalStateException("Failed to fetch friends list: ${res.statusText}")
        }

        val data = SteamJson.decodeFromString<FriendsListResponse>(res.text().await())
        val friends = data.friendslist?.friends.orEmpty()
        SteamCache.setFriendsList(steamId64, friends)
        return friends
    }

    private suspend fun <T> fetchBatchesBounded(
        steamIds: List<String>,
        fetchChunk: suspend (List<String>) -> List<T>,
    ): List<T> = coroutineScope {
        val uniqueIds = steamIds.distinct()
        if (uniqueIds.isEmpty()) return@coroutineScope emptyList()
        val chunks = uniqueIds.chunked(BATCH_SIZE)
        if (chunks.size <= MAX_CONCURRENT_BATCHES) {
            return@coroutineScope chunks.map { chunk ->
                async { fetchChunk(chunk) }
            }.awaitAll().flatten()
        }

        val results = arrayOfNulls<List<T>>(chunks.size)
        var nextIndex = 0
        val workerCount = minOf(MAX_CONCURRENT_BATCHES, chunks.size)
        List(workerCount) {
            async {
                while (true) {
                    val idx = nextIndex
                    if (idx >= chunks.size) break
                    nextIndex = idx + 1
                    results[idx] = fetchChunk(chunks[idx])
                }
            }
        }.awaitAll()

        val combined = mutableListOf<T>()
        for (list in results) {
            if (list != null) combined.addAll(list)
        }
        combined
    }

    suspend fun getPlayersBatch(steamIds: List<String>): List<SteamPlayer> {
        return fetchBatchesBounded(steamIds) { chunk ->
            val encodedIds = chunk.joinToString(",") { encodeURIComponent(it) }
            val res = safeFetch("$API_BASE/ISteamUser/GetPlayerSummaries/v0002/?steamids=$encodedIds")
            if (!res.ok) return@fetchBatchesBounded emptyList()
            val data = SteamJson.decodeFromString<PlayerSummariesResponse>(res.text().await())
            data.response.players
        }
    }

    suspend fun getBansBatch(steamIds: List<String>): List<BanInfo> {
        return fetchBatchesBounded(steamIds) { chunk ->
            val encodedIds = chunk.joinToString(",") { encodeURIComponent(it) }
            val res = safeFetch("$API_BASE/ISteamUser/GetPlayerBans/v1/?steamids=$encodedIds")
            if (!res.ok) return@fetchBatchesBounded emptyList()
            val data = SteamJson.decodeFromString<PlayerBansResponse>(res.text().await())
            data.players
        }
    }

    suspend fun getCs2Playtime(steamId64: String): Int? {
        return try {
            val url =
                "$API_BASE/IPlayerService/GetOwnedGames/v1/?steamid=${encodeURIComponent(steamId64)}&appids_filter%5B0%5D=$CS2_APP_ID&include_played_free_games=1"
            val res = safeFetch(url)
            checkBackendAvailability(res)
            if (!res.ok) return null

            val data = SteamJson.decodeFromString<OwnedGamesResponse>(res.text().await())
            data.response.games.firstOrNull { it.appid == CS2_APP_ID }?.playtimeForever
        } catch (_: Throwable) {
            null
        }
    }
}
