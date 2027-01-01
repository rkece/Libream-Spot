import React, { useState } from 'react';
import {
  KeyRound,
  ExternalLink,
  Eye,
  EyeOff,
  CheckCircle2,
  AlertTriangle,
  AlertCircle,
  ShieldCheck,
  Sparkles,
} from 'lucide-react';
import { brandAssets } from '../assets/brand';
import { api } from '../services/api';

interface ByokOnboardingModalProps {
  defaultModel: string;
  onSaveKey: (apiKey: string, model: string) => Promise<void>;
  onSkip: () => void;
}

const AI_STUDIO_URL = 'https://aistudio.google.com/apikey';

export function ByokOnboardingModal({ defaultModel, onSaveKey, onSkip }: ByokOnboardingModalProps) {
  const [apiKey, setApiKey] = useState('');
  const [model, setModel] = useState(defaultModel || 'gemini-2.5-flash');
  const [showKey, setShowKey] = useState(false);
  const [busy, setBusy] = useState(false);
  const [status, setStatus] = useState<{ kind: 'ok' | 'warn' | 'err'; text: string } | null>(null);

  const openAiStudio = () => {
    if (window.spotElectron?.openExternal) window.spotElectron.openExternal(AI_STUDIO_URL);
    else window.open(AI_STUDIO_URL, '_blank', 'noopener,noreferrer');
  };

  const handleTestAndSave = async (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = apiKey.trim();
    if (!trimmed) {
      setStatus({ kind: 'err', text: 'Please paste your Gemini API key first.' });
      return;
    }
    setBusy(true);
    setStatus(null);
    try {
      const check = await api.testGeminiKey(trimmed, model.trim());
      if (!check.valid) {
        setStatus({ kind: 'err', text: check.message });
        return;
      }
      await onSaveKey(trimmed, model.trim());
      setApiKey('');
      setStatus({
        kind: check.quotaExceeded ? 'warn' : 'ok',
        text: check.quotaExceeded
          ? `${check.message} Key saved — fallback mode stays on until quota resets.`
          : 'Key verified, hidden, and saved!',
      });
    } catch (err) {
      setStatus({ kind: 'err', text: err instanceof Error ? err.message : 'Failed to verify API key' });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-ink/40 p-4 backdrop-blur-sm">
      <div className="card w-full max-w-xl overflow-hidden shadow-warm-md">
        <div className="flex items-center gap-4 border-b border-sand bg-elevated px-6 py-5">
          <img
            src={brandAssets.appLogo}
            alt="Libream Spot"
            className="h-12 w-12 shrink-0 rounded-xl border border-sand bg-surface object-contain p-1"
          />
          <div>
            <div className="flex items-center gap-2 text-lg font-bold text-ink">
              Connect Your Free Gemini Key
              <Sparkles className="h-4 w-4 text-terracotta" />
            </div>
            <p className="mt-0.5 text-xs text-ink-muted">
              Bring Your Own Key (BYOK) — your key stays hidden inside Libream Spot.
            </p>
          </div>
        </div>

        <form onSubmit={handleTestAndSave} className="space-y-4 p-6">
          <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-sand bg-canvas p-3.5">
            <div className="text-xs text-ink-muted">
              <div className="font-semibold text-ink">Step 1 — Create a free API key</div>
              <div className="mt-0.5">Open Google AI Studio and copy your key (~20 seconds).</div>
            </div>
            <button type="button" onClick={openAiStudio} className="btn-secondary shrink-0 text-xs">
              Google AI Studio <ExternalLink className="h-3.5 w-3.5" />
            </button>
          </div>

          <div className="space-y-2">
            <label className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wider text-ink-muted">
              <KeyRound className="h-3.5 w-3.5 text-terracotta" />
              Step 2 — Paste Your Key
            </label>
            <div className="relative">
              <input
                type={showKey ? 'text' : 'password'}
                value={apiKey}
                onChange={(e) => setApiKey(e.target.value)}
                placeholder="AIzaSy..."
                className="input-field pr-10 font-mono"
                autoComplete="off"
              />
              <button
                type="button"
                onClick={() => setShowKey((s) => !s)}
                className="absolute right-3 top-1/2 -translate-y-1/2 text-ink-subtle hover:text-ink"
              >
                {showKey ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            <div className="flex items-center gap-1.5 text-[11px] text-ink-subtle">
              <ShieldCheck className="h-3.5 w-3.5 text-emerald-700" />
              After saving, the full key is never shown again in the UI.
            </div>
          </div>

          <div>
            <label className="mb-1 block text-[11px] font-semibold uppercase tracking-wider text-ink-subtle">
              Model
            </label>
            <input
              type="text"
              value={model}
              onChange={(e) => setModel(e.target.value)}
              className="input-field font-mono text-xs"
            />
          </div>

          {status && (
            <div
              className={`flex items-start gap-2 rounded-xl border px-3.5 py-2.5 text-xs ${
                status.kind === 'ok'
                  ? 'border-emerald-300 bg-emerald-50 text-emerald-800'
                  : status.kind === 'warn'
                  ? 'border-amber-300 bg-amber-50 text-amber-800'
                  : 'border-red-300 bg-red-50 text-red-700'
              }`}
            >
              {status.kind === 'ok' ? (
                <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0" />
              ) : status.kind === 'warn' ? (
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" />
              ) : (
                <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" />
              )}
              <span>{status.text}</span>
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-sand pt-4">
            <button type="button" onClick={onSkip} disabled={busy} className="btn-secondary text-xs">
              Skip for now
            </button>
            <button type="submit" disabled={busy} className="btn-primary">
              <Sparkles className="h-3.5 w-3.5" />
              {busy ? 'Checking...' : 'Test & Save Key'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
