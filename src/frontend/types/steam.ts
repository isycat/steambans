export interface SteamPlayer {
    steamid: string;
    personaname: string;
    profileurl: string;
    avatar: string;
    avatarmedium: string;
    avatarfull: string;
    timecreated?: number;
}

export interface BanInfo {
    SteamId: string;
    CommunityBanned: boolean;
    VACBanned: boolean;
    NumberOfVACBans: number;
    DaysSinceLastBan: number;
    NumberOfGameBans: number;
    EconomyBan: string;
}

export interface Friend {
    steamid: string;
    relationship: string;
    friend_since: number;
}

export interface FriendData {
    player: SteamPlayer;
    bans: BanInfo;
}

export interface ProfileSummary {
    id64: string;
    persona: string;
    profileUrl: string;
    vacBanned: boolean;
    vacBans: number;
    daysSinceLastBan: number;
    gameBans: number;
    timeCreated?: number;
    friendCount: number;
    friendVacCount: number;
    friendGameCount: number;
}

export interface ParsedSteamInput {
    type: 'steamid64' | 'vanity' | 'steamid32' | 'steamid' | 'steamid3';
    value: string;
}
