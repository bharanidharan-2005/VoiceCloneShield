import React from 'react';

export function PageHeader({ title, description, actions, badge }) {
  return (
    <div className="flex flex-wrap items-start justify-between gap-4 border-b border-[#1E2D45] pb-4">
      <div className="min-w-0 space-y-1">
        <div className="flex flex-wrap items-center gap-2.5">
          <h2 className="text-lg font-semibold tracking-tight text-slate-50">{title}</h2>
          {badge}
        </div>
        {description && <p className="text-xs sm:text-sm text-slate-400 max-w-2xl">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}
