import {useState, useEffect} from 'react';
import Header from './components/Header';
import SearchForm from './components/SearchForm';
import ProfileSection from './components/ProfileSection';
import NetworkGraph from './components/NetworkGraph';
import {useTheme} from './components/ThemeProvider';
import {useNetworkGraph} from './components/NetworkGraphProvider';
import type {ProfileSummary, FriendData, SteamID64} from './types/steam';
import {getFriendsOfFriends} from './utils/steamApi';

function App() {
    const {theme} = useTheme();
    const {showNetworkGraph, setShowNetworkGraph, setProfileData} = useNetworkGraph();
    const [status, setStatus] = useState<{ message: string; kind: 'info' | 'warn' | 'error' }>({
        message: '—',
        kind: 'info',
    });
    const [profileSummary, setProfileSummary] = useState<ProfileSummary | null>(null);
    const [friends, setFriends] = useState<FriendData[]>([]);
    const [friendsOfFriends, setFriendsOfFriends] = useState<Map<SteamID64, FriendData[]>>(new Map());
    const [isLoading, setIsLoading] = useState(false);
    const [isLoadingNetwork, setIsLoadingNetwork] = useState(false);

    useEffect(() => {
        // Apply theme to document element
        if (theme === 'dark') {
            document.documentElement.classList.add('dark');
        } else {
            document.documentElement.classList.remove('dark');
        }
    }, [theme]);

    // Update profile data in context when it changes
    useEffect(() => {
        setProfileData({
            summary: profileSummary,
            friends,
            friendsOfFriends,
        });
    }, [profileSummary, friends, friendsOfFriends, setProfileData]);

    // When showing network graph from menu, ensure we have friends-of-friends data
    useEffect(() => {
        if (showNetworkGraph && friendsOfFriends.size === 0 && friends.length > 0) {
            setIsLoadingNetwork(true);
            const loadFoF = async () => {
                try {
                    const friendIds = friends.map(f => f.player.steamid);
                    const fofData = await getFriendsOfFriends(friendIds, 5);
                    setFriendsOfFriends(fofData);
                } catch (err) {
                    console.error('Failed to fetch friends of friends:', err);
                    alert('Failed to load network data. Some profiles may be private.');
                } finally {
                    setIsLoadingNetwork(false);
                }
            };
            loadFoF();
        }
    }, [showNetworkGraph, friends, friendsOfFriends]);

    const handleProfileLoadWithUrl = (summary: ProfileSummary) => {
        setProfileSummary(summary);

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
        <div className="page-container">
            <div className="content-wrapper">
                <Header/>

                <SearchForm
                    status={status}
                    onStatusChange={setStatus}
                    onProfileLoad={handleProfileLoadWithUrl}
                    onFriendsLoad={(friendsData) => {
                        setFriends(friendsData);
                        setIsLoading(false);
                    }}
                    onLoadingStart={() => {
                        setIsLoading(true);
                    }}
                />

                {(profileSummary || isLoading) && (
                    <ProfileSection
                        summary={profileSummary}
                        friends={friends}
                        friendsOfFriends={friendsOfFriends}
                        onFriendsOfFriendsUpdate={setFriendsOfFriends}
                        isLoading={isLoading}
                    />
                )}
            </div>
            
            {/* Network Graph Modal */}
            {showNetworkGraph && profileSummary && friends.length > 0 && !isLoadingNetwork && (
                <NetworkGraph
                    mainProfile={profileSummary}
                    friends={friends}
                    friendsOfFriends={friendsOfFriends}
                    onClose={() => setShowNetworkGraph(false)}
                />
            )}
        </div>
    );
}

export default App;
