import Badge from './Badge';
import FriendListItem from './FriendListItem';
import type {FriendData} from '../types/steam';

interface FriendsListProps {
    friends: FriendData[];
}

function FriendsList({friends}: FriendsListProps) {
    const vacCount = friends.filter((f) => f.bans.VACBanned).length;
    const gameCount = friends.filter((f) => f.bans.NumberOfGameBans > 0).length;

    // Sort friends: VAC bans first, then game bans, then alphabetically
    const sortedFriends = [...friends].sort((a, b) => {
        // VAC bans come first
        if (a.bans.VACBanned && !b.bans.VACBanned) return -1;
        if (!a.bans.VACBanned && b.bans.VACBanned) return 1;

        // Then game bans
        if (a.bans.NumberOfGameBans > 0 && b.bans.NumberOfGameBans === 0) return -1;
        if (a.bans.NumberOfGameBans === 0 && b.bans.NumberOfGameBans > 0) return 1;

        // Finally alphabetically
        return a.player.personaname.localeCompare(b.player.personaname);
    });

    if (friends.length === 0) {
        return (
            <div className="py-8 text-center text-gray-500 dark:text-gray-400">
                No friends data loaded
            </div>
        );
    }

    return (
        <>
            <div className="flex items-center justify-between mb-4">
                <h2 className="text-xl font-semibold">Friends List</h2>
                <div className="flex items-center gap-2 text-sm text-gray-500 dark:text-gray-400">
                    <span>{friends.length} friends listed</span>
                    {vacCount > 0 && (
                        <Badge variant="vac">
                            {vacCount} VAC ban{vacCount !== 1 ? 's' : ''}
                        </Badge>
                    )}
                    {gameCount > 0 && (
                        <Badge variant="game">
                            {gameCount} Game Ban{gameCount !== 1 ? 's' : ''}
                        </Badge>
                    )}
                </div>
            </div>
            <ul className="border-t border-gray-100 dark:border-gray-700 divide-y divide-gray-100 dark:divide-gray-700 -mx-4 sm:-mx-6">
                {sortedFriends.map((friend) => (
                    <FriendListItem key={friend.player.steamid} friend={friend}/>
                ))}
            </ul>
        </>
    );
}

export default FriendsList;
