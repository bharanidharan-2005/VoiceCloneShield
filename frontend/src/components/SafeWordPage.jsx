import React, { useCallback, useEffect, useState } from 'react';
import { CheckCircle2, KeyRound, Lock, ShieldCheck, Trash2 } from 'lucide-react';
import {
  deleteSafeWord,
  fetchSafeWordStatus,
  saveSafeWord,
  verifySafeWord,
} from '../api/client.js';
import { ConfirmationModal } from './ui/ConfirmationModal.jsx';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';

export function SafeWordPage({ onNotify }) {
  const [status, setStatus] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [question, setQuestion] = useState('');
  const [answer, setAnswer] = useState('');
  const [isEnabled, setIsEnabled] = useState(true);
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);

  const [testAnswer, setTestAnswer] = useState('');
  const [verifying, setVerifying] = useState(false);
  const [verifyResult, setVerifyResult] = useState(null);

  const [confirmRemove, setConfirmRemove] = useState(false);
  const [removing, setRemoving] = useState(false);

  const loadStatus = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchSafeWordStatus();
      setStatus(data);
      setQuestion(data.verification_question || '');
      setIsEnabled(data.configured ? Boolean(data.is_enabled) : true);
    } catch (err) {
      setError(err.message || 'Failed to load family safe-word status.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadStatus();
  }, [loadStatus]);

  const handleSave = async (e) => {
    e.preventDefault();
    setFormError('');
    setVerifyResult(null);

    if (question.trim().length < 5) {
      setFormError('Verification question must be at least 5 characters.');
      return;
    }
    if (!status?.configured && answer.trim().length < 2) {
      setFormError('Enter a secret safe-word answer (at least 2 characters).');
      return;
    }
    if (answer.trim() && answer.trim().length < 2) {
      setFormError('If updating the safe-word answer, enter at least 2 characters.');
      return;
    }

    setSaving(true);
    try {
      const payload = {
        verification_question: question.trim(),
        is_enabled: isEnabled,
      };
      if (answer.trim()) {
        payload.safe_word_answer = answer.trim();
      }
      const updated = await saveSafeWord(payload);
      setStatus(updated);
      setAnswer('');
      if (onNotify) onNotify('Family safe-word settings saved securely.', 'success');
    } catch (err) {
      setFormError(err.message || 'Failed to save family safe-word.');
    } finally {
      setSaving(false);
    }
  };

  const handleVerify = async (e) => {
    e.preventDefault();
    setVerifyResult(null);
    if (!testAnswer.trim()) return;
    setVerifying(true);
    try {
      const res = await verifySafeWord(testAnswer.trim());
      setVerifyResult(Boolean(res.verified));
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Verification check failed.', 'error');
    } finally {
      setVerifying(false);
    }
  };

  const handleRemove = async () => {
    setRemoving(true);
    try {
      const cleared = await deleteSafeWord();
      setStatus(cleared);
      setQuestion('');
      setAnswer('');
      setTestAnswer('');
      setVerifyResult(null);
      setIsEnabled(true);
      setConfirmRemove(false);
      if (onNotify) onNotify('Family safe-word configuration removed.', 'info');
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to remove safe-word.', 'error');
    } finally {
      setRemoving(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Family Safe-Word Verification"
        description="Configure a private family verification prompt and salted-hash safe word. The plaintext answer is never returned by APIs or included in forensic reports."
      />

      {loading ? (
        <LoadingSkeleton rows={2} />
      ) : error ? (
        <ErrorState title="Failed to Load Safe-Word Status" message={error} onRetry={loadStatus} />
      ) : (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
          <DashboardCard
            title="Configure Verification Prompt"
            subtitle="Answer is stored server-side as a salted PBKDF2 hash"
            action={
              <span
                className={`rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${
                  status?.configured && status?.is_enabled
                    ? 'border-[#22C55E]/40 bg-[#22C55E]/15 text-[#4ADE80]'
                    : 'border-[#1E2D45] bg-[#17243A] text-slate-400'
                }`}
              >
                {status?.configured
                  ? status.is_enabled
                    ? 'Active'
                    : 'Configured (Disabled)'
                  : 'Not Configured'}
              </span>
            }
          >
            <form onSubmit={handleSave} className="space-y-4" noValidate>
              {formError && (
                <div
                  role="alert"
                  className="rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 px-3 py-2 text-xs text-red-200"
                >
                  {formError}
                </div>
              )}

              <div>
                <label
                  htmlFor="sw-question"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  Family Verification Question
                </label>
                <input
                  id="sw-question"
                  type="text"
                  value={question}
                  onChange={(e) => setQuestion(e.target.value)}
                  placeholder="e.g. What was the name of our childhood dog?"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <div>
                <label
                  htmlFor="sw-answer"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  {status?.configured
                    ? 'New Safe-Word Answer (leave blank to keep existing)'
                    : 'Secret Safe-Word Answer'}
                </label>
                <div className="relative">
                  <KeyRound className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                  <input
                    id="sw-answer"
                    type="password"
                    autoComplete="off"
                    value={answer}
                    onChange={(e) => setAnswer(e.target.value)}
                    placeholder={
                      status?.configured
                        ? 'Stored securely (not retrievable)'
                        : 'Enter shared secret phrase'
                    }
                    className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                  />
                </div>
              </div>

              <label className="flex items-center gap-2.5 text-xs text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={isEnabled}
                  onChange={(e) => setIsEnabled(e.target.checked)}
                  className="h-4 w-4 rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6]"
                />
                <span>Enable family safe-word verification</span>
              </label>

              <div className="flex flex-wrap items-center gap-2.5 pt-1">
                <button
                  type="submit"
                  disabled={saving}
                  className="rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
                >
                  {saving ? 'Saving...' : 'Save Safe-Word'}
                </button>
                {status?.configured && (
                  <button
                    type="button"
                    onClick={() => setConfirmRemove(true)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-[#EF4444]/40 bg-[#EF4444]/10 px-3 py-2 text-xs font-medium text-red-200 hover:bg-[#EF4444]/20 transition"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Remove
                  </button>
                )}
              </div>
            </form>
          </DashboardCard>

          <div className="space-y-6">
            <DashboardCard
              title="Security Guarantees"
              subtitle="Zero plaintext retrieval or forensic leakage"
              action={<Lock className="h-4 w-4 text-[#22C55E]" />}
            >
              <ul className="space-y-2.5 text-xs text-slate-300 leading-relaxed">
                <li className="flex items-start gap-2">
                  <ShieldCheck className="h-4 w-4 shrink-0 text-[#38BDF8] mt-0.5" />
                  <span>
                    Stored using Django PBKDF2 salted hashing — even database read access does not
                    reveal your plaintext safe word.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <ShieldCheck className="h-4 w-4 shrink-0 text-[#38BDF8] mt-0.5" />
                  <span>
                    Never returned in API responses, application logs, or downloadable PDF/JSON
                    forensic reports.
                  </span>
                </li>
                <li className="flex items-start gap-2">
                  <ShieldCheck className="h-4 w-4 shrink-0 text-[#38BDF8] mt-0.5" />
                  <span>
                    Never expose the safe word to callers; wait for an unexpected caller claiming
                    an emergency to state it or verify on a trusted callback.
                  </span>
                </li>
              </ul>
            </DashboardCard>

            {status?.configured && status?.is_enabled && (
              <DashboardCard
                title="Test Safe-Word Check"
                subtitle="Verify a candidate answer without revealing the stored secret"
                action={<CheckCircle2 className="h-4 w-4 text-[#38BDF8]" />}
              >
                <form onSubmit={handleVerify} className="space-y-3">
                  <p className="text-xs text-slate-400">
                    Question: <span className="text-slate-200">{status.verification_question}</span>
                  </p>
                  <div className="flex flex-wrap gap-2">
                    <input
                      type="password"
                      value={testAnswer}
                      onChange={(e) => setTestAnswer(e.target.value)}
                      placeholder="Enter candidate answer to test..."
                      aria-label="Test Safe-Word Answer"
                      className="flex-1 min-w-[180px] rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                    />
                    <button
                      type="submit"
                      disabled={verifying}
                      className="rounded-lg border border-[#3B82F6]/50 bg-[#3B82F6]/20 px-4 py-2 text-xs font-semibold text-[#38BDF8] hover:bg-[#3B82F6]/30 transition disabled:opacity-50"
                    >
                      {verifying ? 'Checking...' : 'Check Match'}
                    </button>
                  </div>
                  {verifyResult === true && (
                    <p className="text-xs font-medium text-[#4ADE80]">
                      Match verified against stored hash.
                    </p>
                  )}
                  {verifyResult === false && (
                    <p className="text-xs font-medium text-[#FCA5A5]">
                      Answer does not match the configured safe word.
                    </p>
                  )}
                </form>
              </DashboardCard>
            )}
          </div>
        </div>
      )}

      <ConfirmationModal
        open={confirmRemove}
        title="Remove Family Safe-Word"
        message="This will permanently delete your stored safe-word question and hashed answer. You can configure a new one at any time."
        confirmLabel="Remove Safe-Word"
        busy={removing}
        onConfirm={handleRemove}
        onCancel={() => !removing && setConfirmRemove(false)}
      />
    </div>
  );
}
