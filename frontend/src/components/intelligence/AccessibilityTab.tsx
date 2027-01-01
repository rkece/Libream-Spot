import React, { useMemo, useState } from 'react';
import { Accessibility, CheckCircle2, ExternalLink } from 'lucide-react';
import type { AccessibilityFindingDto } from '../../types/api';
import { HealthGauge } from '../HealthGauge';

const CATEGORIES = ['ALL', 'Contrast', 'ARIA', 'Labels', 'Keyboard', 'Structure'];

export function AccessibilityTab({
  score,
  findings,
}: {
  score: number | null;
  findings: AccessibilityFindingDto[];
}) {
  const [catFilter, setCatFilter] = useState('ALL');

  const counts = useMemo(() => {
    const map: Record<string, number> = { Contrast: 0, ARIA: 0, Labels: 0, Keyboard: 0, Structure: 0 };
    for (const f of findings) {
      map[f.category] = (map[f.category] || 0) + 1;
    }
    return map;
  }, [findings]);

  const filtered = useMemo(
    () => (catFilter === 'ALL' ? findings : findings.filter((f) => f.category === catFilter)),
    [findings, catFilter]
  );

  const openExternal = (url: string) => {
    if (window.spotElectron?.openExternal) window.spotElectron.openExternal(url);
    else window.open(url, '_blank', 'noopener,noreferrer');
  };

  return (
    <div className="space-y-5">
      <div className="grid gap-4 md:grid-cols-4">
        <div className="card flex flex-col items-center justify-center p-5">
          <HealthGauge score={score} label="Accessibility" size={120} />
          <div className="mt-2 text-xs text-ink-muted">Powered by axe-core</div>
        </div>

        <div className="card grid grid-cols-2 gap-3 p-5 sm:grid-cols-5 md:col-span-3">
          {Object.entries(counts).map(([cat, count]) => (
            <button
              key={cat}
              type="button"
              onClick={() => setCatFilter(catFilter === cat ? 'ALL' : cat)}
              className={`flex flex-col items-center justify-center rounded-xl border p-3 transition ${
                catFilter === cat
                  ? 'border-terracotta bg-terracotta-soft text-terracotta-hover'
                  : 'border-sand bg-canvas text-ink hover:bg-elevated'
              }`}
            >
              <span className="font-mono text-2xl font-bold">{count}</span>
              <span className="mt-1 text-xs font-semibold">{cat}</span>
            </button>
          ))}
        </div>
      </div>

      <div className="card p-5">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-sand pb-3">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <Accessibility className="h-4 w-4 text-terracotta" />
            Accessibility Violations ({filtered.length})
          </div>
          <div className="flex flex-wrap gap-1.5">
            {CATEGORIES.map((c) => (
              <button
                key={c}
                type="button"
                onClick={() => setCatFilter(c)}
                className={`rounded-lg px-2.5 py-1 text-xs font-semibold transition ${
                  catFilter === c
                    ? 'bg-terracotta text-white'
                    : 'bg-elevated text-ink-muted hover:text-ink'
                }`}
              >
                {c}
              </button>
            ))}
          </div>
        </div>

        {filtered.length === 0 ? (
          <div className="py-10 text-center text-sm text-emerald-700">
            <CheckCircle2 className="mx-auto mb-2 h-6 w-6" />
            No accessibility issues found in this category.
          </div>
        ) : (
          <div className="mt-4 space-y-3">
            {filtered.map((f) => {
              const badge =
                f.impact === 'critical'
                  ? 'border-red-300 bg-red-50 text-red-700'
                  : f.impact === 'serious'
                  ? 'border-terracotta/40 bg-terracotta-soft text-terracotta-hover'
                  : 'border-amber-300 bg-amber-50 text-amber-800';
              return (
                <div key={f.id} className="rounded-xl border border-sand bg-canvas p-4 text-xs">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className={`rounded border px-2 py-0.5 text-[10px] font-bold uppercase ${badge}`}>
                        {f.impact}
                      </span>
                      <span className="rounded bg-elevated px-2 py-0.5 font-mono text-[10px] font-semibold text-ink-muted">
                        {f.category}
                      </span>
                      <span className="text-sm font-bold text-ink">{f.title}</span>
                    </div>
                    {f.helpUrl && (
                      <button
                        type="button"
                        onClick={() => openExternal(f.helpUrl!)}
                        className="inline-flex items-center gap-1 font-semibold text-terracotta hover:underline"
                      >
                        Guide <ExternalLink className="h-3 w-3" />
                      </button>
                    )}
                  </div>
                  <p className="mt-1.5 text-ink-muted">{f.description}</p>
                  {f.targetSelector && (
                    <div className="mt-2 font-mono text-[11px] text-ink">
                      <span className="font-sans font-semibold text-ink-subtle">Selector: </span>
                      <code className="rounded bg-elevated px-1.5 py-0.5">{f.targetSelector}</code>
                    </div>
                  )}
                  {f.htmlSnippet && (
                    <pre className="mt-2 overflow-x-auto rounded-lg border border-sand bg-surface p-2.5 font-mono text-[11px] text-ink">
                      {f.htmlSnippet}
                    </pre>
                  )}
                  {f.fixSuggestion && (
                    <div className="mt-2 text-ink">
                      <strong className="text-terracotta-hover">Fix:</strong> {f.fixSuggestion}
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </div>
  );
}
