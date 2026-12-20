package com.isycat.steambans.frontend.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.isycat.steambans.frontend.components.NetworkGraph
import com.isycat.steambans.frontend.data.D3Loader
import com.isycat.steambans.frontend.data.SteamApiClient
import com.isycat.steambans.frontend.data.SteamCache
import com.isycat.steambans.frontend.state.M3ResponsiveState
import com.isycat.steambans.shared.logic.SmurfMatcher
import com.isycat.steambans.shared.logic.SteamInputParser
import com.isycat.steambans.shared.model.BanInfo
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import kotlinx.browser.window
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

private const val FOF_FETCH_CONCURRENCY = 3

@Composable
fun NetworkPage(responsive: M3ResponsiveState) {
    var isLoading by remember { mutableStateOf(true) }
    var loadingStatus by remember { mutableStateOf("Initializing...") }
    var error by remember { mutableStateOf<String?>(null) }
    var profileSummary by remember { mutableStateOf<ProfileSummary?>(null) }
    var friends by remember { mutableStateOf<List<FriendData>>(emptyList()) }
    var friendsOfFriends by remember { mutableStateOf<Map<String, List<FriendData>>>(emptyMap()) }
    var friendCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }

    LaunchedEffect(Unit) {
        try {
            val match = Regex("^/network/([^/]+)/?$").matchEntire(window.location.pathname)
            if (match == null) {
                error = "Invalid URL. Please navigate from a profile page."
                isLoading = false
                return@LaunchedEffect
            }

            val steamId = match.groupValues[1]
            if (!SteamInputParser.isValidSteamId64(steamId)) {
                error = "Invalid SteamID64 in URL. Please navigate from a valid profile page."
                isLoading = false
                return@LaunchedEffect
            }
            loadingStatus = "Loading root profile and friends..."

            val cachedProfile = SteamCache.getFriend(steamId)
            val (player, bans, playtime, recentNames, friendsList) = coroutineScope {
                val d3Deferred = async { D3Loader.ensureLoaded() }
                val friendsDeferred = async { SteamApiClient.getFriendsList(steamId) }
                val tuple = if (cachedProfile != null) {
                    val g = async { SteamApiClient.getCs2Playtime(steamId) }
                    val a = if (cachedProfile.aliasesLoaded) null else async { SteamApiClient.getRecentNames(steamId) }
                    val loadedAliases = a?.await() ?: cachedProfile.recentNames
                    if (!cachedProfile.aliasesLoaded) {
                        val normalized = SmurfMatcher.normalizeRecentNames(loadedAliases, cachedProfile.player.personaname)
                        SteamCache.setFriend(
                            steamId,
                            cachedProfile.copy(recentNames = normalized, aliasesLoaded = true),
                        )
                    }
                    NetworkProfileTuple(
                        cachedProfile.player,
                        cachedProfile.bans,
                        g.await(),
                        loadedAliases,
                        friendsDeferred.await(),
                    )
                } else {
                    val p = async { SteamApiClient.getPlayerSummary(steamId) }
                    val b = async { SteamApiClient.getPlayerBans(steamId) }
                    val g = async { SteamApiClient.getCs2Playtime(steamId) }
                    val a = async { SteamApiClient.getRecentNames(steamId) }
                    val loadedPlayer = p.await()
                    val loadedBans = b.await()
                    val loadedAliases = a.await()
                    val normalized = SmurfMatcher.normalizeRecentNames(loadedAliases, loadedPlayer.personaname)
                    SteamCache.setFriend(
                        steamId,
                        FriendData(loadedPlayer, loadedBans, recentNames = normalized, aliasesLoaded = true),
                    )
                    NetworkProfileTuple(
                        loadedPlayer,
                        loadedBans,
                        g.await(),
                        loadedAliases,
                        friendsDeferred.await(),
                    )
                }
                d3Deferred.await()
                tuple
            }

            profileSummary = ProfileSummary(
                id64 = steamId,
                persona = player.personaname,
                profileUrl = player.profileurl,
                recentNames = SmurfMatcher.normalizeRecentNames(recentNames, player.personaname),
                vacBanned = bans.vacBanned,
                vacBans = bans.numberOfVacBans,
                daysSinceLastBan = bans.daysSinceLastBan,
                gameBans = bans.numberOfGameBans,
                communityBanned = bans.communityBanned,
                economyBan = bans.economyBan,
                timeCreated = player.timecreated,
                cs2PlaytimeMinutes = playtime,
            )
            isLoading = false

            val friendIds = friendsList.map { it.steamid }

            val counts = mutableMapOf(steamId to friendIds.size)
            friendCounts = counts.toMap()

            val lookup = SteamCache.getFriends(friendIds)
            loadingStatus = "Loading friends (${lookup.cached.size}/${friendIds.size} from cache)..."

            val friendsData = lookup.cached.values.toMutableList()
            if (friendsData.isNotEmpty()) {
                friends = friendsData.toList()
            }

            if (lookup.missing.isNotEmpty()) {
                loadingStatus = "Fetching ${lookup.missing.size} friends..."
                val (friendPlayers, friendBans) = coroutineScope {
                    val ps = async { SteamApiClient.getPlayersBatch(lookup.missing) }
                    val bs = async { SteamApiClient.getBansBatch(lookup.missing) }
                    ps.await() to bs.await()
                }
                val bansMap = friendBans.associateBy { it.steamId }
                val toCache = linkedMapOf<String, FriendData>()
                for (fp in friendPlayers) {
                    val fData = FriendData(
                        player = fp,
                        bans = bansMap[fp.steamid] ?: BanInfo(steamId = fp.steamid),
                    )
                    friendsData.add(fData)
                    toCache[fp.steamid] = fData
                }
                SteamCache.setFriends(toCache)
                friends = friendsData.toList()
            }

            loadingStatus = "Loading friends of friends (0/${friendIds.size})..."

            val fofMap = mutableMapOf<String, List<FriendData>>()
            // Share already-loaded profiles and coalesce in-flight fetches across workers to avoid duplicate
            // Steam API calls for mutual friends shared by multiple depth-1 friends.
            val knownById = mutableMapOf<String, FriendData>().apply {
                put(steamId, FriendData(player = player, bans = bans))
                for (fd in friendsData) {
                    put(fd.player.steamid, fd)
                }
            }
            val inFlightById = mutableMapOf<String, CompletableDeferred<FriendData?>>()

            var completedCount = 0
            var nextFriendIdx = 0
            val workerCount = minOf(FOF_FETCH_CONCURRENCY, friendIds.size)

            coroutineScope {
                List(workerCount) {
                    async {
                        while (true) {
                            val idx = nextFriendIdx
                            if (idx >= friendIds.size) break
                            nextFriendIdx = idx + 1
                            val friendId = friendIds[idx]
                            try {
                                val fofList = SteamApiClient.getFriendsList(friendId)
                                val fofIds = fofList.map { it.steamid }
                                counts[friendId] = fofIds.size
                                if (fofIds.isNotEmpty()) {
                                    val resolved = linkedMapOf<String, FriendData>()
                                    val waitDeferreds = mutableListOf<CompletableDeferred<FriendData?>>()
                                    val needCacheCheck = mutableListOf<String>()

                                    for (id in fofIds) {
                                        val inMem = knownById[id]
                                        if (inMem != null) {
                                            resolved[id] = inMem
                                        } else {
                                            val pending = inFlightById[id]
                                            if (pending != null) {
                                                waitDeferreds.add(pending)
                                            } else {
                                                needCacheCheck.add(id)
                                            }
                                        }
                                    }

                                    if (needCacheCheck.isNotEmpty()) {
                                        val fofLookup = SteamCache.getFriends(needCacheCheck)
                                        for ((id, data) in fofLookup.cached) {
                                            knownById[id] = data
                                            resolved[id] = data
                                        }

                                        // Re-check inFlight for missing IDs and claim ownership of fetching them
                                        val ownedFetchIds = mutableListOf<String>()
                                        val ownedDeferreds = mutableMapOf<String, CompletableDeferred<FriendData?>>()
                                        for (id in fofLookup.missing) {
                                            val existingPending = inFlightById[id]
                                            if (existingPending != null) {
                                                waitDeferreds.add(existingPending)
                                            } else {
                                                val def = CompletableDeferred<FriendData?>()
                                                inFlightById[id] = def
                                                ownedFetchIds.add(id)
                                                ownedDeferreds[id] = def
                                            }
                                        }

                                        if (ownedFetchIds.isNotEmpty()) {
                                            try {
                                                val (fofPlayers, fofBans) = coroutineScope {
                                                    val ps = async { SteamApiClient.getPlayersBatch(ownedFetchIds) }
                                                    val bs = async { SteamApiClient.getBansBatch(ownedFetchIds) }
                                                    ps.await() to bs.await()
                                                }
                                                val fofBansMap = fofBans.associateBy { it.steamId }
                                                val fofToCache = linkedMapOf<String, FriendData>()
                                                for (fp in fofPlayers) {
                                                    val data = FriendData(
                                                        player = fp,
                                                        bans = fofBansMap[fp.steamid] ?: BanInfo(steamId = fp.steamid),
                                                    )
                                                    knownById[fp.steamid] = data
                                                    resolved[fp.steamid] = data
                                                    fofToCache[fp.steamid] = data
                                                }
                                                SteamCache.setFriends(fofToCache)
                                                for ((id, def) in ownedDeferreds) {
                                                    inFlightById.remove(id)
                                                    def.complete(knownById[id])
                                                }
                                            } catch (err: Throwable) {
                                                for ((id, def) in ownedDeferreds) {
                                                    inFlightById.remove(id)
                                                    def.complete(null)
                                                }
                                                throw err
                                            }
                                        }
                                    }

                                    for (def in waitDeferreds) {
                                        val fetched = def.await()
                                        if (fetched != null) {
                                            resolved[fetched.player.steamid] = fetched
                                        }
                                    }

                                    fofMap[friendId] = resolved.values.toList()
                                    friendsOfFriends = fofMap.toMap()
                                    friendCounts = counts.toMap()
                                }
                            } catch (_: Throwable) {
                                // Private profile or error — skip
                            } finally {
                                completedCount++
                                loadingStatus = "Loading friends of friends ($completedCount/${friendIds.size})..."
                            }
                        }
                    }
                }.awaitAll()
            }

            loadingStatus = "Network loaded!"
        } catch (err: Throwable) {
            error = err.message ?: "Failed to load network data"
            isLoading = false
        }
    }

    if (isLoading) {
        Div(attrs = { classes("sb-network-center-overlay") }) {
            Div(attrs = { classes("m3-card") }) {
                Div(
                    attrs = {
                        style {
                            property("display", "flex")
                            property("flex-direction", "column")
                            property("align-items", "center")
                            property("gap", "1rem")
                            property("padding", "1rem")
                        }
                    },
                ) {
                    Div(attrs = { classes("m3-spinner") })
                    P { Text(loadingStatus) }
                }
            }
        }
        return
    }

    val currentError = error
    if (currentError != null) {
        Div(attrs = { classes("sb-network-center-overlay") }) {
            Div(attrs = { classes("m3-card") }) {
                H2(attrs = { classes("sb-friends-title", "sb-status-error") }) { Text("Error") }
                P { Text(currentError) }
                Button(
                    attrs = {
                        type(ButtonType.Button)
                        classes("m3-btn-filled", responsive.densityClass)
                        onClick { window.location.href = "/" }
                    },
                ) {
                    Text("Go to Home")
                }
            }
        }
        return
    }

    val summary = profileSummary
    if (summary == null || friends.isEmpty()) {
        Div(attrs = { classes("sb-network-center-overlay") }) {
            Div(attrs = { classes("m3-card") }) {
                H2(attrs = { classes("sb-friends-title") }) { Text("No Data") }
                P { Text("No friends data available for this profile.") }
                Button(
                    attrs = {
                        type(ButtonType.Button)
                        classes("m3-btn-filled", responsive.densityClass)
                        onClick { window.location.href = "/" }
                    },
                ) {
                    Text("Go to Home")
                }
            }
        }
        return
    }

    NetworkGraph(
        mainProfile = summary,
        friends = friends,
        friendsOfFriends = friendsOfFriends,
        friendCounts = friendCounts,
        responsive = responsive,
        onClose = { window.location.href = "/${summary.id64}" },
    )

    if (loadingStatus != "Network loaded!") {
        Div(attrs = { classes("m3-card", "sb-network-status-pill") }) {
            Div(attrs = { classes("m3-spinner", "m3-spinner-sm") })
            Span { Text(loadingStatus) }
        }
    }
}

private data class NetworkProfileTuple(
    val player: com.isycat.steambans.shared.model.SteamPlayer,
    val bans: BanInfo,
    val playtime: Int?,
    val recentNames: List<String>,
    val friendsList: List<com.isycat.steambans.shared.model.Friend>,
)
