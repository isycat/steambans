# Frontend Development Guide

## Overview

TypeScript + React frontend using Vite for development with hot module replacement (HMR).

## Development Setup

### Prerequisites
- Java 17+ (for backend)
- Node.js managed by Gradle (no manual installation needed)

### Running in Development Mode

**Option 1: IntelliJ IDEA** (Recommended)  
See [IntelliJ Setup Guide](INTELLIJ_SETUP.md) for one-click compound configuration.

**Option 2: Command Line**

```bash
# Terminal 1 - Backend
./gradlew bootRun

# Terminal 2 - Frontend
./gradlew frontendDev
```

Open http://localhost:3000

**Note**: Gradle tasks include process cleanup to prevent ghost processes. See [IntelliJ Setup Guide](INTELLIJ_SETUP.md) for troubleshooting.

### How It Works

**Development**:
- Vite dev server on port 3000
- Spring Boot backend on port 8080
- Vite proxies `/steamapi` requests to backend
- HMR for instant updates

**Production**:
- Frontend built to `src/main/resources/static/`
- Spring Boot serves static files
- Single port (8080)

## Building for Production

```bash
./gradlew build
```

This:
1. Installs Node.js/npm (if needed)
2. Installs frontend dependencies
3. Builds TypeScript/React frontend
4. Builds Spring Boot backend
5. Packages into single JAR

## Project Structure

```
src/frontend/
├── components/          # React components (Header, Menu, SearchForm, etc.)
├── types/steam.ts       # TypeScript type definitions
├── utils/               # steamParser, steamApi, cache
├── App.tsx              # Main component
├── main.tsx             # Entry point
├── index.html           # HTML template
└── index.css            # Global styles

src/main/
├── kotlin/              # Backend code
└── resources/
    ├── static-content/  # Static assets (favicons)
    └── application.properties
```

## Technologies

- **TypeScript** - Type-safe JavaScript
- **React** - Component-based UI
- **Vite** - Fast build tool with HMR
- **Tailwind CSS** - Utility-first CSS
- **Gradle** - Build automation (manages Node.js/npm)

## Cache Management

localStorage caches friend data to reduce API calls:
- **TTL**: 24 hours
- **Size**: Max 5000 entries with LRU eviction
- **Versioning**: Auto-clears on schema changes

### For Developers

When modifying cache in `src/frontend/utils/cache.ts`:
1. Increment `CACHE_VERSION` constant
2. Add comment explaining the change

```typescript
// Version 1: Initial implementation
// Version 2: Added new field to CacheEntry
const CACHE_VERSION = 2;
```

