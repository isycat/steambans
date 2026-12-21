package com.isycat.steambans.shared

import com.isycat.steambans.shared.logic.AccountAgeFormatter
import com.isycat.steambans.shared.logic.SimpleDate
import com.isycat.steambans.shared.logic.SmurfMatcher
import com.isycat.steambans.shared.logic.SteamInputParser
import com.isycat.steambans.shared.model.BanInfo
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SmurfMatchType
import com.isycat.steambans.shared.model.SteamAliasEntry
import com.isycat.steambans.shared.model.SteamInputType
import com.isycat.steambans.shared.model.SteamJson
import com.isycat.steambans.shared.model.SteamPlayer
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedLogicTests {
    private fun <T> runSync(block: suspend () -> T): T {
        var outcome: Result<T>? = null
        block.startCoroutine(
            object : Continuation<T> {
                override val context = EmptyCoroutineContext
                override fun resumeWith(result: Result<T>) {
                    outcome = result
                }
            },
        )
        return requireNotNull(outcome) { "Suspend block did not complete synchronously" }.getOrThrow()
    }

    @Test
    fun parsesAllSteamInputFormats() {
        val id64 = SteamInputParser.parseSteamInput("76561197960287930")
        assertEquals(SteamInputType.STEAM_ID_64, id64.type)
        assertEquals("76561197960287930", SteamInputParser.convertToSteamId64(id64))

        // High valid SteamID64 starting with 7656120...
        val highId64 = SteamInputParser.parseSteamInput("76561202255233023")
        assertEquals(SteamInputType.STEAM_ID_64, highId64.type)
        assertEquals("76561202255233023", SteamInputParser.convertToSteamId64(highId64))

        val profileUrl = SteamInputParser.parseSteamInput("https://steamcommunity.com/profiles/76561197960287930/")
        assertEquals(SteamInputType.STEAM_ID_64, profileUrl.type)
        assertEquals("76561197960287930", profileUrl.value)
        assertTrue(profileUrl.isExplicitId)

        val schemelessProfileUrl = SteamInputParser.parseSteamInput("steamcommunity.com/profiles/76561197960287930/friends")
        assertEquals(SteamInputType.STEAM_ID_64, schemelessProfileUrl.type)
        assertEquals("76561197960287930", schemelessProfileUrl.value)

        val vanityUrl = SteamInputParser.parseSteamInput("https://steamcommunity.com/id/gabelogannewell/")
        assertEquals(SteamInputType.VANITY, vanityUrl.type)
        assertEquals("gabelogannewell", vanityUrl.value)
        assertTrue(vanityUrl.isExplicitId)

        val numericVanityUrl = SteamInputParser.parseSteamInput("steamcommunity.com/id/1337/")
        assertEquals(SteamInputType.VANITY, numericVanityUrl.type)
        assertEquals("1337", numericVanityUrl.value)
        assertTrue(numericVanityUrl.isExplicitId)

        val id32 = SteamInputParser.parseSteamInput("22202")
        assertEquals(SteamInputType.STEAM_ID_32, id32.type)
        assertFalse(id32.isExplicitId)
        assertEquals("76561197960287930", SteamInputParser.convertToSteamId64(id32))

        val oldSteamId = SteamInputParser.parseSteamInput("STEAM_0:0:11101")
        assertEquals(SteamInputType.STEAM_ID, oldSteamId.type)
        assertEquals("76561197960287930", SteamInputParser.convertToSteamId64(oldSteamId))

        val steamId3 = SteamInputParser.parseSteamInput("[U:1:22202]")
        assertEquals(SteamInputType.STEAM_ID_3, steamId3.type)
        assertEquals("76561197960287930", SteamInputParser.convertToSteamId64(steamId3))

        val steamId3NoBrackets = SteamInputParser.parseSteamInput("u:1:22202")
        assertEquals(SteamInputType.STEAM_ID_3, steamId3NoBrackets.type)
        assertEquals("76561197960287930", SteamInputParser.convertToSteamId64(steamId3NoBrackets))

        assertFailsWith<IllegalArgumentException> {
            SteamInputParser.parseSteamInput("https://steamcommunity.com/profiles/invalid")
        }
        assertFailsWith<IllegalArgumentException> {
            SteamInputParser.parseSteamInput("https://steamcommunity.com/profiles/76123456789012345")
        }
    }

    @Test
    fun handlesRandomNumericProfileIdsWithoutConfusion() {
        // Fake 17-digit numbers starting with 76 outside valid SteamID64 range must be treated as VANITY
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("76000000000000000").type)
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("76123456789012345").type)
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("76561197960265728").type) // account 0
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("76561202255233024").type) // > max uint32

        // Leading zeros and "0" are never valid SteamID32 -> VANITY
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("0").type)
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("007").type)
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("0001234").type)

        // Numbers above MAX_UINT32 (and not 17-digit SteamID64) -> VANITY
        assertEquals(SteamInputType.VANITY, SteamInputParser.parseSteamInput("999999999999").type)

        // Deep link `/id/1337` preserves explicit VANITY semantics
        val parsedPath = SteamInputParser.parseSteamPath("/id/1337")
        assertNotNull(parsedPath)
        assertEquals(SteamInputType.VANITY, parsedPath.type)
        assertEquals("1337", parsedPath.value)
        assertTrue(parsedPath.isExplicitId)

        // Bare numeric ID tries vanity resolution first, falling back to SteamID32 if not a vanity URL
        val resolvedAsVanity = runSync {
            SteamInputParser.resolveSteamId64(
                parsed = SteamInputParser.parseSteamInput("1337"),
                resolveVanityOrNull = { vanity -> if (vanity == "1337") "76561197960265734" else null },
            )
        }
        assertEquals("76561197960265734", resolvedAsVanity)

        val resolvedAsId32Fallback = runSync {
            SteamInputParser.resolveSteamId64(
                parsed = SteamInputParser.parseSteamInput("22202"),
                resolveVanityOrNull = { null },
            )
        }
        assertEquals("76561197960287930", resolvedAsId32Fallback)

        // Bare SteamID64 falls back to vanity if no Steam player exists at that SteamID64
        val resolvedId64Fallback = runSync {
            SteamInputParser.resolveSteamId64(
                parsed = SteamInputParser.parseSteamInput("76561198000000001"),
                resolveVanityOrNull = { vanity -> if (vanity == "76561198000000001") "76561197960287930" else null },
                playerExists = { false },
            )
        }
        assertEquals("76561197960287930", resolvedId64Fallback)

        // Vanity slug extraction ignores `/profiles/` and numeric `/id/` URLs
        assertEquals(
            "gabelogannewell",
            SteamInputParser.extractVanityFromProfileUrl("https://steamcommunity.com/id/gabelogannewell/"),
        )
        assertNull(SteamInputParser.extractVanityFromProfileUrl("https://steamcommunity.com/profiles/76561197960287930/"))
        assertNull(SteamInputParser.extractVanityFromProfileUrl("https://steamcommunity.com/id/1337/"))
    }

    @Test
    fun extractsSteamIdFromDeepLinkPaths() {
        assertEquals("gabelogannewell", SteamInputParser.extractSteamIdFromPath("/gabelogannewell"))
        assertEquals("gabelogannewell", SteamInputParser.extractSteamIdFromPath("/id/gabelogannewell"))
        assertEquals("gabelogannewell", SteamInputParser.extractSteamIdFromPath("/id/gabelogannewell/"))
        assertEquals("76561197960287930", SteamInputParser.extractSteamIdFromPath("/profiles/76561197960287930"))
        assertEquals("76561197960287930", SteamInputParser.extractSteamIdFromPath("/profiles/76561197960287930/"))
        assertNull(SteamInputParser.extractSteamIdFromPath("/"))
        assertNull(SteamInputParser.extractSteamIdFromPath("/index.html"))
    }

    @Test
    fun deserializesAliasesWithUnknownTimechangedField() {
        val json = """[{"newname":"Bad Hacker","timechanged":"18 Jun, 2023 @ 8:23pm"},""" +
            """{"newname":"SuperSonic16","timechanged":"8 Jun, 2023 @ 5:29am"}]"""

        val aliases = SteamJson.decodeFromString<List<SteamAliasEntry>>(json)

        assertEquals(listOf("Bad Hacker", "SuperSonic16"), aliases.map { it.newname })
    }

    @Test
    fun avoidsStopWordAndShortSubstringFalsePositives() {
        val shouldNotMatch = listOf(
            // Stop words & placeholders
            "The" to "The Gabester",
            "The" to "Matthew",
            "The" to "Heather",
            "The Boss" to "The Man",
            "The Reaper" to "The Gabester",
            "Niko_CS2" to "S1mple_CS2",
            "Gabe_Smurf" to "Bob_Smurf",
            "Pro_Gabe" to "Pro_Alex",
            "DarkKnight" to "DarkSoul",
            "Dark" to "DarkAngel",
            "Art" to "Spartan",
            "Cat" to "Education",
            "Mike" to "Nike",
            "Unknown" to "Unknown",
            "Test Friend 1" to "Test Friend 2",
            "Player 1" to "Player 2",
            "Player" to "Player",
            "PLAYER" to "PLAYER",
            "THE" to "THE",
            "NAVI" to "NAVI",
            "Bot" to "Bot",
            "." to ".",
            "..." to "...",
            "?" to "?",
            "123" to "123",
            "gg" to "gg",
            "Pro" to "Pro",
            "CS2" to "CS2",
            // Shared single word / multi-word names that are obviously different people
            "the cool guy" to "the suspect ok",
            "the cool suspect" to "the suspect ok",
            "the suspect ok" to "suspect",
            "the cool guy" to "cool",
            "Dark Shadow Steve" to "Cool Fire Steve",
            "Happy Camper" to "Happy",
            "Toxic Avenger" to "Toxic",
            "Silent Assassin" to "Silent",
            "Purple Elephant" to "Purple",
            "Bob Smith" to "Bob Jones",
            "John Smith" to "John Wick",
            "Fire Dragon" to "Ice Dragon",
            "Bread Wizard" to "Dark Wizard",
            "Bread Wizard" to "Bread Man",
            "Sir Crouton" to "Sir Lancelot",
            "FaZe Niko" to "FaZe Rain",
            "[NAVI] s1mple" to "[NAVI] b1t",
            "John Smith" to "John",
            "Dark Wizard" to "Wizard",
            // Normal 2-letter doubles must NEVER be collapsed into different English words
            "Good" to "God",
            "Shoot" to "Shot",
            "Speed" to "Sped",
            "Loose" to "Lose",
            "Dinner" to "Diner",
            "Dessert" to "Desert",
            "Supper" to "Super",
            "Latter" to "Later",
            "Comma" to "Coma",
            "Cutter" to "Cuter",
            // No fuzzy / edit-distance / rhyme matching
            "Bonk" to "Donk",
            "Bread" to "Break",
            "Bread" to "Dread",
            "Wizard" to "Lizard",
            "Cookie" to "Rookie",
            "Monkey" to "Donkey",
            "Rocket" to "Pocket",
            "Danger" to "Ranger",
            "Shadow" to "Shallow",
            "Spark" to "Shark",
            "House" to "Mouse",
            "Light" to "Night",
            "Potatoes" to "Tomatoes",
            "GabeNewell" to "GabeNewelt",
            "ShadowWolf" to "SahdowWolf",
            "Karrigan" to "Karirgan",
            // No arbitrary mid-word substring matching without CaseShift or separator boundaries
            "Hell" to "Hello",
            "Mark" to "Market",
            "Band" to "Bandit",
            "Bread" to "Gingerbread",
            "Goose" to "Mongoose",
            "Star" to "Starlight",
            "Fire" to "Fireplace",
            "Rain" to "Rainbow",
            "Gabe" to "Gabester",
            "GabeNewell" to "GabeNewellist",
            "ShadowWolf" to "ShadowWolves",
            // Slavic / Cyrillic rhyme & short-word false positives
            "Саша" to "Паша",
            "Саша" to "Маша",
            "Саша" to "Даша",
            "Саша" to "Саша Про",
            "Волк" to "Volt",
            "Волк" to "Folk",
        )

        for ((a, b) in shouldNotMatch) {
            assertEquals(0.0, SmurfMatcher.getNameSimilarity(a, b), "Expected no match for '$a' vs '$b'")
            assertEquals(0.0, SmurfMatcher.getNameSimilarity(b, a), "Expected symmetric no match for '$b' vs '$a'")
        }
    }

    @Test
    fun matchesSmartVariationsSymmetrically() {
        val shouldMatch = listOf(
            "Gabe Newell" to "GabeNewell",
            "Gabe Newell" to "Gabe_2",
            "GabeNewell" to "Gabe_2", // CaseShift boundary ("Gabe" + "Newell") vs separator ("Gabe" + "_2")
            "Gabe-Newell" to "Gabe_2", // Separator boundary + explicit alt marker
            "AwesomeGabeNewell" to "GabeNewell", // Multi-token CaseShift boundary
            "Awesome_Gabe_Newell" to "GabeNewell", // Multi-token separator boundary
            "Gabe Newell" to "Newell Gabe",
            "Gabe_Alt" to "Gabe_Smurf",
            "[NAVI] s1mple" to "Simple | key-drop.com",
            "xX_ShadowWolf_Xx" to "ShadowWolf_Alt",
            "xX_GooseWithADeagle_420_Xx" to "GooseWithADeagle420",
            "S1mple" to "Simple",
            "m0NESY" to "mONESY",
            "D0nk" to "Donk",
            "4lex" to "Alex",
            "Niko" to "Nikooo",
            "The Gabester" to "Gabester",
            "𝐍𝐢𝐤𝐨" to "Niko",
            "Ｎｉｋｏ" to "Niko",
            "Níkö" to "Niko",
            "Аlex" to "Alex", // Cyrillic А homoglyph inside mostly-Latin name
            "King" to "King_2",
            "DarkKing" to "DarkKing_Alt",
            "Wolf" to "Wolf_Alt",
        )

        for ((a, b) in shouldMatch) {
            val ab = SmurfMatcher.getNameSimilarity(a, b)
            val ba = SmurfMatcher.getNameSimilarity(b, a)
            assertTrue(ab >= 0.78, "Expected strong match (>= 0.78) for '$a' vs '$b', got $ab")
            assertEquals(ab, ba, "Expected symmetric score for '$a' vs '$b'")
        }
    }

    @Test
    fun matchesMostlyCyrillicNamesViaLatinTransliterationPass() {
        assertTrue(SmurfMatcher.isMostlyCyrillic("Волк"))
        assertTrue(SmurfMatcher.isMostlyCyrillic("Волк CS"))
        assertFalse(SmurfMatcher.isMostlyCyrillic("Аlex")) // 1 Cyrillic homoglyph vs 3 Latin
        assertFalse(SmurfMatcher.isMostlyCyrillic("Volk"))

        val cyrillicPairs = listOf(
            "Волк" to "Volk",
            "Волк_CS2" to "Volk99",
            "Александр" to "Aleksandr",
            "Максим" to "Maxim",
            "Дмитрий" to "Dmitry",
            "Саша" to "Sasha_Alt",
            "Кирилл" to "Kiril",
            "Артём" to "Artem",
            "Медведь" to "Medved99",
        )

        for ((cyr, lat) in cyrillicPairs) {
            val score1 = SmurfMatcher.getNameSimilarity(cyr, lat)
            val score2 = SmurfMatcher.getNameSimilarity(lat, cyr)
            assertTrue(score1 >= 0.78, "Expected Cyrillic-Latin match (>= 0.78) for '$cyr' vs '$lat', got $score1")
            assertEquals(score1, score2, "Expected symmetric Cyrillic-Latin score for '$cyr' vs '$lat'")
        }

        // Unrelated Cyrillic names must NOT match
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("Волк", "Медведь"))
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("Волк", "Alexander"))
    }

    @Test
    fun detectsTwoWaySmurfMatchesAndSortsFriends() {
        val profile = ProfileSummary(
            id64 = "76561197960287930",
            persona = "Gabe Newell",
            profileUrl = "https://steamcommunity.com/id/gabelogannewell/",
            recentNames = listOf("The Gabester", "gaben-dev"),
            vacBanned = false,
            vacBans = 0,
            daysSinceLastBan = 0,
            gameBans = 0,
        )

        val directSmurf = FriendData(
            player = SteamPlayer(steamid = "1", personaname = "GabeNewell"),
            bans = BanInfo(steamId = "1"),
        )
        val recentSmurf = FriendData(
            player = SteamPlayer(steamid = "2", personaname = "The Gabester"),
            bans = BanInfo(steamId = "2"),
        )
        val reverseRecentSmurf = FriendData(
            player = SteamPlayer(steamid = "6", personaname = "Totally Different"),
            bans = BanInfo(steamId = "6"),
            recentNames = listOf("Gabe Newell"),
            aliasesLoaded = true,
        )
        val sharedRecentSmurf = FriendData(
            player = SteamPlayer(steamid = "7", personaname = "Another Name"),
            bans = BanInfo(steamId = "7"),
            recentNames = listOf("gaben-dev"),
            aliasesLoaded = true,
        )
        val vanitySmurf = FriendData(
            player = SteamPlayer(
                steamid = "8",
                personaname = "AnonymousX",
                profileurl = "https://steamcommunity.com/id/gabenewell2/",
            ),
            bans = BanInfo(steamId = "8"),
        )
        val vacFriend = FriendData(
            player = SteamPlayer(steamid = "3", personaname = "Zed"),
            bans = BanInfo(steamId = "3", vacBanned = true, numberOfVacBans = 1),
        )
        val gameBanFriend = FriendData(
            player = SteamPlayer(steamid = "4", personaname = "Alpha"),
            bans = BanInfo(steamId = "4", numberOfGameBans = 2),
        )
        val cleanFriend = FriendData(
            player = SteamPlayer(steamid = "5", personaname = "Beta"),
            bans = BanInfo(steamId = "5"),
        )

        val directMatch = SmurfMatcher.getSmurfMatch(directSmurf, profile)
        assertEquals(SmurfMatchType.DIRECT, directMatch?.type)
        assertNotNull(directMatch?.reason)

        assertEquals(SmurfMatchType.RECENT, SmurfMatcher.getSmurfMatch(recentSmurf, profile)?.type)
        assertEquals(SmurfMatchType.RECENT, SmurfMatcher.getSmurfMatch(reverseRecentSmurf, profile)?.type)
        assertEquals(SmurfMatchType.RECENT, SmurfMatcher.getSmurfMatch(sharedRecentSmurf, profile)?.type)
        assertEquals(SmurfMatchType.RECENT, SmurfMatcher.getSmurfMatch(vanitySmurf, profile)?.type)
        assertNull(SmurfMatcher.getSmurfMatch(cleanFriend, profile))

        // Generic single words or partial matches in historical aliases must NOT trigger false-positive smurf matches
        val genericAliasProfile = profile.copy(recentNames = listOf("Ghost", "Alex", "Player", "."))
        val genericAliasFriend = FriendData(
            player = SteamPlayer(steamid = "99", personaname = "CompletelyDifferent"),
            bans = BanInfo(steamId = "99"),
            recentNames = listOf("Ghost", "Alex", "Player", ".", "Gabe_2"),
            aliasesLoaded = true,
        )
        assertNull(
            SmurfMatcher.getSmurfMatch(genericAliasFriend, genericAliasProfile),
            "Generic or partial historical alias overlap must not trigger a smurf match",
        )

        val sorted = SmurfMatcher.sortFriends(
            listOf(cleanFriend, recentSmurf, gameBanFriend, directSmurf, vacFriend),
            profile,
        )
        assertEquals(listOf("3", "4", "1", "2", "5"), sorted.map { it.player.steamid })

        val allFriends = listOf(
            cleanFriend,
            recentSmurf,
            gameBanFriend,
            directSmurf,
            vacFriend,
            reverseRecentSmurf,
            sharedRecentSmurf,
            vanitySmurf,
        )
        val analysis = SmurfMatcher.analyzeFriends(allFriends, profile)
        assertEquals(SmurfMatcher.sortFriends(allFriends, profile), analysis.sortedFriends)
        assertEquals(SmurfMatcher.getStrongestSmurfMatch(allFriends, profile), analysis.strongestMatch)
        assertEquals(1, analysis.vacCount)
        assertEquals(1, analysis.gameCount)
        for (friend in allFriends) {
            assertEquals(
                SmurfMatcher.getSmurfMatch(friend, profile),
                analysis.matchesById[friend.player.steamid],
                "analyzeFriends match mismatch for ${friend.player.steamid}",
            )
        }
    }

    @Test
    fun rejectsFuzzyTyposAndArbitrarySubstrings() {
        // No fuzzy edit-distance matching and no mid-word substring matching
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("ShadowWolf", "SahdowWolf"))
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("Karrigan", "Karirgan"))
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("GabeNewell", "GabeNewelt"))
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("ShadowWolf", "ZephyrDragon"))
        assertEquals(0.0, SmurfMatcher.getNameSimilarity("Karrigan", "Bumblebee"))
    }

    @Test
    fun sanitizesProfileUrlsAndBoundsHostileInputs() {
        assertEquals(
            "https://steamcommunity.com/id/gabelogannewell/",
            SteamInputParser.sanitizeSteamProfileUrl("https://steamcommunity.com/id/gabelogannewell/"),
        )
        assertEquals(
            "https://steamcommunity.com/profiles/76561197960287930/",
            SteamInputParser.sanitizeSteamProfileUrl("http://steamcommunity.com/profiles/76561197960287930/"),
        )
        assertEquals(
            "https://steamcommunity.com/profiles/76561197960287930",
            SteamInputParser.sanitizeSteamProfileUrl("javascript:alert(1)", "76561197960287930"),
        )
        assertEquals(
            "https://steamcommunity.com/profiles/76561197960287930",
            SteamInputParser.sanitizeSteamProfileUrl("https://evil.example/id/phish", "76561197960287930"),
        )
        assertEquals("#", SteamInputParser.sanitizeSteamProfileUrl("javascript:alert(1)", null))
        assertEquals("#", SteamInputParser.sanitizeSteamProfileUrl("data:text/html,<script>", "not-a-steamid"))

        assertFailsWith<IllegalArgumentException> {
            SteamInputParser.parseSteamInput("a".repeat(600))
        }

        // Oversized names are bounded cleanly without errors
        val longA = "ShadowWolf_" + "z".repeat(400)
        val longB = "ShadowWolf_" + "z".repeat(400)
        assertTrue(SmurfMatcher.getNameSimilarity(longA, longB) >= 0.9)
    }

    @Test
    fun formatsAccountAgeAndTextSummary() {
        val date = AccountAgeFormatter.epochSecondsToDate(1063407589L) // Sep 12, 2003
        assertEquals(SimpleDate(2003, 9, 12), date)
        assertEquals("Sep 12, 2003", AccountAgeFormatter.formatUsDate(date))
        assertEquals("1,234 hrs", AccountAgeFormatter.formatPlaytime(74040))

        val summary = ProfileSummary(
            id64 = "76561197960287930",
            persona = "Gabe Newell",
            profileUrl = "https://steamcommunity.com/id/gabelogannewell/",
            vacBanned = false,
            vacBans = 0,
            daysSinceLastBan = 0,
            gameBans = 0,
            timeCreated = 1063407589L,
            friendCount = 20,
            friendVacCount = 5,
            friendGameCount = 3,
        )
        val text = AccountAgeFormatter.generateTextSummary(summary)
        assertNotNull(text)
        assertEquals(
            "76561197960287930: No Bans on record, created Sep 12 2003. Friends: 5 VAC bans(25%), 3 Game Bans(15%)",
            text,
        )

        val bannedSummary = summary.copy(
            gameBans = 1,
            communityBanned = true,
            economyBan = "banned",
        )
        assertEquals(
            "76561197960287930: 1 Game Ban, Community Ban, Trade Ban on record, created Sep 12 2003. " +
                "Friends: 5 VAC bans(25%), 3 Game Bans(15%)",
            AccountAgeFormatter.generateTextSummary(bannedSummary),
        )
    }
}
