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
          title="Model Performance & Diagnostics"
          description="Live status of the AASIST anti-spoofing detector, offline ASR adapter, risk thresholds, and benchmark evaluation state."
        />
        <LoadingSkeleton rows={4} />
      </div>
    );
  }

  if (error && !modelsInfo) {
    return (
      <div className="space-y-6">
        <PageHeader
          title="Model Performance & Diagnostics"
          description="Live status of the AASIST anti-spoofing detector, offline ASR adapter, risk thresholds, and benchmark evaluation state."
        />
        <ErrorState title="Model Telemetry Unavailable" message={error} />
      </div>
    );
  }

  const detector = modelsInfo?.anti_spoofing_models?.[0];
  const asr = modelsInfo?.asr_models?.[0];
  const thresholds = modelsInfo?.risk_thresholds || {};

  return (
    <div className="space-y-6">
      <PageHeader
        title="Model Performance & Diagnostics"
        description="Verified model architecture, checkpoint availability, runtime latency, and transparent evaluation status."
      />

      {/* System Health & Latency Strip */}
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
        <DashboardCard>
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>System Health</span>
            <Activity className="h-4 w-4 text-[#22C55E]" />
          </div>
          <p className="mt-2 text-lg font-semibold text-slate-100">
            {health ? health.status.toUpperCase() : 'UNKNOWN'}
          </p>
          <p className="mt-1 font-mono text-[11px] text-slate-400">
            DB: {health?.database_connected ? `Connected (${health.database_dialect})` : 'Disconnected'}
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
              ? `Across ${health.total_analyses} completed analysis runs`
              : 'No completed scans recorded yet'}
          </p>
        </DashboardCard>

        <DashboardCard>
          <div className="flex items-center justify-between text-xs text-slate-400">
            <span>Checkpoint Status</span>
            <Cpu className="h-4 w-4 text-[#8B5CF6]" />
          </div>
          <p className="mt-2 text-lg font-semibold text-slate-100">
            {detector?.checkpoint_loaded ? 'Loaded (PyTorch)' : 'Unavailable'}
          </p>
          <p className="mt-1 font-mono text-[11px] text-slate-400">
            {detector?.demo_mode ? 'Demo mode active' : 'Real weights active'}
          </p>
        </DashboardCard>
      </div>

      {/* AASIST Model Card */}
      {detector && (
        <DashboardCard
          title={detector.name}
          subtitle={detector.architecture}
          action={
            <span
              className={`rounded-full border px-3 py-1 text-xs font-semibold ${
                detector.checkpoint_loaded
                  ? 'border-[#22C55E]/35 bg-[#22C55E]/15 text-[#4ADE80]'
                  : 'border-[#F59E0B]/35 bg-[#F59E0B]/15 text-[#FBBF24]'
              }`}
            >
              {detector.checkpoint_loaded ? 'Real Checkpoint Loaded' : 'Checkpoint Not Loaded'}
            </span>
          }
        >
          <div className="space-y-4">
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4 text-xs">
              <InfoTile label="Model Version" value={detector.version} />
              <InfoTile
                label="Parameters"
                value={detector.parameter_count?.toLocaleString() || '—'}
              />
              <InfoTile
                label="Sample Rate / Window"
                value={`${detector.expected_sample_rate} Hz / ${detector.expected_window_samples}`}
              />
              <InfoTile
                label="ONNX Export"
                value={detector.onnx_export_ready ? 'Supported' : 'Not supported'}
              />
            </div>

            <div className="rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3.5 text-xs text-slate-300">
              <strong className="text-[#38BDF8]">Score Semantics:</strong> {detector.score_direction}{' '}
              Label mapping: <code className="font-mono text-slate-100">0 = spoof, 1 = bonafide</code>.
              Outputs are raw logits, not fraud probabilities.
            </div>
          </div>
        </DashboardCard>
      )}

      {/* ASR Adapter Card */}
      {asr && (
        <DashboardCard
          title={`Multilingual ASR Adapter (${asr.backend})`}
          subtitle={`Model size: ${asr.model_size} • Device: ${asr.device} (${asr.compute_type}) • Local-only: ${String(
            asr.local_files_only,
          )}`}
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

      {/* Thresholds & Evaluation Metrics */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <DashboardCard
          title="Active Risk Engine Thresholds"
          subtitle="Validation-based configurable decision gates"
          action={<Sliders className="h-4 w-4 text-[#38BDF8]" />}
        >
          <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2 text-xs">
            {Object.entries(thresholds).map(([k, v]) => (
              <InfoTile key={k} label={k} value={String(v)} />
            ))}
          </div>
        </DashboardCard>

        <DashboardCard
          title="Offline Benchmark Evaluation Metrics"
          subtitle="Reported strictly from verified local dataset evaluations"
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
              Dataset benchmark metrics are not fabricated. Run{' '}
              <code className="font-mono text-[#38BDF8]">ml/experiments/window_eval.py</code> against
              licensed ASVspoof 2019 LA, ASVspoof 2021 LA/DF, or a consent-based Indian language
              corpus to record real metrics.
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
      <p className="text-[11px] text-slate-400">{label}</p>
      <p className="mt-0.5 font-mono text-xs font-semibold text-slate-100">{value}</p>
    </div>
  );
}
