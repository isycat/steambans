import Badge from './Badge';
import type {FriendData} from '../types/steam';
import {areNamesSimilar} from '../utils/dateUtils';

interface FriendListItemProps {
    friend: FriendData;
    mainProfileName: string;
}

function FriendListItem({friend, mainProfileName}: FriendListItemProps) {
    const isSmurf = areNamesSimilar(friend.player.personaname, mainProfileName);
    
    return (
        <li>
            <a
                href={`/${friend.player.steamid}`}
                className="friend-list-item"
            >
                <div className="min-w-0 flex flex-col">
                    <span className="friend-name block font-medium truncate hover:underline pointer-events-none">
                        {friend.player.personaname}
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
                    {isSmurf && (
                        <Badge variant="smurf" title="Name matches or is similar to main profile">Potential Smurf</Badge>
                    )}
                </div>
            </a>
        </li>
    );
}

export default FriendListItem;
