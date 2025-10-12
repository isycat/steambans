# Mock Steam Backend

This document describes the mock Steam API backend implementation for testing purposes.

## Overview

The mock backend provides a minimal, realistic Steam API implementation that allows testing the application without requiring:
- A real Steam API key
- Network connectivity to Steam servers
- Rate limiting concerns

## Activation

The mock backend is activated using Spring profiles:

### In Tests
Tests automatically use the `test` profile which activates the mock backend:

```kotlin
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = ["steam.api.key=test-key"])
@ActiveProfiles("test")
class SteambansApplicationTests { ... }
```

### Running Locally with Mock Backend

```bash
# Using Gradle
SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun

# Or using the JAR
java -jar build/libs/steambans-0.0.1-SNAPSHOT.jar --spring.profiles.active=mock
```

## Mock Data

The mock backend provides data for the following test profile:

### Primary Test Account
- **Name**: Gabe Newell
- **Vanity URL**: `gabelogannewell`
- **SteamID64**: `76561197960287930`
- **Ban Status**: No bans
- **Account Created**: September 12, 2003

### Friends List (5 friends)

1. **Test Friend 1** (`76561197960265729`)
   - No bans
   
2. **Test Friend 2** (`76561197960265730`)
   - VAC banned (1 ban)
   - Days since last ban: 365

3. **Test Friend 3** (`76561197960265731`)
   - Game banned (2 bans)
   - Days since last ban: 180

4. **Test Friend 4** (`76561197960265732`)
   - No bans

5. **Test Friend 5** (`76561197960265733`)
   - VAC banned (1 ban)
   - Days since last ban: 365

## Supported Endpoints

The mock backend implements the following Steam API endpoints:

### 1. Resolve Vanity URL
```
GET /steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl={name}
```
Returns the SteamID64 for the vanity name `gabelogannewell`.

### 2. Get Player Summaries
```
GET /steamapi/ISteamUser/GetPlayerSummaries/v0002/?steamids={ids}
```
Returns player profile information for the test account and friends.

### 3. Get Player Bans
```
GET /steamapi/ISteamUser/GetPlayerBans/v1/?steamids={ids}
```
Returns ban information for the test account and friends.

### 4. Get Friends List
```
GET /steamapi/ISteamUser/GetFriendList/v0001/?steamid={id}&relationship=friend
```
Returns the friends list for the test account. Returns 401 for other Steam IDs (simulating private friends list).

## Testing Examples

### Test Vanity URL Resolution
```bash
curl http://localhost:8080/steamapi/ISteamUser/ResolveVanityURL/v0001/?vanityurl=gabelogannewell
```

### Test Profile Loading
Visit: http://localhost:8080/gabelogannewell

Or directly: http://localhost:8080/76561197960287930

### Expected Results
- Profile displays "Gabe Newell" with "No Bans" status
- Friends list shows 5 friends
- 2 friends marked with "VAC" badge (red)
- 1 friend marked with "Game Ban" badge (yellow)
- 2 friends with no bans

## Implementation Details

### Controller Location
`src/main/kotlin/com/isycat/steambans/controller/MockSteamApiController.kt`

### Profile Activation
- **MockSteamApiController**: Active when `test` or `mock` profile is enabled
- **SteamApiProxyController**: Active when `test` and `mock` profiles are NOT enabled

This ensures only one controller handles the `/steamapi` endpoints at a time.

### Configuration
The mock backend requires no special configuration. It works without a Steam API key.

## Limitations

The mock backend is intentionally minimal and only supports:
- The single test profile (Gabe Newell)
- Its 5 friends
- Basic vanity URL resolution for `gabelogannewell`

Any other Steam IDs will return empty results or error responses.

## Use Cases

1. **Automated Testing**: GitHub Actions and CI/CD pipelines can run tests without Steam API credentials
2. **Local Development**: Developers can test the UI without setting up a Steam API key
3. **Pull Request Verification**: Copilot agents can verify UI changes work correctly
4. **Integration Tests**: Backend and frontend integration can be tested reliably

## Future Enhancements

If more comprehensive testing is needed, consider:
- Adding more test profiles with different ban scenarios
- Supporting configurable mock data via JSON files
- Adding error simulation for testing error handling
- Supporting more Steam IDs for broader test coverage

However, the current minimal implementation meets the stated goal: providing a simple method for verifying changes work correctly.
