import React from 'react';

export function DashboardCard({
  title,
  subtitle,
  action,
  children,
  className = '',
  elevated = false,
}) {
  return (
    <section
      className={`rounded-xl border border-[#1E2D45] ${
        elevated ? 'bg-[#17243A]' : 'bg-[#111C30]'
      } shadow-panel transition-colors duration-150 ${className}`}
    >
      {(title || subtitle || action) && (
        <div className="flex flex-wrap items-start justify-between gap-3 border-b border-[#1E2D45]/80 px-5 py-4">
          <div className="min-w-0">
            {title && <h3 className="text-sm font-semibold text-slate-100">{title}</h3>}
            {subtitle && <p className="mt-0.5 text-xs text-slate-400">{subtitle}</p>}
          </div>
          {action && <div className="shrink-0">{action}</div>}
        </div>
      )}
      <div className="p-5">{children}</div>
    </section>
  );
}
