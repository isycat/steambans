# Frontend Development Guide

## Overview

The frontend is now built with **TypeScript** and **React**, using **Vite** as the build tool and dev server. This provides hot module replacement (HMR) for instant feedback during development.

## Development Setup

### Prerequisites
- Java 17 or later (for backend)
- Node.js is managed by Gradle (no manual installation needed)

### Running in Development Mode

The easiest way to run the application in development mode is to use IntelliJ IDEA or run the Gradle tasks:

#### Option 1: IntelliJ IDEA (Recommended)

1. Open the project in IntelliJ IDEA
2. Create a **Compound Run Configuration**:
   - Go to `Run > Edit Configurations...`
   - Click `+` and select `Compound`
   - Name it "Steam Bans Dev Server"
   - Add two configurations:
     1. Spring Boot application (auto-detected)
     2. Gradle task: `frontendDev`
   - Click OK

3. Run the compound configuration
   - Backend will start on `http://localhost:8080`
   - Frontend dev server will start on `http://localhost:3000`
   - Open `http://localhost:3000` in your browser

The Vite dev server proxies API requests to the backend, so everything works seamlessly.

#### Option 2: Command Line

Run both servers in separate terminals:

**Terminal 1 - Backend:**
```bash
./gradlew bootRun
```

**Terminal 2 - Frontend:**
```bash
./gradlew frontendDev
```

Then open `http://localhost:3000` in your browser.

**Note:** The tasks have been enhanced with proper process cleanup to prevent ghost processes when stopped from IntelliJ. See the [IntelliJ Setup Guide](INTELLIJ_SETUP.md) for troubleshooting if you encounter leftover processes.

### How It Works

- **Development**: 
  - Vite dev server runs on port 3000
  - Spring Boot backend runs on port 8080
  - Vite proxies `/steamapi` requests to the backend
  - Hot module replacement (HMR) for instant updates

- **Production**: 
  - Frontend is built and bundled into `src/main/resources/static/`
  - Spring Boot serves the static files
  - Single port (8080) for both frontend and backend

## Building for Production

```bash
./gradlew build
```

This will:
1. Install Node.js and npm (if not already installed)
2. Install frontend dependencies
3. Build the TypeScript/React frontend
4. Build the Spring Boot backend
5. Package everything into a single JAR

## Project Structure

```
src/
├── frontend/
│   ├── components/          # React components
│   │   ├── Header.tsx
│   │   ├── Menu.tsx
│   │   ├── SearchForm.tsx
│   │   ├── ProfileSection.tsx
│   │   ├── FriendsSection.tsx
│   │   └── ThemeProvider.tsx
│   ├── types/               # TypeScript type definitions
│   │   └── steam.ts
│   ├── utils/               # Utility functions
│   │   ├── steamParser.ts
│   │   ├── steamApi.ts
│   │   └── cache.ts
│   ├── App.tsx              # Main app component
│   ├── main.tsx             # Entry point
│   ├── index.html           # HTML template
│   └── index.css            # Global styles
├── main/
│   ├── kotlin/              # Backend code
│   └── resources/
│       ├── static-content/          # static-content assets (favicons, etc.)
│       ├── static/          # static assets (favicons, etc.)
│       └── application.properties
```

## Technologies

- **TypeScript**: Type-safe JavaScript
- **React**: Component-based UI library
- **Vite**: Fast build tool with HMR
- **Tailwind CSS**: Utility-first CSS framework
- **Gradle**: Build automation (manages Node.js/npm)

## Tips

- Changes to frontend code auto-reload in the browser (HMR)
- Changes to backend code require a backend restart
- Clear browser cache if you see stale data
- Use browser DevTools for debugging React components

## Cache Management

The application uses localStorage for caching friend data to reduce API calls:

- **Cache TTL**: 24 hours
- **Cache Size**: Maximum 5000 entries with LRU eviction
- **Versioning**: Automatic cache clearing when schema changes

### For Developers

When modifying cache schema or usage in `src/frontend/utils/cache.ts`:

1. Increment the `CACHE_VERSION` constant (e.g., from `1` to `2`)
2. Add a comment explaining what changed
3. The version check runs on module load and automatically clears incompatible caches

**Example:**
```typescript
// CACHE_VERSION: Increment this whenever the cache schema or usage changes.
// Version 1: Initial implementation
// Version 2: Added new field to CacheEntry
const CACHE_VERSION = 2;
```
