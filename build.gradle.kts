import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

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
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<KotlinCompile> {
    kotlinOptions {
        freeCompilerArgs += "-Xjsr305=strict"
        jvmTarget = "17"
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
    outputs.dir("src/main/resources/static/dist")
}

val frontendDev by tasks.registering(com.github.gradle.node.npm.task.NpmTask::class) {
    dependsOn(npmInstall)
    args.set(listOf("run", "dev"))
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
        
        // Add shutdown hooks to stop processes
        Runtime.getRuntime().addShutdownHook(Thread {
            backendProcess.destroy()
            frontendProcess.destroy()
        })
        
        // Read output from both processes and prefix
        val backendReader = Thread {
            backendProcess.inputStream.bufferedReader().forEachLine { line ->
                println("[BE] $line")
            }
        }
        
        val frontendReader = Thread {
            frontendProcess.inputStream.bufferedReader().forEachLine { line ->
                println("[FE] $line")
            }
        }
        
        backendReader.start()
        frontendReader.start()
        
        // Wait for both processes
        val backendExit = backendProcess.waitFor()
        val frontendExit = frontendProcess.waitFor()
        
        if (backendExit != 0 || frontendExit != 0) {
            throw GradleException("One or more dev servers failed")
        }
    }
}

// Ensure frontend is built before processing resources
tasks.processResources {
    dependsOn(frontendBuild)
}

// Clean frontend build artifacts
tasks.clean {
    delete("src/main/resources/static/dist")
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
