import type {ProfileSummary} from '../types/steam';

interface ProfileSectionProps {
    summary: ProfileSummary | null;
    isLoading: boolean;
}

function ProfileSection({summary, isLoading}: ProfileSectionProps) {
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
            className="mt-6 bg-white dark:bg-slate-800 rounded-2xl shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 p-4 sm:p-6">
            <div className="flex items-center justify-between gap-2">
                <a
                    href={summary?.profileUrl || '#'}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="friend-name text-lg font-semibold truncate hover:underline"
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
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-slate-100 dark:hover:bg-slate-700 transition-colors"
                        >
                            <img
                                src="https://steamcommunity.com/favicon.ico"
                                alt="Steam"
                                className="w-4 h-4"
                                style={{imageRendering: 'auto'}}
                            />
                        </a>
                        <a
                            href={`https://www.faceit.com/en/search/players?q=${encodeURIComponent(summary.persona || '')}`}
                            target="_blank"
                            rel="noopener noreferrer"
                            title="Faceit"
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-slate-100 dark:hover:bg-slate-700 transition-colors"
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
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-slate-100 dark:hover:bg-slate-700 transition-colors"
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
                            className="inline-flex items-center justify-center w-6 h-6 rounded hover:bg-slate-100 dark:hover:bg-slate-700 transition-colors"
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
                <div className="relative">
                    <dl className="grid grid-cols-2 gap-3 text-sm mt-3">
                        <div>
                            <dt className="text-slate-500 dark:text-slate-400">Ban Status</dt>
                            <dd>{summary ? formatBanStatus(summary) : '—'}</dd>
                        </div>
                        <div>
                            <dt className="text-slate-500 dark:text-slate-400">Account Age</dt>
                            <dd>{summary ? formatAccountAge(summary.timeCreated) : '—'}</dd>
                        </div>
                    </dl>
                    {summary && (
                        <button
                            type="button"
                            onClick={copyToClipboard}
                            title="Copy text summary to clipboard"
                            className="absolute bottom-0 right-0 w-8 h-8 inline-flex items-center justify-center rounded border border-slate-300 bg-white text-slate-700 hover:bg-slate-100 dark:border-slate-600 dark:bg-slate-700 dark:text-slate-300 dark:hover:bg-slate-600 transition-colors"
                        >
                            <svg className="w-4 h-4" fill="none" stroke="currentColor" viewBox="0 0 24 24">
                                <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2"
                                      d="M8 16H6a2 2 0 01-2-2V6a2 2 0 012-2h8a2 2 0 012 2v2m-6 12h8a2 2 0 002-2v-8a2 2 0 00-2-2h-8a2 2 0 00-2 2v8a2 2 0 002 2z"/>
                            </svg>
                        </button>
                    )}
                </div>
            )}
        </section>
    );
}

export default ProfileSection;
