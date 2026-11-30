import React, { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  AudioWaveform,
  Cpu,
  FileText,
  History,
  Menu,
  Settings,
  Shield,
  X,
} from 'lucide-react';
import {
  fetchAnalysisById,
  fetchHistory,
  fetchModels,
  fetchSystemHealth,
} from './api/client.js';
import { AudioScannerPage } from './components/AudioScannerPage.jsx';
import { HistoryPage } from './components/HistoryPage.jsx';
import { ModelsPage } from './components/ModelsPage.jsx';
import { OverviewPage } from './components/OverviewPage.jsx';
import { ReportsPage } from './components/ReportsPage.jsx';
import { SettingsPage } from './components/SettingsPage.jsx';

const NAV_ITEMS = [
  { id: 'overview', label: 'Overview', icon: Activity },
  { id: 'scanner', label: 'Audio Scanner', icon: AudioWaveform },
  { id: 'history', label: 'Analysis History', icon: History },
  { id: 'reports', label: 'Reports', icon: FileText },
  { id: 'models', label: 'Model Performance', icon: Cpu },
  { id: 'settings', label: 'Settings', icon: Settings },
];

export default function App() {
  const [activeTab, setActiveTab] = useState('overview');
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const [health, setHealth] = useState(null);
  const [history, setHistory] = useState(null);
  const [modelsInfo, setModelsInfo] = useState(null);
  const [selectedAnalysis, setSelectedAnalysis] = useState(null);
  const [selectedReportId, setSelectedReportId] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadDashboardData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [h, hist, mods] = await Promise.all([
        fetchSystemHealth(),
        fetchHistory({ limit: 50 }),
        fetchModels(),
      ]);
      setHealth(h);
      setHistory(hist);
      setModelsInfo(mods);
    } catch (err) {
      setError(err.message || 'Unable to connect to VoiceClone Shield backend.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadDashboardData();
  }, [loadDashboardData]);

  const handleOpenAnalysis = async (analysisId) => {
    try {
      const detail = await fetchAnalysisById(analysisId);
      setSelectedAnalysis(detail);
      setSelectedReportId(analysisId);
      setActiveTab('scanner');
    } catch (err) {
      setError(err.message);
    }
  };

  const handleAnalysisCompleted = async (result) => {
    setSelectedAnalysis(result);
    setSelectedReportId(result.analysis_id);
    await loadDashboardData();
  };

  return (
    <div className="min-h-screen bg-[#070b14] text-slate-100 flex">
      {/* Mobile Sidebar Backdrop */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/60 lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`fixed inset-y-0 left-0 z-40 w-64 transform border-r border-slate-800/90 bg-[#0a101d] transition-transform lg:static lg:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="flex h-16 items-center justify-between border-b border-slate-800/80 px-5">
          <div className="flex items-center gap-2.5">
            <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-cyan-500/15 border border-cyan-500/40">
              <Shield className="h-4 w-4 text-cyan-400" />
            </div>
            <div>
              <p className="text-sm font-bold tracking-tight text-white">VoiceClone Shield</p>
              <p className="font-mono text-[10px] text-cyan-400">PHASE 1 PROTOTYPE</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            className="rounded p-1 text-slate-400 lg:hidden"
            aria-label="Close Sidebar"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <nav className="p-3 space-y-1" aria-label="Primary Navigation">
          {NAV_ITEMS.map((item) => {
            const Icon = item.icon;
            const active = activeTab === item.id;
            return (
              <button
                key={item.id}
                type="button"
                onClick={() => {
                  setActiveTab(item.id);
                  setSidebarOpen(false);
                }}
                className={`flex w-full items-center gap-3 rounded-lg px-3.5 py-2.5 text-sm font-medium transition ${
                  active
                    ? 'bg-cyan-500/15 text-cyan-300 border border-cyan-500/30'
                    : 'text-slate-400 hover:bg-slate-800/50 hover:text-slate-200 border border-transparent'
                }`}
              >
                <Icon className="h-4 w-4" />
                <span>{item.label}</span>
              </button>
            );
          })}
        </nav>

        <div className="absolute bottom-0 inset-x-0 border-t border-slate-800/80 p-4 text-[11px] text-slate-400">
          <div className="flex items-center gap-2">
            <span
              className={`h-2 w-2 rounded-full ${
                health?.status === 'healthy' ? 'bg-emerald-400' : 'bg-amber-400'
              }`}
            />
            <span>API: {health ? health.status.toUpperCase() : 'CONNECTING...'}</span>
          </div>
          <p className="mt-1 text-slate-500">
            Web prototype • No call/SMS interception
          </p>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-slate-800/80 bg-[#070b14]/90 px-4 sm:px-6 backdrop-blur">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              className="rounded-lg border border-slate-800 p-2 text-slate-300 lg:hidden"
              aria-label="Open Navigation"
            >
              <Menu className="h-4 w-4" />
            </button>
            <h1 className="text-sm sm:text-base font-semibold text-slate-100">
              {NAV_ITEMS.find((n) => n.id === activeTab)?.label}
            </h1>
          </div>

          <div className="flex items-center gap-3 text-xs">
            {health?.demo_mode_active && (
              <span className="rounded-full border border-amber-500/40 bg-amber-500/15 px-2.5 py-1 font-semibold text-amber-300">
                DEMO MODE
              </span>
            )}
            <span className="hidden sm:inline-flex items-center gap-1.5 rounded-full border border-slate-800 bg-[#0d1424] px-3 py-1 font-mono text-[11px] text-slate-300">
              {health?.aasist_checkpoint_loaded ? 'AASIST Ready' : 'AASIST Offline'}
            </span>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6 max-w-7xl w-full mx-auto">
          {activeTab === 'overview' && (
            <OverviewPage
              health={health}
              history={history}
              loading={loading}
              error={error}
              onNavigate={setActiveTab}
              onSelectAnalysis={handleOpenAnalysis}
            />
          )}
          {activeTab === 'scanner' && (
            <AudioScannerPage
              initialAnalysis={selectedAnalysis}
              onAnalysisCompleted={handleAnalysisCompleted}
            />
          )}
          {activeTab === 'history' && (
            <HistoryPage
              history={history}
              loading={loading}
              onRefresh={loadDashboardData}
              onOpenAnalysis={handleOpenAnalysis}
            />
          )}
          {activeTab === 'reports' && (
            <ReportsPage history={history} selectedAnalysisId={selectedReportId} />
          )}
          {activeTab === 'models' && (
            <ModelsPage modelsInfo={modelsInfo} loading={loading} />
          )}
          {activeTab === 'settings' && <SettingsPage health={health} />}
        </main>
      </div>
    </div>
  );
}

