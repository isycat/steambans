package com.isycat.steambans.backend

data class BackendConfig(
    val host: String = "0.0.0.0",
    val port: Int = 8080,
    val steamApiKey: String = "",
    val steamApiBaseUrl: String = "https://api.steampowered.com",
    val steamCommunityBaseUrl: String = "https://steamcommunity.com/profiles",
    val staticDir: String = "static",
    val mockSteamApi: Boolean = false,
    val retryBaseDelayMs: Long = 1000L,
    val maxRetryAttempts: Int = 3,
    val upstreamCacheTtlMs: Long = 300_000L,
    val aliasesCacheTtlMs: Long = 1_800_000L,
    val rateLimitBurst: Int = 180,
    val rateLimitRps: Double = 20.0,
) {
    companion object {
        fun fromEnv(): BackendConfig = BackendConfig(
            host = getEnv("HOST")?.takeIf { it.isNotBlank() } ?: "0.0.0.0",
            port = getEnv("PORT")?.toIntOrNull() ?: 8080,
            steamApiKey = getEnv("STEAM_API_KEY") ?: "",
            steamApiBaseUrl = (getEnv("STEAM_API_BASE_URL")?.takeIf { it.isNotBlank() }
                ?: "https://api.steampowered.com").trimEnd('/'),
            steamCommunityBaseUrl = (getEnv("STEAM_COMMUNITY_BASE_URL")?.takeIf { it.isNotBlank() }
                ?: "https://steamcommunity.com/profiles").trimEnd('/'),
            staticDir = getEnv("STATIC_DIR")?.takeIf { it.isNotBlank() } ?: "static",
            mockSteamApi = getEnv("MOCK_STEAM_API").equals("true", ignoreCase = true) ||
                getEnv("SPRING_PROFILES_ACTIVE")?.split(",")
                    ?.any { it.trim().equals("mock", ignoreCase = true) } == true,
            retryBaseDelayMs = getEnv("RETRY_BASE_DELAY_MS")?.toLongOrNull() ?: 1000L,
            maxRetryAttempts = getEnv("MAX_RETRY_ATTEMPTS")?.toIntOrNull() ?: 3,
            upstreamCacheTtlMs = getEnv("UPSTREAM_CACHE_TTL_MS")?.toLongOrNull() ?: 300_000L,
            aliasesCacheTtlMs = getEnv("ALIASES_CACHE_TTL_MS")?.toLongOrNull() ?: 1_800_000L,
            rateLimitBurst = getEnv("RATE_LIMIT_BURST")?.toIntOrNull() ?: 180,
            rateLimitRps = getEnv("RATE_LIMIT_RPS")?.toDoubleOrNull() ?: 20.0,
        )
    }
}
