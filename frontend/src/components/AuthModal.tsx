import React, { useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { INITIAL_HASHTAGS } from '../services/mockData';
import {
  X,
  LogIn,
  UserPlus,
  Sparkles,
  Lock,
  Mail,
  User as UserIcon,
  Check,
  Shield,
  Loader2,
  ArrowRight
} from 'lucide-react';

interface AuthModalProps {
  isOpen: boolean;
  onClose: () => void;
  initialMode?: 'login' | 'signup';
}

export const AuthModal: React.FC<AuthModalProps> = ({ isOpen, onClose, initialMode = 'signup' }) => {
  const { login, signup } = useAuth();
  const [mode, setMode] = useState<'login' | 'signup'>(initialMode);
  const [step, setStep] = useState<1 | 2>(1); // Step 1: Credentials -> Step 2: Niche Hashtags Onboarding

  React.useEffect(() => {
    if (isOpen) {
      setMode(initialMode);
      setStep(1);
      setError(null);
    }
  }, [isOpen, initialMode]);

  // Form Fields
  const [username, setUsername] = useState('');
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [isPrivate, setIsPrivate] = useState(false);
  const [selectedHashtags, setSelectedHashtags] = useState<string[]>([
    '#Krishna',
    '#Bhakti',
    '#Coding'
  ]);
  const [customTagInput, setCustomTagInput] = useState('');

  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!isOpen) return null;

  const toggleHashtag = (tag: string) => {
    const formatted = tag.trim().startsWith('#') ? tag.trim() : `#${tag.trim()}`;
    if (selectedHashtags.includes(formatted)) {
      setSelectedHashtags(selectedHashtags.filter((t) => t !== formatted));
    } else {
      setSelectedHashtags([...selectedHashtags, formatted]);
    }
  };

  const handleAddCustomTag = () => {
    if (!customTagInput.trim()) return;
    const formatted = customTagInput.trim().startsWith('#')
      ? customTagInput.trim()
      : `#${customTagInput.trim()}`;
    if (!selectedHashtags.includes(formatted)) {
      setSelectedHashtags([...selectedHashtags, formatted]);
    }
    setCustomTagInput('');
  };

  const handleLoginSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsLoading(true);

    try {
      await login({ username, password });
      onClose();
    } catch (err: any) {
      setError(err?.response?.data?.detail || 'Invalid credentials or login failed.');
    } finally {
      setIsLoading(false);
    }
  };

  const handleSignupNextStep = (e: React.FormEvent) => {
    e.preventDefault();
    if (!username || !email || !password || !name) {
      setError('Please fill out all required fields.');
      return;
    }
    setError(null);
    setStep(2); // Proceed to Onboarding Step 2: Select Preferred Niche Hashtags
  };

  const handleFinalSignup = async () => {
    setError(null);
    setIsLoading(true);

    try {
      await signup({
        username: username.toLowerCase().trim(),
        name,
        email,
        password,
        is_private: isPrivate,
        preferred_hashtags: selectedHashtags
      });
      onClose();
    } catch (err: any) {
      setError(err?.response?.data?.detail || 'Signup failed. Please try again.');
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
      <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-3xl max-w-md w-full p-6 text-slate-900 dark:text-slate-100 shadow-2xl relative max-h-[90vh] overflow-y-auto transition-colors">
        <button
          onClick={onClose}
          className="absolute top-4 right-4 text-slate-400 hover:text-slate-900 dark:hover:text-white"
        >
          <X className="w-5 h-5" />
        </button>

        {/* Brand Header */}
        <div className="text-center mb-6">
          <div className="w-12 h-12 rounded-2xl bg-gradient-to-tr from-emerald-500 via-teal-500 to-cyan-500 p-0.5 shadow-lg shadow-emerald-500/20 inline-flex items-center justify-center mb-3">
            <div className="w-full h-full bg-slate-900 dark:bg-slate-950 rounded-[14px] flex items-center justify-center">
              <Sparkles className="w-6 h-6 text-emerald-400 animate-pulse" />
            </div>
          </div>
          <h2 className="text-xl font-bold text-slate-900 dark:text-white tracking-tight">
            {mode === 'login'
              ? 'Welcome Back to NichePulse'
              : step === 1
              ? 'Create Your Account'
              : 'Customize Your Niche Feed'}
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 mt-1">
            {mode === 'login'
              ? 'Connect with your favorite niche communities'
              : step === 1
              ? 'Join thousands sharing spiritual & tech insights'
              : 'Select preferred hashtags to personalize your feed'}
          </p>
        </div>

        {/* Mode Switcher */}
        <div className="grid grid-cols-2 p-1 bg-slate-100 dark:bg-slate-800/80 rounded-xl mb-5 text-xs font-semibold">
          <button
            onClick={() => {
              setMode('login');
              setStep(1);
              setError(null);
            }}
            className={`py-2 rounded-lg transition-all ${
              mode === 'login' ? 'bg-emerald-500 text-slate-950 font-bold shadow' : 'text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
            }`}
          >
            Login
          </button>
          <button
            onClick={() => {
              setMode('signup');
              setStep(1);
              setError(null);
            }}
            className={`py-2 rounded-lg transition-all ${
              mode === 'signup' ? 'bg-emerald-500 text-slate-950 font-bold shadow' : 'text-slate-500 dark:text-slate-400 hover:text-slate-900 dark:hover:text-white'
            }`}
          >
            Signup
          </button>
        </div>

        {error && (
          <div className="mb-4 p-3 rounded-xl bg-rose-500/10 border border-rose-500/20 text-rose-400 text-xs font-medium">
            {error}
          </div>
        )}

        {/* LOGIN FORM */}
        {mode === 'login' && (
          <form onSubmit={handleLoginSubmit} className="space-y-4">
            <div>
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                Username or Email
              </label>
              <div className="relative">
                <UserIcon className="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3 top-3" />
                <input
                  type="text"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  placeholder="arjun_dev or arjun@example.com"
                  className="w-full bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl pl-9 pr-3.5 py-2.5 text-xs text-slate-900 dark:text-white placeholder-slate-400 dark:placeholder-slate-500 focus:outline-none focus:border-emerald-500"
                  required
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                Password
              </label>
              <div className="relative">
                <Lock className="w-4 h-4 text-slate-400 dark:text-slate-500 absolute left-3 top-3" />
                <input
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl pl-9 pr-3.5 py-2.5 text-xs text-slate-900 dark:text-white placeholder-slate-400 dark:placeholder-slate-500 focus:outline-none focus:border-emerald-500"
                  required
                />
              </div>
            </div>

            <button
              type="submit"
              disabled={isLoading}
              className="w-full py-3 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs rounded-xl shadow-lg shadow-emerald-500/20 flex items-center justify-center space-x-2 transition-all mt-2"
            >
              {isLoading ? (
                <Loader2 className="w-4 h-4 animate-spin" />
              ) : (
                <>
                  <LogIn className="w-4 h-4" />
                  <span>Login to Account</span>
                </>
              )}
            </button>
          </form>
        )}

        {/* SIGNUP FORM - STEP 1 */}
        {mode === 'signup' && step === 1 && (
          <form onSubmit={handleSignupNextStep} className="space-y-3.5">
            <div>
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                Display Name <span className="text-rose-500 dark:text-rose-400">*</span>
              </label>
              <input
                type="text"
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. Arjun Mehta"
                className="w-full bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl px-3.5 py-2.5 text-xs text-slate-900 dark:text-white focus:outline-none focus:border-emerald-500"
                required
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                Username <span className="text-rose-500 dark:text-rose-400">*</span>
              </label>
              <input
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="e.g. arjun_dev"
                className="w-full bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl px-3.5 py-2.5 text-xs text-slate-900 dark:text-white focus:outline-none focus:border-emerald-500 font-mono"
                required
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                Email Address <span className="text-rose-500 dark:text-rose-400">*</span>
              </label>
              <input
                type="email"
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="arjun@example.com"
                className="w-full bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl px-3.5 py-2.5 text-xs text-slate-900 dark:text-white focus:outline-none focus:border-emerald-500"
                required
              />
            </div>

            <div>
              <label className="block text-xs font-semibold text-slate-700 dark:text-slate-300 mb-1">
                Password <span className="text-rose-500 dark:text-rose-400">*</span>
              </label>
              <input
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="••••••••"
                className="w-full bg-slate-100 dark:bg-slate-800/90 border border-slate-200 dark:border-slate-700 rounded-xl px-3.5 py-2.5 text-xs text-slate-900 dark:text-white focus:outline-none focus:border-emerald-500"
                required
              />
            </div>

            {/* Account Privacy Toggle */}
            <div className="pt-1">
              <label className="flex items-center justify-between p-3 bg-slate-100 dark:bg-slate-800/50 border border-slate-200 dark:border-slate-800 rounded-xl cursor-pointer">
                <div className="flex items-center space-x-2.5">
                  <Shield className="w-4 h-4 text-amber-500 dark:text-amber-400" />
                  <div>
                    <p className="text-xs font-semibold text-slate-800 dark:text-slate-200">Private Account</p>
                    <p className="text-[10px] text-slate-500 dark:text-slate-400">Followers must send follow requests</p>
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={isPrivate}
                  onChange={(e) => setIsPrivate(e.target.checked)}
                  className="w-4 h-4 accent-emerald-500 rounded cursor-pointer"
                />
              </label>
            </div>


            <button
              type="submit"
              className="w-full py-3 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs rounded-xl shadow-lg shadow-emerald-500/20 flex items-center justify-center space-x-2 transition-all mt-2"
            >
              <span>Next: Onboarding Preferences</span>
              <ArrowRight className="w-4 h-4" />
            </button>
          </form>
        )}

        {/* SIGNUP FORM - STEP 2: ONBOARDING HASHTAG SELECTION */}
        {mode === 'signup' && step === 2 && (
          <div className="space-y-4">
            <p className="text-xs text-slate-300 leading-relaxed bg-slate-800/40 p-3 rounded-xl border border-slate-800">
              Select or add your favorite niche hashtags (e.g., <span className="text-emerald-400 font-semibold">#Krishna, #Bhakti, #Coding</span>). Your main feed will curate top posts matching these topics.
            </p>

            {/* Niche Grid */}
            <div className="flex flex-wrap gap-2 max-h-48 overflow-y-auto p-1">
              {INITIAL_HASHTAGS.map((tag) => {
                const selected = selectedHashtags.includes(tag);
                return (
                  <button
                    key={tag}
                    type="button"
                    onClick={() => toggleHashtag(tag)}
                    className={`text-xs px-3 py-1.5 rounded-xl border font-semibold flex items-center space-x-1.5 transition-all ${
                      selected
                        ? 'bg-emerald-500/20 text-emerald-300 border-emerald-500/50 shadow-sm'
                        : 'bg-slate-800/60 border-slate-700 text-slate-400 hover:text-slate-200'
                    }`}
                  >
                    {selected && <Check className="w-3.5 h-3.5 text-emerald-400" />}
                    <span>{tag}</span>
                  </button>
                );
              })}
            </div>

            {/* Add Custom Niche Tag */}
            <div className="flex space-x-2">
              <input
                type="text"
                value={customTagInput}
                onChange={(e) => setCustomTagInput(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Enter') {
                    e.preventDefault();
                    handleAddCustomTag();
                  }
                }}
                placeholder="Add custom niche (e.g. #FastAPI)..."
                className="flex-1 bg-slate-800 border border-slate-700 rounded-xl px-3 py-2 text-xs text-white focus:outline-none focus:border-emerald-500"
              />
              <button
                type="button"
                onClick={handleAddCustomTag}
                className="px-3.5 py-2 bg-slate-800 hover:bg-slate-700 text-slate-200 rounded-xl text-xs font-semibold border border-slate-700"
              >
                Add
              </button>
            </div>

            <div className="flex space-x-2 pt-2">
              <button
                type="button"
                onClick={() => setStep(1)}
                className="w-1/3 py-2.5 bg-slate-800 text-slate-300 font-semibold text-xs rounded-xl hover:bg-slate-700"
              >
                Back
              </button>
              <button
                type="button"
                onClick={handleFinalSignup}
                disabled={isLoading}
                className="w-2/3 py-2.5 bg-emerald-500 hover:bg-emerald-400 text-slate-950 font-bold text-xs rounded-xl shadow-lg shadow-emerald-500/20 flex items-center justify-center space-x-2 transition-all"
              >
                {isLoading ? (
                  <Loader2 className="w-4 h-4 animate-spin" />
                ) : (
                  <>
                    <UserPlus className="w-4 h-4" />
                    <span>Complete Signup</span>
                  </>
                )}
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
};
