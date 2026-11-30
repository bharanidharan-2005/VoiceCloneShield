import React, { useState } from 'react';
import { Download, Eye, Trash2 } from 'lucide-react';
import { deleteAnalysis, downloadReportPdf } from '../api/client.js';
import { VerdictBadge } from './StatusBadges.jsx';

export function HistoryPage({ history, loading, onRefresh, onOpenAnalysis, onOpenReport }) {
  const [filter, setFilter] = useState('');
  const [busyId, setBusyId] = useState(null);

  const items = (history?.items || []).filter((it) =>
    filter ? it.overall_assessment === filter : true,
  );

  const handleDelete = async (analysisId) => {
    setBusyId(analysisId);
    try {
      await deleteAnalysis(analysisId);
      await onRefresh();
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-5 space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-base font-semibold text-slate-100">Analysis History</h2>
          <p className="text-xs text-slate-400">
            Metadata only (raw audio purged by default). Delete records anytime.
          </p>
        </div>

        <div className="flex items-center gap-2">
          <select
            value={filter}
            onChange={(e) => setFilter(e.target.value)}
            className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-200"
            aria-label="Filter by assessment"
          >
            <option value="">All Assessments</option>
            <option value="suspicious">Suspicious</option>
            <option value="likely_genuine">Likely Genuine</option>
            <option value="inconclusive">Inconclusive</option>
          </select>
          <button
            type="button"
            onClick={onRefresh}
            className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs font-medium text-slate-200 hover:bg-slate-800"
          >
            Refresh
          </button>
        </div>
      </div>

      {loading && items.length === 0 ? (
        <div className="h-40 animate-pulse rounded-lg bg-slate-900/60" />
      ) : items.length === 0 ? (
        <div className="flex h-44 flex-col items-center justify-center rounded-lg border border-dashed border-slate-800 bg-[#080d1a] text-center">
          <p className="text-sm text-slate-300">No matching analysis records found.</p>
          <p className="mt-1 text-xs text-slate-500">Completed scans appear here automatically.</p>
        </div>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-800 text-slate-400 uppercase tracking-wider">
              <tr>
                <th className="py-2.5 pr-4">File</th>
                <th className="py-2.5 pr-4">Assessment</th>
                <th className="py-2.5 pr-4">AASIST Margin</th>
                <th className="py-2.5 pr-4">Scam Context</th>
                <th className="py-2.5 pr-4">Duration / Latency</th>
                <th className="py-2.5 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/70">
              {items.map((item) => (
                <tr key={item.analysis_id} className="hover:bg-slate-800/25">
                  <td className="py-3 pr-4">
                    <p className="font-medium text-slate-100">{item.filename}</p>
                    <p className="font-mono text-[11px] text-slate-500">
                      {new Date(item.created_at).toLocaleString()} • {item.detected_format.toUpperCase()}
                    </p>
                  </td>
                  <td className="py-3 pr-4">
                    <VerdictBadge verdict={item.overall_assessment} />
                  </td>
                  <td className="py-3 pr-4 font-mono text-slate-300">
                    {item.aggregate_logit_margin.toFixed(3)} ({item.deepfake_verdict})
                  </td>
                  <td className="py-3 pr-4 text-slate-300">{item.scam_verdict}</td>
                  <td className="py-3 pr-4 font-mono text-slate-400">
                    {item.duration_sec.toFixed(1)}s / {item.processing_latency_ms.toFixed(0)} ms
                  </td>
                  <td className="py-3 text-right">
                    <div className="inline-flex items-center gap-1.5">
                      <button
                        type="button"
                        onClick={() => onOpenAnalysis(item.analysis_id)}
                        className="rounded border border-slate-700 p-1.5 text-slate-300 hover:bg-slate-800"
                        title="View Analysis"
                      >
                        <Eye className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => downloadReportPdf(item.analysis_id)}
                        className="rounded border border-slate-700 p-1.5 text-cyan-300 hover:bg-slate-800"
                        title="Download PDF Report"
                      >
                        <Download className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        disabled={busyId === item.analysis_id}
                        onClick={() => handleDelete(item.analysis_id)}
                        className="rounded border border-rose-500/30 p-1.5 text-rose-400 hover:bg-rose-950/40 disabled:opacity-40"
                        title="Delete Record"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}

