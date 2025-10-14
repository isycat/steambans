package com.isycat.steambans.controller

import org.springframework.context.annotation.Profile
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

/**
 * Mock Steam API controller for testing purposes.
 * Only active when 'test' or 'mock' profile is active.
 * Provides minimal realistic data for UI verification without requiring a real Steam API key.
 */
@RestController
@RequestMapping("/steamapi")
@Profile("test", "mock")
class MockSteamApiController {

    // Test profile: Gabe Newell (76561197960287930)
    private val testSteamId = "76561197960287930"
    private val testVanityName = "gabelogannewell"

    // Mock friends with varying ban statuses - expanded for better visualization
    private val mockFriends = listOf(
        "76561197960265729", // Friend 1 - No bans, clean player
        "76561197960265730", // Friend 2 - VAC banned
        "76561197960265731", // Friend 3 - Game banned (2 bans)
        "76561197960265732", // Friend 4 - No bans (Gabe_2 - smurf name match)
        "76561197960265733", // Friend 5 - VAC banned
        "76561197960265734", // Friend 6 - No bans (GabeNewell - smurf name match)
        "76561197960265735", // Friend 7 - No bans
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

    // Friends of friends - create natural clustering and mutual connections
    // Many friends are also friends with each other to create mutual friend counts
    private val friendsOfFriends = mapOf(
        // Friend 1 - friends with 2, 4, 7, 9 (4 mutual friends with root)
        "76561197960265729" to listOf(
            "76561197960265730", "76561197960265732", "76561197960265735", "76561197960265737",
            "76561197960266021", "76561197960266022", "76561197960266023",
            "76561197960266024", "76561197960266025"
        ),
        // Friend 2 (VAC banned) - friends with 1, 5, 8, 12 (4 mutual friends with root)
        "76561197960265730" to listOf(
            "76561197960265729", "76561197960265733", "76561197960265736", "76561197960265740",
            "76561197960266001", "76561197960266002", "76561197960266003", 
            "76561197960266004", "76561197960266005", "76561197960266006",
            "76561197960266007", "76561197960266008"
        ),
        // Friend 3 (Game banned) - friends with 10, 15 (2 mutual friends with root)
        "76561197960265731" to listOf(
            "76561197960265738", "76561197960265743",
            "76561197960266050", "76561197960266051", "76561197960266052"
        ),
        // Friend 4 (smurf) - friends with 1, 6, 7, 11, 13 (5 mutual friends with root)
        "76561197960265732" to listOf(
            "76561197960265729", "76561197960265734", "76561197960265735", "76561197960265739", "76561197960265741",
            "76561197960266026", "76561197960266027", "76561197960266028"
        ),
        // Friend 5 (VAC banned) - friends with 2, 8, 12 (3 mutual friends with root)
        "76561197960265733" to listOf(
            "76561197960265730", "76561197960265736", "76561197960265740",
            "76561197960266009", "76561197960266010", "76561197960266011",
            "76561197960266012", "76561197960266013"
        ),
        // Friend 6 (smurf) - friends with 4, 7, 11, 14, 16 (5 mutual friends with root)
        "76561197960265734" to listOf(
            "76561197960265732", "76561197960265735", "76561197960265739", "76561197960265742", "76561197960265744",
            "76561197960266029", "76561197960266030", "76561197960266031"
        ),
        // Friend 7 - friends with 1, 4, 6, 9, 11 (5 mutual friends with root)
        "76561197960265735" to listOf(
            "76561197960265729", "76561197960265732", "76561197960265734", "76561197960265737", "76561197960265739",
            "76561197960266032", "76561197960266033", "76561197960266034",
            "76561197960266035"
        ),
        // Friend 8 (VAC banned) - friends with 2, 5, 12, 18 (4 mutual friends with root)
        "76561197960265736" to listOf(
            "76561197960265730", "76561197960265733", "76561197960265740", "76561197960265746",
            "76561197960266014", "76561197960266015", "76561197960266016",
            "76561197960266017"
        ),
        // Friend 9 - friends with 1, 7, 11, 13, 17 (5 mutual friends with root)
        "76561197960265737" to listOf(
            "76561197960265729", "76561197960265735", "76561197960265739", "76561197960265741", "76561197960265745",
            "76561197960266036", "76561197960266037", "76561197960266038"
        ),
        // Friend 10 (Game banned) - friends with 3, 15 (2 mutual friends with root)
        "76561197960265738" to listOf(
            "76561197960265731", "76561197960265743",
            "76561197960266053", "76561197960266054"
        ),
        // Friend 11 - friends with 4, 6, 7, 9, 13, 14 (6+ mutual friends = max distance)
        "76561197960265739" to listOf(
            "76561197960265732", "76561197960265734", "76561197960265735", "76561197960265737", 
            "76561197960265741", "76561197960265742",
            "76561197960266039", "76561197960266040"
        ),
        // Friend 12 (VAC banned) - friends with 2, 5, 8 (3 mutual friends with root)
        "76561197960265740" to listOf(
            "76561197960265730", "76561197960265733", "76561197960265736",
            "76561197960266018", "76561197960266019", "76561197960266020"
        ),
        // Friend 13 - friends with 4, 9, 11, 14, 17 (5 mutual friends with root)
        "76561197960265741" to listOf(
            "76561197960265732", "76561197960265737", "76561197960265739", "76561197960265742", "76561197960265745",
            "76561197960266055", "76561197960266056"
        ),
        // Friend 14 - friends with 6, 11, 13, 16, 17 (5 mutual friends with root)
        "76561197960265742" to listOf(
            "76561197960265734", "76561197960265739", "76561197960265741", "76561197960265744", "76561197960265745",
            "76561197960266057", "76561197960266058"
        ),
        // Friend 15 (Game banned) - friends with 3, 10 (2 mutual friends with root)
        "76561197960265743" to listOf(
            "76561197960265731", "76561197960265738",
            "76561197960266059", "76561197960266060"
        ),
        // Friend 16 - friends with 6, 14, 17 (3 mutual friends with root)
        "76561197960265744" to listOf(
            "76561197960265734", "76561197960265742", "76561197960265745",
            "76561197960266061", "76561197960266062"
        ),
        // Friend 17 - friends with 9, 13, 14, 16, 19 (5 mutual friends with root)
        "76561197960265745" to listOf(
            "76561197960265737", "76561197960265741", "76561197960265742", "76561197960265744", "76561197960265747",
            "76561197960266063", "76561197960266064"
        ),
        // Friend 18 (VAC banned) - friends with 8, 20 (2 mutual friends with root)
        "76561197960265746" to listOf(
            "76561197960265736", "76561197960265748",
            "76561197960266065", "76561197960266066"
        ),
        // Friend 19 - friends with 17, 20 (2 mutual friends with root)
        "76561197960265747" to listOf(
            "76561197960265745", "76561197960265748",
            "76561197960266067", "76561197960266068"
        ),
        // Friend 20 - friends with 18, 19 (2 mutual friends with root)
        "76561197960265748" to listOf(
            "76561197960265746", "76561197960265747",
            "76561197960266069", "76561197960266070"
        ),
    )

    @GetMapping("/ISteamUser/ResolveVanityURL/v0001/", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun resolveVanityUrl(@RequestParam vanityurl: String): ResponseEntity<String> {
        return if (vanityurl.equals(testVanityName, ignoreCase = true)) {
            ResponseEntity.ok("""
                {
                    "response": {
                        "steamid": "$testSteamId",
                        "success": 1
                    }
                }
            """.trimIndent())
        } else {
            ResponseEntity.ok("""
                {
                    "response": {
                        "success": 42,
                        "message": "No match"
                    }
                }
            """.trimIndent())
        }
    }

    @GetMapping("/ISteamUser/GetPlayerSummaries/v0002/", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun getPlayerSummaries(@RequestParam steamids: String): ResponseEntity<String> {
        val requestedIds = steamids.split(",")
        val players = requestedIds.mapNotNull { id ->
            when (id) {
                testSteamId -> """
                    {
                        "steamid": "$testSteamId",
                        "communityvisibilitystate": 3,
                        "profilestate": 1,
                        "personaname": "Gabe Newell",
                        "profileurl": "https://steamcommunity.com/id/$testVanityName/",
                        "avatar": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb.jpg",
                        "avatarmedium": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_medium.jpg",
                        "avatarfull": "https://avatars.steamstatic.com/fef49e7fa7e1997310d705b2a6158ff8dc1cdfeb_full.jpg",
                        "personastate": 1,
                        "realname": "Gabe Newell",
                        "timecreated": 1063407589,
                        "loccountrycode": "US"
                    }
                """.trimIndent()
                in mockFriends -> {
                    val index = mockFriends.indexOf(id)
                    val timestamp = 1063407589 + (index * 86400)
                    // Friend names: Friend 4 (Gabe_2) and Friend 6 (GabeNewell) match main profile name
                    val friendName = when (index) {
                        3 -> "Gabe_2" // Friend 4 - name variant
                        5 -> "GabeNewell" // Friend 6 - name variant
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
                // Friends of friends
                else -> {
                    val fofId = id.toLongOrNull() ?: 0
                    val baseId = 76561197960266000L
                    if (fofId >= baseId && fofId < baseId + 100) {
                        val fofIndex = (fofId - baseId).toInt()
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
                    } else null
                }
            }
        }

        return ResponseEntity.ok("""
            {
                "response": {
                    "players": [${players.joinToString(",")}]
                }
            }
        """.trimIndent())
    }

    @GetMapping("/ISteamUser/GetPlayerBans/v1/", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun getPlayerBans(@RequestParam steamids: String): ResponseEntity<String> {
        val requestedIds = steamids.split(",")
        val bans = requestedIds.map { id ->
            when (id) {
                testSteamId -> """
                    {
                        "SteamId": "$testSteamId",
                        "CommunityBanned": false,
                        "VACBanned": false,
                        "NumberOfVACBans": 0,
                        "DaysSinceLastBan": 0,
                        "NumberOfGameBans": 0,
                        "EconomyBan": "none"
                    }
                """.trimIndent()
                // VAC banned friends: 2, 5, 8, 12, 18 (indices 1, 4, 7, 11, 17)
                "76561197960265730", "76561197960265733", "76561197960265736", "76561197960265740", "76561197960265746" -> """
                    {
                        "SteamId": "$id",
                        "CommunityBanned": false,
                        "VACBanned": true,
                        "NumberOfVACBans": 1,
                        "DaysSinceLastBan": 365,
                        "NumberOfGameBans": 0,
                        "EconomyBan": "none"
                    }
                """.trimIndent()
                // Game banned friend: 3 (2 bans)
                "76561197960265731" -> """
                    {
                        "SteamId": "$id",
                        "CommunityBanned": false,
                        "VACBanned": false,
                        "NumberOfVACBans": 0,
                        "DaysSinceLastBan": 180,
                        "NumberOfGameBans": 2,
                        "EconomyBan": "none"
                    }
                """.trimIndent()
                // Game banned friends: 10, 15 (1 ban each)
                "76561197960265738", "76561197960265743" -> """
                    {
                        "SteamId": "$id",
                        "CommunityBanned": false,
                        "VACBanned": false,
                        "NumberOfVACBans": 0,
                        "DaysSinceLastBan": 90,
                        "NumberOfGameBans": 1,
                        "EconomyBan": "none"
                    }
                """.trimIndent()
                // Friends of friends - natural distribution of bans
                else -> {
                    val fofId = id.toLongOrNull() ?: 0
                    val baseId = 76561197960266000L
                    if (fofId >= baseId && fofId < baseId + 100) {
                        val fofIndex = (fofId - baseId).toInt()
                        // Friends of VAC banned players have higher ban rates (clustering)
                        // 001-008: Friend 2's network (4 VAC, 2 game, 2 clean)
                        // 009-013: Friend 5's network (3 VAC, 1 game, 1 clean)
                        // 014-017: Friend 8's network (2 VAC, 1 game, 1 clean)
                        // 018-020: Friend 12's network (1 VAC, 1 game, 1 clean)
                        // 021+: Mostly clean players
                        when (fofIndex) {
                            0, 2, 4, 6 -> """
                                {
                                    "SteamId": "$id",
                                    "CommunityBanned": false,
                                    "VACBanned": true,
                                    "NumberOfVACBans": 1,
                                    "DaysSinceLastBan": 200,
                                    "NumberOfGameBans": 0,
                                    "EconomyBan": "none"
                                }
                            """.trimIndent()
                            1, 5, 9, 12, 15, 19 -> """
                                {
                                    "SteamId": "$id",
                                    "CommunityBanned": false,
                                    "VACBanned": false,
                                    "NumberOfVACBans": 0,
                                    "DaysSinceLastBan": 150,
                                    "NumberOfGameBans": 1,
                                    "EconomyBan": "none"
                                }
                            """.trimIndent()
                            8, 10, 14, 18 -> """
                                {
                                    "SteamId": "$id",
                                    "CommunityBanned": false,
                                    "VACBanned": true,
                                    "NumberOfVACBans": 2,
                                    "DaysSinceLastBan": 400,
                                    "NumberOfGameBans": 0,
                                    "EconomyBan": "none"
                                }
                            """.trimIndent()
                            else -> """
                                {
                                    "SteamId": "$id",
                                    "CommunityBanned": false,
                                    "VACBanned": false,
                                    "NumberOfVACBans": 0,
                                    "DaysSinceLastBan": 0,
                                    "NumberOfGameBans": 0,
                                    "EconomyBan": "none"
                                }
                            """.trimIndent()
                        }
                    } else {
                        // Default clean profile for unknown IDs
                        """
                            {
                                "SteamId": "$id",
                                "CommunityBanned": false,
                                "VACBanned": false,
                                "NumberOfVACBans": 0,
                                "DaysSinceLastBan": 0,
                                "NumberOfGameBans": 0,
                                "EconomyBan": "none"
                            }
                        """.trimIndent()
                    }
                }
            }
        }

        return ResponseEntity.ok("""
            {
                "players": [${bans.joinToString(",")}]
            }
        """.trimIndent())
    }

    @GetMapping("/ISteamUser/GetFriendList/v0001/", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun getFriendsList(
        @RequestParam steamid: String,
        @RequestParam(required = false) relationship: String?
    ): ResponseEntity<String> {
        return if (steamid == testSteamId) {
            val friends = mockFriends.mapIndexed { index, friendId ->
                val timestamp = 1577836800 + (index * 86400) // Starting from 2020-01-01
                """
                    {
                        "steamid": "$friendId",
                        "relationship": "friend",
                        "friend_since": $timestamp
                    }
                """.trimIndent()
            }

            ResponseEntity.ok("""
                {
                    "friendslist": {
                        "friends": [${friends.joinToString(",")}]
                    }
                }
            """.trimIndent())
        } else if (steamid in mockFriends) {
            // Return friends of friends for mock friends
            val fofList = friendsOfFriends[steamid] ?: emptyList()
            val friends = fofList.mapIndexed { index, friendId ->
                val timestamp = 1577836800 + (index * 86400)
                """
                    {
                        "steamid": "$friendId",
                        "relationship": "friend",
                        "friend_since": $timestamp
                    }
                """.trimIndent()
            }

            ResponseEntity.ok("""
                {
                    "friendslist": {
                        "friends": [${friends.joinToString(",")}]
                    }
                }
            """.trimIndent())
        } else {
            ResponseEntity.status(401).body("""
                {
                    "error": "Friends list is private"
                }
            """.trimIndent())
        }
    }

    @GetMapping("/IPlayerService/GetOwnedGames/v1/", produces = [MediaType.APPLICATION_JSON_VALUE])
    fun getOwnedGames(
        @RequestParam steamid: String,
        @RequestParam(name = "appids_filter", required = false) appIdsFilter: List<String>?,
        @RequestParam(required = false) include_played_free_games: String?
    ): ResponseEntity<String> {
        return if (steamid == testSteamId) {
            // CS2 App ID is 730, return 1234 hours (74040 minutes) for Gabe
            ResponseEntity.ok("""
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
            """.trimIndent())
        } else if (steamid in mockFriends) {
            // Return varying playtime for mock friends
            val index = mockFriends.indexOf(steamid)
            val playtime = (index + 1) * 12000 // 200, 400, 600, 800, 1000 hours
            ResponseEntity.ok("""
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
            """.trimIndent())
        } else {
            // Return empty for unknown users
            ResponseEntity.ok("""
                {
                    "response": {
                        "games": []
                    }
                }
            """.trimIndent())
        }
    }
}
