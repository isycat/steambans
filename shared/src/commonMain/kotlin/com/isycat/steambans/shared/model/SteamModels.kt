package com.isycat.steambans.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

val SteamJson: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = true
}

@Serializable
data class SteamPlayer(
    val steamid: String,
    val personaname: String = "Unknown",
    val profileurl: String = "",
    val avatar: String = "",
    val avatarmedium: String = "",
    val avatarfull: String = "",
    val timecreated: Long? = null,
    val communityvisibilitystate: Int? = null,
    val profilestate: Int? = null,
    val personastate: Int? = null,
    val realname: String? = null,
    val loccountrycode: String? = null,
)

@Serializable
data class BanInfo(
    @SerialName("SteamId")
    val steamId: String,
    @SerialName("CommunityBanned")
    val communityBanned: Boolean = false,
    @SerialName("VACBanned")
    val vacBanned: Boolean = false,
    @SerialName("NumberOfVACBans")
    val numberOfVacBans: Int = 0,
    @SerialName("DaysSinceLastBan")
    val daysSinceLastBan: Int = 0,
    @SerialName("NumberOfGameBans")
    val numberOfGameBans: Int = 0,
    @SerialName("EconomyBan")
    val economyBan: String = "none",
)

@Serializable
data class Friend(
    val steamid: String,
    val relationship: String = "friend",
    @SerialName("friend_since")
    val friendSince: Long = 0L,
)

@Serializable
data class FriendData(
    val player: SteamPlayer,
    val bans: BanInfo,
    val recentNames: List<String> = emptyList(),
    val aliasesLoaded: Boolean = false,
)

@Serializable
data class OwnedGame(
    val appid: Int,
    @SerialName("playtime_forever")
    val playtimeForever: Int = 0,
)

@Serializable
data class ProfileSummary(
    val id64: String,
    val persona: String,
    val profileUrl: String,
    val recentNames: List<String> = emptyList(),
    val vacBanned: Boolean,
    val vacBans: Int,
    val daysSinceLastBan: Int,
    val gameBans: Int,
    val communityBanned: Boolean = false,
    val economyBan: String = "none",
    val timeCreated: Long? = null,
    val friendCount: Int = 0,
    val friendVacCount: Int = 0,
    val friendGameCount: Int = 0,
    val cs2PlaytimeMinutes: Int? = null,
) {
    val hasEconomyBan: Boolean
        get() = economyBan.isNotBlank() && !economyBan.equals("none", ignoreCase = true)
}

@Serializable
data class SteamAliasEntry(
    val newname: String? = null,
)

@Serializable
data class VanityInnerResponse(
    val success: Int,
    val steamid: String? = null,
    val message: String? = null,
)

@Serializable
data class ResolveVanityResponse(
    val response: VanityInnerResponse,
)

@Serializable
data class PlayersInnerResponse(
    val players: List<SteamPlayer> = emptyList(),
)

@Serializable
data class PlayerSummariesResponse(
    val response: PlayersInnerResponse,
)

@Serializable
data class PlayerBansResponse(
    val players: List<BanInfo> = emptyList(),
)

@Serializable
data class FriendsListInner(
    val friends: List<Friend> = emptyList(),
)

@Serializable
data class FriendsListResponse(
    val friendslist: FriendsListInner? = null,
)

@Serializable
data class OwnedGamesInnerResponse(
    val games: List<OwnedGame> = emptyList(),
)

@Serializable
data class OwnedGamesResponse(
    val response: OwnedGamesInnerResponse,
)

@Serializable
data class AliasesInnerResponse(
    val aliases: List<String> = emptyList(),
)

@Serializable
data class AliasesResponse(
    val response: AliasesInnerResponse,
)

enum class SteamInputType {
    STEAM_ID_64,
    VANITY,
    STEAM_ID_32,
    STEAM_ID,
    STEAM_ID_3,
}

data class ParsedSteamInput(
    val type: SteamInputType,
    val value: String,
    val isExplicitId: Boolean = true,
)

enum class SmurfMatchType {
    DIRECT,
    RECENT,
}

data class SmurfMatch(
    val type: SmurfMatchType,
    val strength: Double,
    val reason: String? = null,
)
