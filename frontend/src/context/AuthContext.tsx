import React, { createContext, useContext, useState, useEffect } from 'react';
import { User, LoginData, SignupData } from '../types';
import {
  apiService,
  testApiConnection,
  getApiBaseUrl,
  setApiBaseUrl,
  isMockModeActive,
  setMockModeActive
} from '../services/api';

interface AuthContextType {
  user: User | null;
  token: string | null;
  isAuthenticated: boolean;
  isMockMode: boolean;
  apiBaseUrl: string;
  isBackendOnline: boolean | null;
  isLoading: boolean;
  theme: 'night' | 'day';
  toggleTheme: () => void;
  checkBackendStatus: () => Promise<boolean>;
  setBackendUrl: (url: string) => void;
  toggleMockMode: (active: boolean) => void;
  login: (data: LoginData) => Promise<void>;
  signup: (data: SignupData) => Promise<void>;
  logout: () => void;
  updateUserHashtags: (hashtags: string[]) => Promise<void>;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<User | null>(null);
  const [token, setToken] = useState<string | null>(localStorage.getItem('token'));
  const [isMockMode, setIsMockMode] = useState<boolean>(isMockModeActive());
  const [apiBaseUrl, setApiUrlState] = useState<string>(getApiBaseUrl());
  const [isBackendOnline, setIsBackendOnline] = useState<boolean | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [theme, setTheme] = useState<'night' | 'day'>(() => {
    const savedTheme = localStorage.getItem('nichepulse_theme') as 'night' | 'day';
    return savedTheme || 'night';
  });

  useEffect(() => {
    localStorage.setItem('nichepulse_theme', theme);
    if (theme === 'night') {
      document.documentElement.classList.add('dark');
    } else {
      document.documentElement.classList.remove('dark');
    }
  }, [theme]);

  const toggleTheme = () => {
    setTheme(prev => (prev === 'night' ? 'day' : 'night'));
  };

  // Ping backend on boot
  const checkBackendStatus = async (): Promise<boolean> => {
    const online = await testApiConnection();
    setIsBackendOnline(online);
    return online;
  };

  useEffect(() => {
    const initAuth = async () => {
      setIsLoading(true);
      await checkBackendStatus();

      const savedToken = localStorage.getItem('token');
      if (savedToken) {
        try {
          const userData = await apiService.getMe();
          setUser(userData);
          setToken(savedToken);
        } catch (e) {
          console.error('Error restoring session:', e);
          localStorage.removeItem('token');
          setToken(null);
          setUser(null);
        }
      } else {
        setUser(null);
        setToken(null);
      }
      setIsLoading(false);
    };

    initAuth();
  }, []);

  const setBackendUrl = (url: string) => {
    setApiBaseUrl(url);
    setApiUrlState(url);
    checkBackendStatus();
  };

  const toggleMockMode = (active: boolean) => {
    setMockModeActive(active);
    setIsMockMode(active);
  };

  const login = async (data: LoginData) => {
    setIsLoading(true);
    try {
      const res = await apiService.login(data);
      if (res.access_token) {
        localStorage.setItem('token', res.access_token);
        setToken(res.access_token);
      }
      setUser(res.user);
    } finally {
      setIsLoading(false);
    }
  };

  const signup = async (data: SignupData) => {
    setIsLoading(true);
    try {
      const res = await apiService.signup(data);
      if (res.access_token) {
        localStorage.setItem('token', res.access_token);
        setToken(res.access_token);
      }
      setUser(res.user);
    } finally {
      setIsLoading(false);
    }
  };

  const logout = () => {
    localStorage.removeItem('token');
    localStorage.removeItem('current_user');
    setToken(null);
    setUser(null);
  };

  const updateUserHashtags = async (hashtags: string[]) => {
    const updated = await apiService.updateHashtags(hashtags);
    setUser(updated);
  };

  const refreshUser = async () => {
    const userData = await apiService.getMe();
    setUser(userData);
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        isAuthenticated: !!token && !!user,
        isMockMode,
        apiBaseUrl,
        isBackendOnline,
        isLoading,
        theme,
        toggleTheme,
        checkBackendStatus,
        setBackendUrl,
        toggleMockMode,
        login,
        signup,
        logout,
        updateUserHashtags,
        refreshUser
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within an AuthProvider');
  return context;
};
