package com.isycat.steambans.backend

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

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
     * Calls Steam API / Steam Community with automatic exponential backoff retry on HTTP 429,
     * honoring numeric `Retry-After` headers (bounded by [maxDelayMs]) and adding jitter to
     * avoid synchronized retry bursts.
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
                val retryAfterSeconds = response.headers[HttpHeaders.RetryAfter]?.trim()?.toLongOrNull()
                val backoff = if (retryAfterSeconds != null && retryAfterSeconds > 0L) {
                    min(retryAfterSeconds * 1000L, maxDelayMs)
                } else {
                    val exp = min(baseDelayMs * (1L shl (attempt - 1)), maxDelayMs)
                    if (exp >= 50L) {
                        min(maxDelayMs, exp + Random.nextLong(0L, max(1L, exp / 4L)))
                    } else {
                        exp
                    }
                }
                if (backoff > 0L) {
                    delay(backoff)
                }
            }
        }

        return lastResult ?: UpstreamResult.NetworkError("Upstream request failed after $maxAttempts attempts")
    }
}
