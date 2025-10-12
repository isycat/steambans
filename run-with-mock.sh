#!/bin/bash

# Run steambans with mock Steam API backend
# This allows testing without a real Steam API key

echo "Starting steambans with mock Steam backend..."
echo "No Steam API key required!"
echo ""
echo "Once started, visit:"
echo "  http://localhost:8080/gabelogannewell"
echo ""
echo "Test profile: Gabe Newell (76561197960287930)"
echo "  - No bans on primary account"
echo "  - 5 friends with varying ban statuses"
echo "  - 2 VAC bans, 1 Game ban, 2 clean accounts"
echo ""
echo "Press Ctrl+C to stop the server"
echo ""

SPRING_PROFILES_ACTIVE=mock ./gradlew bootRun
