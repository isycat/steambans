import type { FriendData } from '../types/steam';

interface FriendsSectionProps {
  friends: FriendData[];
  isLoading: boolean;
}

function FriendsSection({ friends, isLoading }: FriendsSectionProps) {
  const vacCount = friends.filter((f) => f.bans.VACBanned).length;
  const gameCount = friends.filter((f) => f.bans.NumberOfGameBans > 0).length;

  return (
    <section className="mt-6 bg-white dark:bg-slate-800 rounded-2xl shadow-sm ring-1 ring-slate-200 dark:ring-slate-700 p-0">
      <div className="px-4 sm:px-6 py-4 flex items-center justify-between">
        <h2 className="text-lg font-semibold">Friends List</h2>
        {friends.length > 0 && (
          <div className="flex items-center gap-2 text-sm text-slate-500 dark:text-slate-400">
            <span>{friends.length} friends</span>
            {(vacCount > 0 || gameCount > 0) && (
              <span>
                ({vacCount > 0 && `${vacCount} VAC`}
                {vacCount > 0 && gameCount > 0 && ', '}
                {gameCount > 0 && `${gameCount} Game`})
              </span>
            )}
          </div>
        )}
      </div>

      {isLoading ? (
        <div className="flex items-center justify-center py-8">
          <div className="spinner" />
        </div>
      ) : (
        <div>
          {friends.length > 0 ? (
            <ul className="divide-y divide-slate-100 dark:divide-slate-700">
              {friends.map((friend) => (
                <li key={friend.player.steamid} className="p-4 sm:p-5 flex items-center justify-between gap-4">
                  <div className="min-w-0">
                    <a
                      href={friend.player.profileurl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="block font-medium truncate hover:underline"
                    >
                      {friend.player.personaname}
                    </a>
                    <div className="text-xs text-slate-500 dark:text-slate-400 mt-0.5">
                      {friend.player.steamid}
                    </div>
                  </div>
                  <div className="flex items-center gap-2 shrink-0">
                    {!friend.bans.VACBanned && friend.bans.NumberOfGameBans === 0 && (
                      <span className="badge bg-emerald-100 text-emerald-700 ring-1 ring-emerald-200">No Bans</span>
                    )}
                    {friend.bans.VACBanned && (
                      <span className="badge bg-rose-100 text-rose-700 ring-1 ring-rose-200">VAC</span>
                    )}
                    {friend.bans.NumberOfGameBans > 0 && (
                      <span
                        className="badge bg-amber-100 text-amber-700 ring-1 ring-amber-200"
                        title="Game ban present"
                      >
                        Game Ban
                      </span>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          ) : (
            <div className="px-4 sm:px-6 py-8 text-center text-slate-500 dark:text-slate-400">
              No friends data loaded
            </div>
          )}
        </div>
      )}
    </section>
  );
}

export default FriendsSection;
