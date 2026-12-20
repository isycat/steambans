package com.isycat.steambans.backend

import com.isycat.steambans.shared.mock.FakeSteamApiData
import com.isycat.steambans.shared.model.AliasesInnerResponse
import com.isycat.steambans.shared.model.AliasesResponse
import com.isycat.steambans.shared.model.SteamAliasEntry
import com.isycat.steambans.shared.model.SteamJson
import io.ktor.client.HttpClient
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.application.install
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.path
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.route
import io.ktor.server.routing.routing

private const val MAX_BATCH_STEAM_IDS = 100
private const val MAX_VANITY_LENGTH = 64
private const val HTML_CONTENT_SECURITY_POLICY =
    "default-src 'self'; " +
        "script-src 'self'; " +
        "style-src 'self' 'unsafe-inline'; " +
        "img-src 'self' data: https://www.faceit.com https://csstats.gg https://leetify.com https://cstracker.gg; " +
        "font-src 'self'; " +
        "connect-src 'self'; " +
        "object-src 'none'; " +
        "base-uri 'self'; " +
        "frame-ancestors 'none'; " +
        "form-action 'self'"

private val SecurityHeadersPlugin = createApplicationPlugin("SecurityHeaders") {
    onCall { call ->
        call.response.header("X-Content-Type-Options", "nosniff")
        call.response.header("X-Frame-Options", "DENY")
        call.response.header("Referrer-Policy", "strict-origin-when-cross-origin")
        call.response.header("Permissions-Policy", "camera=(), microphone=(), geolocation=(), payment=()")
        call.response.header("Cross-Origin-Opener-Policy", "same-origin")
    }
}

private val allowedSteamApiPaths: Set<String> = setOf(
    "/ISteamUser/ResolveVanityURL/v0001/",
    "/ISteamUser/GetPlayerSummaries/v0002/",
    "/ISteamUser/GetPlayerBans/v1/",
    "/ISteamUser/GetFriendList/v0001/",
    "/IPlayerService/GetOwnedGames/v1/",
)

fun Application.steambansModule(
    config: BackendConfig,
    httpClient: HttpClient,
) {
    val steamApiClient = SteamApiClient(
        httpClient = httpClient,
        maxAttempts = config.maxRetryAttempts,
        baseDelayMs = config.retryBaseDelayMs,
    )
    val upstreamCache = UpstreamResponseCache()
    val staticCache = StaticAssetCache()
    val rateLimiter = IpRateLimiter(
        burst = config.rateLimitBurst,
        refillPerSecond = config.rateLimitRps,
    )

    install(SecurityHeadersPlugin)

    install(StatusPages) {
        status(HttpStatusCode.NotFound, HttpStatusCode.Forbidden, HttpStatusCode.InternalServerError) { call, status ->
            if (!call.request.path().startsWith("/steamapi")) {
                call.response.header("Content-Security-Policy", HTML_CONTENT_SECURITY_POLICY)
                call.respondText(
                    text = ErrorPageRenderer.render(status.value),
                    contentType = ContentType.Text.Html,
                    status = status,
                )
            }
        }
        exception<Throwable> { call, _ ->
            // Never reflect raw exception messages to HTTP clients (upstream URLs contain STEAM_API_KEY).
            if (call.request.path().startsWith("/steamapi")) {
                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respondText(
                    text = """{"error":"Internal proxy error"}""",
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.InternalServerError,
                )
            } else {
                call.response.header("Content-Security-Policy", HTML_CONTENT_SECURITY_POLICY)
                call.respondText(
                    text = ErrorPageRenderer.render(HttpStatusCode.InternalServerError.value),
                    contentType = ContentType.Text.Html,
                    status = HttpStatusCode.InternalServerError,
                )
            }
        }
    }

    routing {
        get("/healthz") {
            call.respondText("ok", ContentType.Text.Plain, HttpStatusCode.OK)
        }

        route("/steamapi") {
            if (config.mockSteamApi) {
                mountMockSteamApiRoutes()
            } else {
                mountProxySteamApiRoutes(config, steamApiClient, upstreamCache, rateLimiter)
            }
        }

        get("/index.html") {
            call.serveIndexHtml(config.staticDir, staticCache, "no-store")
        }

        get("/") {
            call.serveIndexHtml(config.staticDir, staticCache, "no-cache, no-store, must-revalidate")
        }

        get("/{tailcard...}") {
            val rawPath = call.request.path()
            if (rawPath.startsWith("/steamapi")) {
                call.respondText(
                    text = """{"error":"Not found"}""",
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.NotFound,
                )
                return@get
            }

            // Try static file first if path is safe and corresponds to a regular file on disk (cached in memory)
            val sanitized = sanitizeRelativePath(rawPath)
            if (sanitized != null && sanitized.isNotEmpty()) {
                val fullPath = joinPath(config.staticDir, sanitized)
                val asset = staticCache.getOrLoad(fullPath)
                if (asset != null) {
                    val cacheHeader = when {
                        sanitized == "index.html" -> "no-store"
                        sanitized.endsWith(".css") || sanitized == "steambans-frontend.js" || sanitized == "theme-init.js" ->
                            "no-cache, must-revalidate"
                        else -> "public, max-age=86400"
                    }
                    call.response.header(HttpHeaders.CacheControl, cacheHeader)
                    call.response.header(HttpHeaders.ETag, asset.etag)
                    if (sanitized.endsWith(".html") || sanitized.endsWith(".htm")) {
                        call.response.header("Content-Security-Policy", HTML_CONTENT_SECURITY_POLICY)
                    }
                    if (!cacheHeader.contains("no-store") &&
                        StaticAssetCache.matchesIfNoneMatch(call.request.headers[HttpHeaders.IfNoneMatch], asset.etag)
                    ) {
                        call.respond(HttpStatusCode.NotModified)
                        return@get
                    }
                    call.respondBytes(
                        bytes = asset.bytes,
                        contentType = contentTypeForFile(sanitized),
                        status = HttpStatusCode.OK,
                    )
                    return@get
                }
            }

            // SPA deep-link routing: single-segment or two-segment (with optional trailing slash) without dots
            if (isSpaRoute(rawPath)) {
                call.serveIndexHtml(config.staticDir, staticCache, "no-cache, no-store, must-revalidate")
                return@get
            }

            call.response.header("Content-Security-Policy", HTML_CONTENT_SECURITY_POLICY)
            call.respondText(
                text = ErrorPageRenderer.render(HttpStatusCode.NotFound.value),
                contentType = ContentType.Text.Html,
                status = HttpStatusCode.NotFound,
            )
        }
    }
}

private fun Route.mountProxySteamApiRoutes(
    config: BackendConfig,
    steamApiClient: SteamApiClient,
    upstreamCache: UpstreamResponseCache,
    rateLimiter: IpRateLimiter,
) {
    get("/ISteamUser/GetPlayerAliases/v1/") {
        val steamId = call.request.queryParameters["steamid"]?.trim().orEmpty()
        if (!isValidNumericSteamId(steamId)) {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respondText(
                text = """{"error":"Invalid or missing required parameter: steamid"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.BadRequest,
            )
            return@get
        }

        if (!call.checkRateLimit(rateLimiter)) return@get

        val url = "${config.steamCommunityBaseUrl}/$steamId/ajaxaliases"
        val cacheKey = "aliases:$steamId"
        val result = upstreamCache.getOrFetch(
            key = cacheKey,
            ttlMs = config.aliasesCacheTtlMs,
            isCacheable = { it.status == HttpStatusCode.OK },
        ) {
            when (val raw = steamApiClient.getWithRetry(url)) {
                is UpstreamResult.NetworkError -> raw
                is UpstreamResult.HttpResult -> {
                    if (raw.status.value in 200..299) {
                        try {
                            val entries = SteamJson.decodeFromString<List<SteamAliasEntry>>(
                                raw.body.ifBlank { "[]" },
                            )
                            val aliases = entries
                                .mapNotNull { it.newname?.trim()?.takeIf(String::isNotEmpty) }
                                .distinct()
                            val payload = SteamJson.encodeToString(
                                AliasesResponse(AliasesInnerResponse(aliases)),
                            )
                            UpstreamResult.HttpResult(
                                status = HttpStatusCode.OK,
                                body = payload,
                                contentType = ContentType.Application.Json,
                            )
                        } catch (_: Throwable) {
                            UpstreamResult.HttpResult(
                                status = HttpStatusCode.BadGateway,
                                body = """{"error":"Failed to parse upstream alias response"}""",
                                contentType = ContentType.Application.Json,
                            )
                        }
                    } else {
                        raw
                    }
                }
            }
        }

        when (result) {
            is UpstreamResult.NetworkError -> {
                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respondText(
                    text = """{"error": "Unable to reach Steam Community. The service may be down or experiencing issues."}""",
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.BadGateway,
                )
            }
            is UpstreamResult.HttpResult -> {
                call.response.header(
                    HttpHeaders.CacheControl,
                    if (result.status == HttpStatusCode.OK) "private, max-age=30" else "no-store",
                )
                call.respondText(
                    text = result.body,
                    contentType = result.contentType ?: ContentType.Application.Json,
                    status = result.status,
                )
            }
        }
    }

    get("/{path...}") {
        val apiPath = call.request.path().removePrefix("/steamapi")
        val normalizedApiPath = if (apiPath.endsWith('/')) apiPath else "$apiPath/"
        if (normalizedApiPath !in allowedSteamApiPaths) {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respondText(
                text = """{"error":"Not found"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.NotFound,
            )
            return@get
        }

        val validatedParams = validateSteamApiQueryParams(normalizedApiPath, call.request.queryParameters)
        if (validatedParams == null) {
            call.response.header(HttpHeaders.CacheControl, "no-store")
            call.respondText(
                text = """{"error":"Invalid or missing required query parameter"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.BadRequest,
            )
            return@get
        }

        if (!call.checkRateLimit(rateLimiter)) return@get

        val targetUrl = URLBuilder().apply {
            takeFrom("${config.steamApiBaseUrl}$normalizedApiPath")
            parameters.append("key", config.steamApiKey)
            for ((name, value) in validatedParams) {
                parameters.append(name, value)
            }
        }.buildString()

        val cacheKey = buildString {
            append(normalizedApiPath)
            append('?')
            validatedParams.forEachIndexed { idx, (k, v) ->
                if (idx > 0) append('&')
                append(k).append('=').append(v)
            }
        }
        val isFriendList = normalizedApiPath == "/ISteamUser/GetFriendList/v0001/"

        val result = upstreamCache.getOrFetch(
            key = cacheKey,
            ttlMs = config.upstreamCacheTtlMs,
            isCacheable = { http ->
                http.status == HttpStatusCode.OK ||
                    (isFriendList && http.status == HttpStatusCode.Unauthorized)
            },
        ) {
            steamApiClient.getWithRetry(targetUrl)
        }

        when (result) {
            is UpstreamResult.NetworkError -> {
                call.response.header(HttpHeaders.CacheControl, "no-store")
                call.respondText(
                    text = """{"error": "Unable to reach Steam API. The service may be down or experiencing issues."}""",
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.BadGateway,
                )
            }
            is UpstreamResult.HttpResult -> {
                call.response.header(
                    HttpHeaders.CacheControl,
                    if (result.status == HttpStatusCode.OK) "private, max-age=30" else "no-store",
                )
                call.respondText(
                    text = result.body,
                    contentType = result.contentType ?: ContentType.Application.Json,
                    status = result.status,
                )
            }
        }
    }
}

private suspend fun ApplicationCall.checkRateLimit(rateLimiter: IpRateLimiter): Boolean {
    val clientKey = extractClientIp()
    val decision = rateLimiter.tryAcquire(clientKey)
    if (!decision.allowed) {
        response.header(HttpHeaders.CacheControl, "no-store")
        response.header(HttpHeaders.RetryAfter, decision.retryAfterSeconds.toString())
        respondText(
            text = """{"error":"Rate limit exceeded. Please retry shortly."}""",
            contentType = ContentType.Application.Json,
            status = HttpStatusCode.TooManyRequests,
        )
        return false
    }
    return true
}

/**
 * Extracts client IP safely behind Google Cloud Run's GFE proxy: takes the rightmost entry
 * in `X-Forwarded-For` (appended by the trusted reverse proxy and not spoofable by clients),
 * falling back to the local socket peer address.
 */
private fun ApplicationCall.extractClientIp(): String {
    val forwarded = request.headers[HttpHeaders.XForwardedFor]
    if (!forwarded.isNullOrBlank()) {
        val last = forwarded.substringAfterLast(',').trim()
        if (last.isNotEmpty() && last.length <= 64) {
            return last
        }
    }
    return request.local.remoteAddress
}

private fun isValidNumericSteamId(value: String): Boolean {
    return value.length in 1..20 && value.all { it in '0'..'9' }
}

/**
 * Strictly allowlists, validates, and canonicalizes query parameters per Steam Web API endpoint.
 * Strips unknown parameters so attackers cannot bypass the response cache or abuse `STEAM_API_KEY`.
 */
internal fun validateSteamApiQueryParams(
    normalizedApiPath: String,
    params: Parameters,
): List<Pair<String, String>>? {
    return when (normalizedApiPath) {
        "/ISteamUser/ResolveVanityURL/v0001/" -> {
            val vanity = params["vanityurl"]?.trim().orEmpty()
            if (vanity.isEmpty() || vanity.length > MAX_VANITY_LENGTH || vanity.any { it <= ' ' || it.code == 127 }) {
                return null
            }
            listOf("vanityurl" to vanity)
        }
        "/ISteamUser/GetPlayerSummaries/v0002/",
        "/ISteamUser/GetPlayerBans/v1/",
        -> {
            val rawIds = params["steamids"]?.trim().orEmpty()
            if (rawIds.isEmpty()) return null
            val parts = rawIds.split(',').map { it.trim() }.filter { it.isNotEmpty() }
            if (parts.isEmpty() || parts.size > MAX_BATCH_STEAM_IDS) return null
            if (!parts.all { isValidNumericSteamId(it) }) return null
            val canonicalIds = parts.distinct().sorted().joinToString(",")
            listOf("steamids" to canonicalIds)
        }
        "/ISteamUser/GetFriendList/v0001/" -> {
            val steamId = params["steamid"]?.trim().orEmpty()
            if (!isValidNumericSteamId(steamId)) return null
            val relationship = params["relationship"]?.trim()?.lowercase()?.ifEmpty { "friend" } ?: "friend"
            if (relationship != "friend" && relationship != "all") return null
            listOf("relationship" to relationship, "steamid" to steamId)
        }
        "/IPlayerService/GetOwnedGames/v1/" -> {
            val steamId = params["steamid"]?.trim().orEmpty()
            if (!isValidNumericSteamId(steamId)) return null
            val result = mutableListOf<Pair<String, String>>()
            val appFilter = params["appids_filter[0]"]?.trim()
            if (!appFilter.isNullOrEmpty()) {
                if (appFilter.length > 10 || !appFilter.all { it in '0'..'9' }) return null
                result.add("appids_filter[0]" to appFilter)
            }
            val includeFree = params["include_played_free_games"]?.trim()
            if (!includeFree.isNullOrEmpty()) {
                if (includeFree != "0" && includeFree != "1") return null
                result.add("include_played_free_games" to includeFree)
            }
            result.add("steamid" to steamId)
            result.sortBy { it.first }
            result
        }
        else -> null
    }
}

private fun Route.mountMockSteamApiRoutes() {
    get("/ISteamUser/ResolveVanityURL/v0001/") {
        val vanity = call.request.queryParameters["vanityurl"].orEmpty()
        call.respondText(
            text = FakeSteamApiData.resolveVanityUrlJson(vanity),
            contentType = ContentType.Application.Json,
        )
    }

    get("/ISteamUser/GetPlayerSummaries/v0002/") {
        val steamIds = call.request.queryParameters["steamids"].orEmpty()
        call.respondText(
            text = FakeSteamApiData.getPlayerSummariesJson(steamIds),
            contentType = ContentType.Application.Json,
        )
    }

    get("/ISteamUser/GetPlayerAliases/v1/") {
        val steamId = call.request.queryParameters["steamid"].orEmpty()
        call.respondText(
            text = FakeSteamApiData.getNormalizedPlayerAliasesJson(steamId),
            contentType = ContentType.Application.Json,
        )
    }

    get("/ISteamUser/GetPlayerBans/v1/") {
        val steamIds = call.request.queryParameters["steamids"].orEmpty()
        call.respondText(
            text = FakeSteamApiData.getPlayerBansJson(steamIds),
            contentType = ContentType.Application.Json,
        )
    }

    get("/ISteamUser/GetFriendList/v0001/") {
        val steamId = call.request.queryParameters["steamid"].orEmpty()
        val (status, body) = FakeSteamApiData.getFriendListResponse(steamId)
        call.respondText(
            text = body,
            contentType = ContentType.Application.Json,
            status = HttpStatusCode.fromValue(status),
        )
    }

    get("/IPlayerService/GetOwnedGames/v1/") {
        val steamId = call.request.queryParameters["steamid"].orEmpty()
        call.respondText(
            text = FakeSteamApiData.getOwnedGamesJson(steamId),
            contentType = ContentType.Application.Json,
        )
    }
}

private suspend fun ApplicationCall.serveIndexHtml(
    staticDir: String,
    staticCache: StaticAssetCache,
    cacheControl: String,
) {
    response.header("Content-Security-Policy", HTML_CONTENT_SECURITY_POLICY)
    val asset = staticCache.getOrLoad(joinPath(staticDir, "index.html"))
    if (asset == null) {
        respondText(
            text = ErrorPageRenderer.render(HttpStatusCode.NotFound.value),
            contentType = ContentType.Text.Html,
            status = HttpStatusCode.NotFound,
        )
        return
    }
    response.header(HttpHeaders.CacheControl, cacheControl)
    respondBytes(
        bytes = asset.bytes,
        contentType = ContentType.Text.Html,
        status = HttpStatusCode.OK,
    )
}

internal fun isSpaRoute(rawPath: String): Boolean {
    if (rawPath == "/") return true
    val withoutLeading = rawPath.removePrefix("/")
    val trimmed = if (withoutLeading.endsWith('/')) withoutLeading.dropLast(1) else withoutLeading
    if (trimmed.isEmpty()) return true
    val segments = trimmed.split('/')
    if (segments.size > 2) return false
    return segments.all { segment -> segment.isNotEmpty() && !segment.contains('.') }
}

private fun sanitizeRelativePath(rawPath: String): String? {
    val trimmed = rawPath.removePrefix("/")
    if (trimmed.isEmpty()) return ""
    if (trimmed.contains('\\') || trimmed.contains('%') || trimmed.any { it < ' ' || it.code == 127 }) {
        return null
    }
    val segments = trimmed.split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
        return null
    }
    return trimmed
}

internal fun joinPath(dir: String, relative: String): String {
    val cleanDir = dir.trimEnd('/', '\\')
    val cleanRel = relative.trimStart('/', '\\')
    return "$cleanDir/$cleanRel"
}

private fun contentTypeForFile(path: String): ContentType {
    val ext = path.substringAfterLast('.', "").lowercase()
    return when (ext) {
        "html", "htm" -> ContentType.Text.Html
        "js", "mjs" -> ContentType.Application.JavaScript
        "css" -> ContentType.Text.CSS
        "svg" -> ContentType.Image.SVG
        "png" -> ContentType.Image.PNG
        "jpg", "jpeg" -> ContentType.Image.JPEG
        "ico" -> ContentType.Image.XIcon
        "json", "map" -> ContentType.Application.Json
        "woff2" -> ContentType("font", "woff2")
        "txt" -> ContentType.Text.Plain
        else -> ContentType.Application.OctetStream
    }
}
