package com.isycat.steambans.service

import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.retry.annotation.Backoff
import org.springframework.retry.annotation.Retryable
import org.springframework.stereotype.Service
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestTemplate

@Service
class SteamApiService {
    private val logger = LoggerFactory.getLogger(SteamApiService::class.java)
    private val restTemplate = RestTemplate()

    /**
     * Calls Steam API with automatic retry on 429 (rate limit) errors.
     * Uses exponential backoff starting at 1 second, doubling each retry, up to 3 attempts.
     * This handles rate limiting transparently for the frontend.
     */
    @Retryable(
        retryFor = [RateLimitException::class],
        maxAttempts = 3,
        backoff = Backoff(delay = 1000, multiplier = 2.0, maxDelay = 8000)
    )
    fun callSteamApi(url: String): ResponseEntity<String> {
        try {
            val response = restTemplate.getForEntity(url, String::class.java)
            return ResponseEntity
                .status(response.statusCode)
                .headers(response.headers)
                .body(response.body)
        } catch (e: HttpClientErrorException) {
            if (e.statusCode == HttpStatus.TOO_MANY_REQUESTS) {
                logger.warn("Rate limited by Steam API (429), will retry with backoff")
                throw RateLimitException("Steam API rate limit exceeded", e)
            }
            // For other client errors (including 401), pass through immediately
            throw e
        }
    }

    /**
     * Exception to trigger retry logic for rate limiting.
     */
    class RateLimitException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
}
