# GitHub Copilot Instructions for steambans

## Project Overview

This is a Spring Boot application built with Kotlin that checks Steam accounts for VAC bans and analyzes their friends lists. The application provides a web interface for checking Steam profiles and viewing ban statistics.

## Technology Stack

- **Language**: Kotlin 2.0.0
- **Framework**: Spring Boot 3.2.1
- **Build Tool**: Gradle 8.5+ with Kotlin DSL
- **Java Version**: 17
- **Container**: Jib for Docker image builds
- **Frontend**: TypeScript with React, Tailwind CSS

## Project Structure

```
src/
├── main/
│   ├── kotlin/com/isycat/steambans/
│   │   ├── SteambansApplication.kt - Main application entry point
│   │   ├── config/
│   │   │   └── WebConfig.kt - Spring Web MVC configuration
│   │   └── controller/
│   │       ├── IndexController.kt - Handles SPA routing
│   │       └── SteamApiProxyController.kt - Proxies Steam API requests
│   └── resources/
│       ├── static-content/
│       │   └── favicon etc.
│       └── application.properties - Spring configuration
└── test/
    └── kotlin/com/isycat/steambans/
        └── SteambansApplicationTests.kt - Integration tests
```

## Coding Standards

### Kotlin Guidelines

- Use idiomatic Kotlin conventions (data classes, extension functions, when expressions)
- Prefer immutability: use `val` over `var` where possible
- Use null-safety features (`?.`, `?:`, `!!` sparingly)
- Follow Kotlin naming conventions: camelCase for functions/properties, PascalCase for classes
- Use meaningful variable and function names
- JSR305 strict mode is enabled for null-safety checks

### Spring Boot Practices

- Use constructor-based dependency injection
- Leverage Spring annotations: `@RestController`, `@Controller`, `@Service`, etc.
- Use `@Value` or `@ConfigurationProperties` for external configuration
- Follow REST conventions for API endpoints
- Use proper HTTP status codes and error handling

### Code Style

- Use 4 spaces for indentation wherever possible. Never 2, never tabs.
- Keep lines under 120 characters where reasonable
- Add meaningful comments for complex logic, but prefer self-documenting code
- Use Kotlin documentation comments (KDoc) for public APIs
- We like trailing commas in kotlin and js
- We don't indent empty lines

## Building and Testing

### Build Commands

```bash
# Build the project
./gradlew build

# Run tests only
./gradlew test

# Run the application locally (requires STEAM_API_KEY environment variable)
export STEAM_API_KEY=your-api-key-here
./gradlew bootRun

# Build Docker image locally
./gradlew jibDockerBuild
```

### Testing Guidelines

- Write tests using JUnit 5 and Kotlin test
- Use `@SpringBootTest` for integration tests
- Mock external dependencies when appropriate
- Test both success and error scenarios
- Ensure all new features have corresponding tests

## Configuration

- **Required Environment Variable**: `STEAM_API_KEY` - Steam Web API key for accessing Steam API
- The application runs on port 8080 by default
- Spring profiles: `prod` profile used in container deployments

## Key Features and Areas

### Steam API Proxy (`SteamApiProxyController`)
- Proxies requests to Steam API, automatically adding the API key
- Handles rate limiting and error responses from Steam API
- Base endpoint: `/steamapi/**`

### SPA Routing (`IndexController`)
- Forwards all non-static paths to `index.html` for client-side routing
- Supports deep linking to Steam profiles
- Sets appropriate cache headers

### Frontend (`index.html`)
- Vanilla JavaScript application using Tailwind CSS for styling
- Dark/light theme support with localStorage persistence
- Handles Steam ID parsing from various input formats (URL, vanity name, Steam ID)
- Displays VAC ban information and friend analysis

### Frontend Caching (`cache.ts`)
- Client-side caching with 24-hour TTL for friend data
- Automatic cache versioning to prevent compatibility issues
- **IMPORTANT**: When modifying cache schema or usage, increment `CACHE_VERSION` in `src/frontend/utils/cache.ts`
- The version check runs automatically on module load and clears incompatible cache data
- Maximum 5000 entries with LRU eviction (10% when full)

## Common Development Tasks

### Adding a New API Endpoint
1. Create or modify a controller in `src/main/kotlin/com/isycat/steambans/controller/`
2. Add appropriate Spring annotations (`@GetMapping`, `@PostMapping`, etc.)
3. Implement error handling and validation
4. Add integration tests in `src/test/kotlin/`

### Updating Dependencies
1. Modify `build.gradle.kts`
2. Run `./gradlew build` to ensure compatibility
3. Update documentation if the change affects developers

### Modifying the UI
- Edit `src/frontend/index.html`
- The application uses Tailwind CSS via CDN
- Follow existing dark mode class patterns (`dark:bg-slate-900`, etc.)

## Security Considerations

- Never commit the `STEAM_API_KEY` to the repository
- The API key is injected via environment variable
- Validate and sanitize all user inputs
- Use Spring Security best practices for any authentication features

## External References

- [Steam Web API Documentation](https://steamcommunity.com/dev)
- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Kotlin Documentation](https://kotlinlang.org/docs/home.html)
- [Tailwind CSS Documentation](https://tailwindcss.com/docs)
