import React, { useState } from 'react';
import { useAuth } from '../context/AuthContext';
import { Server, RefreshCw, CheckCircle2, AlertCircle, Settings, ToggleLeft, ToggleRight, X } from 'lucide-react';

export const ApiStatusBanner: React.FC = () => {
  const {
    apiBaseUrl,
    isBackendOnline,
    isMockMode,
    checkBackendStatus,
    setBackendUrl,
    toggleMockMode
  } = useAuth();

  const [isModalOpen, setIsModalOpen] = useState(false);
  const [tempUrl, setTempUrl] = useState(apiBaseUrl);
  const [isChecking, setIsChecking] = useState(false);

  const handleRefreshPing = async () => {
    setIsChecking(true);
    await checkBackendStatus();
    setIsChecking(false);
  };

  const handleSaveUrl = (e: React.FormEvent) => {
    e.preventDefault();
    setBackendUrl(tempUrl);
    setIsModalOpen(false);
  };

  return (
    <>
      {/* Top Banner Bar */}
      <div className="bg-slate-900 dark:bg-slate-950 border-b border-slate-800 text-xs px-4 py-2 flex items-center justify-between text-slate-300">
        <div className="flex items-center space-x-2 truncate">
          <Server className="w-4 h-4 text-emerald-400 shrink-0" />
          <span className="font-semibold text-slate-200">FastAPI Backend:</span>
          <code className="bg-slate-800 px-1.5 py-0.5 rounded text-amber-300 text-[11px] font-mono truncate">
            {apiBaseUrl}
          </code>

          {isBackendOnline === true ? (
            <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
              <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 mr-1.5 animate-pulse" />
              Connected
            </span>
          ) : isBackendOnline === false ? (
            <span className="inline-flex items-center px-2 py-0.5 rounded-full text-[11px] font-medium bg-amber-500/10 text-amber-400 border border-amber-500/20">
              <AlertCircle className="w-3 h-3 mr-1" />
              {isMockMode ? 'Mock Server Active' : 'Offline (Mock Fallback Ready)'}
            </span>
          ) : (
            <span className="text-slate-500 animate-pulse">Checking status...</span>
          )}
        </div>

        <div className="flex items-center space-x-3 shrink-0">
          <button
            onClick={handleRefreshPing}
            disabled={isChecking}
            className="flex items-center space-x-1 text-slate-400 hover:text-white transition-colors"
            title="Ping backend"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${isChecking ? 'animate-spin text-emerald-400' : ''}`} />
            <span className="hidden sm:inline">Ping</span>
          </button>

          <button
            onClick={() => setIsModalOpen(true)}
            className="flex items-center space-x-1 text-slate-400 hover:text-white transition-colors"
          >
            <Settings className="w-3.5 h-3.5" />
            <span className="hidden sm:inline">Settings</span>
          </button>
        </div>
      </div>

      {/* Backend Settings Modal */}
      {isModalOpen && (
        <div className="fixed inset-0 z-50 bg-black/60 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 text-slate-100 shadow-2xl relative">
            <button
              onClick={() => setIsModalOpen(false)}
              className="absolute top-4 right-4 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <div className="flex items-center space-x-3 mb-4">
              <div className="p-2.5 bg-emerald-500/10 border border-emerald-500/20 rounded-xl text-emerald-400">
                <Server className="w-6 h-6" />
              </div>
              <div>
                <h3 className="text-lg font-bold text-white">FastAPI Connection</h3>
                <p className="text-xs text-slate-400">Configure endpoint & preview fallback</p>
              </div>
            </div>

            <form onSubmit={handleSaveUrl} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold text-slate-300 mb-1">
                  FastAPI Server Base URL
                </label>
                <input
                  type="text"
                  value={tempUrl}
                  onChange={(e) => setTempUrl(e.target.value)}
                  placeholder="http://localhost:8000"
                  className="w-full bg-slate-800/90 border border-slate-700 rounded-xl px-3.5 py-2.5 text-sm text-white focus:outline-none focus:border-emerald-500 focus:ring-1 focus:ring-emerald-500 font-mono"
                />
                <p className="text-[11px] text-slate-400 mt-1.5 leading-relaxed">
                  FastAPI runs locally on your machine at <code className="text-amber-300">http://localhost:8000</code>. JWT auth header will automatically attach to every request via Axios interceptor.
                </p>
              </div>

              <div className="p-3.5 bg-slate-800/50 border border-slate-800 rounded-xl space-y-2">
                <div className="flex items-center justify-between">
                  <span className="text-xs font-medium text-slate-200">Force Mock Mode (Demo Data)</span>
                  <button
                    type="button"
                    onClick={() => toggleMockMode(!isMockMode)}
                    className="text-emerald-400 hover:text-emerald-300"
                  >
                    {isMockMode ? (
                      <ToggleRight className="w-7 h-7 text-emerald-400" />
                    ) : (
                      <ToggleLeft className="w-7 h-7 text-slate-600" />
                    )}
                  </button>
                </div>
                <p className="text-[11px] text-slate-400">
                  When enabled, mock responses simulate complete FastAPI endpoints (auth, posts, comments, follow requests) so you can test all features seamlessly.
                </p>
              </div>

              <div className="flex items-center justify-end space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setIsModalOpen(false)}
                  className="px-4 py-2 text-xs font-medium text-slate-400 hover:text-white"
                >
                  Cancel
                </button>
                <button
                  type="submit"
                  className="px-5 py-2 bg-emerald-500 hover:bg-emerald-600 text-slate-950 font-semibold text-xs rounded-xl shadow-lg transition-colors"
                >
                  Save & Connect
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </>
  );
};
