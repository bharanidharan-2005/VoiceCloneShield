import React, { useCallback, useEffect, useState } from 'react';
import {
  Activity,
  AudioWaveform,
  BellRing,
  Building2,
  ChevronRight,
  Cpu,
  FileText,
  History,
  KeyRound,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  RefreshCw,
  Settings,
  Shield,
  Users,
  X,
} from 'lucide-react';
import {
  fetchAnalysisById,
  fetchHistory,
  fetchModels,
  fetchSystemHealth,
} from './api/client.js';
import { AudioScannerPage } from './components/AudioScannerPage.jsx';
import { AuthPages } from './components/AuthPages.jsx';
import { GuardianAlertPage } from './components/GuardianAlertPage.jsx';
import { HistoryPage } from './components/HistoryPage.jsx';
import { ModelsPage } from './components/ModelsPage.jsx';
import { OverviewPage } from './components/OverviewPage.jsx';
import { ReportsPage } from './components/ReportsPage.jsx';
import { SafeWordPage } from './components/SafeWordPage.jsx';
import { SettingsPage } from './components/SettingsPage.jsx';
import { TrustedContactsPage } from './components/TrustedContactsPage.jsx';
import { WhitelistPage } from './components/WhitelistPage.jsx';
import { ConfirmationModal } from './components/ui/ConfirmationModal.jsx';
import { ToastContainer } from './components/ui/Toast.jsx';
import { AuthProvider, useAuth } from './context/AuthContext.jsx';

const NAV_GROUPS = [
  {
    section: 'Main',
    items: [
      { id: 'overview', label: 'Overview', icon: Activity },
      { id: 'scanner', label: 'Audio Scanner', icon: AudioWaveform },
      { id: 'history', label: 'Analysis History', icon: History },
      { id: 'reports', label: 'Reports', icon: FileText },
    ],
  },
  {
    section: 'Protection',
    items: [
      { id: 'contacts', label: 'Trusted Contacts', icon: Users },
      { id: 'safeword', label: 'Family Safe-Word', icon: KeyRound },
      { id: 'guardian', label: 'Guardian Alerts', icon: BellRing },
      { id: 'whitelist', label: 'Trusted Businesses', icon: Building2 },
    ],
  },
  {
    section: 'System',
    items: [
      { id: 'models', label: 'Model Diagnostics', icon: Cpu },
      { id: 'settings', label: 'Settings', icon: Settings },
    ],
  },
];

const ALL_NAV_ITEMS = NAV_GROUPS.flatMap((g) => g.items);

function AuthenticatedAppShell() {
  const { user, logout, setUser } = useAuth();
  const [activeTab, setActiveTab] = useState('overview');
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [sidebarCollapsed, setSidebarCollapsed] = useState(false);

  const [health, setHealth] = useState(null);
  const [history, setHistory] = useState(null);
  const [modelsInfo, setModelsInfo] = useState(null);
  const [selectedAnalysis, setSelectedAnalysis] = useState(null);
  const [selectedReportId, setSelectedReportId] = useState('');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [toasts, setToasts] = useState([]);
  const [confirmLogout, setConfirmLogout] = useState(false);
  const [loggingOut, setLoggingOut] = useState(false);

  const addToast = useCallback((message, type = 'info') => {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;
    setToasts((prev) => [...prev.slice(-3), { id, message, type }]);
    window.setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 4500);
  }, []);

  const dismissToast = useCallback((id) => {
    setToasts((prev) => prev.filter((t) => t.id !== id));
  }, []);

  const loadDashboardData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [h, hist, mods] = await Promise.all([
        fetchSystemHealth(),
        fetchHistory({ limit: 100 }),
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

  const handleConfirmLogout = async () => {
    setLoggingOut(true);
    try {
      setSelectedAnalysis(null);
      setSelectedReportId('');
      setHistory(null);
      await logout();
    } finally {
      setLoggingOut(false);
      setConfirmLogout(false);
    }
  };

  const handleOpenAnalysis = async (analysisId) => {
    try {
      const detail = await fetchAnalysisById(analysisId);
      setSelectedAnalysis(detail);
      setSelectedReportId(analysisId);
      setActiveTab('scanner');
    } catch (err) {
      addToast(err.message || 'Failed to load analysis record.', 'error');
    }
  };

  const handleOpenReport = (analysisId) => {
    setSelectedReportId(analysisId);
    setActiveTab('reports');
  };

  const handleAnalysisCompleted = async (result) => {
    setSelectedAnalysis(result);
    setSelectedReportId(result.analysis_id);
    addToast(`Scan completed for ${result.filename}`, 'success');
    await loadDashboardData();
  };

  const activeNav = ALL_NAV_ITEMS.find((n) => n.id === activeTab) || ALL_NAV_ITEMS[0];
  const displayName = user?.first_name ? `${user.first_name} (${user.username})` : user?.username;

  return (
    <div className="min-h-screen bg-[#080D19] text-slate-100 flex">
      {/* Mobile Sidebar Backdrop */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-30 bg-black/65 backdrop-blur-xs lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`fixed inset-y-0 left-0 z-40 flex flex-col border-r border-[#1E2D45] bg-[#0D1424] transition-all duration-200 lg:static lg:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        } ${sidebarCollapsed ? 'lg:w-[74px] w-64' : 'w-64'}`}
      >
        <div className="flex h-16 shrink-0 items-center justify-between border-b border-[#1E2D45] px-4">
          <div className="flex items-center gap-2.5 min-w-0">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[#3B82F6]/40 bg-[#3B82F6]/15">
              <Shield className="h-4 w-4 text-[#38BDF8]" />
            </div>
            {!sidebarCollapsed && (
              <div className="min-w-0">
                <p className="truncate text-sm font-bold tracking-tight text-white">
                  VoiceClone Shield
                </p>
                <p className="truncate text-[11px] text-slate-400">Voice Fraud Protection</p>
              </div>
            )}
          </div>

          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            className="rounded-lg p-1.5 text-slate-400 hover:bg-[#17243A] hover:text-slate-200 lg:hidden"
            aria-label="Close Sidebar"
          >
            <X className="h-4 w-4" />
          </button>

          <button
            type="button"
            onClick={() => setSidebarCollapsed((c) => !c)}
            className="hidden rounded-lg p-1.5 text-slate-400 hover:bg-[#17243A] hover:text-slate-200 lg:inline-flex"
            aria-label={sidebarCollapsed ? 'Expand Sidebar' : 'Collapse Sidebar'}
            title={sidebarCollapsed ? 'Expand Sidebar' : 'Collapse Sidebar'}
          >
            {sidebarCollapsed ? (
              <PanelLeftOpen className="h-4 w-4" />
            ) : (
              <PanelLeftClose className="h-4 w-4" />
            )}
          </button>
        </div>

        <nav className="flex-1 overflow-y-auto p-3 space-y-5" aria-label="Primary Navigation">
          {NAV_GROUPS.map((group) => (
            <div key={group.section} className="space-y-1">
              {!sidebarCollapsed && (
                <p className="px-3 pb-1 text-[10px] font-semibold uppercase tracking-wider text-slate-500">
                  {group.section}
                </p>
              )}
              {group.items.map((item) => {
                const Icon = item.icon;
                const active = activeTab === item.id;
                return (
                  <button
                    key={item.id}
                    type="button"
                    title={sidebarCollapsed ? item.label : undefined}
                    onClick={() => {
                      setActiveTab(item.id);
                      setSidebarOpen(false);
                    }}
                    className={`flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors duration-150 ${
                      sidebarCollapsed ? 'lg:justify-center lg:px-2' : ''
                    } ${
                      active
                        ? 'border border-[#3B82F6]/40 bg-[#3B82F6]/15 text-[#38BDF8]'
                        : 'border border-transparent text-slate-400 hover:bg-[#17243A] hover:text-slate-100'
                    }`}
                  >
                    <Icon className="h-4 w-4 shrink-0" />
                    <span className={sidebarCollapsed ? 'lg:hidden' : 'truncate'}>{item.label}</span>
                  </button>
                );
              })}
            </div>
          ))}
        </nav>

        <div className="shrink-0 border-t border-[#1E2D45] p-3.5 text-[11px] text-slate-400">
          <div className={`flex items-center gap-2 ${sidebarCollapsed ? 'lg:justify-center' : ''}`}>
            <span
              className={`h-2 w-2 shrink-0 rounded-full ${
                health?.status === 'healthy'
                  ? 'bg-[#22C55E]'
                  : health
                    ? 'bg-[#F59E0B]'
                    : 'bg-slate-500'
              }`}
            />
            <span className={sidebarCollapsed ? 'lg:hidden' : ''}>
              {health?.status === 'healthy'
                ? 'Protection Engine Online'
                : loading
                  ? 'Connecting...'
                  : 'Engine Unavailable'}
            </span>
          </div>
          {!sidebarCollapsed && (
            <p className="mt-1 text-[10px] text-slate-500">Local processing • Auto-cleanup</p>
          )}
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between gap-3 border-b border-[#1E2D45] bg-[#0D1424]/95 px-4 sm:px-6 backdrop-blur">
          <div className="flex items-center gap-3 min-w-0">
            <button
              type="button"
              onClick={() => setSidebarOpen(true)}
              className="rounded-lg border border-[#1E2D45] bg-[#111C30] p-2 text-slate-300 hover:bg-[#17243A] lg:hidden"
              aria-label="Open Navigation"
            >
              <Menu className="h-4 w-4" />
            </button>

            <div className="min-w-0">
              <div className="hidden sm:flex items-center gap-1.5 text-[11px] text-slate-400">
                <span>VoiceClone Shield</span>
                <ChevronRight className="h-3 w-3 text-slate-600" />
                <span className="text-slate-300">{activeNav.label}</span>
              </div>
              <h1 className="truncate text-sm sm:text-base font-semibold text-slate-50">
                {activeNav.label}
              </h1>
            </div>
          </div>

          <div className="flex items-center gap-2 text-xs shrink-0">
            <button
              type="button"
              onClick={loadDashboardData}
              disabled={loading}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E2D45] bg-[#111C30] px-2.5 py-1.5 text-xs font-medium text-slate-300 hover:bg-[#17243A] hover:text-white transition disabled:opacity-50"
              title="Refresh"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />
              <span className="hidden sm:inline">Refresh</span>
            </button>

            <div className="hidden md:flex items-center gap-2 rounded-lg border border-[#1E2D45] bg-[#111C30] px-3 py-1.5 text-[11px] text-slate-200">
              <span className="h-1.5 w-1.5 rounded-full bg-[#38BDF8]" />
              <span className="font-medium truncate max-w-[140px]">{displayName}</span>
            </div>

            <button
              type="button"
              onClick={() => setConfirmLogout(true)}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E2D45] bg-[#111C30] px-2.5 py-1.5 text-xs font-medium text-slate-300 hover:border-[#EF4444]/40 hover:bg-[#EF4444]/10 hover:text-red-200 transition"
              title="Sign Out"
            >
              <LogOut className="h-3.5 w-3.5" />
              <span className="hidden sm:inline">Sign Out</span>
            </button>
          </div>
        </header>

        <main className="flex-1 p-4 sm:p-6 max-w-7xl w-full mx-auto">
          {activeTab === 'overview' && (
            <OverviewPage
              user={user}
              health={health}
              history={history}
              loading={loading}
              error={error}
              onRefresh={loadDashboardData}
              onNavigate={setActiveTab}
              onSelectAnalysis={handleOpenAnalysis}
            />
          )}
          {activeTab === 'scanner' && (
            <AudioScannerPage
              initialAnalysis={selectedAnalysis}
              onAnalysisCompleted={handleAnalysisCompleted}
              onNotify={addToast}
            />
          )}
          {activeTab === 'history' && (
            <HistoryPage
              history={history}
              loading={loading}
              error={error}
              onRefresh={loadDashboardData}
              onOpenAnalysis={handleOpenAnalysis}
              onOpenReport={handleOpenReport}
              onNotify={addToast}
            />
          )}
          {activeTab === 'reports' && (
            <ReportsPage
              history={history}
              selectedAnalysisId={selectedReportId}
              onNotify={addToast}
            />
          )}
          {activeTab === 'models' && (
            <ModelsPage modelsInfo={modelsInfo} health={health} loading={loading} error={error} />
          )}
          {activeTab === 'contacts' && <TrustedContactsPage onNotify={addToast} />}
          {activeTab === 'safeword' && <SafeWordPage onNotify={addToast} />}
          {activeTab === 'guardian' && (
            <GuardianAlertPage onNotify={addToast} onNavigate={setActiveTab} />
          )}
          {activeTab === 'whitelist' && <WhitelistPage onNotify={addToast} />}
          {activeTab === 'settings' && (
            <SettingsPage
              health={health}
              user={user}
              onUserUpdated={setUser}
              onNotify={addToast}
            />
          )}
        </main>
      </div>

      <ConfirmationModal
        open={confirmLogout}
        title="Sign Out"
        message={`Sign out of your VoiceClone Shield session (${user?.username})? Any unsaved form changes will be lost.`}
        confirmLabel="Sign Out"
        busyLabel="Signing Out..."
        tone="primary"
        busy={loggingOut}
        onConfirm={handleConfirmLogout}
        onCancel={() => !loggingOut && setConfirmLogout(false)}
      />

      <ToastContainer toasts={toasts} onDismiss={dismissToast} />
    </div>
  );
}

function AppRouter() {
  const { user, initializing } = useAuth();

  if (initializing) {
    return (
      <div className="min-h-screen bg-[#080D19] text-slate-200 flex items-center justify-center p-6">
        <div className="flex flex-col items-center gap-3 text-center">
          <div className="flex h-11 w-11 items-center justify-center rounded-xl border border-[#3B82F6]/40 bg-[#3B82F6]/15">
            <Shield className="h-5 w-5 animate-pulse text-[#38BDF8]" />
          </div>
          <p className="text-xs font-medium text-slate-300">Loading your VoiceClone Shield workspace...</p>
        </div>
      </div>
    );
  }

  if (!user) {
    return <AuthPages />;
  }

  return <AuthenticatedAppShell />;
}

export default function App() {
  return (
    <AuthProvider>
      <AppRouter />
    </AuthProvider>
  );
}
