import React, { useEffect, useState } from 'react';
import {
  HardDrive,
  KeyRound,
  Lock,
  Monitor,
  Server,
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
      const msg = 'Access key saved for the current browser session.';
      setSavedNotice(msg);
      if (onNotify) onNotify(msg, 'success');
    } else {
      sessionStorage.removeItem('vcs_api_key');
      const msg = 'Access key cleared from browser session.';
      setSavedNotice(msg);
      if (onNotify) onNotify(msg, 'info');
    }
  };

  const handleClearKey = () => {
    setApiKeyInput('');
    sessionStorage.removeItem('vcs_api_key');
    const msg = 'Access key cleared from browser session.';
    setSavedNotice(msg);
    if (onNotify) onNotify(msg, 'info');
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Settings"
        description="Manage your account profile, privacy safeguards, audio retention rules, and workspace preferences."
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
        <DashboardCard
          title="Privacy & Data Protection"
          subtitle="Enforced automatically across every analysis"
          action={<Lock className="h-4 w-4 text-[#22C55E]" />}
        >
          <div className="space-y-2.5 text-xs">
            <PolicyRow label="Voiceprints & Speaker Identity" value="Never extracted or stored" />
            <PolicyRow label="External Cloud Uploads" value="Disabled (Local processing only)" />
            <PolicyRow label="Account Data Isolation" value="Private per user session" />
          </div>
        </DashboardCard>

        <DashboardCard
          title="Audio Retention Policy"
          subtitle="Controls how uploaded recordings are handled"
          action={<HardDrive className="h-4 w-4 text-[#8B5CF6]" />}
        >
          <div className="space-y-2.5 text-xs">
            <PolicyRow label="Default Handling" value="Deleted immediately after scan" />
            <PolicyRow
              label="Optional Consented Retention"
              value={
                health?.privacy_status?.server_retention_allowed
                  ? 'Available with explicit consent'
                  : 'Disabled by server policy'
              }
            />
          </div>
        </DashboardCard>

        <DashboardCard
          title="Interface & Accessibility"
          subtitle="Display and motion preferences"
          action={<Monitor className="h-4 w-4 text-[#38BDF8]" />}
        >
          <div className="space-y-2.5 text-xs">
            <PolicyRow label="Visual Theme" value="Dark Security Interface" />
            <PolicyRow label="Reduced Motion" value="Respects system preference" />
          </div>
        </DashboardCard>

        <DashboardCard
          title="Session Access Key (Optional)"
          subtitle="For servers configured with additional header key protection"
          action={<KeyRound className="h-4 w-4 text-[#38BDF8]" />}
        >
          <form onSubmit={handleSaveKey} className="space-y-3">
            <PolicyRow
              label="Additional Key Requirement"
              value={health?.privacy_status?.api_auth_enabled ? 'Required' : 'Not required'}
            />
            <div className="flex flex-wrap gap-2">
              <div className="relative flex-1 min-w-[200px]">
                <KeyRound className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                <input
                  type="password"
                  value={apiKeyInput}
                  onChange={(e) => setApiKeyInput(e.target.value)}
                  placeholder="Enter access key if required..."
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

      <DashboardCard
        title="System Status"
        subtitle="Active service availability"
        action={<Server className="h-4 w-4 text-[#38BDF8]" />}
      >
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-3 text-xs">
          <PolicyRow label="Platform" value={health?.app_name || 'VoiceClone Shield'} />
          <PolicyRow
            label="Protection Service"
            value={health?.status === 'healthy' ? 'Online' : 'Unavailable'}
          />
          <PolicyRow
            label="Storage Status"
            value={health?.database_connected ? 'Connected' : 'Unavailable'}
          />
        </div>
      </DashboardCard>
    </div>
  );
}

function PolicyRow({ label, value }) {
  return (
    <div className="flex items-center justify-between gap-3 rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2.5">
      <span className="text-slate-400">{label}</span>
      <span className="font-medium text-slate-100 text-right">{value}</span>
    </div>
  );
}
