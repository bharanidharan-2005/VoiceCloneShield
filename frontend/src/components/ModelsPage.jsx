import React from 'react';
import { Activity, Cpu, Globe2, Sliders, Timer } from 'lucide-react';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';

export function ModelsPage({ modelsInfo, health, loading, error }) {
  if (loading && !modelsInfo) {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Model Diagnostics"
          description="Live status of the voice anti-spoofing detector, speech recognition engine, active thresholds, and evaluation availability."
        />
        <LoadingSkeleton rows={4} />
      </div>
    );
  }

  if (error && !modelsInfo) {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Model Diagnostics"
          description="Live status of the voice anti-spoofing detector, speech recognition engine, active thresholds, and evaluation availability."
        />
        <ErrorState title="Model Diagnostics Unavailable" message={error} />
      </div>
    );
  }

  const detector = modelsInfo?.anti_spoofing_models?.[0];
  const asr = modelsInfo?.asr_models?.[0];
  const thresholds = modelsInfo?.risk_thresholds || {};

  return (
    <div className="space-y-6">
      <PageHeader
        title="Model Diagnostics"
        description="Operational model availability, language coverage, active risk thresholds, and verified evaluation status."
      />

      {/* Service & Model Status Strip */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <DashboardCard>
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Service Availability</span>
            <Activity className="h-4 w-4 text-[#22C55E]" />
          </div>
          <p className="mt-2 text-lg font-semibold text-slate-100 capitalize">
            {health ? health.status : 'Unavailable'}
          </p>
          <p className="mt-1 text-[11px] text-slate-400">
            Data Store: {health?.database_connected ? 'Connected' : 'Unavailable'}
          </p>
        </DashboardCard>

        <DashboardCard>
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Average Processing Latency</span>
            <Timer className="h-4 w-4 text-[#38BDF8]" />
          </div>
          <p className="mt-2 font-mono text-lg font-semibold text-slate-100">
            {health?.total_analyses > 0 ? `${Number(health.average_latency_ms).toFixed(1)} ms` : 'Not measured'}
          </p>
          <p className="mt-1 text-[11px] text-slate-400">
            {health?.total_analyses > 0
              ? `Measured across ${health.total_analyses} completed scans`
              : 'Run an audio scan to record latency'}
          </p>
        </DashboardCard>

        <DashboardCard>
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Voice Detector Status</span>
            <Cpu className="h-4 w-4 text-[#8B5CF6]" />
          </div>
          <p className="mt-2 text-lg font-semibold text-slate-100">
            {detector?.checkpoint_loaded ? 'Ready' : 'Unavailable'}
          </p>
          <p className="mt-1 text-[11px] text-slate-400">
            {detector?.demo_mode ? 'Fallback preview scoring active' : 'Pretrained weights loaded'}
          </p>
        </DashboardCard>
      </div>

      {/* Anti-Spoofing Detector Card */}
      {detector && (
        <DashboardCard
          title={detector.name}
          subtitle={`${detector.architecture} • Anti-Spoofing Acoustic Detector`}
          action={
            <span
              className={`rounded-full border px-3 py-1 text-xs font-semibold ${
                detector.checkpoint_loaded
                  ? 'border-[#22C55E]/35 bg-[#22C55E]/15 text-[#4ADE80]'
                  : 'border-[#F59E0B]/35 bg-[#F59E0B]/15 text-[#FBBF24]'
              }`}
            >
              {detector.checkpoint_loaded ? 'Model Active' : 'Model Offline'}
            </span>
          }
        >
          <div className="space-y-4">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4 text-xs">
              <InfoTile label="Model Identifier" value={detector.version} />
              <InfoTile
                label="Parameters"
                value={detector.parameter_count?.toLocaleString() || '—'}
              />
              <InfoTile
                label="Input Rate / Window"
                value={`${detector.expected_sample_rate} Hz / ${detector.expected_window_samples} samples`}
              />
              <InfoTile
                label="Portable Export"
                value={detector.onnx_export_ready ? 'Supported' : 'Unavailable'}
              />
            </div>

            <div className="rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3.5 text-xs text-slate-300 leading-relaxed">
              <strong className="text-[#38BDF8]">Score Interpretation:</strong> {detector.score_direction}{' '}
              Raw model scores reflect acoustic pattern separation and are not fraud probabilities.
            </div>
          </div>
        </DashboardCard>
      )}

      {/* Speech Recognition Coverage */}
      {asr && (
        <DashboardCard
          title="Multilingual Speech Recognition"
          subtitle={`Engine: ${asr.backend} • Model tier: ${asr.model_size} • Local offline mode: ${
            asr.local_files_only ? 'Strict' : 'Cache when available'
          }`}
          action={<Globe2 className="h-4 w-4 text-[#38BDF8]" />}
        >
          <div className="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-3">
            {Object.entries(asr.supported_languages || {}).map(([code, meta]) => (
              <div
                key={code}
                className="rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3.5 text-xs"
              >
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-slate-100">{meta.name}</span>
                  <span className="rounded bg-[#17243A] px-1.5 py-0.5 font-mono text-[11px] text-[#38BDF8]">
                    {code}
                  </span>
                </div>
                <p className="mt-1.5 text-slate-400 leading-relaxed">{meta.notes}</p>
              </div>
            ))}
          </div>
        </DashboardCard>
      )}

      {/* Thresholds & Evaluation Status */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <DashboardCard
          title="Configured Risk Decision Thresholds"
          subtitle="Active scoring boundaries used during audio assessment"
          action={<Sliders className="h-4 w-4 text-[#38BDF8]" />}
        >
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2 text-xs">
            {Object.entries(thresholds).map(([k, v]) => (
              <InfoTile key={k} label={k.replace(/_/g, ' ')} value={String(v)} />
            ))}
          </div>
        </DashboardCard>

        <DashboardCard
          title="Benchmark Evaluation Status"
          subtitle="Metrics are displayed only from verified benchmark runs"
        >
          <div className="space-y-3">
            <div className="grid grid-cols-2 gap-2.5 sm:grid-cols-3 text-xs">
              <InfoTile label="EER" value="Not evaluated" />
              <InfoTile label="Precision (Spoof)" value="Not evaluated" />
              <InfoTile label="Recall (Spoof)" value="Not evaluated" />
              <InfoTile label="F1 Score" value="Not evaluated" />
              <InfoTile label="ROC-AUC" value="Not evaluated" />
              <InfoTile label="False Positive Rate" value="Not evaluated" />
            </div>
            <p className="text-xs leading-relaxed text-slate-400">
              No local dataset evaluation report has been recorded yet. VoiceClone Shield never
              displays estimated or placeholder accuracy metrics.
            </p>
          </div>
        </DashboardCard>
      </div>
    </div>
  );
}

function InfoTile({ label, value }) {
  return (
    <div className="rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3">
      <p className="text-[11px] capitalize text-slate-400">{label}</p>
      <p className="mt-0.5 font-mono text-xs font-semibold text-slate-100">{value}</p>
    </div>
  );
}
