import React from 'react';
import {
  Activity,
  ArrowRight,
  AudioWaveform,
  CheckCircle2,
  HelpCircle,
  KeyRound,
  Lock,
  PhoneOff,
  ShieldAlert,
  ShieldCheck,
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
import { StatusBadge } from './ui/StatusBadge.jsx';

const SAFETY_TIPS = [
  {
    icon: Lock,
    title: 'Never share OTPs or banking PINs',
    detail: 'Banks, police, and regulators never request one-time passcodes, UPI PINs, or remote access.',
  },
  {
    icon: KeyRound,
    title: 'Use your Family Safe-Word',
    detail: 'When an unexpected call claims an emergency, ask your private verification question first.',
  },
  {
    icon: PhoneOff,
    title: 'Verify via independent callback',
    detail: 'Hang up and dial your saved Trusted Contact or official institutional helpline directly.',
  },
];

export function OverviewPage({
  user,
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
        <div className="h-28 animate-pulse rounded-xl border border-[#1E2D45] bg-[#111C30]" />
        <LoadingSkeleton rows={4} />
      </div>
    );
  }

  if (error) {
    return (
      <ErrorState
        title="Service Connection Issue"
        message={error}
        onRetry={onRefresh}
      />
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
  const pct = (count) => (total > 0 ? `${Math.round((count / total) * 100)}% of scans` : 'No scans yet');

  const distributionData = [
    { name: 'Likely Genuine', value: stats.likely_genuine_count || 0, color: '#22C55E' },
    { name: 'Suspicious', value: stats.suspicious_count || 0, color: '#EF4444' },
    { name: 'Inconclusive', value: stats.inconclusive_count || 0, color: '#F59E0B' },
  ];

  const items = history?.items || [];
  const suspiciousItems = items.filter((item) => item.overall_assessment === 'suspicious').slice(0, 5);
  const recentItems = items.slice(0, 6);

  const activityByDayMap = new Map();
  items.forEach((item) => {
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

  const greetingName = user?.first_name || user?.username || 'there';

  return (
    <div className="space-y-6">
      {/* Welcome Banner */}
      <section className="rounded-xl border border-[#1E2D45] bg-[#111C30] p-5 sm:p-6 shadow-panel">
        <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
          <div className="space-y-1.5 max-w-2xl">
            <h2 className="text-lg sm:text-xl font-semibold tracking-tight text-slate-50">
              Welcome back, {greetingName}
            </h2>
            <p className="text-xs sm:text-sm leading-relaxed text-slate-400">
              Analyze suspicious call recordings and voice notes for synthetic speech artifacts,
              urgent scam phrasing, and caller risk signals — processed privately on your local server.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2.5 shrink-0">
            <button
              type="button"
              onClick={() => onNavigate('contacts')}
              className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3.5 py-2 text-xs font-medium text-slate-200 hover:bg-[#17243A] transition"
            >
              Manage Trusted Contacts
            </button>
            <button
              type="button"
              onClick={() => onNavigate('scanner')}
              className="inline-flex items-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition"
            >
              <AudioWaveform className="h-4 w-4" />
              Scan Audio Recording
              <ArrowRight className="h-3.5 w-3.5" />
            </button>
          </div>
        </div>
      </section>

      {/* KPI Summary Cards */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
        <StatCard
          title="Total Scans"
          value={total.toLocaleString()}
          subtitle={total > 0 ? 'Private to your account' : 'Ready for your first scan'}
          icon={Activity}
          iconBg="bg-[#3B82F6]/15 border-[#3B82F6]/30 text-[#38BDF8]"
        />
        <StatCard
          title="High Risk (Suspicious)"
          value={(stats.suspicious_count || 0).toLocaleString()}
          subtitle={pct(stats.suspicious_count || 0)}
          icon={ShieldAlert}
          iconBg="bg-[#EF4444]/15 border-[#EF4444]/30 text-[#EF4444]"
        />
        <StatCard
          title="Lower Risk (Genuine)"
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

      {/* Conditional Real Data Views vs Clean Onboarding Empty State */}
      {total === 0 ? (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
          <div className="lg:col-span-3">
            <DashboardCard
              title="Get Started With Audio Verification"
              subtitle="Check any WAV, MP3, or OGG voice note or call recording"
            >
              <EmptyState
                icon={AudioWaveform}
                title="No voice scans recorded yet"
                description="Upload an audio recording to inspect voice authenticity, speech transcription, flagged scam phrases, and a downloadable PDF report."
                action={
                  <button
                    type="button"
                    onClick={() => onNavigate('scanner')}
                    className="inline-flex items-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition"
                  >
                    <AudioWaveform className="h-3.5 w-3.5" />
                    Open Audio Scanner
                  </button>
                }
              />
            </DashboardCard>
          </div>

          <div className="lg:col-span-2">
            <DashboardCard
              title="Security Recommendations"
              subtitle="Best practices for handling unexpected urgent calls"
              action={<ShieldCheck className="h-4 w-4 text-[#22C55E]" />}
            >
              <div className="space-y-3">
                {SAFETY_TIPS.map((tip) => {
                  const Icon = tip.icon;
                  return (
                    <div
                      key={tip.title}
                      className="flex items-start gap-3 rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3"
                    >
                      <Icon className="h-4 w-4 shrink-0 text-[#38BDF8] mt-0.5" />
                      <div>
                        <p className="text-xs font-semibold text-slate-100">{tip.title}</p>
                        <p className="mt-0.5 text-[11px] leading-relaxed text-slate-400">
                          {tip.detail}
                        </p>
                      </div>
                    </div>
                  );
                })}
              </div>
            </DashboardCard>
          </div>
        </div>
      ) : (
        <>
          {/* Real Risk Distribution & Scan Activity */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <DashboardCard
              title="Risk Distribution"
              subtitle="Share of recordings by overall risk classification"
            >
              <div className="space-y-3">
                <div className="h-52 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <PieChart>
                      <Pie
                        data={distributionData}
                        dataKey="value"
                        nameKey="name"
                        innerRadius={52}
                        outerRadius={78}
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
                <div className="flex flex-wrap justify-center gap-4 text-xs">
                  {distributionData.map((d) => (
                    <span key={d.name} className="inline-flex items-center gap-1.5 text-slate-300">
                      <span className="h-2.5 w-2.5 rounded-full" style={{ backgroundColor: d.color }} />
                      {d.name}: <strong className="font-mono text-slate-100">{d.value}</strong>
                    </span>
                  ))}
                </div>
              </div>
            </DashboardCard>

            <DashboardCard
              title="Scan Activity Over Time"
              subtitle="Daily assessments recorded in your history"
            >
              <div className="h-60 w-full">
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
            </DashboardCard>
          </div>

          {/* Suspicious Highlights + Recent History + Safety Recommendations */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <DashboardCard
              className="lg:col-span-2"
              title="Recent Analyses"
              subtitle="Select any scan to review transcripts, flagged phrases, and timelines"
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
                      <p className="mt-0.5 text-[11px] text-slate-400">
                        {item.detected_format.toUpperCase()} • {item.duration_sec.toFixed(1)}s •{' '}
                        {new Date(item.created_at).toLocaleString()}
                      </p>
                    </div>
                    <StatusBadge verdict={item.overall_assessment} />
                  </button>
                ))}
              </div>
            </DashboardCard>

            <div className="space-y-6">
              <DashboardCard
                title="Recent High-Risk Alerts"
                subtitle="Latest suspicious recordings"
                action={<ShieldAlert className="h-4 w-4 text-[#EF4444]" />}
              >
                {suspiciousItems.length === 0 ? (
                  <p className="text-xs leading-relaxed text-slate-400">
                    No suspicious recordings flagged across your stored scan history.
                  </p>
                ) : (
                  <div className="space-y-2">
                    {suspiciousItems.map((item) => (
                      <button
                        key={item.analysis_id}
                        type="button"
                        onClick={() => onSelectAnalysis(item.analysis_id)}
                        className="flex w-full items-center justify-between gap-2 rounded-lg border border-[#EF4444]/30 bg-[#EF4444]/10 px-3 py-2 text-left text-xs hover:bg-[#EF4444]/15 transition"
                      >
                        <span className="truncate font-medium text-red-100">{item.filename}</span>
                        <span className="shrink-0 font-mono text-[11px] text-red-200">
                          {item.duration_sec.toFixed(1)}s
                        </span>
                      </button>
                    ))}
                  </div>
                )}
              </DashboardCard>

              <DashboardCard
                title="Safety Reminders"
                action={<ShieldCheck className="h-4 w-4 text-[#22C55E]" />}
              >
                <div className="space-y-2.5">
                  {SAFETY_TIPS.map((tip) => (
                    <div key={tip.title} className="text-xs">
                      <p className="font-semibold text-slate-200">{tip.title}</p>
                      <p className="mt-0.5 text-[11px] text-slate-400">{tip.detail}</p>
                    </div>
                  ))}
                </div>
              </DashboardCard>
            </div>
          </div>
        </>
      )}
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
