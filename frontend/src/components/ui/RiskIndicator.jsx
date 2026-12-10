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
      <div className="flex flex-wrap items-center gap-2.5">
        <StatusBadge verdict={assessment} size="md" />
        {reliabilityStatus && (
          <span className="rounded-full border border-[#1E2D45] bg-[#0D1424] px-2.5 py-0.5 font-mono text-[11px] text-slate-300">
            Reliability: {reliabilityStatus.toUpperCase()}
          </span>
        )}
        {demoMode && (
          <span className="rounded-full border border-[#F59E0B]/40 bg-[#F59E0B]/15 px-2.5 py-0.5 text-[11px] font-semibold text-[#FBBF24]">
            DEMO MODE ACTIVE
          </span>
        )}
      </div>

      {summary && <p className="mt-3 text-sm leading-relaxed text-slate-200">{summary}</p>}

      {indicators.length > 0 && (
        <ul className="mt-3 space-y-1 border-t border-[#1E2D45] pt-3 text-xs text-slate-300">
          {indicators.map((ind, idx) => (
            <li key={idx} className="flex items-start gap-2">
              <span className="mt-1 h-1.5 w-1.5 shrink-0 rounded-full bg-[#38BDF8]" />
              <span>{ind}</span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
