import type {ProfileSummary, FriendData} from '../types/steam';

interface ProfileSectionProps {
    summary: ProfileSummary | null;
    friends: FriendData[];
    isLoading: boolean;
}

function ProfileSection({summary, friends, isLoading}: ProfileSectionProps) {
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

    const generateTextSummary = (summary: ProfileSummary): string => {
        let text = `${summary.id64} summary:`;

        // Ban status
        if (summary.vacBanned || summary.gameBans > 0) {
            const banParts = [];
            if (summary.vacBanned && summary.vacBans > 0) {
                banParts.push(`${summary.vacBans} VAC ban${summary.vacBans !== 1 ? 's' : ''}`);
            } else if (summary.vacBanned) {
                banParts.push('VAC banned');
            }
            if (summary.gameBans > 0) {
                banParts.push(`${summary.gameBans} Game Ban${summary.gameBans !== 1 ? 's' : ''}`);
            }
            text += ' ' + banParts.join(', ') + ' on record';
        } else {
            text += ' No Bans on record';
        }

        // Account age
        if (summary.timeCreated) {
            const date = new Date(summary.timeCreated * 1000);
            const now = new Date();
            const years = Math.floor((now.getTime() - date.getTime()) / (365.25 * 24 * 60 * 60 * 1000));
            const formattedDate = date.toLocaleDateString('en-US', {year: 'numeric', month: 'short', day: 'numeric'});
            text += `, created ${formattedDate} (${years} year${years !== 1 ? 's' : ''}) ago`;
        }

        // Friends info
        const friendBanParts = [];
        if (summary.friendVacCount > 0) {
            friendBanParts.push(`${summary.friendVacCount} VAC ban${summary.friendVacCount !== 1 ? 's' : ''}`);
        }
        if (summary.friendGameCount > 0) {
            friendBanParts.push(`${summary.friendGameCount} Game Ban${summary.friendGameCount !== 1 ? 's' : ''}`);
        }

        const friendInfo = `${summary.friendCount} friend${summary.friendCount !== 1 ? 's' : ''} listed` +
            (friendBanParts.length > 0 ? ` (${friendBanParts.join(', ')})` : '');
        text += `, ${friendInfo}`;

        return text;
    };

    const copyToClipboard = async () => {
        if (!summary) return;

        const text = generateTextSummary(summary);
        try {
            // Use modern Clipboard API
            // Note: This requires a secure context (HTTPS or localhost)
            await navigator.clipboard.writeText(text);
            alert('Summary copied to clipboard!');
        } catch (err) {
            console.error('Failed to copy:', err);
            alert('Failed to copy to clipboard. Make sure you are using HTTPS or localhost.');
        }
    };

    const formatAccountAge = (timestamp?: number) => {
        if (!timestamp) return '—';
        const date = new Date(timestamp * 1000);
        const now = new Date();
        const years = Math.floor((now.getTime() - date.getTime()) / (365.25 * 24 * 60 * 60 * 1000));
        const formattedDate = date.toLocaleDateString('en-US', {year: 'numeric', month: 'short', day: 'numeric'});
        return `${formattedDate} (${years} years)`;
    };

    const formatBanStatus = (summary: ProfileSummary) => {
        if (!summary.vacBanned && summary.gameBans === 0) {
            return <span className="badge bg-emerald-100 text-emerald-700 ring-1 ring-emerald-200">No Bans</span>;
        }

        const badges = [];
        if (summary.gameBans > 0) {
            badges.push(
                <span key="game" className="badge bg-amber-100 text-amber-700 ring-1 ring-amber-200">
          {summary.gameBans > 1 ? `${summary.gameBans} Game Bans` : 'Game Ban'}
        </span>
            );
        }
        if (summary.vacBanned) {
            let banText =
                summary.vacBans <= 0 ? '' : `(${summary.daysSinceLastBan} days ago, ${summary.vacBans} total)`;
            badges.push(
                <span key="vac" className="badge bg-rose-100 text-rose-700 ring-1 ring-rose-200">
            VAC Ban{summary.vacBans > 1 ? 's' : ''}
          </span>
            );
            badges.push(<span className="text-sm text-rose-700">{banText}</span>);
        }
        return <div className="flex gap-1 flex-wrap">{badges}</div>;
    };

    return (
        <section
            className="mt-6 p-4 sm:p-6 pb-0 sm:pb-0 overflow-hidden text-gray-800 dark:bg-gray-900 bg-white dark:text-gray-100 rounded-2xl shadow-sm ring-1 ring-gray-200 dark:ring-gray-700">
            <div className="flex items-center justify-between gap-2">
                <a
                    href={summary?.profileUrl || '#'}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="friend-name text-2xl font-semibold truncate hover:underline"
                >
                    {summary?.persona || 'Account Summary'}
                </a>
                {summary && (
                    <div className="flex items-center gap-1 flex-shrink-0">
                        <a
                            href={`https://steamcommunity.com/profiles/${summary.id64}`}
                            target="_blank"
                            rel="noopener noreferrer"
                            title="Steam"
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
                        >
                            <img
                                src="https://steamcommunity.com/favicon.ico"
                                alt="Steam"
                                className="w-4 h-4"
                                style={{imageRendering: 'auto'}}
                            />
                        </a>
                        <a
                            href={`https://www.faceit.com/en/search/player/${summary.id64}`}
                            target="_blank"
                            rel="noopener noreferrer"
                            title="Faceit"
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
                        >
                            <img
                                src="https://www.faceit.com/favicon.ico"
                                alt="Faceit"
                                className="w-4 h-4"
                                style={{imageRendering: 'auto'}}
                            />
                        </a>
                        <a
                            href={`https://csstats.gg/player/${summary.id64}`}
                            target="_blank"
                            rel="noopener noreferrer"
                            title="CSStats.gg"
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
                        >
                            <img
                                src="https://csstats.gg/favicon.ico"
                                alt="CSStats.gg"
                                className="w-4 h-4"
                                style={{imageRendering: 'auto'}}
                            />
                        </a>
                        <a
                            href={`https://leetify.com/app/profile/${summary.id64}`}
                            target="_blank"
                            rel="noopener noreferrer"
                            title="Leetify"
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-gray-100 dark:hover:bg-gray-700 transition-colors"
                        >
                            <img
                                src="https://leetify.com/favicon.ico"
                                alt="Leetify"
                                className="w-4 h-4"
                                style={{imageRendering: 'auto'}}
                            />
                        </a>
                    </div>
                )}
            </div>

            {isLoading ? (
                <div className="flex items-center justify-center py-8">
                    <div className="spinner"/>
                </div>
            ) : (
                <>
                    <div className="relative">
                        <dl className="grid grid-cols-2 gap-3 text-sm mt-3">
                            <div>
                                <dt className="text-gray-500 dark:text-gray-400">Ban Status</dt>
                                <dd>{summary ? formatBanStatus(summary) : '—'}</dd>
                            </div>
                            <div>
                                <dt className="text-gray-500 dark:text-gray-400">Account Age</dt>
                                <dd>{summary ? formatAccountAge(summary.timeCreated) : '—'}</dd>
                            </div>
                        </dl>
                        {summary && (
                            <button
                                type="button"
                                onClick={copyToClipboard}
                                title="Copy text summary to clipboard"
                                className="absolute bottom-0 right-0 w-8 h-8 inline-flex items-center justify-center rounded border border-gray-300 bg-white text-gray-700 hover:bg-gray-100 dark:border-gray-600 dark:bg-gray-700 dark:text-gray-300 dark:hover:bg-gray-600 transition-colors"
                            >
                                <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                    <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2"
                                          d="M8 16H6a2 2 0 01-2-2V6a2 2 0 012-2h8a2 2 0 012 2v2m-6 12h8a2 2 0 002-2v-8a2 2 0 00-2-2h-8a2 2 0 00-2 2v8a2 2 0 002 2z"/>
                                </svg>
                            </button>
                        )}
                    </div>

                    {/* Friends List Section */}
                    {summary && (
                        <div className="mt-6 pt-6 border-gray-200 dark:border-gray-700">
                            <div className="flex items-center justify-between mb-4">
                                <h2 className="text-xl font-semibold">Friends List</h2>
                                {friends.length > 0 && (
                                    <div className="flex items-center gap-2 text-sm text-gray-500 dark:text-gray-400">
                                        <span>{friends.length} friends listed</span>
                                        {vacCount > 0 && (
                                            <span className="badge bg-rose-100 text-rose-700 ring-1 ring-rose-200">
                                                {vacCount} VAC ban{vacCount !== 1 ? 's' : ''}
                                            </span>
                                        )}
                                        {gameCount > 0 && (
                                            <span className="badge bg-amber-100 text-amber-700 ring-1 ring-amber-200">
                                                {gameCount} Game Ban{gameCount !== 1 ? 's' : ''}
                                            </span>
                                        )}
                                    </div>
                                )}
                            </div>
                            {friends.length > 0 ? (
                                <ul className="border-t border-gray-100 dark:border-gray-700 divide-y divide-gray-100 dark:divide-gray-700 -mx-4 sm:-mx-6">
                                    {sortedFriends.map((friend) => (
                                        <li key={friend.player.steamid}>
                                            <a
                                                href={`/${friend.player.steamid}`}
                                                className="hover:bg-gray-50 dark:hover:bg-gray-800 bg-white dark:bg-gray-950/25 px-4 sm:px-6 py-4 flex items-center justify-between gap-4 block"
                                            >
                                                <div className="min-w-0 flex flex-col">
                                                    <span
                                                        className="friend-name block font-medium truncate hover:underline pointer-events-none"
                                                    >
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
                                                        <span
                                                            className="badge vac-badge bg-rose-100 text-rose-700 ring-1 ring-rose-200">VAC</span>
                                                    )}
                                                    {friend.bans.NumberOfGameBans > 0 && (
                                                        <span
                                                            className="badge game-badge bg-amber-100 text-amber-700 ring-1 ring-amber-200"
                                                            title="Game ban present"
                                                        >
                                                            Game Ban
                                                        </span>
                                                    )}
                                                </div>
                                            </a>
                                        </li>
                                    ))}
                                </ul>
                            ) : (
                                <div className="py-8 text-center text-gray-500 dark:text-gray-400">
                                    No friends data loaded
                                </div>
                            )}
                        </div>
                    )}
                </>
            )}
        </section>
    );
}

export default ProfileSection;
