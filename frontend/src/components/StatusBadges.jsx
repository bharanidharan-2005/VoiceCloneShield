import React from 'react';
import { AlertTriangle, CheckCircle2, HelpCircle, ShieldAlert } from 'lucide-react';

const ASSESSMENT_STYLES = {
  likely_genuine: {
    label: 'Likely Genuine',
    badge: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35',
    banner: 'bg-emerald-950/40 border-emerald-500/40 text-emerald-100',
    icon: CheckCircle2,
  },
  suspicious: {
    label: 'Suspicious',
    badge: 'bg-rose-500/15 text-rose-300 border-rose-500/40',
    banner: 'bg-rose-950/40 border-rose-500/40 text-rose-100',
    icon: ShieldAlert,
  },
  inconclusive: {
    label: 'Inconclusive',
    badge: 'bg-amber-500/15 text-amber-300 border-amber-500/40',
    banner: 'bg-amber-950/40 border-amber-500/40 text-amber-100',
    icon: HelpCircle,
  },
  bona_fide: {
    label: 'Bona Fide',
    badge: 'bg-emerald-500/15 text-emerald-300 border-emerald-500/35',
    banner: 'bg-emerald-950/40 border-emerald-500/40 text-emerald-100',
    icon: CheckCircle2,
  },
  spoof_suspicious: {
    label: 'Spoof-Suspicious',
    badge: 'bg-rose-500/15 text-rose-300 border-rose-500/40',
    banner: 'bg-rose-950/40 border-rose-500/40 text-rose-100',
    icon: AlertTriangle,
  },
};

export function VerdictBadge({ verdict }) {
  const cfg = ASSESSMENT_STYLES[verdict] || ASSESSMENT_STYLES.inconclusive;
  const Icon = cfg.icon;
  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${cfg.badge}`}>
      <Icon className="h-3.5 w-3.5" />
      {cfg.label}
    </span>
  );
}

export function getAssessmentTheme(verdict) {
  return ASSESSMENT_STYLES[verdict] || ASSESSMENT_STYLES.inconclusive;
}

