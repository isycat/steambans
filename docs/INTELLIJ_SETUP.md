# IntelliJ IDEA Development Setup

## Quick Start (1-Click Run)

### Step 1: Create Spring Boot Run Configuration

1. Open **Run > Edit Configurations...**
2. IntelliJ should auto-detect the Spring Boot application
3. If not, click **+** → **Spring Boot**
4. Configure:
   - **Name**: `Backend (Spring Boot)`
   - **Main class**: `com.isycat.steambans.SteambansApplicationKt`
   - **Environment variables**: `STEAM_API_KEY=your-key-here`
   - **Active profiles**: `dev` (optional, already set in application-dev.properties)

### Step 2: Create Frontend Dev Server Configuration

1. In **Run > Edit Configurations...**
2. Click **+** → **Gradle**
3. Configure:
   - **Name**: `Frontend Dev Server`
   - **Gradle project**: steambans
   - **Tasks**: `frontendDev`
   - **Arguments**: (leave empty)

### Step 3: Create Compound Configuration

1. In **Run > Edit Configurations...**
2. Click **+** → **Compound**
3. Configure:
   - **Name**: `Steam Bans Dev (Full Stack)`
   - Click **+** to add both configurations:
     - Add `Backend (Spring Boot)`
     - Add `Frontend Dev Server`
4. Click **OK**

### Step 4: Run

1. Select **Steam Bans Dev (Full Stack)** from the run configuration dropdown
2. Click the **Run** button (or press `Shift+F10`)
3. Wait for both servers to start:
   - Backend: `http://localhost:8080`
   - Frontend: `http://localhost:3000`
4. Open `http://localhost:3000` in your browser

## How It Works

### Development Mode
- **Frontend (Vite)**: Runs on port 3000 with Hot Module Replacement (HMR)
- **Backend (Spring Boot)**: Runs on port 8080 with API endpoints
- **Proxy**: Vite proxies `/steamapi/*` requests to backend
- **Live Reload**: Changes to frontend code auto-refresh in browser
- **Backend Changes**: Require restart (use Spring Boot DevTools for faster reloads)

### Production Mode
- Frontend is built and bundled into `src/main/resources/static/dist/`
- Spring Boot serves everything on port 8080
- Single JAR deployment

## Debugging

### Frontend Debugging
1. Open Chrome DevTools (`F12`)
2. Go to **Sources** tab
3. Set breakpoints in TypeScript files (source maps enabled)
4. Use **React DevTools** browser extension for component inspection

### Backend Debugging
1. Use IntelliJ's debugger with the Spring Boot configuration
2. Set breakpoints in Kotlin files
3. Debug → Run 'Backend (Spring Boot)' in Debug mode

## Common Issues

### Port Already in Use
- Backend (8080): Change in `application.properties`: `server.port=8081`
- Frontend (3000): Change in `vite.config.ts`: `server.port: 3001`

### Frontend Not Updating
1. Clear browser cache (`Ctrl+Shift+R`)
2. Check Vite dev server is running in Terminal
3. Look for errors in browser console

### Backend API Errors
1. Check `STEAM_API_KEY` environment variable is set
2. Verify backend is running on port 8080
3. Check proxy configuration in `vite.config.ts`

### Ghost Processes After Stopping
The Gradle tasks have been configured to properly clean up all child processes when stopped. If you still encounter ghost processes (node, vite, esbuild, or java processes left running):

1. **Stop all tasks** from IntelliJ's Run tool window
2. **Manually kill processes** if needed:
   - On Windows: `taskkill /F /IM node.exe` and `taskkill /F /IM java.exe`
   - On Unix: `pkill -f "vite"` and `pkill -f "bootRun"`
3. **Check for port conflicts** before starting again:
   - Port 8080 (backend): `netstat -ano | findstr :8080` (Windows) or `lsof -i :8080` (Unix)
   - Port 3000 (frontend): `netstat -ano | findstr :3000` (Windows) or `lsof -i :3000` (Unix)

The task implementations now include:
- Shutdown hooks that kill entire process trees
- Interrupt handling for proper cleanup when stopped from IntelliJ
- Platform-specific process cleanup (taskkill on Windows, kill on Unix)

## File Watching

IntelliJ automatically watches files. If you experience issues:
1. **File → Invalidate Caches / Restart**
2. Check `.gitignore` excludes `node_modules/` and `dist/`
3. Ensure TypeScript service is enabled in **Settings → Languages & Frameworks → TypeScript**

## Tips

- Use **Ctrl+Space** for autocomplete in TypeScript files
- IntelliJ provides inline type hints for TypeScript
- Split screen: Code on left, browser on right for instant feedback
- Use React DevTools to inspect component state and props
- Enable "Preserve log" in Chrome DevTools for debugging API calls
