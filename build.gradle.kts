import java.util.concurrent.TimeUnit

plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.jetbrains.compose) apply false
}

allprojects {
    group = "com.isycat"
    version = "2.0.0"

    repositories {
        mavenCentral()
        google()
    }
}

val hostOs = System.getProperty("os.name").lowercase()
val isWindows = hostOs.contains("windows")
val isLinux = hostOs.contains("linux")

val hostBackendLinkTask = when {
    isWindows -> ":backend:linkReleaseExecutableMingwX64"
    isLinux -> ":backend:linkReleaseExecutableLinuxX64"
    else -> ":backend:linkReleaseExecutableLinuxX64"
}

val hostBackendBinaryPath = when {
    isWindows -> "backend/build/bin/mingwX64/releaseExecutable/steambans-backend.exe"
    else -> "backend/build/bin/linuxX64/releaseExecutable/steambans-backend.kexe"
}

val stageStaticAssets by tasks.registering(Sync::class) {
    group = "build"
    description = "Copies the compiled Compose HTML frontend into build/dist/static"
    dependsOn(":frontend:jsBrowserDistribution")
    from(project(":frontend").layout.buildDirectory.dir("dist/js/productionExecutable"))
    into(layout.buildDirectory.dir("dist/static"))
}

val bundleApp by tasks.registering(Copy::class) {
    group = "build"
    description = "Builds the native backend binary and Compose HTML frontend into build/dist"
    dependsOn(stageStaticAssets, hostBackendLinkTask)
    from(file(hostBackendBinaryPath))
    into(layout.buildDirectory.dir("dist"))
}

fun registerRunBackendTask(
    name: String,
    descriptionText: String,
    extraEnv: Map<String, String> = emptyMap(),
    extraArgs: List<String> = emptyList(),
) = tasks.register<Exec>(name) {
    group = "application"
    description = descriptionText
    dependsOn(bundleApp)
    workingDir = layout.buildDirectory.dir("dist").get().asFile
    val exeName = if (isWindows) "steambans-backend.exe" else "./steambans-backend.kexe"
    commandLine(listOf(File(workingDir, exeName).absolutePath) + extraArgs)
    environment("STATIC_DIR", File(workingDir, "static").absolutePath)
    extraEnv.forEach { (k, v) -> environment(k, v) }
}

registerRunBackendTask(
    name = "runBackend",
    descriptionText = "Builds and runs the native backend with real Steam API (requires STEAM_API_KEY)",
)

registerRunBackendTask(
    name = "runBackendWithMockSteamApi",
    descriptionText = "Builds and runs the native backend with built-in mock Steam API (no API key required)",
    extraEnv = mapOf("MOCK_STEAM_API" to "true"),
)

registerRunBackendTask(
    name = "runFakeSteamApi",
    descriptionText = "Runs the standalone Fake Steam API server for black-box testing",
    extraArgs = listOf("--fake-steam-api"),
)

tasks.register("frontendDev") {
    group = "application"
    description = "Runs the Compose HTML frontend webpack dev server on port 3000"
    dependsOn(":frontend:jsBrowserDevelopmentRun")
}

fun registerCombinedDevTask(taskName: String, backendTask: String, descriptionText: String) {
    tasks.register(taskName) {
        group = "application"
        description = descriptionText

        doLast {
            val gradlew = if (isWindows) "gradlew.bat" else "./gradlew"
            val backendProcess = ProcessBuilder(gradlew, backendTask, "--console=plain")
                .directory(project.projectDir)
                .redirectErrorStream(true)
                .start()
            val frontendProcess = ProcessBuilder(gradlew, "frontendDev", "--console=plain")
                .directory(project.projectDir)
                .redirectErrorStream(true)
                .start()

            val processes = listOf(backendProcess, frontendProcess)
            fun killAll() {
                processes.forEach { process ->
                    val pid = process.pid()
                    runCatching {
                        if (isWindows) {
                            Runtime.getRuntime()
                                .exec(arrayOf("taskkill", "/F", "/T", "/PID", pid.toString()))
                                .waitFor(3, TimeUnit.SECONDS)
                        } else {
                            Runtime.getRuntime().exec(arrayOf("kill", "-TERM", pid.toString()))
                                .waitFor(1, TimeUnit.SECONDS)
                        }
                        process.destroyForcibly()
                    }
                }
            }

            val shutdownHook = Thread { killAll() }
            Runtime.getRuntime().addShutdownHook(shutdownHook)

            val beReader = Thread {
                runCatching {
                    backendProcess.inputStream.bufferedReader().forEachLine { println("[BE] $it") }
                }
            }
            val feReader = Thread {
                runCatching {
                    frontendProcess.inputStream.bufferedReader().forEachLine { println("[FE] $it") }
                }
            }
            beReader.start()
            feReader.start()

            try {
                while (backendProcess.isAlive || frontendProcess.isAlive) {
                    if (Thread.currentThread().isInterrupted) {
                        killAll()
                        break
                    }
                    Thread.sleep(500)
                }
            } finally {
                runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
            }
        }
    }
}

registerCombinedDevTask(
    taskName = "dev",
    backendTask = "runBackend",
    descriptionText = "Runs native backend (8080) and Compose HTML dev server (3000) together",
)

registerCombinedDevTask(
    taskName = "devWithMockSteamApi",
    backendTask = "runBackendWithMockSteamApi",
    descriptionText = "Runs mock native backend (8080) and Compose HTML dev server (3000) together",
)
