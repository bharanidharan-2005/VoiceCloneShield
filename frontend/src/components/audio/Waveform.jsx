import React from 'react';
import { AudioWaveform, Clock } from 'lucide-react';

function formatTime(sec) {
  if (sec == null || Number.isNaN(sec)) return '0:00';
  const m = Math.floor(sec / 60);
  const s = Math.floor(sec % 60);
  return `${m}:${String(s).padStart(2, '0')}`;
}

export function Waveform({
  peaks = [],
  sourceLabel = 'Client Preview',
  currentTime = 0,
  duration = null,
  onSeek,
}) {
  const progressRatio = duration && duration > 0 ? Math.min(1, Math.max(0, currentTime / duration)) : 0;

  return (
    <div className="space-y-2.5">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-xs font-medium text-slate-300">
          <AudioWaveform className="h-4 w-4 text-[#38BDF8]" />
          <span>Waveform ({sourceLabel})</span>
        </div>
        <div className="flex items-center gap-1.5 font-mono text-xs text-[#38BDF8]">
          <Clock className="h-3.5 w-3.5" />
          <span>
            {duration != null
              ? `${formatTime(currentTime)} / ${duration.toFixed(2)}s`
              : 'Duration pending decode'}
          </span>
        </div>
      </div>

      {peaks.length > 0 ? (
        <div
          className="relative flex h-20 items-end gap-[2px] rounded-lg border border-[#1E2D45]/80 bg-[#080D19] px-2.5 py-2.5 select-none"
          role={onSeek && duration ? 'slider' : undefined}
          aria-label="Audio waveform progress"
          aria-valuemin={0}
          aria-valuemax={duration || 0}
          aria-valuenow={currentTime}
        >
          {peaks.map((amp, idx) => {
            const heightPct = Math.max(7, Math.round(amp * 100));
            const binRatio = (idx + 0.5) / peaks.length;
            const isPlayed = progressRatio > 0 && binRatio <= progressRatio;
            return (
              <button
                key={idx}
                type="button"
                disabled={!onSeek || !duration}
                onClick={() => {
                  if (onSeek && duration) {
                    onSeek((idx / peaks.length) * duration);
                  }
                }}
                className={`flex-1 rounded-t transition-colors duration-75 ${
                  isPlayed
                    ? 'bg-[#38BDF8]'
                    : 'bg-[#3B82F6]/45 hover:bg-[#3B82F6]/80'
                } disabled:cursor-default`}
                style={{ height: `${heightPct}%` }}
                title={
                  duration
                    ? `${((idx / peaks.length) * duration).toFixed(1)}s — amplitude ${(amp * 100).toFixed(0)}%`
                    : `Bin ${idx + 1}: ${(amp * 100).toFixed(0)}%`
                }
              />
            );
          })}
        </div>
      ) : (
        <div className="flex h-20 items-center justify-center rounded-lg border border-dashed border-[#1E2D45] bg-[#080D19] px-4 text-center text-xs text-slate-500">
          Waveform bars render only from actual decoded PCM samples (no synthetic placeholder data).
        </div>
      )}
    </div>
  );
}
