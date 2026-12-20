package com.isycat.steambans.backend

import com.isycat.steambans.shared.mock.FakeSteamApiData
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.cio.CIO
import io.ktor.server.cio.CIOApplicationEngine
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.path
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.delay

data class RecordedUpstreamRequest(
    val path: String,
    val queryParams: Map<String, List<String>>,
)

/**
 * Real HTTP server pretending to be both `api.steampowered.com` and `steamcommunity.com`.
 * Used for black-box testing the native Steambans backend over real HTTP without any real Steam API key.
 */
class FakeSteamApiServer {
    val recordedRequests: MutableList<RecordedUpstreamRequest> = mutableListOf()
    var remaining429Failures: Int = 0
    var forceStatusOnNextRequest: HttpStatusCode? = null
    var artificialDelayMs: Long = 0L

    fun reset() {
        recordedRequests.clear()
        remaining429Failures = 0
        forceStatusOnNextRequest = null
        artificialDelayMs = 0L
    }

    fun installRoutes(application: Application) {
        application.routing {
            get("/ISteamUser/ResolveVanityURL/v0001/") {
                if (handleFaultInjectionAndRecord(call)) return@get
                val vanity = call.request.queryParameters["vanityurl"].orEmpty()
                call.respondText(
                    text = FakeSteamApiData.resolveVanityUrlJson(vanity),
                    contentType = ContentType.Application.Json,
                )
            }

            get("/ISteamUser/GetPlayerSummaries/v0002/") {
                if (handleFaultInjectionAndRecord(call)) return@get
                val steamIds = call.request.queryParameters["steamids"].orEmpty()
                call.respondText(
                    text = FakeSteamApiData.getPlayerSummariesJson(steamIds),
                    contentType = ContentType.Application.Json,
                )
            }

            get("/ISteamUser/GetPlayerBans/v1/") {
                if (handleFaultInjectionAndRecord(call)) return@get
                val steamIds = call.request.queryParameters["steamids"].orEmpty()
                call.respondText(
                    text = FakeSteamApiData.getPlayerBansJson(steamIds),
                    contentType = ContentType.Application.Json,
                )
            }

            get("/ISteamUser/GetFriendList/v0001/") {
                if (handleFaultInjectionAndRecord(call)) return@get
                val steamId = call.request.queryParameters["steamid"].orEmpty()
                val (status, body) = FakeSteamApiData.getFriendListResponse(steamId)
                call.respondText(
                    text = body,
                    contentType = ContentType.Application.Json,
                    status = HttpStatusCode.fromValue(status),
                )
            }

            get("/IPlayerService/GetOwnedGames/v1/") {
                if (handleFaultInjectionAndRecord(call)) return@get
                val steamId = call.request.queryParameters["steamid"].orEmpty()
                call.respondText(
                    text = FakeSteamApiData.getOwnedGamesJson(steamId),
                    contentType = ContentType.Application.Json,
                )
            }

            // Steam Community raw aliases endpoint: /profiles/{steamid}/ajaxaliases
            get("/profiles/{steamid}/ajaxaliases") {
                if (handleFaultInjectionAndRecord(call)) return@get
                val steamId = call.parameters["steamid"].orEmpty()
                call.respondText(
                    text = FakeSteamApiData.getSteamCommunityAjaxAliasesJson(steamId),
                    contentType = ContentType.Application.Json,
                )
            }
        }
    }

    private suspend fun handleFaultInjectionAndRecord(call: io.ktor.server.application.ApplicationCall): Boolean {
        val paramsMap = mutableMapOf<String, List<String>>()
        call.request.queryParameters.forEach { k, v -> paramsMap[k] = v }
        recordedRequests.add(
            RecordedUpstreamRequest(
                path = call.request.path(),
                queryParams = paramsMap,
            ),
        )

        if (artificialDelayMs > 0L) {
            delay(artificialDelayMs)
        }

        val forced = forceStatusOnNextRequest
        if (forced != null) {
            forceStatusOnNextRequest = null
            call.respondText(
                text = """{"error":"Injected error ${forced.value}"}""",
                contentType = ContentType.Application.Json,
                status = forced,
            )
            return true
        }

        if (remaining429Failures > 0) {
            remaining429Failures--
            call.respondText(
                text = """{"error":"Rate limit exceeded"}""",
                contentType = ContentType.Application.Json,
                status = HttpStatusCode.TooManyRequests,
            )
            return true
        }

        return false
    }

    fun start(port: Int = 0, host: String = "127.0.0.1"): EmbeddedServer<CIOApplicationEngine, CIOApplicationEngine.Configuration> {
        val server = embeddedServer(CIO, port = port, host = host) {
            installRoutes(this)
        }
        server.start(wait = false)
        return server
    }
}
