# Frontend Development Instructions

## Overview
Kotlin/JS IR + JetBrains Compose HTML frontend styled with Material 3 Expressive (`/material3.css`) in a Steam-esque dark/light palette, with D3 v7 lazy-loaded at runtime via `D3Loader` (`/d3.min.js`) only on `/network/{steamid}`.

## Project Structure
```
frontend/src/jsMain/
├── kotlin/com/isycat/steambans/frontend/
│   ├── Main.kt                  # Entry point (`renderComposable`)
│   ├── App.kt                   # Root router, theme state, snackbar
│   ├── state/
│   │   ├── ThemeState.kt        # Dark/light persistence (`localStorage["theme"]`)
│   │   └── M3Density.kt         # Reactive M3 Window Size Class (XS desktop / S compact)
│   ├── data/
│   │   ├── Cache.kt             # localStorage 24h TTL / 5000 LRU cache (CACHE_VERSION = 3)
│   │   └── SteamApiClient.kt    # Fetch client talking to `/steamapi/**`
│   ├── components/              # Header, Menu, SearchForm, ProfileSection, FriendsList, Badge, ProfileLinks, NetworkGraph, MaterialIcons
│   └── pages/NetworkPage.kt     # Depth-2 Friends Network progressive loader
└── resources/
    ├── index.html               # Preloaded self-hosted Roboto Flex + no-FOUC theme init
    ├── material3.css            # Material 3 Expressive tokens & components (Steam-esque dark/light)
    ├── d3.min.js                # Runtime D3 v7 bundle (no npm build dependencies)
    ├── fonts/roboto-flex-latin.woff2
    └── favicon*
```

## Key Guidelines
- Increment `CACHE_VERSION` in `Cache.kt` whenever the cache schema changes.
- Keep desktop viewports on M3 Expressive XS (`m3-xs`: 32px controls) and compact/touch viewports on S (`m3-s`: 40px controls).
- Pass separate class tokens to Compose HTML `classes(...)` (never space-separated strings).
- Put pure parsing/matching/formatting logic in `:shared` so it is unit-tested across JS and Native.
