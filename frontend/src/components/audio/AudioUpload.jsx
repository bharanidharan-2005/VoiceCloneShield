import React, { useRef } from 'react';
import { CheckCircle2, FileAudio, Loader2, RefreshCw, Trash2, UploadCloud } from 'lucide-react';

export function AudioUpload({
  selectedFile,
  dragActive,
  setDragActive,
  onFileSelect,
  onClearFile,
  disabled = false,
  uploadProgress = 0,
  analyzing = false,
}) {
  const inputRef = useRef(null);

  const handleDrop = (e) => {
    e.preventDefault();
    setDragActive(false);
    if (disabled) return;
    const f = e.dataTransfer?.files?.[0];
    if (f) onFileSelect(f);
  };

  const uploadingComplete = analyzing && uploadProgress >= 100;

  return (
    <div className="space-y-3">
      <div
        onDragOver={(e) => {
          e.preventDefault();
          if (!disabled) setDragActive(true);
        }}
        onDragLeave={() => setDragActive(false)}
        onDrop={handleDrop}
        className={`relative flex flex-col items-center justify-center rounded-xl border-2 border-dashed px-6 py-8 text-center transition-colors duration-150 ${
          dragActive
            ? 'border-[#38BDF8] bg-[#3B82F6]/10'
            : 'border-[#1E2D45] bg-[#0D1424] hover:border-[#3B82F6]/50'
        } ${disabled ? 'opacity-70 pointer-events-none' : ''}`}
      >
        <div className="flex h-12 w-12 items-center justify-center rounded-xl border border-[#1E2D45] bg-[#111C30]">
          <UploadCloud className="h-6 w-6 text-[#38BDF8]" />
        </div>

        <p className="mt-3 text-sm font-medium text-slate-100">
          Drag and drop a voice recording or call clip
        </p>
        <p className="mt-1 text-xs text-slate-400">
          Temporary audio is validated on upload and removed automatically after scanning
        </p>

        <div className="mt-4 flex flex-wrap items-center justify-center gap-2.5">
          <button
            type="button"
            disabled={disabled}
            onClick={() => inputRef.current?.click()}
            className="inline-flex items-center gap-2 rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
          >
            <FileAudio className="h-3.5 w-3.5" />
            Browse Audio File
          </button>
          <input
            ref={inputRef}
            type="file"
            accept=".wav,.mp3,.ogg,audio/wav,audio/mpeg,audio/ogg"
            className="hidden"
            onChange={(e) => {
              const f = e.target.files?.[0];
              if (f) onFileSelect(f);
              e.target.value = '';
            }}
          />
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-center gap-2 text-[11px] font-mono text-slate-400">
          <span className="rounded-md border border-[#1E2D45] bg-[#111C30] px-2.5 py-0.5">
            Supported: WAV, MP3, OGG
          </span>
          <span className="rounded-md border border-[#1E2D45] bg-[#111C30] px-2.5 py-0.5">
            Duration: 1s – 300s
          </span>
          <span className="rounded-md border border-[#1E2D45] bg-[#111C30] px-2.5 py-0.5">
            Max Size: 25 MB
          </span>
        </div>
      </div>

      {selectedFile && (
        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-[#1E2D45] bg-[#17243A] px-4 py-3">
          <div className="flex min-w-0 items-center gap-3">
            <div className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border border-[#3B82F6]/30 bg-[#3B82F6]/15">
              <FileAudio className="h-4 w-4 text-[#38BDF8]" />
            </div>
            <div className="min-w-0">
              <p className="truncate text-xs font-semibold text-slate-100">{selectedFile.name}</p>
              <p className="font-mono text-[11px] text-slate-400">
                {(selectedFile.size / 1024).toFixed(1)} KB •{' '}
                {selectedFile.type || 'Audio format verified on upload'}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              disabled={disabled}
              onClick={() => inputRef.current?.click()}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#1E2D45] bg-[#111C30] px-2.5 py-1.5 text-xs font-medium text-slate-200 hover:bg-[#0D1424] transition disabled:opacity-50"
            >
              <RefreshCw className="h-3.5 w-3.5" />
              Replace
            </button>
            <button
              type="button"
              disabled={disabled}
              onClick={onClearFile}
              className="inline-flex items-center gap-1.5 rounded-lg border border-[#EF4444]/35 bg-[#EF4444]/10 px-2.5 py-1.5 text-xs font-medium text-[#F87171] hover:bg-[#EF4444]/20 transition disabled:opacity-50"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Remove
            </button>
          </div>
        </div>
      )}

      {analyzing && (
        <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 space-y-3">
          <div className="flex items-center justify-between text-xs">
            <span className="font-medium text-slate-100">
              {uploadingComplete
                ? 'Running voice authenticity, transcription, and scam analysis...'
                : `Uploading audio recording (${uploadProgress}%)...`}
            </span>
            <span className="font-mono text-[#38BDF8]">{uploadProgress}%</span>
          </div>

          <div className="h-1.5 w-full overflow-hidden rounded-full bg-[#111C30]">
            <div
              className={`h-full rounded-full transition-all duration-200 ${
                uploadingComplete ? 'bg-[#38BDF8] animate-pulse' : 'bg-[#3B82F6]'
              }`}
              style={{ width: `${Math.max(8, uploadProgress)}%` }}
            />
          </div>

          <div className="grid grid-cols-1 gap-2 sm:grid-cols-2 text-[11px]">
            <div className="flex items-center gap-2 text-slate-300">
              {uploadingComplete ? (
                <CheckCircle2 className="h-3.5 w-3.5 text-[#22C55E]" />
              ) : (
                <Loader2 className="h-3.5 w-3.5 animate-spin text-[#38BDF8]" />
              )}
              <span>1. Secure Upload & Format Check</span>
            </div>
            <div className="flex items-center gap-2 text-slate-300">
              {uploadingComplete ? (
                <Loader2 className="h-3.5 w-3.5 animate-spin text-[#38BDF8]" />
              ) : (
                <span className="h-2 w-2 rounded-full bg-slate-600 ml-0.5 mr-1" />
              )}
              <span>2. AI Authenticity, Speech & Risk Analysis</span>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
