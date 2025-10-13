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

    // Mock friends with varying ban statuses
    private val mockFriends = listOf(
        "76561197960265729", // Friend 1 - No bans
        "76561197960265730", // Friend 2 - VAC banned
        "76561197960265731", // Friend 3 - Game banned
        "76561197960265732", // Friend 4 - No bans (Gabe_2 - smurf name match)
        "76561197960265733", // Friend 5 - VAC banned
        "76561197960265734", // Friend 6 - No bans (GabeNewell - smurf name match)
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
                else -> null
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
                "76561197960265730", "76561197960265733" -> """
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
