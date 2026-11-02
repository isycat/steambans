# Backend Development Instructions

## Overview
Kotlin + Spring Boot backend that proxies Steam Web API requests and serves the frontend.

## Technology Stack
- **Kotlin 2.0.0** - Primary language
- **Spring Boot 3.2.1** - Web framework
- **Spring Retry** - Automatic retry with exponential backoff
- **Jackson** - JSON serialization/deserialization
- **JUnit 5** - Testing framework
- **Java 17** - Runtime

## Code Style

### Kotlin Style
- Idiomatic Kotlin: use data classes, extension functions, when expressions
- Prefer `val` over `var` (immutability)
- Use null-safety features: `?.`, `?:`, avoid `!!` except when absolutely safe
- Use trailing commas in multi-line declarations
- 4 spaces indentation (never 2, never tabs)
- Lines under 120 characters
- No indentation on empty lines
- Prefer self-documenting code over comments

### Spring Boot Patterns
- Constructor-based dependency injection (no `@Autowired` on fields)
- Use `@RestController` for REST endpoints
- Use `@Profile` annotations for environment-specific beans
- Use `@ConfigurationProperties` for external configuration
- Keep controllers thin, business logic in services

### Naming Conventions
- Classes: PascalCase (`SteamApiProxyController`, `IndexController`)
- Functions: camelCase (`getPlayerSummaries`, `parseVanityUrl`)
- Properties: camelCase (`apiKey`, `maxRetries`)
- Constants: UPPER_SNAKE_CASE (`MAX_RETRIES`, `API_BASE_URL`)
- Packages: lowercase (`controller`, `service`, `config`)

## Project Structure

```
src/main/kotlin/com/isycat/steambans/
├── SteambansApplication.kt       # Main application entry point
├── config/
│   └── RetryConfig.kt            # Retry configuration for API calls
├── controller/
│   ├── IndexController.kt        # SPA routing (forwards to index.html)
│   ├── SteamApiProxyController.kt # Proxies Steam API (adds API key)
│   └── MockSteamApiController.kt  # Mock Steam API for testing
└── service/                      # Business logic (if needed)

src/main/resources/
├── application.properties        # Spring configuration
└── static-content/               # Static assets (favicons, etc.)

src/test/kotlin/                  # Integration tests
```

## Key Components

### SteambansApplication.kt
- Main entry point with `@SpringBootApplication`
- Enables component scanning and auto-configuration
- JSR305 strict mode enabled for null-safety

### IndexController
- Handles SPA routing (forwards all non-API paths to `index.html`)
- Returns `forward:/index.html` for client-side routing
- Simple, no business logic

### SteamApiProxyController
- Active when `test` and `mock` profiles are NOT enabled
- Proxies all `/steamapi/**` requests to Steam Web API
- Automatically adds `STEAM_API_KEY` query parameter
- Handles errors and returns appropriate HTTP status codes
- Uses `RestTemplate` with retry logic

### MockSteamApiController
- Active when `test` or `mock` profile is enabled
- Provides realistic mock data for testing
- Implements subset of Steam API endpoints
- Single test profile: "Gabe Newell" with friends
- See [MOCK_BACKEND.md](../../../../docs/MOCK_BACKEND.md) for details

### RetryConfig
- Configures exponential backoff for Steam API calls
- Retries on network errors, timeouts, and 5xx responses
- Max 3 retries with exponential backoff

## Configuration

### Environment Variables
- `STEAM_API_KEY` - Steam Web API key (required for production)
- `SPRING_PROFILES_ACTIVE` - Active profile (`dev`, `prod`, `mock`, `test`)

### Profiles
- **dev** - Development with Vite dev server on port 3000
- **prod** - Production, serves bundled static assets
- **mock** - Testing without API key (uses MockSteamApiController)
- **test** - Integration tests (uses MockSteamApiController)

### application.properties
```properties
# Server configuration
server.port=8080

# Logging
logging.level.com.isycat.steambans=DEBUG

# Static resources (production build)
spring.web.resources.static-locations=classpath:/static/
```

## Development Workflow

### Running Backend
```bash
# With real API key
export STEAM_API_KEY=your-key-here
./gradlew bootRun

# With mock backend (no API key needed)
./gradlew bootRunWithMockSteamApi
# Alternative: SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun

# Combined dev (backend + frontend)
export STEAM_API_KEY=your-key-here
./gradlew dev

# Combined dev with mock Steam API (no API key needed)
./gradlew devWithMockSteamApi
```

Backend runs on http://localhost:8080

### Building
```bash
# Build JAR
./gradlew build

# Run JAR
java -jar build/libs/steambans-0.0.1-SNAPSHOT.jar
```

### Testing
```bash
# Run tests
./gradlew test

# Run specific test
./gradlew test --tests SteambansApplicationTests
```

## Common Tasks

### Adding a New Controller
1. Create class in `src/main/kotlin/com/isycat/steambans/controller/`
2. Annotate with `@RestController` or `@Controller`
3. Add `@RequestMapping` for base path
4. Use constructor injection for dependencies

```kotlin
@RestController
@RequestMapping("/api/custom")
class CustomController(
    private val someService: SomeService,
) {
    @GetMapping("/endpoint")
    fun getEndpoint(): ResponseEntity<String> {
        return ResponseEntity.ok("response")
    }
}
```

### Adding a New Service
1. Create class in `src/main/kotlin/com/isycat/steambans/service/`
2. Annotate with `@Service`
3. Use constructor injection for dependencies
4. Keep business logic here, not in controllers

```kotlin
@Service
class SomeService {
    fun doSomething(): Result {
        // Business logic
        return Result()
    }
}
```

### Adding Configuration
1. Create class in `src/main/kotlin/com/isycat/steambans/config/`
2. Annotate with `@Configuration`
3. Use `@Bean` for bean definitions
4. Use `@ConfigurationProperties` for external config

```kotlin
@Configuration
class SomeConfig {
    @Bean
    fun someBean(): SomeBean {
        return SomeBean()
    }
}
```

### Adding Profile-Specific Beans
Use `@Profile` annotation:

```kotlin
@Service
@Profile("!test", "!mock")  // Active when NOT test or mock
class ProductionService { }

@Service
@Profile("test", "mock")  // Active when test OR mock
class MockService { }
```

### Adding Dependencies
Edit `build.gradle.kts`:

```kotlin
dependencies {
    implementation("group:artifact:version")
    testImplementation("group:artifact:version")
}
```

Then run `./gradlew build` to download dependencies.

## Testing

### Integration Tests
- Location: `src/test/kotlin/`
- Use `@SpringBootTest` for full application context
- Use `@TestPropertySource` for test-specific properties
- Use `@ActiveProfiles("test")` to enable mock backend

```kotlin
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = ["steam.api.key=test-key"])
@ActiveProfiles("test")
class SomeTest {
    @Autowired
    private lateinit var someComponent: SomeComponent

    @Test
    fun testSomething() {
        // Test logic
    }
}
```

### Mock Backend Testing
- Use `SPRING_PROFILES_ACTIVE=mock` for manual testing
- Automatically enabled for automated tests
- Visit http://localhost:8080/gabelogannewell to test
- See [MOCK_BACKEND.md](../../../../docs/MOCK_BACKEND.md) for details

## API Endpoints

### Steam API Proxy
- `GET /steamapi/**` - Proxies to Steam Web API
- Automatically adds `key` query parameter
- Handles errors and returns appropriate status codes

### SPA Routing
- `GET /` - Serves `index.html`
- `GET /{path:[^\\.]*}` - Forwards to `index.html` for client-side routing
- Excludes paths with file extensions (static assets)

## Error Handling

### HTTP Status Codes
- **200 OK** - Success
- **400 Bad Request** - Invalid input
- **404 Not Found** - Resource not found
- **500 Internal Server Error** - Server error
- **502 Bad Gateway** - Steam API error
- **503 Service Unavailable** - Temporary issue (retry)

### Retry Logic
- Automatic retry on network errors, timeouts, 5xx responses
- Exponential backoff: 1s, 2s, 4s
- Max 3 retries
- Configured in `RetryConfig.kt`

## Security

### API Key Management
- Never commit `STEAM_API_KEY` to git
- Use environment variables
- Backend adds API key to requests (frontend never sees it)
- Validate API key format before use

### CORS
- Not needed (SPA served from same origin)
- If needed, configure in `@Configuration` with `CorsRegistry`

### Input Validation
- Validate Steam IDs before proxying
- Sanitize user inputs
- Use parameterized queries (if database is added)

## Performance

### Optimization Tips
- Use `@Cacheable` for expensive operations
- Keep controllers thin
- Use lazy loading for heavy beans
- Profile with JVM tools (VisualVM, JProfiler)

### JVM Tuning
Production JVM flags (in Jib configuration):
```kotlin
jvmFlags = listOf("-Xms256m", "-Xmx512m")
```

Adjust based on load and memory requirements.

## Docker

### Building Image
```bash
# Local build
./gradlew jibDockerBuild

# Build and push to registry
./gradlew jib
```

### Running Container
```bash
docker run -p 8080:8080 -e STEAM_API_KEY=your-key-here steambans:latest
```

### Configuration
Edit `build.gradle.kts` `jib` block:
```kotlin
jib {
    to {
        image = "registry/image-name"
    }
    container {
        jvmFlags = listOf("-Xms256m", "-Xmx512m")
        ports = listOf("8080")
    }
}
```

## Troubleshooting

### Port Already in Use
Change port in `application.properties`:
```properties
server.port=8081
```

### API Key Issues
1. Verify `STEAM_API_KEY` is set: `echo $STEAM_API_KEY`
2. Check API key is valid at https://steamcommunity.com/dev/apikey
3. Use mock backend for testing: `SPRING_PROFILES_ACTIVE=mock`

### Build Failures
1. Check Java version: `java -version` (must be 17+)
2. Clean build: `./gradlew clean build`
3. Clear Gradle cache: `rm -rf ~/.gradle/caches/`

### Test Failures
1. Ensure test profile is active
2. Check mock backend is working
3. Run with verbose logging: `./gradlew test --info`

## External Resources
- [Spring Boot Documentation](https://spring.io/projects/spring-boot)
- [Kotlin Documentation](https://kotlinlang.org/docs/home.html)
- [Spring Retry](https://github.com/spring-projects/spring-retry)
- [Steam Web API](https://steamcommunity.com/dev)
