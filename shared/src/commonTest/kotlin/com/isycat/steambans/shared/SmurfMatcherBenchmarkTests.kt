package com.isycat.steambans.shared

import com.isycat.steambans.shared.logic.SmurfMatcher
import com.isycat.steambans.shared.model.BanInfo
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SteamPlayer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Curated, pre-labeled benchmark of realistic & synthetic Steam CS2 names, alias histories,
 * and full friend-list scenarios calibrated to the bar:
 * "If you say 'that's a smurf', does a human call you an idiot?"
 */
class SmurfMatcherBenchmarkTests {

    private data class LabeledPair(
        val nameA: String,
        val nameB: String,
        val expectedSmurf: Boolean,
        val category: String,
    )

    private val labeledPairs: List<LabeledPair> = listOf(
        // =========================================================================
        // TRUE POSITIVES — Human immediately agrees: "yes, that's clearly an alt/smurf"
        // =========================================================================
        // Exact, casing, spacing, separators, decorations
        LabeledPair("GooseWithADeagle420", "xX_GooseWithADeagle_420_Xx", true, "decorations+digits"),
        LabeledPair("GooseWithADeagle", "goose_with_a_deagle", true, "case+separators"),
        LabeledPair("GooseWithADeagle", "Goose-With-A-Deagle", true, "hyphens"),
        LabeledPair("Gabe Newell", "GabeNewell", true, "spacing"),
        LabeledPair("Gabe Newell", "Newell Gabe", true, "word-order"),
        LabeledPair("NightmareFuel", "nightmare.fuel", true, "dot-separator"),
        LabeledPair("VortexStrike", "VortexStrike_99", true, "trailing-digits"),
        LabeledPair("VortexStrike", "VortexStrike2025", true, "year-suffix"),
        LabeledPair("Karrigan", "Karrigan_2", true, "account-number"),
        LabeledPair("Gabe Newell", "Gabe_2", true, "leading-token-alt-number"),
        LabeledPair("GabeNewell", "Gabe_2", true, "caseshift-alt-number"),
        LabeledPair("Gabe-Newell", "Gabe_Alt", true, "separator-alt-suffix"),
        LabeledPair("AwesomeGabeNewell", "GabeNewell", true, "caseshift-contiguous"),
        LabeledPair("Awesome_Gabe_Newell", "GabeNewell", true, "separator-contiguous"),

        // Explicit alt / smurf / platform wrappers
        LabeledPair("ShadowWolf", "ShadowWolf_Alt", true, "alt-suffix"),
        LabeledPair("xX_ShadowWolf_Xx", "ShadowWolf_Smurf", true, "decorations+smurf"),
        LabeledPair("DarkKing", "DarkKing_Alt", true, "generic-compound+alt"),
        LabeledPair("Wolf", "Wolf_Alt", true, "single-generic+alt"),
        LabeledPair("King", "King_2", true, "single-generic+number"),
        LabeledPair("ropz", "ropz_main", true, "main-suffix"),
        LabeledPair("m0NESY", "m0NESY_CS2", true, "cs2-suffix"),
        LabeledPair("Niko", "Niko_TTV", true, "ttv-suffix"),
        LabeledPair("Karrigan", "Karrigan_live", true, "live-suffix"),
        LabeledPair("ZywOo", "ZywOo_official", true, "official-suffix"),
        LabeledPair("sh1ro", "sh1ro_smurf", true, "smurf-suffix"),
        LabeledPair("The Gabester", "Gabester", true, "leading-the-distinctive"),

        // Clan tags & promo gambling site domains
        LabeledPair("[NAVI] s1mple", "Simple | key-drop.com", true, "clan+promo+leet"),
        LabeledPair("(FPL) donk666", "donk | cs.money", true, "bracket+digits+promo"),
        LabeledPair("<EU> ZywOo", "zywoo | hellcase.com", true, "angle-tag+promo"),
        LabeledPair("[G2] huNter", "hunter | skinclub.gg", true, "clan+promo"),
        LabeledPair("ropz | csgoroll.com", "[FAZE] ropz", true, "promo+clan"),

        // Leetspeak, Unicode fonts, diacritics, visual homoglyphs
        LabeledPair("S1mple", "Simple", true, "leet"),
        LabeledPair("m0NESY", "mONESY", true, "leet-caps"),
        LabeledPair("D0nk", "Donk", true, "leet"),
        LabeledPair("4lex", "Alex", true, "leading-leet"),
        LabeledPair("sh1ro", "shiro", true, "leet"),
        LabeledPair("k0nfig", "konfig", true, "leet"),
        LabeledPair("f0rest", "forest", true, "leet"),
        LabeledPair("d3v1ce", "device", true, "multi-leet"),
        LabeledPair("𝐍𝐢𝐤𝐨", "Niko", true, "math-bold"),
        LabeledPair("Ｎｉｋｏ", "Niko", true, "fullwidth"),
        LabeledPair("Níkö", "Niko", true, "diacritics"),
        LabeledPair("Аlex", "Alex", true, "cyrillic-homoglyph"),
        LabeledPair("Ѕhroud", "Shroud", true, "cyrillic-homoglyph"),
        LabeledPair("Niko", "Nikooo", true, "3plus-stretch"),
        LabeledPair("donk", "donkkkk", true, "3plus-stretch"),
        LabeledPair("GooseWithADeagle", "GoooooseWithADeagle", true, "3plus-stretch"),

        // Exact Cyrillic <-> Latin handles
        LabeledPair("Волк", "Volk", true, "cyrillic-exact"),
        LabeledPair("Волк_CS2", "Volk99", true, "cyrillic+wrapper+digits"),
        LabeledPair("Максим", "Maxim", true, "cyrillic-phonetic"),
        LabeledPair("Дмитрий", "Dmitry", true, "cyrillic-phonetic"),
        LabeledPair("Александр", "Aleksandr", true, "cyrillic-exact"),
        LabeledPair("Саша", "Sasha_Alt", true, "cyrillic+alt"),
        LabeledPair("Кирилл", "Kiril", true, "cyrillic-double-l"),
        LabeledPair("Артём", "Artem", true, "cyrillic-yo"),
        LabeledPair("Медведь", "Medved99", true, "cyrillic+digits"),
        LabeledPair("Никита", "Nikita_2", true, "cyrillic+digits"),
        LabeledPair("Даниил", "Daniil", true, "cyrillic-exact"),

        // =========================================================================
        // HARD NEGATIVES — Calling any of these a smurf makes a human call you an idiot
        // =========================================================================
        // Multi-word English phrases & shared articles/adjectives
        LabeledPair("the cool guy", "the suspect ok", false, "unrelated-the-phrase"),
        LabeledPair("the cool suspect", "the suspect ok", false, "different-adjectives"),
        LabeledPair("the suspect ok", "suspect", false, "3word-vs-common-word"),
        LabeledPair("the cool guy", "cool", false, "3word-vs-common-word"),
        LabeledPair("the cool guy", "cool guy", false, "generic-the-phrase"),
        LabeledPair("the big boss", "the big cheese", false, "shared-prefix-words"),
        LabeledPair("the dark knight", "the dark lord", false, "shared-prefix-words"),
        LabeledPair("a good boy", "a bad boy", false, "shared-article-noun"),
        LabeledPair("not a cheater", "not a smurf", false, "shared-prefix"),
        LabeledPair("just a guy", "just a kid", false, "shared-prefix"),
        LabeledPair("my friend bob", "my friend tom", false, "shared-prefix"),
        LabeledPair("mr cool guy", "mr nice guy", false, "shared-mr-guy"),
        LabeledPair("Dark Shadow Steve", "Cool Fire Steve", false, "deleted-generic-trap"),
        LabeledPair("Super Happy Gamer", "Mega Happy Man", false, "deleted-generic-trap"),
        LabeledPair("Evil Suspect Boy", "The Suspect Ok", false, "deleted-generic-trap"),
        LabeledPair("Blue Cheese Man", "Red Cheese Guy", false, "deleted-generic-trap"),
        LabeledPair("Cold Pizza Guy", "Hot Pizza Boy", false, "deleted-generic-trap"),

        // Single common word / adjective vs multi-word name
        LabeledPair("Happy", "Happy Camper", false, "adj-vs-phrase"),
        LabeledPair("Toxic", "Toxic Avenger", false, "adj-vs-phrase"),
        LabeledPair("Silent", "Silent Assassin", false, "adj-vs-phrase"),
        LabeledPair("Purple", "Purple Elephant", false, "adj-vs-phrase"),
        LabeledPair("Crispy", "Crispy Bacon", false, "unlisted-adj-vs-phrase"),
        LabeledPair("Sleepy", "Sleepy Joe", false, "unlisted-adj-vs-phrase"),
        LabeledPair("Random", "Random Person", false, "unlisted-adj-vs-phrase"),
        LabeledPair("Salty", "Salty Dog", false, "unlisted-adj-vs-phrase"),
        LabeledPair("Grumpy", "Grumpy Cat", false, "unlisted-adj-vs-phrase"),
        LabeledPair("Sneaky", "Sneaky Pete", false, "unlisted-adj-vs-phrase"),
        LabeledPair("Wizard", "Bread Wizard", false, "noun-vs-phrase"),
        LabeledPair("Bread", "Bread Man", false, "noun-vs-phrase"),
        LabeledPair("John", "John Smith", false, "firstname-vs-fullname"),
        LabeledPair("Alex", "Alex Gaming", false, "firstname-vs-phrase"),
        LabeledPair("King", "King Arthur", false, "generic-vs-phrase"),
        LabeledPair("Shadow", "Shadow Realm", false, "generic-vs-phrase"),
        LabeledPair("Ghost", "Ghost Rider", false, "generic-vs-phrase"),
        LabeledPair("Wolf", "Lone Wolf", false, "generic-vs-phrase"),
        LabeledPair("Dragon", "Fire Dragon", false, "generic-vs-phrase"),
        LabeledPair("Dark", "Dark Souls", false, "generic-vs-phrase"),

        // Two different people sharing one word / clan tag / first name
        LabeledPair("Bob Smith", "Bob Jones", false, "shared-firstname"),
        LabeledPair("John Smith", "John Wick", false, "shared-firstname"),
        LabeledPair("Alex Morgan", "Alex Turner", false, "shared-firstname"),
        LabeledPair("Fire Dragon", "Ice Dragon", false, "shared-noun"),
        LabeledPair("Bread Wizard", "Dark Wizard", false, "shared-noun"),
        LabeledPair("Sir Crouton", "Sir Lancelot", false, "shared-title"),
        LabeledPair("Doctor Who", "Doctor Doom", false, "shared-title"),
        LabeledPair("Captain Jack", "Captain Morgan", false, "shared-title"),
        LabeledPair("Super Mario", "Super Luigi", false, "shared-modifier"),
        LabeledPair("Mr Bean", "Mr Beast", false, "shared-mr"),
        LabeledPair("Lil Wayne", "Lil Peep", false, "shared-lil"),
        LabeledPair("Big Smoke", "Big Mac", false, "shared-big"),
        LabeledPair("Mad Max", "Mad Dog", false, "shared-mad"),
        LabeledPair("FaZe Niko", "FaZe Rain", false, "shared-org"),
        LabeledPair("[NAVI] s1mple", "[NAVI] b1t", false, "shared-clan-bracket"),
        LabeledPair("Team Liquid Twistzz", "Team Liquid NAF", false, "shared-org"),
        LabeledPair("G2 m0NESY", "G2 huNter", false, "shared-org"),
        LabeledPair("Vitality ZywOo", "Vitality apEX", false, "shared-org"),
        LabeledPair("TTV_Shadow", "TTV_Ghost", false, "shared-platform"),

        // Fuzzy / rhyme / 1-2 edit collisions (strictly rejected)
        LabeledPair("Bonk", "Donk", false, "rhyme"),
        LabeledPair("Bread", "Break", false, "1-edit"),
        LabeledPair("Bread", "Dread", false, "rhyme"),
        LabeledPair("Wizard", "Lizard", false, "rhyme"),
        LabeledPair("Cookie", "Rookie", false, "rhyme"),
        LabeledPair("Monkey", "Donkey", false, "rhyme"),
        LabeledPair("Rocket", "Pocket", false, "rhyme"),
        LabeledPair("Danger", "Ranger", false, "rhyme"),
        LabeledPair("Shadow", "Shallow", false, "1-edit"),
        LabeledPair("Spark", "Shark", false, "rhyme"),
        LabeledPair("House", "Mouse", false, "rhyme"),
        LabeledPair("Light", "Night", false, "rhyme"),
        LabeledPair("Flame", "Blame", false, "rhyme"),
        LabeledPair("Storm", "Store", false, "1-edit"),
        LabeledPair("Snake", "Shake", false, "1-edit"),
        LabeledPair("Crash", "Trash", false, "rhyme"),
        LabeledPair("Power", "Tower", false, "rhyme"),
        LabeledPair("Witch", "Watch", false, "1-edit"),
        LabeledPair("Demon", "Lemon", false, "rhyme"),
        LabeledPair("Sniper", "Spider", false, "2-edit"),
        LabeledPair("Ghost", "Ghast", false, "1-edit"),
        LabeledPair("Potatoes", "Tomatoes", false, "rhyme"),
        LabeledPair("ShadowWolf", "SahdowWolf", false, "no-fuzzy"),
        LabeledPair("Karrigan", "Karirgan", false, "no-fuzzy"),
        LabeledPair("GabeNewell", "GabeNewelt", false, "no-fuzzy"),
        LabeledPair("Karrigan", "Karigan", false, "no-double-collapse"),

        // Normal 2-letter English doubles (must NOT collapse)
        LabeledPair("Good", "God", false, "double-letter"),
        LabeledPair("Shoot", "Shot", false, "double-letter"),
        LabeledPair("Speed", "Sped", false, "double-letter"),
        LabeledPair("Loose", "Lose", false, "double-letter"),
        LabeledPair("Dinner", "Diner", false, "double-letter"),
        LabeledPair("Dessert", "Desert", false, "double-letter"),
        LabeledPair("Supper", "Super", false, "double-letter"),
        LabeledPair("Latter", "Later", false, "double-letter"),
        LabeledPair("Comma", "Coma", false, "double-letter"),
        LabeledPair("Cutter", "Cuter", false, "double-letter"),
        LabeledPair("Bitter", "Biter", false, "double-letter"),
        LabeledPair("Manny", "Many", false, "double-letter"),
        LabeledPair("Marry", "Mary", false, "double-letter"),
        LabeledPair("Stoop", "Stop", false, "double-letter"),
        LabeledPair("Proof", "Prof", false, "double-letter"),

        // Mid-word substrings without CaseShift or Separator boundaries
        LabeledPair("Hell", "Hello", false, "mid-word-substring"),
        LabeledPair("Mark", "Market", false, "mid-word-substring"),
        LabeledPair("Band", "Bandit", false, "mid-word-substring"),
        LabeledPair("Bread", "Gingerbread", false, "mid-word-substring"),
        LabeledPair("Goose", "Mongoose", false, "mid-word-substring"),
        LabeledPair("Star", "Starlight", false, "mid-word-substring"),
        LabeledPair("Fire", "Fireplace", false, "mid-word-substring"),
        LabeledPair("Rain", "Rainbow", false, "mid-word-substring"),
        LabeledPair("Gabe", "Gabester", false, "mid-word-substring"),
        LabeledPair("GabeNewell", "GabeNewellist", false, "mid-word-substring"),
        LabeledPair("ShadowWolf", "ShadowWolves", false, "mid-word-substring"),
        LabeledPair("Art", "Spartan", false, "mid-word-substring"),
        LabeledPair("Cat", "Education", false, "mid-word-substring"),
        LabeledPair("Nick", "Nickname", false, "mid-word-substring"),
        LabeledPair("Sand", "Sandwich", false, "mid-word-substring"),
        LabeledPair("Farm", "Farmer", false, "mid-word-substring"),
        LabeledPair("Cart", "Cartoon", false, "mid-word-substring"),
        LabeledPair("King", "Kingdom", false, "mid-word-substring"),
        LabeledPair("Head", "Headshot", false, "mid-word-substring"),
        LabeledPair("Gold", "Goldfish", false, "mid-word-substring"),
        LabeledPair("Over", "Overtime", false, "mid-word-substring"),

        // Placeholders, punctuation, short junk, esports tags
        LabeledPair(".", ".", false, "punctuation"),
        LabeledPair("...", "...", false, "punctuation"),
        LabeledPair("?", "?", false, "punctuation"),
        LabeledPair(":)", ":)", false, "emoticon"),
        LabeledPair("123", "123", false, "digits"),
        LabeledPair("gg", "gg", false, "short-junk"),
        LabeledPair("ez", "ez", false, "short-junk"),
        LabeledPair("xd", "xd", false, "short-junk"),
        LabeledPair("Player", "Player", false, "placeholder"),
        LabeledPair("PLAYER", "PLAYER", false, "placeholder-caps"),
        LabeledPair("PlAyEr", "PlAyEr", false, "placeholder-altcaps"),
        LabeledPair("SmUrF", "SmUrF", false, "placeholder-altcaps"),
        LabeledPair("Player 1", "Player 2", false, "placeholder-numbered"),
        LabeledPair("Test Friend 1", "Test Friend 2", false, "placeholder-numbered"),
        LabeledPair("Bot", "Bot", false, "placeholder"),
        LabeledPair("NAVI", "NAVI", false, "esports-tag"),
        LabeledPair("FaZe", "FaZe", false, "esports-tag"),
        LabeledPair("CS2", "CS2", false, "game-tag"),
        LabeledPair("Pro", "Pro", false, "short-generic"),
        LabeledPair("THE", "THE", false, "stopword-caps"),
        LabeledPair("Unknown", "Unknown", false, "placeholder"),
        LabeledPair("Anonymous", "Anonymous", false, "placeholder"),
        LabeledPair("Smurf", "Smurf", false, "placeholder"),
        LabeledPair("Alt", "Alt", false, "placeholder"),

        // Slavic / Cyrillic hard negatives
        LabeledPair("Саша", "Паша", false, "cyrillic-rhyme"),
        LabeledPair("Саша", "Маша", false, "cyrillic-rhyme"),
        LabeledPair("Саша", "Даша", false, "cyrillic-rhyme"),
        LabeledPair("Саша", "Саша Про", false, "cyrillic-extra-word"),
        LabeledPair("Волк", "Volt", false, "cyrillic-latin-1edit"),
        LabeledPair("Волк", "Folk", false, "cyrillic-latin-rhyme"),
        LabeledPair("Волк", "Медведь", false, "cyrillic-unrelated"),
        LabeledPair("Волк", "Alexander", false, "cyrillic-latin-unrelated"),
        LabeledPair("Иван", "Иван Петров", false, "cyrillic-firstname-vs-full"),
    )

    @Test
    fun benchmarkAllLabeledPairsWithZeroFalsePositivesAndFullRecall() {
        val falsePositives = mutableListOf<String>()
        val falseNegatives = mutableListOf<String>()
        val asymmetries = mutableListOf<String>()

        for (pair in labeledPairs) {
            val ab = SmurfMatcher.getNameSimilarity(pair.nameA, pair.nameB)
            val ba = SmurfMatcher.getNameSimilarity(pair.nameB, pair.nameA)
            if (ab != ba) {
                asymmetries.add("${pair.nameA} <-> ${pair.nameB} ($ab vs $ba)")
            }
            val matched = ab >= 0.78
            if (pair.expectedSmurf && !matched) {
                falseNegatives.add("[${pair.category}] '${pair.nameA}' vs '${pair.nameB}' (score=$ab)")
            } else if (!pair.expectedSmurf && matched) {
                falsePositives.add("[${pair.category}] '${pair.nameA}' vs '${pair.nameB}' (score=$ab)")
            }
        }

        assertTrue(asymmetries.isEmpty(), "Asymmetric scores:\n${asymmetries.joinToString("\n")}")
        assertTrue(falsePositives.isEmpty(), "False positives (${falsePositives.size}):\n${falsePositives.joinToString("\n")}")
        assertTrue(falseNegatives.isEmpty(), "False negatives (${falseNegatives.size}):\n${falseNegatives.joinToString("\n")}")
    }

    @Test
    fun realisticFullFriendsListAchievesZeroFalsePositivesAndCatchesAllTrueSmurfs() {
        // Realistic CS2 suspect with a 3-word casual name, common-word aliases, and 1 distinctive past handle
        val suspect = ProfileSummary(
            id64 = "76561198000000100",
            persona = "the suspect ok",
            profileUrl = "https://steamcommunity.com/id/zephyrkestrel/",
            recentNames = listOf("Ghost", "Alex", ".", "Player", "ZephyrKestrel", "the big boss"),
            vacBanned = false,
            vacBans = 0,
            daysSinceLastBan = 0,
            gameBans = 0,
        )

        fun friend(
            id: String,
            name: String,
            recent: List<String> = emptyList(),
            url: String = "https://steamcommunity.com/profiles/$id/",
        ) = FriendData(
            player = SteamPlayer(steamid = id, personaname = name, profileurl = url),
            bans = BanInfo(steamId = id),
            recentNames = recent,
            aliasesLoaded = true,
        )

        val expectedSmurfIds = setOf("smurf-1", "smurf-2", "smurf-3", "smurf-4")

        val friends = listOf(
            // 4 TRUE smurfs
            friend("smurf-1", "the suspect ok", recent = listOf("alt1")),
            friend("smurf-2", "xX_ZephyrKestrel_Xx"),
            friend("smurf-3", "TotallyNormalName", recent = listOf("ZephyrKestrel_Alt")),
            friend("smurf-4", "RandomHandle", url = "https://steamcommunity.com/id/zephyrkestrel2/"),
            // 20 UNRELATED realistic friends (none should trigger!)
            friend("clean-01", "the cool guy", recent = listOf("Ghost", "Alex", ".", "Player")),
            friend("clean-02", "the cool suspect", recent = listOf("the big cheese")),
            friend("clean-03", "suspect"),
            friend("clean-04", "the big cheese"),
            friend("clean-05", "the dark knight", recent = listOf("Ghost")),
            friend("clean-06", "PanicAtTheDiscoBuy"),
            friend("clean-07", "Sir Crouton"),
            friend("clean-08", "Bonk", recent = listOf("Donk")),
            friend("clean-09", "Bread Wizard", recent = listOf("Dark Wizard")),
            friend("clean-10", "Crispy", recent = listOf("Crispy Bacon")),
            friend("clean-11", "Happy Camper", recent = listOf("Happy")),
            friend("clean-12", "[NAVI] b1t", recent = listOf("NAVI", "CS2")),
            friend("clean-13", "FaZe Rain", recent = listOf("FaZe")),
            friend("clean-14", "Good", recent = listOf("God", "Dinner", "Speed")),
            friend("clean-15", "Mongoose", recent = listOf("Gingerbread", "Hello")),
            friend("clean-16", "Саша", recent = listOf("Паша", "Саша Про")),
            friend("clean-17", "Волк", recent = listOf("Volt", "Folk")),
            friend("clean-18", "Bob Smith", recent = listOf("Bob Jones")),
            friend("clean-19", "John Wick", recent = listOf("John Smith")),
            friend("clean-20", "ZephyrDragon", recent = listOf("KestrelBird")),
        )

        val analysis = SmurfMatcher.analyzeFriends(friends, suspect)
        val flaggedIds = analysis.matchesById.keys
        assertEquals(
            expectedSmurfIds,
            flaggedIds,
            "Unexpected smurf links! Flagged=${analysis.matchesById.entries.joinToString { "${it.key}(${it.value.reason})" }}",
        )
    }
}
