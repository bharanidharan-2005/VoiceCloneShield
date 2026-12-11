import React from 'react';
import { StatusBadge, getAssessmentTheme } from './StatusBadge.jsx';

export function RiskIndicator({
  assessment,
  reliabilityStatus,
  demoMode,
  summary,
  indicators = [],
}) {
  const theme = getAssessmentTheme(assessment);

  return (
    <div className={`rounded-xl border p-5 shadow-panel ${theme.banner}`}>
      <div className="flex flex-wrap items-center justify-between gap-2.5">
        <div className="flex flex-wrap items-center gap-2.5">
          <StatusBadge verdict={assessment} size="md" />
          <span className="rounded-full border border-[#1E2D45] bg-[#0D1424] px-2.5 py-0.5 text-[11px] font-medium text-slate-300">
            Risk Level: {theme.tier}
          </span>
          {reliabilityStatus && (
            <span className="rounded-full border border-[#1E2D45] bg-[#0D1424] px-2.5 py-0.5 text-[11px] font-medium text-slate-300 capitalize">
              Audio Reliability: {reliabilityStatus.replace(/_/g, ' ')}
            </span>
          )}
        </div>
        {demoMode && (
          <span className="rounded-full border border-[#F59E0B]/40 bg-[#F59E0B]/15 px-2.5 py-0.5 text-[11px] font-semibold text-[#FBBF24]">
            Preview / Fallback Scoring
          </span>
        )}
      </div>

      {summary && <p className="mt-3 text-sm leading-relaxed text-slate-100">{summary}</p>}

      {indicators.length > 0 && (
        <div className="mt-3.5 border-t border-[#1E2D45] pt-3">
          <p className="mb-1.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400">
            Key Detection Reasons
          </p>
          <ul className="space-y-1.5 text-xs text-slate-300">
            {indicators.map((ind, idx) => (
              <li key={idx} className="flex items-start gap-2">
                <span className="mt-1.5 h-1.5 w-1.5 shrink-0 rounded-full bg-[#38BDF8]" />
                <span>{ind}</span>
              </li>
            ))}
          </ul>
        </div>
      )}

      <p className="mt-3 border-t border-[#1E2D45]/70 pt-2.5 text-[11px] text-slate-400">
        Automated voice analysis provides risk indicators only and is not a guarantee of caller
        identity or authenticity.
      </p>
    </div>
  );
}
