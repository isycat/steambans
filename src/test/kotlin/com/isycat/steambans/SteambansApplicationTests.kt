package com.isycat.steambans

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.test.context.TestPropertySource
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = ["steam.api.key=test-key"])
@org.springframework.test.context.ActiveProfiles("test")
class SteambansApplicationTests {

    @Autowired
    private lateinit var restTemplate: TestRestTemplate

    @Test
    fun contextLoads() {
        // Verify the application context loads successfully
    }

    @Test
    fun indexPageLoads() {
        val response = restTemplate.getForEntity("/", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
    }

    @Test
    fun deepLinkToSteamIdLoads() {
        val response = restTemplate.getForEntity("/76561198000000000", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
        // Verify the page loads with the root div for React
        assertTrue(response.body?.contains("id=\"root\"") ?: false)
    }

    @Test
    fun deepLinkToVanityNameLoads() {
        val response = restTemplate.getForEntity("/gabelogannewell", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
        // Verify the page loads with the root div for React
        assertTrue(response.body?.contains("id=\"root\"") ?: false)
    }

    @Test
    fun deepLinkToSteamVanityUrlFormatLoads() {
        val response = restTemplate.getForEntity("/id/gabelogannewell", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
        assertTrue(response.body?.contains("id=\"root\"") ?: false)
    }

    @Test
    fun deepLinkToSteamVanityUrlFormatWithTrailingSlashLoads() {
        val response = restTemplate.getForEntity("/id/gabelogannewell/", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
        assertTrue(response.body?.contains("id=\"root\"") ?: false)
    }

    @Test
    fun deepLinkToSteamProfilesUrlFormatLoads() {
        val response = restTemplate.getForEntity("/profiles/76561197960287930", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
        assertTrue(response.body?.contains("id=\"root\"") ?: false)
    }

    @Test
    fun deepLinkToSteamProfilesUrlFormatWithTrailingSlashLoads() {
        val response = restTemplate.getForEntity("/profiles/76561197960287930/", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Steam VAC & Friends Checker") ?: false)
        assertTrue(response.body?.contains("id=\"root\"") ?: false)
    }

    @Test
    fun faviconLinksArePresent() {
        val response = restTemplate.getForEntity("/", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("favicon.svg") ?: false)
        assertTrue(response.body?.contains("favicon.ico") ?: false)
    }

    @Test
    fun mockSteamApiResolveVanityUrl() {
        val response = restTemplate.getForEntity(
            "/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell",
            String::class.java
        )
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("76561197960287930") ?: false)
        assertTrue(response.body?.contains("\"success\": 1") ?: false)
    }

    @Test
    fun mockSteamApiGetPlayerSummary() {
        val response = restTemplate.getForEntity(
            "/steamapi/ISteamUser/GetPlayerSummaries/v0002/?steamids=76561197960287930",
            String::class.java
        )
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("Gabe Newell") ?: false)
        assertTrue(response.body?.contains("76561197960287930") ?: false)
    }

    @Test
    fun mockSteamApiGetPlayerAliases() {
        val response = restTemplate.getForEntity(
            "/steamapi/ISteamUser/GetPlayerAliases/v1/?steamid=76561197960287930",
            String::class.java
        )
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("The Gabester") ?: false)
        assertTrue(response.body?.contains("aliases") ?: false)
    }

    @Test
    fun mockSteamApiGetPlayerBans() {
        val response = restTemplate.getForEntity(
            "/steamapi/ISteamUser/GetPlayerBans/v1/?steamids=76561197960287930",
            String::class.java
        )
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("76561197960287930") ?: false)
        assertTrue(response.body?.contains("VACBanned") ?: false)
    }

    @Test
    fun mockSteamApiGetFriendsList() {
        val response = restTemplate.getForEntity(
            "/steamapi/ISteamUser/GetFriendList/v0001/?steamid=76561197960287930&relationship=friend",
            String::class.java
        )
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("friendslist") ?: false)
        // Should have 5 mock friends
        assertTrue(response.body?.contains("76561197960265729") ?: false)
    }

    @Test
    fun indexHtmlIsNotCached() {
        val response = restTemplate.getForEntity("/index.html", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        val cacheControl = response.headers.cacheControl ?: ""
        // WebConfig sets no-store for direct index.html access
        assertTrue(cacheControl.contains("no-store"), "Cache-Control header should contain 'no-store', but was: '$cacheControl'")
    }

    @Test
    fun forwardedPathsAreNotCached() {
        val response = restTemplate.getForEntity("/", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        val cacheControl = response.headers.cacheControl ?: ""
        // IndexController sets no-cache, no-store, must-revalidate for forwarded paths
        assertTrue(cacheControl.contains("no-cache") || cacheControl.contains("no-store"), 
            "Cache-Control header should prevent caching, but was: '$cacheControl'")
    }

    @Test
    fun deepLinksAreNotCached() {
        val response = restTemplate.getForEntity("/gabelogannewell", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        val cacheControl = response.headers.cacheControl ?: ""
        // IndexController sets no-cache, no-store, must-revalidate for forwarded paths
        assertTrue(cacheControl.contains("no-cache") || cacheControl.contains("no-store"),
            "Cache-Control header should prevent caching, but was: '$cacheControl'")
    }

    @Test
    fun errorPageReturns404StatusForNonExistentResource() {
        val response = restTemplate.getForEntity("/nonexistent.png", String::class.java)
        assertEquals(404, response.statusCode.value())
    }

    @Test
    fun errorPageContainsCustomErrorContent() {
        val response = restTemplate.getForEntity("/nonexistent.png", String::class.java)
        assertEquals(404, response.statusCode.value())
        val body = response.body ?: ""
        // Check that the custom error page is returned, not the whitelabel
        assertTrue(body.contains("404"), "Error page should contain status code")
        assertTrue(body.contains("Page Not Found") || body.contains("page you're looking for"), 
            "Error page should contain user-friendly error message")
        // Should not contain whitelabel error page text
        assertFalse(body.contains("Whitelabel Error Page"), 
            "Should not display whitelabel error page")
    }

    @Test
    fun errorPageHasHomeLink() {
        val response = restTemplate.getForEntity("/nonexistent.png", String::class.java)
        assertEquals(404, response.statusCode.value())
        val body = response.body ?: ""
        assertTrue(body.contains("Go to Home") || body.contains("href=\"/\""), 
            "Error page should have a link back to home")
    }
}
