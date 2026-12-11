import React, { useMemo, useState } from 'react';
import {
  ChevronLeft,
  ChevronRight,
  Download,
  Eye,
  FileText,
  History,
  Search,
  Trash2,
} from 'lucide-react';
import { deleteAnalysis, downloadReportPdf } from '../api/client.js';
import { ConfirmationModal } from './ui/ConfirmationModal.jsx';
import { DashboardCard } from './ui/DashboardCard.jsx';
import { DataTable } from './ui/DataTable.jsx';
import { EmptyState, ErrorState, LoadingSkeleton } from './ui/FeedbackStates.jsx';
import { PageHeader } from './ui/PageHeader.jsx';
import { StatusBadge } from './ui/StatusBadge.jsx';

const PAGE_SIZE = 10;

export function HistoryPage({
  history,
  loading,
  error,
  onRefresh,
  onOpenAnalysis,
  onOpenReport,
  onNotify,
}) {
  const [searchQuery, setSearchQuery] = useState('');
  const [assessmentFilter, setAssessmentFilter] = useState('');
  const [dateFilter, setDateFilter] = useState('all');
  const [sortBy, setSortBy] = useState('newest');
  const [page, setPage] = useState(1);

  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const filteredItems = useMemo(() => {
    const raw = history?.items || [];
    const q = searchQuery.trim().toLowerCase();
    const now = Date.now();
    const maxAgeMs =
      dateFilter === '24h'
        ? 24 * 60 * 60 * 1000
        : dateFilter === '7d'
          ? 7 * 24 * 60 * 60 * 1000
          : dateFilter === '30d'
            ? 30 * 24 * 60 * 60 * 1000
            : null;

    const filtered = raw.filter((item) => {
      if (assessmentFilter && item.overall_assessment !== assessmentFilter) return false;
      if (q) {
        const matchName = item.filename.toLowerCase().includes(q);
        const matchId = item.analysis_id.toLowerCase().includes(q);
        if (!matchName && !matchId) return false;
      }
      if (maxAgeMs) {
        const ts = new Date(item.created_at).getTime();
        if (Number.isFinite(ts) && now - ts > maxAgeMs) return false;
      }
      return true;
    });

    return [...filtered].sort((a, b) => {
      if (sortBy === 'oldest') return new Date(a.created_at) - new Date(b.created_at);
      if (sortBy === 'duration_desc') return (b.duration_sec || 0) - (a.duration_sec || 0);
      if (sortBy === 'filename_asc') return a.filename.localeCompare(b.filename);
      return new Date(b.created_at) - new Date(a.created_at);
    });
  }, [history, searchQuery, assessmentFilter, dateFilter, sortBy]);

  const totalPages = Math.max(1, Math.ceil(filteredItems.length / PAGE_SIZE));
  const safePage = Math.min(page, totalPages);
  const pagedItems = filteredItems.slice((safePage - 1) * PAGE_SIZE, safePage * PAGE_SIZE);

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    try {
      await deleteAnalysis(deleteTarget.analysis_id);
      if (onNotify) onNotify(`Deleted analysis record ${deleteTarget.filename}.`, 'success');
      setDeleteTarget(null);
      await onRefresh();
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to delete analysis.', 'error');
    } finally {
      setDeleting(false);
    }
  };

  const handlePdfDownload = async (analysisId) => {
    try {
      await downloadReportPdf(analysisId);
      if (onNotify) onNotify('PDF report download started.', 'success');
    } catch (err) {
      if (onNotify) onNotify(err.message || 'Failed to download PDF.', 'error');
    }
  };

  const columns = [
    {
      key: 'filename',
      header: 'Audio File',
      render: (item) => (
        <div className="min-w-0 max-w-[220px]">
          <p className="truncate font-medium text-slate-100" title={item.filename}>
            {item.filename}
          </p>
          <p className="mt-0.5 font-mono text-[11px] text-slate-400">
            {item.detected_format.toUpperCase()} • {item.duration_sec.toFixed(1)}s •{' '}
            {item.processing_latency_ms.toFixed(0)} ms
          </p>
        </div>
      ),
    },
    {
      key: 'id',
      header: 'Reference ID',
      render: (item) => (
        <span className="font-mono text-[11px] text-slate-300" title={item.analysis_id}>
          {item.analysis_id.slice(0, 8)}…
        </span>
      ),
    },
    {
      key: 'assessment',
      header: 'Assessment',
      render: (item) => <StatusBadge verdict={item.overall_assessment} />,
    },
    {
      key: 'aasist',
      header: 'Voice Score',
      render: (item) => (
        <div>
          <p className="font-mono text-slate-200">{item.aggregate_logit_margin.toFixed(3)}</p>
          <p className="text-[11px] text-slate-400">
            {item.deepfake_verdict === 'bona_fide'
              ? 'Authentic'
              : item.deepfake_verdict === 'spoof_suspicious'
                ? 'Spoof-suspicious'
                : 'Inconclusive'}
          </p>
        </div>
      ),
    },
    {
      key: 'created_at',
      header: 'Created',
      render: (item) => (
        <span className="text-slate-300 whitespace-nowrap">
          {new Date(item.created_at).toLocaleString()}
        </span>
      ),
    },
    {
      key: 'actions',
      header: 'Actions',
      align: 'right',
      render: (item) => (
        <div className="inline-flex items-center gap-1.5">
          <button
            type="button"
            onClick={() => onOpenAnalysis(item.analysis_id)}
            className="rounded-lg border border-[#1E2D45] bg-[#111C30] p-1.5 text-slate-300 hover:bg-[#17243A] hover:text-white transition"
            title="View Analysis"
            aria-label={`View analysis ${item.filename}`}
          >
            <Eye className="h-3.5 w-3.5" />
          </button>
          {onOpenReport && (
            <button
              type="button"
              onClick={() => onOpenReport(item.analysis_id)}
              className="rounded-lg border border-[#1E2D45] bg-[#111C30] p-1.5 text-slate-300 hover:bg-[#17243A] hover:text-white transition"
              title="Open Report"
              aria-label={`Open report ${item.filename}`}
            >
              <FileText className="h-3.5 w-3.5" />
            </button>
          )}
          <button
            type="button"
            onClick={() => handlePdfDownload(item.analysis_id)}
            className="rounded-lg border border-[#1E2D45] bg-[#111C30] p-1.5 text-[#38BDF8] hover:bg-[#17243A] transition"
            title="Download PDF Report"
            aria-label={`Download PDF ${item.filename}`}
          >
            <Download className="h-3.5 w-3.5" />
          </button>
          <button
            type="button"
            onClick={() => setDeleteTarget(item)}
            className="rounded-lg border border-[#EF4444]/35 bg-[#EF4444]/10 p-1.5 text-[#F87171] hover:bg-[#EF4444]/20 transition"
            title="Delete Record"
            aria-label={`Delete ${item.filename}`}
          >
            <Trash2 className="h-3.5 w-3.5" />
          </button>
        </div>
      ),
    },
  ];

  return (
    <div className="space-y-6">
      <PageHeader
        title="Analysis History"
        description="Search, filter, and review your recorded audio scans. Original recordings are removed after scanning unless explicitly retained."
      />

      <DashboardCard>
        <div className="space-y-4">
          {/* Search & Filters */}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="relative flex-1 min-w-[220px] max-w-sm">
              <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-slate-400" />
              <input
                type="search"
                value={searchQuery}
                onChange={(e) => {
                  setSearchQuery(e.target.value);
                  setPage(1);
                }}
                placeholder="Search filename or analysis ID..."
                aria-label="Search analyses"
                className="w-full rounded-lg border border-[#1E2D45] bg-[#0D1424] pl-9 pr-3 py-2 text-xs text-slate-100 placeholder:text-slate-500 focus:border-[#3B82F6] focus:outline-none"
              />
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <select
                value={assessmentFilter}
                onChange={(e) => {
                  setAssessmentFilter(e.target.value);
                  setPage(1);
                }}
                className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2 text-xs text-slate-200 focus:border-[#3B82F6] focus:outline-none"
                aria-label="Filter by assessment"
              >
                <option value="">All Assessments</option>
                <option value="suspicious">Suspicious</option>
                <option value="likely_genuine">Likely Genuine</option>
                <option value="inconclusive">Inconclusive</option>
              </select>

              <select
                value={dateFilter}
                onChange={(e) => {
                  setDateFilter(e.target.value);
                  setPage(1);
                }}
                className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2 text-xs text-slate-200 focus:border-[#3B82F6] focus:outline-none"
                aria-label="Filter by date range"
              >
                <option value="all">All Dates</option>
                <option value="24h">Last 24 Hours</option>
                <option value="7d">Last 7 Days</option>
                <option value="30d">Last 30 Days</option>
              </select>

              <select
                value={sortBy}
                onChange={(e) => {
                  setSortBy(e.target.value);
                  setPage(1);
                }}
                className="rounded-lg border border-[#1E2D45] bg-[#0D1424] px-3 py-2 text-xs text-slate-200 focus:border-[#3B82F6] focus:outline-none"
                aria-label="Sort analyses"
              >
                <option value="newest">Newest First</option>
                <option value="oldest">Oldest First</option>
                <option value="duration_desc">Longest Duration</option>
                <option value="filename_asc">Filename (A–Z)</option>
              </select>
            </div>
          </div>

          {error ? (
            <ErrorState title="Unable to Load History" message={error} onRetry={onRefresh} />
          ) : loading && !history ? (
            <LoadingSkeleton rows={5} variant="table" />
          ) : (
            <DataTable
              columns={columns}
              rows={pagedItems}
              rowKey={(item) => item.analysis_id}
              emptyState={
                <EmptyState
                  icon={History}
                  title="No matching analysis records"
                  description="Adjust your search/filters or scan an audio recording in Audio Scanner."
                />
              }
            />
          )}

          {/* Pagination */}
          {filteredItems.length > 0 && (
            <div className="flex flex-wrap items-center justify-between gap-3 pt-1 text-xs text-slate-400">
              <span>
                Showing {(safePage - 1) * PAGE_SIZE + 1}–
                {Math.min(safePage * PAGE_SIZE, filteredItems.length)} of {filteredItems.length} records
              </span>

              <div className="flex items-center gap-1.5">
                <button
                  type="button"
                  disabled={safePage <= 1}
                  onClick={() => setPage((p) => Math.max(1, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-[#1E2D45] bg-[#0D1424] px-2.5 py-1.5 text-slate-200 hover:bg-[#17243A] disabled:opacity-40"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </button>
                <span className="px-2 font-mono text-slate-300">
                  {safePage} / {totalPages}
                </span>
                <button
                  type="button"
                  disabled={safePage >= totalPages}
                  onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-[#1E2D45] bg-[#0D1424] px-2.5 py-1.5 text-slate-200 hover:bg-[#17243A] disabled:opacity-40"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </div>
      </DashboardCard>

      <ConfirmationModal
        open={Boolean(deleteTarget)}
        title="Delete Analysis Record"
        message={
          deleteTarget
            ? `Permanently delete analysis "${deleteTarget.filename}" (${deleteTarget.analysis_id.slice(
                0,
                8,
              )}) and any retained audio file? This action cannot be undone.`
            : ''
        }
        busy={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
