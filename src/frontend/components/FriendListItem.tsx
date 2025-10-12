import Badge from './Badge';
import type {FriendData} from '../types/steam';

interface FriendListItemProps {
    friend: FriendData;
}

function FriendListItem({friend}: FriendListItemProps) {
    return (
        <li>
            <a
                href={`/${friend.player.steamid}`}
                className="hover:bg-gray-50 dark:hover:bg-gray-800 bg-white dark:bg-gray-950/25 px-4 sm:px-6 py-4 flex items-center justify-between gap-4 block"
            >
                <div className="min-w-0 flex flex-col">
                    <span className="friend-name block font-medium truncate hover:underline pointer-events-none">
                        {friend.player.personaname}
                    </span>
                    <a
                        href={`https://steamcommunity.com/profiles/${friend.player.steamid}`}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="friend-id text-xs text-gray-500 dark:text-gray-400 hover:underline pointer-events-auto"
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
                </div>
            </a>
        </li>
    );
}

export default FriendListItem;
