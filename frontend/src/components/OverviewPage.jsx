import React from 'react';
import {
  Activity,
  AlertTriangle,
  CheckCircle2,
  Cpu,
  HelpCircle,
  Lock,
  ShieldAlert,
  ShieldCheck,
  Timer,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { VerdictBadge } from './StatusBadges.jsx';

export function OverviewPage({ health, history, loading, error, onNavigate, onSelectAnalysis }) {
  if (loading && !health) {
    return (
      <div className="space-y-4">
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          {[1, 2, 3, 4].map((i) => (
            <div key={i} className="h-28 animate-pulse rounded-xl border border-slate-800 bg-[#0d1424]" />
          ))}
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="rounded-xl border border-rose-500/40 bg-rose-950/30 p-5 text-sm text-rose-200">
        <p className="font-semibold">Backend Telemetry Unavailable</p>
        <p className="mt-1 text-rose-300/90">{error}</p>
      </div>
    );
  }

  const stats = history?.stats || {
    total_analyses: health?.total_analyses ?? 0,
    suspicious_count: 0,
    likely_genuine_count: 0,
    inconclusive_count: 0,
    average_latency_ms: health?.average_latency_ms ?? 0,
  };

  const distributionData = [
    { name: 'Likely Genuine', value: stats.likely_genuine_count || 0, color: '#10b981' },
    { name: 'Suspicious', value: stats.suspicious_count || 0, color: '#f43f5e' },
    { name: 'Inconclusive', value: stats.inconclusive_count || 0, color: '#f59e0b' },
  ];

  const recentItems = (history?.items || []).slice(0, 6);

  return (
    <div className="space-y-6">
      {/* KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          title="Total Audio Analyses"
          value={stats.total_analyses}
          subtitle="Persisted metadata records"
          icon={Activity}
          accent="text-cyan-400"
        />
        <StatCard
          title="Suspicious Assessments"
          value={stats.suspicious_count}
          subtitle="Spoof or multi-factor scam risk"
          icon={ShieldAlert}
          accent="text-rose-400"
        />
        <StatCard
          title="Likely Genuine"
          value={stats.likely_genuine_count}
          subtitle="Bona fide acoustics & clean context"
          icon={CheckCircle2}
          accent="text-emerald-400"
        />
        <StatCard
          title="Inconclusive"
          value={stats.inconclusive_count}
          subtitle="Ambiguous or degraded signal"
          icon={HelpCircle}
          accent="text-amber-400"
        />
      </div>

      {/* System Health, Latency & Privacy Row */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Anti-Spoofing Model Health
            </span>
            <Cpu className="h-4 w-4 text-cyan-400" />
          </div>
          <div className="mt-3 flex items-center gap-2">
            <span
              className={`inline-block h-2.5 w-2.5 rounded-full ${
                health?.aasist_checkpoint_loaded
                  ? 'bg-emerald-400'
                  : health?.demo_mode_active
                    ? 'bg-amber-400'
                    : 'bg-rose-400'
              }`}
            />
            <span className="text-sm font-semibold text-slate-100">
              {health?.aasist_checkpoint_loaded
                ? 'AASIST Checkpoint Active'
                : health?.demo_mode_active
                  ? 'Demo Mode (Checkpoint Missing)'
                  : 'Checkpoint Offline'}
            </span>
          </div>
          <p className="mt-2 font-mono text-xs text-slate-400">
            Version: aasist-asvspoof2019-la-v1 • 16 kHz / 64,600 samples
          </p>
          <p className="mt-1 text-xs text-slate-400">
            ASR Engine: {health?.asr_status?.backend || 'faster_whisper'} ({health?.asr_status?.model_size || 'small'})
          </p>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Average Processing Latency
            </span>
            <Timer className="h-4 w-4 text-cyan-400" />
          </div>
          <p className="mt-3 font-mono text-2xl font-bold text-slate-100">
            {stats.total_analyses > 0 ? `${Number(stats.average_latency_ms).toFixed(1)} ms` : '—'}
          </p>
          <p className="mt-2 text-xs text-slate-400">
            {stats.total_analyses > 0
              ? 'Measured across completed end-to-end runs (CPU inference + preprocessing).'
              : 'Run your first audio scan to record live processing latency.'}
          </p>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Privacy & Data Posture
            </span>
            <Lock className="h-4 w-4 text-emerald-400" />
          </div>
          <ul className="mt-3 space-y-1.5 text-xs text-slate-300">
            <li className="flex items-center gap-2">
              <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" />
              Raw recordings deleted by default after inference
            </li>
            <li className="flex items-center gap-2">
              <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" />
              No speaker voiceprints or identity biometrics stored
            </li>
            <li className="flex items-center gap-2">
              <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" />
              Zero external audio uploads without explicit consent
            </li>
          </ul>
        </div>
      </div>

      {/* Distribution Chart & Recent Activity */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 lg:col-span-2">
          <h3 className="text-sm font-semibold text-slate-100">Detection Distribution</h3>
          <p className="text-xs text-slate-400">Real counts from persisted analysis metadata</p>

          {stats.total_analyses === 0 ? (
            <div className="mt-6 flex h-56 flex-col items-center justify-center rounded-lg border border-dashed border-slate-800 bg-[#080d1a] p-4 text-center">
              <AlertTriangle className="h-6 w-6 text-slate-500" />
              <p className="mt-2 text-xs text-slate-400">No analyses recorded yet.</p>
              <button
                type="button"
                onClick={() => onNavigate('scanner')}
                className="mt-3 rounded-lg bg-cyan-500/20 px-3 py-1.5 text-xs font-semibold text-cyan-300 hover:bg-cyan-500/30"
              >
                Open Audio Scanner
              </button>
            </div>
          ) : (
            <div className="mt-4 grid grid-cols-1 gap-2">
              <div className="h-44 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={distributionData}
                      dataKey="value"
                      nameKey="name"
                      innerRadius={45}
                      outerRadius={70}
                      paddingAngle={3}
                    >
                      {distributionData.map((entry) => (
                        <Cell key={entry.name} fill={entry.color} />
                      ))}
                    </Pie>
                    <Tooltip
                      contentStyle={{
                        backgroundColor: '#0f172a',
                        borderColor: '#334155',
                        borderRadius: '8px',
                        fontSize: '12px',
                      }}
                    />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <div className="h-28 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart data={distributionData} layout="vertical" margin={{ left: 10, right: 16 }}>
                    <XAxis type="number" allowDecimals={false} stroke="#64748b" fontSize={11} />
                    <YAxis type="category" dataKey="name" width={92} stroke="#94a3b8" fontSize={11} />
                    <Tooltip
                      contentStyle={{
                        backgroundColor: '#0f172a',
                        borderColor: '#334155',
                        borderRadius: '8px',
                        fontSize: '12px',
                      }}
                    />
                    <Bar dataKey="value" radius={[0, 4, 4, 0]}>
                      {distributionData.map((entry) => (
                        <Cell key={entry.name} fill={entry.color} />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>
          )}
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 lg:col-span-3">
          <div className="flex items-center justify-between">
            <div>
              <h3 className="text-sm font-semibold text-slate-100">Recent Analysis Activity</h3>
              <p className="text-xs text-slate-400">Latest real forensic scans stored in database</p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate('history')}
              className="text-xs font-medium text-cyan-400 hover:text-cyan-300"
            >
              View All →
            </button>
          </div>

          {recentItems.length === 0 ? (
            <div className="mt-6 flex h-56 flex-col items-center justify-center rounded-lg border border-dashed border-slate-800 bg-[#080d1a] p-6 text-center">
              <p className="text-sm font-medium text-slate-300">No recent scans</p>
              <p className="mt-1 text-xs text-slate-500">
                Upload a WAV, MP3, or OGG recording in Audio Scanner to begin.
              </p>
            </div>
          ) : (
            <div className="mt-4 divide-y divide-slate-800/80">
              {recentItems.map((item) => (
                <button
                  key={item.analysis_id}
                  type="button"
                  onClick={() => onSelectAnalysis(item.analysis_id)}
                  className="flex w-full items-center justify-between gap-3 py-3 text-left transition hover:bg-slate-800/30 px-2 rounded-lg"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-medium text-slate-100">{item.filename}</p>
                    <p className="mt-0.5 font-mono text-[11px] text-slate-400">
                      {item.detected_format.toUpperCase()} • {item.duration_sec.toFixed(1)}s • margin{' '}
                      {item.aggregate_logit_margin.toFixed(2)} • {item.processing_latency_ms.toFixed(0)} ms
                    </p>
                  </div>
                  <VerdictBadge verdict={item.overall_assessment} />
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function StatCard({ title, value, subtitle, icon: Icon, accent }) {
  return (
    <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5">
      <div className="flex items-center justify-between">
        <span className="text-xs font-medium text-slate-400">{title}</span>
        <Icon className={`h-4 w-4 ${accent}`} />
      </div>
      <p className="mt-2 font-mono text-3xl font-bold text-slate-100">{value}</p>
      <p className="mt-1 text-xs text-slate-500">{subtitle}</p>
    </div>
  );
}

