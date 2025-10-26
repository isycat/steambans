# GitHub Copilot Instructions for steambans

## Project Overview

Spring Boot application (Kotlin) that checks Steam accounts for VAC bans and analyzes friends lists.

## Technology Stack

- **Backend**: Kotlin 2.0.0 + Spring Boot 3.2.1
- **Frontend**: TypeScript + React 18 + Vite
- **Build**: Gradle 8.5+ (Kotlin DSL, manages Node.js/npm)
- **Styling**: Tailwind CSS
- **Container**: Jib for Docker
- **Java**: 17

## Project Structure

```
src/
├── frontend/                           # TypeScript/React frontend
│   ├── components/                     # React components
│   ├── types/steam.ts                  # TypeScript type definitions
│   ├── utils/                          # Utility functions (API, cache, parser)
│   ├── App.tsx                         # Main app component
│   └── main.tsx                        # Entry point
├── main/
│   ├── kotlin/com/isycat/steambans/
│   │   ├── SteambansApplication.kt    # Main entry point
│   │   ├── config/                     # Spring configuration
│   │   └── controller/                 # Controllers (Index, SteamApiProxy, Mock)
│   └── resources/
│       ├── static-content/             # Static assets (favicons)
│       └── application.properties      # Spring configuration
└── test/kotlin/                        # Integration tests
```

## Coding Standards

### Kotlin
- Idiomatic Kotlin: data classes, extension functions, when expressions
- Prefer `val` over `var`
- Use null-safety: `?.`, `?:`, avoid `!!`
- Constructor-based dependency injection
- JSR305 strict mode enabled

### Code Style
- 4 spaces indentation (never 2, never tabs)
- Lines under 120 characters
- Prefer self-documenting code over comments
- Trailing commas in Kotlin and TypeScript
- No indentation on empty lines

## Building and Running

```bash
# Run tests
./gradlew test

# Build project
./gradlew build

# Run with mock backend (no API key needed)
./gradlew bootRunWithMockSteamApi
# Alternative: SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun

# Development: Run both backend and frontend together (recommended)
export STEAM_API_KEY=your-key-here
./gradlew dev

# Development: Run both with mock Steam API (no API key needed)
./gradlew devWithMockSteamApi

# Development: Run backend only
export STEAM_API_KEY=your-key-here
./gradlew bootRun

# Frontend dev server (separate terminal)
./gradlew frontendDev

# Docker image
./gradlew jibDockerBuild
docker run -p 8080:8080 -e STEAM_API_KEY=key steambans:latest
```

## Configuration

- **STEAM_API_KEY** - Required environment variable (get from https://steamcommunity.com/dev/apikey)
- **Port 8080** - Backend/production
- **Port 3000** - Frontend dev server
- **Profiles**: `mock` (testing), `dev` (development), `prod` (production)

## Key Components

### Controllers
- **IndexController** - SPA routing, forwards to index.html
- **SteamApiProxyController** - Proxies Steam API, adds API key automatically (active when not using mock)
- **MockSteamApiController** - Mock Steam API for testing (active with `mock` or `test` profile)

### Frontend
- **TypeScript/React** - Component-based UI with type safety
- **Vite** - Dev server with HMR on port 3000
- **Cache** (`cache.ts`) - 24-hour TTL, 5000 entries max, auto-versioning
  - **IMPORTANT**: Increment `CACHE_VERSION` when changing cache schema

### API Endpoints
- `GET /` - Main web interface  
- `GET /steamapi/**` - Proxied Steam API calls

## Development Workflow

### Quick Start
1. **Combined Dev Mode (Recommended)**: Run `./gradlew dev` to start both backend and frontend in one terminal
2. **IntelliJ IDEA**: See [INTELLIJ_SETUP.md](../docs/INTELLIJ_SETUP.md) for one-click compound configuration
3. **Separate Terminals**: Run `./gradlew bootRun` (backend) and `./gradlew frontendDev` (frontend) in separate terminals
4. **Testing**: Use `./gradlew bootRunWithMockSteamApi` or `./gradlew devWithMockSteamApi` to test without API key

### Adding Features
- **API Endpoint**: Create controller in `src/main/kotlin/com/isycat/steambans/controller/`, add tests
- **UI Changes**: Edit React components in `src/frontend/components/`
- **Dependencies**: Update `build.gradle.kts`, run `./gradlew build`

## Documentation

- **[README.md](../README.md)** - Quick start and overview
- **[MOCK_BACKEND.md](../docs/MOCK_BACKEND.md)** - Testing without API key
- **[FRONTEND_DEV.md](../docs/FRONTEND_DEV.md)** - Frontend architecture
- **[INTELLIJ_SETUP.md](../docs/INTELLIJ_SETUP.md)** - IDE setup

## Gradle Tasks

### Development Tasks
- `dev` - Run both backend and frontend together in one terminal (recommended for development)
- `devWithMockSteamApi` - Run both backend and frontend with mock Steam API (no API key needed)
- `bootRun` - Run Spring Boot backend only (port 8080)
- `bootRunWithMockSteamApi` - Run Spring Boot backend with mock Steam API (no API key needed)
- `frontendDev` - Run Vite frontend dev server only (port 3000)

### Build Tasks
- `build` - Full production build (compiles frontend and backend, packages JAR)
- `test` - Run test suite
- `clean` - Clean build artifacts

### Docker Tasks
- `jibDockerBuild` - Build Docker image locally
- `jib` - Build and push to container registry
- `jibBuildTar` - Build Docker image as TAR file


## External References

- [Steam Web API](https://steamcommunity.com/dev)
- [Spring Boot](https://spring.io/projects/spring-boot)
- [Kotlin](https://kotlinlang.org/docs/home.html)

