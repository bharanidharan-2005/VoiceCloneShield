import React, { useEffect, useMemo, useState } from 'react';
import { Check, Copy, Download, FileText, Shield } from 'lucide-react';
import { downloadReportPdf, fetchReportJson } from '../api/client.js';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { CybercrimeShortcuts } from './ui/CybercrimeShortcuts.jsx';
import { EmptyState, ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';
import { RiskIndicator } from './ui/RiskIndicator.jsx';

export function ReportsPage({ history, selectedAnalysisId, onNotify }) {
  const [activeId, setActiveId] = useState(selectedAnalysisId || '');
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [copiedHash, setCopiedHash] = useState(false);

  const items = useMemo(() => history?.items || [], [history]);

  useEffect(() => {
    if (selectedAnalysisId) {
      setActiveId(selectedAnalysisId);
    }
  }, [selectedAnalysisId]);

  useEffect(() => {
    const idToLoad = activeId || items[0]?.analysis_id || '';
    if (!idToLoad) {
      setReport(null);
      return;
    }
    let cancelled = false;
    setLoading(true);
    setError('');
    fetchReportJson(idToLoad)
      .then((res) => {
        if (!cancelled) setReport(res);
      })
      .catch((err) => {
        if (!cancelled) setError(err.message || 'Failed to load report.');
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [activeId, items]);

  const handleDownloadPdf = async () => {
    if (!report) return;
    try {
      await downloadReportPdf(report.analysis_id);
      if (onNotify) onNotify('PDF report exported.', 'success');
    } catch (err) {
      if (onNotify) onNotify(err.message || 'PDF export failed.', 'error');
    }
  };

  const handleCopyHash = async () => {
    if (!report?.report_hash || !navigator.clipboard) return;
    await navigator.clipboard.writeText(report.report_hash);
    setCopiedHash(true);
    if (onNotify) onNotify('SHA-256 report hash copied.', 'info');
    window.setTimeout(() => setCopiedHash(false), 2000);
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Reports"
        description="Review scan summaries, verify SHA-256 report integrity checksums, and export downloadable PDF reports."
        actions={
          items.length > 0 && (
            <select
              value={activeId || items[0]?.analysis_id || ''}
              onChange={(e) => setActiveId(e.target.value)}
              className="max-w-xs sm:max-w-md rounded-lg border border-[#1E2D45] bg-[#111C30] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
              aria-label="Select Report"
            >
              {items.map((it) => (
                <option key={it.analysis_id} value={it.analysis_id}>
                  {it.filename} — {it.overall_assessment} ({it.analysis_id.slice(0, 8)})
                </option>
              ))}
            </select>
          )
        }
      />

      {items.length === 0 ? (
        <EmptyState
          icon={FileText}
          title="No reports generated yet"
          description="Analyze a WAV, MP3, or OGG audio recording first to generate JSON and PDF forensic reports."
        />
      ) : loading ? (
        <LoadingSkeleton rows={4} />
      ) : error ? (
        <ErrorState title="Report Load Error" message={error} />
      ) : report ? (
        <div className="space-y-6">
          <DashboardCard
            title={report.analysis.filename}
            subtitle={`Analysis ID: ${report.analysis_id} • Generated: ${new Date(
              report.generated_at,
            ).toLocaleString()} • Model: ${report.analysis.deepfake_assessment.model_version}`}
            action={
              <button
                type="button"
                onClick={handleDownloadPdf}
                className="inline-flex items-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition"
              >
                <Download className="h-4 w-4" />
                Download PDF Report
              </button>
            }
          >
            <div className="space-y-5">
              <RiskIndicator
                assessment={report.analysis.risk_assessment.overall_assessment}
                reliabilityStatus={report.analysis.risk_assessment.reliability_status}
                demoMode={report.analysis.deepfake_assessment.demo_mode}
                summary={report.analysis.risk_assessment.explainable_summary}
                indicators={report.analysis.risk_assessment.indicators}
              />

              {/* Structured Forensic Metadata Preview */}
              <div className="grid grid-cols-2 gap-3 sm:grid-cols-4 text-xs">
                <InfoBox label="Format" value={report.analysis.detected_format.toUpperCase()} />
                <InfoBox
                  label="Duration"
                  value={`${report.analysis.audio_quality.duration_sec.toFixed(2)}s`}
                />
                <InfoBox
                  label="Voice Score"
                  value={`${report.analysis.deepfake_assessment.aggregate_logit_margin.toFixed(3)} (${
                    report.analysis.deepfake_assessment.verdict === 'bona_fide'
                      ? 'Authentic'
                      : report.analysis.deepfake_assessment.verdict === 'spoof_suspicious'
                        ? 'Spoof-suspicious'
                        : 'Inconclusive'
                  })`}
                />
                <InfoBox
                  label="Audio Retention"
                  value={report.analysis.audio_retained ? 'Retained (Consented)' : 'Purged'}
                />
              </div>

              {/* Signal Contributions */}
              <div className="space-y-2">
                <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                  Signal Contributions
                </h4>
                <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
                  {report.analysis.risk_assessment.signal_contributions.map((sig) => (
                    <div
                      key={sig.signal_id}
                      className="rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3 text-xs"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="font-semibold text-slate-200">{sig.label}</span>
                        <span className="font-mono text-[11px] text-[#38BDF8]">{sig.status}</span>
                      </div>
                      <p className="mt-1.5 text-slate-400 leading-relaxed">{sig.summary}</p>
                    </div>
                  ))}
                </div>
              </div>

              {/* Transcript Snapshot */}
              <div className="space-y-2">
                <h4 className="text-xs font-semibold uppercase tracking-wider text-slate-400">
                  Speech Transcript & Flagged Context
                </h4>
                <div className="rounded-lg border border-[#1E2D45] bg-[#080D19] p-3.5 text-xs leading-relaxed text-slate-200">
                  {report.analysis.speech_transcription.transcript || (
                    <span className="text-slate-500 italic">No transcript recorded.</span>
                  )}
                </div>
              </div>

              {/* Integrity Hash */}
              <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 space-y-2">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2 text-xs font-semibold text-[#38BDF8]">
                    <Shield className="h-4 w-4" />
                    <span>Tamper-Evident SHA-256 Integrity Check</span>
                  </div>
                  <button
                    type="button"
                    onClick={handleCopyHash}
                    className="inline-flex items-center gap-1.5 rounded-md border border-[#1E2D45] bg-[#111C30] px-2.5 py-1 text-[11px] text-slate-300 hover:bg-[#17243A] transition"
                  >
                    {copiedHash ? <Check className="h-3 w-3 text-[#22C55E]" /> : <Copy className="h-3 w-3" />}
                    {copiedHash ? 'Copied' : 'Copy Hash'}
                  </button>
                </div>
                <p className="font-mono text-xs break-all text-slate-200">{report.report_hash}</p>
                <p className="text-xs text-slate-400">{report.hash_purpose_note}</p>
              </div>

              {/* Limitations Notice */}
              <div className="rounded-xl border border-[#F59E0B]/35 bg-[#F59E0B]/10 p-4 text-xs leading-relaxed text-amber-100">
                <strong className="mb-1 block text-[#FBBF24]">Legal & Technical Limitations</strong>
                {report.limitations_notice}
              </div>

              <CybercrimeShortcuts />
            </div>
          </DashboardCard>
        </div>
      ) : null}
    </div>
  );
}

function InfoBox({ label, value }) {
  return (
    <div className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2.5">
      <p className="text-[11px] text-slate-400">{label}</p>
      <p className="mt-0.5 font-mono text-xs font-semibold text-slate-100">{value}</p>
    </div>
  );
}
