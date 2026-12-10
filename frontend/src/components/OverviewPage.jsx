import React from 'react';
import {
  Activity,
  AudioWaveform,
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
  CartesianGrid,
  Cell,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { EmptyState, ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';
import { StatusBadge } from './ui/StatusBadge.jsx';

export function OverviewPage({
  health,
  history,
  loading,
  error,
  onRefresh,
  onNavigate,
  onSelectAnalysis,
}) {
  if (loading && !health) {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Security Operations Overview"
          description="Live telemetry from Django backend, AASIST anti-spoofing detector, and persisted metadata."
        />
        <LoadingSkeleton rows={4} />
      </div>
    );
  }

  if (error) {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Security Operations Overview"
          description="Live telemetry from Django backend, AASIST anti-spoofing detector, and persisted metadata."
        />
        <ErrorState
          title="Backend Telemetry Unavailable"
          message={error}
          onRetry={onRefresh}
        />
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

  const total = stats.total_analyses || 0;
  const pct = (count) => (total > 0 ? `${Math.round((count / total) * 100)}% of total` : '0% of total');

  const distributionData = [
    { name: 'Likely Genuine', value: stats.likely_genuine_count || 0, color: '#22C55E' },
    { name: 'Suspicious', value: stats.suspicious_count || 0, color: '#EF4444' },
    { name: 'Inconclusive', value: stats.inconclusive_count || 0, color: '#F59E0B' },
  ];

  // Aggregate real analysis activity over time from backend items (no synthetic points)
  const activityByDayMap = new Map();
  (history?.items || []).forEach((item) => {
    const dayKey = new Date(item.created_at).toLocaleDateString(undefined, {
      month: 'short',
      day: 'numeric',
    });
    if (!activityByDayMap.has(dayKey)) {
      activityByDayMap.set(dayKey, { date: dayKey, suspicious: 0, genuine: 0, inconclusive: 0 });
    }
    const bucket = activityByDayMap.get(dayKey);
    if (item.overall_assessment === 'suspicious') bucket.suspicious += 1;
    else if (item.overall_assessment === 'likely_genuine') bucket.genuine += 1;
    else bucket.inconclusive += 1;
  });
  const activityTimeline = Array.from(activityByDayMap.values()).reverse();

  const recentItems = (history?.items || []).slice(0, 6);

  return (
    <div className="space-y-6">
      <PageHeader
        title="Security Operations Overview"
        description="Real-time operational telemetry across voice authenticity checks, risk distribution, and privacy safeguards."
        actions={
          <button
            type="button"
            onClick={() => onNavigate('scanner')}
            className="inline-flex items-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition"
          >
            <AudioWaveform className="h-3.5 w-3.5" />
            New Audio Scan
          </button>
        }
      />

      {/* KPI Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          title="Total Audio Analyses"
          value={total.toLocaleString()}
          subtitle="Persisted metadata records"
          icon={Activity}
          iconBg="bg-[#3B82F6]/15 border-[#3B82F6]/30 text-[#38BDF8]"
        />
        <StatCard
          title="Suspicious Assessments"
          value={(stats.suspicious_count || 0).toLocaleString()}
          subtitle={pct(stats.suspicious_count || 0)}
          icon={ShieldAlert}
          iconBg="bg-[#EF4444]/15 border-[#EF4444]/30 text-[#EF4444]"
        />
        <StatCard
          title="Likely Genuine"
          value={(stats.likely_genuine_count || 0).toLocaleString()}
          subtitle={pct(stats.likely_genuine_count || 0)}
          icon={CheckCircle2}
          iconBg="bg-[#22C55E]/15 border-[#22C55E]/30 text-[#22C55E]"
        />
        <StatCard
          title="Inconclusive"
          value={(stats.inconclusive_count || 0).toLocaleString()}
          subtitle={pct(stats.inconclusive_count || 0)}
          icon={HelpCircle}
          iconBg="bg-[#F59E0B]/15 border-[#F59E0B]/30 text-[#F59E0B]"
        />
      </div>

      {/* Model Health, Latency & Privacy Row */}
      <div className="grid grid-cols-1 gap-4 lg:grid-cols-3">
        <DashboardCard>
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Model Health & Version
            </span>
            <Cpu className="h-4 w-4 text-[#38BDF8]" />
          </div>
          <div className="mt-3 flex items-center gap-2.5">
            <span
              className={`inline-block h-2.5 w-2.5 rounded-full ${
                health?.aasist_checkpoint_loaded
                  ? 'bg-[#22C55E]'
                  : health?.demo_mode_active
                    ? 'bg-[#F59E0B]'
                    : 'bg-[#EF4444]'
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
            aasist-asvspoof2019-la-v1 • 16 kHz / 64,600 samples
          </p>
          <p className="mt-1 text-xs text-slate-400">
            ASR: {health?.asr_status?.backend || 'faster_whisper'} ({health?.asr_status?.model_size || 'small'})
          </p>
        </DashboardCard>

        <DashboardCard>
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Average Processing Latency
            </span>
            <Timer className="h-4 w-4 text-[#8B5CF6]" />
          </div>
          <p className="mt-3 font-mono text-2xl font-bold text-slate-50">
            {total > 0 ? `${Number(stats.average_latency_ms).toFixed(1)} ms` : '—'}
          </p>
          <p className="mt-2 text-xs text-slate-400">
            {total > 0
              ? 'Measured end-to-end across persisted analyses (preprocessing + inference).'
              : 'Run an audio scan to capture real processing latency.'}
          </p>
        </DashboardCard>

        <DashboardCard>
          <div className="flex items-center justify-between">
            <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
              Privacy & Security Posture
            </span>
            <Lock className="h-4 w-4 text-[#22C55E]" />
          </div>
          <ul className="mt-3 space-y-2 text-xs text-slate-300">
            <li className="flex items-center gap-2">
              <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-[#22C55E]" />
              <span>Raw recordings purged by default after inference</span>
            </li>
            <li className="flex items-center gap-2">
              <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-[#22C55E]" />
              <span>Zero speaker voiceprints or identity biometrics stored</span>
            </li>
            <li className="flex items-center gap-2">
              <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-[#22C55E]" />
              <span>No external audio uploads without explicit consent</span>
            </li>
          </ul>
        </DashboardCard>
      </div>

      {/* Charts Row: Detection Distribution, Breakdown & Activity Over Time */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <DashboardCard
          title="Detection Distribution"
          subtitle="Proportional share across persisted scans"
        >
          {total === 0 ? (
            <EmptyState
              title="No analyses recorded"
              description="Scan an audio file to populate real detection distribution."
              action={
                <button
                  type="button"
                  onClick={() => onNavigate('scanner')}
                  className="rounded-lg bg-[#3B82F6]/20 border border-[#3B82F6]/40 px-3 py-1.5 text-xs font-semibold text-[#38BDF8] hover:bg-[#3B82F6]/30 transition"
                >
                  Open Audio Scanner
                </button>
              }
            />
          ) : (
            <div className="space-y-3">
              <div className="h-48 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={distributionData}
                      dataKey="value"
                      nameKey="name"
                      innerRadius={48}
                      outerRadius={74}
                      paddingAngle={3}
                    >
                      {distributionData.map((entry) => (
                        <Cell key={entry.name} fill={entry.color} />
                      ))}
                    </Pie>
                    <Tooltip
                      contentStyle={{
                        backgroundColor: '#111C30',
                        borderColor: '#1E2D45',
                        borderRadius: '8px',
                        fontSize: '12px',
                        color: '#e2e8f0',
                      }}
                    />
                  </PieChart>
                </ResponsiveContainer>
              </div>
              <div className="flex flex-wrap justify-center gap-3 text-[11px]">
                {distributionData.map((d) => (
                  <span key={d.name} className="inline-flex items-center gap-1.5 text-slate-300">
                    <span className="h-2 w-2 rounded-full" style={{ backgroundColor: d.color }} />
                    {d.name}: <strong className="font-mono text-slate-100">{d.value}</strong>
                  </span>
                ))}
              </div>
            </div>
          )}
        </DashboardCard>

        <DashboardCard
          title="Assessment Breakdown"
          subtitle="Counts by risk engine verdict"
        >
          {total === 0 ? (
            <EmptyState
              title="No breakdown available"
              description="Verdict counts appear once at least one scan completes."
            />
          ) : (
            <div className="h-56 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={distributionData} layout="vertical" margin={{ left: 6, right: 16 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#1E2D45" horizontal={false} />
                  <XAxis type="number" allowDecimals={false} stroke="#94a3b8" fontSize={11} />
                  <YAxis type="category" dataKey="name" width={94} stroke="#cbd5e1" fontSize={11} />
                  <Tooltip
                    contentStyle={{
                      backgroundColor: '#111C30',
                      borderColor: '#1E2D45',
                      borderRadius: '8px',
                      fontSize: '12px',
                      color: '#e2e8f0',
                    }}
                  />
                  <Bar dataKey="value" name="Count" radius={[0, 4, 4, 0]}>
                    {distributionData.map((entry) => (
                      <Cell key={entry.name} fill={entry.color} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </DashboardCard>

        <DashboardCard
          title="Analysis Activity Over Time"
          subtitle="Daily verdict volume from recorded timestamps"
        >
          {activityTimeline.length === 0 ? (
            <EmptyState
              title="No activity timeline"
              description="Time-series activity renders strictly from persisted scan timestamps."
            />
          ) : (
            <div className="h-56 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={activityTimeline} margin={{ left: -12, right: 8 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#1E2D45" />
                  <XAxis dataKey="date" stroke="#94a3b8" fontSize={11} />
                  <YAxis allowDecimals={false} stroke="#94a3b8" fontSize={11} />
                  <Tooltip
                    contentStyle={{
                      backgroundColor: '#111C30',
                      borderColor: '#1E2D45',
                      borderRadius: '8px',
                      fontSize: '12px',
                      color: '#e2e8f0',
                    }}
                  />
                  <Bar dataKey="genuine" stackId="a" name="Likely Genuine" fill="#22C55E" />
                  <Bar dataKey="inconclusive" stackId="a" name="Inconclusive" fill="#F59E0B" />
                  <Bar dataKey="suspicious" stackId="a" name="Suspicious" fill="#EF4444" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          )}
        </DashboardCard>
      </div>

      {/* Recent Activity */}
      <DashboardCard
        title="Recent Analysis Activity"
        subtitle="Click any record to inspect full forensic breakdown"
        action={
          <button
            type="button"
            onClick={() => onNavigate('history')}
            className="text-xs font-medium text-[#38BDF8] hover:text-sky-300 transition"
          >
            View All →
          </button>
        }
      >
        {recentItems.length === 0 ? (
          <EmptyState
            title="No recent scans"
            description="Upload a WAV, MP3, or OGG recording in Audio Scanner to begin."
          />
        ) : (
          <div className="divide-y divide-[#1E2D45]/70">
            {recentItems.map((item) => (
              <button
                key={item.analysis_id}
                type="button"
                onClick={() => onSelectAnalysis(item.analysis_id)}
                className="flex w-full items-center justify-between gap-3 rounded-lg px-3 py-3 text-left transition-colors hover:bg-[#17243A]/70"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium text-slate-100">{item.filename}</p>
                  <p className="mt-0.5 font-mono text-[11px] text-slate-400">
                    {item.detected_format.toUpperCase()} • {item.duration_sec.toFixed(1)}s • margin{' '}
                    {item.aggregate_logit_margin.toFixed(2)} • {item.processing_latency_ms.toFixed(0)} ms
                  </p>
                </div>
                <StatusBadge verdict={item.overall_assessment} />
              </button>
            ))}
          </div>
        )}
      </DashboardCard>
    </div>
  );
}

function StatCard({ title, value, subtitle, icon: Icon, iconBg }) {
  return (
    <div className="rounded-xl border border-[#1E2D45] bg-[#111C30] p-5 shadow-panel transition-colors duration-150 hover:border-[#3B82F6]/40">
      <div className="flex items-center justify-between gap-2">
        <span className="text-xs font-medium text-slate-400">{title}</span>
        <div className={`flex h-8 w-8 items-center justify-center rounded-lg border ${iconBg}`}>
          <Icon className="h-4 w-4" />
        </div>
      </div>
      <p className="mt-3 font-mono text-3xl font-bold tracking-tight text-slate-50">{value}</p>
      <p className="mt-1 text-xs text-slate-400">{subtitle}</p>
    </div>
  );
}
