import React from 'react';
import { useAuth } from '../context/AuthContext';
import {
  Home,
  Compass,
  PlusSquare,
  User as UserIcon,
  Sparkles,
  LogIn,
  Sun,
  Moon,
  Bell
} from 'lucide-react';

interface NavbarMobileProps {
  activeTab: string;
  setActiveTab: (tab: string) => void;
  onOpenCreatePost: () => void;
  onOpenAuthModal: () => void;
  onSelectUser: (username: string) => void;
  onOpenNotifications: () => void;
}

export const NavbarMobile: React.FC<NavbarMobileProps> = ({
  activeTab,
  setActiveTab,
  onOpenCreatePost,
  onOpenAuthModal,
  onSelectUser,
  onOpenNotifications
}) => {
  const { user, theme, toggleTheme } = useAuth();

  return (
    <>
      {/* Top Mobile Bar */}
      <header className="lg:hidden sticky top-[37px] z-30 bg-white/90 dark:bg-slate-950/90 backdrop-blur-md border-b border-slate-200 dark:border-slate-800 px-4 py-3 flex items-center justify-between">
        <div className="flex items-center space-x-2.5">
          <div className="w-8 h-8 rounded-xl bg-gradient-to-tr from-emerald-500 to-teal-500 p-0.5 shadow-md flex items-center justify-center">
            <div className="w-full h-full bg-slate-900 dark:bg-slate-950 rounded-[10px] flex items-center justify-center">
              <Sparkles className="w-4 h-4 text-emerald-400" />
            </div>
          </div>
          <span className="font-bold text-base text-slate-900 dark:text-white tracking-tight">
            Niche<span className="text-emerald-500 dark:text-emerald-400">Pulse</span>
          </span>
        </div>

        <div className="flex items-center space-x-2">
          {user && (
            <button
              onClick={onOpenNotifications}
              className="p-1.5 rounded-xl bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-amber-500 relative"
              title="Notifications"
            >
              <Bell className="w-4 h-4" />
              <span className="absolute -top-0.5 -right-0.5 w-2 h-2 rounded-full bg-emerald-500 animate-pulse" />
            </button>
          )}

          {/* Day / Night Filter Toggle Button for Mobile Header */}
          <button
            onClick={toggleTheme}
            className="p-1.5 rounded-xl bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-slate-700 dark:text-slate-300"
            title={`Switch to ${theme === 'night' ? 'Day' : 'Night'} Mode`}
          >
            {theme === 'night' ? (
              <Moon className="w-4 h-4 text-indigo-400" />
            ) : (
              <Sun className="w-4 h-4 text-amber-500" />
            )}
          </button>

          {user ? (
            <img
              src={user.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${user.username}`}
              alt={user.name}
              onClick={() => {
                onSelectUser(user.username);
                setActiveTab('profile');
              }}
              className="w-8 h-8 rounded-full border border-slate-300 dark:border-slate-700 object-cover cursor-pointer"
              referrerPolicy="no-referrer"
            />
          ) : (
            <button
              onClick={onOpenAuthModal}
              className="p-1.5 bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-700 rounded-lg text-emerald-600 dark:text-emerald-400"
            >
              <LogIn className="w-4 h-4" />
            </button>
          )}
        </div>
      </header>

      {/* Bottom Mobile Navigation Bar */}
      <nav className="lg:hidden fixed bottom-0 left-0 right-0 z-40 bg-white/95 dark:bg-slate-950/95 backdrop-blur-lg border-t border-slate-200 dark:border-slate-800 px-6 py-2.5 flex items-center justify-around">
        <button
          onClick={() => setActiveTab('feed')}
          className={`flex flex-col items-center space-y-0.5 text-[10px] font-medium transition-colors ${
            activeTab === 'feed' ? 'text-emerald-600 dark:text-emerald-400 font-bold' : 'text-slate-500 dark:text-slate-400'
          }`}
        >
          <Home className="w-5 h-5" />
          <span>Feed</span>
        </button>

        <button
          onClick={() => setActiveTab('explore')}
          className={`flex flex-col items-center space-y-0.5 text-[10px] font-medium transition-colors ${
            activeTab === 'explore' ? 'text-emerald-600 dark:text-emerald-400 font-bold' : 'text-slate-500 dark:text-slate-400'
          }`}
        >
          <Compass className="w-5 h-5" />
          <span>Explore</span>
        </button>

        <button
          onClick={onOpenCreatePost}
          className="p-3 bg-gradient-to-tr from-emerald-500 to-teal-500 rounded-2xl text-slate-950 shadow-lg shadow-emerald-500/30 -mt-5"
        >
          <PlusSquare className="w-6 h-6" />
        </button>

        <button
          onClick={() => {
            if (user) {
              onSelectUser(user.username);
              setActiveTab('profile');
            } else {
              onOpenAuthModal();
            }
          }}
          className={`flex flex-col items-center space-y-0.5 text-[10px] font-medium transition-colors ${
            activeTab === 'profile' ? 'text-emerald-600 dark:text-emerald-400 font-bold' : 'text-slate-500 dark:text-slate-400'
          }`}
        >
          <UserIcon className="w-5 h-5" />
          <span>Profile</span>
        </button>
      </nav>
    </>
  );
};
