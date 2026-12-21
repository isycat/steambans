package com.isycat.steambans.shared.logic

import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SmurfMatch
import com.isycat.steambans.shared.model.SmurfMatchType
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

    // Explicit alt/smurf/platform wrapper tokens that can be stripped without changing identity
    // (e.g. "ShadowWolf_Alt", "Gabe_Smurf", "Volk_CS2", "Niko_TTV").
    // Real descriptive words ("cool", "guy", "dark", "fire", "king", "wolf", "ok", etc.) are
    // NEVER silently deleted from multi-word handles.
    private val wrapperSuffixWords: Set<String> = setOf(
        "alt", "smurf", "main", "cs", "cs2", "csgo", "tv", "ttv", "twitch", "yt", "youtube",
        "kick", "live", "official", "jr", "nd",
    )

    // Placeholder gaming words that should never trigger a match on their own
    // (e.g. "Player 1" vs "Player 2", "Test Friend 1" vs "Test Friend 2", "NAVI" vs "NAVI").
    private val placeholderWords: Set<String> = wrapperSuffixWords + setOf(
        "player", "user", "gamer", "guest", "friend", "test", "bot", "admin", "mod", "demo",
        "account", "steam", "member", "игрок", "бот",
        // Common esports org tags that should never trigger a match on their own
        "faze", "navi", "liquid", "spirit", "vitality", "astralis", "fnatic", "heroic",
        "mouz", "ence", "furia",
    )

    // Common English words, modifiers, nouns, and first names: NEVER stripped from multi-word
    // names, only used to prevent a single generic word from matching as a partial subset or
    // via historical aliases (e.g. "Happy" vs "Happy Camper", "the cool guy" vs "the suspect ok").
    private val commonGenericWords: Set<String> = placeholderWords + setOf(
        // Common adjectives & modifiers
        "pro", "god", "king", "lord", "sir", "mrs", "lil", "big", "old", "new", "bad", "mad",
        "sad", "red", "raw", "max", "boy", "man", "kid", "bro", "guy", "ace", "vip", "mvp",
        "fps", "afk", "lol", "wtf", "omg", "lmao", "vac", "gaming", "real", "fake", "true",
        "best", "top", "mini", "super", "mega", "ultra", "hyper", "dark", "black", "white",
        "blue", "green", "gold", "silver", "dead", "evil", "good", "cool", "epic", "elite",
        "clan", "team", "squad", "crew", "club", "free", "noob", "newb", "xxx", "xxxx",
        "boss", "chief", "captain", "doctor", "master", "legend", "hero", "zero", "alpha",
        "beta", "omega", "delta", "sigma", "nova", "apex", "sniper", "killer", "hunter",
        "slayer", "ninja", "warrior", "soldier", "knight", "wizard", "demon", "angel", "devil",
        "ghost", "shadow", "phantom", "reaper", "monster", "beast", "dragon", "titan",
        "happy", "funny", "toxic", "crazy", "lucky", "silent", "broken", "purple", "suspect",
        // Common animals, food, nature, and everyday Steam nouns
        "cat", "dog", "fox", "wolf", "bear", "lion", "tiger", "goose", "duck", "frog", "fish",
        "shark", "panda", "monkey", "snake", "eagle", "hawk", "crow", "owl", "rat", "mouse",
        "bread", "toast", "cheese", "cookie", "pizza", "taco", "bacon", "potato", "banana",
        "mango", "lemon", "apple", "pickle", "noodle", "waffle", "cake", "coffee", "milk",
        "fire", "ice", "water", "storm", "frost", "snow", "rain", "star", "moon", "sun",
        "light", "night", "sky", "blood", "bone", "skull", "blade", "sword", "smoke", "flash",
        "hell", "love", "life", "time", "world", "home", "queen", "prince", "baby",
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

    private val allStopWords: Set<String> = tier1StopWords + commonGenericWords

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
        val stretchedCore: String,
        val allTokens: List<String>,
        /**
         * Meaningful handle tokens preserving ALL real words (including "cool", "guy", "ok", "dark", etc.)
         * while stripping ONLY explicit alt/smurf/platform wrappers ("alt", "smurf", "cs2", "ttv", etc.).
         */
        val handleTokens: List<String>,
        val handleTokenSet: Set<String>,
        val handleCore: String,
        val handleSqueezedCore: String,
        val hasTripleStretch: Boolean,
        val hasDistinctiveToken: Boolean,
        val hasExplicitAltMarker: Boolean,
        val isPlaceholderOnly: Boolean,
    ) {
        private var slavicInitialized: Boolean = false
        private var cachedSlavicHandleCore: String = ""
        private var cachedSlavicHandleTokenSet: Set<String> = emptySet()

        private fun ensureSlavic() {
            if (!slavicInitialized) {
                cachedSlavicHandleCore = canonicalizeSlavicLatin(handleCore)
                cachedSlavicHandleTokenSet = handleTokenSet.mapTo(HashSet()) { canonicalizeSlavicLatin(it) }
                slavicInitialized = true
            }
        }

        fun slavicHandleCore(): String {
            ensureSlavic()
            return cachedSlavicHandleCore
        }

        fun slavicHandleTokenSet(): Set<String> {
            ensureSlavic()
            return cachedSlavicHandleTokenSet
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
        // (e.g. ".", "?", "123", "gg", "ez", "Player", "Bot", "NAVI", "Test Friend 1").
        if (a.isPlaceholderOnly || b.isPlaceholderOnly || a.handleCore.length < 3 || b.handleCore.length < 3) {
            return 0.0
        }

        val eitherHasDistinctive = a.hasDistinctiveToken || b.hasDistinctiveToken
        val bothSingleGenericWord = !eitherHasDistinctive &&
            a.handleTokens.size == 1 && b.handleTokens.size == 1
        // Single short (<= 3 char) generic word like "pro", "god", "cat", "bob" never matches even on exact equality
        if (bothSingleGenericWord && (a.handleCore.length < 4 || a.handleCore in tier1StopWords)) {
            return 0.0
        }

        // 1. Exact raw match
        if (a.rawLower == b.rawLower) {
            if (eitherHasDistinctive) return 1.0
            return if (a.handleTokens.size >= 2) 0.90 else 0.82
        }

        // 2. Exact Unicode/homoglyph-folded match (e.g. "𝐍𝐢𝐤𝐨" vs "Niko", "Аlex" vs "Alex")
        if (a.folded.isNotEmpty() && a.folded == b.folded) {
            if (eitherHasDistinctive) return 0.98
            return if (a.handleTokens.size >= 2) 0.88 else 0.82
        }

        // 3. Whitespace-insensitive match (e.g. "Gabe Newell" vs "GabeNewell")
        if (a.noSpaces.length >= 3 && a.noSpaces == b.noSpaces && a.noSpaces !in tier1StopWords) {
            if (eitherHasDistinctive) return 0.95
            return if (a.handleTokens.size >= 2) 0.88 else 0.82
        }

        // 4. Whole cleaned handle equality: promo domains, bracket tags, xX, trailing digits, and
        //    ONLY explicit alt/smurf/platform wrappers stripped (real words are NEVER stripped).
        if (a.handleCore == b.handleCore && a.handleCore !in tier1StopWords) {
            if (eitherHasDistinctive) return 0.92
            return if (a.handleTokens.size >= 2 && b.handleTokens.size >= 2) 0.88 else 0.84
        }

        // 5. Same handle with only leading "the" added/removed (e.g. "The Gabester" vs "Gabester")
        val aWithoutThe = stripLeadingThe(a.handleTokens)
        val bWithoutThe = stripLeadingThe(b.handleTokens)
        if (aWithoutThe.isNotEmpty() && aWithoutThe == bWithoutThe) {
            val joined = aWithoutThe.joinToString("")
            val hasDistinctiveCore = aWithoutThe.any { it.length >= 4 && it !in allStopWords }
            if (hasDistinctiveCore && joined.length >= 5) {
                return 0.88
            }
        }

        // 6. Repeated-letter stretch equality: ONLY triggered when at least one side has an intentional
        //    3+ repeated-char stretch (e.g. "Nikooo" vs "Niko", "GoooooseWithADeagle" vs "GooseWithADeagle"),
        //    so normal 2-letter English doubles (good/god, shoot/shot, dinner/diner, loose/lose) NEVER collide.
        if (eitherHasDistinctive && (a.hasTripleStretch || b.hasTripleStretch) &&
            a.handleSqueezedCore.length >= 4 &&
            a.handleSqueezedCore == b.handleSqueezedCore &&
            a.handleSqueezedCore !in allStopWords
        ) {
            return 0.88
        }

        // 7. Transliteration whole-handle phonetic equality (e.g. "Максим" vs "Maxim", "Кирилл" vs "Kiril")
        if (isTransliteratedPass) {
            val p1 = a.slavicHandleCore()
            val p2 = b.slavicHandleCore()
            if (p1.length >= 4 && p1 == p2 && p1 !in tier1StopWords && p1 !in placeholderWords) {
                if (eitherHasDistinctive) return 0.90
                return if (a.handleTokens.size >= 2 && b.handleTokens.size >= 2) 0.88 else 0.84
            }
            if (eitherHasDistinctive && a.handleTokenSet.size >= 2 && a.slavicHandleTokenSet() == b.slavicHandleTokenSet()) {
                return 0.88
            }
        }

        // 8. Token-level boundary matching (ONLY genuine CaseShiftSituations and Separator-symbol_things)
        return scoreHandleTokens(a, b, isTransliteratedPass)
    }

    private fun stripLeadingThe(tokens: List<String>): List<String> {
        return if (tokens.size >= 2 && tokens.first() == "the") tokens.drop(1) else tokens
    }

    private fun scoreHandleTokens(
        a: AnalyzedName,
        b: AnalyzedName,
        isTransliteratedPass: Boolean,
    ): Double {
        val tokensA = a.handleTokens
        val tokensB = b.handleTokens
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0

        val setA = a.handleTokenSet
        val setB = b.handleTokenSet

        // 1. Exact order-independent multi-token match (e.g. "Gabe Newell" vs "Newell Gabe")
        if (tokensA.size == tokensB.size && tokensA.size >= 2 && setA == setB) {
            return if (a.hasDistinctiveToken || b.hasDistinctiveToken) 0.90 else 0.86
        }

        // 2. Contiguous whole-token boundary containment on CaseShift / Separator tokens ONLY
        //    (e.g. "AwesomeGabeNewell" contains ["gabe", "newell"], "Gabe_2" matches ["gabe", "newell"])
        if (!isTransliteratedPass && tokensA.size != tokensB.size) {
            val (shorter, longer) = if (tokensA.size < tokensB.size) a to b else b to a
            val shortTokens = shorter.handleTokens
            val longTokens = longer.handleTokens

            // 2a. Multi-token handle (>= 2 tokens, containing at least one distinctive non-generic word)
            //     appearing contiguously inside a longer CaseShift/Separator name
            //     (e.g. "GabeNewell" inside "AwesomeGabeNewell" or "Awesome_Gabe_Newell").
            if (shortTokens.size >= 2 && shorter.hasDistinctiveToken && containsContiguousTokens(longTokens, shortTokens)) {
                val shortNonStopChars = shortTokens.filter { it !in tier1StopWords }.sumOf { it.length }
                if (shortNonStopChars >= 7) {
                    return 0.86
                }
            }

            // 2b. Single distinctive handle WITH an explicit alt/smurf/number marker (e.g. "Gabe_2" vs "Gabe Newell"
            //     or "Gabe_2" vs "GabeNewell") matching the leading token of a 2-token CaseShift/Separator name.
            //     Requiring an explicit alt marker prevents adjective/word false positives like "Crispy" vs "Crispy Bacon"
            //     or "Sleepy" vs "Sleepy Joe".
            if (shortTokens.size == 1 && longTokens.size == 2 && shorter.hasExplicitAltMarker) {
                val token = shortTokens.first()
                if (token.length >= 4 && token !in allStopWords && longTokens.first() == token) {
                    val longChars = longTokens.sumOf { it.length }.coerceAtLeast(1)
                    val coverage = token.length.toDouble() / longChars.toDouble()
                    if (coverage >= 0.35 && longTokens[1] !in tier1StopWords) {
                        // Capped below MINIMUM_ALIAS_STRENGTH (0.86) so single-token subset only triggers on direct names
                        return min(0.84, 0.76 + 0.08 * coverage)
                    }
                }
            }
        }

        return 0.0
    }

    private fun containsContiguousTokens(haystack: List<String>, needle: List<String>): Boolean {
        if (needle.isEmpty() || needle.size > haystack.size) return false
        outer@ for (start in 0..(haystack.size - needle.size)) {
            for (offset in needle.indices) {
                if (haystack[start + offset] != needle[offset]) continue@outer
            }
            return true
        }
        return false
    }

    private fun analyzeName(raw: String, foldLatinHomoglyphs: Boolean): AnalyzedName {
        val rawLower = raw.lowercase()
        val foldedCasePreserved = foldUnicode(raw, foldLatinHomoglyphs)
        val folded = foldedCasePreserved.lowercase()
        val noSpaces = folded.replace(whitespaceRegex, "")

        val cleanedForTokens = stripPromosAndTags(foldedCasePreserved)
        val rawTokens = tokenize(cleanedForTokens)
        val hasTrailingDigits = rawTokens.any { token ->
            digitsOnlyRegex.matches(token) || (token.isNotEmpty() && token.last() in '0'..'9' && stripTrailingDigitsFromLetters(token) != token)
        }
        val normalizedTokens = rawTokens
            .mapNotNull { normalizeToken(it) }
            .filter { it.isNotEmpty() }

        val hasWrapperWord = normalizedTokens.any { it in wrapperSuffixWords }
        val hasExplicitAltMarker = hasTrailingDigits || hasWrapperWord

        // Strip ONLY explicit alt/smurf/platform wrappers (keep ALL real words intact!)
        val strippedWrappers = normalizedTokens.filter { it !in wrapperSuffixWords }
        val handleTokens = if (strippedWrappers.isNotEmpty()) strippedWrappers else normalizedTokens

        val nonPlaceholderTokens = handleTokens.filter { it !in tier1StopWords && it !in placeholderWords }
        val handleCore = handleTokens.joinToString("").filter { isWordLetter(it) }
        val isPlaceholderOnly = (normalizedTokens.isNotEmpty() && nonPlaceholderTokens.isEmpty()) ||
            handleCore in placeholderWords ||
            handleCore in tier1StopWords
        val hasDistinctiveToken = handleTokens.any { it.length >= 3 && it !in allStopWords } &&
            handleCore !in allStopWords

        // Build cleaned cores preserving non-stopword structure
        val rawCoreTokens = rawTokens
            .map { stripTrailingDigitsFromLetters(it) }
            .filter { it.isNotEmpty() && !digitsOnlyRegex.matches(it) }

        val core = rawCoreTokens.joinToString("").filter { isWordLetter(it) }
        val leetCore = normalizedTokens
            .filter { !digitsOnlyRegex.matches(it) }
            .joinToString("")
            .filter { isWordLetter(it) }
        val stretchedCore = squeezeRepeated(leetCore)
        val handleSqueezedCore = squeezeRepeated(handleCore)
        val hasTripleStretch = hasTripleRepeatedChar(handleCore)
        val handleTokenSet = handleTokens.toSet()

        return AnalyzedName(
            rawLower = rawLower,
            folded = folded,
            noSpaces = noSpaces,
            core = core,
            leetCore = leetCore,
            stretchedCore = stretchedCore,
            allTokens = normalizedTokens,
            handleTokens = handleTokens,
            handleTokenSet = handleTokenSet,
            handleCore = handleCore,
            handleSqueezedCore = handleSqueezedCore,
            hasTripleStretch = hasTripleStretch,
            hasDistinctiveToken = hasDistinctiveToken,
            hasExplicitAltMarker = hasExplicitAltMarker,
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
        var prevOrigChar: Char? = null

        fun flush() {
            if (current.isNotEmpty()) {
                result.add(current.toString())
                current.clear()
                prevOrigChar = null
            }
        }

        for (i in text.indices) {
            val ch = text[i]
            if (isWordLetter(ch) || ch in '0'..'9') {
                // Split genuine CaseShift boundaries: lower->Upper ("GabeNewell") and
                // ACRONYM->Word ("CSGOWolf", "GooseWithADeagle"), without shattering ALLCAPS ("PLAYER", "NAVI").
                val prev = prevOrigChar
                if (current.isNotEmpty() && prev != null && ch.isUpperCase()) {
                    val lowerToUpper = prev.isLowerCase()
                    val acronymToWord = prev.isUpperCase() && i + 1 < text.length && text[i + 1].isLowerCase()
                    if (lowerToUpper || acronymToWord) {
                        flush()
                    }
                }
                current.append(ch.lowercaseChar())
                prevOrigChar = ch
            } else if (ch == '@' || ch == '$' || ch == '!') {
                // Keep inline leetspeak symbols when adjacent to word letters
                val prevLetter = current.isNotEmpty() && isWordLetter(current.last())
                val nextLetter = i + 1 < text.length && isWordLetter(text[i + 1])
                if (prevLetter || nextLetter) {
                    current.append(ch)
                    prevOrigChar = ch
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

    private fun hasTripleRepeatedChar(text: String): Boolean {
        if (text.length < 3) return false
        var run = 1
        for (i in 1 until text.length) {
            if (text[i] == text[i - 1]) {
                run++
                if (run >= 3) return true
            } else {
                run = 1
            }
        }
        return false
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
