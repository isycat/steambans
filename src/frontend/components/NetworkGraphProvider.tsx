import {createContext, useContext, useState, ReactNode} from 'react';
import type {ProfileSummary, FriendData, SteamID64} from '../types/steam';

interface NetworkGraphContextType {
    showNetworkGraph: boolean;
    setShowNetworkGraph: (show: boolean) => void;
    profileData: {
        summary: ProfileSummary | null;
        friends: FriendData[];
        friendsOfFriends: Map<SteamID64, FriendData[]>;
    };
    setProfileData: (data: {
        summary: ProfileSummary | null;
        friends: FriendData[];
        friendsOfFriends: Map<SteamID64, FriendData[]>;
    }) => void;
    triggerNetworkGraph: () => void;
}

const NetworkGraphContext = createContext<NetworkGraphContextType | undefined>(undefined);

export function NetworkGraphProvider({children}: {children: ReactNode}) {
    const [showNetworkGraph, setShowNetworkGraph] = useState(false);
    const [profileData, setProfileData] = useState<{
        summary: ProfileSummary | null;
        friends: FriendData[];
        friendsOfFriends: Map<SteamID64, FriendData[]>;
    }>({
        summary: null,
        friends: [],
        friendsOfFriends: new Map(),
    });

    const triggerNetworkGraph = () => {
        if (profileData.summary && profileData.friends.length > 0) {
            setShowNetworkGraph(true);
        }
    };

    return (
        <NetworkGraphContext.Provider value={{
            showNetworkGraph,
            setShowNetworkGraph,
            profileData,
            setProfileData,
            triggerNetworkGraph,
        }}>
            {children}
        </NetworkGraphContext.Provider>
    );
}

export function useNetworkGraph() {
    const context = useContext(NetworkGraphContext);
    if (!context) {
        throw new Error('useNetworkGraph must be used within NetworkGraphProvider');
    }
    return context;
}
