import { useState, useEffect } from 'react';
import Header from './components/Header';
import SearchForm from './components/SearchForm';
import ProfileSection from './components/ProfileSection';
import FriendsSection from './components/FriendsSection';
import { useTheme } from './components/ThemeProvider';
import type { ProfileSummary, FriendData } from './types/steam';

function App() {
  const { theme } = useTheme();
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

  return (
    <div className="min-h-screen bg-slate-50 text-slate-800 dark:bg-slate-900 dark:text-slate-100">
      <div className="max-w-4xl mx-auto p-4 sm:p-6">
        <Header />

        <SearchForm
          onStatusChange={setStatus}
          onProfileLoad={(summary) => {
            setProfileSummary(summary);
            setIsLoadingProfile(false);
          }}
          onFriendsLoad={(friendsData) => {
            setFriends(friendsData);
            setIsLoadingFriends(false);
          }}
          onLoadingStart={() => {
            setIsLoadingProfile(true);
            setIsLoadingFriends(true);
          }}
        />

        <div className="text-sm text-slate-700 dark:text-slate-300 mt-4">
          <span className={status.kind === 'error' ? 'text-rose-700' : status.kind === 'warn' ? 'text-amber-700' : ''}>
            {status.message}
          </span>
        </div>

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
