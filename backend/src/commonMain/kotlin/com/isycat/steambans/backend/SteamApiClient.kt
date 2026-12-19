package com.isycat.steambans.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlin.math.min

sealed class UpstreamResult {
    data class HttpResult(
        val status: HttpStatusCode,
        val body: String,
        val contentType: ContentType?,
    ) : UpstreamResult()

    data class NetworkError(val message: String) : UpstreamResult()
}

class SteamApiClient(
    private val httpClient: HttpClient,
    private val maxAttempts: Int = 3,
    private val baseDelayMs: Long = 1000L,
    private val maxDelayMs: Long = 8000L,
) {
    /**
     * Calls Steam API / Steam Community with automatic exponential backoff retry on HTTP 429.
     */
    suspend fun getWithRetry(url: String): UpstreamResult {
        var attempt = 0
        var lastResult: UpstreamResult.HttpResult? = null

        while (attempt < maxAttempts) {
            attempt++
            val response = try {
                httpClient.get(url)
            } catch (e: Throwable) {
                return UpstreamResult.NetworkError(e.message ?: "Connection failed")
            }

            val body = try {
                response.bodyAsText()
            } catch (e: Throwable) {
                return UpstreamResult.NetworkError(e.message ?: "Failed reading upstream response")
            }

            val result = UpstreamResult.HttpResult(
                status = response.status,
                body = body,
                contentType = response.contentType(),
            )

            if (response.status != HttpStatusCode.TooManyRequests) {
                return result
            }

            lastResult = result
            if (attempt < maxAttempts) {
                val backoff = min(baseDelayMs * (1L shl (attempt - 1)), maxDelayMs)
                if (backoff > 0L) {
                    delay(backoff)
                }
            }
        }

        return lastResult ?: UpstreamResult.NetworkError("Upstream request failed after $maxAttempts attempts")
    }
}
