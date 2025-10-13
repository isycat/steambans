import ProfileLinks from './ProfileLinks';
import BanStatusDisplay from './BanStatusDisplay';
import FriendsList from './FriendsList';
import Badge from './Badge';
import type {ProfileSummary, FriendData, SteamID64} from '../types/steam';
import {getYearsBetween, isPotentialSmurf} from '../utils/dateUtils';

interface ProfileSectionProps {
    summary: ProfileSummary | null;
    friends: FriendData[];
    friendsOfFriends: Map<SteamID64, FriendData[]>;
    onFriendsOfFriendsUpdate: (data: Map<SteamID64, FriendData[]>) => void;
    isLoading: boolean;
}

function ProfileSection({summary, friends, isLoading}: ProfileSectionProps) {
    // Check if any friend has a similar name to the main profile
    const hasSimilarNamedFriend = summary && friends.some(friend => 
        isPotentialSmurf(friend, summary)
    );
    
    const generateTextSummary = (summary: ProfileSummary): string => {
        let text: string = `${summary.id64} summary:`;

        // Ban status
        if (summary.vacBanned || summary.gameBans > 0) {
            const banParts: string[] = [];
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
            const date: Date = new Date(summary.timeCreated * 1000);
            const years: number = getYearsBetween(date);
            const formattedDate: string = date.toLocaleDateString('en-US', {year: 'numeric', month: 'short', day: 'numeric'});
            text += `, created ${formattedDate} (${years} year${years !== 1 ? 's' : ''}) ago`;
        }

        // CS2 playtime
        if (summary.cs2PlaytimeMinutes !== undefined && summary.cs2PlaytimeMinutes > 0) {
            const hours: number = Math.floor(summary.cs2PlaytimeMinutes / 60);
            if (hours < 1) {
                text += `, ${summary.cs2PlaytimeMinutes} minutes on CS2`;
            } else {
                text += `, ${hours.toLocaleString()} hours on CS2`;
            }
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
        const years = getYearsBetween(date);
        const formattedDate = date.toLocaleDateString('en-US', {year: 'numeric', month: 'short', day: 'numeric'});
        return `${formattedDate} (${years} years)`;
    };

    const formatPlaytime = (minutes?: number) => {
        if (minutes === undefined || minutes === 0) return '—';
        const hours = Math.floor(minutes / 60);
        if (hours < 1) return `${minutes} min`;
        return `${hours.toLocaleString()} hrs`;
    };

    return (
        <section className="mt-6 card p-4 sm:p-6 pb-0 sm:pb-0 overflow-hidden">
            <div className="flex items-center justify-between gap-2">
                <div className="flex items-center gap-2 min-w-0">
                    <a
                        href={summary?.profileUrl || '#'}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="friend-name text-2xl font-semibold truncate hover:underline"
                    >
                        {summary?.persona || 'Account Summary'}
                    </a>
                </div>
                {summary && <ProfileLinks steamId64={summary.id64}/>}
            </div>

            {/* Badge row directly below title */}
            {summary && (
                <div className="flex gap-1 flex-wrap mt-2">
                    {hasSimilarNamedFriend && (
                        <Badge variant="smurf" title="Has friend(s) with similar name">Smurf?</Badge>
                    )}
                    <BanStatusDisplay summary={summary}/>
                </div>
            )}

            {isLoading ? (
                <div className="flex items-center justify-center py-8">
                    <div className="spinner"/>
                </div>
            ) : (
                <>
                    <div className="relative">
                        <dl className="grid grid-cols-2 gap-3 text-sm mt-3">
                            <div>
                                <dt className="text-muted">Account Age</dt>
                                <dd>{summary ? formatAccountAge(summary.timeCreated) : '—'}</dd>
                            </div>
                            <div>
                                <dt className="text-muted">CS2 Playtime</dt>
                                <dd>{summary ? formatPlaytime(summary.cs2PlaytimeMinutes) : '—'}</dd>
                            </div>
                        </dl>
                        {summary && (
                            <button
                                type="button"
                                onClick={copyToClipboard}
                                title="Copy text summary to clipboard"
                                className="absolute bottom-0 right-0 copy-button"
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
                            <FriendsList friends={friends} mainProfile={summary}/>
                        </div>
                    )}
                </>
            )}
        </section>
    );
}

export default ProfileSection;
