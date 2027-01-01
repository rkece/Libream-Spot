import React from 'react';
import { Gauge, Zap, AlertTriangle, CheckCircle2 } from 'lucide-react';
import type { PerformanceReportDto } from '../../types/api';
import { HealthGauge } from '../HealthGauge';

export function PerformanceTab({ report }: { report: PerformanceReportDto | null }) {
  if (!report) {
    return (
      <div className="card p-12 text-center text-sm text-ink-muted">
        No performance intelligence report recorded for this scan yet. Run a new scan to collect Core Web Vitals and request waterfall timings.
      </div>
    );
  }

  const maxDuration = Math.max(
    1,
    ...(report.slowestRequests || []).map((r) => r.durationMs || 0)
  );

  return (
    <div className="space-y-5">
      {/* 3 Gauges */}
      <div className="grid gap-4 md:grid-cols-3">
        <div className="card flex flex-col items-center p-5">
          <HealthGauge score={report.loadSpeedScore} label="Load Speed" size={118} />
          <div className="mt-2 text-xs text-ink-muted">
            Full Load: <strong className="font-mono text-ink">{ms(report.loadEventMs)}</strong>
          </div>
        </div>
        <div className="card flex flex-col items-center p-5">
          <HealthGauge score={report.apiLatencyScore} label="API Latency" size={118} />
          <div className="mt-2 text-xs text-ink-muted">
            Avg API: <strong className="font-mono text-ink">{ms(report.avgApiLatencyMs)}</strong>
          </div>
        </div>
        <div className="card flex flex-col items-center p-5">
          <HealthGauge score={report.coreWebVitalsScore} label="Core Web Vitals" size={118} />
          <div className="mt-2 text-xs text-ink-muted">
            LCP <strong className="font-mono text-ink">{ms(report.lcpMs)}</strong> · CLS{' '}
            <strong className="font-mono text-ink">{report.cls ?? '--'}</strong>
          </div>
        </div>
      </div>

      {/* Metrics Strip */}
      <div className="card grid grid-cols-2 gap-3 p-4 sm:grid-cols-6">
        <Stat label="TTFB" value={ms(report.ttfbMs)} good={report.ttfbMs != null && report.ttfbMs <= 800} />
        <Stat label="FCP" value={ms(report.fcpMs)} good={report.fcpMs != null && report.fcpMs <= 1800} />
        <Stat label="LCP" value={ms(report.lcpMs)} good={report.lcpMs != null && report.lcpMs <= 2500} />
        <Stat label="CLS" value={report.cls != null ? String(report.cls) : '--'} good={report.cls != null && report.cls <= 0.1} />
        <Stat label="Requests" value={String(report.totalRequests ?? '--')} />
        <Stat label="Total Size" value={formatBytes(report.transferredBytes)} />
      </div>

      {/* Slowest Requests Waterfall Bar Chart */}
      <div className="card p-5">
        <div className="flex items-center gap-2 text-sm font-bold text-ink">
          <Gauge className="h-4 w-4 text-terracotta" />
          Slowest Requests Waterfall
        </div>

        {report.slowestRequests.length === 0 ? (
          <div className="mt-4 text-sm text-ink-muted">No individual request timings captured.</div>
        ) : (
          <div className="mt-4 space-y-2.5">
            {report.slowestRequests.map((r, i) => {
              const pct = Math.max(4, Math.round((r.durationMs / maxDuration) * 100));
              const barColor = r.failed
                ? 'bg-red-600'
                : r.durationMs > 2000
                ? 'bg-terracotta'
                : r.durationMs > 900
                ? 'bg-amber-500'
                : 'bg-emerald-600';
              return (
                <div key={i} className="space-y-1 text-xs">
                  <div className="flex items-center justify-between gap-3">
                    <div className="flex min-w-0 items-center gap-2">
                      <span className="shrink-0 rounded bg-elevated px-1.5 py-0.5 font-mono text-[10px] font-semibold uppercase text-ink-muted">
                        {r.resourceType}
                      </span>
                      <span className="truncate font-mono text-ink" title={r.url}>
                        {r.label}
                      </span>
                    </div>
                    <div className="flex shrink-0 items-center gap-3 font-mono text-[11px]">
                      <span className="text-ink-subtle">{formatBytes(r.sizeBytes)}</span>
                      <span className={`font-bold ${r.failed ? 'text-red-700' : 'text-ink'}`}>
                        {r.durationMs} ms
                      </span>
                    </div>
                  </div>
                  <div className="h-2 overflow-hidden rounded-full bg-elevated">
                    <div className={`h-full rounded-full transition-all ${barColor}`} style={{ width: `${pct}%` }} />
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      {/* Bottlenecks & Actionable Speed Fixes */}
      <div className="grid gap-4 md:grid-cols-2">
        <div className="card p-5">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <AlertTriangle className="h-4 w-4 text-terracotta" />
            Detected Bottlenecks
          </div>
          {report.bottlenecks.length === 0 ? (
            <div className="mt-4 flex items-center gap-2 text-sm text-emerald-700">
              <CheckCircle2 className="h-4 w-4" /> No major speed bottlenecks found.
            </div>
          ) : (
            <div className="mt-3 space-y-2.5">
              {report.bottlenecks.map((b, i) => (
                <div key={i} className="rounded-xl border border-sand bg-canvas p-3.5 text-xs">
                  <div className="font-bold text-ink">{b.title}</div>
                  <p className="mt-1 text-ink-muted">{b.detail}</p>
                  <p className="mt-1.5 font-medium text-terracotta-hover">Fix: {b.fix}</p>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="card p-5">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <Zap className="h-4 w-4 text-terracotta" />
            Speed Recommendations
          </div>
          <ul className="mt-3 space-y-2 text-xs text-ink-muted">
            {report.recommendations.map((rec, i) => (
              <li key={i} className="flex items-start gap-2.5 rounded-xl border border-sand bg-canvas p-3">
                <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-full bg-terracotta-soft font-mono text-[10px] font-bold text-terracotta">
                  {i + 1}
                </span>
                <span className="text-ink">{rec}</span>
              </li>
            ))}
          </ul>
        </div>
      </div>
    </div>
  );
}

function Stat({ label, value, good }: { label: string; value: string; good?: boolean }) {
  return (
    <div className="rounded-xl bg-canvas px-3 py-2.5">
      <div className="text-[10px] font-semibold uppercase tracking-wider text-ink-subtle">{label}</div>
      <div className={`mt-0.5 font-mono text-sm font-bold ${good === false ? 'text-terracotta' : good ? 'text-emerald-700' : 'text-ink'}`}>
        {value}
      </div>
    </div>
  );
}

function ms(v: number | null | undefined) {
  return v != null ? `${v} ms` : '--';
}

function formatBytes(bytes: number | null | undefined) {
  if (!bytes || bytes <= 0) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
