import React, { useEffect, useState } from 'react';
import {
  HardDrive,
  KeyRound,
  Lock,
  Monitor,
  Server,
  SlidersHorizontal,
  UserCheck,
} from 'lucide-react';
import { updateProfile } from '../api/client.js';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { PageHeader } from './ui/PageHeader.jsx';

export function SettingsPage({ health, user, onUserUpdated, onNotify }) {
  const [firstName, setFirstName] = useState(user?.first_name || '');
  const [lastName, setLastName] = useState(user?.last_name || '');
  const [email, setEmail] = useState(user?.email || '');
  const [profileSaving, setProfileSaving] = useState(false);
  const [profileNotice, setProfileNotice] = useState('');
  const [profileError, setProfileError] = useState('');

  const [apiKeyInput, setApiKeyInput] = useState(
    () => sessionStorage.getItem('vcs_api_key') || '',
  );
  const [savedNotice, setSavedNotice] = useState('');

  useEffect(() => {
    setFirstName(user?.first_name || '');
    setLastName(user?.last_name || '');
    setEmail(user?.email || '');
  }, [user]);

  const handleSaveProfile = async (e) => {
    e.preventDefault();
    setProfileError('');
    setProfileNotice('');
    if (!email.trim().includes('@')) {
      setProfileError('Enter a valid email address.');
      return;
    }
    setProfileSaving(true);
    try {
      const updated = await updateProfile({
        first_name: firstName.trim(),
        last_name: lastName.trim(),
        email: email.trim(),
      });
      if (onUserUpdated) onUserUpdated(updated);
      setProfileNotice('Profile updated successfully.');
      if (onNotify) onNotify('Account profile updated.', 'success');
    } catch (err) {
      setProfileError(err.message || 'Unable to update profile.');
    } finally {
      setProfileSaving(false);
    }
  };

  const handleSaveKey = (e) => {
    e.preventDefault();
    if (apiKeyInput.trim()) {
      sessionStorage.setItem('vcs_api_key', apiKeyInput.trim());
      const msg = 'API key saved in sessionStorage for subsequent requests.';
      setSavedNotice(msg);
      if (onNotify) onNotify(msg, 'success');
    } else {
      sessionStorage.removeItem('vcs_api_key');
      const msg = 'API key cleared from sessionStorage.';
      setSavedNotice(msg);
      if (onNotify) onNotify(msg, 'info');
    }
  };

  const handleClearKey = () => {
    setApiKeyInput('');
    sessionStorage.removeItem('vcs_api_key');
    const msg = 'API key cleared from sessionStorage.';
    setSavedNotice(msg);
    if (onNotify) onNotify(msg, 'info');
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Platform Settings & Account Profile"
        description="Manage your user profile, active privacy posture, retention rules, API authentication configuration, and system runtime details."
      />

      {user && (
        <DashboardCard
          title="Account Profile"
          subtitle={`Signed in as ${user.username}`}
          action={<UserCheck className="h-4 w-4 text-[#38BDF8]" />}
        >
          <form onSubmit={handleSaveProfile} className="space-y-4" noValidate>
            {profileError && (
              <div
                role="alert"
                className="rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 px-3 py-2 text-xs text-red-200"
              >
                {profileError}
              </div>
            )}
            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
              <div>
                <label className="block text-xs font-medium text-slate-400 mb-1">Username</label>
                <input
                  type="text"
                  disabled
                  value={user.username || ''}
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2 font-mono text-xs text-slate-400"
                />
              </div>
              <div>
                <label
                  htmlFor="prof-email"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Email Address
                </label>
                <input
                  id="prof-email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>
              <div>
                <label
                  htmlFor="prof-first"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  First Name
                </label>
                <input
                  id="prof-first"
                  type="text"
                  value={firstName}
                  onChange={(e) => setFirstName(e.target.value)}
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>
              <div>
                <label
                  htmlFor="prof-last"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Last Name
                </label>
                <input
                  id="prof-last"
                  type="text"
                  value={lastName}
                  onChange={(e) => setLastName(e.target.value)}
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>
            </div>
            <div className="flex flex-wrap items-center gap-3">
              <button
                type="submit"
                disabled={profileSaving}
                className="rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
              >
                {profileSaving ? 'Saving Profile...' : 'Save Profile'}
              </button>
              {profileNotice && <p className="text-xs text-[#4ADE80]">{profileNotice}</p>}
            </div>
          </form>
        </DashboardCard>
      )}

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        {/* Appearance */}
        <DashboardCard
          title="Appearance"
          subtitle="Security Operations Center visual theme"
          action={<Monitor className="h-4 w-4 text-[#38BDF8]" />}
        >
          <div className="space-y-2.5 text-xs">
            <PolicyRow label="Active Theme" value="Dark SOC (#080D19)" />
            <PolicyRow label="Reduced Motion Support" value="System preference respected" />
          </div>
        </DashboardCard>

        {/* Privacy */}
        <DashboardCard
          title="Privacy Guarantees"
          subtitle="Enforced server-side across all analysis endpoints"
          action={<Lock className="h-4 w-4 text-[#22C55E]" />}
        >
          <div className="space-y-2.5 text-xs">
            <PolicyRow label="Voiceprints / Speaker Biometrics" value="Never extracted or stored" />
            <PolicyRow label="External Cloud Audio Upload" value="Disabled (local inference only)" />
          </div>
        </DashboardCard>

        {/* Audio Retention */}
        <DashboardCard
          title="Audio Retention Policy"
          subtitle="Controlled by backend ALLOW_AUDIO_RETENTION and explicit consent"
          action={<HardDrive className="h-4 w-4 text-[#8B5CF6]" />}
        >
          <div className="space-y-2.5 text-xs">
            <PolicyRow label="Default Raw Audio Handling" value="Deleted immediately after scan" />
            <PolicyRow
              label="Server Optional Retention"
              value={
                health?.privacy_status?.server_retention_allowed
                  ? 'Allowed with explicit user consent'
                  : 'Disabled by server policy'
              }
            />
          </div>
        </DashboardCard>

        {/* Application Preferences */}
        <DashboardCard
          title="Application Preferences & API Auth"
          subtitle="Session-scoped credentials sent via X-API-Key when backend auth is enabled"
          action={<SlidersHorizontal className="h-4 w-4 text-[#38BDF8]" />}
        >
          <form onSubmit={handleSaveKey} className="space-y-3">
            <PolicyRow
              label="Backend API Key Requirement"
              value={
                health?.privacy_status?.api_auth_enabled
                  ? 'Required (X-API-Key)'
                  : 'Disabled (Local Dev Mode)'
              }
            />
            <div className="flex flex-wrap gap-2">
              <div className="relative flex-1 min-w-[200px]">
                <KeyRound className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                <input
                  type="password"
                  value={apiKeyInput}
                  onChange={(e) => setApiKeyInput(e.target.value)}
                  placeholder="Enter X-API-Key..."
                  aria-label="API Key"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>
              <button
                type="submit"
                className="rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition"
              >
                Save Key
              </button>
              <button
                type="button"
                onClick={handleClearKey}
                className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2 text-xs font-medium text-slate-300 hover:bg-[#17243A] transition"
              >
                Clear
              </button>
            </div>
            {savedNotice && <p className="text-xs text-[#4ADE80]">{savedNotice}</p>}
          </form>
        </DashboardCard>
      </div>

      {/* System Information */}
      <DashboardCard
        title="System Information"
        subtitle="Runtime environment reported by Django REST Framework backend"
        action={<Server className="h-4 w-4 text-[#38BDF8]" />}
      >
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4 text-xs">
          <PolicyRow label="Application" value={health?.app_name || 'VoiceClone Shield'} />
          <PolicyRow label="Version" value={health?.app_version || '0.1.0-phase1'} />
          <PolicyRow label="Environment" value={health?.environment || 'development'} />
          <PolicyRow label="Database Dialect" value={health?.database_dialect || 'unknown'} />
        </div>
      </DashboardCard>
    </div>
  );
}

function PolicyRow({ label, value }) {
  return (
    <div className="flex items-center justify-between gap-3 rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2.5">
      <span className="text-slate-400">{label}</span>
      <span className="font-mono font-semibold text-slate-100 text-right">{value}</span>
    </div>
  );
}
