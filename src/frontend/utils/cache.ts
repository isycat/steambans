import type {FriendData} from '../types/steam';

// CACHE_VERSION: Increment this whenever the cache schema or usage changes.
// This will automatically clear the cache for all users to prevent compatibility issues.
// Current version: 1 (initial implementation)
const CACHE_VERSION = 1;
const CACHE_VERSION_KEY = 'steamcache_version';
const CACHE_KEY_PREFIX = 'steamcache_friend_';
const CACHE_INDEX_KEY = 'steamcache_index';
const CACHE_TTL_MS = 24 * 60 * 60 * 1000; // 24 hours
const MAX_CACHE_ENTRIES = 5000;

interface CacheEntry {
    timestamp: number;
    data: FriendData;
}

interface CacheIndexEntry {
    id: string;
    timestamp: number;
}

// Check cache version and clear if it doesn't match
function checkCacheVersion(): void {
    try {
        const storedVersion = localStorage.getItem(CACHE_VERSION_KEY);
        const currentVersion = String(CACHE_VERSION);
        
        if (storedVersion !== currentVersion) {
            console.log(`Cache version mismatch (stored: ${storedVersion}, current: ${currentVersion}). Clearing cache.`);
            clearCache();
            localStorage.setItem(CACHE_VERSION_KEY, currentVersion);
        }
    } catch (e) {
        console.warn('Failed to check cache version:', e);
    }
}

// Initialize cache version check on module load
checkCacheVersion();

function getCacheKey(steamId64: string): string {
    return CACHE_KEY_PREFIX + steamId64;
}

function getCacheIndex(): CacheIndexEntry[] {
    try {
        const indexData = localStorage.getItem(CACHE_INDEX_KEY);
        if (!indexData) return [];
        return JSON.parse(indexData);
    } catch (e) {
        console.warn('Failed to read cache index:', e);
        return [];
    }
}

function saveCacheIndex(index: CacheIndexEntry[]): void {
    try {
        localStorage.setItem(CACHE_INDEX_KEY, JSON.stringify(index));
    } catch (e) {
        console.warn('Failed to save cache index:', e);
    }
}

function removeFromIndex(steamId64: string): void {
    const index = getCacheIndex();
    const filtered = index.filter((entry) => entry.id !== steamId64);
    saveCacheIndex(filtered);
}

function addToIndex(steamId64: string, timestamp: number): void {
    const index = getCacheIndex();
    const filtered = index.filter((entry) => entry.id !== steamId64);
    filtered.push({id: steamId64, timestamp});
    saveCacheIndex(filtered);
}

function evictOldestEntries(count: number): void {
    try {
        const index = getCacheIndex();
        index.sort((a, b) => a.timestamp - b.timestamp);

        const toRemove = index.slice(0, Math.min(count, index.length));
        for (const entry of toRemove) {
            localStorage.removeItem(getCacheKey(entry.id));
        }

        const remaining = index.slice(toRemove.length);
        saveCacheIndex(remaining);
    } catch (e) {
        console.warn('Failed to evict cache entries:', e);
    }
}

export function setFriend(steamId64: string, friendData: FriendData): void {
    try {
        const timestamp = Date.now();

        const index = getCacheIndex();
        if (index.length >= MAX_CACHE_ENTRIES) {
            const toEvict = Math.max(1, Math.floor(MAX_CACHE_ENTRIES * 0.1));
            evictOldestEntries(toEvict);
        }

        const cacheEntry: CacheEntry = {
            timestamp,
            data: friendData,
        };
        localStorage.setItem(getCacheKey(steamId64), JSON.stringify(cacheEntry));
        addToIndex(steamId64, timestamp);
    } catch (e) {
        console.warn('Failed to cache friend data:', e);
    }
}

export function getFriend(steamId64: string): FriendData | null {
    try {
        const cached = localStorage.getItem(getCacheKey(steamId64));
        if (!cached) return null;

        const cacheEntry: CacheEntry = JSON.parse(cached);
        const age = Date.now() - cacheEntry.timestamp;

        if (age > CACHE_TTL_MS) {
            localStorage.removeItem(getCacheKey(steamId64));
            removeFromIndex(steamId64);
            return null;
        }

        return cacheEntry.data;
    } catch (e) {
        console.warn('Failed to read cache:', e);
        return null;
    }
}

export function getFriends(steamIds: string[]): {
    cached: Record<string, FriendData>;
    missing: string[];
} {
    const cached: Record<string, FriendData> = {};
    const missing: string[] = [];

    for (const id of steamIds) {
        const data = getFriend(id);
        if (data) {
            cached[id] = data;
        } else {
            missing.push(id);
        }
    }

    return {cached, missing};
}

export function clearCache(): number {
    try {
        const index = getCacheIndex();
        for (const entry of index) {
            localStorage.removeItem(getCacheKey(entry.id));
        }
        localStorage.removeItem(CACHE_INDEX_KEY);
        // Note: We don't remove CACHE_VERSION_KEY here because we want to preserve it
        // The version is only cleared when the cache is being reset due to version mismatch
        return index.length;
    } catch (e) {
        console.warn('Failed to clear cache:', e);
        return 0;
    }
}
