import React, { useState } from 'react';
import { KeyRound, Lock, Smartphone } from 'lucide-react';

export function SettingsPage({ health }) {
  const [apiKeyInput, setApiKeyInput] = useState(
    () => sessionStorage.getItem('vcs_api_key') || '',
  );
  const [savedNotice, setSavedNotice] = useState('');

  const handleSaveKey = (e) => {
    e.preventDefault();
    if (apiKeyInput.trim()) {
      sessionStorage.setItem('vcs_api_key', apiKeyInput.trim());
      setSavedNotice('API key saved in session storage for subsequent requests.');
    } else {
      sessionStorage.removeItem('vcs_api_key');
      setSavedNotice('API key cleared from session storage.');
    }
  };

  return (
    <div className="space-y-6">
      <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-4">
        <div className="flex items-center gap-2.5">
          <Lock className="h-5 w-5 text-emerald-400" />
          <div>
            <h2 className="text-base font-semibold text-slate-100">Privacy & Security Controls</h2>
            <p className="text-xs text-slate-400">
              Phase 1 prototype configuration and strict no-biometric guarantees.
            </p>
          </div>
        </div>

        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 text-xs">
          <PolicyRow label="Raw Audio Retained by Default" value="No (immediate cleanup)" />
          <PolicyRow
            label="Server Optional Retention Allowed"
            value={health?.privacy_status?.server_retention_allowed ? 'Enabled (requires consent)' : 'Disabled'}
          />
          <PolicyRow label="Voiceprints / Speaker ID Stored" value="Never" />
          <PolicyRow label="External Cloud Audio Upload" value="Never (local inference only)" />
          <PolicyRow
            label="Database Dialect"
            value={health?.database_dialect || 'unknown'}
          />
          <PolicyRow
            label="API Key Authentication"
            value={health?.privacy_status?.api_auth_enabled ? 'Required (X-API-Key)' : 'Disabled (Dev Mode)'}
          />
        </div>
      </div>

      <form onSubmit={handleSaveKey} className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-3">
        <div className="flex items-center gap-2">
          <KeyRound className="h-4 w-4 text-cyan-400" />
          <h3 className="text-sm font-semibold text-slate-100">Optional API Key Header (X-API-Key)</h3>
        </div>
        <p className="text-xs text-slate-400">
          When <code className="font-mono text-cyan-300">API_AUTH_ENABLED=true</code> on the backend, enter your key
          here (stored in browser <code className="font-mono">sessionStorage</code> only).
        </p>
        <div className="flex flex-wrap gap-2">
          <input
            type="password"
            value={apiKeyInput}
            onChange={(e) => setApiKeyInput(e.target.value)}
            placeholder="Enter X-API-Key..."
            className="flex-1 min-w-[220px] rounded-lg border border-slate-700 bg-slate-900 px-3 py-2 text-xs text-slate-100"
          />
          <button
            type="submit"
            className="rounded-lg bg-cyan-500 px-4 py-2 text-xs font-semibold text-slate-950 hover:bg-cyan-400"
          >
            Save Key
          </button>
        </div>
        {savedNotice && <p className="text-xs text-emerald-300">{savedNotice}</p>}
      </form>

      <div className="rounded-xl border border-slate-800 bg-[#0d1424] p-6 space-y-2">
        <div className="flex items-center gap-2">
          <Smartphone className="h-4 w-4 text-cyan-400" />
          <h3 className="text-sm font-semibold text-slate-100">Phase 2+ Android & Edge Integration Boundary</h3>
        </div>
        <p className="text-xs leading-relaxed text-slate-400">
          This web prototype deliberately does not perform SIM call interception, floating overlays, SMS automation,
          or UPI transaction interception. The <code className="font-mono text-cyan-300">AntiSpoofingDetector</code>{' '}
          and <code className="font-mono text-cyan-300">ASRAdapter</code> abstractions plus{' '}
          <code className="font-mono text-cyan-300">ml/experiments/export_aasist_onnx.py</code> prepare the model
          interfaces for future on-device ONNX Runtime Mobile deployment.
        </p>
      </div>
    </div>
  );
}

function PolicyRow({ label, value }) {
  return (
    <div className="flex items-center justify-between rounded-lg border border-slate-800 bg-[#080d1a] px-3 py-2.5">
      <span className="text-slate-400">{label}</span>
      <span className="font-mono font-semibold text-slate-200">{value}</span>
    </div>
  );
}

