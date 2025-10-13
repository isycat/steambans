# IntelliJ IDEA Development Setup

## Quick Start (1-Click Run)

### Step 1: Spring Boot Configuration

1. **Run > Edit Configurations...**
2. IntelliJ should auto-detect Spring Boot app
3. If not, click **+** → **Spring Boot**
4. Configure:
   - **Name**: `Backend (Spring Boot)`
   - **Main class**: `com.isycat.steambans.SteambansApplicationKt`
   - **Environment variables**: `STEAM_API_KEY=your-key-here`

### Step 2: Frontend Dev Server Configuration

1. **Run > Edit Configurations...**
2. Click **+** → **Gradle**
3. Configure:
   - **Name**: `Frontend Dev Server`
   - **Gradle project**: steambans
   - **Tasks**: `frontendDev`

### Step 3: Compound Configuration

1. **Run > Edit Configurations...**
2. Click **+** → **Compound**
3. Configure:
   - **Name**: `Steam Bans Dev (Full Stack)`
   - Add both configurations: Backend + Frontend
4. Click **OK**

### Step 4: Run

1. Select **Steam Bans Dev (Full Stack)**
2. Click **Run** (or `Shift+F10`)
3. Wait for servers to start:
   - Backend: http://localhost:8080
   - Frontend: http://localhost:3000
4. Open http://localhost:3000

## How It Works

**Development**:
- Frontend (Vite) on port 3000 with HMR
- Backend (Spring Boot) on port 8080
- Vite proxies `/steamapi/*` to backend
- Frontend changes auto-refresh

**Production**:
- Frontend bundled to `src/main/resources/static/`
- Spring Boot serves on port 8080
- Single JAR deployment

## Debugging

**Frontend**:
1. Chrome DevTools (`F12`)
2. **Sources** tab for breakpoints
3. Use React DevTools extension

**Backend**:
1. IntelliJ debugger with Spring Boot config
2. Set breakpoints in Kotlin files
3. **Debug** → Run in Debug mode

## Common Issues

**Port Already in Use**:
- Backend (8080): Change in `application.properties`: `server.port=8081`
- Frontend (3000): Change in `vite.config.ts`: `server.port: 3001`

**Frontend Not Updating**:
1. Clear browser cache (`Ctrl+Shift+R`)
2. Check Vite server running in Terminal
3. Check browser console for errors

**Backend API Errors**:
1. Verify `STEAM_API_KEY` is set
2. Check backend on port 8080
3. Verify proxy in `vite.config.ts`

**Ghost Processes**:
Gradle tasks include cleanup. If processes remain:
1. Stop all from IntelliJ Run tool window
2. Kill manually:
   - Windows: `taskkill /F /IM node.exe`
   - Unix: `pkill -f "vite"`
3. Check ports before restarting:
   - Windows: `netstat -ano | findstr :8080`
   - Unix: `lsof -i :8080`

## Tips

- Use `Ctrl+Space` for autocomplete
- Split screen: code left, browser right
- Enable "Preserve log" in Chrome DevTools
- **File → Invalidate Caches** if file watching issues occur

