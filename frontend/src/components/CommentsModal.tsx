import React, { useState, useEffect } from 'react';
import { Post, Comment } from '../types';
import { useAuth } from '../context/AuthContext';
import { apiService } from '../services/api';
import {
  X,
  Send,
  MessageCircle,
  Clock,
  Loader2,
  Sparkles,
  User as UserIcon
} from 'lucide-react';

interface CommentsModalProps {
  post: Post | null;
  isOpen: boolean;
  onClose: () => void;
  onCommentAdded: (postId: string) => void;
}

export const CommentsModal: React.FC<CommentsModalProps> = ({
  post,
  isOpen,
  onClose,
  onCommentAdded
}) => {
  const { user } = useAuth();
  const [comments, setComments] = useState<Comment[]>([]);
  const [newComment, setNewComment] = useState('');
  const [isLoading, setIsLoading] = useState(false);
  const [isSubmitting, setIsSubmitting] = useState(false);

  useEffect(() => {
    if (post && isOpen) {
      const fetchComments = async () => {
        setIsLoading(true);
        try {
          const list = await apiService.getComments(post.id);
          setComments(list);
        } catch (e) {
          console.error('Failed to load comments:', e);
        } finally {
          setIsLoading(false);
        }
      };
      fetchComments();
    }
  }, [post, isOpen]);

  if (!isOpen || !post) return null;

  const handleAddComment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newComment.trim()) return;

    setIsSubmitting(true);
    try {
      const created = await apiService.addComment(post.id, newComment.trim());
      setComments((prev) => [...prev, created]);
      setNewComment('');
      onCommentAdded(post.id);
    } catch (err) {
      console.error('Failed to submit comment:', err);
    } finally {
      setIsSubmitting(false);
    }
  };

  const formatTimestamp = (isoString: string) => {
    try {
      const date = new Date(isoString);
      return date.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    } catch {
      return 'Recently';
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl max-w-lg w-full p-6 text-slate-900 dark:text-slate-100 shadow-2xl relative max-h-[85vh] flex flex-col transition-colors">
        {/* Header */}
        <div className="flex items-center justify-between pb-4 border-b border-slate-200 dark:border-slate-800 shrink-0">
          <div className="flex items-center space-x-2.5">
            <MessageCircle className="w-5 h-5 text-emerald-600 dark:text-emerald-400" />
            <h3 className="font-bold text-base text-slate-900 dark:text-white">
              Comments ({comments.length})
            </h3>
          </div>
          <button
            onClick={onClose}
            className="text-slate-400 hover:text-slate-900 dark:hover:text-white p-1 rounded-lg"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Post Snippet */}
        <div className="py-3 border-b border-slate-200 dark:border-slate-800/80 shrink-0 bg-slate-50 dark:bg-slate-950/40 -mx-6 px-6">
          <p className="text-xs font-bold text-emerald-600 dark:text-emerald-400 mb-0.5">
            {post.author.name} <span className="text-slate-500 font-normal">@{post.author.username}</span>
          </p>
          <p className="text-xs text-slate-700 dark:text-slate-300 line-clamp-2">{post.title || post.content}</p>
        </div>

        {/* Comments List */}
        <div className="flex-1 overflow-y-auto py-4 space-y-3 pr-1">
          {isLoading ? (
            <div className="flex items-center justify-center py-8 text-slate-400 space-x-2">
              <Loader2 className="w-5 h-5 animate-spin text-emerald-500" />
              <span className="text-xs">Loading comments...</span>
            </div>
          ) : comments.length === 0 ? (
            <div className="text-center py-10 text-slate-400 dark:text-slate-500 space-y-1">
              <MessageCircle className="w-8 h-8 mx-auto opacity-40 text-slate-400" />
              <p className="text-xs">No comments yet. Be the first to start the conversation!</p>
            </div>
          ) : (
            comments.map((c) => (
              <div
                key={c.id}
                className="bg-slate-50 dark:bg-slate-800/40 border border-slate-200 dark:border-slate-800 rounded-xl p-3 space-y-1"
              >
                <div className="flex items-center justify-between">
                  <div className="flex items-center space-x-2">
                    <img
                      src={c.author.avatar || `https://api.dicebear.com/7.x/bottts/svg?seed=${c.author.username}`}
                      alt={c.author.name}
                      className="w-6 h-6 rounded-full object-cover border border-slate-300 dark:border-slate-700"
                      referrerPolicy="no-referrer"
                    />
                    <span className="text-xs font-bold text-slate-800 dark:text-slate-200">{c.author.name}</span>
                    <span className="text-[11px] text-slate-500">@{c.author.username}</span>
                  </div>
                  <span className="text-[10px] text-slate-400 dark:text-slate-500">{formatTimestamp(c.created_at)}</span>
                </div>
                <p className="text-xs text-slate-700 dark:text-slate-300 pl-8 leading-relaxed">{c.content}</p>
              </div>
            ))
          )}
        </div>

        {/* New Comment Form */}
        <form onSubmit={handleAddComment} className="pt-3 border-t border-slate-200 dark:border-slate-800 shrink-0">
          <div className="flex space-x-2">
            <input
              type="text"
              value={newComment}
              onChange={(e) => setNewComment(e.target.value)}
              placeholder={user ? "Write a comment..." : "Login to join conversation..."}
              disabled={!user || isSubmitting}
              className="flex-1 bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl px-3.5 py-2.5 text-xs text-slate-900 dark:text-white placeholder-slate-400 dark:placeholder-slate-500 focus:outline-none focus:border-emerald-500"
            />
            <button
              type="submit"
              disabled={!user || !newComment.trim() || isSubmitting}
              className="px-4 py-2.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs rounded-xl shadow-md flex items-center space-x-1 transition-all disabled:opacity-40"
            >
              {isSubmitting ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <>
                  <Send className="w-3.5 h-3.5" />
                  <span className="hidden sm:inline">Post</span>
                </>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
};
