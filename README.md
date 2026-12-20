# steambans

Steam VAC & Friends Checker — a Kotlin Multiplatform application with a **Kotlin/Native (Ktor CIO)** backend deployed as a native binary on Google Cloud Run and a **Kotlin Compose HTML + Material 3 Expressive** frontend.

![Steam VAC & Friends Checker screenshot](docs/screenshot.jpg)

## Architecture

```
steambans/
├── shared/     # KMP common models, Steam ID parser, smurf matcher, formatters, fake Steam fixtures
├── backend/    # Kotlin/Native Ktor CIO server (linuxX64 for Cloud Run, mingwX64 for Windows dev)
└── frontend/   # Kotlin/JS Compose HTML UI with Material 3 Expressive (`material3.css`) + Steam-esque theme & runtime D3 network graph
```

## Features

- Check Steam accounts by vanity name, profile URL, or Steam ID (64/32/SteamID/SteamID3)
- View VAC ban status, Game bans, Account Age, CS2 playtime, and recent names
- Analyze friends lists for VAC/Game bans and potential smurfs (current & recent names)
- Interactive depth-2 Friends Network graph (`/network/{steamid64}`)
- Material 3 Expressive styling with Steam-esque dark/light theme and reactive desktop XS / touch S density
- Client-side `localStorage` caching (24-hour TTL, 5000 entries LRU cap, automatic version invalidation)
- Instant-start Kotlin/Native backend binary with exponential-backoff retry on HTTP 429

## Quick Start

### Run with Mock Steam API (No API Key Required)

```bash
./gradlew runBackendWithMockSteamApi
```

Visit `http://localhost:8080/gabelogannewell` to inspect the test profile (Gabe Newell with 20 mock friends).

### Run with Real Steam API

```bash
export STEAM_API_KEY=your-api-key-here
./gradlew runBackend
```

### Combined Dev Mode (Backend + Frontend Webpack Dev Server with HMR)

```bash
# With mock Steam API (no API key needed)
./gradlew devWithMockSteamApi

# With real Steam API
export STEAM_API_KEY=your-api-key-here
./gradlew dev
```

Frontend dev server runs on `http://localhost:3000` (proxying `/steamapi` to `http://localhost:8080`).

### Standalone Fake Steam API (Black-Box Testing)

```bash
# Terminal 1: Fake Steam API server (default http://127.0.0.1:18081)
./gradlew runFakeSteamApi

# Terminal 2: Real native backend pointed at the Fake Steam API
STEAM_API_BASE_URL=http://127.0.0.1:18081 \
STEAM_COMMUNITY_BASE_URL=http://127.0.0.1:18081/profiles \
STEAM_API_KEY=fake-key \
./gradlew runBackend
```

## Testing

```bash
# On Linux
./gradlew :shared:linuxX64Test :backend:linuxX64Test

# On Windows
./gradlew :shared:mingwX64Test :backend:mingwX64Test
```

`:backend` tests spin up a real `FakeSteamApiServer` on an ephemeral port and test the real Kotlin/Native Ktor CIO server over HTTP (API key injection, 429 exponential-backoff retry, alias parsing with unknown fields, SPA routing, `Cache-Control` headers, static assets, and custom 404 error pages).

## Deployment (Google Cloud Run)

Manual build and deploy via `gcloud` CLI (project `steambans`, region `europe-west1`):

```bash
gcloud builds submit --project=steambans --region=europe-west1 --config=cloudbuild.yaml .
```

Or build the Docker image and deploy directly:

```bash
gcloud run deploy steambans \
  --project=steambans \
  --region=europe-west1 \
  --image=europe-west1-docker.pkg.dev/steambans/steambans/steambans:latest \
  --allow-unauthenticated \
  --execution-environment=gen1 \
  --memory=128Mi \
  --cpu=1 \
  --min-instances=0 \
  --max-instances=1 \
  --concurrency=80 \
  --timeout=60 \
  --cpu-throttling \
  --cpu-boost \
  --update-secrets=STEAM_API_KEY=STEAM_API_KEY:latest
```

## Configuration (Environment Variables)

- `STEAM_API_KEY` — Steam Web API key (required in proxy mode; injected via Cloud Run Secret Manager)
- `PORT` — HTTP port (default `8080`, automatically set by Cloud Run)
- `HOST` — Bind address (default `0.0.0.0`)
- `STATIC_DIR` — Path to built frontend assets (default `static`)
- `MOCK_STEAM_API` — Set to `true` to serve built-in mock Steam data without upstream calls
- `STEAM_API_BASE_URL` — Override upstream Steam Web API base URL (default `https://api.steampowered.com`)
- `STEAM_COMMUNITY_BASE_URL` — Override upstream Steam Community profiles base URL (default `https://steamcommunity.com/profiles`)
