import React, { useState } from 'react';
import { AuthProvider, useAuth } from './context/AuthContext';
import { ApiStatusBanner } from './components/ApiStatusBanner';
import { Sidebar } from './components/Sidebar';
import { RightBar } from './components/RightBar';
import { NavbarMobile } from './components/NavbarMobile';
import { AuthModal } from './components/AuthModal';
import { CreatePostModal } from './components/CreatePostModal';
import { CommentsModal } from './components/CommentsModal';
import { NotificationsModal } from './components/NotificationsModal';
import { FeedPage } from './pages/FeedPage';
import { ProfilePage } from './pages/ProfilePage';
import { ExplorePage } from './pages/ExplorePage';
import { LandingPage } from './pages/LandingPage';
import { Post } from './types';
import { Loader2 } from 'lucide-react';

function MainApp() {
  const { user, isAuthenticated, isLoading } = useAuth();
  const [activeTab, setActiveTab] = useState<'feed' | 'profile' | 'explore'>('feed');
  const [selectedUser, setSelectedUser] = useState<string>('arjun_dev');
  const [selectedHashtagFilter, setSelectedHashtagFilter] = useState<string>('All');
  const [postSearchQuery, setPostSearchQuery] = useState<string>('');
  const [userSearchQuery, setUserSearchQuery] = useState<string>('');

  // Modals
  const [isAuthModalOpen, setIsAuthModalOpen] = useState(false);
  const [authModalMode, setAuthModalMode] = useState<'login' | 'signup'>('signup');
  const [isCreatePostOpen, setIsCreatePostOpen] = useState(false);
  const [isNotificationsOpen, setIsNotificationsOpen] = useState(false);
  const [commentPostTarget, setCommentPostTarget] = useState<Post | null>(null);

  const handleOpenAuth = (mode: 'login' | 'signup' = 'signup') => {
    setAuthModalMode(mode);
    setIsAuthModalOpen(true);
  };

  const handleSelectHashtag = (tag: string) => {
    setSelectedHashtagFilter(tag);
    setActiveTab('feed');
  };

  const handleSelectUser = (username: string) => {
    setSelectedUser(username);
    setActiveTab('profile');
  };

  const handleOpenComments = (post: Post) => {
    setCommentPostTarget(post);
  };

  if (isLoading) {
    return (
      <div className="min-h-screen bg-slate-950 flex flex-col items-center justify-center space-y-4 text-white">
        <div className="relative flex items-center justify-center">
          <div className="w-14 h-14 rounded-2xl bg-emerald-500/10 border border-emerald-500/30 flex items-center justify-center text-emerald-400 font-black text-xl animate-pulse">
            N
          </div>
          <Loader2 className="w-20 h-20 text-emerald-500 animate-spin absolute" />
        </div>
        <div className="text-center space-y-1">
          <h2 className="text-sm font-bold text-slate-200 tracking-tight">NichePulse</h2>
          <p className="text-[11px] text-slate-500 font-mono">Restoring session...</p>
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return (
      <div className="min-h-screen bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100 font-sans selection:bg-emerald-500 selection:text-slate-950">
        <ApiStatusBanner />
        <LandingPage onOpenAuthModal={handleOpenAuth} />
        <AuthModal
          isOpen={isAuthModalOpen}
          onClose={() => setIsAuthModalOpen(false)}
          initialMode={authModalMode}
        />
      </div>
    );
  }

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900 dark:bg-slate-950 dark:text-slate-100 font-sans selection:bg-emerald-500 selection:text-slate-950 transition-colors duration-200">
      {/* Top Backend API Health & Setting Banner */}
      <ApiStatusBanner />

      {/* Mobile Top Header Navigation */}
      <NavbarMobile
        activeTab={activeTab}
        setActiveTab={(tab) => setActiveTab(tab as any)}
        onOpenCreatePost={() => setIsCreatePostOpen(true)}
        onOpenAuthModal={() => handleOpenAuth('login')}
        onSelectUser={handleSelectUser}
        onOpenNotifications={() => setIsNotificationsOpen(true)}
      />

      {/* Main Responsive Dashboard Container */}
      <div className="max-w-7xl mx-auto flex justify-between">
        {/* Left Sidebar Navigation */}
        <Sidebar
          activeTab={activeTab}
          setActiveTab={(tab) => setActiveTab(tab as any)}
          onOpenCreatePost={() => setIsCreatePostOpen(true)}
          onOpenAuthModal={() => handleOpenAuth('login')}
          onSelectUser={handleSelectUser}
          onOpenNotifications={() => setIsNotificationsOpen(true)}
        />

        {/* Middle Main Content View */}
        <main className="flex-1 min-w-0 min-h-[calc(100vh-37px)]">
          {activeTab === 'feed' && (
            <FeedPage
              onSelectHashtag={handleSelectHashtag}
              onSelectUser={handleSelectUser}
              onOpenComments={handleOpenComments}
              onOpenCreatePost={() => setIsCreatePostOpen(true)}
              selectedHashtagFilter={selectedHashtagFilter}
              setSelectedHashtagFilter={setSelectedHashtagFilter}
              
              searchQuery={postSearchQuery}           
              setSearchQuery={setPostSearchQuery}    
            />
          )}

          {activeTab === 'profile' && (
            <ProfilePage
              username={selectedUser}
              onSelectHashtag={handleSelectHashtag}
              onSelectUser={handleSelectUser}
              onOpenComments={handleOpenComments}
            />
          )}

          {activeTab === 'explore' && (
            <ExplorePage
              onSelectHashtag={handleSelectHashtag}
              onSelectUser={handleSelectUser}
            />
          )}
        </main>

        {/* Right Sidebar Widgets */}
        <RightBar
          onSelectHashtag={handleSelectHashtag}
          onSelectUser={handleSelectUser}
          
          searchQuery={userSearchQuery}          
          setSearchQuery={setUserSearchQuery}     
        />
      </div>

      {/* Dialog Modals */}
      <AuthModal
        isOpen={isAuthModalOpen}
        onClose={() => setIsAuthModalOpen(false)}
        initialMode={authModalMode}
      />

      <CreatePostModal
        isOpen={isCreatePostOpen}
        onClose={() => setIsCreatePostOpen(false)}
        onPostCreated={() => {
          setSelectedHashtagFilter('All');
          setActiveTab('feed');
        }}
      />

      <CommentsModal
        post={commentPostTarget}
        isOpen={!!commentPostTarget}
        onClose={() => setCommentPostTarget(null)}
        onCommentAdded={(postId) => {
          // Increment comment count on local state if needed
        }}
      />

      <NotificationsModal
        isOpen={isNotificationsOpen}
        onClose={() => setIsNotificationsOpen(false)}
        onSelectUser={handleSelectUser}
      />
    </div>
  );
}

export default function App() {
  return (
    <AuthProvider>
      <MainApp />
    </AuthProvider>
  );
}
