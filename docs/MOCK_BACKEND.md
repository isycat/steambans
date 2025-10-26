# Mock Steam Backend

Mock Steam API implementation for testing without API key or network connectivity.

## Overview

Provides minimal, realistic Steam API responses for testing:
- No Steam API key required
- No network connectivity needed
- No rate limiting concerns

## Activation

**Tests**: Automatically use `test` profile

```kotlin
@SpringBootTest(webEnvironment = RANDOM_PORT)
@TestPropertySource(properties = ["steam.api.key=test-key"])
@ActiveProfiles("test")
class SteambansApplicationTests { ... }
```

**Local Development**:

```bash
# Using dedicated Gradle task (recommended)
./gradlew bootRunWithMockSteamApi

# Using environment variable with Gradle
SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun

# Combined backend and frontend with mock API
./gradlew devWithMockSteamApi

# Using JAR
java -jar build/libs/steambans-0.0.1-SNAPSHOT.jar --spring.profiles.active=mock
```

## Mock Data

**Primary Test Account**:
- Name: Gabe Newell
- Vanity URL: `gabelogannewell`
- SteamID64: `76561197960287930`
- Status: No bans
- Created: September 12, 2003

**Friends (5 total)**:
1. Test Friend 1 - No bans
2. Test Friend 2 - VAC banned (1 ban, 365 days ago)
3. Test Friend 3 - Game banned (2 bans, 180 days ago)
4. Test Friend 4 - No bans
5. Test Friend 5 - VAC banned (1 ban, 365 days ago)

## Supported Endpoints

All under `/steamapi` prefix:

1. **Resolve Vanity URL**: `/ISteamUser/ResolveVanityURL/v0001/?vanityurl={name}`
2. **Player Summaries**: `/ISteamUser/GetPlayerSummaries/v0002/?steamids={ids}`
3. **Player Bans**: `/ISteamUser/GetPlayerBans/v1/?steamids={ids}`
4. **Friends List**: `/ISteamUser/GetFriendList/v0001/?steamid={id}&relationship=friend`

## Testing

Visit http://localhost:8080/gabelogannewell (or use SteamID64 directly)

**Expected**:
- Profile: "Gabe Newell" with "No Bans"
- 5 friends: 2 with VAC badges, 1 with Game Ban badge, 2 clean

## Implementation

**Location**: `src/main/kotlin/com/isycat/steambans/controller/MockSteamApiController.kt`

**Profile Activation**:
- `MockSteamApiController`: Active when `test` or `mock` profile enabled
- `SteamApiProxyController`: Active when `test` and `mock` NOT enabled

Only one controller handles `/steamapi` endpoints at a time. No Steam API key needed.

## Limitations

Minimal by design:
- Single test profile (Gabe Newell)
- 5 friends
- Vanity URL: `gabelogannewell` only

Other Steam IDs return empty/error responses.

## Use Cases

- Automated testing (CI/CD, GitHub Actions)
- Local development without API key
- Pull request verification
- Integration testing

