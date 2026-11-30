import React from 'react';
import { Cpu, Globe2, Sliders } from 'lucide-react';

export function ModelsPage({ modelsInfo, loading }) {
  if (loading && !modelsInfo) {
    return <div className="h-64 animate-pulse rounded-xl border border-slate-800 bg-[#0d1424]" />;
  }

  const detector = modelsInfo?.anti_spoofing_models?.[0];
  const asr = modelsInfo?.asr_models?.[0];
  const thresholds = modelsInfo?.risk_thresholds || {};

  return (
    <div className="space-y-6">
      {/* AASIST Model Card */}
      {detector && (
        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-4">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2.5">
              <Cpu className="h-5 w-5 text-cyan-400" />
              <div>
                <h2 className="text-base font-semibold text-slate-100">{detector.name}</h2>
                <p className="text-xs text-slate-400">{detector.architecture}</p>
              </div>
            </div>
            <span
              className={`rounded-full px-3 py-1 text-xs font-semibold ${
                detector.checkpoint_loaded
                  ? 'bg-emerald-500/15 text-emerald-300'
                  : 'bg-amber-500/15 text-amber-300'
              }`}
            >
              {detector.checkpoint_loaded ? 'Real Checkpoint Loaded' : 'Checkpoint Not Loaded'}
            </span>
          </div>

          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4 text-xs">
            <InfoTile label="Model Version" value={detector.version} />
            <InfoTile label="Parameters" value={detector.parameter_count?.toLocaleString() || '—'} />
            <InfoTile label="Sample Rate / Window" value={`${detector.expected_sample_rate} Hz / ${detector.expected_window_samples}`} />
            <InfoTile label="ONNX Export Ready" value={detector.onnx_export_ready ? 'Yes (Android Phase 2+)' : 'No'} />
          </div>

          <div className="rounded-lg border border-slate-800 bg-[#080d1a] p-3 text-xs text-slate-300">
            <strong className="text-cyan-300">Score Semantics:</strong> {detector.score_direction} Label map:{' '}
            <code className="font-mono text-slate-200">0 = spoof, 1 = bonafide</code>.
          </div>
        </div>
      )}

      {/* ASR Languages Card */}
      {asr && (
        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-4">
          <div className="flex items-center gap-2.5">
            <Globe2 className="h-5 w-5 text-cyan-400" />
            <div>
              <h2 className="text-base font-semibold text-slate-100">Multilingual ASR Adapter ({asr.backend})</h2>
              <p className="text-xs text-slate-400">
                Model size: {asr.model_size} • Device: {asr.device} ({asr.compute_type}) • Local-only: {String(asr.local_files_only)}
              </p>
            </div>
          </div>

          <div className="grid grid-cols-1 gap-3 md:grid-cols-2 lg:grid-cols-3">
            {Object.entries(asr.supported_languages || {}).map(([code, meta]) => (
              <div key={code} className="rounded-lg border border-slate-800 bg-[#080d1a] p-3 text-xs">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-slate-100">{meta.name}</span>
                  <span className="font-mono text-cyan-300">{code}</span>
                </div>
                <p className="mt-1 text-slate-400">{meta.notes}</p>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Configurable Thresholds & Evaluation Protocol */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-3">
          <div className="flex items-center gap-2">
            <Sliders className="h-4 w-4 text-cyan-400" />
            <h3 className="text-sm font-semibold text-slate-100">Active Validation Thresholds</h3>
          </div>
          <div className="grid grid-cols-2 gap-2.5 text-xs">
            {Object.entries(thresholds).map(([k, v]) => (
              <InfoTile key={k} label={k} value={String(v)} />
            ))}
          </div>
        </div>

        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-2 text-xs text-slate-300">
          <h3 className="text-sm font-semibold text-slate-100">Evaluation Protocol (Module 11)</h3>
          <p className="text-slate-400 leading-relaxed">
            VoiceClone Shield never fabricates benchmark metrics. Run{' '}
            <code className="font-mono text-cyan-300">ml/experiments/window_eval.py</code> locally against licensed
            ASVspoof 2019 LA, ASVspoof 2021 LA/DF, and a consent-based Indian language corpus to measure EER,
            precision, recall, F1, ROC-AUC, and FPR stratified by language, codec, noise, and duration.
          </p>
        </div>
      </div>
    </div>
  );
}

function InfoTile({ label, value }) {
  return (
    <div className="rounded-lg border border-slate-800 bg-[#080d1a] p-3">
      <p className="text-[11px] text-slate-400">{label}</p>
      <p className="mt-0.5 font-mono text-xs font-semibold text-slate-100">{value}</p>
    </div>
  );
}

