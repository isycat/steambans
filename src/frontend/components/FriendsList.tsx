import Badge from './Badge';
import FriendListItem from './FriendListItem';
import type {FriendData, ProfileSummary} from '../types/steam';
import {isPotentialSmurf} from '../utils/dateUtils';

interface FriendsListProps {
    friends: FriendData[];
    mainProfile: ProfileSummary;
}

function FriendsList({friends, mainProfile}: FriendsListProps) {
    const vacCount = friends.filter((f) => f.bans.VACBanned).length;
    const gameCount = friends.filter((f) => f.bans.NumberOfGameBans > 0).length;

    // Sort friends: VAC bans first, then game bans, then smurfs, then alphabetically
    const sortedFriends = [...friends].sort((a, b) => {
        // VAC bans come first
        if (a.bans.VACBanned && !b.bans.VACBanned) return -1;
        if (!a.bans.VACBanned && b.bans.VACBanned) return 1;

        // Then game bans
        if (a.bans.NumberOfGameBans > 0 && b.bans.NumberOfGameBans === 0) return -1;
        if (a.bans.NumberOfGameBans === 0 && b.bans.NumberOfGameBans > 0) return 1;

        // Then potential smurfs
        const aIsSmurf = isPotentialSmurf(a, mainProfile);
        const bIsSmurf = isPotentialSmurf(b, mainProfile);
        if (aIsSmurf && !bIsSmurf) return -1;
        if (!aIsSmurf && bIsSmurf) return 1;

        // Finally alphabetically
        return a.player.personaname.localeCompare(b.player.personaname);
    });

    if (friends.length === 0) {
        return (
            <div className="empty-state">
                No friends data loaded
            </div>
        );
    }

    return (
        <>
            <div className="flex items-center justify-between mb-4">
                <h2 className="text-xl font-semibold">Friends List</h2>
                <div className="flex items-center gap-2 text-sm text-muted">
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
            <div className="mb-4">
                <a
                    href={`/network/${mainProfile.id64}`}
                    className="button flex items-center justify-center gap-2"
                >
                    <span>🕸️</span>
                    <span>View Friends Network</span>
                </a>
            </div>
            <ul className="friend-list-container">
                {sortedFriends.map((friend) => (
                    <FriendListItem key={friend.player.steamid} friend={friend} mainProfile={mainProfile}/>
                ))}
            </ul>
        </>
    );
}

export default FriendsList;
