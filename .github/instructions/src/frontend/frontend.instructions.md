# Frontend Development Instructions

## Overview
TypeScript + React frontend using Vite for development with hot module replacement.

## Technology Stack
- **React 18** - Component-based UI library
- **TypeScript 5.3+** - Type-safe JavaScript
- **Vite 5** - Fast build tool with HMR
- **Tailwind CSS 3** - Utility-first CSS framework
- **D3.js** - Data visualization (force graph)

## Code Style

### TypeScript
- Use functional components with hooks (no class components)
- Prefer `const` over `let`, never use `var`
- Use explicit types for props and state
- Leverage type inference where appropriate
- Use optional chaining (`?.`) and nullish coalescing (`??`)
- 4 spaces indentation (never 2, never tabs)
- Lines under 120 characters
- Trailing commas in objects and arrays

### React Patterns
- Use `useState`, `useEffect`, `useMemo`, `useCallback` appropriately
- Keep components small and focused (single responsibility)
- Extract reusable logic into custom hooks
- Use destructuring for props
- Prefer composition over prop drilling (consider context for deeply nested data)

### Naming Conventions
- Components: PascalCase (`SearchForm.tsx`, `UserProfile.tsx`)
- Files: PascalCase for components, camelCase for utilities
- Hooks: prefix with `use` (`useCache`, `useSteamApi`)
- Types/Interfaces: PascalCase (`SteamPlayer`, `CacheEntry`)
- CSS classes: Tailwind utilities (avoid custom CSS when possible)

## Project Structure

```
src/frontend/
├── components/           # React components
│   ├── Header.tsx       # Top navigation and theme toggle
│   ├── Menu.tsx         # Dropdown menu
│   ├── SearchForm.tsx   # Steam ID input and search
│   ├── Profile.tsx      # User profile display
│   └── FriendsGraph.tsx # D3 force-directed graph
├── pages/               # Page-level components
├── types/               # TypeScript type definitions
│   └── steam.ts         # Steam API types
├── utils/               # Utility functions
│   ├── steamApi.ts      # API client
│   ├── steamParser.ts   # URL/ID parsing
│   └── cache.ts         # localStorage cache
├── App.tsx              # Main application component
├── main.tsx             # Entry point
├── index.css            # Global styles
└── index.html           # HTML template
```

## Important Files

### Cache (`utils/cache.ts`)
- **CRITICAL**: Increment `CACHE_VERSION` when changing cache schema
- 24-hour TTL, 5000 entry limit with LRU eviction
- Auto-clears on version mismatch
- Add comment explaining version change

```typescript
// Version 1: Initial implementation
// Version 2: Added lastUpdated field
const CACHE_VERSION = 2;
```

### API Client (`utils/steamApi.ts`)
- All API calls go through `/steamapi` proxy (backend adds API key)
- Handles Steam API responses with proper typing
- Error handling for network and API failures

### Steam Parser (`utils/steamParser.ts`)
- Parses Steam profile URLs, vanity names, and various SteamID formats
- Supports multiple URL patterns and ID formats
- Validates and normalizes inputs

## Development Workflow

### Running Frontend
```bash
# Combined dev (recommended)
./gradlew dev

# Frontend only
./gradlew frontendDev
```

Frontend runs on http://localhost:3000 with HMR  
Backend proxied requests go to http://localhost:8080

### Building
```bash
# Development build (with source maps)
npm run build

# Production build (via Gradle, optimized)
./gradlew frontendBuild
```

Output: `src/main/resources/static/`

## Common Tasks

### Adding a New Component
1. Create `ComponentName.tsx` in `src/frontend/components/`
2. Use functional component with TypeScript props interface
3. Import and use Tailwind classes for styling
4. Export as default export

```typescript
interface MyComponentProps {
    title: string;
    onAction?: () => void;
}

export default function MyComponent({ title, onAction }: MyComponentProps) {
    return (
        <div className="p-4 bg-white dark:bg-gray-800">
            <h2 className="text-xl font-bold">{title}</h2>
            {onAction && (
                <button onClick={onAction} className="mt-2 px-4 py-2 bg-blue-500 text-white rounded">
                    Action
                </button>
            )}
        </div>
    );
}
```

### Adding a New API Call
1. Add type definitions to `types/steam.ts`
2. Add function to `utils/steamApi.ts`
3. Use the `/steamapi` prefix for all endpoints
4. Handle errors appropriately

### Updating Cache Schema
1. Increment `CACHE_VERSION` in `utils/cache.ts`
2. Add comment explaining the change
3. Update type definitions if needed
4. Test that old cache is properly cleared

### Dark Mode
- Use Tailwind's `dark:` variant for dark mode styles
- Theme toggle in `Header.tsx` manages `dark` class on `<html>`
- Prefer semantic color classes: `bg-white dark:bg-gray-800`

## Testing

### Manual Testing
1. Run with mock backend: `SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun`
2. Visit http://localhost:8080/gabelogannewell
3. Test search, cache behavior, graph interactions

### Things to Test
- Search with different ID formats (vanity URL, SteamID64, profile URL)
- Theme toggle (light/dark mode)
- Cache expiration (inspect localStorage)
- Graph interactions (zoom, pan, node clicks)
- Responsive layout (resize browser)

## Dependencies

### Adding Dependencies
```bash
npm install package-name
npm install --save-dev @types/package-name  # if types needed
```

Then run `./gradlew build` to ensure Gradle picks up changes.

### Common Dependencies
- **React** - UI library
- **D3** - Data visualization
- **Tailwind** - CSS framework
- **Vite** - Build tool

## Performance

### Optimization Tips
- Use `React.memo()` for expensive components
- Use `useMemo()` and `useCallback()` to prevent unnecessary re-renders
- Lazy load heavy components with `React.lazy()` and `Suspense`
- Keep bundle size small (check with `npm run build`)
- Use the cache effectively to minimize API calls

### Bundle Analysis
```bash
npm run build
# Check dist/ folder size
```

## Troubleshooting

### HMR Not Working
1. Check Vite dev server is running
2. Clear browser cache (`Ctrl+Shift+R`)
3. Check console for errors
4. Restart Vite dev server

### Type Errors
1. Check type imports are correct
2. Run `tsc --noEmit` to see all type errors
3. Update types in `types/steam.ts` if needed

### Styling Issues
1. Verify Tailwind classes are correct
2. Check `tailwind.config.js` for custom configuration
3. Ensure `postcss.config.js` is set up correctly
4. Clear browser cache and rebuild

## External Resources
- [React Documentation](https://react.dev)
- [TypeScript Documentation](https://www.typescriptlang.org/docs/)
- [Vite Documentation](https://vitejs.dev)
- [Tailwind CSS Documentation](https://tailwindcss.com/docs)
- [D3.js Documentation](https://d3js.org)
