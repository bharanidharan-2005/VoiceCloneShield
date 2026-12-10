import React from 'react';
import { CheckCircle2, AlertCircle, Info, X } from 'lucide-react';

export function ToastContainer({ toasts, onDismiss }) {
  if (!toasts || toasts.length === 0) return null;

  return (
    <div
      className="fixed bottom-4 right-4 z-50 flex w-full max-w-sm flex-col gap-2 px-4 sm:px-0"
      aria-live="polite"
    >
      {toasts.map((t) => {
        const icon =
          t.type === 'error' ? (
            <AlertCircle className="h-4 w-4 text-[#EF4444] shrink-0" />
          ) : t.type === 'success' ? (
            <CheckCircle2 className="h-4 w-4 text-[#22C55E] shrink-0" />
          ) : (
            <Info className="h-4 w-4 text-[#38BDF8] shrink-0" />
          );
        return (
          <div
            key={t.id}
            className="flex items-start justify-between gap-3 rounded-xl border border-[#1E2D45] bg-[#17243A] px-4 py-3 text-xs text-slate-100 shadow-elevated"
          >
            <div className="flex items-start gap-2.5">
              {icon}
              <span className="leading-relaxed">{t.message}</span>
            </div>
            <button
              type="button"
              onClick={() => onDismiss(t.id)}
              className="rounded p-0.5 text-slate-400 hover:bg-[#111C30] hover:text-slate-200"
              aria-label="Dismiss notification"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </div>
        );
      })}
    </div>
  );
}
