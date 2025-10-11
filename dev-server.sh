#!/bin/bash

# Colors for output
BLUE='\033[0;34m'
GREEN='\033[0;32m'
NC='\033[0m' # No Color

# Trap to kill all child processes when script exits
trap 'kill $(jobs -p) 2>/dev/null' EXIT

# Start backend in background and prefix output
./gradlew bootRun --console=plain 2>&1 | while IFS= read -r line; do
    echo -e "${BLUE}[BE]${NC} $line"
done &

# Start frontend dev server in background and prefix output
./gradlew frontendDev --console=plain 2>&1 | while IFS= read -r line; do
    echo -e "${GREEN}[FE]${NC} $line"
done &

# Wait for all background processes
wait
