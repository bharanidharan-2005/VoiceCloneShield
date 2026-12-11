import React from 'react';
import { AlertTriangle, CheckCircle2, HelpCircle, ShieldAlert } from 'lucide-react';

export const STATUS_STYLES = {
  likely_genuine: {
    label: 'Likely Genuine',
    tier: 'Lower Risk',
    badge: 'bg-[#22C55E]/15 text-[#4ADE80] border-[#22C55E]/35',
    banner: 'bg-[#111C30] border-[#22C55E]/40 text-slate-100',
    bar: '#22C55E',
    icon: CheckCircle2,
  },
  suspicious: {
    label: 'Suspicious',
    tier: 'High Risk',
    badge: 'bg-[#EF4444]/15 text-[#F87171] border-[#EF4444]/40',
    banner: 'bg-[#111C30] border-[#EF4444]/45 text-slate-100',
    bar: '#EF4444',
    icon: ShieldAlert,
  },
  inconclusive: {
    label: 'Inconclusive',
    tier: 'Caution',
    badge: 'bg-[#F59E0B]/15 text-[#FBBF24] border-[#F59E0B]/40',
    banner: 'bg-[#111C30] border-[#F59E0B]/45 text-slate-100',
    bar: '#F59E0B',
    icon: HelpCircle,
  },
  bona_fide: {
    label: 'Authentic Voice',
    tier: 'Lower Risk',
    badge: 'bg-[#22C55E]/15 text-[#4ADE80] border-[#22C55E]/35',
    banner: 'bg-[#111C30] border-[#22C55E]/40 text-slate-100',
    bar: '#22C55E',
    icon: CheckCircle2,
  },
  spoof_suspicious: {
    label: 'Synthetic / Spoofed',
    tier: 'High Risk',
    badge: 'bg-[#EF4444]/15 text-[#F87171] border-[#EF4444]/40',
    banner: 'bg-[#111C30] border-[#EF4444]/45 text-slate-100',
    bar: '#EF4444',
    icon: AlertTriangle,
  },
};

export function StatusBadge({ verdict, size = 'sm' }) {
  const cfg = STATUS_STYLES[verdict] || STATUS_STYLES.inconclusive;
  const Icon = cfg.icon;
  const pad = size === 'md' ? 'px-3 py-1 text-xs' : 'px-2.5 py-0.5 text-[11px]';
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border font-semibold whitespace-nowrap ${pad} ${cfg.badge}`}
    >
      <Icon className="h-3.5 w-3.5 shrink-0" />
      <span>{cfg.label}</span>
    </span>
  );
}

export function getAssessmentTheme(verdict) {
  return STATUS_STYLES[verdict] || STATUS_STYLES.inconclusive;
}
