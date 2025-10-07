# steambans

Steam VAC & Friends Checker - A Spring Boot application that checks Steam accounts for VAC bans and analyzes their friends lists.

## Features

- Check Steam accounts by vanity name, profile URL, or Steam ID
- View VAC ban status and history
- Analyze friends lists for VAC/game bans
- Filter friends by ban status
- Dark/light theme support

## Requirements

- Java 17 or higher
- Node.js and npm (for building CSS)
- Steam Web API Key (get one at https://steamcommunity.com/dev/apikey)

## Building

### Building CSS (First Time Setup)

The application uses Tailwind CSS compiled locally. To build the CSS:

```bash
npm install
npm run build:css
```

### Building the Application

```bash
./gradlew build
```

## Running Locally

Set your Steam API key as an environment variable:

```bash
export STEAM_API_KEY=your-api-key-here
./gradlew bootRun
```

Then open http://localhost:8080 in your browser.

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

The application uses the `STEAM_API_KEY` environment variable. Make sure to set it before running the application.

## API Endpoints

- `GET /` - Main web interface
- `GET /steamapi/**` - Proxy endpoint for Steam API calls (automatically includes your API key)
