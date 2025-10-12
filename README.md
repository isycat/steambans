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

Run the application with the mock backend for testing:

```bash
SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun
```

Then visit http://localhost:8080/gabelogannewell to see the test profile with friends.

See [Mock Backend Documentation](docs/MOCK_BACKEND.md) for details.

### Development (with IntelliJ IDEA)

See [INTELLIJ_SETUP.md](docs/INTELLIJ_SETUP.md) for one-click development setup.

### Development (Command Line)

```bash
# Terminal 1 - Backend
export STEAM_API_KEY=your-api-key-here
./gradlew bootRun

# Terminal 2 - Frontend dev server  
./gradlew frontendDev
```

Then open http://localhost:3000

### Production Build

```bash
./gradlew build
export STEAM_API_KEY=your-api-key-here
java -jar build/libs/steambans-0.0.1-SNAPSHOT.jar
```

Then open http://localhost:8080

## Documentation

- **[Mock Backend Guide](docs/MOCK_BACKEND.md)** - Testing without Steam API key
- **[Frontend Development Guide](docs/FRONTEND_DEV.md)** - TypeScript/React architecture and development workflow
- **[IntelliJ Setup Guide](docs/INTELLIJ_SETUP.md)** - One-click compound run configuration

## Requirements

- Java 17 or higher
- Node.js/npm managed automatically by Gradle (no manual installation needed)
- Steam Web API Key (get one at https://steamcommunity.com/dev/apikey)

## Running with Docker (Jib)

Build and run the container image locally:

```bash
# Build to Docker daemon
./gradlew jibDockerBuild

# Run the container
docker run -p 8080:8080 -e STEAM_API_KEY=your-api-key-here steambans:latest
```

Build and push to a registry:

```bash
# Configure your registry in build.gradle.kts first, then:
./gradlew jib
```

## Configuration

The application uses the `STEAM_API_KEY` environment variable. Make sure to set it before running.

**Development**: Uses `dev` profile (Vite dev server on port 3000)
**Production**: Uses `prod` profile (serves bundled assets from port 8080)

### Cache Management

The frontend uses browser localStorage for caching friend data with a 24-hour TTL. The cache has automatic versioning:

- **For developers**: When modifying the cache schema or usage in `src/frontend/utils/cache.ts`, increment the `CACHE_VERSION` constant
- The version check runs automatically on page load and clears incompatible cache data
- Users can manually clear the cache via the menu in the top-right corner

## API Endpoints

- `GET /` - Main web interface
- `GET /steamapi/**` - Proxy endpoint for Steam API calls (automatically includes your API key)

