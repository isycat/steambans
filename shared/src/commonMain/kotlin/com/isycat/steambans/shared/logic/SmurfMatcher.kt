package com.isycat.steambans.shared.logic

import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import com.isycat.steambans.shared.model.SmurfMatch
import com.isycat.steambans.shared.model.SmurfMatchType
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

object SmurfMatcher {
    private const val MINIMUM_DIRECT_STRENGTH = 0.85
    private const val TRANSLITERATED_SCORE_SCALE = 0.94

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
        "chto", "gde", "vse", "moj", "tvoj", "nash", "vash", "oni", "net", "pro",
        "это", "как", "так", "без", "под", "над", "при", "для", "или", "если", "кто",
        "что", "где", "все", "мой", "твой", "наш", "ваш", "они", "нет",
    )

    // Placeholder gaming words that shouldn't even match on digit-stripped whole-core equality
    // (e.g. "Player 1" vs "Player 2", "Test Friend 1" vs "Test Friend 2").
    private val placeholderWords: Set<String> = setOf(
        "player", "user", "gamer", "guest", "friend", "test", "bot", "smurf", "alt",
        "main", "admin", "mod", "demo", "account", "steam", "member", "игрок", "бот",
    )

    // Tier 2: Common gaming/Steam modifier words & tags that must NOT trigger a single-token/substring
    // match alone, though a single non-placeholder handle ("King" vs "King_2") or 2+ shared non-placeholder
    // words ("DarkKing" vs "DarkKing_Alt") can still match.
    private val tier2GenericWords: Set<String> = placeholderWords + setOf(
        "pro", "god", "king", "lord", "sir", "mrs", "lil", "big", "old", "new", "bad", "mad",
        "sad", "red", "raw", "max", "boy", "man", "kid", "bro", "guy", "cat", "dog", "fox",
        "ace", "vip", "mvp", "fps", "afk", "lol", "wtf", "omg", "lmao", "vac", "csgo", "cs2",
        "gaming", "official", "real", "fake", "true", "best", "top", "mini", "super", "mega",
        "ultra", "hyper", "dark", "black", "white", "blue", "green", "gold", "silver", "dead",
        "evil", "good", "cool", "epic", "elite", "clan", "team", "squad", "crew", "club",
        "live", "ttv", "twitch", "youtube", "kick", "free", "noob", "newb", "xxx", "xxxx",
        "про", "бог", "царь", "кинг", "дарк", "тим", "клан", "кс2", "ксго", "смурф",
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

    private data class AnalyzedName(
        val rawLower: String,
        val folded: String,
        val noSpaces: String,
        val core: String,
        val leetCore: String,
        val squeezedCore: String,
        val allTokens: List<String>,
        val distinctiveTokens: List<String>,
        val distinctiveCore: String,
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

    fun getNameSimilarity(name1: String, name2: String): Double {
        val trimmed1 = stripInvisible(name1).trim()
        val trimmed2 = stripInvisible(name2).trim()
        if (trimmed1.isEmpty() || trimmed2.isEmpty()) {
            return 0.0
        }
        if (trimmed1.equals("unknown", ignoreCase = true) || trimmed2.equals("unknown", ignoreCase = true)) {
            return 0.0
        }

        val cyrillic1 = isMostlyCyrillic(trimmed1)
        val cyrillic2 = isMostlyCyrillic(trimmed2)

        val directScore = compareAnalyzed(
            analyzeName(trimmed1, foldLatinHomoglyphs = !cyrillic1),
            analyzeName(trimmed2, foldLatinHomoglyphs = !cyrillic2),
            isTransliteratedPass = false,
        )

        // Additional pass: convert names that are mostly Cyrillic to Latin and compare phonetically.
        val transliteratedScore = if (cyrillic1 || cyrillic2) {
            val latin1 = if (cyrillic1) transliterateCyrillicToLatin(trimmed1) else trimmed1
            val latin2 = if (cyrillic2) transliterateCyrillicToLatin(trimmed2) else trimmed2
            val rawCrossScore = compareAnalyzed(
                analyzeName(latin1, foldLatinHomoglyphs = true),
                analyzeName(latin2, foldLatinHomoglyphs = true),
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
        // 1. Exact raw match (excluding placeholder words handled above)
        if (a.rawLower == b.rawLower) {
            return if (a.rawLower in tier1StopWords && a.rawLower.length <= 3) 0.0 else 1.0
        }

        // 2. Exact Unicode/homoglyph-folded match
        if (a.folded.isNotEmpty() && a.folded == b.folded) {
            return if (a.folded in tier1StopWords && a.folded.length <= 3) 0.0 else 0.98
        }

        // 3. Whitespace-insensitive match
        if (a.noSpaces.length >= 3 && a.noSpaces == b.noSpaces && a.noSpaces !in tier1StopWords) {
            return 0.95
        }

        // 4. Whole cleaned core equality (decorations, clan tags, promo domains, trailing numbers stripped)
        val bothAllStopWords = a.distinctiveTokens.isEmpty() && b.distinctiveTokens.isEmpty()
        val eitherPlaceholderOnly = a.allTokens.isNotEmpty() && a.allTokens.all { it in placeholderWords || it in tier1StopWords } ||
            b.allTokens.isNotEmpty() && b.allTokens.all { it in placeholderWords || it in tier1StopWords }

        if (!eitherPlaceholderOnly && a.core.length >= 3 && a.core == b.core && a.core !in tier1StopWords) {
            if (!bothAllStopWords) {
                return 0.92
            }
            // Single non-placeholder Tier 2 handle like "King" vs "King_2"
            if (a.allTokens.size == 1 && b.allTokens.size == 1 && a.core.length >= 4 && a.core !in placeholderWords) {
                return 0.80
            }
        }

        // 5. Leetspeak core equality (e.g., "s1mple" vs "simple", "m0nesy" vs "monesy")
        if (!eitherPlaceholderOnly && a.leetCore.length >= 3 && a.leetCore == b.leetCore && a.leetCore !in tier1StopWords) {
            if (!bothAllStopWords) {
                return 0.90
            }
            if (a.allTokens.size == 1 && b.allTokens.size == 1 && a.leetCore.length >= 4 && a.leetCore !in placeholderWords) {
                return 0.78
            }
        }

        // 6. Repeated-letter squeeze equality (e.g., "nikooo" vs "niko", "Кирилл" vs "Кирил")
        if (!bothAllStopWords && a.squeezedCore.length >= 4 && a.squeezedCore == b.squeezedCore && a.squeezedCore !in allStopWords) {
            return 0.86
        }

        // 7. Transliteration phonetic equality (e.g., "maksim" vs "maxim", "dmitriy" vs "dmitry")
        if (isTransliteratedPass && !bothAllStopWords) {
            val p1 = canonicalizeSlavicLatin(a.leetCore)
            val p2 = canonicalizeSlavicLatin(b.leetCore)
            if (p1.length >= 4 && p1 == p2 && p1 !in allStopWords) {
                return 0.90
            }
        }

        var best = 0.0

        // 8. Token-level matching on distinctive tokens (order-independent, handles clan tags, suffixes, prefixes)
        if (a.distinctiveTokens.isNotEmpty() && b.distinctiveTokens.isNotEmpty()) {
            best = max(best, scoreDistinctiveTokens(a.distinctiveTokens, b.distinctiveTokens, isTransliteratedPass))
        } else if (!eitherPlaceholderOnly) {
            // Two or more shared non-placeholder generic words (e.g. "DarkKing" vs "DarkKing_Alt")
            val nonPlaceholder1 = a.allTokens.filter { it.length >= 3 && it !in tier1StopWords && it !in placeholderWords }.toSet()
            val nonPlaceholder2 = b.allTokens.filter { it.length >= 3 && it !in tier1StopWords && it !in placeholderWords }.toSet()
            val shared = nonPlaceholder1.intersect(nonPlaceholder2)
            if (shared.size >= 2) {
                val maxSize = max(nonPlaceholder1.size, nonPlaceholder2.size).coerceAtLeast(1)
                best = max(best, 0.72 + 0.14 * (shared.size.toDouble() / maxSize.toDouble()))
            }
        }

        // 9. Distinctive core substring & prefix/suffix matching (handles compound names without spaces)
        val coreA = a.distinctiveCore
        val coreB = b.distinctiveCore
        if (coreA.length >= 4 && coreB.length >= 4 && coreA !in allStopWords && coreB !in allStopWords) {
            best = max(best, scoreCoreContainment(coreA, coreB))
            best = max(best, scoreCoreFuzzy(coreA, coreB, isTransliteratedPass))
        }

        return best
    }

    private fun scoreDistinctiveTokens(
        tokens1: List<String>,
        tokens2: List<String>,
        isTransliteratedPass: Boolean,
    ): Double {
        val set1 = tokens1.toSet()
        val set2 = tokens2.toSet()

        // Exact order-independent set match (e.g., "Gabe Newell" vs "Newell Gabe", "Gabe_Pro" vs "Gabe_Smurf")
        if (set1 == set2) {
            return if (set1.size >= 2 || set1.first().length >= 4) 0.90 else 0.86
        }

        var bestScore = 0.0
        val totalCharsMax = max(set1.sumOf { it.length }, set2.sumOf { it.length }).coerceAtLeast(1)
        var exactMatchedChars = 0

        for (t1 in set1) {
            if (t1 in set2) {
                exactMatchedChars += t1.length
            }
        }

        if (exactMatchedChars > 0) {
            val longestExact = set1.filter { it in set2 }.maxOf { it.length }
            val coverage = exactMatchedChars.toDouble() / totalCharsMax.toDouble()
            val candidate = when {
                longestExact >= 4 -> 0.72 + 0.16 * coverage
                // 3-char exact non-stopword token (e.g., "bob" in "Bob Smith" vs "Bob Jones")
                set1.size == 1 || set2.size == 1 -> 0.74 + 0.10 * coverage
                else -> 0.64 + 0.12 * coverage
            }
            bestScore = max(bestScore, candidate)
        }

        // Pairwise token fuzzy & prefix/suffix matching (e.g., "gabe" vs "gabester", "aleksandr" vs "alexander")
        for (t1 in set1) {
            for (t2 in set2) {
                if (t1 == t2) continue
                val pairScore = scoreTokenPair(t1, t2, isTransliteratedPass)
                if (pairScore > 0.0) {
                    val coverage = min(t1.length, t2.length).toDouble() / totalCharsMax.toDouble()
                    val weighted = pairScore * (0.85 + 0.15 * coverage)
                    bestScore = max(bestScore, weighted)
                }
            }
        }

        return min(0.92, bestScore)
    }

    private fun scoreTokenPair(t1: String, t2: String, isTransliteratedPass: Boolean): Double {
        val s1 = squeezeRepeated(t1)
        val s2 = squeezeRepeated(t2)
        if (s1.length >= 4 && s1 == s2) {
            return 0.86
        }

        if (isTransliteratedPass) {
            val p1 = canonicalizeSlavicLatin(t1)
            val p2 = canonicalizeSlavicLatin(t2)
            if (p1.length >= 4 && p1 == p2) {
                return 0.88
            }
            val pFuzzy = fuzzySimilarity(p1, p2, allowShort = true)
            if (pFuzzy > 0.0) {
                return pFuzzy
            }
        }

        val shorter = if (t1.length <= t2.length) t1 else t2
        val longer = if (t1.length <= t2.length) t2 else t1
        if (shorter.length >= 4) {
            val ratio = shorter.length.toDouble() / longer.length.toDouble()
            if ((longer.startsWith(shorter) || longer.endsWith(shorter)) && ratio >= 0.40) {
                return 0.68 + 0.16 * ratio
            }
            if (shorter.length >= 5 && longer.contains(shorter) && ratio >= 0.45) {
                return 0.64 + 0.16 * ratio
            }
        }

        return fuzzySimilarity(t1, t2, allowShort = isTransliteratedPass)
    }

    private fun scoreCoreContainment(coreA: String, coreB: String): Double {
        if (coreA == coreB) {
            return 0.90
        }
        val shorter = if (coreA.length <= coreB.length) coreA else coreB
        val longer = if (coreA.length <= coreB.length) coreB else coreA
        if (shorter.length < 4) return 0.0

        val ratio = shorter.length.toDouble() / longer.length.toDouble()
        if ((longer.startsWith(shorter) || longer.endsWith(shorter)) && ratio >= 0.35) {
            return 0.66 + 0.20 * ratio
        }
        if (shorter.length >= 5 && longer.contains(shorter) && ratio >= 0.40) {
            return 0.62 + 0.20 * ratio
        }
        return 0.0
    }

    private fun scoreCoreFuzzy(coreA: String, coreB: String, isTransliteratedPass: Boolean): Double {
        var best = fuzzySimilarity(coreA, coreB, allowShort = isTransliteratedPass)
        if (isTransliteratedPass) {
            val p1 = canonicalizeSlavicLatin(coreA)
            val p2 = canonicalizeSlavicLatin(coreB)
            best = max(best, fuzzySimilarity(p1, p2, allowShort = true))
        }
        return best
    }

    private fun fuzzySimilarity(a: String, b: String, allowShort: Boolean): Double {
        val maxLen = max(a.length, b.length)
        val minLen = min(a.length, b.length)
        val minRequiredMaxLen = if (allowShort) 4 else 5
        if (maxLen < minRequiredMaxLen || minLen < 4) return 0.0

        val maxAllowedDist = when {
            maxLen <= 5 -> 1
            maxLen <= 9 -> 2
            else -> 3
        }
        if (abs(a.length - b.length) > maxAllowedDist) return 0.0

        val dist = damerauLevenshtein(a, b)
        if (dist > maxAllowedDist) return 0.0

        val ratio = 1.0 - (dist.toDouble() / maxLen.toDouble())
        val threshold = if (allowShort) 0.72 else 0.75
        if (ratio < threshold) return 0.0

        return min(0.88, 0.60 + 0.32 * ratio)
    }

    private fun damerauLevenshtein(a: String, b: String): Int {
        val lenA = a.length
        val lenB = b.length
        if (lenA == 0) return lenB
        if (lenB == 0) return lenA

        val dp = Array(lenA + 1) { IntArray(lenB + 1) }
        for (i in 0..lenA) dp[i][0] = i
        for (j in 0..lenB) dp[0][j] = j

        for (i in 1..lenA) {
            for (j in 1..lenB) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                var best = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost,
                )
                if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                    best = min(best, dp[i - 2][j - 2] + 1)
                }
                dp[i][j] = best
            }
        }
        return dp[lenA][lenB]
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

        return AnalyzedName(
            rawLower = rawLower,
            folded = folded,
            noSpaces = noSpaces,
            core = core,
            leetCore = leetCore,
            squeezedCore = squeezedCore,
            allTokens = normalizedTokens,
            distinctiveTokens = distinctiveTokens,
            distinctiveCore = distinctiveCore,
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
        val friendCurrent = friend.player.personaname
        val mainCurrent = mainProfile.persona

        val directStrength = getNameSimilarity(friendCurrent, mainCurrent)
        if (directStrength >= MINIMUM_DIRECT_STRENGTH) {
            return SmurfMatch(
                type = SmurfMatchType.DIRECT,
                strength = directStrength,
                reason = "Current name \"$friendCurrent\" matches \"$mainCurrent\"",
            )
        }

        var bestAliasStrength = 0.0
        var bestAliasReason: String? = null

        fun considerAlias(strength: Double, reason: String) {
            if (strength > bestAliasStrength) {
                bestAliasStrength = strength
                bestAliasReason = reason
            }
        }

        // 1. Friend's current name vs main profile's recent names
        for (mainRecent in mainProfile.recentNames) {
            val sim = getNameSimilarity(friendCurrent, mainRecent)
            if (sim > 0.0) {
                considerAlias(sim, "Name \"$friendCurrent\" matches profile's recent name \"$mainRecent\"")
            }
        }

        // 2. Friend's recent names vs main profile's current name (reverse direction!)
        for (friendRecent in friend.recentNames) {
            val sim = getNameSimilarity(friendRecent, mainCurrent)
            if (sim > 0.0) {
                considerAlias(sim, "Friend's recent name \"$friendRecent\" matches \"$mainCurrent\"")
            }
        }

        // 3. Friend's recent names vs main profile's recent names (shared alias history!)
        for (friendRecent in friend.recentNames) {
            for (mainRecent in mainProfile.recentNames) {
                val sim = getNameSimilarity(friendRecent, mainRecent)
                if (sim > 0.0) {
                    considerAlias(
                        sim,
                        "Friend's recent name \"$friendRecent\" matches profile's recent name \"$mainRecent\"",
                    )
                }
            }
        }

        // 4. Custom vanity URL slugs (non-numeric `/id/<vanity>`) checked both ways
        val mainVanity = SteamInputParser.extractVanityFromProfileUrl(mainProfile.profileUrl)
        val friendVanity = SteamInputParser.extractVanityFromProfileUrl(friend.player.profileurl)

        if (mainVanity != null) {
            val simCurrent = getNameSimilarity(friendCurrent, mainVanity)
            if (simCurrent > 0.0) {
                considerAlias(simCurrent, "Name \"$friendCurrent\" matches profile custom URL \"$mainVanity\"")
            }
            for (friendRecent in friend.recentNames) {
                val simRecent = getNameSimilarity(friendRecent, mainVanity)
                if (simRecent > 0.0) {
                    considerAlias(
                        simRecent,
                        "Friend's recent name \"$friendRecent\" matches profile custom URL \"$mainVanity\"",
                    )
                }
            }
        }

        if (friendVanity != null) {
            val simCurrent = getNameSimilarity(friendVanity, mainCurrent)
            if (simCurrent > 0.0) {
                considerAlias(simCurrent, "Friend's custom URL \"$friendVanity\" matches \"$mainCurrent\"")
            }
            for (mainRecent in mainProfile.recentNames) {
                val simRecent = getNameSimilarity(friendVanity, mainRecent)
                if (simRecent > 0.0) {
                    considerAlias(
                        simRecent,
                        "Friend's custom URL \"$friendVanity\" matches profile's recent name \"$mainRecent\"",
                    )
                }
            }
        }

        if (mainVanity != null && friendVanity != null) {
            val simVanity = getNameSimilarity(friendVanity, mainVanity)
            if (simVanity > 0.0) {
                considerAlias(
                    simVanity,
                    "Friend's custom URL \"$friendVanity\" matches profile custom URL \"$mainVanity\"",
                )
            }
        }

        if (bestAliasStrength > directStrength && bestAliasStrength > 0.0) {
            return SmurfMatch(
                type = SmurfMatchType.RECENT,
                strength = bestAliasStrength,
                reason = bestAliasReason,
            )
        }

        return if (directStrength > 0.0) {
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
        return friends
            .mapNotNull { getSmurfMatch(it, mainProfile) }
            .maxByOrNull { it.strength }
    }

    fun sortFriends(friends: List<FriendData>, mainProfile: ProfileSummary): List<FriendData> {
        val matchesById = friends.associate { it.player.steamid to getSmurfMatch(it, mainProfile) }
        fun smurfRank(friend: FriendData): Int = when (matchesById[friend.player.steamid]?.type) {
            SmurfMatchType.DIRECT -> 2
            SmurfMatchType.RECENT -> 1
            null -> 0
        }

        return friends.sortedWith { a, b ->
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
            val smurfDiff = smurfRank(b) - smurfRank(a)
            if (smurfDiff != 0) {
                return@sortedWith smurfDiff
            }
            val aStrength = matchesById[a.player.steamid]?.strength ?: 0.0
            val bStrength = matchesById[b.player.steamid]?.strength ?: 0.0
            if (aStrength != bStrength) {
                return@sortedWith bStrength.compareTo(aStrength)
            }
            // 4. Alphabetical (case-insensitive)
            a.player.personaname.lowercase().compareTo(b.player.personaname.lowercase())
        }
    }
}
