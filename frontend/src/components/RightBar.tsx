import React from 'react';
import { useAuth } from '../context/AuthContext';
import { apiService } from '../services/api';
import { MOCK_USERS, INITIAL_HASHTAGS } from '../services/mockData';
import { Hash, UserPlus, Lock, Check, Sparkles, RefreshCw, Server, Search } from 'lucide-react';

interface RightBarProps {
  onSelectHashtag: (tag: string) => void;
  onSelectUser: (username: string) => void;
  searchQuery: string;
  setSearchQuery: (query: string) => void;
}

export const RightBar: React.FC<RightBarProps> = ({
  onSelectHashtag,
  onSelectUser,
  searchQuery,
  setSearchQuery
}) => {
  const { user, isBackendOnline, apiBaseUrl, checkBackendStatus } = useAuth();
  const [isPinging, setIsPinging] = React.useState(false);
  const [searchResults, setSearchResults] = React.useState<any[]>([]);
  const [isSearching, setIsSearching] = React.useState(false);

  React.useEffect(() => {
    if (!searchQuery.trim() || searchQuery.startsWith('#')) {
      setSearchResults([]);
      return;
    }

    const timer = setTimeout(async () => {
      setIsSearching(true);
      try {
        const users = await apiService.searchUsers(searchQuery);
        setSearchResults(users);
      } catch (e) {
        setSearchResults([]);
      } finally {
        setIsSearching(false);
      }
    }, 300);

    return () => clearTimeout(timer);
  }, [searchQuery]);

  const suggestedUsers = Object.values(MOCK_USERS).filter(
    u => u.username !== user?.username
  );

  const handlePing = async () => {
    setIsPinging(true);
    await checkBackendStatus();
    setIsPinging(false);
  };

  return (
    <aside className="w-80 shrink-0 hidden xl:flex flex-col h-[calc(100vh-37px)] sticky top-[37px] border-l border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950 p-4 space-y-5 overflow-y-auto transition-colors">
      {/* Quick Search */}
      <div className="relative">
        <Search className="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3.5 top-3" />
        <input
          type="text"
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          placeholder="Search users, posts or #hashtags..."
          className="w-full bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl pl-10 pr-4 py-2.5 text-xs text-slate-900 dark:text-white placeholder-slate-400 dark:placeholder-slate-500 focus:outline-none focus:border-emerald-500 focus:ring-1 focus:ring-emerald-500 transition-all"
        />

        {/* Live Search User Dropdown Results */}
        {searchQuery.trim() && !searchQuery.startsWith('#') && (
          <div className="absolute left-0 right-0 top-12 z-30 bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl shadow-xl p-2 space-y-1">
            {isSearching ? (
              <p className="text-[11px] text-slate-400 p-2 text-center">Searching users...</p>
            ) : searchResults.length === 0 ? (
              <p className="text-[11px] text-slate-400 p-2 text-center">No matching accounts found</p>
            ) : (
              searchResults.map((u) => (
                <div
                  key={u.id || u.username}
                  onClick={() => {
                    onSelectUser(u.username);
                    setSearchQuery('');
                  }}
                  className="flex items-center space-x-2.5 p-2 rounded-xl hover:bg-slate-100 dark:hover:bg-slate-800 cursor-pointer transition-colors"
                >
                  <img
                    src={u.avatar}
                    alt={u.name}
                    className="w-7 h-7 rounded-lg object-cover border border-slate-300 dark:border-slate-700"
                    referrerPolicy="no-referrer"
                  />
                  <div className="min-w-0 flex-1">
                    <p className="text-xs font-bold text-slate-900 dark:text-white truncate">{u.name}</p>
                    <p className="text-[10px] text-slate-400 truncate">@{u.username}</p>
                  </div>
                </div>
              ))
            )}
          </div>
        )}
      </div>


      {/* Backend Status Widget */}
      <div className="bg-slate-100/80 dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800 rounded-2xl p-4 space-y-3">
        <div className="flex items-center justify-between">
          <div className="flex items-center space-x-2">
            <Server className="w-4 h-4 text-emerald-600 dark:text-emerald-400" />
            <h3 className="text-xs font-bold text-slate-800 dark:text-slate-200">FastAPI Connection</h3>
          </div>
          <button
            onClick={handlePing}
            disabled={isPinging}
            className="p-1 text-slate-400 hover:text-slate-900 dark:hover:text-white rounded"
            title="Refresh Connection"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${isPinging ? 'animate-spin text-emerald-500 dark:text-emerald-400' : ''}`} />
          </button>
        </div>

        <div className="text-xs space-y-1">
          <p className="text-slate-500 dark:text-slate-400 text-[11px]">Active Endpoint:</p>
          <code className="text-[11px] font-mono bg-slate-200 dark:bg-slate-950 px-2 py-1 rounded border border-slate-300 dark:border-slate-800 text-amber-600 dark:text-amber-300 block truncate">
            {apiBaseUrl}
          </code>
        </div>

        <div className="pt-1 flex items-center justify-between text-[11px]">
          <span className="text-slate-500 dark:text-slate-400">JWT Interceptor:</span>
          <span className="text-emerald-600 dark:text-emerald-400 font-medium flex items-center gap-1">
            <Check className="w-3 h-3" /> Enabled
          </span>
        </div>
      </div>

      {/* Trending Hashtags */}
      <div className="bg-slate-100/60 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 rounded-2xl p-4 space-y-3">
        <div className="flex items-center justify-between">
          <h3 className="text-xs font-bold text-slate-800 dark:text-slate-200 flex items-center gap-1.5">
            <Hash className="w-4 h-4 text-emerald-600 dark:text-emerald-400" />
            Trending Niche Hashtags
          </h3>
          <Sparkles className="w-3.5 h-3.5 text-emerald-500 dark:text-emerald-400" />
        </div>

        <div className="space-y-2">
          {INITIAL_HASHTAGS.slice(0, 7).map((tag, idx) => (
            <div
              key={tag}
              onClick={() => onSelectHashtag(tag)}
              className="group flex items-center justify-between p-2 rounded-xl hover:bg-slate-200/80 dark:hover:bg-slate-800/80 cursor-pointer transition-colors"
            >
              <div>
                <p className="text-xs font-semibold text-emerald-600 dark:text-emerald-400 group-hover:text-emerald-500 dark:group-hover:text-emerald-300">
                  {tag}
                </p>
                <p className="text-[10px] text-slate-500 dark:text-slate-400">
                  {120 + idx * 45} curated posts
                </p>
              </div>
              <span className="text-[10px] font-mono text-slate-500 dark:text-slate-400 bg-slate-200 dark:bg-slate-800 px-2 py-0.5 rounded-full">
                #{idx + 1}
              </span>
            </div>
          ))}
        </div>
      </div>

      {/* Suggested Creators */}
      <div className="bg-slate-100/60 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 rounded-2xl p-4 space-y-3">
        <h3 className="text-xs font-bold text-slate-800 dark:text-slate-200 flex items-center gap-1.5">
          <UserPlus className="w-4 h-4 text-teal-600 dark:text-teal-400" />
          Suggested Accounts
        </h3>

        <div className="space-y-3">
          {suggestedUsers.slice(0, 3).map((u) => (
            <div
              key={u.id}
              onClick={() => onSelectUser(u.username)}
              className="flex items-center justify-between group cursor-pointer"
            >
              <div className="flex items-center space-x-2.5 min-w-0">
                <img
                  src={u.avatar}
                  alt={u.name}
                  className="w-9 h-9 rounded-full object-cover border border-slate-300 dark:border-slate-700"
                  referrerPolicy="no-referrer"
                />
                <div className="min-w-0">
                  <p className="text-xs font-bold text-slate-800 dark:text-slate-200 group-hover:text-emerald-600 dark:group-hover:text-emerald-400 transition-colors truncate flex items-center gap-1">
                    {u.name}
                    {u.is_private && <Lock className="w-3 h-3 text-amber-500 dark:text-amber-400 shrink-0" />}
                  </p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate">@{u.username}</p>
                </div>
              </div>

              <span className="text-[11px] font-medium text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 px-2.5 py-1 rounded-lg border border-emerald-500/20 hover:bg-emerald-500/20 transition-colors shrink-0">
                View
              </span>
            </div>
          ))}
        </div>
      </div>
    </aside>
  );
};
