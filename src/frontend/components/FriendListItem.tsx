import Badge from './Badge';
import type {FriendData, ProfileSummary} from '../types/steam';
import {getSmurfMatchType} from '../utils/dateUtils';
import {getFriendPersonaName} from '../utils/friendData';

interface FriendListItemProps {
    friend: FriendData;
    mainProfile: ProfileSummary;
}

function FriendListItem({friend, mainProfile}: FriendListItemProps) {
    const smurfMatchType = getSmurfMatchType(friend, mainProfile);
    const personaName = getFriendPersonaName(friend);
    
    return (
        <li>
            <a
                href={`/${friend.player.steamid}`}
                className="friend-list-item"
            >
                <div className="min-w-0 flex flex-col">
                    <span className="friend-name block font-medium truncate hover:underline pointer-events-none">
                        {personaName}
                    </span>
                    <a
                        href={`https://steamcommunity.com/profiles/${friend.player.steamid}`}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="friend-id text-xs text-muted hover:underline pointer-events-auto"
                        onClick={(e) => e.stopPropagation()}
                    >
                        {friend.player.steamid}
                    </a>
                </div>
                <div className="flex items-center gap-2 shrink-0">
                    {friend.bans.VACBanned && (
                        <Badge variant="vac">VAC</Badge>
                    )}
                    {friend.bans.NumberOfGameBans > 0 && (
                        <Badge variant="game" title="Game ban present">Game Ban</Badge>
                    )}
                    {smurfMatchType === 'direct' && (
                        <Badge variant="smurf" title="Current name matches or is similar to the viewed profile name">
                            Potential Smurf
                        </Badge>
                    )}
                    {smurfMatchType === 'recent' && (
                        <Badge variant="smurf-recent" title="Current name matches one of the viewed profile's recent names">
                            Recent Name Match
                        </Badge>
                    )}
                </div>
            </a>
        </li>
    );
}

export default FriendListItem;
