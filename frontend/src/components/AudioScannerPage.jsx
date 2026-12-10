import React, { useEffect, useMemo, useState } from 'react';
import {
  AlertCircle,
  CheckCircle2,
  Download,
  FileAudio,
  Info,
  Loader2,
  MessageSquareWarning,
  ShieldCheck,
  Sparkles,
} from 'lucide-react';
import { analyzeAudioWithProgress, downloadReportPdf } from '../api/client.js';
import { AnalysisTimeline } from './audio/AnalysisTimeline.jsx';
import { AudioPlayer } from './audio/AudioPlayer.jsx';
import { AudioUpload } from './audio/AudioUpload.jsx';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { CybercrimeShortcuts } from './ui/CybercrimeShortcuts.jsx';
import { PageHeader } from './ui/PageHeader.jsx';
import { RiskIndicator } from './ui/RiskIndicator.jsx';
import { StatusBadge } from './ui/StatusBadge.jsx';

function HighlightedTranscript({ transcript, flaggedPhrases = [] }) {
  const parts = useMemo(() => {
    if (!transcript) return [];
    const terms = Array.from(
      new Set(flaggedPhrases.map((fp) => fp.matched_text).filter(Boolean)),
    ).sort((a, b) => b.length - a.length);

    if (terms.length === 0) return [{ text: transcript, highlighted: false }];

    const escaped = terms.map((t) => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'));
    const regex = new RegExp(`(${escaped.join('|')})`, 'gi');
    return transcript.split(regex).filter(Boolean).map((chunk) => ({
      text: chunk,
      highlighted: terms.some((t) => t.toLowerCase() === chunk.toLowerCase()),
    }));
  }, [transcript, flaggedPhrases]);

  if (!transcript) return null;

  return (
    <span>
      {parts.map((part, idx) =>
        part.highlighted ? (
          <mark
            key={idx}
            className="rounded bg-[#EF4444]/25 px-1 py-0.5 text-red-200 border border-[#EF4444]/40"
          >
            {part.text}
          </mark>
        ) : (
          <React.Fragment key={idx}>{part.text}</React.Fragment>
        ),
      )}
    </span>
  );
}

export function AudioScannerPage({ initialAnalysis, onAnalysisCompleted, onNotify }) {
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
  const [uploadProgress, setUploadProgress] = useState(0);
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

  const handleClearFile = () => {
    if (objectUrl) URL.revokeObjectURL(objectUrl);
    setSelectedFile(null);
    setObjectUrl(null);
    setErrorMsg('');
    setUploadProgress(0);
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
    setUploadProgress(0);
    setStatusStep('analyzing');
    try {
      const result = await analyzeAudioWithProgress({
        file: selectedFile,
        callerContext,
        languageHint: languageHint || null,
        transcriptOverride,
        retainAudio,
        retentionConsent,
        onUploadProgress: setUploadProgress,
      });
      setAnalysis(result);
      setStatusStep('done');
      if (onAnalysisCompleted) onAnalysisCompleted(result);
    } catch (err) {
      setStatusStep('error');
      setErrorMsg(err.message || 'Audio analysis failed.');
      if (onNotify) onNotify(err.message || 'Audio analysis failed.', 'error');
    }
  };

  const handleDownloadPdf = async () => {
    if (!analysis) return;
    try {
      await downloadReportPdf(analysis.analysis_id);
      if (onNotify) onNotify('PDF report download started.', 'success');
    } catch (err) {
      if (onNotify) onNotify(err.message || 'PDF download failed.', 'error');
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Audio Authenticity & Scam Context Scanner"
        description="Upload a recording for AASIST anti-spoofing inference, multilingual speech transcription, scam-intent detection, and explainable risk scoring."
      />

      {/* Upload & Analysis Options */}
      <form onSubmit={handleAnalyze} className="space-y-5">
        <DashboardCard
          title="1. Audio Ingestion & Signal Configuration"
          subtitle="Magic-byte container validation • 16 kHz mono preprocessing • Privacy-first automatic cleanup"
        >
          <div className="space-y-5">
            <AudioUpload
              selectedFile={selectedFile}
              dragActive={dragActive}
              setDragActive={setDragActive}
              onFileSelect={handleFilePick}
              onClearFile={handleClearFile}
              disabled={statusStep === 'analyzing'}
              uploadProgress={uploadProgress}
              analyzing={statusStep === 'analyzing'}
            />

            {(selectedFile || analysis) && (
              <AudioPlayer
                file={selectedFile}
                objectUrl={objectUrl}
                serverPeaks={analysis?.waveform_peaks}
                durationSec={analysis?.audio_quality?.duration_sec}
              />
            )}

            <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
              <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 space-y-3">
                <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                  Signal D: Optional Caller Context
                </h4>
                <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-2 text-xs text-slate-300">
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
                        className="rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6] focus:ring-[#3B82F6]"
                      />
                      <span>{label}</span>
                    </label>
                  ))}
                </div>
              </div>

              <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                    Speech Language & Retention Consent
                  </h4>
                  <select
                    value={languageHint}
                    onChange={(e) => setLanguageHint(e.target.value)}
                    className="rounded-lg border border-[#1E2D45] bg-[#111C30] px-2.5 py-1.5 text-xs text-slate-200 focus:border-[#3B82F6] focus:outline-none"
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
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-200 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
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
                      className="rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6]"
                    />
                    <span>Request optional audio retention</span>
                  </label>
                  {retainAudio && (
                    <label className="flex items-center gap-2 text-[#FBBF24] cursor-pointer">
                      <input
                        type="checkbox"
                        checked={retentionConsent}
                        onChange={(e) => setRetentionConsent(e.target.checked)}
                        className="rounded border-[#F59E0B] bg-[#080D19] text-[#F59E0B]"
                      />
                      <span>I explicitly consent to storing this clip</span>
                    </label>
                  )}
                </div>
              </div>
            </div>

            {errorMsg && (
              <div className="flex items-start gap-2.5 rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 p-3.5 text-xs text-red-200">
                <AlertCircle className="h-4 w-4 shrink-0 text-[#EF4444] mt-0.5" />
                <span>{errorMsg}</span>
              </div>
            )}

            <div className="flex flex-wrap items-center justify-between gap-3 pt-1">
              <p className="text-[11px] text-slate-400">
                Scores are diagnostic indicators only — never legal proof of fraud.
              </p>
              <button
                type="submit"
                disabled={!selectedFile || statusStep === 'analyzing'}
                className="inline-flex items-center gap-2 rounded-lg bg-[#3B82F6] px-5 py-2.5 text-sm font-semibold text-white transition hover:bg-blue-500 disabled:cursor-not-allowed disabled:opacity-50"
              >
                {statusStep === 'analyzing' ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Sparkles className="h-4 w-4" />
                )}
                {statusStep === 'analyzing' ? 'Analyzing Audio...' : 'Run Forensic Analysis'}
              </button>
            </div>
          </div>
        </DashboardCard>
      </form>

      {/* Results Section */}
      {analysis && (
        <div className="space-y-6">
          {/* E. Risk Summary Banner */}
          <div className="space-y-4">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-semibold text-slate-50">{analysis.filename}</h3>
                <p className="font-mono text-[11px] text-slate-400">
                  ID: {analysis.analysis_id} • Format: {analysis.detected_format.toUpperCase()} •
                  Latency: {analysis.processing_latency_ms.toFixed(1)} ms • Retained:{' '}
                  {analysis.audio_retained ? 'Yes (Consented)' : 'No (Purged)'}
                </p>
              </div>
              <button
                type="button"
                onClick={handleDownloadPdf}
                className="inline-flex items-center gap-2 rounded-lg border border-[#1E2D45] bg-[#17243A] px-4 py-2 text-xs font-semibold text-slate-100 hover:bg-[#1E2D45] transition"
              >
                <Download className="h-4 w-4 text-[#38BDF8]" />
                Download PDF Report
              </button>
            </div>

            <RiskIndicator
              assessment={analysis.risk_assessment.overall_assessment}
              reliabilityStatus={analysis.risk_assessment.reliability_status}
              demoMode={analysis.deepfake_assessment.demo_mode}
              summary={analysis.risk_assessment.explainable_summary}
              indicators={analysis.risk_assessment.indicators}
            />
          </div>

          {/* 4 Independent Signal Contributions */}
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {analysis.risk_assessment.signal_contributions.map((sig) => (
              <div
                key={sig.signal_id}
                className="rounded-xl border border-[#1E2D45] bg-[#111C30] p-4 shadow-panel"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold uppercase tracking-wider text-slate-300">
                    {sig.label}
                  </span>
                  <span
                    className={`rounded-full px-2.5 py-0.5 text-[11px] font-medium ${
                      sig.direction === 'risk_increasing'
                        ? 'bg-[#EF4444]/15 text-[#F87171]'
                        : sig.direction === 'reassuring'
                          ? 'bg-[#22C55E]/15 text-[#4ADE80]'
                          : sig.direction === 'uncertain'
                            ? 'bg-[#F59E0B]/15 text-[#FBBF24]'
                            : 'bg-[#17243A] text-slate-300'
                    }`}
                  >
                    {sig.status}
                  </span>
                </div>
                <p className="mt-2 text-xs leading-relaxed text-slate-300">{sig.summary}</p>
              </div>
            ))}
          </div>

          {/* A. Voice Authenticity + D. Segment Timeline & Audio Quality */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
            <DashboardCard
              className="lg:col-span-3"
              title="A. Voice Authenticity & D. Segment Timeline"
              subtitle={`Model: ${analysis.deepfake_assessment.model_version} • Raw logit margin (bonafide − spoof), NOT a fraud probability`}
              action={<StatusBadge verdict={analysis.deepfake_assessment.verdict} />}
            >
              <div className="space-y-4">
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 text-center">
                  <MetricTile
                    label="Bona Fide Logit"
                    value={analysis.deepfake_assessment.aggregate_bonafide_logit.toFixed(3)}
                  />
                  <MetricTile
                    label="Spoof Logit"
                    value={analysis.deepfake_assessment.aggregate_spoof_logit.toFixed(3)}
                  />
                  <MetricTile
                    label="Worst Segment Margin"
                    value={analysis.deepfake_assessment.min_segment_logit_margin.toFixed(3)}
                    accent="text-[#38BDF8]"
                  />
                </div>

                <AnalysisTimeline
                  segments={analysis.deepfake_assessment.segments}
                  transcriptSegments={analysis.speech_transcription.segments}
                />
              </div>
            </DashboardCard>

            <DashboardCard
              className="lg:col-span-2"
              title="Audio Quality & Preprocessing"
              subtitle="Signal diagnostics computed on 16 kHz mono waveform"
              action={<FileAudio className="h-4 w-4 text-[#38BDF8]" />}
            >
              <div className="space-y-4">
                <div className="grid grid-cols-2 gap-2.5 text-xs">
                  <MetricTile
                    label="Original Sample Rate"
                    value={`${analysis.audio_quality.sample_rate_original} Hz`}
                  />
                  <MetricTile
                    label="Estimated SNR"
                    value={`${analysis.audio_quality.estimated_snr_db.toFixed(1)} dB`}
                  />
                  <MetricTile
                    label="RMS Level"
                    value={`${analysis.audio_quality.rms_dbfs.toFixed(1)} dBFS`}
                  />
                  <MetricTile
                    label="Active Speech"
                    value={`${analysis.audio_quality.active_speech_sec.toFixed(2)}s`}
                  />
                  <MetricTile
                    label="Silence Ratio"
                    value={`${(analysis.audio_quality.silence_ratio * 100).toFixed(1)}%`}
                  />
                  <MetricTile
                    label="Clipping Ratio"
                    value={`${(analysis.audio_quality.clipping_ratio * 100).toFixed(2)}%`}
                  />
                </div>

                {analysis.audio_quality.quality_warnings.length > 0 && (
                  <div className="rounded-lg border border-[#F59E0B]/35 bg-[#F59E0B]/10 p-3 text-xs text-amber-200 space-y-1">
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
            </DashboardCard>
          </div>

          {/* B. Speech Recognition & C. Scam Intent */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <DashboardCard
              title="B. Speech Recognition"
              subtitle={`Backend: ${analysis.speech_transcription.backend}`}
              action={
                <span className="rounded-full border border-[#1E2D45] bg-[#0D1424] px-2.5 py-0.5 text-[11px] text-slate-300">
                  {analysis.speech_transcription.language_name || 'Unknown'} •{' '}
                  {analysis.speech_transcription.status} ({analysis.speech_transcription.confidence_level})
                </span>
              }
            >
              <div className="space-y-3">
                <div className="rounded-lg border border-[#1E2D45] bg-[#080D19] p-3.5 text-sm leading-relaxed text-slate-200">
                  {analysis.speech_transcription.transcript ? (
                    <HighlightedTranscript
                      transcript={analysis.speech_transcription.transcript}
                      flaggedPhrases={analysis.scam_intent.flagged_phrases}
                    />
                  ) : (
                    <span className="text-slate-500 italic">
                      No transcript available ({analysis.speech_transcription.status}).
                    </span>
                  )}
                </div>

                {analysis.speech_transcription.segments?.length > 0 && (
                  <div className="space-y-1.5">
                    <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                      Timestamped ASR Segments
                    </p>
                    <div className="max-h-40 overflow-y-auto space-y-1 pr-1">
                      {analysis.speech_transcription.segments.map((seg) => (
                        <div
                          key={seg.segment_index}
                          className="flex gap-2.5 rounded border border-[#1E2D45]/70 bg-[#0D1424] px-2.5 py-1.5 text-xs"
                        >
                          <span className="font-mono text-[11px] text-[#38BDF8] shrink-0">
                            {seg.start_sec.toFixed(1)}–{seg.end_sec.toFixed(1)}s
                          </span>
                          <span className="text-slate-300">{seg.text}</span>
                        </div>
                      ))}
                    </div>
                  </div>
                )}

                {analysis.speech_transcription.warnings.length > 0 && (
                  <div className="rounded-lg border border-[#F59E0B]/35 bg-[#F59E0B]/10 p-3 text-xs text-amber-200 space-y-1">
                    {analysis.speech_transcription.warnings.map((w, idx) => (
                      <p key={idx}>• {w}</p>
                    ))}
                  </div>
                )}
              </div>
            </DashboardCard>

            <DashboardCard
              title="C. Scam Intent & Context Analysis"
              subtitle={analysis.scam_intent.explanation}
              action={
                <span className="inline-flex items-center gap-1.5 font-mono text-xs text-slate-200">
                  <MessageSquareWarning className="h-3.5 w-3.5 text-[#38BDF8]" />
                  Score: {analysis.scam_intent.intent_score.toFixed(2)}
                </span>
              }
            >
              <div className="space-y-3">
                {analysis.scam_intent.detected_categories.length > 0 && (
                  <div className="flex flex-wrap gap-1.5">
                    {analysis.scam_intent.detected_categories.map((cat) => (
                      <span
                        key={cat}
                        className="rounded-md border border-[#8B5CF6]/40 bg-[#8B5CF6]/15 px-2 py-0.5 font-mono text-[11px] text-purple-200"
                      >
                        {cat}
                      </span>
                    ))}
                  </div>
                )}

                {analysis.scam_intent.flagged_phrases.length > 0 ? (
                  <div className="space-y-2">
                    {analysis.scam_intent.flagged_phrases.map((fp, idx) => (
                      <div
                        key={idx}
                        className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-[#EF4444]/35 bg-[#EF4444]/10 px-3 py-2 text-xs"
                      >
                        <div>
                          <span className="font-semibold text-[#F87171]">{fp.category_label}:</span>{' '}
                          <span className="text-slate-100">“{fp.matched_text}”</span>
                        </div>
                        {fp.start_sec != null && fp.end_sec != null && (
                          <span className="font-mono text-[11px] text-slate-300">
                            {fp.start_sec.toFixed(1)}s–{fp.end_sec.toFixed(1)}s
                          </span>
                        )}
                      </div>
                    ))}
                  </div>
                ) : (
                  <div className="rounded-lg border border-[#1E2D45] bg-[#080D19] p-3 text-xs text-slate-400">
                    No multi-factor scam coercion phrases matched.
                  </div>
                )}
              </div>
            </DashboardCard>
          </div>

          {/* Safety Recommendations & Limitations */}
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <DashboardCard
              title="Recommended Safety Actions"
              action={<CheckCircle2 className="h-4 w-4 text-[#22C55E]" />}
            >
              <ul className="space-y-2 text-xs leading-relaxed text-slate-300">
                {analysis.risk_assessment.safety_recommendations.map((rec, idx) => (
                  <li key={idx} className="flex items-start gap-2">
                    <ShieldCheck className="h-3.5 w-3.5 shrink-0 text-[#22C55E] mt-0.5" />
                    <span>{rec}</span>
                  </li>
                ))}
              </ul>
            </DashboardCard>

            <DashboardCard
              title="AI Detection Limitations & Report Integrity"
              action={<Info className="h-4 w-4 text-[#F59E0B]" />}
            >
              <div className="space-y-3">
                <p className="text-xs leading-relaxed text-slate-400">
                  {analysis.risk_assessment.limitations_notice}
                </p>
                <div className="rounded-lg border border-[#1E2D45] bg-[#080D19] p-3">
                  <p className="text-[11px] font-semibold text-slate-300">
                    SHA-256 Tamper-Evident Digest (integrity check only)
                  </p>
                  <p className="mt-1 font-mono text-[11px] break-all text-[#38BDF8]">
                    {analysis.report_hash}
                  </p>
                </div>
              </div>
            </DashboardCard>
          </div>

          <CybercrimeShortcuts />
        </div>
      )}
    </div>
  );
}

function MetricTile({ label, value, accent = 'text-slate-100' }) {
  return (
    <div className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2.5">
      <p className="text-[11px] text-slate-400">{label}</p>
      <p className={`mt-0.5 font-mono text-xs font-semibold ${accent}`}>{value}</p>
    </div>
  );
}
