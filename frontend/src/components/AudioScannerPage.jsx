import React, { useEffect, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Download,
  FileAudio,
  Info,
  Loader2,
  MessageSquareWarning,
  ShieldAlert,
  Sparkles,
  UploadCloud,
} from 'lucide-react';
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ReferenceLine,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { analyzeAudio, downloadReportPdf } from '../api/client.js';
import { VerdictBadge, getAssessmentTheme } from './StatusBadges.jsx';
import { WaveformPlayer } from './WaveformPlayer.jsx';

export function AudioScannerPage({ initialAnalysis, onAnalysisCompleted }) {
  const [selectedFile, setSelectedFile] = useState(null);
  const [objectUrl, setObjectUrl] = useState(null);
  const [dragActive, setDragActive] = useState(false);

  const [languageHint, setLanguageHint] = useState('');
  const [transcriptOverride, setTranscriptOverride] = useState('');
  const [callerContext, setCallerContext] = useState({
    unknown_caller: false,
    claims_authority: false,
    asks_for_money_or_credentials: false,
    known_contact: false,
    callback_verified: false,
  });
  const [retainAudio, setRetainAudio] = useState(false);
  const [retentionConsent, setRetentionConsent] = useState(false);

  const [statusStep, setStatusStep] = useState('idle');
  const [errorMsg, setErrorMsg] = useState('');
  const [analysis, setAnalysis] = useState(initialAnalysis || null);

  useEffect(() => {
    if (initialAnalysis) {
      setAnalysis(initialAnalysis);
    }
  }, [initialAnalysis]);

  useEffect(() => {
    return () => {
      if (objectUrl) URL.revokeObjectURL(objectUrl);
    };
  }, [objectUrl]);

  const handleFilePick = (file) => {
    if (!file) return;
    setErrorMsg('');
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    setSelectedFile(file);
    setObjectUrl(URL.createObjectURL(file));
  };

  const handleDrop = (e) => {
    e.preventDefault();
    setDragActive(false);
    const f = e.dataTransfer?.files?.[0];
    if (f) handleFilePick(f);
  };

  const handleAnalyze = async (e) => {
    e.preventDefault();
    if (!selectedFile) {
      setErrorMsg('Please select a WAV, MP3, or OGG audio file first.');
      return;
    }
    if (retainAudio && !retentionConsent) {
      setErrorMsg('Explicit retention consent must be checked before enabling optional audio retention.');
      return;
    }

    setErrorMsg('');
    setStatusStep('analyzing');
    try {
      const result = await analyzeAudio({
        file: selectedFile,
        callerContext,
        languageHint: languageHint || null,
        transcriptOverride,
        retainAudio,
        retentionConsent,
      });
      setAnalysis(result);
      setStatusStep('done');
      if (onAnalysisCompleted) onAnalysisCompleted(result);
    } catch (err) {
      setStatusStep('error');
      setErrorMsg(err.message || 'Audio analysis failed.');
    }
  };

  const theme = analysis ? getAssessmentTheme(analysis.risk_assessment.overall_assessment) : null;

  return (
    <div className="space-y-6">
      {/* Upload & Options Card */}
      <form onSubmit={handleAnalyze} className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-5">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <h2 className="text-base font-semibold text-slate-100">Audio Authenticity & Scam Context Scanner</h2>
            <p className="text-xs text-slate-400">
              Supports WAV, MP3, OGG (1s–300s, max 25 MB). Verified by magic-byte inspection; temporary audio deleted after scan.
            </p>
          </div>
          {statusStep === 'analyzing' && (
            <span className="inline-flex items-center gap-2 rounded-full bg-cyan-500/15 px-3 py-1 text-xs font-medium text-cyan-300">
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
              Running preprocessing, AASIST & scam intent...
            </span>
          )}
        </div>

        {/* Drag and Drop Area */}
        <div
          onDragOver={(e) => {
            e.preventDefault();
            setDragActive(true);
          }}
          onDragLeave={() => setDragActive(false)}
          onDrop={handleDrop}
          className={`flex flex-col items-center justify-center rounded-xl border-2 border-dashed p-6 transition ${
            dragActive
              ? 'border-cyan-400 bg-cyan-950/20'
              : 'border-slate-700 bg-[#080d1a] hover:border-slate-600'
          }`}
        >
          <UploadCloud className="h-8 w-8 text-cyan-400" />
          <p className="mt-2 text-sm font-medium text-slate-200">
            Drag & drop an audio file here, or{' '}
            <label className="cursor-pointer text-cyan-400 underline hover:text-cyan-300">
              browse
              <input
                type="file"
                accept=".wav,.mp3,.ogg,audio/wav,audio/mpeg,audio/ogg"
                className="hidden"
                onChange={(e) => handleFilePick(e.target.files?.[0])}
              />
            </label>
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {selectedFile
              ? `Selected: ${selectedFile.name} (${(selectedFile.size / 1024).toFixed(1)} KB)`
              : 'No file selected yet'}
          </p>
        </div>

        {(selectedFile || analysis) && (
          <WaveformPlayer
            file={selectedFile}
            objectUrl={objectUrl}
            serverPeaks={analysis?.waveform_peaks}
            durationSec={analysis?.audio_quality?.duration_sec}
          />
        )}

        {/* Caller Context & ASR Controls */}
        <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
          <div className="rounded-xl border border-slate-800 bg-[#080d1a] p-4 space-y-3">
            <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
              Signal D: Optional Caller Context
            </h3>
            <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 text-xs text-slate-300">
              {[
                ['unknown_caller', 'Unknown / unverified number'],
                ['claims_authority', 'Claims police / bank / RBI'],
                ['asks_for_money_or_credentials', 'Asks for money, OTP, or PIN'],
                ['known_contact', 'Known contact'],
                ['callback_verified', 'Callback independently verified'],
              ].map(([key, label]) => (
                <label key={key} className="flex items-center gap-2 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={Boolean(callerContext[key])}
                    onChange={(e) =>
                      setCallerContext((prev) => ({ ...prev, [key]: e.target.checked }))
                    }
                    className="rounded border-slate-600 bg-slate-900 text-cyan-500 focus:ring-cyan-500"
                  />
                  <span>{label}</span>
                </label>
              ))}
            </div>
          </div>

          <div className="rounded-xl border border-slate-800 bg-[#080d1a] p-4 space-y-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                Speech Language & Privacy Options
              </h3>
              <select
                value={languageHint}
                onChange={(e) => setLanguageHint(e.target.value)}
                className="rounded-lg border border-slate-700 bg-slate-900 px-2.5 py-1 text-xs text-slate-200"
                aria-label="Language Hint"
              >
                <option value="">Auto-detect language</option>
                <option value="en">Indian English (en)</option>
                <option value="hi">Hindi / Hinglish (hi)</option>
                <option value="ta">Tamil / Tanglish (ta)</option>
                <option value="te">Telugu (te)</option>
                <option value="ml">Malayalam (ml)</option>
              </select>
            </div>

            <textarea
              rows={2}
              value={transcriptOverride}
              onChange={(e) => setTranscriptOverride(e.target.value)}
              placeholder="Optional transcript override (e.g., if offline Whisper weights aren't cached yet, paste Tanglish/Hinglish text to test scam context)..."
              className="w-full rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-200 placeholder:text-slate-500 focus:border-cyan-500 focus:outline-none"
            />

            <div className="flex flex-wrap items-center gap-4 text-xs text-slate-400">
              <label className="flex items-center gap-2 cursor-pointer">
                <input
                  type="checkbox"
                  checked={retainAudio}
                  onChange={(e) => {
                    setRetainAudio(e.target.checked);
                    if (!e.target.checked) setRetentionConsent(false);
                  }}
                  className="rounded border-slate-600 bg-slate-900 text-cyan-500"
                />
                <span>Request optional audio retention</span>
              </label>
              {retainAudio && (
                <label className="flex items-center gap-2 text-amber-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={retentionConsent}
                    onChange={(e) => setRetentionConsent(e.target.checked)}
                    className="rounded border-amber-500 bg-slate-900 text-amber-500"
                  />
                  <span>I explicitly consent to storing this clip</span>
                </label>
              )}
            </div>
          </div>
        </div>

        {errorMsg && (
          <div className="flex items-start gap-2 rounded-lg border border-rose-500/40 bg-rose-950/40 p-3 text-xs text-rose-200">
            <AlertCircle className="h-4 w-4 shrink-0 text-rose-400 mt-0.5" />
            <span>{errorMsg}</span>
          </div>
        )}

        <div className="flex items-center justify-end gap-3">
          <button
            type="submit"
            disabled={!selectedFile || statusStep === 'analyzing'}
            className="inline-flex items-center gap-2 rounded-lg bg-cyan-500 px-5 py-2.5 text-sm font-semibold text-slate-950 transition hover:bg-cyan-400 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {statusStep === 'analyzing' ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : (
              <Sparkles className="h-4 w-4" />
            )}
            {statusStep === 'analyzing' ? 'Analyzing Audio...' : 'Run Forensic Analysis'}
          </button>
        </div>
      </form>

      {/* Full Analysis Result */}
      {analysis && (
        <div className="space-y-6">
          {/* Top Verdict Banner */}
          <div className={`rounded-xl border p-5 ${theme.banner}`}>
            <div className="flex flex-wrap items-start justify-between gap-4">
              <div className="space-y-1.5">
                <div className="flex flex-wrap items-center gap-2.5">
                  <VerdictBadge verdict={analysis.risk_assessment.overall_assessment} />
                  <span className="rounded-full border border-slate-700 bg-slate-900/70 px-2.5 py-0.5 font-mono text-[11px] text-slate-300">
                    Reliability: {analysis.risk_assessment.reliability_status.toUpperCase()}
                  </span>
                  {analysis.deepfake_assessment.demo_mode && (
                    <span className="rounded-full border border-amber-500/40 bg-amber-500/20 px-2.5 py-0.5 text-[11px] font-semibold text-amber-200">
                      DEMO MODE ACTIVE
                    </span>
                  )}
                </div>
                <h3 className="text-base font-semibold text-white">{analysis.filename}</h3>
                <p className="text-sm leading-relaxed text-slate-200">
                  {analysis.risk_assessment.explainable_summary}
                </p>
              </div>

              <button
                type="button"
                onClick={() => downloadReportPdf(analysis.analysis_id)}
                className="inline-flex items-center gap-2 rounded-lg border border-slate-600 bg-slate-900/90 px-4 py-2 text-xs font-semibold text-slate-100 hover:bg-slate-800"
              >
                <Download className="h-4 w-4 text-cyan-400" />
                Download PDF Report
              </button>
            </div>

            <div className="mt-4 flex flex-wrap gap-4 border-t border-white/10 pt-3 font-mono text-[11px] text-slate-300">
              <span>ID: {analysis.analysis_id.slice(0, 8)}</span>
              <span>Latency: {analysis.processing_latency_ms.toFixed(1)} ms</span>
              <span>Audio Retained: {analysis.audio_retained ? 'Yes (Consented)' : 'No (Purged)'}</span>
              <span>SHA-256: {analysis.report_hash.slice(0, 16)}…</span>
            </div>
          </div>

          {/* 4 Independent Signal Contributions */}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {analysis.risk_assessment.signal_contributions.map((sig) => (
              <div key={sig.signal_id} className="rounded-xl border border-slate-800 bg-[#0d1424] p-4">
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold uppercase tracking-wider text-slate-300">
                    {sig.label}
                  </span>
                  <span
                    className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${
                      sig.direction === 'risk_increasing'
                        ? 'bg-rose-500/15 text-rose-300'
                        : sig.direction === 'reassuring'
                          ? 'bg-emerald-500/15 text-emerald-300'
                          : sig.direction === 'uncertain'
                            ? 'bg-amber-500/15 text-amber-300'
                            : 'bg-slate-700/60 text-slate-300'
                    }`}
                  >
                    {sig.status}
                  </span>
                </div>
                <p className="mt-2 text-xs leading-relaxed text-slate-300">{sig.summary}</p>
              </div>
            ))}
          </div>

          {/* Deepfake Segment Timeline + Quality Indicators */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
            <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 lg:col-span-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div>
                  <h3 className="text-sm font-semibold text-slate-100">
                    AASIST Segment-by-Segment Timeline
                  </h3>
                  <p className="text-xs text-slate-400">
                    Raw logit margin (bonafide − spoof). Positive favors bona fide; negative indicates spoof artifacts. NOT a probability of fraud.
                  </p>
                </div>
                <VerdictBadge verdict={analysis.deepfake_assessment.verdict} />
              </div>

              <div className="mt-4 grid grid-cols-3 gap-3 text-center">
                <div className="rounded-lg bg-[#080d1a] p-2.5 border border-slate-800">
                  <p className="text-[11px] text-slate-400">Bona Fide Logit</p>
                  <p className="font-mono text-sm font-semibold text-slate-100">
                    {analysis.deepfake_assessment.aggregate_bonafide_logit.toFixed(3)}
                  </p>
                </div>
                <div className="rounded-lg bg-[#080d1a] p-2.5 border border-slate-800">
                  <p className="text-[11px] text-slate-400">Spoof Logit</p>
                  <p className="font-mono text-sm font-semibold text-slate-100">
                    {analysis.deepfake_assessment.aggregate_spoof_logit.toFixed(3)}
                  </p>
                </div>
                <div className="rounded-lg bg-[#080d1a] p-2.5 border border-slate-800">
                  <p className="text-[11px] text-slate-400">Worst Segment Margin</p>
                  <p className="font-mono text-sm font-semibold text-cyan-300">
                    {analysis.deepfake_assessment.min_segment_logit_margin.toFixed(3)}
                  </p>
                </div>
              </div>

              <div className="mt-4 h-52 w-full">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart
                    data={analysis.deepfake_assessment.segments.map((s) => ({
                      window: `${s.start_sec.toFixed(1)}–${s.end_sec.toFixed(1)}s`,
                      margin: s.logit_margin,
                      verdict: s.verdict,
                    }))}
                  >
                    <CartesianGrid strokeDasharray="3 3" stroke="#1e293b" />
                    <XAxis dataKey="window" stroke="#94a3b8" fontSize={11} />
                    <YAxis stroke="#94a3b8" fontSize={11} />
                    <ReferenceLine y={0} stroke="#64748b" strokeDasharray="4 4" />
                    <Tooltip
                      contentStyle={{
                        backgroundColor: '#0f172a',
                        borderColor: '#334155',
                        borderRadius: '8px',
                        fontSize: '12px',
                      }}
                    />
                    <Bar dataKey="margin" name="Logit Margin" radius={[4, 4, 0, 0]}>
                      {analysis.deepfake_assessment.segments.map((seg) => (
                        <Cell
                          key={seg.segment_index}
                          fill={
                            seg.verdict === 'bona_fide'
                              ? '#10b981'
                              : seg.verdict === 'spoof_suspicious'
                                ? '#f43f5e'
                                : '#f59e0b'
                          }
                        />
                      ))}
                    </Bar>
                  </BarChart>
                </ResponsiveContainer>
              </div>
            </div>

            <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 lg:col-span-2 space-y-4">
              <div className="flex items-center gap-2">
                <FileAudio className="h-4 w-4 text-cyan-400" />
                <h3 className="text-sm font-semibold text-slate-100">Audio Quality & Preprocessing</h3>
              </div>

              <div className="grid grid-cols-2 gap-2.5 text-xs">
                <MetricBox label="Original Sample Rate" value={`${analysis.audio_quality.sample_rate_original} Hz`} />
                <MetricBox label="Estimated SNR" value={`${analysis.audio_quality.estimated_snr_db.toFixed(1)} dB`} />
                <MetricBox label="RMS Level" value={`${analysis.audio_quality.rms_dbfs.toFixed(1)} dBFS`} />
                <MetricBox label="Active Speech" value={`${analysis.audio_quality.active_speech_sec.toFixed(2)}s`} />
                <MetricBox label="Silence Ratio" value={`${(analysis.audio_quality.silence_ratio * 100).toFixed(1)}%`} />
                <MetricBox label="Clipping Ratio" value={`${(analysis.audio_quality.clipping_ratio * 100).toFixed(2)}%`} />
              </div>

              {analysis.audio_quality.quality_warnings.length > 0 && (
                <div className="rounded-lg border border-amber-500/30 bg-amber-950/30 p-3 text-xs text-amber-200 space-y-1">
                  {analysis.audio_quality.quality_warnings.map((w, i) => (
                    <p key={i}>• {w}</p>
                  ))}
                </div>
              )}

              <div>
                <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  Logged Preprocessing Steps
                </p>
                <ul className="mt-1.5 space-y-1 font-mono text-[11px] text-slate-400">
                  {analysis.preprocessing_steps.map((st, idx) => (
                    <li key={idx}>• {st}</li>
                  ))}
                </ul>
              </div>
            </div>
          </div>

          {/* Transcript & Scam Intent */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <h3 className="text-sm font-semibold text-slate-100">Multilingual Speech Transcript</h3>
                <span className="rounded-full border border-slate-700 bg-slate-900 px-2.5 py-0.5 text-[11px] text-slate-300">
                  {analysis.speech_transcription.language_name || 'Unknown'} •{' '}
                  {analysis.speech_transcription.status} ({analysis.speech_transcription.confidence_level})
                </span>
              </div>

              <div className="rounded-lg border border-slate-800 bg-[#080d1a] p-3 text-sm leading-relaxed text-slate-200">
                {analysis.speech_transcription.transcript || (
                  <span className="text-slate-500 italic">
                    No transcript available ({analysis.speech_transcription.status}).
                  </span>
                )}
              </div>

              {analysis.speech_transcription.warnings.length > 0 && (
                <div className="rounded-lg border border-amber-500/30 bg-amber-950/30 p-3 text-xs text-amber-200 space-y-1">
                  {analysis.speech_transcription.warnings.map((w, idx) => (
                    <p key={idx}>• {w}</p>
                  ))}
                </div>
              )}
            </div>

            <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2">
                  <MessageSquareWarning className="h-4 w-4 text-cyan-400" />
                  <h3 className="text-sm font-semibold text-slate-100">Flagged Scam Context & Phrases</h3>
                </div>
                <span className="font-mono text-xs text-slate-300">
                  Intent Score: {analysis.scam_intent.intent_score.toFixed(2)}
                </span>
              </div>

              <p className="text-xs text-slate-300">{analysis.scam_intent.explanation}</p>

              {analysis.scam_intent.flagged_phrases.length > 0 ? (
                <div className="space-y-2">
                  {analysis.scam_intent.flagged_phrases.map((fp, idx) => (
                    <div
                      key={idx}
                      className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-rose-500/30 bg-rose-950/20 px-3 py-2 text-xs"
                    >
                      <div>
                        <span className="font-semibold text-rose-300">{fp.category_label}:</span>{' '}
                        <span className="text-slate-100">“{fp.matched_text}”</span>
                      </div>
                      {fp.start_sec != null && fp.end_sec != null && (
                        <span className="font-mono text-[11px] text-slate-400">
                          {fp.start_sec.toFixed(1)}s–{fp.end_sec.toFixed(1)}s
                        </span>
                      )}
                    </div>
                  ))}
                </div>
              ) : (
                <div className="rounded-lg border border-slate-800 bg-[#080d1a] p-3 text-xs text-slate-400">
                  No multi-factor scam coercion phrases matched.
                </div>
              )}
            </div>
          </div>

          {/* Recommendations & Limitations */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-2">
              <div className="flex items-center gap-2 text-sm font-semibold text-slate-100">
                <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                <span>Recommended Safety Actions</span>
              </div>
              <ul className="space-y-1.5 text-xs leading-relaxed text-slate-300">
                {analysis.risk_assessment.safety_recommendations.map((rec, idx) => (
                  <li key={idx} className="flex items-start gap-2">
                    <span className="text-cyan-400">•</span>
                    <span>{rec}</span>
                  </li>
                ))}
              </ul>
            </div>

            <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-2">
              <div className="flex items-center gap-2 text-sm font-semibold text-slate-100">
                <Info className="h-4 w-4 text-amber-400" />
                <span>AI Detection Limitations & Legal Notice</span>
              </div>
              <p className="text-xs leading-relaxed text-slate-400">
                {analysis.risk_assessment.limitations_notice}
              </p>
              <p className="font-mono text-[11px] text-slate-500">
                SHA-256 Integrity Digest (tamper-evident check only): {analysis.report_hash}
              </p>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function MetricBox({ label, value }) {
  return (
    <div className="rounded-lg border border-slate-800 bg-[#080d1a] px-3 py-2">
      <p className="text-[11px] text-slate-400">{label}</p>
      <p className="font-mono text-xs font-semibold text-slate-100">{value}</p>
    </div>
  );
}

