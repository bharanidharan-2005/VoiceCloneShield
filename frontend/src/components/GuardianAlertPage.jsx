import React, { useCallback, useEffect, useState } from 'react';
import { BellRing, Info, ShieldAlert, UserCheck } from 'lucide-react';
import {
  fetchContacts,
  fetchGuardianSettings,
  updateGuardianSettings,
} from '../api/client.js';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';

const METHODS = [
  { value: 'push_notification', label: 'Push Notification (Future Companion App)' },
  { value: 'user_confirmed_sms', label: 'User-Confirmed SMS Intent' },
  { value: 'email_alert', label: 'Email Alert (When Configured)' },
];

const THRESHOLDS = [
  { value: 'high_confidence_suspicious', label: 'High-Confidence Suspicious Only' },
  { value: 'any_suspicious', label: 'Any Suspicious Assessment' },
];

export function GuardianAlertPage({ onNotify, onNavigate }) {
  const [contacts, setContacts] = useState([]);
  const [enabled, setEnabled] = useState(false);
  const [guardianContact, setGuardianContact] = useState('');
  const [notificationMethod, setNotificationMethod] = useState('push_notification');
  const [alertThreshold, setAlertThreshold] = useState('high_confidence_suspicious');
  const [explicitConsent, setExplicitConsent] = useState(false);
  const [phaseNotice, setPhaseNotice] = useState('');
  const [contactDetail, setContactDetail] = useState(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [g, c] = await Promise.all([fetchGuardianSettings(), fetchContacts()]);
      setContacts(c?.items || []);
      setEnabled(Boolean(g.enabled));
      setGuardianContact(g.guardian_contact || '');
      setNotificationMethod(g.notification_method || 'push_notification');
      setAlertThreshold(g.alert_threshold || 'high_confidence_suspicious');
      setExplicitConsent(Boolean(g.explicit_consent));
      setPhaseNotice(g.phase_notice || '');
      setContactDetail(g.guardian_contact_detail || null);
    } catch (err) {
      setError(err.message || 'Failed to load guardian alert configuration.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');

    if (enabled && !guardianContact) {
      setFormError('Select a trusted guardian contact before enabling Guardian Alert Mode.');
      return;
    }
    if (enabled && !explicitConsent) {
      setFormError('Explicit user consent is required to enable Guardian Alert Mode.');
      return;
    }

    setSaving(true);
    try {
      const updated = await updateGuardianSettings({
        enabled,
        guardian_contact: guardianContact || null,
        notification_method: notificationMethod,
        alert_threshold: alertThreshold,
        explicit_consent: explicitConsent,
      });
      setContactDetail(updated.guardian_contact_detail || null);
      setPhaseNotice(updated.phase_notice || '');
      if (onNotify) onNotify('Guardian alert preferences saved.', 'success');
    } catch (err) {
      setFormError(err.message || 'Failed to update guardian alert settings.');
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Guardian Alert Settings"
        description="Configure senior-citizen and family guardian preferences for future companion alerts. Alerts send metadata only — never call audio or transcripts."
      />

      {/* Explicit Phase 2 Scope Notice */}
      <div className="flex items-start gap-3 rounded-xl border border-[#F59E0B]/40 bg-[#F59E0B]/10 p-4 text-xs text-amber-100">
        <ShieldAlert className="h-4 w-4 shrink-0 text-[#F59E0B] mt-0.5" />
        <div className="space-y-1 leading-relaxed">
          <p className="font-semibold text-[#FBBF24]">
            Phase 2 Web App Scope: Configuration Management Only
          </p>
          <p className="text-amber-200/90">
            {phaseNotice ||
              'Configuration only in Phase 2 Web App. No automatic live-call alerts or automated SMS messages are sent in this phase.'}
          </p>
        </div>
      </div>

      {loading ? (
        <LoadingSkeleton rows={2} />
      ) : error ? (
        <ErrorState title="Failed to Load Settings" message={error} onRetry={loadData} />
      ) : (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
          <div className="lg:col-span-2">
            <DashboardCard
              title="Guardian Preferences"
              subtitle="Choose a saved trusted contact and notification rule"
              action={<BellRing className="h-4 w-4 text-[#38BDF8]" />}
            >
              <form onSubmit={handleSubmit} className="space-y-4" noValidate>
                {formError && (
                  <div
                    role="alert"
                    className="rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 px-3 py-2 text-xs text-red-200"
                  >
                    {formError}
                  </div>
                )}

                <label className="flex items-center justify-between gap-3 rounded-lg border border-[#1E2D45] bg-[#0D1424] px-4 py-3 cursor-pointer">
                  <div>
                    <p className="text-xs font-semibold text-slate-100">
                      Enable Guardian Alert Mode
                    </p>
                    <p className="text-[11px] text-slate-400">
                      Marks guardian alert preference active for your account profile.
                    </p>
                  </div>
                  <input
                    type="checkbox"
                    checked={enabled}
                    onChange={(e) => setEnabled(e.target.checked)}
                    aria-label="Enable Guardian Alert Mode"
                    className="h-4 w-4 rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6]"
                  />
                </label>

                <div>
                  <div className="flex items-center justify-between mb-1.5">
                    <label
                      htmlFor="ga-contact"
                      className="block text-xs font-medium text-slate-300"
                    >
                      Trusted Guardian Contact
                    </label>
                    {contacts.length === 0 && onNavigate && (
                      <button
                        type="button"
                        onClick={() => onNavigate('contacts')}
                        className="text-[11px] font-medium text-[#38BDF8] hover:underline"
                      >
                        Add a contact first
                      </button>
                    )}
                  </div>
                  <select
                    id="ga-contact"
                    value={guardianContact}
                    onChange={(e) => setGuardianContact(e.target.value)}
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                  >
                    <option value="">-- No guardian selected --</option>
                    {contacts.map((c) => (
                      <option key={c.id} value={c.id}>
                        {c.contact_name} ({c.relationship}) — {c.phone_number}
                      </option>
                    ))}
                  </select>
                </div>

                <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                  <div>
                    <label
                      htmlFor="ga-method"
                      className="block text-xs font-medium text-slate-300 mb-1.5"
                    >
                      Preferred Alert Channel
                    </label>
                    <select
                      id="ga-method"
                      value={notificationMethod}
                      onChange={(e) => setNotificationMethod(e.target.value)}
                      className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                    >
                      {METHODS.map((m) => (
                        <option key={m.value} value={m.value}>
                          {m.label}
                        </option>
                      ))}
                    </select>
                  </div>

                  <div>
                    <label
                      htmlFor="ga-threshold"
                      className="block text-xs font-medium text-slate-300 mb-1.5"
                    >
                      Trigger Threshold
                    </label>
                    <select
                      id="ga-threshold"
                      value={alertThreshold}
                      onChange={(e) => setAlertThreshold(e.target.value)}
                      className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                    >
                      {THRESHOLDS.map((t) => (
                        <option key={t.value} value={t.value}>
                          {t.label}
                        </option>
                      ))}
                    </select>
                  </div>
                </div>

                <label className="flex items-start gap-2.5 rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3 text-xs text-slate-300 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={explicitConsent}
                    onChange={(e) => setExplicitConsent(e.target.checked)}
                    className="mt-0.5 h-4 w-4 rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6]"
                  />
                  <span>
                    I explicitly consent to configuring a trusted guardian alert preference. No call
                    audio or transcripts will ever be shared or transmitted.
                  </span>
                </label>

                <button
                  type="submit"
                  disabled={saving}
                  className="rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
                >
                  {saving ? 'Saving...' : 'Save Guardian Settings'}
                </button>
              </form>
            </DashboardCard>
          </div>

          <div className="space-y-6">
            <DashboardCard
              title="Active Configuration"
              subtitle="Current stored guardian policy"
              action={<UserCheck className="h-4 w-4 text-[#22C55E]" />}
            >
              <div className="space-y-2.5 text-xs">
                <InfoRow
                  label="Status"
                  value={enabled ? 'Enabled (Config Saved)' : 'Disabled'}
                />
                <InfoRow
                  label="Assigned Guardian"
                  value={
                    contactDetail
                      ? `${contactDetail.contact_name} (${contactDetail.phone_number})`
                      : 'None assigned'
                  }
                />
                <InfoRow
                  label="Consent Recorded"
                  value={explicitConsent ? 'Yes' : 'No'}
                />
                <InfoRow label="Audio / Transcript Shared" value="Never" />
              </div>
            </DashboardCard>

            <div className="rounded-xl border border-[#1E2D45] bg-[#0D1424] p-4 text-xs text-slate-400 space-y-2">
              <div className="flex items-center gap-2 text-slate-200 font-semibold">
                <Info className="h-4 w-4 text-[#38BDF8]" />
                Privacy-First Guardian Design
              </div>
              <p className="leading-relaxed">
                Future companion integration will require device-level user approval and will transmit
                only minimal risk-alert metadata — never private voice recordings or full transcripts.
              </p>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function InfoRow({ label, value }) {
  return (
    <div className="flex items-center justify-between gap-2 rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2">
      <span className="text-slate-400">{label}</span>
      <span className="font-medium text-slate-100 text-right">{value}</span>
    </div>
  );
}
