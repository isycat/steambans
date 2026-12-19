# GitHub Copilot Instructions for steambans

## Project Overview

Kotlin Multiplatform application that checks Steam accounts for VAC/game bans and analyzes friends lists.

## Technology Stack

- **Shared (`:shared`)**: Kotlin Multiplatform (`commonMain` targeting `js`, `linuxX64`, `mingwX64`) + `kotlinx-serialization`
- **Backend (`:backend`)**: Kotlin/Native Ktor 3 CIO server (`linuxX64` for Cloud Run with `ktor-client-curl`, `mingwX64` for Windows with `ktor-client-winhttp`)
- **Frontend (`:frontend`)**: Kotlin/JS IR + JetBrains Compose HTML + Material 3 Expressive (`material3.css`) with Steam-esque dark/light theme and runtime D3 force-directed network graph
- **Build**: Gradle 8.12+ (Kotlin DSL + Version Catalog `gradle/libs.versions.toml`)
- **Container**: Multi-stage `Dockerfile` (Linux x64 native binary on `debian:bookworm-slim` + `libcurl4`)

## Coding Standards

- 4 spaces indentation (never 2, never tabs)
- Lines under 120 characters
- Idiomatic Kotlin: data classes, `val` over `var`, null-safety, trailing commas
- Put shared models, parsers, matchers, and formatters in `:shared` so both native and JS targets share one implementation

## Common Commands

```bash
# Run shared & native black-box backend tests (Linux)
./gradlew :shared:linuxX64Test :backend:linuxX64Test

# Run shared & native black-box backend tests (Windows)
./gradlew :shared:mingwX64Test :backend:mingwX64Test

# Build production Compose HTML frontend
./gradlew :frontend:jsBrowserDistribution

# Build native release binary + staged static assets
./gradlew bundleApp

# Run locally with mock Steam API (no key needed)
./gradlew runBackendWithMockSteamApi

# Run backend + frontend dev server together
./gradlew devWithMockSteamApi
```

## Key Invariants

- Increment `CACHE_VERSION` in `frontend/src/jsMain/kotlin/com/isycat/steambans/frontend/data/Cache.kt` whenever the cache schema changes.
- Keep `index.html` and SPA deep-link routes non-cached (`no-cache, no-store, must-revalidate` / `no-store`).
- Never expose `STEAM_API_KEY` to the frontend; the native backend injects it server-side when proxying `/steamapi/**`.
- Keep desktop viewports on Material 3 Expressive XS compact density and keep friend list rows compact.
