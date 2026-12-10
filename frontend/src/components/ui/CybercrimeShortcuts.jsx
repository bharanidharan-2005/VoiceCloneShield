import React from 'react';
import { ExternalLink, PhoneCall, ShieldAlert } from 'lucide-react';

const REPORTING_RESOURCES = [
  {
    label: 'Call 1930 (Cyber Crime Helpline)',
    href: 'tel:1930',
    description: 'Immediate financial cyber-fraud reporting in India',
    external: false,
  },
  {
    label: 'cybercrime.gov.in',
    href: 'https://cybercrime.gov.in/',
    description: 'National Cyber Crime Reporting Portal',
    external: true,
  },
  {
    label: 'sancharsaathi.gov.in',
    href: 'https://sancharsaathi.gov.in/',
    description: 'Report suspected telecom / Chakshu fraud',
    external: true,
  },
];

export function CybercrimeShortcuts() {
  return (
    <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 space-y-3">
      <div className="flex items-start gap-2.5">
        <ShieldAlert className="h-4 w-4 shrink-0 text-[#F59E0B] mt-0.5" />
        <div>
          <h4 className="text-xs font-semibold text-slate-100">
            Official Cybercrime Reporting Shortcuts (India)
          </h4>
          <p className="mt-0.5 text-[11px] text-slate-400">
            Suspected fraudulent communication is not confirmed financial fraud. Verify via official
            channels before reporting.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-2.5 sm:grid-cols-3">
        {REPORTING_RESOURCES.map((item) => (
          <a
            key={item.href}
            href={item.href}
            target={item.external ? '_blank' : undefined}
            rel={item.external ? 'noopener noreferrer' : undefined}
            className="flex items-start justify-between gap-2 rounded-lg border border-[#1E2D45] bg-[#111C30] p-3 text-xs transition hover:border-[#3B82F6]/50 hover:bg-[#17243A]"
          >
            <div className="min-w-0">
              <p className="font-semibold text-[#38BDF8] truncate">{item.label}</p>
              <p className="mt-0.5 text-[11px] text-slate-400">{item.description}</p>
            </div>
            {item.external ? (
              <ExternalLink className="h-3.5 w-3.5 shrink-0 text-slate-400 mt-0.5" />
            ) : (
              <PhoneCall className="h-3.5 w-3.5 shrink-0 text-[#22C55E] mt-0.5" />
            )}
          </a>
        ))}
      </div>
    </div>
  );
}
