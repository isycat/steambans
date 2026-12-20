package com.isycat.steambans.shared.logic

import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SmurfMatch
import com.isycat.steambans.shared.model.SmurfMatchType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object SmurfMatcher {
    private const val MINIMUM_DIRECT_STRENGTH = 0.78
    private const val STRONG_DIRECT_SHORTCIRCUIT = 0.88
    private const val MINIMUM_ALIAS_STRENGTH = 0.86
    private const val TRANSLITERATED_SCORE_SCALE = 0.96
    private const val MAX_ANALYZED_NAME_LENGTH = 128

    private val whitespaceRegex = Regex("\\s+")
    private val promoDomainRegex = Regex(
        "(?:^|[\\s|/:\\[\\]()•·-])(?:www\\.)?[a-z0-9][a-z0-9-]*\\.(?:com|gg|net|org|ru|su|io|tv|club|money|skin|skins|shop|store|bet|win|xyz|pro|me|top|site|trade)(?=$|[\\s|/:\\[\\]()•·-])",
        RegexOption.IGNORE_CASE,
    )
    private val leadingBracketTagRegex = Regex("^\\s*(?:\\[[^\\]]{1,12}\\]|\\([^)]{1,12}\\)|\\{[^}]{1,12}\\}|<[^>]{1,12}>)\\s*")
    private val trailingBracketTagRegex = Regex("\\s*(?:\\[[^\\]]{1,12}\\]|\\([^)]{1,12}\\)|\\{[^}]{1,12}\\}|<[^>]{1,12}>)\\s*$")
    private val digitsOnlyRegex = Regex("^\\d+$")

    // Tier 1: Articles, prepositions, conjunctions, and placeholder words that must NEVER trigger a match.
    private val tier1StopWords: Set<String> = setOf(
        "the", "and", "for", "are", "but", "not", "you", "all", "any", "can", "had", "her",
        "was", "one", "our", "out", "his", "has", "its", "who", "how", "why", "now", "too",
        "from", "that", "this", "with", "have", "will", "your", "they", "them", "then", "than",
        "into", "over", "just", "like", "only", "very", "some", "more", "most", "also", "back",
        "been", "were", "what", "when", "where", "which", "about", "there", "their", "would",
        "could", "should", "here", "does", "dont", "cant", "wont",
        // Placeholders / defaults
        "unknown", "anonymous", "noname", "unnamed", "deleted", "private", "default",
        // Common Slavic stop words (Cyrillic + transliterated)
        "eto", "kak", "tak", "bez", "pod", "nad", "pri", "dlya", "ili", "esli", "kto",
        "chto", "gde", "vse", "moj", "tvoj", "nash", "vash", "oni", "net",
        "это", "как", "так", "без", "под", "над", "при", "для", "или", "если", "кто",
        "что", "где", "все", "мой", "твой", "наш", "ваш", "они", "нет",
    )

    // Placeholder gaming words that shouldn't even match on digit-stripped whole-core equality
    // (e.g. "Player 1" vs "Player 2", "Test Friend 1" vs "Test Friend 2").
    private val placeholderWords: Set<String> = setOf(
        "player", "user", "gamer", "guest", "friend", "test", "bot", "smurf", "alt",
        "main", "admin", "mod", "demo", "account", "steam", "member", "игрок", "бот",
    )

    // Tier 2: Common gaming/Steam words, animals, nouns, clan names, and common first names
    // that must NOT trigger partial/subset matches on their own (e.g. "Bread Wizard" vs "Bread Man",
    // "John Smith" vs "John", "FaZe Niko" vs "FaZe Rain"), though exact whole-handle variants
    // like "King" vs "King_2" or "Wolf" vs "Wolf_Alt" still match.
    private val tier2GenericWords: Set<String> = placeholderWords + setOf(
        // Gaming / Steam modifiers & tags
        "pro", "god", "king", "lord", "sir", "mrs", "lil", "big", "old", "new", "bad", "mad",
        "sad", "red", "raw", "max", "boy", "man", "kid", "bro", "guy", "ace", "vip", "mvp",
        "fps", "afk", "lol", "wtf", "omg", "lmao", "vac", "csgo", "cs2", "gaming", "official",
        "real", "fake", "true", "best", "top", "mini", "super", "mega", "ultra", "hyper",
        "dark", "black", "white", "blue", "green", "gold", "silver", "dead", "evil", "good",
        "cool", "epic", "elite", "clan", "team", "squad", "crew", "club", "live", "ttv",
        "twitch", "youtube", "kick", "free", "noob", "newb", "xxx", "xxxx", "boss", "chief",
        "captain", "doctor", "master", "legend", "hero", "zero", "alpha", "beta", "omega",
        "delta", "sigma", "nova", "apex", "faze", "navi", "liquid", "spirit", "vitality",
        "astralis", "fnatic", "heroic", "mouz", "ence", "furia", "sniper", "killer", "hunter",
        "slayer", "ninja", "warrior", "soldier", "knight", "wizard", "demon", "angel", "devil",
        "ghost", "shadow", "phantom", "reaper", "monster", "beast", "dragon", "titan",
        // Common animals, food, nature, and everyday Steam nouns
        "cat", "dog", "fox", "wolf", "bear", "lion", "tiger", "goose", "duck", "frog", "fish",
        "shark", "panda", "monkey", "snake", "eagle", "hawk", "crow", "owl", "rat", "mouse",
        "bread", "toast", "cheese", "cookie", "pizza", "taco", "bacon", "potato", "banana",
        "mango", "lemon", "apple", "pickle", "noodle", "waffle", "cake", "coffee", "milk",
        "fire", "ice", "water", "storm", "frost", "snow", "rain", "star", "moon", "sun",
        "light", "night", "sky", "blood", "bone", "skull", "blade", "sword", "smoke", "flash",
        "hell", "love", "life", "time", "world", "home", "king", "queen", "prince", "baby",
        // Common given names
        "john", "alex", "mike", "dave", "mark", "luke", "paul", "adam", "eric", "nick", "jack",
        "jake", "josh", "matt", "chris", "ryan", "kyle", "carl", "tony", "brad", "chad", "greg",
        "jeff", "sean", "kurt", "owen", "noah", "liam", "cole", "zane", "sam", "dan", "ben",
        "tom", "joe", "bob", "leo", "jay", "ray", "kai", "ash", "ivan", "vlad", "oleg", "dima",
        "sasha", "misha", "pasha", "igor", "anton", "roman", "denis", "maxim", "artem", "kirill",
        "nikita", "sergey", "andrey", "egor", "ilya",
        // Cyrillic equivalents
        "про", "бог", "царь", "кинг", "дарк", "тим", "клан", "кс2", "ксго", "смурф",
        "саша", "дима", "влад", "иван", "паша", "миша", "макс", "артем", "денис", "антон",
    )

    private val allStopWords: Set<String> = tier1StopWords + tier2GenericWords

    private val smallCapsMap: Map<Char, Char> = mapOf(
        'ᴀ' to 'a', 'ʙ' to 'b', 'ᴄ' to 'c', 'ᴅ' to 'd', 'ᴇ' to 'e', 'ꜰ' to 'f', 'ɢ' to 'g',
        'ʜ' to 'h', 'ɪ' to 'i', 'ᴊ' to 'j', 'ᴋ' to 'k', 'ʟ' to 'l', 'ᴍ' to 'm', 'ɴ' to 'n',
        'ᴏ' to 'o', 'ᴘ' to 'p', 'ǫ' to 'q', 'ʀ' to 'r', 'ꜱ' to 's', 'ᴛ' to 't', 'ᴜ' to 'u',
        'ᴠ' to 'v', 'ᴡ' to 'w', 'ʏ' to 'y', 'ᴢ' to 'z',
    )

    private val diacriticMap: Map<Char, String> = mapOf(
        'à' to "a", 'á' to "a", 'â' to "a", 'ã' to "a", 'ä' to "a", 'å' to "a", 'ā' to "a", 'ă' to "a", 'ą' to "a",
        'æ' to "ae",
        'ç' to "c", 'ć' to "c", 'ĉ' to "c", 'ċ' to "c", 'č' to "c",
        'ď' to "d", 'đ' to "d", 'ð' to "d",
        'è' to "e", 'é' to "e", 'ê' to "e", 'ë' to "e", 'ē' to "e", 'ĕ' to "e", 'ė' to "e", 'ę' to "e", 'ě' to "e",
        'ĝ' to "g", 'ğ' to "g", 'ġ' to "g", 'ģ' to "g",
        'ĥ' to "h", 'ħ' to "h",
        'ì' to "i", 'í' to "i", 'î' to "i", 'ï' to "i", 'ĩ' to "i", 'ī' to "i", 'ĭ' to "i", 'į' to "i", 'ı' to "i",
        'ĵ' to "j",
        'ķ' to "k",
        'ĺ' to "l", 'ļ' to "l", 'ľ' to "l", 'ŀ' to "l", 'ł' to "l",
        'ñ' to "n", 'ń' to "n", 'ņ' to "n", 'ň' to "n",
        'ò' to "o", 'ó' to "o", 'ô' to "o", 'õ' to "o", 'ö' to "o", 'ø' to "o", 'ō' to "o", 'ŏ' to "o", 'ő' to "o",
        'œ' to "oe",
        'ŕ' to "r", 'ŗ' to "r", 'ř' to "r",
        'ś' to "s", 'ŝ' to "s", 'ş' to "s", 'š' to "s", 'ß' to "ss",
        'ţ' to "t", 'ť' to "t", 'ŧ' to "t", 'þ' to "th",
        'ù' to "u", 'ú' to "u", 'û' to "u", 'ü' to "u", 'ũ' to "u", 'ū' to "u", 'ŭ' to "u", 'ů' to "u", 'ű' to "u", 'ų' to "u",
        'ŵ' to "w",
        'ý' to "y", 'ÿ' to "y", 'ŷ' to "y",
        'ź' to "z", 'ż' to "z", 'ž' to "z",
    )

    // Visual homoglyphs used to spoof Latin names (applied ONLY when a name is NOT mostly Cyrillic).
    private val latinHomoglyphMap: Map<Char, Char> = mapOf(
        // Cyrillic lookalikes
        'а' to 'a', 'е' to 'e', 'ё' to 'e', 'о' to 'o', 'р' to 'p', 'с' to 'c', 'у' to 'y',
        'х' to 'x', 'і' to 'i', 'ї' to 'i', 'ј' to 'j', 'ѕ' to 's', 'в' to 'b', 'н' to 'h',
        'к' to 'k', 'м' to 'm', 'т' to 't', 'п' to 'n',
        // Greek lookalikes
        'α' to 'a', 'β' to 'b', 'ε' to 'e', 'ι' to 'i', 'κ' to 'k', 'μ' to 'm', 'ν' to 'v',
        'ο' to 'o', 'ρ' to 'p', 'τ' to 't', 'υ' to 'u', 'χ' to 'x',
    )

    // Phonetic Cyrillic -> Latin transliteration table (Russian + Ukrainian + Belarusian + South Slavic).
    private val cyrillicToLatinMap: Map<Char, String> = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e",
        'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m",
        'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u",
        'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch",
        'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
        // Ukrainian / Belarusian / South Slavic extensions
        'є' to "ye", 'і' to "i", 'ї' to "yi", 'ґ' to "g", 'ў' to "u",
        'ђ' to "dj", 'ј' to "j", 'љ' to "lj", 'њ' to "nj", 'ћ' to "c",
        'џ' to "dz", 'ѕ' to "dz", 'ѓ' to "gj", 'ќ' to "kj",
    )

    internal data class AnalyzedName(
        val rawLower: String,
        val folded: String,
        val noSpaces: String,
        val core: String,
        val leetCore: String,
        val squeezedCore: String,
        val allTokens: List<String>,
        val distinctiveTokens: List<String>,
        val distinctiveTokenSet: Set<String>,
        val distinctiveTokenChars: Int,
        val distinctiveCore: String,
        val nonPlaceholderGenericSet: Set<String>,
        val nonPlaceholderTokens: List<String>,
        val isPlaceholderOnly: Boolean,
    ) {
        private var slavicInitialized: Boolean = false
        private var cachedSlavicLeetCore: String = ""
        private var cachedSlavicDistinctiveCore: String = ""
        private var cachedSlavicTokenSet: Set<String> = emptySet()

        private fun ensureSlavic() {
            if (!slavicInitialized) {
                cachedSlavicLeetCore = canonicalizeSlavicLatin(leetCore)
                cachedSlavicDistinctiveCore = canonicalizeSlavicLatin(distinctiveCore)
                cachedSlavicTokenSet = distinctiveTokenSet.mapTo(HashSet()) { canonicalizeSlavicLatin(it) }
                slavicInitialized = true
            }
        }

        fun slavicLeetCore(): String {
            ensureSlavic()
            return cachedSlavicLeetCore
        }

        fun slavicDistinctiveCore(): String {
            ensureSlavic()
            return cachedSlavicDistinctiveCore
        }

        fun slavicTokenSet(): Set<String> {
            ensureSlavic()
            return cachedSlavicTokenSet
        }
    }

    class PreparedName internal constructor(
        val original: String,
        private val trimmed: String,
        internal val isEmptyOrUnknown: Boolean,
        internal val isMostlyCyrillic: Boolean,
        internal val direct: AnalyzedName?,
    ) {
        private var transliteratedComputed: Boolean = false
        private var cachedTransliterated: AnalyzedName? = null

        internal fun transliteratedAnalyzed(): AnalyzedName {
            if (!transliteratedComputed) {
                cachedTransliterated = if (isMostlyCyrillic) {
                    analyzeName(transliterateCyrillicToLatin(trimmed), foldLatinHomoglyphs = true)
                } else {
                    direct!!
                }
                transliteratedComputed = true
            }
            return cachedTransliterated!!
        }
    }

    class PreparedProfile internal constructor(
        internal val persona: PreparedName,
        internal val recentNames: List<PreparedName>,
        internal val vanity: PreparedName?,
    )

    data class FriendsAnalysis(
        val sortedFriends: List<FriendData>,
        val matchesById: Map<String, SmurfMatch>,
        val strongestMatch: SmurfMatch?,
        val vacCount: Int,
        val gameCount: Int,
    )

    fun normalizeRecentNames(recentNames: List<String>, currentName: String): List<String> {
        val seen = mutableSetOf<String>()
        val currentLower = currentName.trim().lowercase()
        val result = mutableListOf<String>()
        for (raw in recentNames) {
            val trimmed = raw.trim()
            val lower = trimmed.lowercase()
            if (trimmed.isNotEmpty() && lower != currentLower && seen.add(lower)) {
                result.add(trimmed)
            }
        }
        return result
    }

    /**
     * Returns true when the name contains Cyrillic letters and strictly more Cyrillic letters
     * than Latin letters (so genuine Cyrillic names are transliterated phonetically while mostly-Latin
     * names with stray Cyrillic visual homoglyphs like "Аlex" are handled as visual lookalikes).
     */
    fun isMostlyCyrillic(name: String): Boolean {
        var cyrillicCount = 0
        var latinCount = 0
        forEachCodePoint(name) { cp ->
            when {
                isCyrillicCodePoint(cp) -> cyrillicCount++
                isLatinLetterCodePoint(cp) -> latinCount++
            }
        }
        return cyrillicCount > 0 && cyrillicCount > latinCount
    }

    /**
     * Phonetically transliterates Cyrillic characters to Latin while preserving other characters.
     */
    fun transliterateCyrillicToLatin(name: String): String {
        val sb = StringBuilder(name.length)
        for (ch in name) {
            val lower = ch.lowercaseChar()
            val mapped = cyrillicToLatinMap[lower]
            if (mapped != null) {
                sb.append(mapped)
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun prepareName(name: String): PreparedName {
        val bounded = if (name.length > MAX_ANALYZED_NAME_LENGTH) name.substring(0, MAX_ANALYZED_NAME_LENGTH) else name
        val trimmed = stripInvisible(bounded).trim()
        if (trimmed.isEmpty() || trimmed.equals("unknown", ignoreCase = true)) {
            return PreparedName(
                original = name,
                trimmed = trimmed,
                isEmptyOrUnknown = true,
                isMostlyCyrillic = false,
                direct = null,
            )
        }
        val cyrillic = isMostlyCyrillic(trimmed)
        return PreparedName(
            original = name,
            trimmed = trimmed,
            isEmptyOrUnknown = false,
            isMostlyCyrillic = cyrillic,
            direct = analyzeName(trimmed, foldLatinHomoglyphs = !cyrillic),
        )
    }

    fun prepareProfile(mainProfile: ProfileSummary): PreparedProfile {
        val persona = prepareName(mainProfile.persona)
        val recentNames = mainProfile.recentNames.map { prepareName(it) }
        val vanity = SteamInputParser.extractVanityFromProfileUrl(mainProfile.profileUrl)?.let { prepareName(it) }
        return PreparedProfile(
            persona = persona,
            recentNames = recentNames,
            vanity = vanity,
        )
    }

    fun getNameSimilarity(name1: String, name2: String): Double {
        return getPreparedNameSimilarity(prepareName(name1), prepareName(name2))
    }

    fun getPreparedNameSimilarity(a: PreparedName, b: PreparedName): Double {
        if (a.isEmptyOrUnknown || b.isEmptyOrUnknown) {
            return 0.0
        }

        val directA = a.direct ?: return 0.0
        val directB = b.direct ?: return 0.0
        val directScore = compareAnalyzed(directA, directB, isTransliteratedPass = false)

        // Additional pass: convert names that are mostly Cyrillic to Latin and compare phonetically.
        val transliteratedScore = if (a.isMostlyCyrillic || b.isMostlyCyrillic) {
            val rawCrossScore = compareAnalyzed(
                a.transliteratedAnalyzed(),
                b.transliteratedAnalyzed(),
                isTransliteratedPass = true,
            )
            min(0.95, rawCrossScore * TRANSLITERATED_SCORE_SCALE)
        } else {
            0.0
        }

        return max(directScore, transliteratedScore)
    }

    private fun compareAnalyzed(
        a: AnalyzedName,
        b: AnalyzedName,
        isTransliteratedPass: Boolean,
    ): Double {
        // Reject punctuation-only, digit-only, very short (< 3 word letters), or placeholder-only names
        // (e.g. ".", "?", "123", "gg", "ez", "Player", "Bot", "Anonymous", "Test Friend 1").
        val eitherPlaceholderOnly = a.isPlaceholderOnly || b.isPlaceholderOnly
        if (eitherPlaceholderOnly || a.core.length < 3 || b.core.length < 3) {
            return 0.0
        }

        val bothAllStopWords = a.distinctiveTokens.isEmpty() && b.distinctiveTokens.isEmpty()

        // 1. Exact raw match
        if (a.rawLower == b.rawLower) {
            if (!bothAllStopWords) return 1.0
            if (a.nonPlaceholderTokens.size >= 2) return 0.90
            return if (a.core.length >= 4 && a.core !in tier1StopWords) 0.82 else 0.0
        }

        // 2. Exact Unicode/homoglyph-folded match
        if (a.folded.isNotEmpty() && a.folded == b.folded) {
            if (!bothAllStopWords) return 0.98
            if (a.nonPlaceholderTokens.size >= 2) return 0.88
            return if (a.core.length >= 4 && a.core !in tier1StopWords) 0.82 else 0.0
        }

        // 3. Whitespace-insensitive match
        if (a.noSpaces.length >= 3 && a.noSpaces == b.noSpaces && a.noSpaces !in tier1StopWords) {
            if (!bothAllStopWords) return 0.95
            if (a.nonPlaceholderTokens.size >= 2) return 0.88
            return if (a.core.length >= 4) 0.82 else 0.0
        }

        // 4. Whole cleaned core equality (decorations, clan tags, promo domains, trailing numbers stripped)
        if (a.core == b.core && a.core !in tier1StopWords) {
            if (!bothAllStopWords) {
                return 0.92
            }
            if (a.nonPlaceholderTokens.size >= 2 && b.nonPlaceholderTokens.size >= 2) {
                return 0.86
            }
            // Exact single non-placeholder handle (e.g. "King" vs "King_2")
            if (a.nonPlaceholderTokens.size == 1 && b.nonPlaceholderTokens.size == 1 &&
                a.core.length >= 4 && a.core !in placeholderWords
            ) {
                return 0.82
            }
        }

        // 5. Leetspeak core equality (e.g., "s1mple" vs "simple", "m0nesy" vs "monesy")
        if (a.leetCore.length >= 3 && a.leetCore == b.leetCore && a.leetCore !in tier1StopWords) {
            if (!bothAllStopWords) {
                return 0.90
            }
            if (a.nonPlaceholderTokens.size >= 2 && b.nonPlaceholderTokens.size >= 2) {
                return 0.86
            }
            if (a.nonPlaceholderTokens.size == 1 && b.nonPlaceholderTokens.size == 1 &&
                a.leetCore.length >= 4 && a.leetCore !in placeholderWords
            ) {
                return 0.82
            }
        }

        // 6. Repeated-letter squeeze equality (e.g., "nikooo" vs "niko", "Кирилл" vs "Кирил")
        if (!bothAllStopWords && a.squeezedCore.length >= 4 && a.squeezedCore == b.squeezedCore && a.squeezedCore !in allStopWords) {
            return 0.88
        }

        // 7. Transliteration whole-handle phonetic equality (e.g., "Максим" vs "Maxim", "Дмитрий" vs "Dmitry")
        if (isTransliteratedPass && !eitherPlaceholderOnly) {
            val p1 = a.slavicLeetCore()
            val p2 = b.slavicLeetCore()
            if (p1.length >= 4 && p1 == p2 && p1 !in tier1StopWords && p1 !in placeholderWords) {
                if (!bothAllStopWords) {
                    return 0.90
                }
                if (a.nonPlaceholderTokens.size == 1 && b.nonPlaceholderTokens.size == 1) {
                    return 0.82
                }
            }
            if (!bothAllStopWords && a.distinctiveTokenSet.isNotEmpty() && a.slavicTokenSet() == b.slavicTokenSet()) {
                return 0.88
            }
        }

        var best = 0.0

        // 8. Token-level matching: exact distinctive token set match, or strict single-handle subset
        if (a.distinctiveTokenSet.isNotEmpty() && b.distinctiveTokenSet.isNotEmpty()) {
            best = max(best, scoreDistinctiveTokens(a, b, isTransliteratedPass))
        } else if (!eitherPlaceholderOnly) {
            // Exact match of non-placeholder generic handle(s) after stripping smurf/alt suffixes
            // (e.g. "Wolf" vs "Wolf_Alt", "DarkKing" vs "DarkKing_Alt"), never partial overlap like "DarkKnight" vs "DarkSoul"
            val np1 = a.nonPlaceholderGenericSet
            val np2 = b.nonPlaceholderGenericSet
            if (np1.isNotEmpty() && np1 == np2) {
                if (np1.size >= 2) {
                    best = max(best, 0.86)
                } else if (np1.first().length >= 4 && a.nonPlaceholderTokens.size == 1 && b.nonPlaceholderTokens.size == 1) {
                    best = max(best, 0.82)
                }
            }
        }

        // 9. Strict whole-handle containment & fuzzy typo matching (no short-word or partial-token false positives)
        val coreA = a.distinctiveCore
        val coreB = b.distinctiveCore
        if (coreA.length >= 4 && coreB.length >= 4 && coreA !in allStopWords && coreB !in allStopWords) {
            if (coreA == coreB) {
                best = max(best, 0.90)
            } else {
                best = max(best, scoreCoreContainment(coreA, coreB))
                best = max(best, scoreCoreFuzzy(a, b, isTransliteratedPass))
            }
        } else if (a.nonPlaceholderTokens.size >= 2 && b.nonPlaceholderTokens.size >= 2 &&
            a.leetCore.length >= 7 && b.leetCore.length >= 7
        ) {
            // Compound multi-word handle typo (e.g. "ShadowWolf" vs "SahdowWolf")
            best = max(best, fuzzySimilarity(a.leetCore, b.leetCore, isTransliteratedPass = isTransliteratedPass))
        }

        return best
    }

    private fun scoreDistinctiveTokens(
        a: AnalyzedName,
        b: AnalyzedName,
        isTransliteratedPass: Boolean,
    ): Double {
        val set1 = a.distinctiveTokenSet
        val set2 = b.distinctiveTokenSet

        // 1. Exact order-independent set match (e.g. "Gabe Newell" vs "Newell Gabe", "Gabe_Pro" vs "Gabe_Smurf",
        //    "The Gabester" vs "Gabester")
        if (set1 == set2) {
            return if (set1.size >= 2 || set1.first().length >= 4) 0.90 else 0.86
        }

        // 2. Exact squeezed distinctive set match (e.g. "Karrigan_Pro" vs "Karigan_Alt")
        if (set1.size == set2.size) {
            val sq1 = set1.mapTo(HashSet()) { squeezeRepeated(it) }
            val sq2 = set2.mapTo(HashSet()) { squeezeRepeated(it) }
            if (sq1 == sq2 && sq1.all { it.length >= 4 }) {
                return 0.86
            }
        }

        // 3. Strict whole-handle subset ONLY when a single distinctive handle is completely contained
        //    in a 2-token name with no conflicting tokens (e.g. "Gabe_2" vs "Gabe Newell"),
        //    and NEVER when both sides have unshared tokens ("Bob Smith" vs "Bob Jones", "Fire Dragon" vs "Ice Dragon").
        if (!isTransliteratedPass) {
            val (smaller, larger, largerChars) = when {
                set1.size == 1 && set2.size == 2 -> Triple(set1.first(), set2, b.distinctiveTokenChars)
                set2.size == 1 && set1.size == 2 -> Triple(set2.first(), set1, a.distinctiveTokenChars)
                else -> return 0.0
            }
            if (smaller.length >= 4 && smaller in larger) {
                val coverage = smaller.length.toDouble() / largerChars.coerceAtLeast(1).toDouble()
                if (coverage >= 0.35) {
                    // Capped below MINIMUM_ALIAS_STRENGTH (0.86) so partial subset only triggers on direct current names
                    return min(0.84, 0.76 + 0.08 * coverage)
                }
            }
        }

        return 0.0
    }

    private fun scoreCoreContainment(coreA: String, coreB: String): Double {
        val shorter = if (coreA.length <= coreB.length) coreA else coreB
        val longer = if (coreA.length <= coreB.length) coreB else coreA
        // Require a genuinely substantial handle (>= 6 chars, >= 60% coverage) to prevent
        // false positives like "hell" in "hello", "bread" in "gingerbread", or "goose" in "mongoose".
        if (shorter.length < 6) return 0.0

        val ratio = shorter.length.toDouble() / longer.length.toDouble()
        if ((longer.startsWith(shorter) || longer.endsWith(shorter)) && ratio >= 0.60) {
            return min(0.84, 0.74 + 0.14 * ratio)
        }
        if (shorter.length >= 7 && longer.contains(shorter) && ratio >= 0.65) {
            return min(0.83, 0.72 + 0.14 * ratio)
        }
        return 0.0
    }

    private fun scoreCoreFuzzy(a: AnalyzedName, b: AnalyzedName, isTransliteratedPass: Boolean): Double {
        var best = fuzzySimilarity(a.distinctiveCore, b.distinctiveCore, isTransliteratedPass = false)
        if (isTransliteratedPass) {
            val p1 = a.slavicDistinctiveCore()
            val p2 = b.slavicDistinctiveCore()
            if (p1.length >= 4 && p1 == p2 && p1 !in allStopWords) {
                return 0.90
            }
            best = max(best, fuzzySimilarity(p1, p2, isTransliteratedPass = true))
        }
        return best
    }

    private fun fuzzySimilarity(a: String, b: String, isTransliteratedPass: Boolean): Double {
        val maxLen = max(a.length, b.length)
        val minLen = min(a.length, b.length)
        // Strict minimum length prevents short-word rhyme false positives (bread/break, wizard/lizard,
        // cookie/rookie, monkey/donkey, sasha/pasha, volk/volt).
        val minRequiredMinLen = if (isTransliteratedPass) 5 else 7
        if (minLen < minRequiredMinLen) return 0.0

        // Require matching first character unless adjacent transposition of the first two characters
        // (eliminates 90%+ of English rhyme collisions like wizard/lizard, rocket/pocket, potatoes/tomatoes).
        val sameFirst = a[0] == b[0]
        val firstTransposed = a.length >= 2 && b.length >= 2 && a[0] == b[1] && a[1] == b[0]
        if (!sameFirst && !firstTransposed) return 0.0

        val maxAllowedDist = when {
            isTransliteratedPass -> if (maxLen <= 11) 1 else 2
            maxLen <= 11 -> 1
            else -> 2
        }
        if (abs(a.length - b.length) > maxAllowedDist) return 0.0

        val dist = damerauLevenshtein(a, b, maxAllowedDist)
        if (dist > maxAllowedDist) return 0.0

        val ratio = 1.0 - (dist.toDouble() / maxLen.toDouble())
        val threshold = if (isTransliteratedPass) 0.80 else 0.85
        if (ratio < threshold) return 0.0

        return min(0.88, 0.62 + 0.30 * ratio)
    }

    private fun damerauLevenshtein(a: String, b: String, maxAllowedDist: Int): Int {
        val lenA = a.length
        val lenB = b.length
        if (lenA == 0) return lenB
        if (lenB == 0) return lenA

        var prevPrev = IntArray(lenB + 1)
        var prev = IntArray(lenB + 1) { it }
        var curr = IntArray(lenB + 1)

        for (i in 1..lenA) {
            curr[0] = i
            var rowMin = i
            val aChar = a[i - 1]
            val aPrevChar = if (i > 1) a[i - 2] else '\u0000'
            for (j in 1..lenB) {
                val bChar = b[j - 1]
                val cost = if (aChar == bChar) 0 else 1
                var best = min(
                    min(prev[j] + 1, curr[j - 1] + 1),
                    prev[j - 1] + cost,
                )
                if (i > 1 && j > 1 && aChar == b[j - 2] && aPrevChar == bChar) {
                    best = min(best, prevPrev[j - 2] + 1)
                }
                curr[j] = best
                if (best < rowMin) rowMin = best
            }
            if (rowMin > maxAllowedDist) {
                return maxAllowedDist + 1
            }
            val tmp = prevPrev
            prevPrev = prev
            prev = curr
            curr = tmp
        }
        return prev[lenB]
    }

    private fun analyzeName(raw: String, foldLatinHomoglyphs: Boolean): AnalyzedName {
        val rawLower = raw.lowercase()
        val foldedCasePreserved = foldUnicode(raw, foldLatinHomoglyphs)
        val folded = foldedCasePreserved.lowercase()
        val noSpaces = folded.replace(whitespaceRegex, "")

        val cleanedForTokens = stripPromosAndTags(foldedCasePreserved)
        val rawTokens = tokenize(cleanedForTokens)
        val normalizedTokens = rawTokens
            .mapNotNull { normalizeToken(it) }
            .filter { it.isNotEmpty() }

        val distinctiveTokens = normalizedTokens
            .filter { it.length >= 3 && !digitsOnlyRegex.matches(it) && it !in allStopWords }

        // Build cleaned cores preserving non-stopword structure
        val rawCoreTokens = rawTokens
            .map { stripTrailingDigitsFromLetters(it) }
            .filter { it.isNotEmpty() && !digitsOnlyRegex.matches(it) }

        val core = rawCoreTokens.joinToString("").filter { isWordLetter(it) }
        val leetCore = normalizedTokens
            .filter { !digitsOnlyRegex.matches(it) }
            .joinToString("")
            .filter { isWordLetter(it) }
        val squeezedCore = squeezeRepeated(leetCore)
        val distinctiveCore = distinctiveTokens.joinToString("")
        val distinctiveTokenSet = distinctiveTokens.toSet()
        val distinctiveTokenChars = distinctiveTokenSet.sumOf { it.length }
        val nonPlaceholderTokens = normalizedTokens
            .filter { it !in tier1StopWords && it !in placeholderWords }
        val nonPlaceholderGenericSet = nonPlaceholderTokens
            .filter { it.length >= 3 }
            .toSet()
        val isPlaceholderOnly = normalizedTokens.isNotEmpty() && nonPlaceholderTokens.isEmpty()

        return AnalyzedName(
            rawLower = rawLower,
            folded = folded,
            noSpaces = noSpaces,
            core = core,
            leetCore = leetCore,
            squeezedCore = squeezedCore,
            allTokens = normalizedTokens,
            distinctiveTokens = distinctiveTokens,
            distinctiveTokenSet = distinctiveTokenSet,
            distinctiveTokenChars = distinctiveTokenChars,
            distinctiveCore = distinctiveCore,
            nonPlaceholderGenericSet = nonPlaceholderGenericSet,
            nonPlaceholderTokens = nonPlaceholderTokens,
            isPlaceholderOnly = isPlaceholderOnly,
        )
    }

    private fun stripPromosAndTags(text: String): String {
        var current = text
        val withoutPromo = promoDomainRegex.replace(current, " ").trim()
        if (withoutPromo.any { isWordLetter(it) }) {
            current = withoutPromo
        }
        // Strip leading / trailing bracketed clan tags like [NAVI], (CLAN) if a real name remains
        repeat(2) {
            val strippedLead = leadingBracketTagRegex.replace(current, "").trim()
            if (strippedLead.any { isWordLetter(it) }) {
                current = strippedLead
            }
            val strippedTrail = trailingBracketTagRegex.replace(current, "").trim()
            if (strippedTrail.any { isWordLetter(it) }) {
                current = strippedTrail
            }
        }
        return current
    }

    private fun tokenize(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()

        fun flush() {
            if (current.isNotEmpty()) {
                result.add(current.toString())
                current.clear()
            }
        }

        for (i in text.indices) {
            val ch = text[i]
            if (isWordLetter(ch) || ch in '0'..'9') {
                // Split camelCase boundary (lowercase -> uppercase in original folded string)
                if (current.isNotEmpty() && ch.isUpperCase() && current.last().isLowerCase()) {
                    flush()
                }
                current.append(ch.lowercaseChar())
            } else if (ch == '@' || ch == '$' || ch == '!') {
                // Keep inline leetspeak symbols when adjacent to word letters
                val prevLetter = current.isNotEmpty() && isWordLetter(current.last())
                val nextLetter = i + 1 < text.length && isWordLetter(text[i + 1])
                if (prevLetter || nextLetter) {
                    current.append(ch)
                } else {
                    flush()
                }
            } else {
                flush()
            }
        }
        flush()

        // Strip decorative x/xx/xxx wrappers if meaningful tokens exist alongside them
        val withoutDecorativeX = result.filter { token -> !isDecorativeXWrapper(token) }
        return if (withoutDecorativeX.any { it.any(::isWordLetter) }) withoutDecorativeX else result
    }

    private fun isDecorativeXWrapper(token: String): Boolean {
        return token.length in 1..4 && token.all { it == 'x' }
    }

    private fun normalizeToken(token: String): String? {
        if (token.isEmpty()) return null
        if (digitsOnlyRegex.matches(token)) return null

        // First strip trailing account numbers like "gabe2", "gabe2024" (unless preceded by leetspeak pattern)
        val withoutTrailing = stripTrailingDigitsFromLetters(token)
        // Decode leetspeak digits/symbols embedded within or leading a letter word (e.g., "s1mple", "4lex", "m0nesy")
        val decoded = decodeLeetspeak(withoutTrailing)
        val lettersOnly = decoded.filter { isWordLetter(it) }
        return lettersOnly.takeIf { it.isNotEmpty() }
    }

    private fun stripTrailingDigitsFromLetters(token: String): String {
        if (token.isEmpty() || token.last() !in '0'..'9') return token
        var end = token.length
        while (end > 0 && token[end - 1] in '0'..'9') {
            end--
        }
        if (end == 0 || !isWordLetter(token[end - 1])) return token
        val prefix = token.substring(0, end)
        // Preserve "cs2" as a known generic token rather than collapsing it to "cs"
        if (prefix == "cs" && token == "cs2") return token
        return if (prefix.length >= 2) prefix else token
    }

    private fun decodeLeetspeak(token: String): String {
        val letterCount = token.count { isWordLetter(it) }
        if (letterCount == 0) return token

        val sb = StringBuilder(token.length)
        for (i in token.indices) {
            val ch = token[i]
            val mapped = when (ch) {
                '0' -> 'o'
                '1' -> 'i'
                '3' -> 'e'
                '4' -> 'a'
                '5' -> 's'
                '7' -> 't'
                '8' -> 'b'
                '@' -> 'a'
                '$' -> 's'
                '!' -> 'i'
                else -> ch
            }
            sb.append(mapped)
        }
        return sb.toString()
    }

    private fun squeezeRepeated(text: String): String {
        if (text.length <= 1) return text
        val sb = StringBuilder(text.length)
        var prev = '\u0000'
        for (ch in text) {
            if (ch != prev) {
                sb.append(ch)
                prev = ch
            }
        }
        return sb.toString()
    }

    /**
     * Normalizes common Russian/Slavic <-> Latin romanization variants so cross-script comparisons
     * catch pairs like "Максим"/"Maxim", "Александр"/"Alexander", "Дмитрий"/"Dmitry", "Волк"/"Wolk".
     */
    private fun canonicalizeSlavicLatin(text: String): String {
        var s = text
            .replace("shch", "sch")
            .replace("ks", "x")
            .replace("cs", "x")
            .replace("kh", "h")
            .replace("ph", "f")
            .replace("ck", "k")
            .replace("ts", "c")
            .replace("cz", "c")
            .replace("zh", "j")
            .replace("iy", "y")
            .replace("ij", "y")
            .replace("ii", "y")
            .replace("yi", "y")
            .replace("yo", "e")
            .replace("jo", "e")
            .replace("ya", "a")
            .replace("ja", "a")
            .replace("yu", "u")
            .replace("ju", "u")
            .replace("ye", "e")
            .replace("je", "e")
            .replace("w", "v")
            .replace("q", "k")
        s = squeezeRepeated(s)
        return s
    }

    private fun foldUnicode(text: String, foldLatinHomoglyphs: Boolean): String {
        val sb = StringBuilder(text.length)
        forEachCodePoint(text) { cp ->
            if (isInvisibleCodePoint(cp) || cp in 0x0300..0x036F) {
                return@forEachCodePoint
            }
            // Mathematical Alphanumeric Symbols (bold, italic, script, fraktur, sans, monospace)
            if (cp in 0x1D400..0x1D6A3) {
                val offset = (cp - 0x1D400) % 52
                val ascii = if (offset < 26) ('A'.code + offset) else ('a'.code + (offset - 26))
                sb.append(ascii.toChar())
                return@forEachCodePoint
            }
            if (cp in 0x1D7CE..0x1D7FF) {
                sb.append(('0'.code + (cp - 0x1D7CE) % 10).toChar())
                return@forEachCodePoint
            }
            // Fullwidth ASCII variants
            if (cp in 0xFF01..0xFF5E) {
                sb.append((cp - 0xFF00 + 0x20).toChar())
                return@forEachCodePoint
            }
            // Enclosed Latin letters (circled / squared / parenthesized)
            when (cp) {
                in 0x24B6..0x24CF -> {
                    sb.append(('A'.code + (cp - 0x24B6)).toChar())
                    return@forEachCodePoint
                }
                in 0x24D0..0x24E9 -> {
                    sb.append(('a'.code + (cp - 0x24D0)).toChar())
                    return@forEachCodePoint
                }
                in 0x249C..0x24B5 -> {
                    sb.append(('a'.code + (cp - 0x249C)).toChar())
                    return@forEachCodePoint
                }
                in 0x1F130..0x1F149 -> {
                    sb.append(('A'.code + (cp - 0x1F130)).toChar())
                    return@forEachCodePoint
                }
                in 0x1F150..0x1F169 -> {
                    sb.append(('A'.code + (cp - 0x1F150)).toChar())
                    return@forEachCodePoint
                }
                in 0x1F170..0x1F189 -> {
                    sb.append(('A'.code + (cp - 0x1F170)).toChar())
                    return@forEachCodePoint
                }
            }
            if (cp <= 0xFFFF) {
                val ch = cp.toChar()
                val lower = ch.lowercaseChar()
                val smallCap = smallCapsMap[ch]
                if (smallCap != null) {
                    sb.append(smallCap)
                    return@forEachCodePoint
                }
                val diacritic = diacriticMap[lower]
                if (diacritic != null) {
                    sb.append(if (ch.isUpperCase() && diacritic.length == 1) diacritic.uppercase() else diacritic)
                    return@forEachCodePoint
                }
                // Normalize Cyrillic ё -> е for consistent direct Cyrillic comparisons
                if (!foldLatinHomoglyphs && lower == 'ё') {
                    sb.append(if (ch.isUpperCase()) 'Е' else 'е')
                    return@forEachCodePoint
                }
                if (foldLatinHomoglyphs) {
                    val homoglyph = latinHomoglyphMap[lower]
                    if (homoglyph != null) {
                        sb.append(if (ch.isUpperCase()) homoglyph.uppercaseChar() else homoglyph)
                        return@forEachCodePoint
                    }
                }
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun stripInvisible(text: String): String {
        val sb = StringBuilder(text.length)
        forEachCodePoint(text) { cp ->
            if (!isInvisibleCodePoint(cp)) {
                appendCodePoint(sb, cp)
            }
        }
        return sb.toString()
    }

    private fun isInvisibleCodePoint(cp: Int): Boolean {
        return cp in 0x200B..0x200F ||
            cp in 0x202A..0x202E ||
            cp in 0x2060..0x206F ||
            cp == 0xFEFF ||
            cp == 0x034F ||
            cp == 0x115F ||
            cp == 0x1160 ||
            cp == 0x3164 ||
            cp == 0xFFA0
    }

    private fun isCyrillicCodePoint(cp: Int): Boolean {
        return cp in 0x0400..0x04FF || cp in 0x0500..0x052F
    }

    private fun isLatinLetterCodePoint(cp: Int): Boolean {
        return cp in 'A'.code..'Z'.code ||
            cp in 'a'.code..'z'.code ||
            cp in 0x00C0..0x00FF && cp != 0x00D7 && cp != 0x00F7 ||
            cp in 0x0100..0x024F ||
            cp in 0x1D400..0x1D6A3 ||
            cp in 0xFF21..0xFF3A ||
            cp in 0xFF41..0xFF5A
    }

    private fun isWordLetter(ch: Char): Boolean {
        return ch in 'a'..'z' || ch in 'A'..'Z' || ch.code in 0x0400..0x052F
    }

    private inline fun forEachCodePoint(text: String, action: (Int) -> Unit) {
        var i = 0
        while (i < text.length) {
            val c1 = text[i]
            if (c1.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                val c2 = text[i + 1]
                val cp = 0x10000 + ((c1.code - 0xD800) shl 10) + (c2.code - 0xDC00)
                action(cp)
                i += 2
            } else {
                action(c1.code)
                i++
            }
        }
    }

    private fun appendCodePoint(sb: StringBuilder, cp: Int) {
        if (cp <= 0xFFFF) {
            sb.append(cp.toChar())
        } else {
            val offset = cp - 0x10000
            sb.append((0xD800 + (offset ushr 10)).toChar())
            sb.append((0xDC00 + (offset and 0x3FF)).toChar())
        }
    }

    fun getSmurfMatch(friend: FriendData, mainProfile: ProfileSummary): SmurfMatch? {
        return getSmurfMatch(friend, prepareProfile(mainProfile))
    }

    fun getSmurfMatch(friend: FriendData, preparedProfile: PreparedProfile): SmurfMatch? {
        val friendCurrent = friend.player.personaname
        val mainCurrent = preparedProfile.persona.original
        val preparedFriendCurrent = prepareName(friendCurrent)

        val directStrength = getPreparedNameSimilarity(preparedFriendCurrent, preparedProfile.persona)
        if (directStrength >= STRONG_DIRECT_SHORTCIRCUIT) {
            return SmurfMatch(
                type = SmurfMatchType.DIRECT,
                strength = directStrength,
                reason = "Current name \"$friendCurrent\" matches \"$mainCurrent\"",
            )
        }

        var bestAliasStrength = 0.0
        var bestAliasReason: String? = null

        fun considerAlias(strength: Double, reason: String) {
            // Historical alias / custom URL matches require high confidence to avoid combinatorial
            // false positives across 10x10 alias pairs.
            if (strength >= MINIMUM_ALIAS_STRENGTH && strength > bestAliasStrength) {
                bestAliasStrength = strength
                bestAliasReason = reason
            }
        }

        // 1. Friend's current name vs main profile's recent names
        for (mainRecent in preparedProfile.recentNames) {
            val sim = getPreparedNameSimilarity(preparedFriendCurrent, mainRecent)
            if (sim >= MINIMUM_ALIAS_STRENGTH) {
                considerAlias(sim, "Name \"$friendCurrent\" matches profile's recent name \"${mainRecent.original}\"")
            }
        }

        // Prepare friend's recent names once for checks 2, 3, and 4
        val preparedFriendRecents = if (friend.recentNames.isNotEmpty()) {
            friend.recentNames.map { prepareName(it) }
        } else {
            emptyList()
        }

        // 2. Friend's recent names vs main profile's current name (reverse direction)
        for (friendRecent in preparedFriendRecents) {
            val sim = getPreparedNameSimilarity(friendRecent, preparedProfile.persona)
            if (sim >= MINIMUM_ALIAS_STRENGTH) {
                considerAlias(sim, "Friend's recent name \"${friendRecent.original}\" matches \"$mainCurrent\"")
            }
        }

        // 3. Friend's recent names vs main profile's recent names (shared alias history)
        if (preparedFriendRecents.isNotEmpty() && preparedProfile.recentNames.isNotEmpty()) {
            for (friendRecent in preparedFriendRecents) {
                for (mainRecent in preparedProfile.recentNames) {
                    val sim = getPreparedNameSimilarity(friendRecent, mainRecent)
                    if (sim >= MINIMUM_ALIAS_STRENGTH) {
                        considerAlias(
                            sim,
                            "Friend's recent name \"${friendRecent.original}\" matches profile's recent name \"${mainRecent.original}\"",
                        )
                    }
                }
            }
        }

        // 4. Custom vanity URL slugs (non-numeric `/id/<vanity>`) checked both ways
        val mainVanity = preparedProfile.vanity
        val friendVanity = SteamInputParser.extractVanityFromProfileUrl(friend.player.profileurl)?.let { prepareName(it) }

        if (mainVanity != null) {
            val simCurrent = getPreparedNameSimilarity(preparedFriendCurrent, mainVanity)
            if (simCurrent >= MINIMUM_ALIAS_STRENGTH) {
                considerAlias(simCurrent, "Name \"$friendCurrent\" matches profile custom URL \"${mainVanity.original}\"")
            }
            for (friendRecent in preparedFriendRecents) {
                val simRecent = getPreparedNameSimilarity(friendRecent, mainVanity)
                if (simRecent >= MINIMUM_ALIAS_STRENGTH) {
                    considerAlias(
                        simRecent,
                        "Friend's recent name \"${friendRecent.original}\" matches profile custom URL \"${mainVanity.original}\"",
                    )
                }
            }
        }

        if (friendVanity != null) {
            val simCurrent = getPreparedNameSimilarity(friendVanity, preparedProfile.persona)
            if (simCurrent >= MINIMUM_ALIAS_STRENGTH) {
                considerAlias(simCurrent, "Friend's custom URL \"${friendVanity.original}\" matches \"$mainCurrent\"")
            }
            for (mainRecent in preparedProfile.recentNames) {
                val simRecent = getPreparedNameSimilarity(friendVanity, mainRecent)
                if (simRecent >= MINIMUM_ALIAS_STRENGTH) {
                    considerAlias(
                        simRecent,
                        "Friend's custom URL \"${friendVanity.original}\" matches profile's recent name \"${mainRecent.original}\"",
                    )
                }
            }
        }

        if (mainVanity != null && friendVanity != null) {
            val simVanity = getPreparedNameSimilarity(friendVanity, mainVanity)
            if (simVanity >= MINIMUM_ALIAS_STRENGTH) {
                considerAlias(
                    simVanity,
                    "Friend's custom URL \"${friendVanity.original}\" matches profile custom URL \"${mainVanity.original}\"",
                )
            }
        }

        if (bestAliasStrength >= MINIMUM_ALIAS_STRENGTH && bestAliasStrength > directStrength) {
            return SmurfMatch(
                type = SmurfMatchType.RECENT,
                strength = bestAliasStrength,
                reason = bestAliasReason,
            )
        }

        return if (directStrength >= MINIMUM_DIRECT_STRENGTH) {
            SmurfMatch(
                type = SmurfMatchType.DIRECT,
                strength = directStrength,
                reason = "Current name \"$friendCurrent\" is similar to \"$mainCurrent\"",
            )
        } else {
            null
        }
    }

    fun getSmurfMatchType(friend: FriendData, mainProfile: ProfileSummary): SmurfMatchType? {
        return getSmurfMatch(friend, mainProfile)?.type
    }

    fun isPotentialSmurf(friend: FriendData, mainProfile: ProfileSummary): Boolean {
        return getSmurfMatchType(friend, mainProfile) != null
    }

    fun getStrongestSmurfMatch(friends: List<FriendData>, mainProfile: ProfileSummary): SmurfMatch? {
        if (friends.isEmpty()) return null
        val prepared = prepareProfile(mainProfile)
        var strongest: SmurfMatch? = null
        for (friend in friends) {
            val match = getSmurfMatch(friend, prepared) ?: continue
            if (strongest == null || match.strength > strongest.strength) {
                strongest = match
            }
        }
        return strongest
    }

    /**
     * Single-pass analysis of a friends list against [mainProfile]: prepares [mainProfile] once,
     * computes all smurf matches, ban counts, strongest match, and sorted order together so callers
     * never recompute smurf matches multiple times across summary + sort + row rendering.
     */
    fun analyzeFriends(friends: List<FriendData>, mainProfile: ProfileSummary): FriendsAnalysis {
        if (friends.isEmpty()) {
            return FriendsAnalysis(
                sortedFriends = emptyList(),
                matchesById = emptyMap(),
                strongestMatch = null,
                vacCount = 0,
                gameCount = 0,
            )
        }

        val prepared = prepareProfile(mainProfile)
        val matchesById = HashMap<String, SmurfMatch>(friends.size)
        val lowerNamesById = HashMap<String, String>(friends.size)
        var strongest: SmurfMatch? = null
        var vacCount = 0
        var gameCount = 0

        for (friend in friends) {
            val id = friend.player.steamid
            lowerNamesById[id] = friend.player.personaname.lowercase()
            if (friend.bans.vacBanned) vacCount++
            if (friend.bans.numberOfGameBans > 0) gameCount++
            val match = getSmurfMatch(friend, prepared)
            if (match != null) {
                matchesById[id] = match
                if (strongest == null || match.strength > strongest.strength) {
                    strongest = match
                }
            }
        }

        fun smurfRank(match: SmurfMatch?): Int = when (match?.type) {
            SmurfMatchType.DIRECT -> 2
            SmurfMatchType.RECENT -> 1
            null -> 0
        }

        val sorted = friends.sortedWith { a, b ->
            // 1. VAC bans first
            if (a.bans.vacBanned != b.bans.vacBanned) {
                return@sortedWith if (a.bans.vacBanned) -1 else 1
            }
            // 2. Game bans next (includes CS2 Overwatch & permanent VAC Live bans)
            val aHasGame = a.bans.numberOfGameBans > 0
            val bHasGame = b.bans.numberOfGameBans > 0
            if (aHasGame != bHasGame) {
                return@sortedWith if (aHasGame) -1 else 1
            }
            // 3. Potential smurfs (direct > recent > none, stronger matches first)
            val aMatch = matchesById[a.player.steamid]
            val bMatch = matchesById[b.player.steamid]
            val smurfDiff = smurfRank(bMatch) - smurfRank(aMatch)
            if (smurfDiff != 0) {
                return@sortedWith smurfDiff
            }
            val aStrength = aMatch?.strength ?: 0.0
            val bStrength = bMatch?.strength ?: 0.0
            if (aStrength != bStrength) {
                return@sortedWith bStrength.compareTo(aStrength)
            }
            // 4. Alphabetical (case-insensitive)
            val aLower = lowerNamesById[a.player.steamid] ?: a.player.personaname.lowercase()
            val bLower = lowerNamesById[b.player.steamid] ?: b.player.personaname.lowercase()
            aLower.compareTo(bLower)
        }

        return FriendsAnalysis(
            sortedFriends = sorted,
            matchesById = matchesById,
            strongestMatch = strongest,
            vacCount = vacCount,
            gameCount = gameCount,
        )
    }

    fun sortFriends(friends: List<FriendData>, mainProfile: ProfileSummary): List<FriendData> {
        return analyzeFriends(friends, mainProfile).sortedFriends
    }
}
