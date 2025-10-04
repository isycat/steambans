package com.isycat.steambans

import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.web.client.TestRestTemplate
import org.springframework.test.context.TestPropertySource
import kotlin.test.assertTrue

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = ["steam.api.key=test-key"])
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
}
