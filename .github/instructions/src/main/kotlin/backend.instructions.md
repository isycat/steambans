# Backend Development Instructions

## Overview
Kotlin/Native Ktor 3 CIO HTTP server (`linuxX64` for Cloud Run with `ktor-client-curl`, `mingwX64` for Windows dev/tests with `ktor-client-winhttp`). Zero JVM, ~1–2ms startup time, minimal container footprint.

## Project Structure
```
backend/src/
├── commonMain/kotlin/com/isycat/steambans/backend/
│   ├── Main.kt                  # Entry point (server mode + `--fake-steam-api` mode)
│   ├── BackendConfig.kt         # Env-var configuration
│   ├── ServerModule.kt          # Ktor routes: `/steamapi/**`, `/healthz`, SPA fallback, static files, error pages
│   ├── SteamApiClient.kt        # Upstream HTTP client with exponential backoff retry on HTTP 429
│   ├── ErrorPageRenderer.kt     # Custom Steam-esque HTML 404/403/500 error pages
│   ├── FakeSteamApiServer.kt    # Real Ktor CIO Fake Steam API server for black-box testing
│   └── Platform.kt              # Expect declarations for env, HTTP client, file I/O
├── linuxX64Main/                # `HttpClient(Curl)` + Linux POSIX bindings
├── mingwX64Main/                # `HttpClient(WinHttp)` + Windows POSIX bindings
└── commonTest/kotlin/com/isycat/steambans/backend/
    └── BlackBoxBackendTests.kt  # Real TCP HTTP black-box tests against FakeSteamApiServer
```

## Key Invariants
- Never expose `STEAM_API_KEY` to the frontend; inject `key` server-side on proxied `/steamapi/**` calls.
- Serve `index.html` and SPA routes with `no-cache, no-store, must-revalidate` / `no-store`.
- Serve `.css` and `steambans-frontend.js` with `no-cache, must-revalidate` to prevent mismatched stale assets across deploys.
- Test all new proxy endpoints via `BlackBoxBackendTests` against `FakeSteamApiServer`.
