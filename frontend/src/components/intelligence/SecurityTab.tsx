import React, { useMemo, useState } from 'react';
import { ShieldCheck, ShieldAlert, CheckCircle2, XCircle } from 'lucide-react';
import type { SecurityFindingDto, Severity } from '../../types/api';
import { SeverityBadge } from '../StatusBadge';

interface SecurityTabProps {
  score: number | null;
  grade: string | null;
  findings: SecurityFindingDto[];
  authorizedScanAlreadyRun: boolean;
  onRunAuthorizedDeepScan: () => void;
}

export function SecurityTab({
  score,
  grade,
  findings,
  authorizedScanAlreadyRun,
  onRunAuthorizedDeepScan,
}: SecurityTabProps) {
  const [severityFilter, setSeverityFilter] = useState<'ALL' | Severity>('ALL');
  const [authorizedConfirm, setAuthorizedConfirm] = useState(false);

  const headerChecks = useMemo(
    () => findings.filter((f) => f.checkType === 'HEADER'),
    [findings]
  );

  const issues = useMemo(() => {
    return findings.filter((f) => {
      if (f.passed) return false;
      if (severityFilter !== 'ALL' && f.severity !== severityFilter) return false;
      return true;
    });
  }, [findings, severityFilter]);

  const gradeColor =
    grade === 'A'
      ? 'text-emerald-700 border-emerald-300 bg-emerald-50'
      : grade === 'B'
      ? 'text-teal-700 border-teal-300 bg-teal-50'
      : grade === 'C'
      ? 'text-amber-800 border-amber-300 bg-amber-50'
      : 'text-red-700 border-red-300 bg-red-50';

  return (
    <div className="space-y-5">
      {/* Top Row: Grade + Authorized Deep Scan */}
      <div className="grid gap-4 md:grid-cols-3">
        <div className="card flex items-center gap-5 p-5">
          <div className={`flex h-20 w-20 shrink-0 flex-col items-center justify-center rounded-2xl border-2 font-mono ${gradeColor}`}>
            <span className="text-3xl font-extrabold">{grade || '--'}</span>
            <span className="text-[10px] font-bold">{score ?? '--'}/100</span>
          </div>
          <div>
            <div className="text-sm font-bold text-ink">Security Grade</div>
            <p className="mt-1 text-xs text-ink-muted">
              Passive check of HTTP headers, cookies, mixed content, and version leaks.
            </p>
          </div>
        </div>

        <div className="card flex flex-col justify-between p-5 md:col-span-2">
          <div>
            <div className="flex items-center gap-2 text-sm font-bold text-ink">
              <ShieldAlert className="h-4 w-4 text-terracotta" />
              Optional Deep Security Scan (OWASP ZAP Hook)
            </div>
            <p className="mt-1 text-xs text-ink-muted">
              Only enable deep active scans on websites you own or have explicit permission to test.
            </p>
          </div>
          <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
            <label className="flex cursor-pointer items-center gap-2 text-xs font-medium text-ink">
              <input
                type="checkbox"
                checked={authorizedConfirm}
                onChange={(e) => setAuthorizedConfirm(e.target.checked)}
                className="h-4 w-4 accent-[#D95D39]"
              />
              I confirm I am authorized to scan this target
            </label>
            <button
              type="button"
              disabled={!authorizedConfirm}
              onClick={onRunAuthorizedDeepScan}
              className="btn-primary text-xs"
            >
              {authorizedScanAlreadyRun ? 'Re-run Authorized Scan' : 'Run Authorized Scan'}
            </button>
          </div>
        </div>
      </div>

      {/* Security Headers Checklist */}
      <div className="card p-5">
        <div className="flex items-center gap-2 text-sm font-bold text-ink">
          <ShieldCheck className="h-4 w-4 text-terracotta" />
          Security Headers Checklist
        </div>
        <div className="mt-4 grid gap-2.5 sm:grid-cols-2 lg:grid-cols-3">
          {headerChecks.map((chk) => (
            <div
              key={chk.id}
              className={`flex items-start gap-2.5 rounded-xl border p-3 text-xs ${
                chk.passed ? 'border-emerald-200 bg-emerald-50/70' : 'border-red-200 bg-red-50/70'
              }`}
            >
              {chk.passed ? (
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-700" />
              ) : (
                <XCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-700" />
              )}
              <div className="min-w-0">
                <div className="font-mono font-bold text-ink">{chk.headerName || chk.title}</div>
                <div className="mt-0.5 truncate text-[11px] text-ink-muted" title={chk.evidence || chk.description}>
                  {chk.passed ? 'Present' : 'Missing'}
                </div>
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Filterable Vulnerability Table */}
      <div className="card overflow-hidden">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-sand p-4">
          <div className="text-sm font-bold text-ink">Security Issues ({issues.length})</div>
          <select
            value={severityFilter}
            onChange={(e) => setSeverityFilter(e.target.value as 'ALL' | Severity)}
            className="input-field w-40 py-1.5 text-xs"
          >
            <option value="ALL">All Risk Levels</option>
            <option value="CRITICAL">Critical</option>
            <option value="HIGH">High</option>
            <option value="MEDIUM">Medium</option>
            <option value="LOW">Low</option>
          </select>
        </div>

        {issues.length === 0 ? (
          <div className="p-10 text-center text-sm text-emerald-700">
            No failed security checks matching this filter.
          </div>
        ) : (
          <div className="divide-y divide-sand">
            {issues.map((item) => (
              <div key={item.id} className="space-y-1.5 p-4 text-xs">
                <div className="flex flex-wrap items-center gap-2">
                  <SeverityBadge severity={item.severity} />
                  <span className="rounded bg-elevated px-2 py-0.5 font-mono text-[10px] font-semibold text-ink-muted">
                    {item.checkType}
                  </span>
                  <span className="text-sm font-bold text-ink">{item.title}</span>
                </div>
                <p className="text-ink-muted">{item.description}</p>
                <div className="rounded-lg border border-sand bg-canvas px-3 py-2 text-ink">
                  <strong className="text-terracotta-hover">How to fix:</strong> {item.remediation}
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
