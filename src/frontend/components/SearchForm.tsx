import {useState, useEffect, useRef} from 'react';
import type {ProfileSummary, FriendData, Friend, SteamPlayer, BanInfo} from '../types/steam';
import {parseSteamInput, convertToSteamId64} from '../utils/steamParser';
import {
    resolveVanityUrl,
    getPlayerSummary,
    getPlayerBans,
    getFriendsList,
    getPlayersBatch,
    getBansBatch
} from '../utils/steamApi';
import {getFriends as getCachedFriends, setFriend as setCachedFriend} from '../utils/cache';

interface SearchFormProps {
    status: { message: string; kind: 'info' | 'warn' | 'error' };
    onStatusChange: (status: { message: string; kind: 'info' | 'warn' | 'error' }) => void;
    onProfileLoad: (summary: ProfileSummary) => void;
    onFriendsLoad: (friends: FriendData[]) => void;
    onLoadingStart: () => void;
}

function SearchForm({status, onStatusChange, onProfileLoad, onFriendsLoad, onLoadingStart}: SearchFormProps) {
    const [input, setInput] = useState('');
    const [isChecking, setIsChecking] = useState(false);
    const hasAutoChecked = useRef(false);

    useEffect(() => {
        // Handle deep-linking on initial load
        if (!hasAutoChecked.current) {
            const path = window.location.pathname;
            const match = path.match(/^\/([^\/]+)$/);
            if (match && match[1]) {
                const steamId = match[1];
                // Only auto-fill and check if it looks like a valid Steam identifier
                if (steamId && steamId !== '' && steamId !== 'index.html') {
                    setInput(steamId);
                    hasAutoChecked.current = true;
                    // Trigger check after a short delay to ensure state is set
                    setTimeout(() => {
                        doCheck(steamId);
                    }, 100);
                }
            }
        }
    }, []);

    const doCheck = async (inputValue?: string) => {
        const valueToCheck = inputValue || input;
        if (isChecking || !valueToCheck.trim()) return;

        try {
            setIsChecking(true);
            onLoadingStart();
            onStatusChange({message: 'Parsing input...', kind: 'info'});

            const parsed = parseSteamInput(valueToCheck);
            let steamId64: string;

            if (parsed.type === 'vanity') {
                onStatusChange({message: 'Resolving vanity name...', kind: 'info'});
                steamId64 = await resolveVanityUrl(parsed.value);
            } else {
                steamId64 = convertToSteamId64(parsed);
            }

            onStatusChange({message: 'Fetching profile...', kind: 'info'});
            const [player, bans] = await Promise.all([
                getPlayerSummary(steamId64),
                getPlayerBans(steamId64),
            ]);

            onStatusChange({message: 'Fetching friends list...', kind: 'info'});
            let friendsList: Friend[];
            try {
                friendsList = await getFriendsList(steamId64);
            } catch (err) {
                onStatusChange({message: (err as Error).message, kind: 'warn'});
                friendsList = [];
            }

            const summary: ProfileSummary = {
                id64: steamId64,
                persona: player.personaname,
                profileUrl: player.profileurl,
                vacBanned: bans.VACBanned,
                vacBans: bans.NumberOfVACBans,
                daysSinceLastBan: bans.DaysSinceLastBan,
                gameBans: bans.NumberOfGameBans,
                timeCreated: player.timecreated,
                friendCount: friendsList.length,
                friendVacCount: 0,
                friendGameCount: 0,
            };

            onProfileLoad(summary);

            if (friendsList.length > 0) {
                onStatusChange({message: `Loading ${friendsList.length} friends...`, kind: 'info'});

                const friendIds = friendsList.map((f) => f.steamid);
                const {cached, missing} = getCachedFriends(friendIds);

                const friendsData: FriendData[] = Object.values(cached);

                if (missing.length > 0) {
                    onStatusChange({message: `Fetching ${missing.length} friend details...`, kind: 'info'});

                    const [players, bansList] = await Promise.all([
                        getPlayersBatch(missing),
                        getBansBatch(missing),
                    ]);

                    const playerMap = new Map(players.map((p) => [p.steamid, p]));
                    const bansMap = new Map(bansList.map((b) => [b.SteamId, b]));

                    for (const id of missing) {
                        const player = playerMap.get(id);
                        const bans = bansMap.get(id);
                        
                        // Create friend data even if player or bans are missing
                        // Use placeholder data for unknown friends
                        const friendPlayer: SteamPlayer = player || {
                            steamid: id,
                            personaname: 'Unknown',
                            profileurl: `https://steamcommunity.com/profiles/${id}`,
                            avatar: '',
                            avatarmedium: '',
                            avatarfull: '',
                        };
                        
                        const friendBans: BanInfo = bans || {
                            SteamId: id,
                            CommunityBanned: false,
                            VACBanned: false,
                            NumberOfVACBans: 0,
                            DaysSinceLastBan: 0,
                            NumberOfGameBans: 0,
                            EconomyBan: 'none',
                        };
                        
                        const friendData: FriendData = {player: friendPlayer, bans: friendBans};
                        friendsData.push(friendData);
                        setCachedFriend(id, friendData);
                    }
                }

                const vacCount = friendsData.filter((f) => f.bans.VACBanned).length;
                const gameCount = friendsData.filter((f) => f.bans.NumberOfGameBans > 0).length;

                summary.friendVacCount = vacCount;
                summary.friendGameCount = gameCount;
                onProfileLoad(summary);
                onFriendsLoad(friendsData);

                onStatusChange({
                    message: 'Done.',
                    kind: 'info'
                });
            } else {
                onFriendsLoad([]);
                onStatusChange({message: 'Done.', kind: 'info'});
            }
        } catch (err) {
            onStatusChange({message: (err as Error).message, kind: 'error'});
        } finally {
            setIsChecking(false);
        }
    };

    const handleCheck = () => {
        doCheck();
    };

    const handleKeyDown = (e: React.KeyboardEvent) => {
        if (e.key === 'Enter') {
            handleCheck();
            (e.target as HTMLElement).blur();
        }
    };
    return (
        <section
            className="text-gray-800 dark:bg-gray-900 bg-white dark:text-gray-100 rounded-2xl shadow-sm ring-1 ring-gray-200 dark:ring-gray-700 p-4 sm:p-6 space-y-2 sm:space-y-2">
            <div>
                <label className="block">
                    <span className="text-sm font-medium mb-1 block">Steam Profile (name, URL, or ID)</span>
                    <div className="flex gap-2">
                        <input
                            id="profileInput"
                            type="text"
                            value={input}
                            onChange={(e) => setInput(e.target.value)}
                            onKeyDown={handleKeyDown}
                            placeholder="e.g. gabelogannewell, https://steamcommunity.com/id/yourname, 76561198000000000, [U:1:123456], STEAM_1:1:123456"
                            className="flex-1 px-3 h-10 rounded-xl border placeholder-gray-500 border-gray-300 focus:border-gray-400 focus:ring focus:ring-gray-200/60 dark:border-gray-600 dark:placeholder-gray-400 dark:focus:border-gray-500 dark:focus:ring-gray-700/60 bg-gray-100 text-gray-900 dark:bg-gray-950 dark:text-gray-50"
                        />
                        <button
                            onClick={handleCheck}
                            disabled={isChecking}
                            className="h-10 px-5 text-sm font-medium text-gray-900 focus:outline-none bg-white rounded-lg border border-gray-200 hover:bg-gray-100 hover:text-blue-700 focus:z-10 focus:ring-4 focus:ring-gray-100 dark:focus:ring-gray-700 dark:bg-gray-800 dark:text-gray-400 dark:border-gray-600 dark:hover:text-white dark:hover:bg-gray-700 disabled:opacity-50"
                        >
                            {isChecking ? 'Checking...' : 'Check'}
                        </button>
                    </div>
                </label>
            </div>

            <div className="text-sm text-gray-700 dark:text-gray-300">
        <span
            className={status.kind === 'error' ? 'text-rose-700 dark:text-rose-400' : status.kind === 'warn' ? 'text-amber-700 dark:text-amber-400' : ''}>
          {status.message}
        </span>
            </div>
        </section>
    );
}

export default SearchForm;
