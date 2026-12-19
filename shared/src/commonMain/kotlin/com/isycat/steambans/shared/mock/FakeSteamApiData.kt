package com.isycat.steambans.shared.mock

/**
 * Deterministic Fake / Mock Steam API fixtures matching the original MockSteamApiController.
 * Shared across mock backend mode, standalone fake Steam API server, and black-box tests.
 */
object FakeSteamApiData {
    const val TEST_STEAM_ID = "76561197960287930"
    const val TEST_VANITY_NAME = "gabelogannewell"
    private const val FOF_BASE_ID = 76561197960266000L

    val mockFriends: List<String> = listOf(
        "76561197960265729", // Friend 1 - No bans, clean player
        "76561197960265730", // Friend 2 - VAC banned
        "76561197960265731", // Friend 3 - Game banned (2 bans)
        "76561197960265732", // Friend 4 - No bans (Gabe_2 - smurf name match)
        "76561197960265733", // Friend 5 - VAC banned
        "76561197960265734", // Friend 6 - No bans (GabeNewell - smurf name match)
        "76561197960265735", // Friend 7 - No bans (The Gabester - recent name match)
        "76561197960265736", // Friend 8 - VAC banned
        "76561197960265737", // Friend 9 - No bans
        "76561197960265738", // Friend 10 - Game banned (1 ban)
        "76561197960265739", // Friend 11 - No bans
        "76561197960265740", // Friend 12 - VAC banned
        "76561197960265741", // Friend 13 - No bans
        "76561197960265742", // Friend 14 - No bans
        "76561197960265743", // Friend 15 - Game banned (1 ban)
        "76561197960265744", // Friend 16 - No bans
        "76561197960265745", // Friend 17 - No bans
        "76561197960265746", // Friend 18 - VAC banned
        "76561197960265747", // Friend 19 - No bans
        "76561197960265748", // Friend 20 - No bans
    )

    val friendsOfFriends: Map<String, List<String>> = mapOf(
        "76561197960265729" to listOf(
            "76561197960266021", "76561197960266022", "76561197960266023",
            "76561197960266024", "76561197960266025",
        ),
        "76561197960265730" to listOf(
            "76561197960265733",
            "76561197960266001", "76561197960266002", "76561197960266003",
            "76561197960266004", "76561197960266005", "76561197960266006",
            "76561197960266007", "76561197960266008",
        ),
        "76561197960265731" to listOf(
            "76561197960266050", "76561197960266051", "76561197960266052",
        ),
        "76561197960265732" to listOf(
            "76561197960265734", "76561197960265735",
            "76561197960266026", "76561197960266027", "76561197960266028",
        ),
        "76561197960265733" to listOf(
            "76561197960265730", "76561197960265736",
            "76561197960266009", "76561197960266010", "76561197960266011",
            "76561197960266012", "76561197960266013",
        ),
        "76561197960265734" to listOf(
            "76561197960265732", "76561197960265735", "76561197960265739",
            "76561197960266029", "76561197960266030", "76561197960266031",
        ),
        "76561197960265735" to listOf(
            "76561197960265732", "76561197960265734", "76561197960265737", "76561197960265739",
            "76561197960266032", "76561197960266033", "76561197960266034",
            "76561197960266035",
        ),
        "76561197960265736" to listOf(
            "76561197960265733",
            "76561197960266014", "76561197960266015", "76561197960266016",
            "76561197960266017",
        ),
        "76561197960265737" to listOf(
            "76561197960265735", "76561197960265739", "76561197960265741", "76561197960265742", "76561197960265745",
            "76561197960266036", "76561197960266037", "76561197960266038",
        ),
        "76561197960265738" to listOf(
            "76561197960266053", "76561197960266054",
        ),
        "76561197960265739" to listOf(
            "76561197960265734", "76561197960265735", "76561197960265737", "76561197960265741",
            "76561197960266039", "76561197960266040",
        ),
        "76561197960265740" to listOf(
            "76561197960266018", "76561197960266019", "76561197960266020",
        ),
        "76561197960265741" to listOf(
            "76561197960265737", "76561197960265739", "76561197960265742",
            "76561197960266055", "76561197960266056",
        ),
        "76561197960265742" to listOf(
            "76561197960265737", "76561197960265741",
            "76561197960266057", "76561197960266058",
        ),
        "76561197960265743" to listOf(
            "76561197960266059", "76561197960266060",
        ),
        "76561197960265744" to listOf(
            "76561197960266061", "76561197960266062",
        ),
        "76561197960265745" to listOf(
            "76561197960265737",
            "76561197960266063", "76561197960266064",
        ),
        "76561197960265746" to listOf(
            "76561197960266065", "76561197960266066",
        ),
        "76561197960265747" to listOf(
            "76561197960266067", "76561197960266068",
        ),
        "76561197960265748" to listOf(
            "76561197960266069", "76561197960266070",
        ),
    )

    fun resolveVanityUrlJson(vanityUrl: String): String {
        val resolvedId = when {
            vanityUrl.equals(TEST_VANITY_NAME, ignoreCase = true) -> TEST_STEAM_ID
            vanityUrl == "1337" -> "76561197960265734"
            else -> null
        }
        return if (resolvedId != null) {
            """
            {
                "response": {
                    "steamid": "$resolvedId",
                    "success": 1
                }
            }
            """.trimIndent()
        } else {
            """
            {
                "response": {
                    "success": 42,
                    "message": "No match"
                }
            }
            """.trimIndent()
        }
    }

    fun getPlayerSummariesJson(steamIdsParam: String): String {
        val requestedIds = steamIdsParam.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val players = requestedIds.mapNotNull { id ->
            when {
                id == TEST_STEAM_ID -> """
                    {
                        "steamid": "$TEST_STEAM_ID",
                        "communityvisibilitystate": 3,
                        "profilestate": 1,
                        "personaname": "Gabe Newell",
                        "profileurl": "https://steamcommunity.com/id/$TEST_VANITY_NAME/",
                        "avatar": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb.jpg",
                        "avatarmedium": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_medium.jpg",
                        "avatarfull": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_full.jpg",
                        "personastate": 1,
                        "realname": "Gabe Newell",
                        "timecreated": 1063407589,
                        "loccountrycode": "US"
                    }
                """.trimIndent()
                id in mockFriends -> {
                    val index = mockFriends.indexOf(id)
                    val timestamp = 1063407589L + (index * 86400L)
                    val friendName = when (index) {
                        3 -> "Gabe_2"
                        5 -> "GabeNewell"
                        6 -> "The Gabester"
                        else -> "Test Friend ${index + 1}"
                    }
                    """
                        {
                            "steamid": "$id",
                            "communityvisibilitystate": 3,
                            "profilestate": 1,
                            "personaname": "$friendName",
                            "profileurl": "https://steamcommunity.com/profiles/$id/",
                            "avatar": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb.jpg",
                            "avatarmedium": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_medium.jpg",
                            "avatarfull": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_full.jpg",
                            "personastate": 1,
                            "timecreated": $timestamp,
                            "loccountrycode": "US"
                        }
                    """.trimIndent()
                }
                else -> {
                    val fofId = id.toLongOrNull() ?: 0L
                    if (fofId in FOF_BASE_ID until (FOF_BASE_ID + 100L)) {
                        val fofIndex = (fofId - FOF_BASE_ID).toInt()
                        """
                            {
                                "steamid": "$id",
                                "communityvisibilitystate": 3,
                                "profilestate": 1,
                                "personaname": "Player ${fofIndex + 1}",
                                "profileurl": "https://steamcommunity.com/profiles/$id/",
                                "avatar": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb.jpg",
                                "avatarmedium": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_medium.jpg",
                                "avatarfull": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_full.jpg",
                                "personastate": 1,
                                "timecreated": 1063407589,
                                "loccountrycode": "US"
                            }
                        """.trimIndent()
                    } else {
                        null
                    }
                }
            }
        }
        return """
            {
                "response": {
                    "players": [${players.joinToString(",")}]
                }
            }
        """.trimIndent()
    }

    /**
     * Raw Steam Community `/profiles/{steamid}/ajaxaliases` JSON format (includes unknown `timechanged` fields).
     */
    fun getSteamCommunityAjaxAliasesJson(steamId: String): String {
        return when (steamId) {
            TEST_STEAM_ID -> """
                [
                    {"newname": "The Gabester", "timechanged": "18 Jun, 2023 @ 8:23pm"},
                    {"newname": "gaben-dev", "timechanged": "8 Jun, 2023 @ 5:29am"},
                    {"newname": "gaben_old", "timechanged": "1 Jan, 2022 @ 12:00pm"},
                    {"newname": "The Gabester", "timechanged": "1 Jan, 2021 @ 1:00pm"}
                ]
            """.trimIndent()
            "76561197960265737" -> """
                [
                    {"newname": "Gabe Newell", "timechanged": "12 May, 2023 @ 4:10pm"}
                ]
            """.trimIndent()
            else -> "[]"
        }
    }

    /**
     * Normalized `/steamapi/ISteamUser/GetPlayerAliases/v1/` response format.
     */
    fun getNormalizedPlayerAliasesJson(steamId: String): String {
        return when (steamId) {
            TEST_STEAM_ID -> """
                {
                    "response": {
                        "aliases": ["The Gabester", "gaben-dev", "gaben_old"]
                    }
                }
            """.trimIndent()
            "76561197960265737" -> """
                {
                    "response": {
                        "aliases": ["Gabe Newell"]
                    }
                }
            """.trimIndent()
            else -> """
                {
                    "response": {
                        "aliases": []
                    }
                }
            """.trimIndent()
        }
    }

    fun getPlayerBansJson(steamIdsParam: String): String {
        val requestedIds = steamIdsParam.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val bans = requestedIds.map { id ->
            when (id) {
                TEST_STEAM_ID -> banJson(id, vacBanned = false, vacBans = 0, days = 0, gameBans = 0)
                "76561197960265730", "76561197960265733", "76561197960265736",
                "76561197960265740", "76561197960265746",
                -> banJson(id, vacBanned = true, vacBans = 1, days = 365, gameBans = 0)
                "76561197960265731" -> banJson(id, vacBanned = false, vacBans = 0, days = 180, gameBans = 2)
                "76561197960265738", "76561197960265743" ->
                    banJson(id, vacBanned = false, vacBans = 0, days = 90, gameBans = 1)
                else -> {
                    val fofId = id.toLongOrNull() ?: 0L
                    if (fofId in FOF_BASE_ID until (FOF_BASE_ID + 100L)) {
                        when ((fofId - FOF_BASE_ID).toInt()) {
                            0, 2, 4, 6 -> banJson(id, vacBanned = true, vacBans = 1, days = 200, gameBans = 0)
                            1, 5, 9, 12, 15, 19 ->
                                banJson(id, vacBanned = false, vacBans = 0, days = 150, gameBans = 1)
                            8, 10, 14, 18 -> banJson(id, vacBanned = true, vacBans = 2, days = 400, gameBans = 0)
                            else -> banJson(id, vacBanned = false, vacBans = 0, days = 0, gameBans = 0)
                        }
                    } else {
                        banJson(id, vacBanned = false, vacBans = 0, days = 0, gameBans = 0)
                    }
                }
            }
        }
        return """
            {
                "players": [${bans.joinToString(",")}]
            }
        """.trimIndent()
    }

    /**
     * Returns Pair(statusCode, jsonBody).
     */
    fun getFriendListResponse(steamId: String): Pair<Int, String> {
        return when {
            steamId == TEST_STEAM_ID -> {
                val friends = mockFriends.mapIndexed { index, friendId ->
                    val timestamp = 1577836800L + (index * 86400L)
                    """
                        {
                            "steamid": "$friendId",
                            "relationship": "friend",
                            "friend_since": $timestamp
                        }
                    """.trimIndent()
                }
                200 to """
                    {
                        "friendslist": {
                            "friends": [${friends.joinToString(",")}]
                        }
                    }
                """.trimIndent()
            }
            steamId in mockFriends -> {
                val fofList = friendsOfFriends[steamId].orEmpty()
                val friends = fofList.mapIndexed { index, friendId ->
                    val timestamp = 1577836800L + (index * 86400L)
                    """
                        {
                            "steamid": "$friendId",
                            "relationship": "friend",
                            "friend_since": $timestamp
                        }
                    """.trimIndent()
                }
                200 to """
                    {
                        "friendslist": {
                            "friends": [${friends.joinToString(",")}]
                        }
                    }
                """.trimIndent()
            }
            else -> 401 to """{"error": "Friends list is private"}"""
        }
    }

    fun getOwnedGamesJson(steamId: String): String {
        return when {
            steamId == TEST_STEAM_ID -> """
                {
                    "response": {
                        "games": [
                            {
                                "appid": 730,
                                "playtime_forever": 74040
                            }
                        ]
                    }
                }
            """.trimIndent()
            steamId in mockFriends -> {
                val index = mockFriends.indexOf(steamId)
                val playtime = (index + 1) * 12000
                """
                    {
                        "response": {
                            "games": [
                                {
                                    "appid": 730,
                                    "playtime_forever": $playtime
                                }
                            ]
                        }
                    }
                """.trimIndent()
            }
            else -> """
                {
                    "response": {
                        "games": []
                    }
                }
            """.trimIndent()
        }
    }

    private fun banJson(
        steamId: String,
        vacBanned: Boolean,
        vacBans: Int,
        days: Int,
        gameBans: Int,
    ): String = """
        {
            "SteamId": "$steamId",
            "CommunityBanned": false,
            "VACBanned": $vacBanned,
            "NumberOfVACBans": $vacBans,
            "DaysSinceLastBan": $days,
            "NumberOfGameBans": $gameBans,
            "EconomyBan": "none"
        }
    """.trimIndent()
}
