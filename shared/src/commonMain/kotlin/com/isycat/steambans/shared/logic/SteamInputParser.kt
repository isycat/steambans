package com.isycat.steambans.shared.logic

import com.isycat.steambans.shared.model.ParsedSteamInput
import com.isycat.steambans.shared.model.SteamInputType

object SteamInputParser {
    private const val STEAM_ID_64_BASE = 76561197960265728L
    private const val MAX_UINT32 = 4294967295L
    private const val MIN_STEAM_ID_64 = STEAM_ID_64_BASE + 1L
    private const val MAX_STEAM_ID_64 = STEAM_ID_64_BASE + MAX_UINT32
    private const val MAX_INPUT_LENGTH = 512

    private val oldSteamIdRegex = Regex("^STEAM_([0-5]):([01]):(\\d{1,10})$", RegexOption.IGNORE_CASE)
    private val steamId3Regex = Regex("^\\[?U:1:(\\d{1,10})\\]?$", RegexOption.IGNORE_CASE)
    private val urlRegex = Regex("^(?:https?://)?((?:www\\.)?steamcommunity\\.com)(/.*)?$", RegexOption.IGNORE_CASE)
    private val vanityPathRegex = Regex("^/id/([^/]+)(?:/.*)?$", RegexOption.IGNORE_CASE)
    private val profilesPathRegex = Regex("^/profiles/([^/]+)(?:/.*)?$", RegexOption.IGNORE_CASE)
    private val singleSegmentRegex = Regex("^/([^/]+)$")

    private fun isAsciiDigits(value: String): Boolean = value.isNotEmpty() && value.all { it in '0'..'9' }

    fun isValidSteamId64(value: String): Boolean {
        if (value.length != 17 || !isAsciiDigits(value)) return false
        val numeric = value.toLongOrNull() ?: return false
        return numeric in MIN_STEAM_ID_64..MAX_STEAM_ID_64
    }

    fun isValidSteamId32(value: String): Boolean {
        if (value.isEmpty() || value.length > 10 || value[0] !in '1'..'9' || !isAsciiDigits(value)) return false
        val numeric = value.toLongOrNull() ?: return false
        return numeric in 1L..MAX_UINT32
    }

    fun parseSteamInput(raw: String): ParsedSteamInput {
        val str = raw.trim()
        if (str.isEmpty()) {
            throw IllegalArgumentException("Please enter a Steam profile name, URL, or ID.")
        }
        if (str.length > MAX_INPUT_LENGTH) {
            throw IllegalArgumentException("Input is too long. Please enter a valid Steam name, URL, or ID.")
        }

        // Full or scheme-less Steam Community URL form
        val urlMatch = urlRegex.matchEntire(str)
        if (urlMatch != null) {
            val pathWithQuery = urlMatch.groupValues[2]
            val pathOnly = pathWithQuery.substringBefore('?').substringBefore('#')
            return parseSteamCommunityPath(pathOnly)
        }

        // Explicit relative Steam Community path (/id/... or /profiles/...)
        if (str.startsWith("/id/", ignoreCase = true) || str.startsWith("/profiles/", ignoreCase = true)) {
            val pathOnly = str.substringBefore('?').substringBefore('#')
            return parseSteamCommunityPath(pathOnly)
        }

        // Valid 17-digit public individual SteamID64
        if (isValidSteamId64(str)) {
            return ParsedSteamInput(SteamInputType.STEAM_ID_64, str, isExplicitId = false)
        }

        // Bare positive unsigned 32-bit integer (no leading zeros; may still be a numeric vanity URL)
        if (isValidSteamId32(str)) {
            return ParsedSteamInput(SteamInputType.STEAM_ID_32, str, isExplicitId = false)
        }

        // Old SteamID format (e.g., STEAM_0:1:123456 or STEAM_1:0:123456)
        oldSteamIdRegex.matchEntire(str)?.let { match ->
            val y = match.groupValues[2].toLongOrNull()
            val z = match.groupValues[3].toLongOrNull()
            if (y != null && z != null && z <= (MAX_UINT32 - y) / 2L) {
                val id32 = z * 2L + y
                if (id32 in 1L..MAX_UINT32) {
                    return ParsedSteamInput(SteamInputType.STEAM_ID, str, isExplicitId = true)
                }
            }
            throw IllegalArgumentException("Invalid SteamID value: account ID out of valid range.")
        }

        // SteamID3 format (e.g., [U:1:123456] or U:1:123456)
        steamId3Regex.matchEntire(str)?.let { match ->
            val id32 = match.groupValues[1].toLongOrNull()
            if (id32 != null && id32 in 1L..MAX_UINT32) {
                return ParsedSteamInput(SteamInputType.STEAM_ID_3, str, isExplicitId = true)
            }
            throw IllegalArgumentException("Invalid SteamID3 value: account ID out of valid range.")
        }

        // Assume vanity name (includes numeric custom URLs with leading zeros, 0, or out-of-range numbers)
        return ParsedSteamInput(SteamInputType.VANITY, str, isExplicitId = false)
    }

    private fun parseSteamCommunityPath(pathOnly: String): ParsedSteamInput {
        val parts = pathOnly.split('/').filter { it.isNotEmpty() }
        val kind = parts.getOrNull(0)?.lowercase()
        val value = parts.getOrNull(1)
        if (kind == "profiles") {
            if (value != null && isValidSteamId64(value)) {
                return ParsedSteamInput(SteamInputType.STEAM_ID_64, value, isExplicitId = true)
            }
            throw IllegalArgumentException(
                "Invalid Steam profiles URL. Expected a valid 17-digit SteamID64.",
            )
        }
        if (kind == "id") {
            if (!value.isNullOrEmpty()) {
                return ParsedSteamInput(SteamInputType.VANITY, value, isExplicitId = true)
            }
            throw IllegalArgumentException(
                "Invalid Steam custom URL. Expected a profile name after /id/.",
            )
        }
        throw IllegalArgumentException(
            "Unsupported Steam Community URL. Use a /profiles/ or /id/ link.",
        )
    }

    fun convertToSteamId64(parsed: ParsedSteamInput): String {
        return when (parsed.type) {
            SteamInputType.STEAM_ID_64 -> {
                if (!isValidSteamId64(parsed.value)) {
                    throw IllegalArgumentException("Invalid SteamID64 value.")
                }
                parsed.value
            }
            SteamInputType.STEAM_ID_32 -> {
                val id32 = parsed.value.toLongOrNull()
                    ?.takeIf { it in 1L..MAX_UINT32 }
                    ?: throw IllegalArgumentException("Invalid SteamID32 value.")
                (STEAM_ID_64_BASE + id32).toString()
            }
            SteamInputType.STEAM_ID -> {
                val match = oldSteamIdRegex.matchEntire(parsed.value)
                    ?: throw IllegalArgumentException("Invalid SteamID format")
                val y = match.groupValues[2].toLong()
                val z = match.groupValues[3].toLong()
                if (z > (MAX_UINT32 - y) / 2L) {
                    throw IllegalArgumentException("Invalid SteamID format")
                }
                val id32 = z * 2L + y
                if (id32 !in 1L..MAX_UINT32) {
                    throw IllegalArgumentException("Invalid SteamID format")
                }
                (STEAM_ID_64_BASE + id32).toString()
            }
            SteamInputType.STEAM_ID_3 -> {
                val match = steamId3Regex.matchEntire(parsed.value)
                    ?: throw IllegalArgumentException("Invalid SteamID3 format")
                val id32 = match.groupValues[1].toLongOrNull()
                    ?.takeIf { it in 1L..MAX_UINT32 }
                    ?: throw IllegalArgumentException("Invalid SteamID3 format")
                (STEAM_ID_64_BASE + id32).toString()
            }
            SteamInputType.VANITY -> {
                throw IllegalArgumentException(
                    "Cannot convert vanity name directly. Must resolve first.",
                )
            }
        }
    }

    /**
     * Resolves a parsed Steam input to a SteamID64, avoiding confusion when users pick numeric
     * custom vanity URLs (e.g., `/id/1337` or bare `1337` or `849201748`).
     *
     * For bare numeric inputs classified as `STEAM_ID_32`, vanity resolution is attempted first so
     * custom numeric profile IDs resolve accurately instead of silently jumping to a random account
     * whose sequential 32-bit AccountID happens to equal that number.
     */
    suspend fun resolveSteamId64(
        parsed: ParsedSteamInput,
        resolveVanityOrNull: suspend (String) -> String?,
        playerExists: (suspend (String) -> Boolean)? = null,
    ): String {
        return when (parsed.type) {
            SteamInputType.VANITY -> {
                resolveVanityOrNull(parsed.value)
                    ?: throw IllegalStateException("Vanity name not found")
            }
            SteamInputType.STEAM_ID, SteamInputType.STEAM_ID_3 -> {
                convertToSteamId64(parsed)
            }
            SteamInputType.STEAM_ID_32 -> {
                if (!parsed.isExplicitId) {
                    val resolvedVanity = resolveVanityOrNull(parsed.value)
                    if (!resolvedVanity.isNullOrEmpty()) {
                        return resolvedVanity
                    }
                }
                convertToSteamId64(parsed)
            }
            SteamInputType.STEAM_ID_64 -> {
                val id64 = convertToSteamId64(parsed)
                if (!parsed.isExplicitId && playerExists != null && !playerExists(id64)) {
                    val resolvedVanity = resolveVanityOrNull(parsed.value)
                    if (!resolvedVanity.isNullOrEmpty()) {
                        return resolvedVanity
                    }
                }
                id64
            }
        }
    }

    /**
     * Parses an app deep-link path while preserving explicit `/id/` vs `/profiles/` semantics.
     */
    fun parseSteamPath(path: String): ParsedSteamInput? {
        val cleanPath = if (path.endsWith('/') && path.length > 1) path.dropLast(1) else path

        vanityPathRegex.matchEntire(cleanPath)?.let { match ->
            return ParsedSteamInput(SteamInputType.VANITY, match.groupValues[1], isExplicitId = true)
        }

        profilesPathRegex.matchEntire(cleanPath)?.let { match ->
            return parseSteamCommunityPath("/profiles/${match.groupValues[1]}")
        }

        singleSegmentRegex.matchEntire(cleanPath)?.let { match ->
            val segment = match.groupValues[1]
            if (segment != "index.html") {
                return parseSteamInput(segment)
            }
        }

        return null
    }

    fun extractSteamIdFromPath(path: String): String? {
        val cleanPath = if (path.endsWith('/') && path.length > 1) path.dropLast(1) else path

        vanityPathRegex.matchEntire(cleanPath)?.let { match ->
            return match.groupValues[1]
        }

        profilesPathRegex.matchEntire(cleanPath)?.let { match ->
            return match.groupValues[1]
        }

        singleSegmentRegex.matchEntire(cleanPath)?.let { match ->
            val segment = match.groupValues[1]
            if (segment != "index.html") {
                return segment
            }
        }

        return null
    }

    /**
     * Extracts a non-numeric custom vanity slug from a Steam profile URL (`/id/<vanity>`), or null
     * if the URL is a `/profiles/<id64>` URL or a purely numeric custom ID.
     */
    fun extractVanityFromProfileUrl(profileUrl: String): String? {
        val trimmed = profileUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_INPUT_LENGTH) return null
        val match = urlRegex.matchEntire(trimmed) ?: return null
        val pathOnly = match.groupValues[2].substringBefore('?').substringBefore('#')
        val vanity = vanityPathRegex.matchEntire(pathOnly)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: return null
        if (isAsciiDigits(vanity)) return null
        return vanity
    }

    /**
     * Sanitizes a Steam profile URL for safe use in `<a href>`. Only permits `https://` or `http://`
     * URLs pointing to `steamcommunity.com`, upgrading `http://` to `https://` and falling back to
     * `/profiles/<fallbackSteamId64>` (or `#`) to prevent `javascript:` or open-redirect injection.
     */
    fun sanitizeSteamProfileUrl(profileUrl: String?, fallbackSteamId64: String? = null): String {
        val trimmed = profileUrl?.trim().orEmpty()
        if (trimmed.isNotEmpty() && trimmed.length <= MAX_INPUT_LENGTH) {
            val match = urlRegex.matchEntire(trimmed)
            if (match != null && (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true))) {
                val host = match.groupValues[1].lowercase()
                val path = match.groupValues[2]
                if (path.startsWith("/id/", ignoreCase = true) || path.startsWith("/profiles/", ignoreCase = true)) {
                    return "https://$host$path"
                }
            }
        }
        return if (fallbackSteamId64 != null && isValidSteamId64(fallbackSteamId64)) {
            "https://steamcommunity.com/profiles/$fallbackSteamId64"
        } else {
            "#"
        }
    }
}
