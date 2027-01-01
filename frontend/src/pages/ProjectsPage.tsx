import React, { useState } from 'react';
import { Plus, Play, Pencil, Trash2, Globe, ShieldCheck, ShieldOff, X, AlertCircle } from 'lucide-react';
import type { Project, ProjectPayload } from '../types/api';
import { brandAssets } from '../assets/brand';
import { StatusBadge, scoreColor } from '../components/StatusBadge';

interface ProjectsPageProps {
  projects: Project[];
  loading: boolean;
  onCreate: (payload: ProjectPayload) => Promise<void>;
  onUpdate: (id: string, payload: ProjectPayload) => Promise<void>;
  onDelete: (id: string) => Promise<void>;
  onStartScan: (project: Project, timeoutSeconds: number, maxPages: number) => Promise<void>;
  defaultTimeout: number;
}

export function ProjectsPage({
  projects,
  loading,
  onCreate,
  onUpdate,
  onDelete,
  onStartScan,
  defaultTimeout,
}: ProjectsPageProps) {
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Project | null>(null);
  const [name, setName] = useState('');
  const [targetUrl, setTargetUrl] = useState('');
  const [description, setDescription] = useState('');
  const [allowLocalUrl, setAllowLocalUrl] = useState(true);
  const [maxPages, setMaxPages] = useState(5);
  const [submitting, setSubmitting] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [scanningId, setScanningId] = useState<string | null>(null);

  const openCreate = () => {
    setEditing(null);
    setName('');
    setTargetUrl('');
    setDescription('');
    setAllowLocalUrl(true);
    setFormError(null);
    setModalOpen(true);
  };

  const openEdit = (p: Project) => {
    setEditing(p);
    setName(p.name);
    setTargetUrl(p.targetUrl);
    setDescription(p.description || '');
    setAllowLocalUrl(p.allowLocalUrl);
    setFormError(null);
    setModalOpen(true);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setFormError(null);
    setSubmitting(true);
    try {
      const payload: ProjectPayload = {
        name: name.trim(),
        targetUrl: targetUrl.trim(),
        description: description.trim() || undefined,
        allowLocalUrl,
      };
      if (editing) await onUpdate(editing.id, payload);
      else await onCreate(payload);
      setModalOpen(false);
    } catch (err) {
      setFormError(err instanceof Error ? err.message : 'Failed to save project');
    } finally {
      setSubmitting(false);
    }
  };

  const handleRunScan = async (p: Project) => {
    setScanningId(p.id);
    try {
      await onStartScan(p, defaultTimeout, maxPages);
    } finally {
      setScanningId(null);
    }
  };

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4 border-b border-sand pb-5">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Projects</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Scan reliability, speed, security headers, accessibility, and API maps.
          </p>
        </div>
        <div className="flex items-center gap-2.5">
          <label className="hidden items-center gap-2 rounded-xl border border-sand bg-surface px-3 py-2 text-xs font-medium text-ink-muted sm:flex">
            Max routes
            <select
              value={maxPages}
              onChange={(e) => setMaxPages(Number(e.target.value))}
              className="bg-transparent font-mono font-semibold text-ink outline-none"
            >
              <option value={1}>1</option>
              <option value={3}>3</option>
              <option value={5}>5</option>
              <option value={8}>8</option>
              <option value={10}>10</option>
            </select>
          </label>
          <button type="button" onClick={openCreate} className="btn-primary">
            <Plus className="h-4 w-4" />
            New Project
          </button>
        </div>
      </div>

      {loading && projects.length === 0 ? (
        <div className="card p-12 text-center text-sm text-ink-muted">Loading projects...</div>
      ) : projects.length === 0 ? (
        <div className="card flex flex-col items-center justify-center px-6 py-16 text-center">
          <img
            src={brandAssets.appLogo}
            alt="Libream Spot"
            className="mb-4 h-20 w-20 rounded-2xl border border-sand bg-canvas object-contain p-2"
          />
          <h2 className="text-lg font-bold text-ink">No projects yet</h2>
          <p className="mt-1 max-w-md text-sm text-ink-muted">
            Add a public website or local app (like{' '}
            <code className="rounded bg-elevated px-1.5 py-0.5 font-mono text-xs text-terracotta">
              http://localhost:3000
            </code>
            ) to run a full multi-route Spot Intelligence scan.
          </p>
          <button type="button" onClick={openCreate} className="btn-primary mt-5">
            <Plus className="h-4 w-4" />
            Add First Project
          </button>
        </div>
      ) : (
        <div className="grid gap-4 md:grid-cols-2">
          {projects.map((p) => (
            <div key={p.id} className="card flex flex-col justify-between p-5 transition hover:border-terracotta/50">
              <div>
                <div className="flex items-start justify-between gap-3">
                  <div className="min-w-0">
                    <h3 className="truncate text-base font-bold text-ink">{p.name}</h3>
                    <div className="mt-1 flex items-center gap-1.5 font-mono text-xs text-terracotta">
                      <Globe className="h-3.5 w-3.5 shrink-0 text-ink-subtle" />
                      <span className="truncate">{p.targetUrl}</span>
                    </div>
                  </div>
                  <div className="flex shrink-0 flex-col items-end">
                    <span className="font-mono text-2xl font-bold" style={{ color: scoreColor(p.lastHealthScore) }}>
                      {p.lastHealthScore != null ? p.lastHealthScore : '--'}
                    </span>
                    <span className="text-[10px] font-semibold uppercase tracking-wider text-ink-subtle">Health</span>
                  </div>
                </div>

                {p.description && <p className="mt-3 line-clamp-2 text-sm text-ink-muted">{p.description}</p>}

                <div className="mt-4 flex flex-wrap items-center gap-2 text-xs">
                  <span
                    className={`inline-flex items-center gap-1 rounded-lg border px-2 py-0.5 font-medium ${
                      p.allowLocalUrl
                        ? 'border-terracotta/30 bg-terracotta-soft text-terracotta-hover'
                        : 'border-emerald-300 bg-emerald-50 text-emerald-700'
                    }`}
                  >
                    {p.allowLocalUrl ? (
                      <>
                        <ShieldOff className="h-3 w-3" /> Local Dev Allowed
                      </>
                    ) : (
                      <>
                        <ShieldCheck className="h-3 w-3" /> Public SSRF Strict
                      </>
                    )}
                  </span>
                  <span className="rounded-lg border border-sand bg-elevated px-2 py-0.5 font-medium text-ink-muted">
                    {p.scanCount} scan{p.scanCount === 1 ? '' : 's'}
                  </span>
                  {p.lastScanStatus && <StatusBadge status={p.lastScanStatus} />}
                </div>
              </div>

              <div className="mt-5 flex items-center justify-between border-t border-sand pt-4">
                <div className="flex items-center gap-1">
                  <button
                    type="button"
                    onClick={() => openEdit(p)}
                    className="rounded-lg p-2 text-ink-subtle transition hover:bg-elevated hover:text-ink"
                    title="Edit project"
                  >
                    <Pencil className="h-4 w-4" />
                  </button>
                  <button
                    type="button"
                    onClick={() => {
                      if (confirm(`Delete project "${p.name}" and all its scans?`)) onDelete(p.id);
                    }}
                    className="rounded-lg p-2 text-ink-subtle transition hover:bg-red-50 hover:text-red-700"
                    title="Delete project"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>

                <button
                  type="button"
                  onClick={() => handleRunScan(p)}
                  disabled={scanningId === p.id}
                  className="btn-primary"
                >
                  <Play className="h-3.5 w-3.5" />
                  {scanningId === p.id ? 'Starting...' : 'Run Intelligence Scan'}
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {modalOpen && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-ink/40 p-4 backdrop-blur-sm">
          <div className="card w-full max-w-lg p-6 shadow-warm-md">
            <div className="flex items-center justify-between">
              <h2 className="text-lg font-bold text-ink">{editing ? 'Edit Project' : 'New Project'}</h2>
              <button
                type="button"
                onClick={() => setModalOpen(false)}
                className="rounded-lg p-1.5 text-ink-subtle hover:bg-elevated hover:text-ink"
              >
                <X className="h-4 w-4" />
              </button>
            </div>

            <form onSubmit={handleSubmit} className="mt-5 space-y-4">
              {formError && (
                <div className="flex items-start gap-2 rounded-xl border border-red-300 bg-red-50 p-3 text-sm text-red-700">
                  <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
                  <span>{formError}</span>
                </div>
              )}

              <div>
                <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-ink-muted">
                  Project Name
                </label>
                <input
                  type="text"
                  required
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="e.g. Libream Official"
                  className="input-field"
                />
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-ink-muted">
                  Target URL
                </label>
                <input
                  type="url"
                  required
                  value={targetUrl}
                  onChange={(e) => setTargetUrl(e.target.value)}
                  placeholder="https://example.com or http://localhost:3000"
                  className="input-field font-mono"
                />
              </div>

              <div>
                <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-ink-muted">
                  Description (optional)
                </label>
                <textarea
                  rows={3}
                  value={description}
                  onChange={(e) => setDescription(e.target.value)}
                  placeholder="Key routes or notes about this app"
                  className="input-field resize-none"
                />
              </div>

              <label className="flex cursor-pointer items-center justify-between rounded-xl border border-sand bg-elevated px-3.5 py-3">
                <div>
                  <div className="text-sm font-semibold text-ink">Allow localhost URLs</div>
                  <div className="text-xs text-ink-muted">
                    Permit scanning <code className="font-mono">http://localhost:*</code> during development.
                  </div>
                </div>
                <input
                  type="checkbox"
                  checked={allowLocalUrl}
                  onChange={(e) => setAllowLocalUrl(e.target.checked)}
                  className="h-4 w-4 accent-[#D95D39]"
                />
              </label>

              <div className="flex justify-end gap-2 pt-2">
                <button type="button" onClick={() => setModalOpen(false)} className="btn-secondary">
                  Cancel
                </button>
                <button type="submit" disabled={submitting} className="btn-primary">
                  {submitting ? 'Saving...' : editing ? 'Save Changes' : 'Create Project'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
