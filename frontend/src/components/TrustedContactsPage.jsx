import React, { useCallback, useEffect, useState } from 'react';
import { Edit3, Phone, Plus, Star, Trash2, Users } from 'lucide-react';
import {
  createContact,
  deleteContact,
  fetchContacts,
  updateContact,
} from '../api/client.js';
import { ConfirmationModal } from './ui/ConfirmationModal.jsx';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { EmptyState, ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';

const RELATIONSHIPS = ['Family', 'Spouse', 'Parent', 'Child', 'Sibling', 'Guardian', 'Friend', 'Other'];

export function TrustedContactsPage({ onNotify }) {
  const [contacts, setContacts] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [editingId, setEditingId] = useState(null);
  const [contactName, setContactName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [relationship, setRelationship] = useState('Family');
  const [isPrimary, setIsPrimary] = useState(false);

  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const loadContacts = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchContacts();
      setContacts(data?.items || []);
    } catch (err) {
      setError(err.message || 'Failed to load trusted contacts.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadContacts();
  }, [loadContacts]);

  const resetForm = () => {
    setEditingId(null);
    setContactName('');
    setPhoneNumber('');
    setRelationship('Family');
    setIsPrimary(false);
    setFormError('');
  };

  const handleStartEdit = (contact) => {
    setEditingId(contact.id);
    setContactName(contact.contact_name);
    setPhoneNumber(contact.phone_number);
    setRelationship(contact.relationship || 'Family');
    setIsPrimary(Boolean(contact.is_primary));
    setFormError('');
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    if (contactName.trim().length < 2) {
      setFormError('Contact name must be at least 2 characters.');
      return;
    }
    const cleanedPhone = phoneNumber.replace(/[\s\-().]+/g, '');
    if (!/^\+?[0-9]{7,15}$/.test(cleanedPhone)) {
      setFormError('Enter a valid phone number (7 to 15 digits, optional leading +).');
      return;
    }

    setSaving(true);
    try {
      const payload = {
        contact_name: contactName.trim(),
        phone_number: phoneNumber.trim(),
        relationship,
        is_primary: isPrimary,
      };
      if (editingId) {
        await updateContact(editingId, payload);
        if (onNotify) onNotify(`Updated trusted contact ${payload.contact_name}.`, 'success');
      } else {
        await createContact(payload);
        if (onNotify) onNotify(`Added trusted contact ${payload.contact_name}.`, 'success');
      }
      resetForm();
      await loadContacts();
    } catch (err) {
      setFormError(err.message || 'Unable to save contact.');
    } finally {
      setSaving(false);
    }
  };

  const handleSetPrimary = async (contact) => {
    try {
      await updateContact(contact.id, { is_primary: true });
      if (onNotify) onNotify(`${contact.contact_name} marked as primary contact.`, 'success');
      await loadContacts();
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to update primary contact.', 'error');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await deleteContact(deleteTarget.id);
      if (onNotify) onNotify(`Removed ${deleteTarget.contact_name}.`, 'success');
      if (editingId === deleteTarget.id) resetForm();
      setDeleteTarget(null);
      await loadContacts();
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to delete contact.', 'error');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Trusted Contacts"
        description="Manage saved family and emergency callback contacts used for safe verification workflows and guardian selection."
      />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
        {/* Form Card */}
        <div className="lg:col-span-2">
          <DashboardCard
            title={editingId ? 'Edit Trusted Contact' : 'Add Trusted Contact'}
            subtitle="Saved privately to your account only"
            action={<Plus className="h-4 w-4 text-[#38BDF8]" />}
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

              <div>
                <label
                  htmlFor="tc-name"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  Contact Name
                </label>
                <input
                  id="tc-name"
                  type="text"
                  value={contactName}
                  onChange={(e) => setContactName(e.target.value)}
                  placeholder="e.g. Priya Nair"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <div>
                <label
                  htmlFor="tc-phone"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  Phone Number
                </label>
                <input
                  id="tc-phone"
                  type="tel"
                  value={phoneNumber}
                  onChange={(e) => setPhoneNumber(e.target.value)}
                  placeholder="+91 98765 43210"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <div>
                <label
                  htmlFor="tc-relationship"
                  className="block text-xs font-medium text-slate-300 mb-1.5"
                >
                  Relationship
                </label>
                <select
                  id="tc-relationship"
                  value={relationship}
                  onChange={(e) => setRelationship(e.target.value)}
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                >
                  {RELATIONSHIPS.map((rel) => (
                    <option key={rel} value={rel}>
                      {rel}
                    </option>
                  ))}
                </select>
              </div>

              <label className="flex items-center gap-2.5 text-xs text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={isPrimary}
                  onChange={(e) => setIsPrimary(e.target.checked)}
                  className="h-4 w-4 rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6]"
                />
                <span>Set as primary callback contact</span>
              </label>

              <div className="flex flex-wrap gap-2 pt-1">
                <button
                  type="submit"
                  disabled={saving}
                  className="rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
                >
                  {saving ? 'Saving...' : editingId ? 'Save Changes' : 'Add Contact'}
                </button>
                {editingId && (
                  <button
                    type="button"
                    onClick={resetForm}
                    className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3.5 py-2 text-xs font-medium text-slate-300 hover:bg-[#17243A] transition"
                  >
                    Cancel Edit
                  </button>
                )}
              </div>
            </form>
          </DashboardCard>
        </div>

        {/* List Card */}
        <div className="lg:col-span-3">
          <DashboardCard
            title={`Saved Contacts (${contacts.length})`}
            subtitle="Only visible to your authenticated account"
            action={<Users className="h-4 w-4 text-[#22C55E]" />}
          >
            {loading ? (
              <LoadingSkeleton rows={3} variant="table" />
            ) : error ? (
              <ErrorState title="Failed to Load Contacts" message={error} onRetry={loadContacts} />
            ) : contacts.length === 0 ? (
              <EmptyState
                icon={Users}
                title="No trusted contacts added"
                description="Add at least one trusted family member or guardian contact to prepare callback and alert settings."
              />
            ) : (
              <div className="space-y-3">
                {contacts.map((c) => (
                  <div
                    key={c.id}
                    className="flex flex-wrap items-center justify-between gap-3 rounded-lg border border-[#1E2D45] bg-[#0D1424] p-3.5"
                  >
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="text-sm font-semibold text-slate-100">{c.contact_name}</p>
                        <span className="rounded-full border border-[#1E2D45] bg-[#17243A] px-2 py-0.5 text-[10px] font-medium text-slate-300">
                          {c.relationship}
                        </span>
                        {c.is_primary && (
                          <span className="inline-flex items-center gap-1 rounded-full border border-[#22C55E]/40 bg-[#22C55E]/15 px-2 py-0.5 text-[10px] font-semibold text-[#4ADE80]">
                            <Star className="h-2.5 w-2.5" />
                            Primary
                          </span>
                        )}
                      </div>
                      <p className="flex items-center gap-1.5 font-mono text-xs text-slate-400">
                        <Phone className="h-3 w-3 text-[#38BDF8]" />
                        {c.phone_number}
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-1.5">
                      {!c.is_primary && (
                        <button
                          type="button"
                          onClick={() => handleSetPrimary(c)}
                          className="rounded-lg border border-[#1E2D45] bg-[#111C30] px-2.5 py-1.5 text-[11px] font-medium text-slate-300 hover:bg-[#17243A] hover:text-white transition"
                        >
                          Make Primary
                        </button>
                      )}
                      <button
                        type="button"
                        onClick={() => handleStartEdit(c)}
                        aria-label={`Edit ${c.contact_name}`}
                        className="rounded-lg border border-[#1E2D45] bg-[#111C30] p-1.5 text-slate-300 hover:bg-[#17243A] hover:text-white transition"
                      >
                        <Edit3 className="h-3.5 w-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => setDeleteTarget(c)}
                        aria-label={`Delete ${c.contact_name}`}
                        className="rounded-lg border border-[#EF4444]/35 bg-[#EF4444]/10 p-1.5 text-[#FCA5A5] hover:bg-[#EF4444]/20 transition"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </DashboardCard>
        </div>
      </div>

      <ConfirmationModal
        open={Boolean(deleteTarget)}
        title="Delete Trusted Contact"
        message={
          deleteTarget
            ? `Remove "${deleteTarget.contact_name}" (${deleteTarget.phone_number}) from your trusted contacts?`
            : ''
        }
        confirmLabel="Remove Contact"
        busy={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => !deleting && setDeleteTarget(null)}
      />
    </div>
  );
}
