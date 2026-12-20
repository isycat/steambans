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
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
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

    install(StatusPages) {
        status(HttpStatusCode.NotFound, HttpStatusCode.Forbidden, HttpStatusCode.InternalServerError) { call, status ->
            if (!call.request.path().startsWith("/steamapi")) {
                call.respondText(
                    text = ErrorPageRenderer.render(status.value),
                    contentType = ContentType.Text.Html,
                    status = status,
                )
            }
        }
        exception<Throwable> { call, cause ->
            if (call.request.path().startsWith("/steamapi")) {
                call.respondText(
                    text = "Error proxying request: ${cause.message}",
                    contentType = ContentType.Text.Plain,
                    status = HttpStatusCode.InternalServerError,
                )
            } else {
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
                mountProxySteamApiRoutes(config, steamApiClient, upstreamCache)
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
                        sanitized.endsWith(".css") || sanitized == "steambans-frontend.js" -> "no-cache, must-revalidate"
                        else -> "public, max-age=86400"
                    }
                    call.response.header(HttpHeaders.CacheControl, cacheHeader)
                    call.response.header(HttpHeaders.ETag, asset.etag)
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
) {
    get("/ISteamUser/GetPlayerAliases/v1/") {
        val steamId = call.request.queryParameters["steamid"]?.trim().orEmpty()
        if (steamId.isEmpty() || steamId.length > 20 || !steamId.all { it in '0'..'9' }) {
            call.respondText(
                text = """{"error":"Invalid or missing required parameter: steamid"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.BadRequest,
            )
            return@get
        }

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
                        } catch (e: Throwable) {
                            UpstreamResult.HttpResult(
                                status = HttpStatusCode.InternalServerError,
                                body = "Error proxying request: ${e.message}",
                                contentType = ContentType.Text.Plain,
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
                call.respondText(
                    text = """{"error": "Unable to reach Steam Community. The service may be down or experiencing issues."}""",
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.BadGateway,
                )
            }
            is UpstreamResult.HttpResult -> {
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
            call.respondText(
                text = """{"error":"Not found"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.NotFound,
            )
            return@get
        }

        val sortedParams = mutableListOf<Pair<String, String>>()
        val targetUrl = URLBuilder().apply {
            takeFrom("${config.steamApiBaseUrl}$apiPath")
            parameters.append("key", config.steamApiKey)
            call.request.queryParameters.forEach { name, values ->
                if (!name.equals("key", ignoreCase = true)) {
                    values.forEach { value ->
                        parameters.append(name, value)
                        sortedParams.add(name to value)
                    }
                }
            }
        }.buildString()

        sortedParams.sortWith(compareBy<Pair<String, String>> { it.first }.thenBy { it.second })
        val cacheKey = buildString {
            append(normalizedApiPath)
            append('?')
            sortedParams.forEachIndexed { idx, (k, v) ->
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
                call.respondText(
                    text = """{"error": "Unable to reach Steam API. The service may be down or experiencing issues."}""",
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.BadGateway,
                )
            }
            is UpstreamResult.HttpResult -> {
                call.respondText(
                    text = result.body,
                    contentType = result.contentType ?: ContentType.Application.Json,
                    status = result.status,
                )
            }
        }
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
    if (trimmed.contains("..") || trimmed.contains('\\') || trimmed.contains('\u0000')) {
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
