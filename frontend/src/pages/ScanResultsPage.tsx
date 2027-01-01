import React, { useMemo, useState } from 'react';
import {
  Sparkles,
  GitBranch,
  ChevronDown,
  ChevronRight,
  Search,
  Gauge,
  AlertTriangle,
  CheckCircle2,
  Trash2,
  ShieldCheck,
  Accessibility,
  Network,
  ListChecks,
  Activity,
} from 'lucide-react';
import type { FindingCategory, ScanDetail, ScanSummary, Severity } from '../types/api';
import { HealthGauge } from '../components/HealthGauge';
import { SeverityBadge, StatusBadge } from '../components/StatusBadge';
import { DependencyGraphTab } from '../components/intelligence/DependencyGraphTab';
import { PerformanceTab } from '../components/intelligence/PerformanceTab';
import { SecurityTab } from '../components/intelligence/SecurityTab';
import { AccessibilityTab } from '../components/intelligence/AccessibilityTab';
import { brandAssets } from '../assets/brand';

type ResultTab = 'summary' | 'overview' | 'graph' | 'performance' | 'security' | 'accessibility';

interface ScanResultsPageProps {
  scans: ScanSummary[];
  selectedScan: ScanDetail | null;
  loading: boolean;
  onSelectScan: (scanId: string) => void;
  onDeleteScan: (scanId: string) => Promise<void>;
  onRunAuthorizedSecurityScan: (projectId: string, maxPages: number) => Promise<void>;
}

const CATEGORIES: ('ALL' | FindingCategory)[] = [
  'ALL',
  'RUNTIME_ERROR',
  'API_ERROR',
  'NETWORK_FAILURE',
  'CONSOLE_ERROR',
  'CONSOLE_WARNING',
  'BROKEN_RESOURCE',
  'PERFORMANCE',
];
const SEVERITIES: ('ALL' | Severity)[] = ['ALL', 'CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'];

const TABS: { id: ResultTab; label: string; icon: React.FC<{ className?: string }> }[] = [
  { id: 'summary', label: 'Executive Summary', icon: ListChecks },
  { id: 'overview', label: 'Overview & Incidents', icon: Activity },
  { id: 'graph', label: 'Dependency Graph', icon: Network },
  { id: 'performance', label: 'Performance', icon: Gauge },
  { id: 'security', label: 'Security', icon: ShieldCheck },
  { id: 'accessibility', label: 'Accessibility', icon: Accessibility },
];

export function ScanResultsPage({
  scans,
  selectedScan,
  loading,
  onSelectScan,
  onDeleteScan,
  onRunAuthorizedSecurityScan,
}: ScanResultsPageProps) {
  const [subTab, setSubTab] = useState<ResultTab>('summary');
  const [categoryFilter, setCategoryFilter] = useState<'ALL' | FindingCategory>('ALL');
  const [severityFilter, setSeverityFilter] = useState<'ALL' | Severity>('ALL');
  const [search, setSearch] = useState('');
  const [expandedFindingIds, setExpandedFindingIds] = useState<Set<string>>(new Set());
  const [selectedIncidentId, setSelectedIncidentId] = useState<string | null>(null);

  const toggleFinding = (id: string) => {
    setExpandedFindingIds((prev) => {
      const next = new Set(prev);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  };

  const activeIncident = useMemo(() => {
    if (!selectedScan || selectedScan.incidents.length === 0) return null;
    return selectedScan.incidents.find((i) => i.id === selectedIncidentId) || selectedScan.incidents[0];
  }, [selectedScan, selectedIncidentId]);

  const filteredFindings = useMemo(() => {
    if (!selectedScan) return [];
    const q = search.trim().toLowerCase();
    return selectedScan.findings.filter((f) => {
      if (categoryFilter !== 'ALL' && f.category !== categoryFilter) return false;
      if (severityFilter !== 'ALL' && f.severity !== severityFilter) return false;
      if (q) {
        const hay = `${f.title} ${f.description} ${f.endpoint || ''} ${f.fingerprint}`.toLowerCase();
        if (!hay.includes(q)) return false;
      }
      return true;
    });
  }, [selectedScan, categoryFilter, severityFilter, search]);

  if (scans.length === 0) {
    return (
      <div className="mx-auto max-w-5xl space-y-6">
        <h1 className="text-2xl font-bold tracking-tight text-ink">Intelligence Report</h1>
        <div className="card flex flex-col items-center justify-center px-6 py-16 text-center">
          <img
            src={brandAssets.appLogo}
            alt="Libream Spot"
            className="mb-4 h-20 w-20 rounded-2xl border border-sand bg-canvas object-contain p-2"
          />
          <h2 className="text-lg font-bold text-ink">No scan results yet</h2>
          <p className="mt-1 max-w-md text-sm text-ink-muted">
            Run an Intelligence Scan from Projects to inspect your dependency graph, Core Web Vitals,
            security headers, accessibility checks, and prioritized fix board.
          </p>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl space-y-5">
      {/* Header */}
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Intelligence Report</h1>
          {selectedScan && (
            <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-ink-muted">
              <span className="font-mono font-medium text-terracotta">
                {selectedScan.finalUrl || selectedScan.targetUrl}
              </span>
              <StatusBadge status={selectedScan.status} />
              <span className="rounded-md bg-elevated px-2 py-0.5 font-mono text-[11px] font-semibold text-ink">
                {selectedScan.pagesCrawled || 1} route(s)
              </span>
              {selectedScan.durationMs != null && (
                <span className="font-mono">{(selectedScan.durationMs / 1000).toFixed(2)}s</span>
              )}
            </div>
          )}
        </div>

        <div className="flex items-center gap-2">
          <select
            value={selectedScan?.id || ''}
            onChange={(e) => {
              setSelectedIncidentId(null);
              onSelectScan(e.target.value);
            }}
            className="input-field w-80 font-mono text-xs"
          >
            {scans.map((s) => (
              <option key={s.id} value={s.id}>
                {s.projectName} — {s.healthScore != null ? `${s.healthScore}/100` : s.status} (
                {new Date(s.createdAt).toLocaleString()})
              </option>
            ))}
          </select>
          {selectedScan && (
            <button
              type="button"
              onClick={() => {
                if (confirm('Delete this scan report permanently?')) onDeleteScan(selectedScan.id);
              }}
              className="btn-danger px-2.5"
              title="Delete scan"
            >
              <Trash2 className="h-4 w-4" />
            </button>
          )}
        </div>
      </div>

      {/* Multi-Tab Bar */}
      <div className="flex gap-1.5 overflow-x-auto rounded-2xl border border-sand bg-surface p-1.5 shadow-warm">
        {TABS.map((t) => {
          const Icon = t.icon;
          const active = subTab === t.id;
          return (
            <button
              key={t.id}
              type="button"
              onClick={() => setSubTab(t.id)}
              className={`inline-flex shrink-0 items-center gap-2 rounded-xl px-3.5 py-2 text-xs font-semibold transition ${
                active
                  ? 'bg-terracotta text-white shadow-sm'
                  : 'text-ink-muted hover:bg-elevated hover:text-ink'
              }`}
            >
              <Icon className="h-3.5 w-3.5" />
              {t.label}
            </button>
          );
        })}
      </div>

      {loading || !selectedScan ? (
        <div className="card p-12 text-center text-sm text-ink-muted">Loading intelligence report...</div>
      ) : subTab === 'summary' ? (
        /* TAB 1: Unified Executive Summary ("What to Fix First") */
        <div className="space-y-5">
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <ScoreCard
              label="Reliability"
              score={selectedScan.healthScore}
              sub={`${selectedScan.totalFindings} finding(s)`}
              onClick={() => setSubTab('overview')}
            />
            <ScoreCard
              label="Performance"
              score={selectedScan.performanceScore}
              sub={selectedScan.performanceReport?.lcpMs != null ? `LCP ${selectedScan.performanceReport.lcpMs} ms` : 'Core Web Vitals'}
              onClick={() => setSubTab('performance')}
            />
            <ScoreCard
              label="Security"
              score={selectedScan.securityScore}
              sub={selectedScan.securityGrade ? `Grade ${selectedScan.securityGrade}` : 'Headers & Cookies'}
              onClick={() => setSubTab('security')}
            />
            <ScoreCard
              label="Accessibility"
              score={selectedScan.accessibilityScore}
              sub={`${selectedScan.accessibilityFindings.length} violation(s)`}
              onClick={() => setSubTab('accessibility')}
            />
          </div>

          <div className="card p-6">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <div className="flex items-center gap-2 text-base font-bold text-ink">
                <Sparkles className="h-5 w-5 text-terracotta" />
                What to Fix First
              </div>
              <span className="rounded-lg border border-sand bg-elevated px-2.5 py-0.5 font-mono text-[11px] font-semibold text-ink-muted">
                {selectedScan.executiveSummary?.modelUsed || selectedScan.aiProviderUsed || 'deterministic-fallback'}
              </span>
            </div>

            {selectedScan.executiveSummary ? (
              <div className="mt-4 space-y-4">
                <div className="rounded-xl border border-sand bg-canvas p-4">
                  <div className="text-sm font-bold text-ink">{selectedScan.executiveSummary.headline}</div>
                  <p className="mt-1 text-sm leading-relaxed text-ink-muted">
                    {selectedScan.executiveSummary.plainSummary}
                  </p>
                </div>

                {selectedScan.executiveSummary.actions.length === 0 ? (
                  <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-700">
                    <CheckCircle2 className="h-4 w-4" /> Everything looks clean — no urgent fixes needed.
                  </div>
                ) : (
                  <div className="space-y-2.5">
                    {selectedScan.executiveSummary.actions.map((a, idx) => (
                      <div key={idx} className="flex items-start gap-3.5 rounded-xl border border-sand bg-surface p-4 shadow-sm">
                        <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-terracotta font-mono text-xs font-bold text-white">
                          {a.rank}
                        </span>
                        <div className="min-w-0 flex-1 space-y-1">
                          <div className="flex flex-wrap items-center gap-2">
                            <SeverityBadge severity={normalizeSeverity(a.severity)} />
                            <span className="rounded-md bg-elevated px-2 py-0.5 text-[11px] font-semibold text-ink-muted">
                              {a.category}
                            </span>
                            <span className="text-sm font-bold text-ink">{a.title}</span>
                          </div>
                          <p className="text-xs text-ink-muted">{a.reason}</p>
                          <p className="text-xs font-medium text-terracotta-hover">Next step: {a.fixStep}</p>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            ) : (
              <p className="mt-4 text-sm text-ink-muted">
                This scan was created before Phase 2. Run a new Intelligence Scan to generate a unified cross-category priority board.
              </p>
            )}
          </div>
        </div>
      ) : subTab === 'graph' ? (
        <DependencyGraphTab graph={selectedScan.dependencyGraph} />
      ) : subTab === 'performance' ? (
        <PerformanceTab report={selectedScan.performanceReport} />
      ) : subTab === 'security' ? (
        <SecurityTab
          score={selectedScan.securityScore}
          grade={selectedScan.securityGrade}
          findings={selectedScan.securityFindings}
          authorizedScanAlreadyRun={selectedScan.authorizedSecurityScan}
          onRunAuthorizedDeepScan={() =>
            onRunAuthorizedSecurityScan(selectedScan.projectId, selectedScan.maxPages || 5)
          }
        />
      ) : subTab === 'accessibility' ? (
        <AccessibilityTab
          score={selectedScan.accessibilityScore}
          findings={selectedScan.accessibilityFindings}
        />
      ) : (
        /* TAB 2: Overview, Incidents, AI RCA & Findings */
        <div className="space-y-5">
          <div className="grid gap-4 lg:grid-cols-3">
            <div className="card flex flex-col items-center justify-center p-6">
              <HealthGauge score={selectedScan.healthScore} grade={selectedScan.scoreBreakdown?.grade} size={156} />
              <div className="mt-4 flex gap-6 text-center text-xs">
                <div>
                  <div className="font-mono text-lg font-bold text-ink">{selectedScan.totalFindings}</div>
                  <div className="text-ink-subtle">Findings</div>
                </div>
                <div>
                  <div className="font-mono text-lg font-bold text-ink">{selectedScan.totalIncidents}</div>
                  <div className="text-ink-subtle">Incidents</div>
                </div>
              </div>
            </div>

            <div className="card p-5 lg:col-span-2">
              <div className="flex items-center gap-2 text-sm font-bold text-ink">
                <Gauge className="h-4 w-4 text-terracotta" />
                Health Score Breakdown
              </div>

              {selectedScan.scoreBreakdown ? (
                <div className="mt-4 grid gap-3 sm:grid-cols-2">
                  {selectedScan.scoreBreakdown.categories.map((cat) => {
                    const pct = cat.maxPoints > 0 ? Math.round((cat.score / cat.maxPoints) * 100) : 0;
                    return (
                      <div key={cat.name} className="rounded-xl border border-sand bg-canvas p-3.5">
                        <div className="flex items-center justify-between text-xs">
                          <span className="font-semibold text-ink">{cat.name}</span>
                          <span className="font-mono font-bold text-ink">
                            {cat.score}/{cat.maxPoints}
                          </span>
                        </div>
                        <div className="mt-2 h-2 overflow-hidden rounded-full bg-sand">
                          <div
                            className={`h-full rounded-full transition-all duration-500 ${
                              pct >= 85 ? 'bg-emerald-600' : pct >= 60 ? 'bg-amber-500' : 'bg-terracotta'
                            }`}
                            style={{ width: `${pct}%` }}
                          />
                        </div>
                        {cat.deductions.length > 0 ? (
                          <div className="mt-2 space-y-1 text-[11px] text-ink-muted">
                            {cat.deductions.slice(0, 2).map((d, i) => (
                              <div key={i} className="flex justify-between gap-2">
                                <span className="truncate">{d.reason}</span>
                                <span className="shrink-0 font-mono font-bold text-red-700">-{d.points}</span>
                              </div>
                            ))}
                          </div>
                        ) : (
                          <div className="mt-2 flex items-center gap-1 text-[11px] font-medium text-emerald-700">
                            <CheckCircle2 className="h-3 w-3" /> No deductions
                          </div>
                        )}
                      </div>
                    );
                  })}
                </div>
              ) : (
                <p className="mt-4 text-sm text-ink-muted">No scoring breakdown recorded.</p>
              )}
            </div>
          </div>

          <div className="grid gap-4 lg:grid-cols-5">
            <div className="card flex flex-col p-5 lg:col-span-2">
              <div className="flex items-center gap-2 text-sm font-bold text-ink">
                <GitBranch className="h-4 w-4 text-terracotta" />
                Correlated Incidents ({selectedScan.incidents.length})
              </div>

              {selectedScan.incidents.length === 0 ? (
                <div className="mt-6 flex flex-1 flex-col items-center justify-center rounded-xl border border-dashed border-sand py-10 text-center text-sm text-ink-muted">
                  <CheckCircle2 className="mb-2 h-6 w-6 text-emerald-600" />
                  No failure chains detected.
                </div>
              ) : (
                <div className="mt-4 max-h-[460px] space-y-2.5 overflow-y-auto pr-1">
                  {selectedScan.incidents.map((inc) => {
                    const selected = activeIncident?.id === inc.id;
                    return (
                      <button
                        key={inc.id}
                        type="button"
                        onClick={() => setSelectedIncidentId(inc.id)}
                        className={`w-full rounded-xl border p-3.5 text-left transition ${
                          selected
                            ? 'border-terracotta bg-terracotta-soft'
                            : 'border-sand bg-canvas hover:border-terracotta/40'
                        }`}
                      >
                        <div className="flex items-start justify-between gap-2">
                          <SeverityBadge severity={inc.severity} />
                          <span className="font-mono text-[11px] text-ink-subtle">
                            {inc.findingCount} finding{inc.findingCount === 1 ? '' : 's'}
                          </span>
                        </div>
                        <div className="mt-2 text-sm font-bold text-ink">{inc.title}</div>
                        {inc.correlationReason && (
                          <div className="mt-1 text-xs text-ink-muted">{inc.correlationReason}</div>
                        )}
                      </button>
                    );
                  })}
                </div>
              )}
            </div>

            <div className="card p-5 lg:col-span-3">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <div className="flex items-center gap-2 text-sm font-bold text-ink">
                  <Sparkles className="h-4 w-4 text-terracotta" />
                  AI Root Cause &amp; Fix Steps
                </div>
                {activeIncident && (
                  <span className="rounded-lg border border-sand bg-elevated px-2 py-0.5 font-mono text-[11px] text-ink-muted">
                    {activeIncident.aiModel || selectedScan.aiProviderUsed || 'deterministic-fallback'}
                  </span>
                )}
              </div>

              {!activeIncident ? (
                <div className="mt-6 rounded-xl border border-dashed border-sand py-12 text-center text-sm text-ink-muted">
                  Select an incident to inspect its root cause.
                </div>
              ) : (
                <div className="mt-4 space-y-4">
                  {!activeIncident.aiGenerated && (
                    <div className="flex items-start gap-2 rounded-xl border border-amber-300 bg-amber-50 p-3 text-xs text-amber-900">
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" />
                      <span>
                        {(activeIncident.rootCause || '').includes('AI_QUOTA_EXCEEDED')
                          ? 'Free-tier AI quota reached (HTTP 429). Showing grouped browser data until quota resets.'
                          : (activeIncident.rootCause || '').includes('AI_KEY_MISSING')
                          ? 'No Gemini API key configured. Add a free key in Settings to enable plain-English AI analysis.'
                          : 'AI analysis returned a fallback response. Click Test Key in Settings to check your model name or API key.'}
                      </span>
                    </div>
                  )}

                  <div className="rounded-xl border border-sand bg-canvas p-4">
                    <div className="flex items-center justify-between text-xs">
                      <span className="font-bold uppercase tracking-wider text-ink-subtle">Root Cause</span>
                      {activeIncident.confidenceScore != null && (
                        <span className="font-mono font-semibold text-terracotta">
                          Confidence: {Math.round(activeIncident.confidenceScore * 100)}%
                        </span>
                      )}
                    </div>
                    <p className="mt-2 text-sm leading-relaxed text-ink">
                      {activeIncident.rootCause || 'No root cause recorded.'}
                    </p>
                  </div>

                  <div className="grid gap-3 sm:grid-cols-2">
                    <div className="rounded-xl border border-sand bg-canvas p-3.5">
                      <div className="text-[11px] font-bold uppercase tracking-wider text-ink-subtle">Impact</div>
                      <p className="mt-1 text-xs leading-relaxed text-ink-muted">
                        {activeIncident.impactAnalysis || 'N/A'}
                      </p>
                    </div>
                    <div className="rounded-xl border border-sand bg-canvas p-3.5">
                      <div className="text-[11px] font-bold uppercase tracking-wider text-ink-subtle">Evidence</div>
                      <p className="mt-1 text-xs leading-relaxed text-ink-muted">
                        {activeIncident.evidenceSummary || activeIncident.correlationReason || 'N/A'}
                      </p>
                    </div>
                  </div>

                  {activeIncident.recommendations.length > 0 && (
                    <div className="space-y-2">
                      <div className="text-xs font-bold uppercase tracking-wider text-ink-subtle">
                        Fix Recommendations
                      </div>
                      {activeIncident.recommendations.map((rec, i) => (
                        <div key={i} className="flex items-start gap-3 rounded-xl border border-sand bg-canvas p-3">
                          <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-terracotta font-mono text-xs font-bold text-white">
                            {rec.priority}
                          </span>
                          <div className="min-w-0 flex-1">
                            <div className="flex flex-wrap items-center justify-between gap-2">
                              <span className="text-sm font-bold text-ink">{rec.title}</span>
                              <span className="rounded border border-sand bg-surface px-1.5 py-0.5 font-mono text-[10px] text-ink-muted">
                                Effort: {rec.effort}
                              </span>
                            </div>
                            <p className="mt-1 text-xs text-ink-muted">{rec.action}</p>
                          </div>
                        </div>
                      ))}
                    </div>
                  )}
                </div>
              )}
            </div>
          </div>

          {/* Filterable Findings Table (search icon overlap FIXED with !pl-9) */}
          <div className="card overflow-hidden">
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-sand p-4">
              <div className="text-sm font-bold text-ink">
                Findings ({filteredFindings.length} / {selectedScan.findings.length})
              </div>
              <div className="flex flex-wrap items-center gap-2">
                <div className="relative">
                  <Search className="pointer-events-none absolute left-3 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-subtle" />
                  <input
                    type="text"
                    value={search}
                    onChange={(e) => setSearch(e.target.value)}
                    placeholder="Filter findings..."
                    className="input-field w-56 !pl-9 py-1.5 text-xs"
                  />
                </div>
                <select
                  value={categoryFilter}
                  onChange={(e) => setCategoryFilter(e.target.value as 'ALL' | FindingCategory)}
                  className="input-field w-44 py-1.5 text-xs"
                >
                  {CATEGORIES.map((c) => (
                    <option key={c} value={c}>
                      {c === 'ALL' ? 'All Categories' : c}
                    </option>
                  ))}
                </select>
                <select
                  value={severityFilter}
                  onChange={(e) => setSeverityFilter(e.target.value as 'ALL' | Severity)}
                  className="input-field w-36 py-1.5 text-xs"
                >
                  {SEVERITIES.map((s) => (
                    <option key={s} value={s}>
                      {s === 'ALL' ? 'All Severities' : s}
                    </option>
                  ))}
                </select>
              </div>
            </div>

            {filteredFindings.length === 0 ? (
              <div className="p-10 text-center text-sm text-ink-muted">No findings match the filters.</div>
            ) : (
              <div className="divide-y divide-sand">
                {filteredFindings.map((f) => {
                  const expanded = expandedFindingIds.has(f.id);
                  return (
                    <div key={f.id} className="transition hover:bg-canvas/70">
                      <button
                        type="button"
                        onClick={() => toggleFinding(f.id)}
                        className="flex w-full items-center gap-3 px-4 py-3 text-left text-xs"
                      >
                        {expanded ? (
                          <ChevronDown className="h-4 w-4 shrink-0 text-ink-subtle" />
                        ) : (
                          <ChevronRight className="h-4 w-4 shrink-0 text-ink-subtle" />
                        )}
                        <div className="w-20 shrink-0">
                          <SeverityBadge severity={f.severity} />
                        </div>
                        <span className="w-32 shrink-0 rounded bg-elevated px-2 py-0.5 font-mono text-[10px] font-semibold text-ink-muted">
                          {f.category}
                        </span>
                        <span className="min-w-0 flex-1 truncate text-sm font-semibold text-ink">{f.title}</span>
                        <span className="hidden max-w-[200px] truncate font-mono text-terracotta md:inline">
                          {f.endpoint || '/'}
                        </span>
                        <span className="shrink-0 rounded-full bg-elevated px-2 py-0.5 font-mono text-[11px] font-bold text-ink">
                          x{f.occurrenceCount}
                        </span>
                      </button>

                      {expanded && (
                        <div className="border-t border-sand bg-canvas px-11 py-4 text-xs">
                          <p className="text-ink-muted">{f.description}</p>
                          <div className="mt-3 grid gap-2 text-[11px] sm:grid-cols-3">
                            <div>
                              <span className="text-ink-subtle">Fingerprint: </span>
                              <span className="font-mono text-ink">{f.fingerprint.slice(0, 20)}...</span>
                            </div>
                            <div>
                              <span className="text-ink-subtle">Page: </span>
                              <span className="break-all font-mono text-ink">{f.url}</span>
                            </div>
                            <div>
                              <span className="text-ink-subtle">Time: </span>
                              <span className="font-mono text-ink">{new Date(f.timestamp).toLocaleString()}</span>
                            </div>
                          </div>
                          {f.evidence && (
                            <pre className="mt-3 max-h-64 overflow-auto whitespace-pre-wrap rounded-xl border border-ink/20 bg-ink p-3 font-mono text-[11px] text-stone-100">
                              {f.evidence}
                            </pre>
                          )}
                        </div>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
}

function ScoreCard({
  label,
  score,
  sub,
  onClick,
}: {
  label: string;
  score: number | null | undefined;
  sub: string;
  onClick: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onClick}
      className="card flex items-center justify-between p-4 text-left transition hover:border-terracotta/50"
    >
      <div>
        <div className="text-xs font-semibold uppercase tracking-wider text-ink-subtle">{label}</div>
        <div className="mt-1 text-xs text-ink-muted">{sub}</div>
      </div>
      <HealthGauge score={score ?? null} size={78} />
    </button>
  );
}

function normalizeSeverity(s: string): Severity {
  const u = (s || '').toUpperCase();
  if (u === 'CRITICAL' || u === 'HIGH' || u === 'MEDIUM' || u === 'LOW' || u === 'INFO') return u;
  return 'MEDIUM';
}
