import React, { useEffect, useRef, useState } from 'react';
import { Waveform } from './Waveform.jsx';

/**
 * Combines real Web Audio / backend waveform rendering with synchronized HTML5 audio playback.
 */
export function AudioPlayer({ file, objectUrl, serverPeaks, durationSec }) {
  const audioRef = useRef(null);
  const [localPeaks, setLocalPeaks] = useState([]);
  const [localDuration, setLocalDuration] = useState(null);
  const [currentTime, setCurrentTime] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setCurrentTime(0);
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
        const bins = 110;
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
  const sourceLabel = serverPeaks?.length ? '16 kHz Mono Normalized' : 'Decoded Audio Preview';

  const handleSeek = (targetSec) => {
    if (audioRef.current) {
      audioRef.current.currentTime = targetSec;
      setCurrentTime(targetSec);
    }
  };

  return (
    <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 space-y-3">
      <Waveform
        peaks={peaks}
        sourceLabel={sourceLabel}
        currentTime={currentTime}
        duration={shownDuration}
        onSeek={objectUrl ? handleSeek : undefined}
      />

      {objectUrl && (
        <audio
          ref={audioRef}
          controls
          src={objectUrl}
          preload="metadata"
          onTimeUpdate={(e) => setCurrentTime(e.currentTarget.currentTime || 0)}
          onLoadedMetadata={(e) => {
            if (!localDuration && Number.isFinite(e.currentTarget.duration)) {
              setLocalDuration(e.currentTarget.duration);
            }
          }}
          className="w-full h-9"
        />
      )}
    </div>
  );
}
