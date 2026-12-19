plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    linuxX64 {
        binaries {
            executable {
                entryPoint = "com.isycat.steambans.backend.main"
                baseName = "steambans-backend"
            }
        }
    }
    mingwX64 {
        binaries {
            executable {
                entryPoint = "com.isycat.steambans.backend.main"
                baseName = "steambans-backend"
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.server.core)
            implementation(libs.ktor.server.cio)
            implementation(libs.ktor.server.status.pages)
            implementation(libs.ktor.client.core)
        }
        linuxX64Main.dependencies {
            implementation(libs.ktor.client.curl)
        }
        mingwX64Main.dependencies {
            implementation(libs.ktor.client.winhttp)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
