package com.isycat.steambans.backend

import com.isycat.steambans.shared.mock.FakeSteamApiData
import com.isycat.steambans.shared.model.AliasesResponse
import com.isycat.steambans.shared.model.SteamJson
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer
import io.ktor.util.date.getTimeMillis
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * End-to-end black-box tests running the real Kotlin/Native Ktor CIO backend server
 * over real TCP loopback against a real Fake Steam API HTTP server.
 */
class BlackBoxBackendTests {

    private fun prepareTestStaticDir(): String {
        val dir = "${getTempDir().trimEnd('/', '\\')}/steambans-blackbox-${getTimeMillis()}"
        makeDirs(dir)
        val indexHtml = """
            <!DOCTYPE html>
            <html lang="en" class="dark">
            <head>
                <meta charset="UTF-8"/>
                <title>Steam VAC & Friends Checker</title>
                <link rel="icon" type="image/svg+xml" href="/favicon.svg">
                <link rel="icon" type="image/x-icon" href="/favicon.ico">
            </head>
            <body>
                <div id="root"></div>
                <script src="/steambans-frontend.js"></script>
            </body>
            </html>
        """.trimIndent()
        writeFileBytes(joinPath(dir, "index.html"), indexHtml.encodeToByteArray())
        writeFileBytes(joinPath(dir, "favicon.svg"), "<svg xmlns=\"http://www.w3.org/2000/svg\"/>".encodeToByteArray())
        writeFileBytes(joinPath(dir, "favicon.ico"), byteArrayOf(0, 0, 1, 0))
        writeFileBytes(joinPath(dir, "material3.css"), "body { color: #fff; }".encodeToByteArray())
        makeDirs(joinPath(dir, "fonts"))
        return dir
    }

    private fun withBlackBoxServers(
        mockMode: Boolean = false,
        steamApiKey: String = "blackbox-secret-key",
        unreachableUpstream: Boolean = false,
        rateLimitBurst: Int = 180,
        rateLimitRps: Double = 20.0,
        block: suspend (backendBaseUrl: String, fakeSteam: FakeSteamApiServer, client: io.ktor.client.HttpClient) -> Unit,
    ) = runBlocking {
        val staticDir = prepareTestStaticDir()
        val fakeSteam = FakeSteamApiServer()
        val fakeServer = fakeSteam.start(port = 0, host = "127.0.0.1")
        val fakePort = fakeServer.engine.resolvedConnectors().first().port

        val upstreamHttpClient = createUpstreamHttpClient()
        val testHttpClient = createUpstreamHttpClient()

        val backendConfig = BackendConfig(
            host = "127.0.0.1",
            port = 0,
            steamApiKey = steamApiKey,
            steamApiBaseUrl = if (unreachableUpstream) "http://127.0.0.1:1" else "http://127.0.0.1:$fakePort",
            steamCommunityBaseUrl = if (unreachableUpstream) "http://127.0.0.1:1/profiles" else "http://127.0.0.1:$fakePort/profiles",
            staticDir = staticDir,
            mockSteamApi = mockMode,
            retryBaseDelayMs = 10L,
            maxRetryAttempts = 3,
            rateLimitBurst = rateLimitBurst,
            rateLimitRps = rateLimitRps,
        )

        val backendServer = embeddedServer(CIO, port = 0, host = "127.0.0.1") {
            steambansModule(backendConfig, upstreamHttpClient)
        }
        backendServer.start(wait = false)
        val backendPort = backendServer.engine.resolvedConnectors().first().port

        try {
            block("http://127.0.0.1:$backendPort", fakeSteam, testHttpClient)
        } finally {
            backendServer.stop(50, 200)
            fakeServer.stop(50, 200)
            testHttpClient.close()
            upstreamHttpClient.close()
        }
    }

    @Test
    fun proxiesAllSteamEndpointsAndInjectsApiKey() = withBlackBoxServers { baseUrl, fakeSteam, client ->
        // 1. ResolveVanityURL
        val vanityRes = client.get("$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell")
        assertEquals(HttpStatusCode.OK, vanityRes.status)
        val vanityBody = vanityRes.bodyAsText()
        assertTrue(vanityBody.contains(FakeSteamApiData.TEST_STEAM_ID))
        assertTrue(vanityBody.contains("\"success\": 1"))
        assertEquals("blackbox-secret-key", fakeSteam.recordedRequests.last().queryParams["key"]?.firstOrNull())

        // 2. GetPlayerSummaries
        val summaryRes = client.get(
            "$baseUrl/steamapi/ISteamUser/GetPlayerSummaries/v0002/?steamids=${FakeSteamApiData.TEST_STEAM_ID}",
        )
        assertEquals(HttpStatusCode.OK, summaryRes.status)
        assertTrue(summaryRes.bodyAsText().contains("Gabe Newell"))

        // 3. GetPlayerBans
        val bansRes = client.get(
            "$baseUrl/steamapi/ISteamUser/GetPlayerBans/v1/?steamids=${FakeSteamApiData.TEST_STEAM_ID}",
        )
        assertEquals(HttpStatusCode.OK, bansRes.status)
        assertTrue(bansRes.bodyAsText().contains("VACBanned"))

        // 4. GetFriendList (public + private 401)
        val friendsRes = client.get(
            "$baseUrl/steamapi/ISteamUser/GetFriendList/v0001/?steamid=${FakeSteamApiData.TEST_STEAM_ID}&relationship=friend",
        )
        assertEquals(HttpStatusCode.OK, friendsRes.status)
        assertTrue(friendsRes.bodyAsText().contains("76561197960265729"))

        val privateFriendsRes = client.get(
            "$baseUrl/steamapi/ISteamUser/GetFriendList/v0001/?steamid=76561199999999999&relationship=friend",
        )
        assertEquals(HttpStatusCode.Unauthorized, privateFriendsRes.status)

        // 5. GetOwnedGames (preserving appids_filter[0]=730)
        val gamesRes = client.get(
            "$baseUrl/steamapi/IPlayerService/GetOwnedGames/v1/?steamid=${FakeSteamApiData.TEST_STEAM_ID}&appids_filter%5B0%5D=730&include_played_free_games=1",
        )
        assertEquals(HttpStatusCode.OK, gamesRes.status)
        assertTrue(gamesRes.bodyAsText().contains("74040"))
        val gamesReq = fakeSteam.recordedRequests.last()
        assertEquals("730", gamesReq.queryParams["appids_filter[0]"]?.firstOrNull())
        assertEquals("blackbox-secret-key", gamesReq.queryParams["key"]?.firstOrNull())

        // 6. GetPlayerAliases (parses Steam Community ajaxaliases with unknown timechanged field & deduplicates)
        val aliasesRes = client.get(
            "$baseUrl/steamapi/ISteamUser/GetPlayerAliases/v1/?steamid=${FakeSteamApiData.TEST_STEAM_ID}",
        )
        assertEquals(HttpStatusCode.OK, aliasesRes.status)
        val parsedAliases = SteamJson.decodeFromString<AliasesResponse>(aliasesRes.bodyAsText())
        assertEquals(listOf("The Gabester", "gaben-dev", "gaben_old"), parsedAliases.response.aliases)
    }

    @Test
    fun retriesOnRateLimit429AndSucceedsOnThirdAttempt() = withBlackBoxServers { baseUrl, fakeSteam, client ->
        fakeSteam.remaining429Failures = 2

        val response = client.get("$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell")
        assertEquals(HttpStatusCode.OK, response.status)
        assertTrue(response.bodyAsText().contains(FakeSteamApiData.TEST_STEAM_ID))
        assertEquals(3, fakeSteam.recordedRequests.size, "Expected 3 attempts (2 rate limits + 1 success)")
    }

    @Test
    fun returns502WhenSteamApiIsUnreachable() = withBlackBoxServers(unreachableUpstream = true) { baseUrl, _, client ->
        val response = client.get("$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell")
        assertEquals(HttpStatusCode.BadGateway, response.status)
        assertTrue(response.bodyAsText().contains("Unable to reach Steam API"))

        val aliasesRes = client.get(
            "$baseUrl/steamapi/ISteamUser/GetPlayerAliases/v1/?steamid=${FakeSteamApiData.TEST_STEAM_ID}",
        )
        assertEquals(HttpStatusCode.BadGateway, aliasesRes.status)
        assertTrue(aliasesRes.bodyAsText().contains("Unable to reach Steam Community"))
    }

    @Test
    fun servesSpaRoutesWithNoCacheAndStaticAssetsAnd404ErrorPage() = withBlackBoxServers { baseUrl, _, client ->
        val spaPaths = listOf(
            "/",
            "/76561198000000000",
            "/gabelogannewell",
            "/id/gabelogannewell",
            "/id/gabelogannewell/",
            "/profiles/76561197960287930",
            "/profiles/76561197960287930/",
            "/network/76561197960287930",
        )
        for (path in spaPaths) {
            val res = client.get("$baseUrl$path")
            assertEquals(HttpStatusCode.OK, res.status, "Expected 200 for $path")
            val body = res.bodyAsText()
            assertTrue(body.contains("Steam VAC & Friends Checker"), "Missing title for $path")
            assertTrue(body.contains("id=\"root\""), "Missing root div for $path")
            val cacheControl = res.headers[HttpHeaders.CacheControl] ?: ""
            assertTrue(
                cacheControl.contains("no-cache") || cacheControl.contains("no-store"),
                "Expected no-cache/no-store for $path, got '$cacheControl'",
            )
        }

        // Direct /index.html must be no-store
        val indexRes = client.get("$baseUrl/index.html")
        assertEquals(HttpStatusCode.OK, indexRes.status)
        assertTrue((indexRes.headers[HttpHeaders.CacheControl] ?: "").contains("no-store"))

        // Static favicon assets
        val favSvg = client.get("$baseUrl/favicon.svg")
        assertEquals(HttpStatusCode.OK, favSvg.status)
        assertTrue(favSvg.bodyAsText().contains("<svg"))

        val favIco = client.get("$baseUrl/favicon.ico")
        assertEquals(HttpStatusCode.OK, favIco.status)

        // Custom 404 HTML error page for nonexistent static asset
        val missingRes = client.get("$baseUrl/nonexistent.png")
        assertEquals(HttpStatusCode.NotFound, missingRes.status)
        val missingBody = missingRes.bodyAsText()
        assertTrue(missingBody.contains("404"))
        assertTrue(missingBody.contains("Page Not Found"))
        assertTrue(missingBody.contains("Go to Home"))
        assertFalse(missingBody.contains("Whitelabel Error Page"))
    }

    @Test
    fun builtInMockModeWorksWithoutUpstreamCalls() = withBlackBoxServers(mockMode = true) { baseUrl, fakeSteam, client ->
        val vanityRes = client.get("$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell")
        assertEquals(HttpStatusCode.OK, vanityRes.status)
        assertTrue(vanityRes.bodyAsText().contains(FakeSteamApiData.TEST_STEAM_ID))
        assertEquals(0, fakeSteam.recordedRequests.size, "Mock mode should not hit upstream Steam API")
    }

    @Test
    fun cachesUpstreamResponsesAndCoalescesConcurrentRequests() = withBlackBoxServers { baseUrl, fakeSteam, client ->
        // 1. Subsequent identical requests hit the in-memory LRU cache without touching upstream
        val url = "$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell"
        val first = client.get(url)
        assertEquals(HttpStatusCode.OK, first.status)
        assertEquals(1, fakeSteam.recordedRequests.size)

        val second = client.get(url)
        assertEquals(HttpStatusCode.OK, second.status)
        assertEquals(first.bodyAsText(), second.bodyAsText())
        assertEquals(1, fakeSteam.recordedRequests.size, "Expected cached response without extra upstream call")

        // 2. Concurrent identical requests coalesce into a single upstream call (singleflight)
        fakeSteam.reset()
        fakeSteam.artificialDelayMs = 80L
        val summaryUrl = "$baseUrl/steamapi/ISteamUser/GetPlayerSummaries/v0002/?steamids=${FakeSteamApiData.TEST_STEAM_ID}"
        val concurrentResponses = coroutineScope {
            List(6) {
                async { client.get(summaryUrl) }
            }.awaitAll()
        }
        assertTrue(concurrentResponses.all { it.status == HttpStatusCode.OK })
        assertEquals(1, fakeSteam.recordedRequests.size, "Expected singleflight to coalesce 6 concurrent requests into 1")
    }

    @Test
    fun validatesProxyEndpointsAndAliasSteamIdAndServesEtag304() = withBlackBoxServers { baseUrl, fakeSteam, client ->
        // 1. Disallowed arbitrary Steam API endpoint must be rejected without forwarding API key
        val disallowed = client.get("$baseUrl/steamapi/ISteamUser/ArbitrarySecretEndpoint/v1/?foo=bar")
        assertEquals(HttpStatusCode.NotFound, disallowed.status)
        assertEquals(0, fakeSteam.recordedRequests.size)

        // 2. Invalid/path-traversal steamid on GetPlayerAliases must return 400 without hitting upstream
        val traversal = client.get("$baseUrl/steamapi/ISteamUser/GetPlayerAliases/v1/?steamid=../../etc/passwd")
        assertEquals(HttpStatusCode.BadRequest, traversal.status)
        assertEquals(0, fakeSteam.recordedRequests.size)

        // 3. Static asset returns strong ETag and honors If-None-Match -> 304 Not Modified
        val cssRes = client.get("$baseUrl/material3.css")
        assertEquals(HttpStatusCode.OK, cssRes.status)
        val etag = cssRes.headers[HttpHeaders.ETag]
        assertTrue(!etag.isNullOrBlank(), "Expected ETag header on static asset")

        val revalidated = client.get("$baseUrl/material3.css") {
            header(HttpHeaders.IfNoneMatch, etag!!)
        }
        assertEquals(HttpStatusCode.NotModified, revalidated.status)

        // 4. Requesting a static directory with a dotted path (non-SPA) safely returns 404 (never crashes)
        val dirRes = client.get("$baseUrl/fonts/nonexistent.woff2")
        assertEquals(HttpStatusCode.NotFound, dirRes.status)
    }

    @Test
    fun enforcesSecurityHeadersStrictCspAndQueryValidation() = withBlackBoxServers { baseUrl, fakeSteam, client ->
        // 1. Security headers + strict script-src 'self' CSP on HTML pages
        val homeRes = client.get("$baseUrl/")
        assertEquals(HttpStatusCode.OK, homeRes.status)
        assertEquals("nosniff", homeRes.headers["X-Content-Type-Options"])
        assertEquals("DENY", homeRes.headers["X-Frame-Options"])
        assertEquals("strict-origin-when-cross-origin", homeRes.headers["Referrer-Policy"])
        assertEquals("same-origin", homeRes.headers["Cross-Origin-Opener-Policy"])
        val csp = homeRes.headers["Content-Security-Policy"] ?: ""
        assertTrue(csp.contains("script-src 'self'"), "Expected strict script-src 'self' CSP, got: $csp")
        assertTrue(csp.contains("frame-ancestors 'none'"), "Expected frame-ancestors 'none' in CSP")

        // 2. Rejects invalid / oversized steamids batches and strips unknown cache-busting params
        val badBatch = client.get("$baseUrl/steamapi/ISteamUser/GetPlayerSummaries/v0002/?steamids=notanumber")
        assertEquals(HttpStatusCode.BadRequest, badBatch.status)
        assertEquals(0, fakeSteam.recordedRequests.size)

        val tooManyIds = (1..101).joinToString(",") { (76561197960265728L + it).toString() }
        val overLimit = client.get("$baseUrl/steamapi/ISteamUser/GetPlayerSummaries/v0002/?steamids=$tooManyIds")
        assertEquals(HttpStatusCode.BadRequest, overLimit.status)
        assertEquals(0, fakeSteam.recordedRequests.size)

        val badRel = client.get("$baseUrl/steamapi/ISteamUser/GetFriendList/v0001/?steamid=${FakeSteamApiData.TEST_STEAM_ID}&relationship=evil")
        assertEquals(HttpStatusCode.BadRequest, badRel.status)
        assertEquals(0, fakeSteam.recordedRequests.size)

        // 3. Unknown query parameters are stripped and do not bypass the response cache
        val r1 = client.get("$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell&cachebust=1")
        assertEquals(HttpStatusCode.OK, r1.status)
        assertEquals(1, fakeSteam.recordedRequests.size)
        assertFalse(fakeSteam.recordedRequests.last().queryParams.containsKey("cachebust"))

        val r2 = client.get("$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell&cachebust=2")
        assertEquals(HttpStatusCode.OK, r2.status)
        assertEquals(1, fakeSteam.recordedRequests.size, "Junk params must not bypass response cache")

        // 4. Canonicalized steamids order shares the same cache entry
        fakeSteam.reset()
        val idA = FakeSteamApiData.mockFriends[0]
        val idB = FakeSteamApiData.mockFriends[1]
        val b1 = client.get("$baseUrl/steamapi/ISteamUser/GetPlayerBans/v1/?steamids=$idB,$idA")
        assertEquals(HttpStatusCode.OK, b1.status)
        assertEquals(1, fakeSteam.recordedRequests.size)
        val b2 = client.get("$baseUrl/steamapi/ISteamUser/GetPlayerBans/v1/?steamids=$idA,$idB,$idA")
        assertEquals(HttpStatusCode.OK, b2.status)
        assertEquals(1, fakeSteam.recordedRequests.size, "Reordered/duplicate steamids should hit cache")

        // 5. Encoded traversal in static route never leaks files
        val encodedTraversal = client.get("$baseUrl/%2e%2e/index.html")
        assertEquals(HttpStatusCode.NotFound, encodedTraversal.status)
    }

    @Test
    fun rateLimitsPerClientIpWithoutXForwardedForSpoofBypass() = withBlackBoxServers(
        rateLimitBurst = 3,
        rateLimitRps = 0.001,
    ) { baseUrl, _, client ->
        val url = "$baseUrl/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell"
        // Client tries rotating the leftmost X-Forwarded-For while rightmost GFE IP stays the same
        for (i in 1..3) {
            val res = client.get(url) {
                header(HttpHeaders.XForwardedFor, "10.0.0.$i, 203.0.113.42")
            }
            assertEquals(HttpStatusCode.OK, res.status, "Request $i should be within burst")
        }
        val throttled = client.get(url) {
            header(HttpHeaders.XForwardedFor, "10.0.0.99, 203.0.113.42")
        }
        assertEquals(HttpStatusCode.TooManyRequests, throttled.status)
        assertTrue((throttled.headers[HttpHeaders.RetryAfter]?.toIntOrNull() ?: 0) >= 1)

        // Different rightmost client IP still has its own independent bucket
        val otherClient = client.get(url) {
            header(HttpHeaders.XForwardedFor, "198.51.100.7")
        }
        assertEquals(HttpStatusCode.OK, otherClient.status)
    }
}
