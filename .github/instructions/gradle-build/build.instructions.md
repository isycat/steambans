# Build Configuration Instructions

## Overview
Gradle build system (Kotlin DSL) that manages both backend and frontend builds, including Node.js/npm.

## Technology Stack
- **Gradle 8.5+** - Build automation tool
- **Kotlin DSL** - Type-safe build scripts
- **Node Gradle Plugin 7.0.2** - Manages Node.js/npm
- **Spring Boot Gradle Plugin 3.2.1** - Spring Boot support
- **Jib 3.4.0** - Containerization without Docker daemon

## Key Files

### build.gradle.kts
Main build configuration file with:
- Plugin declarations
- Dependency management
- Custom tasks (dev, frontendDev, frontendBuild)
- Jib Docker configuration
- Node.js/npm configuration

### settings.gradle.kts
Project settings:
- Root project name
- Multi-module configuration (if needed)

### gradle.properties
Gradle configuration:
- JVM settings
- Build performance tuning

### package.json
Frontend dependencies and npm scripts:
- React, TypeScript, Vite dependencies
- Build scripts (dev, build, preview)

## Gradle Tasks

### Development Tasks
```bash
# Run both backend and frontend together (recommended)
./gradlew dev

# Run both with mock Steam API (no API key needed)
./gradlew devWithMockSteamApi

# Run backend only
./gradlew bootRun

# Run backend with mock Steam API (no API key needed)
./gradlew bootRunWithMockSteamApi

# Run frontend dev server only
./gradlew frontendDev
```

### Build Tasks
```bash
# Full production build
./gradlew build

# Clean build artifacts
./gradlew clean

# Build frontend only
./gradlew frontendBuild

# Install npm dependencies
./gradlew npmInstall
```

### Test Tasks
```bash
# Run all tests
./gradlew test

# Run specific test class
./gradlew test --tests ClassName

# Run tests with detailed output
./gradlew test --info
```

### Docker Tasks
```bash
# Build Docker image locally
./gradlew jibDockerBuild

# Build and push to registry
./gradlew jib

# Build Docker image as TAR file
./gradlew jibBuildTar
```

### Utility Tasks
```bash
# List all tasks
./gradlew tasks

# List application tasks
./gradlew tasks --group=application

# Show task dependencies
./gradlew help --task taskName
```

## Task Details

### `dev` Task
Runs both backend and frontend in a single terminal:
- Starts Spring Boot backend on port 8080
- Starts Vite dev server on port 3000
- Prefixes output with `[BE]` and `[FE]`
- Handles Ctrl+C gracefully (cleans up all processes)
- Process tree cleanup to prevent ghost processes

**Usage:**
```bash
export STEAM_API_KEY=your-key-here
./gradlew dev
```

For testing without an API key:
```bash
./gradlew devWithMockSteamApi
```

**Implementation:**
- Uses `ProcessBuilder` to spawn backend and frontend processes
- Monitors both processes and streams their output
- Shutdown hook ensures all child processes are killed
- Platform-specific process cleanup (Windows vs Unix)

### `frontendDev` Task
Runs Vite dev server with process cleanup:
- Runs `npm run dev` under the hood
- Proper PATH configuration for npm/node binaries
- Process tree cleanup on exit
- Handles Ctrl+C and task interruption

**Implementation:**
- Adds node binary to PATH before execution
- Sets up shutdown hook for cleanup
- Platform-specific kill commands (taskkill on Windows, kill on Unix)

### `frontendBuild` Task
Builds frontend for production:
- Runs `npm run build` (TypeScript compilation + Vite build)
- Outputs to `src/main/resources/static/`
- Automatically runs before Spring Boot processes resources
- Incremental build support (only rebuilds if source changed)

**Inputs:**
- `src/frontend/`
- `package.json`
- `package-lock.json`

**Outputs:**
- `src/main/resources/static/`

### `bootRun` Task
Runs Spring Boot application:
- Provided by Spring Boot Gradle Plugin
- Uses application classpath
- Picks up environment variables
- Hot reload support (if configured)

### `bootRunWithMockSteamApi` Task
Runs Spring Boot backend with mock Steam API:
- Same as `bootRun` but with `SPRING_PROFILES_ACTIVE=mock` set automatically
- No Steam API key required
- Useful for testing and development without external dependencies
- Visit http://localhost:8080/gabelogannewell to test

### `devWithMockSteamApi` Task
Runs both backend and frontend with mock Steam API:
- Same as `dev` task but with mock Steam API enabled
- No Steam API key required
- Backend runs with `SPRING_PROFILES_ACTIVE=mock`
- Frontend runs on port 3000 with HMR
- Backend runs on port 8080
- Perfect for development and testing without Steam API key

## Node.js Configuration

### Node Gradle Plugin
Automatically downloads and manages Node.js/npm:
```kotlin
node {
    version.set("20.11.0")
    npmVersion.set("10.2.4")
    download.set(true)  // Auto-download if not present
    nodeProjectDir.set(file("${project.projectDir}"))
}
```

**Benefits:**
- No manual Node.js installation needed
- Consistent versions across environments
- Isolated from system Node.js

**Location:**
- Downloaded to `.gradle/nodejs/`
- Not committed to git

### npm Tasks
All npm commands run through Gradle:
```bash
# Install dependencies
./gradlew npmInstall

# Install a package
./gradlew npm_install_package-name

# Run any npm script
./gradlew npm_run_<script>
```

## Dependency Management

### Backend Dependencies
Managed in `build.gradle.kts`:
```kotlin
dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
}
```

Spring Boot BOM manages versions automatically.

### Frontend Dependencies
Managed in `package.json`:
```json
{
  "dependencies": {
    "react": "^18.2.0",
    "react-dom": "^18.2.0"
  },
  "devDependencies": {
    "@vitejs/plugin-react": "^4.2.1",
    "typescript": "^5.3.3",
    "vite": "^5.0.8"
  }
}
```

### Adding Dependencies

**Backend:**
1. Edit `build.gradle.kts`
2. Add dependency to `dependencies {}` block
3. Run `./gradlew build`

**Frontend:**
1. Run `./gradlew npm_install_package-name` (or manually edit `package.json`)
2. Run `./gradlew npmInstall` to ensure lock file is updated

## Docker Configuration (Jib)

### Jib Plugin
Builds container images without Docker daemon:
```kotlin
jib {
    to {
        image = "registry/image-name"
        tags = setOf("latest", version.toString())
    }
    container {
        jvmFlags = listOf("-Xms256m", "-Xmx512m")
        ports = listOf("8080")
        environment = mapOf(
            "SPRING_PROFILES_ACTIVE" to "prod"
        )
    }
}
```

**Benefits:**
- No Docker installation needed for build
- Fast incremental builds
- Optimized layering for caching

### Building Images
```bash
# Local Docker image
./gradlew jibDockerBuild

# Push to registry (configure registry first)
./gradlew jib

# TAR file
./gradlew jibBuildTar
```

### Registry Configuration
Edit registry in `build.gradle.kts`:
```kotlin
jib {
    to {
        image = "gcr.io/project/image-name"
        credHelper {
            helper = "gcloud"  // or "ecr-login", etc.
        }
    }
}
```

## Build Performance

### Gradle Daemon
Speeds up builds by keeping Gradle in memory:
```bash
# Enabled by default
./gradlew build

# Disable for CI/CD
./gradlew build --no-daemon
```

### Build Cache
Reuses outputs from previous builds:
```bash
# Enable build cache
./gradlew build --build-cache
```

Configure in `gradle.properties`:
```properties
org.gradle.caching=true
```

### Parallel Execution
Run tasks in parallel:
```properties
org.gradle.parallel=true
org.gradle.workers.max=4
```

### Configuration Cache (Experimental)
Speeds up configuration phase:
```bash
./gradlew build --configuration-cache
```

## Common Build Tasks

### Clean Build
```bash
./gradlew clean build
```

Removes:
- `build/` directory
- `src/main/resources/static/` (frontend build)
- `node_modules/` (if clean task is configured)

### Incremental Build
```bash
./gradlew build
```

Only rebuilds changed files.

### Continuous Build
```bash
./gradlew build --continuous
```

Watches files and rebuilds on change.

## Troubleshooting

### Gradle Daemon Issues
```bash
# Stop daemon
./gradlew --stop

# Check daemon status
./gradlew --status

# Run without daemon
./gradlew build --no-daemon
```

### Dependency Resolution Issues
```bash
# Refresh dependencies
./gradlew build --refresh-dependencies

# Clear dependency cache
rm -rf ~/.gradle/caches/
```

### Node.js Issues
```bash
# Clear node installation
rm -rf .gradle/nodejs/

# Re-download node
./gradlew npmInstall
```

### Build Performance Issues
1. Enable Gradle daemon
2. Enable parallel execution
3. Increase JVM heap: `org.gradle.jvmargs=-Xmx2g`
4. Use build cache: `org.gradle.caching=true`

### Process Cleanup Issues
If processes don't stop properly:

**Windows:**
```bash
taskkill /F /IM node.exe
taskkill /F /IM java.exe
```

**Unix:**
```bash
pkill -f "vite"
pkill -f "steambans"
```

Check ports:
```bash
# Windows
netstat -ano | findstr :8080
netstat -ano | findstr :3000

# Unix
lsof -i :8080
lsof -i :3000
```

## CI/CD Integration

### GitHub Actions Example
```yaml
- name: Setup Java
  uses: actions/setup-java@v4
  with:
    java-version: '17'
    distribution: 'temurin'

- name: Build with Gradle
  run: ./gradlew build --no-daemon

- name: Run tests
  run: ./gradlew test --no-daemon
```

### Environment Variables
Required for production builds:
- `STEAM_API_KEY` - Steam Web API key

Optional:
- `SPRING_PROFILES_ACTIVE` - Active profile
- `GRADLE_OPTS` - Gradle JVM options

## Gradle Wrapper

### Using the Wrapper
Always use `./gradlew` (Unix) or `gradlew.bat` (Windows):
- Ensures consistent Gradle version
- Auto-downloads if not present
- Version specified in `gradle/wrapper/gradle-wrapper.properties`

### Updating Gradle
```bash
# Update to specific version
./gradlew wrapper --gradle-version=8.5

# Update to latest
./gradlew wrapper --gradle-version=latest
```

Commit updated wrapper files:
- `gradlew`
- `gradlew.bat`
- `gradle/wrapper/gradle-wrapper.properties`
- `gradle/wrapper/gradle-wrapper.jar`

## External Resources
- [Gradle Documentation](https://docs.gradle.org)
- [Gradle Kotlin DSL Primer](https://docs.gradle.org/current/userguide/kotlin_dsl.html)
- [Spring Boot Gradle Plugin](https://docs.spring.io/spring-boot/docs/current/gradle-plugin/reference/htmlsingle/)
- [Jib Plugin Documentation](https://github.com/GoogleContainerTools/jib/tree/master/jib-gradle-plugin)
- [Node Gradle Plugin](https://github.com/node-gradle/gradle-node-plugin)
