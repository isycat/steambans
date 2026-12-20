package com.isycat.steambans.frontend.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.isycat.steambans.frontend.data.SteamApiClient
import com.isycat.steambans.frontend.data.SteamCache
import com.isycat.steambans.frontend.state.M3ResponsiveState
import com.isycat.steambans.shared.logic.SmurfMatcher
import com.isycat.steambans.shared.logic.SteamInputParser
import com.isycat.steambans.shared.model.BanInfo
import com.isycat.steambans.shared.model.Friend
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SteamInputType
import com.isycat.steambans.shared.model.SteamPlayer
import kotlinx.browser.document
import kotlinx.browser.window
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.attributes.ButtonType
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.attributes.disabled
import org.jetbrains.compose.web.attributes.placeholder
import org.jetbrains.compose.web.attributes.type
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Input
import org.jetbrains.compose.web.dom.Section
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.w3c.dom.HTMLElement
import org.w3c.dom.events.Event

enum class StatusKind {
    INFO,
    WARN,
    ERROR,
}

data class StatusMessage(
    val message: String,
    val kind: StatusKind = StatusKind.INFO,
)

private const val ALIAS_FETCH_BATCH_SIZE = 4
private const val ALIAS_FETCH_MAX_PER_LOAD = 60
private const val ALIAS_FETCH_BATCH_DELAY_MS = 150L

@Composable
fun SearchForm(
    initialSteamId: String?,
    initialPath: String? = null,
    navigateRequest: Pair<Int, String>? = null,
    status: StatusMessage,
    responsive: M3ResponsiveState,
    onStatusChange: (StatusMessage) -> Unit,
    onProfileLoad: (ProfileSummary?) -> Unit,
    onFriendsLoad: (List<FriendData>, String?) -> Unit,
    onLoadingStart: () -> Unit,
) {
    var input by remember { mutableStateOf(initialSteamId ?: "") }
    var isFocused by remember { mutableStateOf(false) }
    var isChecking by remember { mutableStateOf(false) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    var aliasFetchJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()

    fun doCheck(
        overrideValue: String? = null,
        preservePathSemantics: Boolean = false,
        cancelExisting: Boolean = false,
    ) {
        val valueToCheck = overrideValue ?: input
        if (valueToCheck.isBlank()) return
        if (isChecking && !cancelExisting) return

        if (cancelExisting) {
            searchJob?.cancel()
        }
        aliasFetchJob?.cancel()
        aliasFetchJob = null

        var launchedJob: Job? = null
        launchedJob = scope.launch {
            try {
                isChecking = true
                onLoadingStart()
                onStatusChange(StatusMessage("Parsing input...", StatusKind.INFO))

                val parsed = if (preservePathSemantics) {
                    SteamInputParser.parseSteamPath(valueToCheck)
                        ?: SteamInputParser.parseSteamInput(valueToCheck)
                } else {
                    SteamInputParser.parseSteamInput(valueToCheck)
                }

                var steamId64: String
                var wave1: ProfileWaveResult

                when (parsed.type) {
                    SteamInputType.VANITY -> {
                        onStatusChange(StatusMessage("Resolving vanity name...", StatusKind.INFO))
                        steamId64 = SteamInputParser.resolveSteamId64(
                            parsed = parsed,
                            resolveVanityOrNull = { SteamApiClient.resolveVanityUrlOrNull(it) },
                        )
                        onStatusChange(StatusMessage("Fetching profile and friends...", StatusKind.INFO))
                        wave1 = fetchProfileWave(steamId64)
                    }
                    SteamInputType.STEAM_ID_32 -> {
                        onStatusChange(StatusMessage("Resolving profile ID...", StatusKind.INFO))
                        steamId64 = SteamInputParser.resolveSteamId64(
                            parsed = parsed,
                            resolveVanityOrNull = { SteamApiClient.resolveVanityUrlOrNull(it) },
                        )
                        onStatusChange(StatusMessage("Fetching profile and friends...", StatusKind.INFO))
                        wave1 = fetchProfileWave(steamId64)
                    }
                    SteamInputType.STEAM_ID_64 -> {
                        val candidateId64 = SteamInputParser.convertToSteamId64(parsed)
                        onStatusChange(StatusMessage("Fetching profile and friends...", StatusKind.INFO))
                        val speculative = fetchProfileWave(candidateId64)
                        if (speculative.player != null || parsed.isExplicitId) {
                            steamId64 = candidateId64
                            wave1 = speculative
                        } else {
                            val resolvedVanity = SteamApiClient.resolveVanityUrlOrNull(parsed.value)
                            if (resolvedVanity != null && resolvedVanity != candidateId64) {
                                steamId64 = resolvedVanity
                                wave1 = fetchProfileWave(resolvedVanity)
                            } else {
                                steamId64 = candidateId64
                                wave1 = speculative
                            }
                        }
                    }
                    SteamInputType.STEAM_ID, SteamInputType.STEAM_ID_3 -> {
                        steamId64 = SteamInputParser.convertToSteamId64(parsed)
                        onStatusChange(StatusMessage("Fetching profile and friends...", StatusKind.INFO))
                        wave1 = fetchProfileWave(steamId64)
                    }
                }

                val player = wave1.player ?: throw IllegalStateException("Player not found")
                val bans = wave1.bansResult.getOrThrow()
                val cs2Playtime = wave1.cs2Playtime
                val normalizedRecentNames = SmurfMatcher.normalizeRecentNames(wave1.recentNames, player.personaname)

                // Cache the root profile so navigating to a connected friend reuses it immediately
                SteamCache.setFriend(
                    steamId64,
                    FriendData(
                        player = player,
                        bans = bans,
                        recentNames = normalizedRecentNames,
                        aliasesLoaded = true,
                    ),
                )

                val friendsWarning = wave1.friendsWarning
                val friendsList: List<Friend> = wave1.friendsList

                var summary = ProfileSummary(
                    id64 = steamId64,
                    persona = player.personaname,
                    profileUrl = player.profileurl,
                    recentNames = normalizedRecentNames,
                    vacBanned = bans.vacBanned,
                    vacBans = bans.numberOfVacBans,
                    daysSinceLastBan = bans.daysSinceLastBan,
                    gameBans = bans.numberOfGameBans,
                    communityBanned = bans.communityBanned,
                    economyBan = bans.economyBan,
                    timeCreated = player.timecreated,
                    friendCount = friendsList.size,
                    friendVacCount = 0,
                    friendGameCount = 0,
                    cs2PlaytimeMinutes = cs2Playtime,
                )
                onProfileLoad(summary)

                if (friendsList.isNotEmpty()) {
                    onStatusChange(StatusMessage("Loading ${friendsList.size} friends...", StatusKind.INFO))
                    val friendIds = friendsList.map { it.steamid }
                    val lookup = SteamCache.getFriends(friendIds)
                    val friendsData = lookup.cached.values.toMutableList()

                    if (lookup.missing.isNotEmpty()) {
                        onStatusChange(
                            StatusMessage("Fetching ${lookup.missing.size} friend details...", StatusKind.INFO),
                        )
                        val (players, bansList) = coroutineScope {
                            val ps = async { SteamApiClient.getPlayersBatch(lookup.missing) }
                            val bs = async { SteamApiClient.getBansBatch(lookup.missing) }
                            ps.await() to bs.await()
                        }

                        val playerMap = players.associateBy { it.steamid }
                        val bansMap = bansList.associateBy { it.steamId }
                        val toCache = linkedMapOf<String, FriendData>()

                        for (id in lookup.missing) {
                            val rawPlayer = playerMap[id]
                            val friendPlayer = if (rawPlayer != null) {
                                rawPlayer.copy(personaname = rawPlayer.personaname.ifBlank { "Unknown" })
                            } else {
                                SteamPlayer(
                                    steamid = id,
                                    personaname = "Unknown",
                                    profileurl = "https://steamcommunity.com/profiles/$id",
                                )
                            }
                            val friendBans = bansMap[id] ?: BanInfo(steamId = id)
                            val data = FriendData(player = friendPlayer, bans = friendBans)
                            friendsData.add(data)
                            toCache[id] = data
                        }
                        SteamCache.setFriends(toCache)
                    }

                    val vacCount = friendsData.count { it.bans.vacBanned }
                    val gameCount = friendsData.count { it.bans.numberOfGameBans > 0 }
                    summary = summary.copy(
                        friendVacCount = vacCount,
                        friendGameCount = gameCount,
                    )
                    onProfileLoad(summary)
                    onFriendsLoad(friendsData.toList(), null)
                    onStatusChange(StatusMessage("", StatusKind.INFO))

                    // Background two-way alias enrichment: fetch uncached friends' recent names politely
                    val friendsNeedingAliases = friendsData
                        .filter { !it.aliasesLoaded }
                        .sortedWith(
                            compareByDescending<FriendData> { it.bans.vacBanned }
                                .thenByDescending { it.bans.numberOfGameBans > 0 },
                        )
                        .take(ALIAS_FETCH_MAX_PER_LOAD)

                    if (friendsNeedingAliases.isNotEmpty()) {
                        val mutableById = friendsData.associateBy { it.player.steamid }.toMutableMap()
                        val orderedIds = friendsData.map { it.player.steamid }
                        val preparedProfile = SmurfMatcher.prepareProfile(summary)
                        aliasFetchJob = scope.launch {
                            val chunks = friendsNeedingAliases.chunked(ALIAS_FETCH_BATCH_SIZE)
                            for ((batchIdx, batch) in chunks.withIndex()) {
                                val results = coroutineScope {
                                    batch.map { friend ->
                                        async {
                                            friend to SteamApiClient.getRecentNamesResult(friend.player.steamid)
                                        }
                                    }.awaitAll()
                                }

                                var hitRateLimit = false
                                var anySmurfMatchChanged = false
                                val batchCacheUpdates = linkedMapOf<String, FriendData>()
                                for ((friend, res) in results) {
                                    if (res.rateLimited) {
                                        hitRateLimit = true
                                        continue
                                    }
                                    if (res.ok) {
                                        val normalized = SmurfMatcher.normalizeRecentNames(
                                            res.aliases,
                                            friend.player.personaname,
                                        )
                                        val updated = friend.copy(
                                            recentNames = normalized,
                                            aliasesLoaded = true,
                                        )
                                        mutableById[friend.player.steamid] = updated
                                        batchCacheUpdates[friend.player.steamid] = updated
                                        if (normalized.isNotEmpty()) {
                                            val oldMatch = SmurfMatcher.getSmurfMatch(friend, preparedProfile)
                                            val newMatch = SmurfMatcher.getSmurfMatch(updated, preparedProfile)
                                            if (newMatch != oldMatch) {
                                                anySmurfMatchChanged = true
                                            }
                                        }
                                    }
                                }
                                SteamCache.setFriends(batchCacheUpdates)

                                if (anySmurfMatchChanged) {
                                    onFriendsLoad(orderedIds.mapNotNull { mutableById[it] }, null)
                                }
                                if (hitRateLimit) {
                                    break
                                }
                                if (batchIdx < chunks.lastIndex) {
                                    delay(ALIAS_FETCH_BATCH_DELAY_MS)
                                }
                            }
                        }
                    }
                } else {
                    onFriendsLoad(emptyList(), friendsWarning)
                    onStatusChange(StatusMessage("", StatusKind.INFO))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (err: Throwable) {
                onFriendsLoad(emptyList(), null)
                onStatusChange(StatusMessage(err.message ?: "Unexpected error", StatusKind.ERROR))
            } finally {
                if (searchJob == launchedJob) {
                    isChecking = false
                }
            }
        }
        searchJob = launchedJob
    }

    LaunchedEffect(Unit) {
        if (initialPath != null) {
            doCheck(initialPath, preservePathSemantics = true)
        } else if (initialSteamId != null) {
            doCheck(initialSteamId)
        }
    }

    LaunchedEffect(navigateRequest) {
        val target = navigateRequest?.second ?: return@LaunchedEffect
        input = target
        doCheck(target, cancelExisting = true)
    }

    DisposableEffect(Unit) {
        val listener: (Event) -> Unit = {
            val currentPath = window.location.pathname
            val steamId = SteamInputParser.extractSteamIdFromPath(currentPath)
            if (steamId != null) {
                input = steamId
                doCheck(currentPath, preservePathSemantics = true, cancelExisting = true)
            } else {
                searchJob?.cancel()
                searchJob = null
                aliasFetchJob?.cancel()
                aliasFetchJob = null
                isChecking = false
                input = ""
                onStatusChange(StatusMessage("", StatusKind.INFO))
                onProfileLoad(null)
                onFriendsLoad(emptyList(), null)
            }
        }
        window.addEventListener("popstate", listener)
        onDispose {
            searchJob?.cancel()
            aliasFetchJob?.cancel()
            window.removeEventListener("popstate", listener)
        }
    }

    val searchBarClasses = buildList {
        add("m3-search-bar")
        if (isFocused) add("is-focused")
    }.toTypedArray()

    Section(attrs = { classes("sb-search-section") }) {
        Div(attrs = { classes(*searchBarClasses) }) {
            Button(
                attrs = {
                    type(ButtonType.Button)
                    attr("aria-label", "Search Steam profile")
                    title("Search")
                    classes("m3-search-icon-btn")
                    if (isChecking) disabled()
                    onClick {
                        if (input.isNotBlank()) {
                            doCheck()
                        } else {
                            (document.getElementById("profileInput") as? HTMLElement)?.focus()
                        }
                    }
                },
            ) {
                MaterialIcon(MaterialIconPaths.SEARCH, sizePx = 24)
            }

            Input(
                type = InputType.Text,
                attrs = {
                    id("profileInput")
                    classes("m3-search-input")
                    attr("aria-label", "Steam Profile (name, URL, or ID)")
                    value(input)
                    placeholder("Search Steam profile (vanity name, URL, or ID)")
                    onFocus { isFocused = true }
                    onBlur { isFocused = false }
                    onInput { event -> input = event.value }
                    onKeyDown { event ->
                        if (event.key == "Enter") {
                            doCheck()
                            (event.target as? HTMLElement)?.blur()
                        }
                    }
                },
            )

            Div(attrs = { classes("m3-search-trailing") }) {
                if (isChecking) {
                    Span(attrs = { classes("m3-search-spinner-slot") }) {
                        Div(attrs = { classes("m3-spinner", "m3-spinner-sm") })
                    }
                } else if (input.isNotEmpty()) {
                    Button(
                        attrs = {
                            type(ButtonType.Button)
                            attr("aria-label", "Clear search")
                            title("Clear")
                            classes("m3-search-icon-btn")
                            onClick {
                                input = ""
                                (document.getElementById("profileInput") as? HTMLElement)?.focus()
                            }
                        },
                    ) {
                        MaterialIcon(MaterialIconPaths.CLOSE, sizePx = 24)
                    }
                }
            }
        }

        Div(attrs = { classes("sb-status-line") }) {
            Span(
                attrs = {
                    when (status.kind) {
                        StatusKind.ERROR -> classes("sb-status-error")
                        StatusKind.WARN -> classes("sb-status-warn")
                        StatusKind.INFO -> Unit
                    }
                },
            ) {
                Text(status.message)
            }
        }
    }
}

private data class ProfileWaveResult(
    val player: SteamPlayer?,
    val bansResult: Result<BanInfo>,
    val cs2Playtime: Int?,
    val recentNames: List<String>,
    val friendsList: List<Friend>,
    val friendsWarning: String?,
)

private suspend fun fetchProfileWave(steamId64: String): ProfileWaveResult = coroutineScope {
    val playerDeferred = async { SteamApiClient.getPlayerSummaryOrNull(steamId64) }
    val bansDeferred = async { runCatching { SteamApiClient.getPlayerBans(steamId64) } }
    val playtimeDeferred = async { SteamApiClient.getCs2Playtime(steamId64) }
    val aliasesDeferred = async { SteamApiClient.getRecentNames(steamId64) }
    val friendsDeferred = async {
        try {
            SteamApiClient.getFriendsList(steamId64) to null
        } catch (err: Throwable) {
            emptyList<Friend>() to (err.message ?: "Friends list unavailable")
        }
    }

    val (friends, friendsWarning) = friendsDeferred.await()
    ProfileWaveResult(
        player = playerDeferred.await(),
        bansResult = bansDeferred.await(),
        cs2Playtime = playtimeDeferred.await(),
        recentNames = aliasesDeferred.await(),
        friendsList = friends,
        friendsWarning = friendsWarning,
    )
}
