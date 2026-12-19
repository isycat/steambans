package com.isycat.steambans.backend

import io.ktor.client.HttpClient

expect fun getEnv(name: String): String?

expect fun createUpstreamHttpClient(): HttpClient

expect fun readFileBytes(path: String): ByteArray?

expect fun writeFileBytes(path: String, bytes: ByteArray)

expect fun makeDirs(path: String)

expect fun getTempDir(): String
