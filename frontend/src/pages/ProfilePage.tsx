import React, { useState, useEffect } from 'react';
import { User, Post } from '../types';
import { useAuth } from '../context/AuthContext';
import { apiService } from '../services/api';
import { PostCard } from '../components/PostCard';
import { EditProfileModal } from '../components/EditProfileModal';
import { UserListModal } from '../components/UserListModal';
import {
  Lock,
  UserCheck,
  UserPlus,
  UserX,
  Clock,
  Grid,
  List,
  Shield,
  Flame,
  Check,
  Edit2,
  Sparkles,
  Loader2,
  Settings,
  AlertTriangle
} from 'lucide-react';

interface ProfilePageProps {
  username: string;
  onSelectHashtag: (tag: string) => void;
  onSelectUser: (targetUsername: string) => void;
  onOpenComments: (post: Post) => void;
}

export const ProfilePage: React.FC<ProfilePageProps> = ({
  username,
  onSelectHashtag,
  onSelectUser,
  onOpenComments
}) => {
  const { user: currentUser, updateUserHashtags, refreshUser } = useAuth();
  const [profile, setProfile] = useState<User | null>(null);
  const [posts, setPosts] = useState<Post[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isFollowing, setIsFollowing] = useState(false);
  const [isRequested, setIsRequested] = useState(false);
  const [isConfirmUnfollowOpen, setIsConfirmUnfollowOpen] = useState(false);
  const [isUnfollowing, setIsUnfollowing] = useState(false);
  const [followersCount, setFollowersCount] = useState(0);
  const [followingCount, setFollowingCount] = useState(0);
  const [viewMode, setViewMode] = useState<'list' | 'grid'>('list');
  const [isEditingTags, setIsEditingTags] = useState(false);
  const [newTagInput, setNewTagInput] = useState('');

  // Modals state
  const [isEditProfileOpen, setIsEditProfileOpen] = useState(false);
  const [activeListModal, setActiveListModal] = useState<'followers' | 'following' | null>(null);

  const isSelf = currentUser?.username.toLowerCase() === username.toLowerCase();

  useEffect(() => {
    const loadProfile = async () => {
      setIsLoading(true);
      try {
        const uData = await apiService.getUserProfile(username);
        setProfile(uData);
        setIsFollowing(!!uData.is_following);
        setIsRequested(!!uData.is_requested);
        setFollowersCount(uData.followers_count || 0);
        setFollowingCount(uData.following_count || 0);

        // Fetch followers and following lists asynchronously to guarantee accurate numbers
        apiService.getFollowersList(username).then((fList) => {
          if (Array.isArray(fList)) {
            setFollowersCount(fList.length);
          }
        }).catch(() => {});

        apiService.getFollowingList(username).then((fgList) => {
          if (Array.isArray(fgList)) {
            setFollowingCount(fgList.length);
          }
        }).catch(() => {});

        const pData = await apiService.getUserPosts(username);
        setPosts(pData);
      } catch (e) {
        console.error('Error fetching profile:', e);
      } finally {
        setIsLoading(false);
      }
    };
    loadProfile();

    const handlePostDeleted = (e: any) => {
      const deletedId = e.detail?.postId;
      if (deletedId) {
        setPosts(prev => prev.filter(p => String(p.id) !== String(deletedId)));
      }
    };

    const handlePostUpdated = (e: any) => {
      const updated = e.detail?.post;
      if (updated) {
        setPosts(prev => prev.map(p => String(p.id) === String(updated.id) ? updated : p));
      }
    };

    window.addEventListener('post_deleted', handlePostDeleted);
    window.addEventListener('post_updated', handlePostUpdated);

    return () => {
      window.removeEventListener('post_deleted', handlePostDeleted);
      window.removeEventListener('post_updated', handlePostUpdated);
    };
  }, [username]);

  const handleFollow = async () => {
    if (!profile) return;
    setIsFollowing(!profile.is_private);
    setIsRequested(profile.is_private);
    if (!profile.is_private) setFollowersCount(prev => prev + 1);

    try {
      const updated = await apiService.followUser(profile.username);
      setProfile(updated);
      setIsFollowing(!!updated.is_following);
      setIsRequested(!!updated.is_requested);
      setFollowersCount(updated.followers_count);
    } catch (e) {
      console.error('Failed to follow:', e);
    }
  };

  const handleConfirmUnfollow = async () => {
    if (!profile) return;
    setIsUnfollowing(true);
    try {
      const updated = await apiService.unfollowUser(profile.username);
      setProfile(updated);
      setIsFollowing(false);
      setIsRequested(false);
      setFollowersCount(updated.followers_count);
    } catch (e) {
      console.error('Failed to unfollow:', e);
    } finally {
      setIsUnfollowing(false);
      setIsConfirmUnfollowOpen(false);
    }
  };

  const handleSaveHashtags = async () => {
    if (!currentUser) return;
    const tags = newTagInput
      .split(',')
      .map(t => t.trim())
      .filter(Boolean)
      .map(t => t.startsWith('#') ? t : `#${t}`);

    await updateUserHashtags(tags);
    if (profile) {
      setProfile({ ...profile, preferred_hashtags: tags });
    }
    setIsEditingTags(false);
  };

  const handleProfileUpdated = (updatedUser: User) => {
    setProfile(updatedUser);
    refreshUser();
  };

  const canViewFollowers = isSelf || !profile?.is_private || isFollowing;

  if (isLoading) {
    return (
      <div className="max-w-2xl mx-auto py-12 px-4 flex flex-col items-center justify-center space-y-3">
        <Loader2 className="w-8 h-8 animate-spin text-emerald-400" />
        <p className="text-xs text-slate-400">Loading profile data...</p>
      </div>
    );
  }

  if (!profile) {
    return (
      <div className="max-w-2xl mx-auto py-12 text-center text-slate-400">
        Profile not found.
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto py-5 px-4 space-y-6 pb-24">
      {/* Profile Header Card */}
      <div className="bg-white/90 dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 rounded-3xl p-6 shadow-sm dark:shadow-xl space-y-5">
        <div className="flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4">
          <div className="flex items-center space-x-4">
            <img
              src={profile.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${profile.username}`}
              alt={profile.name}
              className="w-20 h-20 rounded-2xl object-cover border-2 border-emerald-500/30 shadow-lg"
              referrerPolicy="no-referrer"
            />
            <div>
              <div className="flex items-center space-x-2">
                <h1 className="text-xl font-bold text-slate-900 dark:text-white tracking-tight">{profile.name}</h1>
                {profile.is_private ? (
                  <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[10px] font-semibold bg-amber-500/10 text-amber-600 dark:text-amber-400 border border-amber-500/20">
                    <Lock className="w-3 h-3 mr-1" />
                    Private
                  </span>
                ) : (
                  <span className="inline-flex items-center px-2 py-0.5 rounded-md text-[10px] font-semibold bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20">
                    <Shield className="w-3 h-3 mr-1" />
                    Public
                  </span>
                )}
              </div>
              <p className="text-xs text-slate-500 dark:text-slate-400 font-mono">@{profile.username}</p>
            </div>
          </div>

          {/* Action Buttons: Edit Profile (Self) OR Follow / Request (Other) */}
          {isSelf ? (
            <button
              onClick={() => setIsEditProfileOpen(true)}
              className="px-4 py-2.5 rounded-xl font-bold text-xs flex items-center space-x-2 transition-all shadow-md bg-slate-100 dark:bg-slate-800 text-slate-800 dark:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-700 border border-slate-200 dark:border-slate-700"
            >
              <Edit2 className="w-4 h-4 text-emerald-500" />
              <span>Edit Profile</span>
            </button>
          ) : (
            <button
              onClick={() => {
                if (isFollowing || isRequested) {
                  setIsConfirmUnfollowOpen(true);
                } else {
                  handleFollow();
                }
              }}
              className={`px-5 py-2.5 rounded-xl font-bold text-xs flex items-center space-x-2 transition-all shadow-md ${
                isFollowing
                  ? 'bg-slate-200 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-rose-500/20 hover:text-rose-500 dark:hover:text-rose-400 border border-slate-300 dark:border-slate-700'
                  : isRequested
                  ? 'bg-amber-500/10 text-amber-600 dark:text-amber-400 border border-amber-500/30 hover:bg-rose-500/20 hover:text-rose-500 dark:hover:text-rose-400'
                  : 'bg-emerald-500 hover:bg-emerald-400 text-slate-950 shadow-emerald-500/20'
              }`}
            >
              {isFollowing ? (
                <>
                  <UserCheck className="w-4 h-4 text-emerald-600 dark:text-emerald-400" />
                  <span>Following</span>
                </>
              ) : isRequested ? (
                <>
                  <Clock className="w-4 h-4 text-amber-600 dark:text-amber-400" />
                  <span>Requested</span>
                </>
              ) : (
                <>
                  <UserPlus className="w-4 h-4" />
                  <span>Follow</span>
                </>
              )}
            </button>
          )}
        </div>

        {/* Bio */}
        {profile.bio && (
          <p className="text-xs text-slate-700 dark:text-slate-300 leading-relaxed bg-slate-100 dark:bg-slate-950/40 p-3.5 rounded-2xl border border-slate-200 dark:border-slate-800/80">
            {profile.bio}
          </p>
        )}

        {/* Follower Stats Bar */}
        <div className="grid grid-cols-3 gap-3 pt-2 text-center border-t border-slate-200 dark:border-slate-800/80">
          <div className="bg-slate-100 dark:bg-slate-950/50 p-2.5 rounded-xl border border-slate-200 dark:border-slate-800/60">
            <p className="text-base font-extrabold text-slate-900 dark:text-white">{posts.length}</p>
            <p className="text-[11px] text-slate-500 dark:text-slate-400">Posts</p>
          </div>

          <button
            type="button"
            onClick={() => {
              if (canViewFollowers) setActiveListModal('followers');
            }}
            className={`bg-slate-100 dark:bg-slate-950/50 p-2.5 rounded-xl border border-slate-200 dark:border-slate-800/60 transition-all ${
              canViewFollowers ? 'hover:border-emerald-500/50 hover:bg-emerald-500/5 cursor-pointer' : 'cursor-not-allowed opacity-80'
            }`}
          >
            <p className="text-base font-extrabold text-slate-900 dark:text-white">{followersCount}</p>
            <p className="text-[11px] text-slate-500 dark:text-slate-400 flex items-center justify-center gap-1">
              <span>Followers</span>
              {!canViewFollowers && <Lock className="w-3 h-3 text-amber-500" />}
            </p>
          </button>

          <button
            type="button"
            onClick={() => {
              if (canViewFollowers) setActiveListModal('following');
            }}
            className={`bg-slate-100 dark:bg-slate-950/50 p-2.5 rounded-xl border border-slate-200 dark:border-slate-800/60 transition-all ${
              canViewFollowers ? 'hover:border-emerald-500/50 hover:bg-emerald-500/5 cursor-pointer' : 'cursor-not-allowed opacity-80'
            }`}
          >
            <p className="text-base font-extrabold text-slate-900 dark:text-white">{followingCount}</p>
            <p className="text-[11px] text-slate-500 dark:text-slate-400 flex items-center justify-center gap-1">
              <span>Following</span>
              {!canViewFollowers && <Lock className="w-3 h-3 text-amber-500" />}
            </p>
          </button>
        </div>

        {/* Niche Preferred Hashtags */}
        {profile.preferred_hashtags && Array.isArray(profile.preferred_hashtags) && profile.preferred_hashtags.length > 0 && (
          <div className="space-y-2 pt-1">
            <div className="flex items-center justify-between text-xs text-slate-400">
              <span className="font-semibold text-slate-300 flex items-center gap-1.5">
                <Flame className="w-3.5 h-3.5 text-amber-400" />
                Preferred Niche Topics
              </span>
              {isSelf && (
                <button
                  onClick={() => {
                    setNewTagInput((profile.preferred_hashtags || []).join(', '));
                    setIsEditingTags(!isEditingTags);
                  }}
                  className="text-emerald-400 hover:underline flex items-center gap-1 text-[11px]"
                >
                  <Edit2 className="w-3 h-3" />
                  {isEditingTags ? 'Cancel' : 'Edit Topics'}
                </button>
              )}
            </div>

            {isEditingTags ? (
              <div className="flex space-x-2 pt-1">
                <input
                  type="text"
                  value={newTagInput}
                  onChange={(e) => setNewTagInput(e.target.value)}
                  placeholder="#Krishna, #Bhakti, #Coding..."
                  className="flex-1 bg-slate-800 border border-slate-700 rounded-xl px-3 py-1.5 text-xs text-white"
                />
                <button
                  onClick={handleSaveHashtags}
                  className="px-3.5 py-1.5 bg-emerald-500 text-slate-950 font-bold rounded-xl text-xs"
                >
                  Save
                </button>
              </div>
            ) : (
              <div className="flex flex-wrap gap-1.5">
                {(profile.preferred_hashtags || []).map((tag) => (
                  <span
                    key={tag}
                    onClick={() => onSelectHashtag(tag)}
                    className="text-xs px-2.5 py-1 rounded-lg bg-emerald-500/10 text-emerald-400 border border-emerald-500/20 font-medium cursor-pointer hover:bg-emerald-500/20"
                  >
                    {tag.startsWith('#') ? tag : `#${tag}`}
                  </span>
                ))}
              </div>
            )}
          </div>
        )}
      </div>

      {/* View Mode Switcher Header */}
      <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 pb-3">
        <h2 className="text-base font-bold text-slate-900 dark:text-white flex items-center gap-2">
          Posts by @{profile.username}
        </h2>

        <div className="flex items-center space-x-1 bg-slate-100 dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-1 rounded-xl">
          <button
            onClick={() => setViewMode('list')}
            className={`p-1.5 rounded-lg text-xs ${
              viewMode === 'list' ? 'bg-white dark:bg-slate-800 text-emerald-600 dark:text-emerald-400 font-bold shadow-sm' : 'text-slate-500 dark:text-slate-400'
            }`}
            title="List View"
          >
            <List className="w-4 h-4" />
          </button>
          <button
            onClick={() => setViewMode('grid')}
            className={`p-1.5 rounded-lg text-xs ${
              viewMode === 'grid' ? 'bg-white dark:bg-slate-800 text-emerald-600 dark:text-emerald-400 font-bold shadow-sm' : 'text-slate-500 dark:text-slate-400'
            }`}
            title="Grid View"
          >
            <Grid className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Private Profile Gate Check */}
      {profile.is_private && !isSelf && !isFollowing ? (
        <div className="bg-white/60 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 rounded-2xl p-8 text-center space-y-3 shadow-sm">
          <Lock className="w-10 h-10 text-amber-500/80 dark:text-amber-400/80 mx-auto" />
          <h3 className="text-base font-bold text-slate-900 dark:text-white">This Account is Private</h3>
          <p className="text-xs text-slate-500 dark:text-slate-400 max-w-sm mx-auto">
            Follow this account to request access to their photos, posts, and niche discussions.
          </p>
        </div>
      ) : posts.length === 0 ? (
        <div className="text-center py-12 text-slate-400 dark:text-slate-500">
          No posts created by this user yet.
        </div>
      ) : viewMode === 'list' ? (
        <div className="space-y-4">
          {posts.map((p) => (
            <PostCard
              key={p.id}
              post={p}
              onSelectHashtag={onSelectHashtag}
              onSelectUser={onSelectUser}
              onOpenComments={onOpenComments}
            />
          ))}
        </div>
      ) : (
        /* Grid View */
        <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
          {posts.map((p) => (
            <div
              key={p.id}
              onClick={() => onOpenComments(p)}
              className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl p-3 cursor-pointer hover:border-emerald-500/50 transition-all space-y-2 flex flex-col justify-between shadow-sm"
            >
              {p.image_url ? (
                <img
                  src={p.image_url}
                  alt={p.title}
                  className="w-full h-32 object-cover rounded-xl"
                  referrerPolicy="no-referrer"
                />
              ) : (
                <div className="w-full h-32 bg-slate-100 dark:bg-slate-950 rounded-xl p-3 flex items-center justify-center text-center">
                  <p className="text-xs text-slate-700 dark:text-slate-300 line-clamp-3 italic">{p.content}</p>
                </div>
              )}
              <div>
                <p className="text-xs font-bold text-slate-900 dark:text-white truncate">{p.title || p.content}</p>
                <div className="flex items-center justify-between text-[10px] text-slate-500 pt-1">
                  <span>❤️ {p.likes_count}</span>
                  <span>💬 {p.comments_count}</span>
                </div>
              </div>
            </div>
          ))}
        </div>
      )}

      {/* Edit Profile Modal */}
      {currentUser && isSelf && (
        <EditProfileModal
          isOpen={isEditProfileOpen}
          currentUser={profile}
          onClose={() => setIsEditProfileOpen(false)}
          onProfileUpdated={handleProfileUpdated}
        />
      )}

      {/* Followers / Following List Modal */}
      {activeListModal && (
        <UserListModal
          isOpen={!!activeListModal}
          type={activeListModal}
          username={profile.username}
          onClose={() => setActiveListModal(null)}
          onSelectUser={onSelectUser}
        />
      )}

      {/* Unfollow Confirmation Modal */}
      {isConfirmUnfollowOpen && profile && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl max-w-sm w-full p-6 text-slate-900 dark:text-slate-100 shadow-2xl space-y-4">
            <div className="flex items-center space-x-3">
              <img
                src={profile.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${profile.username}`}
                alt={profile.name}
                className="w-12 h-12 rounded-full object-cover border border-slate-300 dark:border-slate-700"
                referrerPolicy="no-referrer"
              />
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  {isRequested ? `Cancel request for @${profile.username}?` : `Unfollow @${profile.username}?`}
                </h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">
                  {profile.is_private
                    ? "If you unfollow a private account, you'll need to send a new follow request to see their posts again."
                    : "You will stop seeing their posts and updates in your feed."}
                </p>
              </div>
            </div>

            <div className="flex items-center justify-end space-x-2 pt-2 border-t border-slate-100 dark:border-slate-800">
              <button
                onClick={() => setIsConfirmUnfollowOpen(false)}
                disabled={isUnfollowing}
                className="px-4 py-2 text-xs font-bold text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white transition-colors"
              >
                Cancel
              </button>
              <button
                onClick={handleConfirmUnfollow}
                disabled={isUnfollowing}
                className="px-4 py-2 bg-rose-600 hover:bg-rose-500 text-white font-bold text-xs rounded-xl shadow-lg shadow-rose-600/20 transition-all flex items-center space-x-1.5 disabled:opacity-50"
              >
                {isUnfollowing ? (
                  <>
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    <span>Unfollowing...</span>
                  </>
                ) : (
                  <>
                    <UserX className="w-3.5 h-3.5" />
                    <span>{isRequested ? 'Cancel Request' : 'Unfollow'}</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
