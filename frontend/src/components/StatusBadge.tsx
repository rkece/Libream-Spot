import React from 'react';
import type { ScanStatus, Severity } from '../types/api';

const severityStyles: Record<Severity, string> = {
  CRITICAL: 'border-red-300 bg-red-50 text-red-700',
  HIGH: 'border-terracotta/40 bg-terracotta-soft text-terracotta-hover',
  MEDIUM: 'border-amber-300 bg-amber-50 text-amber-800',
  LOW: 'border-stone-300 bg-elevated text-ink-muted',
  INFO: 'border-sand bg-canvas text-ink-subtle',
};

const statusStyles: Record<ScanStatus, string> = {
  QUEUED: 'border-sand bg-elevated text-ink-muted',
  INITIALIZING: 'border-terracotta/30 bg-terracotta-soft text-terracotta-hover',
  RUNNING: 'border-terracotta/40 bg-terracotta-soft text-terracotta-hover',
  COLLECTING: 'border-amber-300 bg-amber-50 text-amber-800',
  ANALYZING: 'border-stone-400 bg-elevated text-ink',
  COMPLETED: 'border-emerald-300 bg-emerald-50 text-emerald-700',
  FAILED: 'border-red-300 bg-red-50 text-red-700',
  TIMEOUT: 'border-amber-300 bg-amber-50 text-amber-800',
  CANCELLED: 'border-sand bg-elevated text-ink-subtle',
};

export function SeverityBadge({ severity }: { severity: Severity }) {
  return (
    <span
      className={`inline-flex items-center rounded-md border px-2 py-0.5 text-[11px] font-semibold tracking-wide ${
        severityStyles[severity] || severityStyles.INFO
      }`}
    >
      {severity}
    </span>
  );
}

export function StatusBadge({ status }: { status: ScanStatus }) {
  const isActive = ['QUEUED', 'INITIALIZING', 'RUNNING', 'COLLECTING', 'ANALYZING'].includes(status);
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${
        statusStyles[status] || statusStyles.QUEUED
      }`}
    >
      {isActive && <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-current" />}
      {status}
    </span>
  );
}

export function isTerminalStatus(status: ScanStatus | undefined | null): boolean {
  if (!status) return true;
  return ['COMPLETED', 'FAILED', 'TIMEOUT', 'CANCELLED'].includes(status);
}

export function scoreColor(score: number | null | undefined): string {
  if (score == null) return '#8A7E75';
  if (score >= 90) return '#15803D';
  if (score >= 75) return '#0F766E';
  if (score >= 55) return '#B45309';
  return '#D95D39';
}
