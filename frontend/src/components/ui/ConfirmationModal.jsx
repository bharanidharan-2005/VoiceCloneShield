import React, { useEffect } from 'react';
import { AlertTriangle, LogOut, X } from 'lucide-react';

export function ConfirmationModal({
  open,
  title,
  message,
  confirmLabel = 'Confirm Delete',
  cancelLabel = 'Cancel',
  busyLabel = 'Working...',
  tone = 'danger',
  busy = false,
  onConfirm,
  onCancel,
}) {
  useEffect(() => {
    if (!open) return undefined;
    const handleKey = (e) => {
      if (e.key === 'Escape' && !busy) onCancel();
    };
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [open, busy, onCancel]);

  if (!open) return null;

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm"
      role="dialog"
      aria-modal="true"
      aria-labelledby="vcs-confirm-title"
    >
      <div className="w-full max-w-md rounded-xl border border-[#1E2D45] bg-[#111C30] p-6 shadow-elevated">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-3">
            <div
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg border ${
                tone === 'primary'
                  ? 'bg-[#3B82F6]/15 border-[#3B82F6]/35'
                  : 'bg-[#EF4444]/15 border-[#EF4444]/35'
              }`}
            >
              {tone === 'primary' ? (
                <LogOut className="h-4 w-4 text-[#38BDF8]" />
              ) : (
                <AlertTriangle className="h-4 w-4 text-[#EF4444]" />
              )}
            </div>
            <h3 id="vcs-confirm-title" className="text-sm font-semibold text-slate-100">
              {title}
            </h3>
          </div>
          <button
            type="button"
            disabled={busy}
            onClick={onCancel}
            className="rounded-lg p-1 text-slate-400 hover:bg-[#17243A] hover:text-slate-200"
            aria-label="Close modal"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <p className="mt-3 text-xs leading-relaxed text-slate-300">{message}</p>

        <div className="mt-5 flex flex-wrap items-center justify-end gap-2.5">
          <button
            type="button"
            disabled={busy}
            onClick={onCancel}
            className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3.5 py-2 text-xs font-medium text-slate-200 hover:bg-[#17243A] transition disabled:opacity-50"
          >
            {cancelLabel}
          </button>
          <button
            type="button"
            disabled={busy}
            onClick={onConfirm}
            className={`rounded-lg px-3.5 py-2 text-xs font-semibold text-white transition disabled:opacity-50 ${
              tone === 'primary'
                ? 'bg-[#3B82F6] hover:bg-blue-500'
                : 'bg-[#EF4444] hover:bg-red-500'
            }`}
          >
            {busy ? busyLabel : confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
