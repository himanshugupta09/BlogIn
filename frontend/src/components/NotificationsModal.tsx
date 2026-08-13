import React, { useState, useEffect } from 'react';
import { AppNotification } from '../types';
import { apiService } from '../services/api';
import { X, Bell, UserCheck, Check, Clock, Loader2, Sparkles, UserPlus } from 'lucide-react';

interface NotificationsModalProps {
  isOpen: boolean;
  onClose: () => void;
  onSelectUser: (username: string) => void;
}

export const NotificationsModal: React.FC<NotificationsModalProps> = ({
  isOpen,
  onClose,
  onSelectUser
}) => {
  const [notifications, setNotifications] = useState<AppNotification[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [acceptingIds, setAcceptingIds] = useState<Record<string | number, boolean>>({});

  const fetchNotifications = async () => {
    setIsLoading(true);
    try {
      const list = await apiService.getNotifications();
      setNotifications(list);
    } catch (err) {
      console.error('Failed to fetch notifications:', err);
      setNotifications([]);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    if (isOpen) {
      fetchNotifications();
    }
  }, [isOpen]);

  if (!isOpen) return null;

  const handleAcceptRequest = async (notif: AppNotification) => {
    const followerId = notif.actor_id || notif.id;
    setAcceptingIds(prev => ({ ...prev, [notif.id]: true }));

    try {
      await apiService.acceptFollowRequest(followerId);
      // Update notification state locally
      setNotifications(prev =>
        prev.map(n =>
          n.id === notif.id
            ? { ...n, type: 'follow_accepted', message: 'Accepted follow request' }
            : n
        )
      );
    } catch (err) {
      console.error('Failed to accept follow request:', err);
    } finally {
      setAcceptingIds(prev => ({ ...prev, [notif.id]: false }));
    }
  };

  const formatTime = (isoString: string) => {
    try {
      const d = new Date(isoString);
      return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    } catch {
      return 'Recently';
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-3xl max-w-md w-full p-6 text-slate-900 dark:text-slate-100 shadow-2xl relative max-h-[85vh] flex flex-col transition-colors">
        {/* Header */}
        <div className="flex items-center justify-between pb-4 border-b border-slate-200 dark:border-slate-800 shrink-0">
          <div className="flex items-center space-x-3">
            <div className="p-2.5 bg-emerald-500/10 border border-emerald-500/20 rounded-xl text-emerald-600 dark:text-emerald-400">
              <Bell className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-bold text-slate-900 dark:text-white">Notifications</h2>
              <p className="text-[11px] text-slate-500 dark:text-slate-400">Activity & Follow Requests</p>
            </div>
          </div>
          <button
            onClick={onClose}
            className="text-slate-400 hover:text-slate-900 dark:hover:text-white p-1 rounded-lg"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* List Content */}
        <div className="flex-1 overflow-y-auto py-4 space-y-3 pr-1 min-h-[240px]">
          {isLoading ? (
            <div className="flex flex-col items-center justify-center py-12 space-y-2 text-slate-400">
              <Loader2 className="w-6 h-6 animate-spin text-emerald-500" />
              <p className="text-xs">Loading activity...</p>
            </div>
          ) : notifications.length === 0 ? (
            <div className="text-center py-12 text-slate-400 dark:text-slate-500 space-y-2">
              <Bell className="w-8 h-8 mx-auto opacity-40 text-slate-400" />
              <p className="text-xs font-semibold">No new notifications</p>
              <p className="text-[11px]">When people follow or interact with you, updates will appear here.</p>
            </div>
          ) : (
            notifications.map((n) => {
              const isFollowReq = n.type === 'follow_request';
              const isAccepted = n.type === 'follow_accepted';

              return (
                <div
                  key={n.id}
                  className="p-3.5 rounded-2xl bg-slate-50 dark:bg-slate-800/40 border border-slate-200/80 dark:border-slate-800/80 flex items-center justify-between space-x-3 transition-all"
                >
                  <div className="flex items-center space-x-3 min-w-0 flex-1">
                    <div className="relative shrink-0">
                      <div className="w-10 h-10 rounded-xl bg-slate-200 dark:bg-slate-800 flex items-center justify-center border border-slate-300 dark:border-slate-700">
                        {isFollowReq ? (
                          <UserPlus className="w-5 h-5 text-emerald-500" />
                        ) : (
                          <Sparkles className="w-5 h-5 text-amber-500" />
                        )}
                      </div>
                    </div>

                    <div className="min-w-0 flex-1">
                      <p className="text-xs text-slate-800 dark:text-slate-200 leading-snug">
                        {n.message}
                      </p>
                      <p className="text-[10px] text-slate-400 dark:text-slate-500 mt-0.5 flex items-center space-x-1">
                        <Clock className="w-3 h-3 inline" />
                        <span>{formatTime(n.created_at)}</span>
                      </p>
                    </div>
                  </div>

                  {/* Actions */}
                  {isFollowReq ? (
                    <button
                      onClick={() => handleAcceptRequest(n)}
                      disabled={acceptingIds[n.id]}
                      className="px-3 py-1.5 rounded-xl bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs shadow-sm flex items-center space-x-1 shrink-0 transition-all"
                    >
                      {acceptingIds[n.id] ? (
                        <Loader2 className="w-3.5 h-3.5 animate-spin" />
                      ) : (
                        <>
                          <Check className="w-3.5 h-3.5" />
                          <span>Accept</span>
                        </>
                      )}
                    </button>
                  ) : isAccepted ? (
                    <span className="text-[11px] font-semibold text-emerald-600 dark:text-emerald-400 shrink-0 flex items-center gap-1">
                      <UserCheck className="w-3.5 h-3.5" />
                      Connected
                    </span>
                  ) : null}
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};
