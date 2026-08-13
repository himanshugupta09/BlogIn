import React from 'react';
import { INITIAL_HASHTAGS, MOCK_USERS } from '../services/mockData';
import { Compass, Hash, Sparkles, TrendingUp, Users, ArrowRight } from 'lucide-react';

interface ExplorePageProps {
  onSelectHashtag: (tag: string) => void;
  onSelectUser: (username: string) => void;
}

export const ExplorePage: React.FC<ExplorePageProps> = ({
  onSelectHashtag,
  onSelectUser
}) => {
  const accounts = Object.values(MOCK_USERS);

  return (
    <div className="max-w-2xl mx-auto py-5 px-4 space-y-6 pb-24">
      <div className="flex items-center space-x-2">
        <Compass className="w-6 h-6 text-emerald-500 dark:text-emerald-400 animate-pulse" />
        <div>
          <h1 className="text-xl font-bold text-slate-900 dark:text-white tracking-tight">Explore & Discover</h1>
          <p className="text-xs text-slate-500 dark:text-slate-400">Discover vibrant niche communities & top creators</p>
        </div>
      </div>

      {/* Featured Niche Categories */}
      <div className="space-y-3">
        <h2 className="text-xs font-bold text-slate-500 dark:text-slate-300 uppercase tracking-wider flex items-center gap-1.5">
          <TrendingUp className="w-4 h-4 text-emerald-500 dark:text-emerald-400" />
          Trending Niche Hashtags
        </h2>

        <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
          {INITIAL_HASHTAGS.map((tag, idx) => (
            <div
              key={tag}
              onClick={() => onSelectHashtag(tag)}
              className="bg-white/90 dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 hover:border-emerald-500/50 p-4 rounded-2xl cursor-pointer transition-all duration-200 group shadow-sm"
            >
              <div className="flex items-center justify-between mb-2">
                <span className="p-2 rounded-xl bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 group-hover:bg-emerald-500/20 transition-colors">
                  <Hash className="w-4 h-4" />
                </span>
                <span className="text-[10px] text-slate-400 dark:text-slate-500 font-mono">#{idx + 1}</span>
              </div>
              <h3 className="font-bold text-sm text-slate-900 dark:text-slate-100 group-hover:text-emerald-600 dark:group-hover:text-emerald-400 transition-colors">
                {tag}
              </h3>
              <p className="text-[11px] text-slate-500 dark:text-slate-400 mt-1">
                {230 + idx * 64} posts • Active community
              </p>
            </div>
          ))}
        </div>
      </div>

      {/* Recommended Profiles */}
      <div className="space-y-3 pt-2">
        <h2 className="text-xs font-bold text-slate-500 dark:text-slate-300 uppercase tracking-wider flex items-center gap-1.5">
          <Users className="w-4 h-4 text-teal-600 dark:text-teal-400" />
          Active Community Leaders
        </h2>

        <div className="space-y-3">
          {accounts.map((u) => (
            <div
              key={u.id}
              onClick={() => onSelectUser(u.username)}
              className="bg-white/90 dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 hover:border-slate-300 dark:hover:border-slate-700 p-4 rounded-2xl cursor-pointer transition-all flex items-center justify-between group shadow-sm"
            >
              <div className="flex items-center space-x-3 min-w-0">
                <img
                  src={u.avatar}
                  alt={u.name}
                  className="w-12 h-12 rounded-full object-cover border border-slate-300 dark:border-slate-700 group-hover:border-emerald-500 transition-colors"
                  referrerPolicy="no-referrer"
                />
                <div className="min-w-0">
                  <h3 className="font-bold text-sm text-slate-900 dark:text-white group-hover:text-emerald-600 dark:group-hover:text-emerald-400 transition-colors truncate">
                    {u.name}
                  </h3>
                  <p className="text-xs text-slate-500 dark:text-slate-400 font-mono truncate">@{u.username}</p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400 line-clamp-1 mt-0.5">{u.bio}</p>
                </div>
              </div>

              <span className="flex items-center space-x-1 text-xs text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 px-3 py-1.5 rounded-xl border border-emerald-500/20 font-semibold group-hover:bg-emerald-500/20 transition-colors shrink-0">
                <span>View</span>
                <ArrowRight className="w-3.5 h-3.5" />
              </span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};
