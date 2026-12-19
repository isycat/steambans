# Build Configuration Instructions

## Overview
Gradle 8.12+ Kotlin Multiplatform (Kotlin DSL) build managing `:shared`, `:backend` (Kotlin/Native Ktor CIO), and `:frontend` (Kotlin/JS Compose HTML).

## Key Files
- `gradle/libs.versions.toml` — Central version catalog (Kotlin 2.2.21, Compose HTML 1.9.3, Ktor 3.3.3, Coroutines 1.10.2, Serialization 1.9.0)
- `settings.gradle.kts` — Multi-module KMP setup (`:shared`, `:backend`, `:frontend`)
- `build.gradle.kts` — Root staging, bundling, and dev/mock run tasks
- `Dockerfile` — Multi-stage Linux x64 Kotlin/Native + Compose HTML production container build
- `cloudbuild.yaml` / `.github/workflows/ci-deploy.yml` — Cloud Build and GitHub Actions CI/CD pipelines

## Common Gradle Tasks
```bash
# Run shared & native black-box backend tests
./gradlew :shared:linuxX64Test :backend:linuxX64Test   # Linux
./gradlew :shared:mingwX64Test :backend:mingwX64Test   # Windows

# Build Compose HTML production bundle
./gradlew :frontend:jsBrowserDistribution

# Build native release binary + staged frontend into build/dist/
./gradlew bundleApp

# Run locally with mock Steam API (no key required)
./gradlew runBackendWithMockSteamApi

# Run locally with real Steam API
export STEAM_API_KEY=your-key-here
./gradlew runBackend

# Run standalone Fake Steam API server (port 18081)
./gradlew runFakeSteamApi

# Combined backend + frontend dev server
./gradlew devWithMockSteamApi
```
