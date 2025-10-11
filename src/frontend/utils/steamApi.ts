import type {SteamPlayer, BanInfo, Friend} from '../types/steam';

const API_BASE = '/steamapi';

interface PlayerResponse {
    response: {
        players: SteamPlayer[];
    };
}

interface BansResponse {
    players: BanInfo[];
}

interface FriendsResponse {
    friendslist: {
        friends: Friend[];
    };
}

export async function resolveVanityUrl(vanityName: string): Promise<string> {
    const res = await fetch(`${API_BASE}/ISteamUser/ResolveVanityURL/v0001/?vanityurl=${encodeURIComponent(vanityName)}`);
    if (!res.ok) throw new Error(`Failed to resolve vanity name: ${res.statusText}`);

    const data = await res.json();
    if (data.response?.success !== 1) {
        throw new Error('Vanity name not found');
    }
    return data.response.steamid;
}

export async function getPlayerSummary(steamId64: string): Promise<SteamPlayer> {
    const res = await fetch(`${API_BASE}/ISteamUser/GetPlayerSummaries/v0002/?steamids=${steamId64}`);
    if (!res.ok) throw new Error(`Failed to fetch player summary: ${res.statusText}`);

    const data: PlayerResponse = await res.json();
    if (!data.response?.players?.length) {
        throw new Error('Player not found');
    }
    return data.response.players[0];
}

export async function getPlayerBans(steamId64: string): Promise<BanInfo> {
    const res = await fetch(`${API_BASE}/ISteamUser/GetPlayerBans/v1/?steamids=${steamId64}`);
    if (!res.ok) throw new Error(`Failed to fetch player bans: ${res.statusText}`);

    const data: BansResponse = await res.json();
    if (!data.players?.length) {
        throw new Error('Ban info not found');
    }
    return data.players[0];
}

export async function getFriendsList(steamId64: string): Promise<Friend[]> {
    const res = await fetch(`${API_BASE}/ISteamUser/GetFriendList/v0001/?steamid=${steamId64}&relationship=friend`);
    if (!res.ok) {
        if (res.status === 401) {
            throw new Error('Friends list is private');
        }
        throw new Error(`Failed to fetch friends list: ${res.statusText}`);
    }

    const data: FriendsResponse = await res.json();
    return data.friendslist?.friends || [];
}

export async function getPlayersBatch(steamIds: string[]): Promise<SteamPlayer[]> {
    if (steamIds.length === 0) return [];

    const chunks = [];
    for (let i = 0; i < steamIds.length; i += 100) {
        chunks.push(steamIds.slice(i, i + 100));
    }

    const results = await Promise.all(
        chunks.map(async (chunk) => {
            const ids = chunk.join(',');
            const res = await fetch(`${API_BASE}/ISteamUser/GetPlayerSummaries/v0002/?steamids=${ids}`);
            if (!res.ok) return [];
            const data: PlayerResponse = await res.json();
            return data.response?.players || [];
        })
    );

    return results.flat();
}

export async function getBansBatch(steamIds: string[]): Promise<BanInfo[]> {
    if (steamIds.length === 0) return [];

    const chunks = [];
    for (let i = 0; i < steamIds.length; i += 100) {
        chunks.push(steamIds.slice(i, i + 100));
    }

    const results = await Promise.all(
        chunks.map(async (chunk) => {
            const ids = chunk.join(',');
            const res = await fetch(`${API_BASE}/ISteamUser/GetPlayerBans/v1/?steamids=${ids}`);
            if (!res.ok) return [];
            const data: BansResponse = await res.json();
            return data.players || [];
        })
    );

    return results.flat();
}
