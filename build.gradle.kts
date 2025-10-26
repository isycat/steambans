import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.util.concurrent.TimeUnit

plugins {
    id("org.springframework.boot") version "3.2.1"
    id("io.spring.dependency-management") version "1.1.4"
    id("com.google.cloud.tools.jib") version "3.4.0"
    id("com.github.node-gradle.node") version "7.0.2"
    kotlin("jvm") version "2.0.0"
    kotlin("plugin.spring") version "2.0.0"
}

group = "com.isycat"
version = "0.0.1-SNAPSHOT"

java {
    sourceCompatibility = JavaVersion.VERSION_17
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.retry:spring-retry")
    implementation("org.springframework:spring-aspects")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<KotlinCompile> {
    compilerOptions {
        freeCompilerArgs.add("-Xjsr305=strict")
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// Node/Frontend configuration
node {
    version.set("20.11.0")
    npmVersion.set("10.2.4")
    download.set(true)
    nodeProjectDir.set(file("${project.projectDir}"))
}

// Frontend build tasks
val npmInstall by tasks.existing(com.github.gradle.node.npm.task.NpmTask::class)

val frontendBuild by tasks.registering(com.github.gradle.node.npm.task.NpmTask::class) {
    dependsOn(npmInstall)
    args.set(listOf("run", "build"))
    inputs.dir("src/frontend")
    inputs.file("package.json")
    inputs.file("package-lock.json")
    outputs.dir("src/main/resources/static")
}

val frontendDev by tasks.registering {
    dependsOn(npmInstall)
    group = "application"
    description = "Runs Vite dev server with proper process cleanup"

    doLast {
        val nodeDir = node.resolvedNodeDir.get().asFile
        val npmExec = if (System.getProperty("os.name").lowercase().contains("windows")) {
            File(nodeDir, "npm.cmd")
        } else {
            File(nodeDir, "bin/npm")
        }

        // Create ProcessBuilder with environment inheritance
        val processBuilder = ProcessBuilder(npmExec.absolutePath, "run", "dev")
            .directory(project.projectDir)
            .redirectErrorStream(true)

        // Inherit environment variables from current process
        val env = processBuilder.environment()
        // Add node bin directory to PATH
        val pathSeparator = if (System.getProperty("os.name").lowercase().contains("windows")) ";" else ":"
        val nodeBinDir = if (System.getProperty("os.name").lowercase().contains("windows")) {
            nodeDir.absolutePath
        } else {
            File(nodeDir, "bin").absolutePath
        }
        val currentPath = env["PATH"] ?: ""
        env["PATH"] = nodeBinDir + pathSeparator + currentPath

        val process = processBuilder.start()

        // Get process PID for tree cleanup
        val pid = process.pid()

        // Function to kill process tree
        fun killProcessTree() {
            println("Stopping Vite dev server and all child processes...")
            try {
                // Kill the entire process tree
                if (System.getProperty("os.name").lowercase().contains("windows")) {
                    // On Windows, use taskkill to kill the process tree
                    Runtime.getRuntime().exec(arrayOf("taskkill", "/F", "/T", "/PID", pid.toString()))
                        .waitFor(3, TimeUnit.SECONDS)
                } else {
                    // On Unix, kill process group
                    // Try graceful shutdown first
                    Runtime.getRuntime().exec(arrayOf("kill", "-TERM", "-$pid"))
                        .waitFor(1, TimeUnit.SECONDS)
                    // Force kill if still running
                    Runtime.getRuntime().exec(arrayOf("kill", "-KILL", "-$pid"))
                        .waitFor(1, TimeUnit.SECONDS)
                }

                // Also try Gradle's built-in destroy
                process.destroy()
                if (!process.waitFor(2, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                }
            } catch (e: Exception) {
                println("Error stopping Vite: ${e.message}")
                // Last resort
                try {
                    process.destroyForcibly()
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        // Add shutdown hook to clean up the entire process tree
        val shutdownHook = Thread { killProcessTree() }
        Runtime.getRuntime().addShutdownHook(shutdownHook)

        // Stream output and check for interruption
        val reader = Thread {
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    println(line)
                }
            } catch (_: Exception) {
                // Process terminated
            }
        }
        reader.start()

        try {
            // Wait for process, checking for interruption periodically
            while (process.isAlive) {
                if (Thread.currentThread().isInterrupted) {
                    println("Task interrupted, stopping Vite...")
                    killProcessTree()
                    break
                }
                Thread.sleep(500)
            }

            // If process terminated normally, get exit code
            if (!Thread.currentThread().isInterrupted) {
                val exitCode = process.waitFor()

                // Remove shutdown hook since process already terminated
                try {
                    Runtime.getRuntime().removeShutdownHook(shutdownHook)
                } catch (_: IllegalStateException) {
                    // Already shutting down, ignore
                }

                if (exitCode != 0 && exitCode != 130) { // 130 = SIGINT (Ctrl+C)
                    throw GradleException("Vite dev server failed with exit code $exitCode")
                }
            }
        } catch (_: InterruptedException) {
            println("Task interrupted, stopping Vite...")
            killProcessTree()
            Thread.currentThread().interrupt() // Restore interrupt status
        }
    }
}

// Combined dev task that runs both backend and frontend
tasks.register("dev") {
    group = "application"
    description = "Runs both backend and frontend development servers in a single terminal"

    doFirst {
        println("Starting development servers...")
        println("Backend will run on: http://localhost:8080")
        println("Frontend will run on: http://localhost:3000")
        println("Press Ctrl+C to stop both servers")
        println("")
    }

    doLast {
        val gradlew = if (System.getProperty("os.name").lowercase().contains("windows")) {
            "gradlew.bat"
        } else {
            "./gradlew"
        }

        val backendProcess = ProcessBuilder(gradlew, "bootRun", "--console=plain")
            .directory(project.projectDir)
            .redirectErrorStream(true)
            .start()

        val frontendProcess = ProcessBuilder(gradlew, "frontendDev", "--console=plain")
            .directory(project.projectDir)
            .redirectErrorStream(true)
            .start()

        // Track all processes and their PIDs for cleanup
        val processes = listOf(
            backendProcess to backendProcess.pid(),
            frontendProcess to frontendProcess.pid()
        )

        // Function to kill all process trees
        fun killAllProcesses() {
            println("Shutting down development servers...")
            processes.forEach { (process, pid) ->
                try {
                    // Kill the entire process tree
                    if (System.getProperty("os.name").lowercase().contains("windows")) {
                        // On Windows, use taskkill to kill process tree
                        Runtime.getRuntime().exec(arrayOf("taskkill", "/F", "/T", "/PID", pid.toString()))
                            .waitFor(3, TimeUnit.SECONDS)
                    } else {
                        // On Unix, kill process group
                        Runtime.getRuntime().exec(arrayOf("kill", "-TERM", "-$pid"))
                            .waitFor(1, TimeUnit.SECONDS)
                        // Force kill if still running
                        Runtime.getRuntime().exec(arrayOf("kill", "-KILL", "-$pid"))
                            .waitFor(1, TimeUnit.SECONDS)
                    }

                    // Also try Gradle's built-in destroy
                    process.destroy()
                    if (!process.waitFor(2, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                    }
                } catch (e: Exception) {
                    println("Error stopping process: ${e.message}")
                }
            }
        }

        // Add shutdown hook to forcibly stop all processes and their children
        val shutdownHook = Thread { killAllProcesses() }
        Runtime.getRuntime().addShutdownHook(shutdownHook)

        // Read output from both processes and prefix
        val backendReader = Thread {
            try {
                backendProcess.inputStream.bufferedReader().forEachLine { line ->
                    println("[BE] $line")
                }
            } catch (_: Exception) {
                // Process terminated, which is expected
            }
        }

        val frontendReader = Thread {
            try {
                frontendProcess.inputStream.bufferedReader().forEachLine { line ->
                    println("[FE] $line")
                }
            } catch (_: Exception) {
                // Process terminated, which is expected
            }
        }

        backendReader.start()
        frontendReader.start()

        try {
            // Wait for both processes, checking for interruption periodically
            while (backendProcess.isAlive || frontendProcess.isAlive) {
                if (Thread.currentThread().isInterrupted) {
                    println("Task interrupted, stopping servers...")
                    killAllProcesses()
                    break
                }
                Thread.sleep(500)
            }

            // If processes terminated normally, check exit codes
            if (!Thread.currentThread().isInterrupted) {
                val backendExit = backendProcess.waitFor()
                val frontendExit = frontendProcess.waitFor()

                // Remove shutdown hook since processes already terminated
                try {
                    Runtime.getRuntime().removeShutdownHook(shutdownHook)
                } catch (_: IllegalStateException) {
                    // Already shutting down, ignore
                }

                if (backendExit != 0 || frontendExit != 0) {
                    // Exclude exit code 130 (SIGINT/Ctrl+C) from errors
                    if ((backendExit != 0 && backendExit != 130) || (frontendExit != 0 && frontendExit != 130)) {
                        throw GradleException("One or more dev servers failed")
                    }
                }
            }
        } catch (_: InterruptedException) {
            println("Task interrupted, stopping servers...")
            killAllProcesses()
            Thread.currentThread().interrupt() // Restore interrupt status
        }
    }
}

// Task to run backend with mock Steam API (no API key needed)
tasks.register("bootRunWithMockSteamApi") {
    group = "application"
    description = "Runs Spring Boot backend with mock Steam API (no API key needed)"

    doFirst {
        println("Starting backend with mock Steam API...")
        println("Backend will run on: http://localhost:8080")
        println("Visit http://localhost:8080/gabelogannewell to test")
        println("Press Ctrl+C to stop")
        println("")
    }

    doLast {
        val gradlew = if (System.getProperty("os.name").lowercase().contains("windows")) {
            "gradlew.bat"
        } else {
            "./gradlew"
        }

        val processBuilder = ProcessBuilder(gradlew, "bootRun", "--console=plain")
            .directory(project.projectDir)
            .redirectErrorStream(true)

        // Set SPRING_PROFILES_ACTIVE to mock
        val env = processBuilder.environment()
        env["SPRING_PROFILES_ACTIVE"] = "mock"

        val process = processBuilder.start()
        val pid = process.pid()

        // Function to kill process tree
        fun killProcessTree() {
            println("Stopping backend server...")
            try {
                if (System.getProperty("os.name").lowercase().contains("windows")) {
                    Runtime.getRuntime().exec(arrayOf("taskkill", "/F", "/T", "/PID", pid.toString()))
                        .waitFor(3, TimeUnit.SECONDS)
                } else {
                    Runtime.getRuntime().exec(arrayOf("kill", "-TERM", "-$pid"))
                        .waitFor(1, TimeUnit.SECONDS)
                    Runtime.getRuntime().exec(arrayOf("kill", "-KILL", "-$pid"))
                        .waitFor(1, TimeUnit.SECONDS)
                }
                process.destroy()
                if (!process.waitFor(2, TimeUnit.SECONDS)) {
                    process.destroyForcibly()
                }
            } catch (e: Exception) {
                println("Error stopping backend: ${e.message}")
                try {
                    process.destroyForcibly()
                } catch (_: Exception) {
                    // Ignore
                }
            }
        }

        val shutdownHook = Thread { killProcessTree() }
        Runtime.getRuntime().addShutdownHook(shutdownHook)

        val reader = Thread {
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    println(line)
                }
            } catch (_: Exception) {
                // Process terminated
            }
        }
        reader.start()

        try {
            while (process.isAlive) {
                if (Thread.currentThread().isInterrupted) {
                    println("Task interrupted, stopping backend...")
                    killProcessTree()
                    break
                }
                Thread.sleep(500)
            }

            if (!Thread.currentThread().isInterrupted) {
                val exitCode = process.waitFor()
                try {
                    Runtime.getRuntime().removeShutdownHook(shutdownHook)
                } catch (_: IllegalStateException) {
                    // Already shutting down, ignore
                }
                if (exitCode != 0 && exitCode != 130) { // 130 = SIGINT (Ctrl+C)
                    throw GradleException("Backend failed with exit code $exitCode")
                }
            }
        } catch (_: InterruptedException) {
            println("Task interrupted, stopping backend...")
            killProcessTree()
            Thread.currentThread().interrupt()
        }
    }
}

// Combined dev task with mock Steam API (no API key needed)
tasks.register("devWithMockSteamApi") {
    group = "application"
    description = "Runs both backend and frontend development servers with mock Steam API (no API key needed)"

    doFirst {
        println("Starting development servers with mock Steam API...")
        println("Backend will run on: http://localhost:8080")
        println("Frontend will run on: http://localhost:3000")
        println("Visit http://localhost:3000/gabelogannewell to test")
        println("Press Ctrl+C to stop both servers")
        println("")
    }

    doLast {
        val gradlew = if (System.getProperty("os.name").lowercase().contains("windows")) {
            "gradlew.bat"
        } else {
            "./gradlew"
        }

        val backendProcessBuilder = ProcessBuilder(gradlew, "bootRun", "--console=plain")
            .directory(project.projectDir)
            .redirectErrorStream(true)

        // Set SPRING_PROFILES_ACTIVE to mock for backend
        val backendEnv = backendProcessBuilder.environment()
        backendEnv["SPRING_PROFILES_ACTIVE"] = "mock"

        val backendProcess = backendProcessBuilder.start()

        val frontendProcess = ProcessBuilder(gradlew, "frontendDev", "--console=plain")
            .directory(project.projectDir)
            .redirectErrorStream(true)
            .start()

        // Track all processes and their PIDs for cleanup
        val processes = listOf(
            backendProcess to backendProcess.pid(),
            frontendProcess to frontendProcess.pid()
        )

        // Function to kill all process trees
        fun killAllProcesses() {
            println("Shutting down development servers...")
            processes.forEach { (process, pid) ->
                try {
                    if (System.getProperty("os.name").lowercase().contains("windows")) {
                        Runtime.getRuntime().exec(arrayOf("taskkill", "/F", "/T", "/PID", pid.toString()))
                            .waitFor(3, TimeUnit.SECONDS)
                    } else {
                        Runtime.getRuntime().exec(arrayOf("kill", "-TERM", "-$pid"))
                            .waitFor(1, TimeUnit.SECONDS)
                        Runtime.getRuntime().exec(arrayOf("kill", "-KILL", "-$pid"))
                            .waitFor(1, TimeUnit.SECONDS)
                    }
                    process.destroy()
                    if (!process.waitFor(2, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                    }
                } catch (e: Exception) {
                    println("Error stopping process: ${e.message}")
                }
            }
        }

        val shutdownHook = Thread { killAllProcesses() }
        Runtime.getRuntime().addShutdownHook(shutdownHook)

        val backendReader = Thread {
            try {
                backendProcess.inputStream.bufferedReader().forEachLine { line ->
                    println("[BE] $line")
                }
            } catch (_: Exception) {
                // Process terminated
            }
        }

        val frontendReader = Thread {
            try {
                frontendProcess.inputStream.bufferedReader().forEachLine { line ->
                    println("[FE] $line")
                }
            } catch (_: Exception) {
                // Process terminated
            }
        }

        backendReader.start()
        frontendReader.start()

        try {
            while (backendProcess.isAlive || frontendProcess.isAlive) {
                if (Thread.currentThread().isInterrupted) {
                    println("Task interrupted, stopping servers...")
                    killAllProcesses()
                    break
                }
                Thread.sleep(500)
            }

            if (!Thread.currentThread().isInterrupted) {
                val backendExit = backendProcess.waitFor()
                val frontendExit = frontendProcess.waitFor()

                try {
                    Runtime.getRuntime().removeShutdownHook(shutdownHook)
                } catch (_: IllegalStateException) {
                    // Already shutting down, ignore
                }

                if (backendExit != 0 || frontendExit != 0) {
                    // Exclude exit code 130 (SIGINT/Ctrl+C) from errors
                    if ((backendExit != 0 && backendExit != 130) || (frontendExit != 0 && frontendExit != 130)) {
                        throw GradleException("One or more dev servers failed")
                    }
                }
            }
        } catch (_: InterruptedException) {
            println("Task interrupted, stopping servers...")
            killAllProcesses()
            Thread.currentThread().interrupt()
        }
    }
}

// Ensure frontend is built before processing resources
tasks.processResources {
    dependsOn(frontendBuild)
}

// Clean frontend build artifacts
tasks.clean {
    delete("src/main/resources/static")
    delete("node_modules")
}

jib {
    to {
        image = "europe-west1-docker.pkg.dev/steambans/steambans/steambans"
        credHelper {
            helper = "gcloud"
        }
        tags = setOf("latest", version.toString())
    }
    container {
        jvmFlags = listOf("-Xms256m", "-Xmx512m")
        ports = listOf("8080")
        environment = mapOf(
            "SPRING_PROFILES_ACTIVE" to "prod"
        )
        creationTime = "USE_CURRENT_TIMESTAMP"
    }
}

// Ensure Jib builds include the frontend
tasks.named("jib") {
    dependsOn(frontendBuild)
}

tasks.named("jibDockerBuild") {
    dependsOn(frontendBuild)
}

tasks.named("jibBuildTar") {
    dependsOn(frontendBuild)
}
