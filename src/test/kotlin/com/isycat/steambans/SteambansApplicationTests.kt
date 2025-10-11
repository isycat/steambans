package com.isycat.steambans

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.test.context.TestPropertySource
import kotlin.test.assertTrue

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = ["steam.api.key=test-key", "spring.profiles.active=prod"])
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
    fun faviconLinksArePresent() {
        val response = restTemplate.getForEntity("/", String::class.java)
        assertTrue(response.statusCode.is2xxSuccessful)
        assertTrue(response.body?.contains("favicon.svg") ?: false)
        assertTrue(response.body?.contains("favicon.ico") ?: false)
    }
}
