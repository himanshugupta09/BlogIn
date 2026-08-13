import React from 'react';
import {
  Sparkles,
  Rocket,
  Users,
  Hash,
  BookOpen,
  Briefcase,
  ChevronRight,
  ArrowRight,
  Shield,
  CheckCircle2,
  Lock,
  Globe,
  LogIn,
  UserPlus,
  Compass,
  MessageSquare,
  TrendingUp,
  Star
} from 'lucide-react';
import { INITIAL_HASHTAGS } from '../services/mockData';

interface LandingPageProps {
  onOpenAuthModal: (initialMode?: 'login' | 'signup') => void;
}

export const LandingPage: React.FC<LandingPageProps> = ({ onOpenAuthModal }) => {
  return (
    <div className="min-h-screen bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100 font-sans transition-colors duration-200 flex flex-col">
      {/* Top Header Navigation */}
      <header className="sticky top-0 z-40 bg-white/90 dark:bg-slate-900/90 backdrop-blur-md border-b border-slate-200 dark:border-slate-800 transition-colors">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 h-16 flex items-center justify-between">
          {/* Logo */}
          <div className="flex items-center space-x-3 cursor-pointer" onClick={() => onOpenAuthModal('signup')}>
            <div className="w-10 h-10 rounded-2xl bg-gradient-to-tr from-emerald-500 via-teal-500 to-cyan-500 p-0.5 shadow-md shadow-emerald-500/20">
              <div className="w-full h-full bg-slate-900 dark:bg-slate-950 rounded-[14px] flex items-center justify-center">
                <Sparkles className="w-5 h-5 text-emerald-400" />
              </div>
            </div>
            <div>
              <span className="text-xl font-black bg-gradient-to-r from-emerald-600 via-teal-500 to-cyan-500 dark:from-emerald-400 dark:via-teal-300 dark:to-cyan-400 bg-clip-text text-transparent tracking-tight">
                NichePulse
              </span>
              <span className="hidden sm:inline-block ml-2 text-[10px] uppercase tracking-wider font-bold px-1.5 py-0.5 rounded bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border border-emerald-500/20">
                Community
              </span>
            </div>
          </div>

          {/* Navigation Links */}
          <nav className="hidden md:flex items-center space-x-6 text-xs font-semibold text-slate-600 dark:text-slate-300">
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="flex items-center space-x-1.5 hover:text-emerald-500 dark:hover:text-emerald-400 transition-colors"
            >
              <Rocket className="w-4 h-4 text-emerald-500" />
              <span>Top Content</span>
            </button>
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="flex items-center space-x-1.5 hover:text-emerald-500 dark:hover:text-emerald-400 transition-colors"
            >
              <Users className="w-4 h-4 text-teal-500" />
              <span>People</span>
            </button>
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="flex items-center space-x-1.5 hover:text-emerald-500 dark:hover:text-emerald-400 transition-colors"
            >
              <Hash className="w-4 h-4 text-cyan-500" />
              <span>Niche Topics</span>
            </button>
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="flex items-center space-x-1.5 hover:text-emerald-500 dark:hover:text-emerald-400 transition-colors"
            >
              <BookOpen className="w-4 h-4 text-emerald-500" />
              <span>Learning</span>
            </button>
          </nav>

          {/* Auth Action Buttons */}
          <div className="flex items-center space-x-3">
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="px-4 py-2 text-xs font-bold text-slate-700 dark:text-slate-200 hover:text-emerald-600 dark:hover:text-emerald-400 transition-colors"
            >
              Join now
            </button>
            <button
              onClick={() => onOpenAuthModal('login')}
              className="px-5 py-2 text-xs font-bold rounded-full border-2 border-emerald-500 text-emerald-600 dark:text-emerald-400 hover:bg-emerald-500 hover:text-slate-950 dark:hover:text-slate-950 transition-all duration-200 shadow-sm shadow-emerald-500/10 flex items-center space-x-1.5"
            >
              <LogIn className="w-3.5 h-3.5" />
              <span>Sign in</span>
            </button>
          </div>
        </div>
      </header>

      {/* Hero Section */}
      <section className="relative overflow-hidden pt-12 pb-20 lg:pt-20 lg:pb-28 bg-white dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800">
        <div className="absolute top-0 right-0 -mr-20 -mt-20 w-96 h-96 bg-emerald-500/10 rounded-full blur-3xl pointer-events-none" />
        <div className="absolute bottom-0 left-0 -ml-20 -mb-20 w-96 h-96 bg-cyan-500/10 rounded-full blur-3xl pointer-events-none" />

        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 relative z-10">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-12 lg:gap-8 items-center">
            {/* Hero Text & CTA */}
            <div className="lg:col-span-7 space-y-6 text-center lg:text-left">
              <div className="inline-flex items-center space-x-2 px-3 py-1.5 rounded-full bg-emerald-500/10 border border-emerald-500/20 text-emerald-600 dark:text-emerald-400 text-xs font-semibold">
                <Sparkles className="w-3.5 h-3.5 animate-pulse text-emerald-500" />
                <span>Welcome to the Niche Social Network</span>
              </div>

              <h1 className="text-3xl sm:text-4xl lg:text-5xl font-extrabold text-slate-900 dark:text-white tracking-tight leading-tight">
                Join your colleagues, classmates, and niche communities on{' '}
                <span className="bg-gradient-to-r from-emerald-500 via-teal-500 to-cyan-500 bg-clip-text text-transparent">
                  NichePulse
                </span>
              </h1>

              <p className="text-sm sm:text-base text-slate-600 dark:text-slate-300 max-w-2xl mx-auto lg:mx-0 leading-relaxed">
                Connect with passionate creators across spiritual wisdom, software development, devotional insights, and specialized interests. Personalize your feed with custom hashtags.
              </p>

              {/* Action Buttons */}
              <div className="pt-2 flex flex-col sm:flex-row items-center justify-center lg:justify-start gap-3">
                <button
                  onClick={() => onOpenAuthModal('signup')}
                  className="w-full sm:w-auto px-8 py-3.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-sm rounded-full shadow-lg shadow-emerald-500/25 transition-all transform hover:-translate-y-0.5 flex items-center justify-center space-x-2"
                >
                  <UserPlus className="w-4 h-4" />
                  <span>Get started for free</span>
                </button>

                <button
                  onClick={() => onOpenAuthModal('login')}
                  className="w-full sm:w-auto px-8 py-3.5 bg-slate-100 hover:bg-slate-200 dark:bg-slate-800 dark:hover:bg-slate-700 text-slate-800 dark:text-slate-200 font-bold text-sm rounded-full transition-all border border-slate-200 dark:border-slate-700 flex items-center justify-center space-x-2"
                >
                  <LogIn className="w-4 h-4 text-emerald-500" />
                  <span>Sign in with account</span>
                </button>
              </div>

              {/* Social proof / stats */}
              <div className="pt-6 grid grid-cols-3 gap-4 border-t border-slate-100 dark:border-slate-800/80 max-w-lg mx-auto lg:mx-0 text-center lg:text-left">
                <div>
                  <p className="text-xl font-black text-slate-900 dark:text-white">10K+</p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">Niche Posts</p>
                </div>
                <div>
                  <p className="text-xl font-black text-slate-900 dark:text-white">100%</p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">Custom Feeds</p>
                </div>
                <div>
                  <p className="text-xl font-black text-slate-900 dark:text-white">Private</p>
                  <p className="text-[11px] text-slate-500 dark:text-slate-400">Follow Controls</p>
                </div>
              </div>
            </div>

            {/* Visual Feature Hero Card */}
            <div className="lg:col-span-5">
              <div className="bg-slate-900 text-white rounded-3xl p-6 shadow-2xl border border-slate-800 relative overflow-hidden">
                <div className="flex items-center justify-between pb-4 border-b border-slate-800">
                  <div className="flex items-center space-x-3">
                    <img
                      src="https://api.dicebear.com/7.x/bottts/svg?seed=arjun_dev"
                      alt="Avatar"
                      className="w-10 h-10 rounded-xl bg-slate-800 p-1 border border-emerald-500/40"
                    />
                    <div>
                      <h4 className="text-sm font-bold text-white flex items-center gap-1">
                        Arjun Mehta <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400 inline" />
                      </h4>
                      <p className="text-xs text-slate-400">@arjun_dev • Developer</p>
                    </div>
                  </div>
                  <span className="text-[10px] font-mono px-2 py-1 rounded bg-emerald-500/20 text-emerald-300 border border-emerald-500/30">
                    #Coding
                  </span>
                </div>

                <div className="py-4 space-y-3">
                  <p className="text-xs text-slate-200 leading-relaxed">
                    🚀 Excited to release the updated NichePulse fast architecture! Built with FastAPI backend and React frontend.
                  </p>
                  <div className="flex flex-wrap gap-1.5 pt-1">
                    <span className="text-[10px] px-2 py-0.5 rounded-full bg-slate-800 text-emerald-400 border border-slate-700">#Krishna</span>
                    <span className="text-[10px] px-2 py-0.5 rounded-full bg-slate-800 text-teal-400 border border-slate-700">#Bhakti</span>
                    <span className="text-[10px] px-2 py-0.5 rounded-full bg-slate-800 text-cyan-400 border border-slate-700">#FastAPI</span>
                  </div>
                </div>

                {/* Simulated Feed Interaction Card */}
                <div className="bg-slate-950 rounded-2xl p-4 border border-slate-800 mt-2 flex items-center justify-between">
                  <div className="flex items-center space-x-2">
                    <Star className="w-4 h-4 text-amber-400 fill-amber-400" />
                    <span className="text-xs text-slate-300 font-medium">Personalize your feed in 1 click</span>
                  </div>
                  <button
                    onClick={() => onOpenAuthModal('signup')}
                    className="px-3 py-1.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 rounded-xl text-xs font-bold transition-all"
                  >
                    Join Now
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* "Who is NichePulse for?" Section */}
      <section className="py-16 bg-slate-100 dark:bg-slate-950/60 border-b border-slate-200 dark:border-slate-800">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-center">
            <div className="lg:col-span-5 space-y-4">
              <h2 className="text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white tracking-tight">
                Who is NichePulse for?
              </h2>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                Anyone looking to discover authentic content, share technical insights, and connect with micro-communities without algorithmic clutter.
              </p>

              <div className="space-y-3 pt-2">
                {[
                  'Find a developer, creator, or classmate',
                  'Explore spiritual & devotional channels',
                  'Follow engineering trends and code snippets',
                  'Manage private or public profile presence'
                ].map((item, idx) => (
                  <button
                    key={idx}
                    onClick={() => onOpenAuthModal('signup')}
                    className="w-full text-left p-4 bg-white dark:bg-slate-900 hover:bg-slate-50 dark:hover:bg-slate-800/80 rounded-2xl border border-slate-200 dark:border-slate-800 flex items-center justify-between transition-all duration-200 group shadow-sm"
                  >
                    <span className="text-xs sm:text-sm font-semibold text-slate-800 dark:text-slate-200 group-hover:text-emerald-600 dark:group-hover:text-emerald-400">
                      {item}
                    </span>
                    <ChevronRight className="w-4 h-4 text-slate-400 group-hover:text-emerald-500 group-hover:translate-x-1 transition-all" />
                  </button>
                ))}
              </div>
            </div>

            {/* Visual Graphic Banner */}
            <div className="lg:col-span-7 flex justify-center">
              <div className="relative w-full max-w-lg aspect-video rounded-3xl overflow-hidden shadow-2xl border border-slate-800 bg-slate-900 flex items-center justify-center p-8 text-center">
                <div className="absolute inset-0 bg-gradient-to-tr from-emerald-500/20 via-transparent to-cyan-500/20 pointer-events-none" />
                <div className="relative z-10 space-y-4">
                  <div className="w-16 h-16 mx-auto rounded-2xl bg-emerald-500/20 border border-emerald-500/40 flex items-center justify-center">
                    <Globe className="w-8 h-8 text-emerald-400" />
                  </div>
                  <h3 className="text-lg font-bold text-white">Connect with people who share your passion</h3>
                  <p className="text-xs text-slate-300 max-w-md mx-auto">
                    From tech tutorials to spiritual reflections, build meaningful connections in niche spaces.
                  </p>
                  <button
                    onClick={() => onOpenAuthModal('signup')}
                    className="px-6 py-2.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 rounded-full text-xs font-bold shadow-lg shadow-emerald-500/20 transition-all"
                  >
                    Find people you know
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Explore Hashtags Section */}
      <section className="py-16 bg-white dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center max-w-2xl mx-auto mb-10 space-y-3">
            <h2 className="text-2xl sm:text-3xl font-bold text-slate-900 dark:text-white tracking-tight">
              Explore top NichePulse topics
            </h2>
            <p className="text-sm text-slate-600 dark:text-slate-400">
              Discover relevant posts and expert insights — curated by topic and in one place.
            </p>
          </div>

          <div className="flex flex-wrap justify-center gap-3 max-w-4xl mx-auto">
            {INITIAL_HASHTAGS.map((tag) => (
              <button
                key={tag}
                onClick={() => onOpenAuthModal('signup')}
                className="px-4 py-2.5 rounded-full border border-slate-300 dark:border-slate-700 bg-slate-50 dark:bg-slate-800/80 hover:border-emerald-500 dark:hover:border-emerald-400 hover:text-emerald-600 dark:hover:text-emerald-400 text-xs font-semibold text-slate-700 dark:text-slate-300 transition-all duration-200 shadow-sm flex items-center space-x-1.5"
              >
                <Hash className="w-3.5 h-3.5 text-emerald-500" />
                <span>{tag.replace('#', '')}</span>
              </button>
            ))}
          </div>

          <div className="text-center mt-8">
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="inline-flex items-center space-x-2 text-xs font-bold text-emerald-600 dark:text-emerald-400 hover:underline"
            >
              <span>Show all available topics</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </button>
          </div>
        </div>
      </section>

      {/* Let the right people know CTA section */}
      <section className="py-16 bg-gradient-to-b from-slate-900 to-slate-950 text-white border-b border-slate-800">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 text-center space-y-6">
          <h2 className="text-2xl sm:text-3xl font-bold tracking-tight">
            Ready to grow your niche network?
          </h2>
          <p className="text-sm text-slate-300 max-w-xl mx-auto">
            Create an account in less than 1 minute, customize your hashtag preferences, and share posts with the world or approved followers.
          </p>

          <div className="flex justify-center pt-2">
            <button
              onClick={() => onOpenAuthModal('signup')}
              className="px-8 py-3.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-sm rounded-full shadow-lg shadow-emerald-500/20 transition-all"
            >
              Join NichePulse Now
            </button>
          </div>
        </div>
      </section>

      {/* Footer */}
      <footer className="mt-auto py-8 bg-white dark:bg-slate-900 border-t border-slate-200 dark:border-slate-800 text-xs text-slate-500 dark:text-slate-400">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 flex flex-col sm:flex-row items-center justify-between gap-4">
          <div className="flex items-center space-x-2">
            <Sparkles className="w-4 h-4 text-emerald-500" />
            <span className="font-bold text-slate-800 dark:text-slate-200">NichePulse Community Platform</span>
            <span>© 2026. All rights reserved.</span>
          </div>

          <div className="flex items-center space-x-6">
            <button onClick={() => onOpenAuthModal('login')} className="hover:text-emerald-500">
              Sign In
            </button>
            <button onClick={() => onOpenAuthModal('signup')} className="hover:text-emerald-500">
              Join Now
            </button>
            <button onClick={() => onOpenAuthModal('signup')} className="hover:text-emerald-500">
              Privacy & Rules
            </button>
          </div>
        </div>
      </footer>
    </div>
  );
};
