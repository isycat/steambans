# steambans

Steam VAC & Friends Checker - A Spring Boot application that checks Steam accounts for VAC bans and analyzes their friends lists.

## Technology Stack

- **Backend**: Kotlin + Spring Boot 3.2.1
- **Frontend**: TypeScript + React 18 + Vite
- **Styling**: Tailwind CSS
- **Build**: Gradle 8.5+ (manages Node.js/npm automatically)

## Features

- Check Steam accounts by vanity name, profile URL, or Steam ID (multiple formats supported)
- View VAC ban status and history
- Analyze friends lists for VAC/game bans
- Client-side caching with 24-hour TTL and automatic version management
- Dark/light theme support
- Hot module replacement for development

## Quick Start

### Testing (No API Key Required)

```bash
# Option 1: Using dedicated mock task (recommended)
./gradlew bootRunWithMockSteamApi

# Option 2: Using environment variable
SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun
```

Visit http://localhost:8080/gabelogannewell to see the test profile. See [Mock Backend Guide](docs/MOCK_BACKEND.md) for details.

### Development

**Option 1: Combined Development (Recommended)**
```bash
# With real Steam API
export STEAM_API_KEY=your-api-key-here
./gradlew dev

# With mock Steam API (no API key needed)
./gradlew devWithMockSteamApi
```

Open http://localhost:3000 (frontend dev server with HMR)  
Backend runs on http://localhost:8080

**Option 2: Separate Terminals**
```bash
# Terminal 1 - Backend
export STEAM_API_KEY=your-api-key-here
./gradlew bootRun

# Terminal 2 - Frontend dev server  
./gradlew frontendDev
```

Open http://localhost:3000

**Option 3: IntelliJ IDEA**  
See [IntelliJ Setup Guide](docs/INTELLIJ_SETUP.md) for one-click compound run configuration.

### Production Build

```bash
./gradlew build
export STEAM_API_KEY=your-api-key-here
java -jar build/libs/steambans-0.0.1-SNAPSHOT.jar
```

Open http://localhost:8080

## Documentation

- **[Mock Backend Guide](docs/MOCK_BACKEND.md)** - Testing without Steam API key
- **[Frontend Development Guide](docs/FRONTEND_DEV.md)** - TypeScript/React architecture and development workflow
- **[IntelliJ Setup Guide](docs/INTELLIJ_SETUP.md)** - One-click compound run configuration

## Requirements

- Java 17 or higher
- Node.js/npm managed automatically by Gradle (no manual installation needed)
- Steam Web API Key (get one at https://steamcommunity.com/dev/apikey)

## Gradle Tasks

```bash
# Development
./gradlew dev                      # Run both backend and frontend together
./gradlew devWithMockSteamApi      # Run both with mock Steam API (no API key)
./gradlew bootRun                  # Run backend only (Spring Boot)
./gradlew bootRunWithMockSteamApi  # Run backend only with mock Steam API
./gradlew frontendDev              # Run frontend dev server only (Vite)

# Building
./gradlew build                    # Full production build
./gradlew test                     # Run tests

# Docker
./gradlew jibDockerBuild           # Build Docker image locally
./gradlew jib                      # Build and push to registry
```

## Running with Docker (Jib)

```bash
# Build and run locally
./gradlew jibDockerBuild
docker run -p 8080:8080 -e STEAM_API_KEY=your-api-key-here steambans:latest

# Build and push to registry (configure registry in build.gradle.kts first)
./gradlew jib
```

## Configuration

Set `STEAM_API_KEY` environment variable before running (get from https://steamcommunity.com/dev/apikey).

**Profiles**:
- `mock` - Testing without API key
- `dev` - Development with Vite dev server (port 3000)
- `prod` - Production, serves bundled assets (port 8080)

**Cache**: Frontend uses localStorage for 24-hour caching of friend data. Clear via menu or increment `CACHE_VERSION` in `src/frontend/utils/cache.ts` when changing schema.

## API Endpoints

- `GET /` - Web interface
- `GET /steamapi/**` - Proxied Steam API calls (API key added automatically)

