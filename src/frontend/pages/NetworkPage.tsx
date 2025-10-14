import {useState, useEffect} from 'react';
import NetworkGraph from '../components/NetworkGraph';
import type {ProfileSummary, FriendData, SteamID64} from '../types/steam';
import {
    getPlayerSummary,
    getPlayerBans,
    getFriendsList,
    getPlayersBatch,
    getBansBatch,
    getCS2Playtime,
    getFriendsOfFriends
} from '../utils/steamApi';
import {SteamID64 as toSteamID64, BanCount as toBanCount, Days as toDays} from '../types/steam';
import {getFriends as getCachedFriends, setFriend as setCachedFriend} from '../utils/cache';

function NetworkPage() {
    const [isLoading, setIsLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [profileSummary, setProfileSummary] = useState<ProfileSummary | null>(null);
    const [friends, setFriends] = useState<FriendData[]>([]);
    const [friendsOfFriends, setFriendsOfFriends] = useState<Map<SteamID64, FriendData[]>>(new Map());

    useEffect(() => {
        const loadNetworkData = async () => {
            try {
                // Get Steam ID from URL path
                const pathMatch = window.location.pathname.match(/^\/network\/([^/]+)$/);
                if (!pathMatch) {
                    setError('Invalid URL. Please navigate from a profile page.');
                    setIsLoading(false);
                    return;
                }

                const steamId = toSteamID64(pathMatch[1]);
                setIsLoading(true);

                // Check cache for main profile first
                const cachedProfile = getCachedFriends([steamId]).cached[steamId];
                let player, bans, playtime;

                if (cachedProfile) {
                    // Use cached data
                    player = cachedProfile.player;
                    bans = cachedProfile.bans;
                    playtime = await getCS2Playtime(steamId);
                } else {
                    // Load from API and cache
                    [player, bans, playtime] = await Promise.all([
                        getPlayerSummary(steamId), getPlayerBans(steamId), getCS2Playtime(steamId),
                    ]);
                    
                    // Cache the main profile
                    setCachedFriend(steamId, {
                        player,
                        bans,
                    });
                }

                const summary: ProfileSummary = {
                    id64: steamId,
                    persona: player.personaname,
                    profileUrl: player.profileurl,
                    vacBanned: bans.VACBanned,
                    vacBans: bans.NumberOfVACBans,
                    daysSinceLastBan: bans.DaysSinceLastBan,
                    gameBans: bans.NumberOfGameBans,
                    timeCreated: player.timecreated,
                    cs2PlaytimeMinutes: playtime,
                    friendCount: 0,
                    friendVacCount: toBanCount(0),
                    friendGameCount: toBanCount(0),
                };

                setProfileSummary(summary);

                // Load friends
                const friendsList = await getFriendsList(steamId);
                const friendIds = friendsList.map(f => f.steamid);

                // Use cache to get friends data
                const {cached, missing} = getCachedFriends(friendIds);
                const friendsData: FriendData[] = Object.values(cached);

                if (missing.length > 0) {
                    const [friendPlayers, friendBans] = await Promise.all([
                        getPlayersBatch(missing), getBansBatch(missing),
                    ]);

                    friendPlayers.forEach(player => {
                        const banInfo = friendBans.find(b => b.SteamId === player.steamid);
                        const friendData: FriendData = {
                            player, bans: banInfo || {
                                SteamId: player.steamid,
                                CommunityBanned: false,
                                VACBanned: false,
                                NumberOfVACBans: toBanCount(0),
                                DaysSinceLastBan: toDays(0),
                                NumberOfGameBans: toBanCount(0),
                                EconomyBan: 'none',
                            },
                        };
                        friendsData.push(friendData);
                        setCachedFriend(player.steamid, friendData);
                    });
                }

                setFriends(friendsData);

                // Load friends of friends
                const fofData = await getFriendsOfFriends(friendIds); // no limits
                setFriendsOfFriends(fofData);

                const allIds = new Set<SteamID64>([
                    ...fofData.keys(), ...Array.from(fofData.values())
                        .flatMap(friendArray => friendArray.map(friend => friend.player.steamid))
                ]);

                console.log("Friends of friends loaded for network page: ", allIds.size)

                setIsLoading(false);
            } catch (err) {
                console.error('Failed to load network data:', err);
                setError(err instanceof Error ? err.message : 'Failed to load network data');
                setIsLoading(false);
            }
        };

        loadNetworkData();
    }, []);

    const handleClose = () => {
        // Navigate back to the profile page
        if (profileSummary) {
            window.location.href = `/${profileSummary.id64}`;
        } else {
            window.location.href = '/';
        }
    };

    if (isLoading) {
        return (
            <div className="fixed inset-0 z-50 flex items-center justify-center bg-gray-50 dark:bg-gray-950">
                <div className="card p-8">
                    <div className="flex flex-col items-center gap-4">
                        <div className="spinner"></div>
                        <p className="text-lg">Loading network data...</p>
                    </div>
                </div>
            </div>
        );
    }

    if (error) {
        return (
            <div className="fixed inset-0 z-50 flex items-center justify-center bg-gray-50 dark:bg-gray-950">
                <div className="card p-8 max-w-md">
                    <h2 className="text-xl font-semibold mb-4 text-red-600 dark:text-red-400">Error</h2>
                    <p className="mb-4">{error}</p>
                    <button
                        onClick={() => window.location.href = '/'}
                        className="button"
                    >
                        Go to Home
                    </button>
                </div>
            </div>
        );
    }

    if (!profileSummary || friends.length === 0) {
        return (
            <div className="fixed inset-0 z-50 flex items-center justify-center bg-gray-50 dark:bg-gray-950">
                <div className="card p-8 max-w-md">
                    <h2 className="text-xl font-semibold mb-4">No Data</h2>
                    <p className="mb-4">No friends data available for this profile.</p>
                    <button
                        onClick={() => window.location.href = '/'}
                        className="button"
                    >
                        Go to Home
                    </button>
                </div>
            </div>
        );
    }

    return (
        <NetworkGraph
            mainProfile={profileSummary}
            friends={friends}
            friendsOfFriends={friendsOfFriends}
            onClose={handleClose}
        />
    );
}

export default NetworkPage;
