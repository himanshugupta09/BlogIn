import React, { useState, useEffect } from 'react';
import { Post } from '../types';
import { useAuth } from '../context/AuthContext';
import { apiService } from '../services/api';
import { EditPostModal } from './EditPostModal';
import {
  Heart,
  MessageCircle,
  Share2,
  Lock,
  Clock,
  Sparkles,
  CheckCircle,
  Maximize2,
  X,
  Edit3,
  Trash2,
  AlertTriangle,
  Loader2
} from 'lucide-react';

interface PostCardProps {
  post: Post;
  onSelectHashtag: (tag: string) => void;
  onSelectUser: (username: string) => void;
  onOpenComments: (post: Post) => void;
  onPostUpdated?: (updatedPost: Post) => void;
  onPostDeleted?: (postId: string | number) => void;
}

export const PostCard: React.FC<PostCardProps> = ({
  post: initialPost,
  onSelectHashtag,
  onSelectUser,
  onOpenComments,
  onPostUpdated,
  onPostDeleted
}) => {
  const { user } = useAuth();
  const [currentPost, setCurrentPost] = useState<Post>(initialPost);
  const [likesCount, setLikesCount] = useState(initialPost.likes_count);
  const [isLiked, setIsLiked] = useState(!!initialPost.is_liked);
  const [isLiking, setIsLiking] = useState(false);
  const [copied, setCopied] = useState(false);
  const [isLightboxOpen, setIsLightboxOpen] = useState(false);
  const [isEditModalOpen, setIsEditModalOpen] = useState(false);
  const [isConfirmDeleteOpen, setIsConfirmDeleteOpen] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [commentsCount, setCommentsCount] = useState<number>(
    initialPost.comments_count || (initialPost.comments ? initialPost.comments.length : 0)
  );

  useEffect(() => {
    setCurrentPost(initialPost);
    setLikesCount(initialPost.likes_count);
    setIsLiked(!!initialPost.is_liked);
    setCommentsCount(initialPost.comments_count || (initialPost.comments ? initialPost.comments.length : 0));

    // Fetch comments asynchronously to display exact count from backend
    let isMounted = true;
    apiService.getComments(initialPost.id).then((list) => {
      if (isMounted && Array.isArray(list)) {
        setCommentsCount(list.length);
      }
    }).catch(() => {});

    const handleCommentAdded = (e: any) => {
      if (String(e.detail?.postId) === String(initialPost.id)) {
        setCommentsCount(prev => prev + 1);
      }
    };
    window.addEventListener('comment_added', handleCommentAdded);

    return () => {
      isMounted = false;
      window.removeEventListener('comment_added', handleCommentAdded);
    };
  }, [initialPost]);

  const isOwner = !!user && (
    (user.username && currentPost.author.username && user.username.toLowerCase() === currentPost.author.username.toLowerCase()) ||
    (user.id && currentPost.author.id && String(user.id) === String(currentPost.author.id))
  );

  const formatTimestamp = (isoString: string) => {
    try {
      const date = new Date(isoString);
      const now = new Date();
      const diffMs = now.getTime() - date.getTime();
      const diffMins = Math.floor(diffMs / (1000 * 60));
      const diffHours = Math.floor(diffMs / (1000 * 60 * 60));
      const diffDays = Math.floor(diffMs / (1000 * 60 * 60 * 24));

      if (diffMins < 1) return 'Just now';
      if (diffMins < 60) return `${diffMins}m ago`;
      if (diffHours < 24) return `${diffHours}h ago`;
      if (diffDays < 7) return `${diffDays}d ago`;
      return date.toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
    } catch {
      return 'Recently';
    }
  };

  const handleToggleLike = async () => {
    if (isLiking) return;
    // Optimistic UI update
    const nextIsLiked = !isLiked;
    const nextCount = nextIsLiked ? likesCount + 1 : Math.max(0, likesCount - 1);
    setIsLiked(nextIsLiked);
    setLikesCount(nextCount);
    setIsLiking(true);

    try {
      const res = await apiService.toggleLike(currentPost.id);
      setLikesCount(res.likes_count);
      setIsLiked(res.is_liked);
    } catch (e) {
      console.error('Failed to toggle like:', e);
      // Revert if error
      setIsLiked(!nextIsLiked);
      setLikesCount(likesCount);
    } finally {
      setIsLiking(false);
    }
  };

  const handleShare = () => {
    navigator.clipboard.writeText(`${window.location.origin}/post/${currentPost.id}`);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const handleDeletePost = async () => {
    setIsDeleting(true);
    try {
      await apiService.deletePost(currentPost.id);
      window.dispatchEvent(new CustomEvent('post_deleted', { detail: { postId: currentPost.id } }));
      if (onPostDeleted) onPostDeleted(currentPost.id);
    } catch (err) {
      console.error('Failed to delete post:', err);
    } finally {
      setIsDeleting(false);
      setIsConfirmDeleteOpen(false);
    }
  };

  const handlePostUpdated = (updatedPost: Post) => {
    setCurrentPost(updatedPost);
    if (onPostUpdated) onPostUpdated(updatedPost);
  };

  return (
    <article className="bg-white dark:bg-slate-900/90 border border-slate-200 dark:border-slate-800 hover:border-slate-300 dark:hover:border-slate-700/80 rounded-2xl p-5 shadow-sm dark:shadow-xl transition-all duration-200">
      {/* Header: Author details & timestamp & owner actions */}
      <div className="flex items-center justify-between mb-3.5">
        <div
          onClick={() => onSelectUser(currentPost.author.username)}
          className="flex items-center space-x-3 cursor-pointer group"
        >
          <img
            src={currentPost.author.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${currentPost.author.username}`}
            alt={currentPost.author.name}
            className="w-10 h-10 rounded-full object-cover border border-slate-300 dark:border-slate-700 group-hover:border-emerald-500 transition-colors"
            referrerPolicy="no-referrer"
          />
          <div>
            <div className="flex items-center space-x-1.5">
              <h3 className="font-bold text-sm text-slate-900 dark:text-slate-100 group-hover:text-emerald-600 dark:group-hover:text-emerald-400 transition-colors">
                {currentPost.author.name}
              </h3>
              {currentPost.author.is_private && (
                <Lock className="w-3.5 h-3.5 text-amber-500 dark:text-amber-400" title="Private Profile" />
              )}
            </div>
            <p className="text-xs text-slate-500 dark:text-slate-400">@{currentPost.author.username}</p>
          </div>
        </div>

        <div className="flex items-center space-x-2">
          <div className="flex items-center text-[11px] text-slate-400 dark:text-slate-500 font-medium space-x-1">
            <Clock className="w-3 h-3" />
            <span>{formatTimestamp(currentPost.created_at)}</span>
          </div>

          {/* Owner Options: Edit & Delete buttons */}
          {isOwner && (
            <div className="flex items-center space-x-1 pl-2 border-l border-slate-200 dark:border-slate-800">
              <button
                onClick={() => setIsEditModalOpen(true)}
                className="p-1.5 text-slate-400 hover:text-emerald-600 dark:hover:text-emerald-400 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-lg transition-colors"
                title="Edit Post"
              >
                <Edit3 className="w-3.5 h-3.5" />
              </button>
              <button
                onClick={() => setIsConfirmDeleteOpen(true)}
                className="p-1.5 text-slate-400 hover:text-rose-600 dark:hover:text-rose-400 hover:bg-slate-100 dark:hover:bg-slate-800 rounded-lg transition-colors"
                title="Delete Post"
              >
                <Trash2 className="w-3.5 h-3.5" />
              </button>
            </div>
          )}
        </div>
      </div>

      {/* Title */}
      {currentPost.title && (
        <h2 className="text-base font-bold text-slate-900 dark:text-white mb-2 tracking-tight leading-snug">
          {currentPost.title}
        </h2>
      )}

      {/* Body Content */}
      <p className="text-sm text-slate-700 dark:text-slate-300 leading-relaxed whitespace-pre-line mb-3.5">
        {currentPost.content}
      </p>

      {/* Attached Image (if any) */}
      {currentPost.image_url && (
        <div className="relative mb-3.5 rounded-xl overflow-hidden border border-slate-200 dark:border-slate-800 bg-slate-100 dark:bg-slate-950 group">
          <img
            src={currentPost.image_url}
            alt={currentPost.title || 'Post image'}
            className="w-full max-h-96 object-cover cursor-pointer transition-transform duration-300 group-hover:scale-[1.01]"
            onClick={() => setIsLightboxOpen(true)}
            referrerPolicy="no-referrer"
          />
          <button
            onClick={() => setIsLightboxOpen(true)}
            className="absolute top-2 right-2 p-1.5 bg-black/60 hover:bg-black/80 rounded-lg text-white opacity-0 group-hover:opacity-100 transition-opacity"
            title="Enlarge image"
          >
            <Maximize2 className="w-4 h-4" />
          </button>
        </div>
      )}

      {/* Hashtag Pills */}
      {currentPost.hashtags && currentPost.hashtags.length > 0 && (
        <div className="flex flex-wrap gap-1.5 mb-4">
          {currentPost.hashtags.map((tag) => (
            <button
              key={tag}
              onClick={() => onSelectHashtag(tag)}
              className="text-xs px-2.5 py-1 rounded-lg bg-emerald-500/10 text-emerald-700 dark:text-emerald-400 hover:bg-emerald-500/20 border border-emerald-500/20 font-medium transition-colors"
            >
              {tag.startsWith('#') ? tag : `#${tag}`}
            </button>
          ))}
        </div>
      )}

      {/* Post Action Buttons */}
      <div className="flex items-center justify-between border-t border-slate-200 dark:border-slate-800/80 pt-3 text-xs text-slate-500 dark:text-slate-400">
        {/* Like / Rating */}
        <button
          onClick={handleToggleLike}
          disabled={isLiking}
          className={`flex items-center space-x-1.5 px-3 py-1.5 rounded-xl transition-all ${
            isLiked
              ? 'text-rose-500 dark:text-rose-400 bg-rose-500/10 font-semibold'
              : 'hover:text-rose-500 dark:hover:text-rose-400 hover:bg-slate-100 dark:hover:bg-slate-800'
          }`}
        >
          <Heart className={`w-4 h-4 ${isLiked ? 'fill-rose-500 text-rose-500' : ''}`} />
          <span>{likesCount}</span>
        </button>

        {/* Comments */}
        <button
          onClick={() => onOpenComments(currentPost)}
          className="flex items-center space-x-1.5 px-3 py-1.5 rounded-xl hover:text-emerald-600 dark:hover:text-emerald-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-all"
        >
          <MessageCircle className="w-4 h-4" />
          <span>{commentsCount} {commentsCount === 1 ? 'comment' : 'comments'}</span>
        </button>

        {/* Share */}
        <button
          onClick={handleShare}
          className="flex items-center space-x-1.5 px-3 py-1.5 rounded-xl hover:text-cyan-600 dark:hover:text-cyan-400 hover:bg-slate-100 dark:hover:bg-slate-800 transition-all"
        >
          {copied ? (
            <>
              <CheckCircle className="w-4 h-4 text-emerald-500 dark:text-emerald-400" />
              <span className="text-emerald-600 dark:text-emerald-400 font-medium">Copied!</span>
            </>
          ) : (
            <>
              <Share2 className="w-4 h-4" />
              <span>Share</span>
            </>
          )}
        </button>
      </div>

      {/* Edit Post Modal */}
      {isEditModalOpen && (
        <EditPostModal
          isOpen={isEditModalOpen}
          post={currentPost}
          onClose={() => setIsEditModalOpen(false)}
          onPostUpdated={handlePostUpdated}
        />
      )}

      {/* Delete Confirmation Modal */}
      {isConfirmDeleteOpen && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl max-w-sm w-full p-5 text-slate-900 dark:text-slate-100 shadow-2xl space-y-4">
            <div className="flex items-center space-x-3">
              <div className="p-2.5 bg-rose-500/10 border border-rose-500/20 rounded-xl text-rose-500">
                <AlertTriangle className="w-6 h-6" />
              </div>
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">Delete Post?</h3>
                <p className="text-xs text-slate-500 dark:text-slate-400">This action cannot be undone.</p>
              </div>
            </div>

            <p className="text-xs text-slate-600 dark:text-slate-300 leading-relaxed bg-slate-50 dark:bg-slate-800/50 p-3 rounded-xl border border-slate-200 dark:border-slate-800 italic">
              "{currentPost.title || currentPost.content.slice(0, 60)}..."
            </p>

            <div className="flex items-center justify-end space-x-2 pt-2">
              <button
                onClick={() => setIsConfirmDeleteOpen(false)}
                disabled={isDeleting}
                className="px-4 py-2 text-xs font-bold text-slate-600 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white transition-colors"
              >
                Cancel
              </button>
              <button
                onClick={handleDeletePost}
                disabled={isDeleting}
                className="px-4 py-2 bg-rose-600 hover:bg-rose-500 text-white font-bold text-xs rounded-xl shadow-lg shadow-rose-600/20 transition-all flex items-center space-x-1.5 disabled:opacity-50"
              >
                {isDeleting ? (
                  <>
                    <Loader2 className="w-3.5 h-3.5 animate-spin" />
                    <span>Deleting...</span>
                  </>
                ) : (
                  <>
                    <Trash2 className="w-3.5 h-3.5" />
                    <span>Delete</span>
                  </>
                )}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Image Lightbox Modal */}
      {isLightboxOpen && currentPost.image_url && (
        <div
          onClick={() => setIsLightboxOpen(false)}
          className="fixed inset-0 z-50 bg-black/90 backdrop-blur-md flex items-center justify-center p-4"
        >
          <div className="relative max-w-4xl max-h-[90vh] w-full flex items-center justify-center">
            <button
              onClick={() => setIsLightboxOpen(false)}
              className="absolute -top-10 right-0 text-white hover:text-emerald-400 p-2"
            >
              <X className="w-6 h-6" />
            </button>
            <img
              src={currentPost.image_url}
              alt={currentPost.title}
              className="max-h-[85vh] max-w-full object-contain rounded-2xl shadow-2xl border border-slate-800"
              referrerPolicy="no-referrer"
            />
          </div>
        </div>
      )}
    </article>
  );
};

