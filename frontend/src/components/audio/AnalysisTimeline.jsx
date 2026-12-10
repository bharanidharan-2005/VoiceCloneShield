import React from 'react';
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
import { StatusBadge } from '../ui/StatusBadge.jsx';

export function AnalysisTimeline({ segments = [], transcriptSegments = [] }) {
  if (!segments || segments.length === 0) {
    return (
      <p className="text-xs text-slate-400">
        No time-windowed segments available for this analysis.
      </p>
    );
  }

  const getOverlappingTranscript = (startSec, endSec) => {
    if (!transcriptSegments || transcriptSegments.length === 0) return null;
    const matches = transcriptSegments.filter(
      (ts) => ts.end_sec >= startSec && ts.start_sec <= endSec,
    );
    if (matches.length === 0) return null;
    return matches.map((m) => m.text).join(' ');
  };

  return (
    <div className="space-y-4">
      <div className="h-52 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <BarChart
            data={segments.map((s) => ({
              window: `${s.start_sec.toFixed(1)}–${s.end_sec.toFixed(1)}s`,
              margin: s.logit_margin,
              verdict: s.verdict,
            }))}
          >
            <CartesianGrid strokeDasharray="3 3" stroke="#1E2D45" />
            <XAxis dataKey="window" stroke="#94a3b8" fontSize={11} />
            <YAxis stroke="#94a3b8" fontSize={11} />
            <ReferenceLine y={0} stroke="#64748b" strokeDasharray="4 4" />
            <Tooltip
              contentStyle={{
                backgroundColor: '#111C30',
                borderColor: '#1E2D45',
                borderRadius: '8px',
                fontSize: '12px',
                color: '#e2e8f0',
              }}
            />
            <Bar dataKey="margin" name="AASIST Logit Margin" radius={[4, 4, 0, 0]}>
              {segments.map((seg) => (
                <Cell
                  key={seg.segment_index}
                  fill={
                    seg.verdict === 'bona_fide'
                      ? '#22C55E'
                      : seg.verdict === 'spoof_suspicious'
                        ? '#EF4444'
                        : '#F59E0B'
                  }
                />
              ))}
            </Bar>
          </BarChart>
        </ResponsiveContainer>
      </div>

      {/* Segment-by-Segment Structured Breakdown */}
      <div className="overflow-x-auto rounded-lg border border-[#1E2D45] bg-[#080D19]">
        <table className="w-full min-w-[540px] text-left text-xs">
          <thead className="border-b border-[#1E2D45] bg-[#0D1424] text-[11px] uppercase tracking-wider text-slate-400">
            <tr>
              <th className="px-3 py-2">Seg</th>
              <th className="px-3 py-2">Window</th>
              <th className="px-3 py-2">Assessment</th>
              <th className="px-3 py-2">Logit Margin</th>
              <th className="px-3 py-2">Transcript Overlap</th>
            </tr>
          </thead>
          <tbody className="divide-y divide-[#1E2D45]/60">
            {segments.map((seg) => {
              const overlap = getOverlappingTranscript(seg.start_sec, seg.end_sec);
              return (
                <tr key={seg.segment_index} className="hover:bg-[#17243A]/45">
                  <td className="px-3 py-2 font-mono text-slate-300">
                    #{seg.segment_index + 1}
                    {seg.is_padded && (
                      <span className="ml-1.5 rounded bg-[#17243A] px-1 py-0.5 text-[10px] text-slate-400">
                        padded
                      </span>
                    )}
                  </td>
                  <td className="px-3 py-2 font-mono text-slate-300 whitespace-nowrap">
                    {seg.start_sec.toFixed(2)}s – {seg.end_sec.toFixed(2)}s
                  </td>
                  <td className="px-3 py-2">
                    <StatusBadge verdict={seg.verdict} />
                  </td>
                  <td className="px-3 py-2 font-mono text-slate-200">
                    {seg.logit_margin.toFixed(3)}{' '}
                    <span className="text-[10px] text-slate-500">
                      (bf {seg.bonafide_logit.toFixed(2)} / sp {seg.spoof_logit.toFixed(2)})
                    </span>
                  </td>
                  <td className="px-3 py-2 text-slate-300 max-w-xs truncate" title={overlap || ''}>
                    {overlap || <span className="text-slate-500 italic">—</span>}
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>
    </div>
  );
}
