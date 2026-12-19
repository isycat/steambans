package com.isycat.steambans.backend

import io.ktor.client.HttpClient
import io.ktor.client.engine.winhttp.WinHttp
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.usePinned
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell
import platform.posix.fwrite
import platform.posix.getenv
import platform.posix.mkdir

@OptIn(ExperimentalForeignApi::class)
actual fun getEnv(name: String): String? = getenv(name)?.toKString()

actual fun createUpstreamHttpClient(): HttpClient = HttpClient(WinHttp) {
    expectSuccess = false
}

@OptIn(ExperimentalForeignApi::class)
actual fun readFileBytes(path: String): ByteArray? {
    val file = fopen(path, "rb") ?: return null
    try {
        if (fseek(file, 0, SEEK_END) != 0) return null
        val size = ftell(file)
        if (size < 0) return null
        if (size == 0) return ByteArray(0)
        fseek(file, 0, SEEK_SET)
        val buffer = ByteArray(size)
        val read = buffer.usePinned { pinned ->
            fread(pinned.addressOf(0), 1u, size.toULong(), file)
        }
        return if (read.toInt() == size) buffer else buffer.copyOf(read.toInt())
    } finally {
        fclose(file)
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun writeFileBytes(path: String, bytes: ByteArray) {
    val file = fopen(path, "wb") ?: error("Failed to open file for writing: $path")
    try {
        if (bytes.isNotEmpty()) {
            bytes.usePinned { pinned ->
                fwrite(pinned.addressOf(0), 1u, bytes.size.toULong(), file)
            }
        }
    } finally {
        fclose(file)
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun makeDirs(path: String) {
    val normalized = path.replace('\\', '/')
    val parts = normalized.split('/')
    var current = ""
    for (part in parts) {
        if (part.isEmpty()) continue
        current = if (current.isEmpty()) part else "$current/$part"
        if (!part.endsWith(':')) {
            mkdir(current)
        }
    }
}

actual fun getTempDir(): String = getEnv("TEMP") ?: getEnv("TMP") ?: "."
