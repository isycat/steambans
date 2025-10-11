import {useState, useEffect} from 'react';
import Header from './components/Header';
import SearchForm from './components/SearchForm';
import ProfileSection from './components/ProfileSection';
import FriendsSection from './components/FriendsSection';
import {useTheme} from './components/ThemeProvider';
import type {ProfileSummary, FriendData} from './types/steam';

function App() {
    const {theme} = useTheme();
    const [status, setStatus] = useState<{ message: string; kind: 'info' | 'warn' | 'error' }>({
        message: '—',
        kind: 'info',
    });
    const [profileSummary, setProfileSummary] = useState<ProfileSummary | null>(null);
    const [friends, setFriends] = useState<FriendData[]>([]);
    const [isLoadingProfile, setIsLoadingProfile] = useState(false);
    const [isLoadingFriends, setIsLoadingFriends] = useState(false);

    useEffect(() => {
        // Apply theme to document element
        if (theme === 'dark') {
            document.documentElement.classList.add('dark');
        } else {
            document.documentElement.classList.remove('dark');
        }
    }, [theme]);

    const handleProfileLoadWithUrl = (summary: ProfileSummary) => {
        setProfileSummary(summary);
        setIsLoadingProfile(false);

        // Update URL with resolved Steam ID
        try {
            const newPath = '/' + encodeURIComponent(summary.id64);
            if (window.location.pathname !== newPath) {
                window.history.pushState({steamId: summary.id64}, '', newPath);
            }
        } catch (e) {
            console.warn('Could not update URL:', e);
        }
    };

    return (
        <div className="min-h-screen bg-slate-50 text-slate-800 dark:bg-slate-900 dark:text-slate-100">
            <div className="max-w-4xl mx-auto p-4 sm:p-6">
                <Header/>

                <SearchForm
                    status={status}
                    onStatusChange={setStatus}
                    onProfileLoad={handleProfileLoadWithUrl}
                    onFriendsLoad={(friendsData) => {
                        setFriends(friendsData);
                        setIsLoadingFriends(false);
                    }}
                    onLoadingStart={() => {
                        setIsLoadingProfile(true);
                        setIsLoadingFriends(true);
                    }}
                />

                <ProfileSection
                    summary={profileSummary}
                    isLoading={isLoadingProfile}
                />

                <FriendsSection
                    friends={friends}
                    isLoading={isLoadingFriends}
                />
            </div>
        </div>
    );
}

export default App;
