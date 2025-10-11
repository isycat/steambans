import type {ParsedSteamInput} from '../types/steam';

const STEAMID64_BASE = 76561197960265728n;

export function parseSteamInput(raw: string): ParsedSteamInput {
    const str = (raw || '').trim();
    if (!str) throw new Error('Please enter a Steam profile name, URL, or ID.');

    // URL form
    try {
        const u = new URL(str);
        if (u.hostname.includes('steamcommunity.com')) {
            const parts = u.pathname.split('/').filter(Boolean);
            const kind = parts[0];
            const value = parts[1];
            if (kind === 'profiles' && /^\d{17}$/.test(value)) {
                return {type: 'steamid64', value};
            }
            if (kind === 'id' && value) {
                return {type: 'vanity', value};
            }
        }
    } catch {
        // Not a URL, continue
    }

    // SteamID64
    if (/^\d{17}$/.test(str)) return {type: 'steamid64', value: str};

    // SteamID32 (e.g., 123456)
    if (/^\d+$/.test(str)) return {type: 'steamid32', value: str};

    // Old SteamID format (e.g., STEAM_0:1:123456 or STEAM_1:0:123456)
    const oldMatch = str.match(/^STEAM_([01]):([01]):(\d+)$/i);
    if (oldMatch) return {type: 'steamid', value: str};

    // SteamID3 format (e.g., [U:1:123456])
    const sid3Match = str.match(/^\[U:1:(\d+)\]$/);
    if (sid3Match) return {type: 'steamid3', value: str};

    // Assume vanity name
    return {type: 'vanity', value: str};
}

export function convertToSteamId64(parsed: ParsedSteamInput): string {
    switch (parsed.type) {
        case 'steamid64':
            return parsed.value;
        case 'steamid32': {
            const id32 = BigInt(parsed.value);
            return (STEAMID64_BASE + id32).toString();
        }
        case 'steamid': {
            const match = parsed.value.match(/^STEAM_([01]):([01]):(\d+)$/i);
            if (!match) throw new Error('Invalid SteamID format');
            const [, , y, z] = match;
            const id32 = BigInt(z) * 2n + BigInt(y);
            return (STEAMID64_BASE + id32).toString();
        }
        case 'steamid3': {
            const match = parsed.value.match(/^\[U:1:(\d+)\]$/);
            if (!match) throw new Error('Invalid SteamID3 format');
            const id32 = BigInt(match[1]);
            return (STEAMID64_BASE + id32).toString();
        }
        default:
            throw new Error('Cannot convert vanity name directly. Must resolve first.');
    }
}
