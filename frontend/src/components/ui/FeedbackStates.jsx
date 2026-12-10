import React from 'react';
import { AlertCircle, Inbox, RefreshCw } from 'lucide-react';

export function EmptyState({ icon: Icon = Inbox, title, description, action }) {
  return (
    <div className="flex flex-col items-center justify-center rounded-xl border border-dashed border-[#1E2D45] bg-[#0D1424] px-6 py-10 text-center">
      <div className="flex h-11 w-11 items-center justify-center rounded-full border border-[#1E2D45] bg-[#111C30]">
        <Icon className="h-5 w-5 text-slate-400" />
      </div>
      <p className="mt-3 text-sm font-medium text-slate-200">{title}</p>
      {description && <p className="mt-1 max-w-md text-xs text-slate-400">{description}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

export function LoadingSkeleton({ rows = 4, variant = 'cards' }) {
  if (variant === 'table') {
    return (
      <div className="space-y-2.5">
        {Array.from({ length: rows }).map((_, idx) => (
          <div
            key={idx}
            className="h-12 animate-pulse rounded-lg border border-[#1E2D45]/70 bg-[#17243A]/60"
          />
        ))}
      </div>
    );
  }
  return (
    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4">
      {Array.from({ length: rows }).map((_, idx) => (
        <div
          key={idx}
          className="h-28 animate-pulse rounded-xl border border-[#1E2D45]/70 bg-[#111C30]"
        />
      ))}
    </div>
  );
}

export function ErrorState({ title = 'Request Failed', message, onRetry }) {
  return (
    <div className="rounded-xl border border-[#EF4444]/40 bg-[#EF4444]/10 p-5 text-sm text-red-100">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="flex items-start gap-3">
          <AlertCircle className="h-5 w-5 shrink-0 text-[#EF4444] mt-0.5" />
          <div>
            <p className="font-semibold text-red-200">{title}</p>
            <p className="mt-1 text-xs text-red-200/90 leading-relaxed">{message}</p>
          </div>
        </div>
        {onRetry && (
          <button
            type="button"
            onClick={onRetry}
            className="inline-flex items-center gap-1.5 rounded-lg border border-[#EF4444]/40 bg-[#111C30] px-3 py-1.5 text-xs font-medium text-red-200 hover:bg-[#17243A] transition"
          >
            <RefreshCw className="h-3.5 w-3.5" />
            Retry
          </button>
        )}
      </div>
    </div>
  );
}
