import React, { useState, useEffect } from 'react';
import { User } from '../types';
import { apiService } from '../services/api';
import { X, Search, Users, UserCheck, Loader2, Lock } from 'lucide-react';

interface UserListModalProps {
  isOpen: boolean;
  type: 'followers' | 'following';
  username: string;
  onClose: () => void;
  onSelectUser: (selectedUsername: string) => void;
}

export const UserListModal: React.FC<UserListModalProps> = ({
  isOpen,
  type,
  username,
  onClose,
  onSelectUser
}) => {
  const [users, setUsers] = useState<User[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState('');

  useEffect(() => {
    if (!isOpen) return;

    const fetchList = async () => {
      setIsLoading(true);
      try {
        let list: User[] = [];
        if (type === 'followers') {
          list = await apiService.getFollowersList(username);
        } else {
          list = await apiService.getFollowingList(username);
        }
        setUsers(list);
      } catch (err) {
        console.error(`Failed to fetch ${type} for ${username}:`, err);
        setUsers([]);
      } finally {
        setIsLoading(false);
      }
    };

    fetchList();
  }, [isOpen, type, username]);

  if (!isOpen) return null;

  const filteredUsers = users.filter(u =>
    u.username.toLowerCase().includes(searchQuery.toLowerCase()) ||
    u.name.toLowerCase().includes(searchQuery.toLowerCase()) ||
    (u.bio && u.bio.toLowerCase().includes(searchQuery.toLowerCase()))
  );

  return (
    <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-3xl max-w-md w-full p-6 text-slate-900 dark:text-slate-100 shadow-2xl relative max-h-[85vh] flex flex-col transition-colors">
        {/* Header */}
        <div className="flex items-center justify-between pb-4 border-b border-slate-200 dark:border-slate-800">
          <div className="flex items-center space-x-2.5">
            <div className="p-2 bg-emerald-500/10 border border-emerald-500/20 rounded-xl text-emerald-600 dark:text-emerald-400">
              <Users className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-bold capitalize text-slate-900 dark:text-white">
                {type}
              </h2>
              <p className="text-[11px] text-slate-500 dark:text-slate-400 font-mono">@{username}</p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="text-slate-400 hover:text-slate-900 dark:hover:text-white p-1 rounded-lg"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Search Input */}
        <div className="pt-4 pb-2">
          <div className="relative">
            <Search className="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3 top-2.5" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={`Search ${type}...`}
              className="w-full bg-slate-100 dark:bg-slate-800/80 border border-slate-200 dark:border-slate-700 rounded-xl pl-9 pr-3.5 py-2 text-xs text-slate-900 dark:text-white placeholder-slate-400 dark:placeholder-slate-500 focus:outline-none focus:border-emerald-500"
            />
          </div>
        </div>

        {/* User List Content */}
        <div className="flex-1 overflow-y-auto py-2 space-y-2 pr-1 min-h-[220px]">
          {isLoading ? (
            <div className="flex flex-col items-center justify-center py-12 space-y-2 text-slate-400">
              <Loader2 className="w-6 h-6 animate-spin text-emerald-500" />
              <p className="text-xs">Loading {type}...</p>
            </div>
          ) : filteredUsers.length === 0 ? (
            <div className="text-center py-12 text-slate-400 dark:text-slate-500 space-y-1">
              <p className="text-xs font-semibold">No {type} found</p>
              {searchQuery && (
                <p className="text-[11px] text-slate-500">Try a different search term</p>
              )}
            </div>
          ) : (
            filteredUsers.map((u) => (
              <div
                key={u.id || u.username}
                onClick={() => {
                  onSelectUser(u.username);
                  onClose();
                }}
                className="flex items-center justify-between p-3 rounded-2xl bg-slate-50 dark:bg-slate-800/40 hover:bg-slate-100 dark:hover:bg-slate-800 border border-slate-200/60 dark:border-slate-800/80 cursor-pointer transition-all group"
              >
                <div className="flex items-center space-x-3 truncate">
                  <img
                    src={u.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${u.username}`}
                    alt={u.name}
                    className="w-10 h-10 rounded-xl object-cover border border-slate-200 dark:border-slate-700 shrink-0"
                    referrerPolicy="no-referrer"
                  />
                  <div className="truncate">
                    <p className="text-xs font-bold text-slate-900 dark:text-white truncate group-hover:text-emerald-600 dark:group-hover:text-emerald-400 transition-colors">
                      {u.name}
                    </p>
                    <p className="text-[10px] text-slate-500 dark:text-slate-400 font-mono truncate">
                      @{u.username}
                    </p>
                    {u.bio && (
                      <p className="text-[10px] text-slate-600 dark:text-slate-400 truncate max-w-[200px]">
                        {u.bio}
                      </p>
                    )}
                  </div>
                </div>

                <button
                  type="button"
                  className="px-3 py-1.5 rounded-xl bg-slate-200 dark:bg-slate-800 text-slate-800 dark:text-slate-200 group-hover:bg-emerald-500 group-hover:text-slate-950 font-bold text-[11px] transition-all shrink-0 ml-2"
                >
                  View
                </button>
              </div>
            ))
          )}
        </div>
      </div>
    </div>
  );
};
