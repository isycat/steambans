package com.isycat.steambans.backend

import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer

fun main(args: Array<String>) {
    if (args.contains("--fake-steam-api")) {
        val port = getEnv("FAKE_STEAM_PORT")?.toIntOrNull() ?: 18081
        val host = getEnv("FAKE_STEAM_HOST") ?: "127.0.0.1"
        println("Starting Fake Steam API server on http://$host:$port")
        val fakeServer = FakeSteamApiServer()
        embeddedServer(CIO, port = port, host = host) {
            fakeServer.installRoutes(this)
        }.start(wait = true)
        return
    }

    val config = BackendConfig.fromEnv()
    val modeLabel = if (config.mockSteamApi) "MOCK" else "PROXY (${config.steamApiBaseUrl})"
    println("Starting Steambans Kotlin/Native server on http://${config.host}:${config.port} [mode=$modeLabel, staticDir=${config.staticDir}]")

    val httpClient = createUpstreamHttpClient()
    try {
        embeddedServer(CIO, port = config.port, host = config.host) {
            steambansModule(config, httpClient)
        }.start(wait = true)
    } finally {
        httpClient.close()
    }
}
