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
import com.isycat.steambans.shared.model.BanInfo
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import kotlinx.browser.window
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Article
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H2
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Progress
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import kotlin.math.max

private fun calculateScaledDelay(count: Int): Long {
    if (count <= 0) return 0L
    if (count <= 30) return 200L
    return max(50L, 10000L / count)
}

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
            loadingStatus = "Loading root profile and friends..."

            val cachedProfile = SteamCache.getFriend(steamId)
            val (player, bans, playtime, recentNames, friendsList) = coroutineScope {
                val d3Deferred = async { D3Loader.ensureLoaded() }
                val friendsDeferred = async { SteamApiClient.getFriendsList(steamId) }
                val tuple = if (cachedProfile != null) {
                    val g = async { SteamApiClient.getCs2Playtime(steamId) }
                    val a = async { SteamApiClient.getRecentNames(steamId) }
                    NetworkProfileTuple(
                        cachedProfile.player,
                        cachedProfile.bans,
                        g.await(),
                        a.await(),
                        friendsDeferred.await(),
                    )
                } else {
                    val p = async { SteamApiClient.getPlayerSummary(steamId) }
                    val b = async { SteamApiClient.getPlayerBans(steamId) }
                    val g = async { SteamApiClient.getCs2Playtime(steamId) }
                    val a = async { SteamApiClient.getRecentNames(steamId) }
                    val loadedPlayer = p.await()
                    val loadedBans = b.await()
                    SteamCache.setFriend(steamId, FriendData(loadedPlayer, loadedBans))
                    NetworkProfileTuple(
                        loadedPlayer,
                        loadedBans,
                        g.await(),
                        a.await(),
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

            val friendsData = mutableListOf<FriendData>()
            val friendDelay = calculateScaledDelay(friendIds.size)

            for (data in lookup.cached.values) {
                friendsData.add(data)
                friends = friendsData.toList()
                loadingStatus = "Loading friends (${friendsData.size}/${friendIds.size})..."
                delay(friendDelay)
            }

            if (lookup.missing.isNotEmpty()) {
                loadingStatus = "Loading ${lookup.missing.size} friends..."
                val (friendPlayers, friendBans) = coroutineScope {
                    val ps = async { SteamApiClient.getPlayersBatch(lookup.missing) }
                    val bs = async { SteamApiClient.getBansBatch(lookup.missing) }
                    ps.await() to bs.await()
                }
                val bansMap = friendBans.associateBy { it.steamId }
                for (fp in friendPlayers) {
                    val fData = FriendData(
                        player = fp,
                        bans = bansMap[fp.steamid] ?: BanInfo(steamId = fp.steamid),
                    )
                    friendsData.add(fData)
                    SteamCache.setFriend(fp.steamid, fData)
                    friends = friendsData.toList()
                    loadingStatus = "Loading friends (${friendsData.size}/${friendIds.size})..."
                    delay(friendDelay)
                }
            }

            loadingStatus = "All friends loaded, preparing to load friend networks..."
            delay(500L)
            loadingStatus = "Loading friends of friends..."

            val fofMap = mutableMapOf<String, List<FriendData>>()
            friendIds.forEachIndexed { idx, friendId ->
                loadingStatus = "Loading friend's network ${idx + 1}/${friendIds.size}..."
                try {
                    val fofList = SteamApiClient.getFriendsList(friendId)
                    val fofIds = fofList.map { it.steamid }
                    counts[friendId] = fofIds.size
                    if (fofIds.isNotEmpty()) {
                        val fofLookup = SteamCache.getFriends(fofIds)
                        val fofData = fofLookup.cached.values.toMutableList()
                        if (fofLookup.missing.isNotEmpty()) {
                            val (fofPlayers, fofBans) = coroutineScope {
                                val ps = async { SteamApiClient.getPlayersBatch(fofLookup.missing) }
                                val bs = async { SteamApiClient.getBansBatch(fofLookup.missing) }
                                ps.await() to bs.await()
                            }
                            val fofBansMap = fofBans.associateBy { it.steamId }
                            for (fp in fofPlayers) {
                                val data = FriendData(
                                    player = fp,
                                    bans = fofBansMap[fp.steamid] ?: BanInfo(steamId = fp.steamid),
                                )
                                fofData.add(data)
                                SteamCache.setFriend(fp.steamid, data)
                            }
                        }
                        fofMap[friendId] = fofData
                        friendsOfFriends = fofMap.toMap()
                        friendCounts = counts.toMap()
                        delay(25L)
                    }
                } catch (_: Throwable) {
                    // Private profile or error — skip
                }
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
