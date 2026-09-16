import type {BanInfo, FriendData, SteamID64, SteamPlayer} from '../types/steam';
import {BanCount as toBanCount, Days as toDays} from '../types/steam';

export const UNKNOWN_PERSONA_NAME = 'Unknown';

function getSafePersonaName(personaname?: string): string {
    const trimmedName = personaname?.trim();
    return trimmedName ? trimmedName : UNKNOWN_PERSONA_NAME;
}

export function normalizeSteamPlayer(player: Partial<SteamPlayer> | undefined, steamId64: SteamID64): SteamPlayer {
    return {
        steamid: player?.steamid ?? steamId64,
        personaname: getSafePersonaName(player?.personaname),
        profileurl: player?.profileurl ?? `https://steamcommunity.com/profiles/${steamId64}`,
        avatar: player?.avatar ?? '',
        avatarmedium: player?.avatarmedium ?? '',
        avatarfull: player?.avatarfull ?? '',
        ...(player?.timecreated ? {timecreated: player.timecreated} : {}),
    };
}

export function createDefaultBanInfo(steamId64: SteamID64): BanInfo {
    return {
        SteamId: steamId64,
        CommunityBanned: false,
        VACBanned: false,
        NumberOfVACBans: toBanCount(0),
        DaysSinceLastBan: toDays(0),
        NumberOfGameBans: toBanCount(0),
        EconomyBan: 'none',
    };
}

export function createFriendData(
    steamId64: SteamID64,
    player?: Partial<SteamPlayer>,
    bans?: BanInfo,
): FriendData {
    return {
        player: normalizeSteamPlayer(player, steamId64),
        bans: bans ?? createDefaultBanInfo(steamId64),
    };
}

export function getFriendPersonaName(friend: FriendData): string {
    return getSafePersonaName(friend.player?.personaname);
}
