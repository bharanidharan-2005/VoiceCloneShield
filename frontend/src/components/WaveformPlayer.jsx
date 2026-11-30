import React, { useEffect, useState } from 'react';
import { AudioWaveform, Clock } from 'lucide-react';

/**
 * Displays an HTML5 audio player, duration readout, and bar-peak waveform
 * visualization (computed locally via Web Audio API before upload, or from
 * server 16 kHz normalized peaks after analysis).
 */
export function WaveformPlayer({ file, objectUrl, serverPeaks, durationSec }) {
  const [localPeaks, setLocalPeaks] = useState([]);
  const [localDuration, setLocalDuration] = useState(null);

  useEffect(() => {
    let cancelled = false;
    if (!file) {
      setLocalPeaks([]);
      setLocalDuration(null);
      return;
    }

    const decodeLocal = async () => {
      try {
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!AudioCtx) return;
        const ctx = new AudioCtx();
        const arrayBuf = await file.arrayBuffer();
        const audioBuf = await ctx.decodeAudioData(arrayBuf.slice(0));
        if (cancelled) return;
        setLocalDuration(audioBuf.duration);

        const ch = audioBuf.getChannelData(0);
        const bins = 100;
        const step = Math.max(1, Math.floor(ch.length / bins));
        const peaks = [];
        for (let i = 0; i < bins; i++) {
          let max = 0;
          const start = i * step;
          const end = Math.min(ch.length, start + step);
          for (let j = start; j < end; j++) {
            const v = Math.abs(ch[j]);
            if (v > max) max = v;
          }
          peaks.push(Math.min(1, max));
        }
        setLocalPeaks(peaks);
        await ctx.close();
      } catch {
        // Browsers may reject malformed or unsupported containers; backend validates definitively.
        setLocalPeaks([]);
      }
    };

    decodeLocal();
    return () => {
      cancelled = true;
    };
  }, [file]);

  const peaks = serverPeaks && serverPeaks.length > 0 ? serverPeaks : localPeaks;
  const shownDuration = durationSec ?? localDuration;

  return (
    <div className="rounded-xl border border-slate-800 bg-[#0b1222] p-4">
      <div className="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2 text-xs font-medium text-slate-300">
          <AudioWaveform className="h-4 w-4 text-cyan-400" />
          <span>Waveform Preview {serverPeaks?.length ? '(16 kHz Mono Normalized)' : '(Client Preview)'}</span>
        </div>
        {shownDuration != null && (
          <div className="flex items-center gap-1.5 font-mono text-xs text-cyan-300">
            <Clock className="h-3.5 w-3.5" />
            <span>{shownDuration.toFixed(2)}s</span>
          </div>
        )}
      </div>

      {peaks.length > 0 ? (
        <div className="mb-3 flex h-16 items-end gap-[2px] rounded-lg bg-[#070b14] px-2 py-2">
          {peaks.map((amp, idx) => {
            const heightPct = Math.max(6, Math.round(amp * 100));
            return (
              <div
                key={idx}
                className="flex-1 rounded-t bg-gradient-to-t from-cyan-600/80 to-cyan-300/90"
                style={{ height: `${heightPct}%` }}
                title={`Bin ${idx + 1}: ${(amp * 100).toFixed(0)}%`}
              />
            );
          })}
        </div>
      ) : (
        <div className="mb-3 flex h-16 items-center justify-center rounded-lg border border-dashed border-slate-800 bg-[#070b14] text-xs text-slate-500">
          Waveform bars will render once audio is decoded.
        </div>
      )}

      {objectUrl && (
        <audio controls src={objectUrl} className="w-full h-9 opacity-90" preload="metadata" />
      )}
    </div>
  );
}

