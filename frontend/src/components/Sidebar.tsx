import React from 'react';
import { useAuth } from '../context/AuthContext';
import {
  Home,
  Hash,
  PlusSquare,
  User as UserIcon,
  LogOut,
  LogIn,
  Sparkles,
  Flame,
  ShieldCheck,
  Compass,
  Sun,
  Moon,
  Bell
} from 'lucide-react';

interface SidebarProps {
  activeTab: string;
  setActiveTab: (tab: string) => void;
  onOpenCreatePost: () => void;
  onOpenAuthModal: () => void;
  onSelectUser: (username: string) => void;
  onOpenNotifications: () => void;
}

export const Sidebar: React.FC<SidebarProps> = ({
  activeTab,
  setActiveTab,
  onOpenCreatePost,
  onOpenAuthModal,
  onSelectUser,
  onOpenNotifications
}) => {
  const { user, logout, theme, toggleTheme } = useAuth();

  return (
    <aside className="w-64 shrink-0 hidden lg:flex flex-col h-[calc(100vh-37px)] sticky top-[37px] border-r border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-950 p-4 justify-between transition-colors">
      <div className="space-y-6">
        {/* Brand Header */}
        <div className="flex items-center justify-between px-2">
          <div className="flex items-center space-x-3">
            <div className="w-10 h-10 rounded-2xl bg-gradient-to-tr from-emerald-500 via-teal-500 to-cyan-500 p-0.5 shadow-lg shadow-emerald-500/20 flex items-center justify-center">
              <div className="w-full h-full bg-slate-900 dark:bg-slate-950 rounded-[14px] flex items-center justify-center">
                <Sparkles className="w-5 h-5 text-emerald-400 animate-pulse" />
              </div>
            </div>
            <div>
              <h1 className="font-bold text-lg text-slate-900 dark:text-white tracking-tight leading-none">
                Niche<span className="text-emerald-500 dark:text-emerald-400">Pulse</span>
              </h1>
              <p className="text-[11px] text-slate-500 dark:text-slate-400 font-medium">Curated Social Network</p>
            </div>
          </div>
        </div>

        {/* Primary Navigation */}
        <nav className="space-y-1">
          <button
            onClick={() => setActiveTab('feed')}
            className={`w-full flex items-center space-x-3 px-3.5 py-3 rounded-xl font-medium text-sm transition-all ${
              activeTab === 'feed'
                ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20 font-semibold shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-900'
            }`}
          >
            <Home className="w-5 h-5" />
            <span>Curated Feed</span>
          </button>

          <button
            onClick={() => setActiveTab('explore')}
            className={`w-full flex items-center space-x-3 px-3.5 py-3 rounded-xl font-medium text-sm transition-all ${
              activeTab === 'explore'
                ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20 font-semibold shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-900'
            }`}
          >
            <Compass className="w-5 h-5" />
            <span>Explore Hashtags</span>
          </button>

          {user && (
            <button
              onClick={onOpenNotifications}
              className="w-full flex items-center justify-between px-3.5 py-3 rounded-xl font-medium text-sm text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-900 transition-all"
            >
              <div className="flex items-center space-x-3">
                <Bell className="w-5 h-5 text-amber-500 dark:text-amber-400" />
                <span>Notifications</span>
              </div>
              <span className="w-2 h-2 rounded-full bg-emerald-500 animate-ping" />
            </button>
          )}

          {user && (
            <button
              onClick={() => {
                onSelectUser(user.username);
                setActiveTab('profile');
              }}
              className={`w-full flex items-center space-x-3 px-3.5 py-3 rounded-xl font-medium text-sm transition-all ${
                activeTab === 'profile'
                  ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20 font-semibold shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-900'
              }`}
            >
              <UserIcon className="w-5 h-5" />
              <span>My Profile</span>
            </button>
          )}

          {/* Day / Night Mode Filter Button */}
          <button
            onClick={toggleTheme}
            className="w-full flex items-center justify-between px-3.5 py-3 rounded-xl font-medium text-sm text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-100 hover:bg-slate-100 dark:hover:bg-slate-900 transition-all border border-slate-200 dark:border-slate-800/80 my-2"
          >
            <div className="flex items-center space-x-3">
              {theme === 'night' ? (
                <Moon className="w-5 h-5 text-indigo-400" />
              ) : (
                <Sun className="w-5 h-5 text-amber-500" />
              )}
              <span>{theme === 'night' ? 'Night Mode' : 'Day Mode'}</span>
            </div>
            <span className="text-[11px] font-bold px-2 py-0.5 rounded-full bg-slate-200 dark:bg-slate-800 text-slate-700 dark:text-slate-300">
              {theme === 'night' ? '🌙 Night' : '☀️ Day'}
            </span>
          </button>
        </nav>

        {/* Create Post CTA Button */}
        <button
          onClick={onOpenCreatePost}
          className="w-full py-3 px-4 bg-gradient-to-r from-emerald-500 to-teal-500 hover:from-emerald-400 hover:to-teal-400 text-slate-950 font-bold rounded-xl shadow-lg shadow-emerald-500/20 flex items-center justify-center space-x-2 transition-all transform active:scale-95"
        >
          <PlusSquare className="w-5 h-5" />
          <span>New Post</span>
        </button>

        {/* User Niche Preferences Widget */}
        {user && Array.isArray(user.preferred_hashtags) && user.preferred_hashtags.length > 0 && (
          <div className="bg-slate-100 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800/80 rounded-2xl p-3.5 space-y-2">
            <div className="flex items-center justify-between text-xs text-slate-500 dark:text-slate-400">
              <span className="font-semibold text-slate-700 dark:text-slate-300 flex items-center gap-1.5">
                <Flame className="w-3.5 h-3.5 text-amber-500 dark:text-amber-400" />
                My Niche Feeds
              </span>
            </div>
            <div className="flex flex-wrap gap-1.5 pt-1">
              {(user.preferred_hashtags || []).map((tag) => (
                <span
                  key={tag}
                  onClick={() => setActiveTab('feed')}
                  className="cursor-pointer text-[11px] px-2 py-1 rounded-md bg-emerald-500/10 text-emerald-700 dark:text-emerald-300 hover:bg-emerald-500/20 border border-emerald-500/20 font-medium transition-colors"
                >
                  {tag}
                </span>
              ))}
            </div>
          </div>
        )}
      </div>

      {/* User Footer Account Card */}
      <div className="border-t border-slate-200 dark:border-slate-800/80 pt-4">
        {user ? (
          <div className="flex items-center justify-between p-2.5 rounded-xl bg-slate-100 dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800/90">
            <div
              onClick={() => {
                onSelectUser(user.username);
                setActiveTab('profile');
              }}
              className="flex items-center space-x-2.5 cursor-pointer min-w-0"
            >
              <img
                src={user.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${user.username}`}
                alt={user.name}
                className="w-9 h-9 rounded-full object-cover border border-slate-300 dark:border-slate-700 shrink-0"
                referrerPolicy="no-referrer"
              />
              <div className="min-w-0">
                <p className="text-xs font-bold text-slate-900 dark:text-white truncate flex items-center gap-1">
                  {user.name}
                  {user.is_private && <ShieldCheck className="w-3 h-3 text-amber-500 dark:text-amber-400 shrink-0" />}
                </p>
                <p className="text-[11px] text-slate-500 dark:text-slate-400 truncate">@{user.username}</p>
              </div>
            </div>

            <button
              onClick={logout}
              className="p-1.5 text-slate-400 hover:text-rose-500 rounded-lg hover:bg-slate-200 dark:hover:bg-slate-800 transition-colors"
              title="Logout"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>
        ) : (
          <button
            onClick={onOpenAuthModal}
            className="w-full py-2.5 px-4 bg-slate-100 hover:bg-slate-200 dark:bg-slate-900 dark:hover:bg-slate-800 border border-slate-300 dark:border-slate-700 text-slate-900 dark:text-white font-semibold text-xs rounded-xl flex items-center justify-center space-x-2 transition-colors"
          >
            <LogIn className="w-4 h-4 text-emerald-500 dark:text-emerald-400" />
            <span>Login / Register</span>
          </button>
        )}
      </div>
    </aside>
  );
};
