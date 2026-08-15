import React, { useState, useEffect } from 'react';
import { Post } from '../types';
import { useAuth } from '../context/AuthContext';
import { apiService } from '../services/api';
import { PostCard } from '../components/PostCard';
import { INITIAL_HASHTAGS } from '../services/mockData';
import {
  Sparkles,
  Flame,
  Search,
  Filter,
  RefreshCw,
  SlidersHorizontal,
  Loader2,
  PlusSquare,
  Hash
} from 'lucide-react';

interface FeedPageProps {
  onSelectHashtag: (tag: string) => void;
  onSelectUser: (username: string) => void;
  onOpenComments: (post: Post) => void;
  onOpenCreatePost: () => void;
  selectedHashtagFilter: string;
  setSelectedHashtagFilter: (tag: string) => void;
  searchQuery: string;
  setSearchQuery: (query: string) => void;
}

export const FeedPage: React.FC<FeedPageProps> = ({
  onSelectHashtag,
  onSelectUser,
  onOpenComments,
  onOpenCreatePost,
  selectedHashtagFilter,
  setSelectedHashtagFilter,
  searchQuery,
  setSearchQuery
}) => {
  const { user } = useAuth();
  const [posts, setPosts] = useState<Post[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);

  const fetchFeed = async (showLoading = true) => {
    if (showLoading) setIsLoading(true);
    else setIsRefreshing(true);

    try {
      const data = await apiService.getFeed(selectedHashtagFilter, searchQuery);
      setPosts(data);
    } catch (err) {
      console.error('Error loading feed:', err);
    } finally {
      setIsLoading(false);
      setIsRefreshing(false);
    }
  };

  useEffect(() => {
    fetchFeed(true);

    const handlePostCreated = (e: any) => {
      const created = e.detail?.post;
      if (created) {
        setPosts(prev => [created, ...prev.filter(p => String(p.id) !== String(created.id))]);
      } else {
        fetchFeed(false);
      }
    };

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

    window.addEventListener('post_created', handlePostCreated);
    window.addEventListener('post_deleted', handlePostDeleted);
    window.addEventListener('post_updated', handlePostUpdated);

    return () => {
      window.removeEventListener('post_created', handlePostCreated);
      window.removeEventListener('post_deleted', handlePostDeleted);
      window.removeEventListener('post_updated', handlePostUpdated);
    };
  }, [selectedHashtagFilter, searchQuery]);

  const hashtagOptions = ['All', ...(user?.preferred_hashtags || []), ...INITIAL_HASHTAGS];
  const uniqueHashtags = Array.from(new Set(hashtagOptions));

  return (
    <div className="max-w-2xl mx-auto py-5 px-4 space-y-5 pb-24">
      {/* Feed Header */}
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-xl font-bold text-slate-900 dark:text-white tracking-tight flex items-center gap-2">
            Curated Feed
            <Sparkles className="w-4 h-4 text-emerald-500 dark:text-emerald-400" />
          </h1>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Filtered by your preferred niche topics & following
          </p>
        </div>

        <button
          onClick={() => fetchFeed(false)}
          disabled={isRefreshing}
          className="p-2 text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-xl transition-colors flex items-center gap-1 text-xs shadow-sm"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${isRefreshing ? 'animate-spin text-emerald-500 dark:text-emerald-400' : ''}`} />
          <span className="hidden sm:inline">Refresh</span>
        </button>
      </div>

      {/* Search & Filter Bar */}
      <div className="bg-white/80 dark:bg-slate-900/80 border border-slate-200 dark:border-slate-800 rounded-2xl p-3 space-y-3 shadow-sm">
        <div className="relative">
          <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-3" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="Search keywords or #hashtags..."
            className="w-full bg-slate-100 dark:bg-slate-950 border border-slate-200 dark:border-slate-800 rounded-xl pl-10 pr-4 py-2 text-xs text-slate-900 dark:text-white placeholder-slate-400 dark:placeholder-slate-500 focus:outline-none focus:border-emerald-500"
          />
        </div>

        {/* Horizontal Hashtag Pills Slider */}
        <div className="flex items-center space-x-1.5 overflow-x-auto no-scrollbar py-1">
          <Filter className="w-3.5 h-3.5 text-slate-400 dark:text-slate-500 shrink-0 mr-1" />
          {uniqueHashtags.map((tag) => {
            const isActive = selectedHashtagFilter === tag;
            return (
              <button
                key={tag}
                onClick={() => setSelectedHashtagFilter(tag)}
                className={`text-xs px-3 py-1.5 rounded-xl border whitespace-nowrap font-medium transition-all ${
                  isActive
                    ? 'bg-emerald-500 text-slate-950 border-emerald-400 font-bold shadow-md shadow-emerald-500/20'
                    : 'bg-slate-100 dark:bg-slate-950 border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-slate-200 hover:bg-slate-200 dark:hover:bg-slate-800'
                }`}
              >
                {tag}
              </button>
            );
          })}
        </div>
      </div>

      {/* Posts Section */}
      {isLoading ? (
        <div className="space-y-4">
          {[1, 2, 3].map((n) => (
            <div
              key={n}
              className="bg-white/60 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 rounded-2xl p-5 space-y-3 animate-pulse shadow-sm"
            >
              <div className="flex items-center space-x-3">
                <div className="w-10 h-10 rounded-full bg-slate-200 dark:bg-slate-800" />
                <div className="space-y-1.5 flex-1">
                  <div className="h-3 bg-slate-200 dark:bg-slate-800 rounded w-1/4" />
                  <div className="h-2.5 bg-slate-200/60 dark:bg-slate-800/60 rounded w-1/6" />
                </div>
              </div>
              <div className="h-4 bg-slate-200 dark:bg-slate-800 rounded w-3/4" />
              <div className="h-16 bg-slate-100 dark:bg-slate-800/50 rounded-xl" />
            </div>
          ))}
        </div>
      ) : posts.length === 0 ? (
        <div className="text-center py-16 bg-white/50 dark:bg-slate-900/50 border border-slate-200 dark:border-slate-800 rounded-2xl p-8 space-y-3 shadow-sm">
          <Hash className="w-10 h-10 text-emerald-500/50 dark:text-emerald-400/50 mx-auto" />
          <h3 className="text-base font-bold text-slate-900 dark:text-white">No posts match this filter</h3>
          <p className="text-xs text-slate-500 dark:text-slate-400 max-w-sm mx-auto">
            Try switching to "All" or create a new post sharing your insights with the community.
          </p>
          <button
            onClick={onOpenCreatePost}
            className="inline-flex items-center space-x-2 px-5 py-2.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs rounded-xl shadow-lg shadow-emerald-500/20 transition-all mt-2"
          >
            <PlusSquare className="w-4 h-4" />
            <span>Create First Post</span>
          </button>
        </div>
      ) : (
        <div className="space-y-4">
          {posts.map((post) => (
            <PostCard
              key={post.id}
              post={post}
              onSelectHashtag={onSelectHashtag}
              onSelectUser={onSelectUser}
              onOpenComments={onOpenComments}
            />
          ))}
        </div>
      )}
    </div>
  );
};
