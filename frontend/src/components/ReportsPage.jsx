import React, { useEffect, useState } from 'react';
import { Download, FileText, Shield } from 'lucide-react';
import { downloadReportPdf, fetchReportJson } from '../api/client.js';
import { VerdictBadge } from './StatusBadges.jsx';

export function ReportsPage({ history, selectedAnalysisId }) {
  const [activeId, setActiveId] = useState(selectedAnalysisId || '');
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const items = history?.items || [];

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
        if (!cancelled) setError(err.message);
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [activeId, items]);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-800 bg-[#0d1424] p-5">
        <div>
          <h2 className="text-base font-semibold text-slate-100">Forensic Analysis Reports</h2>
          <p className="text-xs text-slate-400">
            Includes tamper-evident SHA-256 report hashes and explicit AI limitations notices.
          </p>
        </div>
        {items.length > 0 && (
          <select
            value={activeId || items[0]?.analysis_id || ''}
            onChange={(e) => setActiveId(e.target.value)}
            className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-100"
            aria-label="Select Report"
          >
            {items.map((it) => (
              <option key={it.analysis_id} value={it.analysis_id}>
                {it.filename} — {it.overall_assessment} ({it.analysis_id.slice(0, 8)})
              </option>
            ))}
          </select>
        )}
      </div>

      {items.length === 0 ? (
        <div className="flex h-52 flex-col items-center justify-center rounded-xl border border-dashed border-slate-800 bg-[#0d1424] text-center p-6">
          <FileText className="h-7 w-7 text-slate-500" />
          <p className="mt-2 text-sm text-slate-300">No reports generated yet</p>
          <p className="mt-1 text-xs text-slate-500">Analyze an audio sample first to generate JSON and PDF reports.</p>
        </div>
      ) : loading ? (
        <div className="h-64 animate-pulse rounded-xl border border-slate-800 bg-[#0d1424]" />
      ) : error ? (
        <div className="rounded-xl border border-rose-500/40 bg-rose-950/30 p-4 text-xs text-rose-200">{error}</div>
      ) : report ? (
        <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-5">
          <div className="flex flex-wrap items-center justify-between gap-4 border-b border-slate-800 pb-4">
            <div className="space-y-1">
              <div className="flex items-center gap-2">
                <VerdictBadge verdict={report.analysis.risk_assessment.overall_assessment} />
                <span className="font-mono text-xs text-slate-400">
                  {report.analysis.deepfake_assessment.model_version}
                </span>
              </div>
              <h3 className="text-base font-semibold text-white">{report.analysis.filename}</h3>
            </div>
            <button
              type="button"
              onClick={() => downloadReportPdf(report.analysis_id)}
              className="inline-flex items-center gap-2 rounded-lg bg-cyan-500 px-4 py-2 text-xs font-semibold text-slate-950 hover:bg-cyan-400"
            >
              <Download className="h-4 w-4" />
              Export PDF Report
            </button>
          </div>

          <p className="text-sm text-slate-200">{report.analysis.risk_assessment.explainable_summary}</p>

          <div className="rounded-lg border border-slate-800 bg-[#080d1a] p-4 space-y-2">
            <div className="flex items-center gap-2 text-xs font-semibold text-cyan-300">
              <Shield className="h-4 w-4" />
              <span>Tamper-Evident Integrity Check</span>
            </div>
            <p className="font-mono text-xs break-all text-slate-300">{report.report_hash}</p>
            <p className="text-xs text-slate-400">{report.hash_purpose_note}</p>
          </div>

          <div className="rounded-lg border border-amber-500/30 bg-amber-950/20 p-4 text-xs leading-relaxed text-amber-100">
            <strong className="block mb-1 text-amber-300">Legal & Technical Limitations</strong>
            {report.limitations_notice}
          </div>
        </div>
      ) : null}
    </div>
  );
}

