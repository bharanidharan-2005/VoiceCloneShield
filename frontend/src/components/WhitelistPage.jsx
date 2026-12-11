import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Building2,
  Edit3,
  Plus,
  Search,
  ShieldCheck,
  ToggleLeft,
  ToggleRight,
  Trash2,
} from 'lucide-react';
import {
  createWhitelistEntry,
  deleteWhitelistEntry,
  fetchWhitelist,
  updateWhitelistEntry,
} from '../api/client.js';
import { ConfirmationModal } from './ui/ConfirmationModal.jsx';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { EmptyState, ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';

const CATEGORIES = [
  { value: 'bank', label: 'Banking & Finance' },
  { value: 'telecom', label: 'Telecom & Mobile' },
  { value: 'government', label: 'Government / Utility' },
  { value: 'healthcare', label: 'Healthcare' },
  { value: 'delivery', label: 'Delivery & E-Commerce' },
  { value: 'other', label: 'Other' },
];

const CATEGORY_LABELS = Object.fromEntries(CATEGORIES.map((c) => [c.value, c.label]));

export function WhitelistPage({ onNotify }) {
  const [entries, setEntries] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [searchQuery, setSearchQuery] = useState('');
  const [categoryFilter, setCategoryFilter] = useState('');
  const [statusFilter, setStatusFilter] = useState('');

  const [editingId, setEditingId] = useState(null);
  const [businessName, setBusinessName] = useState('');
  const [phoneNumber, setPhoneNumber] = useState('');
  const [category, setCategory] = useState('bank');
  const [notes, setNotes] = useState('');
  const [isActive, setIsActive] = useState(true);
  const [formError, setFormError] = useState('');
  const [saving, setSaving] = useState(false);

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const loadWhitelist = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await fetchWhitelist();
      setEntries(data?.items || []);
    } catch (err) {
      setError(err.message || 'Failed to load trusted business whitelist.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadWhitelist();
  }, [loadWhitelist]);

  const filteredEntries = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return entries.filter((entry) => {
      if (categoryFilter && entry.category !== categoryFilter) return false;
      if (statusFilter === 'active' && !entry.is_active) return false;
      if (statusFilter === 'disabled' && entry.is_active) return false;
      if (q) {
        const hay = `${entry.business_name} ${entry.phone_number} ${entry.notes || ''}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [entries, searchQuery, categoryFilter, statusFilter]);

  const resetForm = () => {
    setEditingId(null);
    setBusinessName('');
    setPhoneNumber('');
    setCategory('bank');
    setNotes('');
    setIsActive(true);
    setFormError('');
  };

  const handleStartEdit = (entry) => {
    setEditingId(entry.id);
    setBusinessName(entry.business_name);
    setPhoneNumber(entry.phone_number);
    setCategory(entry.category || 'other');
    setNotes(entry.notes || '');
    setIsActive(Boolean(entry.is_active));
    setFormError('');
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    if (businessName.trim().length < 2) {
      setFormError('Business name must be at least 2 characters.');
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
        business_name: businessName.trim(),
        phone_number: phoneNumber.trim(),
        category,
        notes: notes.trim(),
        is_active: isActive,
      };
      if (editingId) {
        await updateWhitelistEntry(editingId, payload);
        if (onNotify) onNotify(`Updated whitelist entry ${payload.business_name}.`, 'success');
      } else {
        await createWhitelistEntry(payload);
        if (onNotify) onNotify(`Added ${payload.business_name} to your whitelist.`, 'success');
      }
      resetForm();
      await loadWhitelist();
    } catch (err) {
      setFormError(err.message || 'Unable to save business entry.');
    } finally {
      setSaving(false);
    }
  };

  const handleToggleActive = async (entry) => {
    try {
      await updateWhitelistEntry(entry.id, { is_active: !entry.is_active });
      if (onNotify) {
        onNotify(
          `${entry.business_name} ${!entry.is_active ? 'enabled' : 'disabled'}.`,
          'info',
        );
      }
      await loadWhitelist();
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to update status.', 'error');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await deleteWhitelistEntry(deleteTarget.id);
      if (onNotify) onNotify(`Deleted ${deleteTarget.business_name} from whitelist.`, 'success');
      if (editingId === deleteTarget.id) resetForm();
      setDeleteTarget(null);
      await loadWhitelist();
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to delete whitelist entry.', 'error');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Trusted Businesses"
        description="Save official customer-service numbers you personally trust. Saved entries are marked as trusted by you for reference and do not automatically verify incoming callers or bypass voice analysis."
      />

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-5">
        {/* Form */}
        <div className="lg:col-span-2">
          <DashboardCard
            title={editingId ? 'Edit Business Entry' : 'Add Trusted Business Number'}
            subtitle="Entries remain user-trusted until removed or disabled"
            action={<Plus className="h-4 w-4 text-[#38BDF8]" />}
          >
            <form onSubmit={handleSubmit} className="space-y-3.5" noValidate>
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
                  htmlFor="wl-name"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Business Name
                </label>
                <input
                  id="wl-name"
                  type="text"
                  value={businessName}
                  onChange={(e) => setBusinessName(e.target.value)}
                  placeholder="e.g. HDFC Bank Support"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <div>
                <label
                  htmlFor="wl-phone"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Phone Number
                </label>
                <input
                  id="wl-phone"
                  type="tel"
                  value={phoneNumber}
                  onChange={(e) => setPhoneNumber(e.target.value)}
                  placeholder="18002026161"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <div>
                <label
                  htmlFor="wl-category"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Category
                </label>
                <select
                  id="wl-category"
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
                >
                  {CATEGORIES.map((c) => (
                    <option key={c.value} value={c.value}>
                      {c.label}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label
                  htmlFor="wl-notes"
                  className="block text-xs font-medium text-slate-300 mb-1"
                >
                  Notes (Optional)
                </label>
                <textarea
                  id="wl-notes"
                  rows={2}
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  placeholder="e.g. Official helpline listed on card back"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <label className="flex items-center gap-2.5 text-xs text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={isActive}
                  onChange={(e) => setIsActive(e.target.checked)}
                  className="h-4 w-4 rounded border-[#1E2D45] bg-[#080D19] text-[#3B82F6]"
                />
                <span>Entry is active</span>
              </label>

              <div className="flex flex-wrap gap-2 pt-1">
                <button
                  type="submit"
                  disabled={saving}
                  className="rounded-lg bg-[#3B82F6] px-4 py-2 text-xs font-semibold text-white hover:bg-blue-500 transition disabled:opacity-50"
                >
                  {saving ? 'Saving...' : editingId ? 'Save Changes' : 'Add to Whitelist'}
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

        {/* List & Search */}
        <div className="lg:col-span-3">
          <DashboardCard
            title={`Saved Businesses (${filteredEntries.length})`}
            subtitle="Entries carry a personal-trust label and are private to your account"
            action={<Building2 className="h-4 w-4 text-[#38BDF8]" />}
          >
            {/* Search & Filters */}
            <div className="mb-4 grid grid-cols-1 gap-2.5 sm:grid-cols-3">
              <div className="relative">
                <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
                <input
                  type="text"
                  value={searchQuery}
                  onChange={(e) => setSearchQuery(e.target.value)}
                  placeholder="Search business or number..."
                  aria-label="Search Whitelist"
                  className="w-full rounded-lg border border-[#1E2D45] bg-[#080D19] pl-8 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
                />
              </div>

              <select
                value={categoryFilter}
                onChange={(e) => setCategoryFilter(e.target.value)}
                aria-label="Filter by Category"
                className="rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
              >
                <option value="">All Categories</option>
                {CATEGORIES.map((c) => (
                  <option key={c.value} value={c.value}>
                    {c.label}
                  </option>
                ))}
              </select>

              <select
                value={statusFilter}
                onChange={(e) => setStatusFilter(e.target.value)}
                aria-label="Filter by Status"
                className="rounded-lg border border-[#1E2D45] bg-[#080D19] px-3 py-2 text-xs text-slate-100 focus:border-[#3B82F6] focus:outline-none"
              >
                <option value="">All Statuses</option>
                <option value="active">Active Only</option>
                <option value="disabled">Disabled Only</option>
              </select>
            </div>

            {loading ? (
              <LoadingSkeleton rows={3} variant="table" />
            ) : error ? (
              <ErrorState title="Failed to Load Whitelist" message={error} onRetry={loadWhitelist} />
            ) : filteredEntries.length === 0 ? (
              <EmptyState
                icon={Building2}
                title={entries.length === 0 ? 'No whitelisted numbers yet' : 'No matching entries'}
                description={
                  entries.length === 0
                    ? 'Add official helplines you personally verified and want marked as trusted by you.'
                    : 'Clear or adjust your search and category filters.'
                }
              />
            ) : (
              <div className="space-y-3">
                {filteredEntries.map((item) => (
                  <div
                    key={item.id}
                    className={`rounded-lg border p-3.5 transition ${
                      item.is_active
                        ? 'border-[#1E2D45] bg-[#0D1424]'
                        : 'border-[#1E2D45]/60 bg-[#0D1424]/50 opacity-75'
                    }`}
                  >
                    <div className="flex flex-wrap items-start justify-between gap-3">
                      <div className="min-w-0 space-y-1">
                        <div className="flex flex-wrap items-center gap-2">
                          <p className="text-sm font-semibold text-slate-100">
                            {item.business_name}
                          </p>
                          <span className="rounded-full border border-[#1E2D45] bg-[#17243A] px-2 py-0.5 text-[10px] text-slate-300">
                            {CATEGORY_LABELS[item.category] || item.category}
                          </span>
                          <span className="inline-flex items-center gap-1 rounded-full border border-[#3B82F6]/35 bg-[#3B82F6]/15 px-2 py-0.5 text-[10px] font-medium text-[#38BDF8]">
                            <ShieldCheck className="h-2.5 w-2.5" />
                            {item.trust_label || 'Marked as trusted by you'}
                          </span>
                        </div>

                        <p className="font-mono text-xs text-slate-300">{item.phone_number}</p>
                        {item.notes && <p className="text-[11px] text-slate-400">{item.notes}</p>}
                      </div>

                      <div className="flex flex-wrap items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() => handleToggleActive(item)}
                          title={item.is_active ? 'Disable entry' : 'Enable entry'}
                          className="inline-flex items-center gap-1 rounded-lg border border-[#1E2D45] bg-[#111C30] px-2.5 py-1.5 text-[11px] font-medium text-slate-200 hover:bg-[#17243A] transition"
                        >
                          {item.is_active ? (
                            <>
                              <ToggleRight className="h-3.5 w-3.5 text-[#22C55E]" />
                              Active
                            </>
                          ) : (
                            <>
                              <ToggleLeft className="h-3.5 w-3.5 text-slate-500" />
                              Disabled
                            </>
                          )}
                        </button>
                        <button
                          type="button"
                          onClick={() => handleStartEdit(item)}
                          aria-label={`Edit ${item.business_name}`}
                          className="rounded-lg border border-[#1E2D45] bg-[#111C30] p-1.5 text-slate-300 hover:bg-[#17243A] hover:text-white transition"
                        >
                          <Edit3 className="h-3.5 w-3.5" />
                        </button>
                        <button
                          type="button"
                          onClick={() => setDeleteTarget(item)}
                          aria-label={`Delete ${item.business_name}`}
                          className="rounded-lg border border-[#EF4444]/35 bg-[#EF4444]/10 p-1.5 text-[#FCA5A5] hover:bg-[#EF4444]/20 transition"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </div>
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
        title="Delete Whitelisted Business"
        message={
          deleteTarget
            ? `Delete "${deleteTarget.business_name}" (${deleteTarget.phone_number}) from your trusted business whitelist?`
            : ''
        }
        confirmLabel="Delete Entry"
        busy={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => !deleting && setDeleteTarget(null)}
      />
    </div>
  );
}
