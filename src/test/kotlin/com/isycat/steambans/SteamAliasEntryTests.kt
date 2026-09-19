package com.isycat.steambans

import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.fasterxml.jackson.module.kotlin.readValue
import com.isycat.steambans.controller.SteamApiProxyController.SteamAliasEntry
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SteamAliasEntryTests {

    private val objectMapper = jacksonObjectMapper()

    @Test
    fun deserializesAliasesWithUnknownFields() {
        val json = """[{"newname":"Bad Hacker","timechanged":"18 Jun, 2023 @ 8:23pm"},""" +
            """{"newname":"SuperSonic16","timechanged":"8 Jun, 2023 @ 5:29am"}]"""

        val aliases = objectMapper.readValue<List<SteamAliasEntry>>(json)

        assertEquals(listOf("Bad Hacker", "SuperSonic16"), aliases.map { it.newname })
    }

    @Test
    fun deserializesAliasesWithoutExtraFields() {
        val json = """[{"newname":"The Gabester"}]"""

        val aliases = objectMapper.readValue<List<SteamAliasEntry>>(json)

        assertEquals(listOf("The Gabester"), aliases.map { it.newname })
    }
}
