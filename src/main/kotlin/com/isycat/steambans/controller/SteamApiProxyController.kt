package com.isycat.steambans.controller

import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import org.springframework.web.client.RestTemplate
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.HttpServerErrorException
import org.springframework.web.util.UriComponentsBuilder

@RestController
@RequestMapping("/steamapi")
class SteamApiProxyController(
    @Value("\${steam.api.key}") private val steamApiKey: String
) {
    private val restTemplate = RestTemplate()
    private val steamApiBase = "https://api.steampowered.com"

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
            val response = restTemplate.getForEntity(url, String::class.java)
            ResponseEntity
                .status(response.statusCode)
                .headers(response.headers)
                .body(response.body)
        } catch (e: HttpClientErrorException) {
            ResponseEntity
                .status(e.statusCode)
                .body(e.responseBodyAsString)
        } catch (e: HttpServerErrorException) {
            ResponseEntity
                .status(e.statusCode)
                .body(e.responseBodyAsString)
        } catch (e: Exception) {
            ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body("Error proxying request: ${e.message}")
        }
    }
}
