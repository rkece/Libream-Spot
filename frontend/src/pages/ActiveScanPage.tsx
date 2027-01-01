import React, { useEffect, useRef } from 'react';
import { Square, ArrowRight, Terminal, CheckCircle2, Clock, AlertTriangle } from 'lucide-react';
import type { ScanEvent, ScanStatus, ScanSummary } from '../types/api';
import { StatusBadge, isTerminalStatus } from '../components/StatusBadge';

const PIPELINE_STEPS: ScanStatus[] = [
  'QUEUED',
  'INITIALIZING',
  'RUNNING',
  'COLLECTING',
  'ANALYZING',
  'COMPLETED',
];

interface ActiveScanPageProps {
  scan: ScanSummary | null;
  events: ScanEvent[];
  onCancel: (scanId: string) => Promise<void>;
  onViewResults: (scanId: string) => void;
  recentScans: ScanSummary[];
  onSelectScan: (scanId: string) => void;
}

export function ActiveScanPage({
  scan,
  events,
  onCancel,
  onViewResults,
  recentScans,
  onSelectScan,
}: ActiveScanPageProps) {
  const logEndRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    logEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [events.length]);

  const active = scan && !isTerminalStatus(scan.status);
  const currentStepIdx = scan ? PIPELINE_STEPS.indexOf(scan.status) : -1;

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-ink">Active Scan &amp; Live Logs</h1>
          <p className="mt-1 text-sm text-ink-muted">
            Real-time SSE events from the multi-route Playwright scanner and intelligence engines.
          </p>
        </div>

        <div className="flex items-center gap-2">
          {recentScans.length > 0 && (
            <select
              value={scan?.id || ''}
              onChange={(e) => onSelectScan(e.target.value)}
              className="input-field w-72 font-mono text-xs"
            >
              {recentScans.map((s) => (
                <option key={s.id} value={s.id}>
                  {s.projectName} — {s.status} ({new Date(s.createdAt).toLocaleTimeString()})
                </option>
              ))}
            </select>
          )}
          {scan && active && (
            <button type="button" onClick={() => onCancel(scan.id)} className="btn-danger">
              <Square className="h-3.5 w-3.5" />
              Cancel Scan
            </button>
          )}
          {scan && scan.status === 'COMPLETED' && (
            <button type="button" onClick={() => onViewResults(scan.id)} className="btn-primary">
              View Report
              <ArrowRight className="h-4 w-4" />
            </button>
          )}
        </div>
      </div>

      {!scan ? (
        <div className="card p-12 text-center">
          <Terminal className="mx-auto h-10 w-10 text-ink-subtle" />
          <h2 className="mt-3 text-base font-bold text-ink">No scan selected</h2>
          <p className="mt-1 text-sm text-ink-muted">
            Start a scan from Projects to watch live logs stream here.
          </p>
        </div>
      ) : (
        <>
          <div className="card p-5">
            <div className="flex flex-wrap items-center justify-between gap-4">
              <div className="min-w-0">
                <div className="flex items-center gap-3">
                  <h2 className="truncate text-lg font-bold text-ink">{scan.projectName}</h2>
                  <StatusBadge status={scan.status} />
                </div>
                <p className="mt-1 truncate font-mono text-xs text-terracotta">{scan.targetUrl}</p>
              </div>
              <div className="flex items-center gap-5 text-xs text-ink-muted">
                <div className="flex items-center gap-1.5">
                  <Clock className="h-3.5 w-3.5" />
                  Timeout: <span className="font-mono font-semibold text-ink">{scan.timeoutSeconds}s</span>
                </div>
                {scan.durationMs != null && (
                  <div>
                    Duration:{' '}
                    <span className="font-mono font-semibold text-ink">
                      {(scan.durationMs / 1000).toFixed(2)}s
                    </span>
                  </div>
                )}
              </div>
            </div>

            <div className="mt-5 grid grid-cols-2 gap-2 sm:grid-cols-6">
              {PIPELINE_STEPS.map((step, idx) => {
                const done = scan.status === 'COMPLETED' || (currentStepIdx > idx && currentStepIdx !== -1);
                const current = scan.status === step;
                return (
                  <div
                    key={step}
                    className={`flex items-center gap-2 rounded-xl border px-2.5 py-2 text-[11px] font-semibold transition ${
                      done
                        ? 'border-emerald-300 bg-emerald-50 text-emerald-700'
                        : current
                        ? 'border-terracotta/40 bg-terracotta-soft text-terracotta-hover'
                        : 'border-sand bg-canvas text-ink-subtle'
                    }`}
                  >
                    {done ? (
                      <CheckCircle2 className="h-3.5 w-3.5 shrink-0" />
                    ) : (
                      <span className={`h-2 w-2 shrink-0 rounded-full ${current ? 'animate-pulse bg-terracotta' : 'bg-sand'}`} />
                    )}
                    <span className="truncate">{step}</span>
                  </div>
                );
              })}
            </div>

            {scan.errorMessage && (
              <div className="mt-4 flex items-start gap-2 rounded-xl border border-red-300 bg-red-50 p-3 text-sm text-red-700">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
                <span className="break-all">{scan.errorMessage}</span>
              </div>
            )}
          </div>

          {/* Warm Espresso-Ink console log panel */}
          <div className="overflow-hidden rounded-2xl border border-ink/20 bg-ink shadow-warm-md">
            <div className="flex items-center justify-between border-b border-white/10 px-4 py-2.5 text-xs text-stone-300">
              <div className="flex items-center gap-2 font-semibold">
                <Terminal className="h-3.5 w-3.5 text-terracotta" />
                Live Telemetry Log ({events.length} events)
              </div>
              <span className="font-mono text-[11px] text-stone-400">scanId: {scan.id}</span>
            </div>
            <div className="max-h-[440px] min-h-[260px] overflow-y-auto p-4 font-mono text-xs leading-relaxed text-stone-100">
              {events.length === 0 ? (
                <div className="text-stone-400">Waiting for scan events...</div>
              ) : (
                events.map((evt, idx) => {
                  const levelColor =
                    evt.level === 'ERROR'
                      ? 'text-[#F87171]'
                      : evt.level === 'WARN'
                      ? 'text-[#FBBF24]'
                      : 'text-[#F29B80]';
                  return (
                    <div key={idx} className="flex gap-3 border-b border-white/5 py-1.5">
                      <span className="shrink-0 text-stone-500">
                        {new Date(evt.timestamp).toLocaleTimeString()}
                      </span>
                      <span className={`w-12 shrink-0 font-semibold ${levelColor}`}>{evt.level}</span>
                      <span className="w-28 shrink-0 text-amber-200">[{evt.stage}]</span>
                      <span className="break-all text-stone-100">{evt.message}</span>
                    </div>
                  );
                })
              )}
              <div ref={logEndRef} />
            </div>
          </div>
        </>
      )}
    </div>
  );
}
