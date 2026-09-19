package com.isycat.steambans.controller

import com.fasterxml.jackson.annotation.JsonIgnoreProperties
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.isycat.steambans.service.SteamApiService
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.util.UriComponentsBuilder

@RestController
@RequestMapping("/steamapi")
@org.springframework.context.annotation.Profile("!test & !mock")
class SteamApiProxyController(
    @Value("\${steam.api.key}") private val steamApiKey: String,
    private val steamApiService: SteamApiService
) {
    private val logger = LoggerFactory.getLogger(SteamApiProxyController::class.java)
    private val objectMapper = jacksonObjectMapper()

    private val steamApiBase = "https://api.steampowered.com"
    private val steamCommunityBase = "https://steamcommunity.com/profiles"

    @JsonIgnoreProperties(ignoreUnknown = true)
    data class SteamAliasEntry(
        val newname: String? = null,
    )

    @GetMapping("/**")
    fun proxyGet(
        @RequestParam params: Map<String, String>,
        @RequestAttribute("org.springframework.web.servlet.HandlerMapping.pathWithinHandlerMapping") fullPath: String
    ): ResponseEntity<String> {
        // Extract the path after /steamapi
        val apiPath = fullPath.removePrefix("/steamapi")

        // Build the Steam API URL with the API key and all query parameters
        val uriBuilder = UriComponentsBuilder.fromHttpUrl("$steamApiBase$apiPath")
            .queryParam("key", steamApiKey)

        params.forEach { (key, value) ->
            uriBuilder.queryParam(key, value)
        }

        val url = uriBuilder.toUriString()

        return try {
            // Use service with automatic retry on 429
            steamApiService.callSteamApi(url)
        } catch (e: HttpClientErrorException) {
            ResponseEntity
                .status(e.statusCode)
                .body(e.responseBodyAsString)
        } catch (e: HttpServerErrorException) {
            logger.error("Internal error ${e.statusCode}", e)
            ResponseEntity
                .status(e.statusCode)
                .body(e.responseBodyAsString)
        } catch (e: org.springframework.web.client.ResourceAccessException) {
            logger.error("Failed to connect to Steam API", e)
            ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)
                .body("{\"error\": \"Unable to reach Steam API. The service may be down or experiencing issues.\"}")
        } catch (e: Exception) {
            logger.error("Unknown internal error ${HttpStatus.INTERNAL_SERVER_ERROR}", e)
            ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Error proxying request: ${e.message}")
        }
    }

    @GetMapping("/ISteamUser/GetPlayerAliases/v1/")
    fun getPlayerAliases(@RequestParam steamid: String): ResponseEntity<String> {
        val url = "$steamCommunityBase/$steamid/ajaxaliases"

        return try {
            val response = steamApiService.callSteamApi(url)
            val aliases = objectMapper.readValue<List<SteamAliasEntry>>(response.body ?: "[]")
                .mapNotNull { it.newname?.trim()?.takeIf(String::isNotEmpty) }
                .distinct()

            ResponseEntity.ok(
                objectMapper.writeValueAsString(
                    mapOf("response" to mapOf("aliases" to aliases)),
                ),
            )
        } catch (e: HttpClientErrorException) {
            ResponseEntity
                .status(e.statusCode)
                .body(e.responseBodyAsString)
        } catch (e: HttpServerErrorException) {
            logger.error("Internal error ${e.statusCode}", e)
            ResponseEntity
                .status(e.statusCode)
                .body(e.responseBodyAsString)
        } catch (e: org.springframework.web.client.ResourceAccessException) {
            logger.error("Failed to connect to Steam Community", e)
            ResponseEntity
                .status(HttpStatus.BAD_GATEWAY)
                .body("{\"error\": \"Unable to reach Steam Community. The service may be down or experiencing issues.\"}")
        } catch (e: Exception) {
            logger.error("Unknown internal error ${HttpStatus.INTERNAL_SERVER_ERROR}", e)
            ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Error proxying request: ${e.message}")
        }
    }
}
