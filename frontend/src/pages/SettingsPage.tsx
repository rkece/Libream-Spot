import React, { useEffect, useState } from 'react';
import {
  KeyRound,
  ShieldCheck,
  Save,
  Trash2,
  CheckCircle2,
  AlertCircle,
  AlertTriangle,
  Server,
  ExternalLink,
  Sparkles,
} from 'lucide-react';
import type { SettingsResponse, UpdateSettingsPayload } from '../types/api';
import { api, getApiBaseUrl, setApiBaseUrl } from '../services/api';

interface SettingsPageProps {
  settings: SettingsResponse | null;
  onSave: (payload: UpdateSettingsPayload) => Promise<void>;
  onApiUrlChanged: () => void;
}

export function SettingsPage({ settings, onSave, onApiUrlChanged }: SettingsPageProps) {
  const [apiKeyInput, setApiKeyInput] = useState('');
  const [geminiModel, setGeminiModel] = useState('gemini-2.5-flash');
  const [timeoutSeconds, setTimeoutSeconds] = useState(45);
  const [ssrfEnabled, setSsrfEnabled] = useState(true);
  const [allowLocal, setAllowLocal] = useState(true);
  const [backendUrl, setBackendUrl] = useState(getApiBaseUrl());
  const [saving, setSaving] = useState(false);
  const [testing, setTesting] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'ok' | 'warn' | 'err'; text: string } | null>(null);

  useEffect(() => {
    if (settings) {
      setGeminiModel(settings.geminiModel);
      setTimeoutSeconds(settings.defaultTimeoutSeconds);
      setSsrfEnabled(settings.ssrfProtectionEnabled);
      setAllowLocal(settings.allowLocalDevUrls);
    }
  }, [settings]);

  const handleSave = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setFeedback(null);
    try {
      if (backendUrl.trim() !== getApiBaseUrl()) {
        setApiBaseUrl(backendUrl);
        onApiUrlChanged();
      }
      await onSave({
        geminiApiKey: apiKeyInput.trim() || undefined,
        geminiModel: geminiModel.trim(),
        defaultTimeoutSeconds: Number(timeoutSeconds),
        ssrfProtectionEnabled: ssrfEnabled,
        allowLocalDevUrls: allowLocal,
      });
      setApiKeyInput('');
      setFeedback({ type: 'ok', text: 'Settings saved successfully.' });
    } catch (err) {
      setFeedback({ type: 'err', text: err instanceof Error ? err.message : 'Failed to save settings' });
    } finally {
      setSaving(false);
    }
  };

  const handleClearKey = async () => {
    setSaving(true);
    setFeedback(null);
    try {
      await onSave({ clearGeminiApiKey: true });
      setFeedback({ type: 'ok', text: 'Saved Gemini API key removed.' });
    } catch (err) {
      setFeedback({ type: 'err', text: err instanceof Error ? err.message : 'Failed to clear key' });
    } finally {
      setSaving(false);
    }
  };

  const handleTestKey = async () => {
    setTesting(true);
    setFeedback(null);
    try {
      const res = await api.testGeminiKey(apiKeyInput.trim() || undefined, geminiModel.trim() || undefined);
      if (!res.valid) setFeedback({ type: 'err', text: res.message });
      else if (res.quotaExceeded) setFeedback({ type: 'warn', text: res.message });
      else setFeedback({ type: 'ok', text: res.message });
    } catch (err) {
      setFeedback({ type: 'err', text: err instanceof Error ? err.message : 'Failed to test key' });
    } finally {
      setTesting(false);
    }
  };

  const openAiStudio = () => {
    const url = 'https://aistudio.google.com/apikey';
    if (window.spotElectron?.openExternal) window.spotElectron.openExternal(url);
    else window.open(url, '_blank', 'noopener,noreferrer');
  };

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-ink">Settings</h1>
        <p className="mt-1 text-sm text-ink-muted">
          Manage your Gemini API key (BYOK), scan timeout, SSRF safety guard, and backend URL.
        </p>
      </div>

      {feedback && (
        <div
          className={`flex items-center gap-2 rounded-xl border px-4 py-3 text-sm ${
            feedback.type === 'ok'
              ? 'border-emerald-300 bg-emerald-50 text-emerald-800'
              : feedback.type === 'warn'
              ? 'border-amber-300 bg-amber-50 text-amber-800'
              : 'border-red-300 bg-red-50 text-red-700'
          }`}
        >
          {feedback.type === 'ok' ? (
            <CheckCircle2 className="h-4 w-4 shrink-0" />
          ) : feedback.type === 'warn' ? (
            <AlertTriangle className="h-4 w-4 shrink-0" />
          ) : (
            <AlertCircle className="h-4 w-4 shrink-0" />
          )}
          <span>{feedback.text}</span>
        </div>
      )}

      <form onSubmit={handleSave} className="space-y-5">
        <section className="card space-y-4 p-5">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2 text-sm font-bold text-ink">
              <KeyRound className="h-4 w-4 text-terracotta" />
              Google Gemini API (BYOK)
            </div>
            <span
              className={`rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${
                settings?.geminiApiKeyConfigured
                  ? 'border-emerald-300 bg-emerald-50 text-emerald-700'
                  : 'border-amber-300 bg-amber-50 text-amber-800'
              }`}
            >
              {settings?.geminiApiKeyConfigured
                ? `Configured (${settings.geminiApiKeyMasked})`
                : 'Not Configured (Fallback Mode)'}
            </span>
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-ink-muted">
              Gemini API Key
            </label>
            <div className="flex gap-2">
              <input
                type="password"
                value={apiKeyInput}
                onChange={(e) => setApiKeyInput(e.target.value)}
                placeholder={settings?.geminiApiKeyConfigured ? 'Enter new key to replace saved key' : 'AIzaSy...'}
                className="input-field font-mono"
              />
              <button type="button" onClick={handleTestKey} disabled={saving || testing} className="btn-secondary shrink-0">
                <Sparkles className="h-4 w-4 text-terracotta" />
                {testing ? 'Testing...' : 'Test Key'}
              </button>
              {settings?.geminiApiKeyConfigured && (
                <button type="button" onClick={handleClearKey} disabled={saving} className="btn-danger shrink-0" title="Remove key">
                  <Trash2 className="h-4 w-4" />
                </button>
              )}
            </div>
            <div className="mt-1.5 flex flex-wrap items-center justify-between gap-2 text-xs text-ink-subtle">
              <span>Full key stays hidden and is never returned to the UI.</span>
              <button type="button" onClick={openAiStudio} className="inline-flex items-center gap-1 font-semibold text-terracotta hover:text-terracotta-hover">
                Get free key <ExternalLink className="h-3 w-3" />
              </button>
            </div>
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-ink-muted">
              Gemini Model
            </label>
            <input
              type="text"
              value={geminiModel}
              onChange={(e) => setGeminiModel(e.target.value)}
              placeholder="gemini-2.5-flash"
              className="input-field font-mono"
            />
            <p className="mt-1 text-xs text-ink-subtle">
              Click <strong>Test Key</strong> to confirm your model name works on Google AI Studio (if you get HTTP 404, try <code className="font-mono">gemini-2.5-flash</code> or <code className="font-mono">gemini-2.0-flash</code>).
            </p>
          </div>
        </section>

        <section className="card space-y-4 p-5">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <ShieldCheck className="h-4 w-4 text-terracotta" />
            Scanner &amp; SSRF Protection
          </div>

          <div>
            <label className="mb-1.5 block text-xs font-semibold uppercase tracking-wider text-ink-muted">
              Default Scan Timeout (seconds)
            </label>
            <input
              type="number"
              min={10}
              max={180}
              value={timeoutSeconds}
              onChange={(e) => setTimeoutSeconds(Number(e.target.value))}
              className="input-field w-40 font-mono"
            />
          </div>

          <label className="flex cursor-pointer items-center justify-between rounded-xl border border-sand bg-elevated px-3.5 py-3">
            <div>
              <div className="text-sm font-semibold text-ink">Public SSRF Protection Guard</div>
              <div className="text-xs text-ink-muted">
                Blocks private, loopback, and cloud metadata IPs for public URLs.
              </div>
            </div>
            <input
              type="checkbox"
              checked={ssrfEnabled}
              onChange={(e) => setSsrfEnabled(e.target.checked)}
              className="h-4 w-4 accent-[#D95D39]"
            />
          </label>

          <label className="flex cursor-pointer items-center justify-between rounded-xl border border-sand bg-elevated px-3.5 py-3">
            <div>
              <div className="text-sm font-semibold text-ink">Allow Local Dev Targets</div>
              <div className="text-xs text-ink-muted">
                Allow scanning <code className="font-mono">http://localhost:*</code> during development.
              </div>
            </div>
            <input
              type="checkbox"
              checked={allowLocal}
              onChange={(e) => setAllowLocal(e.target.checked)}
              className="h-4 w-4 accent-[#D95D39]"
            />
          </label>
        </section>

        <section className="card space-y-3 p-5">
          <div className="flex items-center gap-2 text-sm font-bold text-ink">
            <Server className="h-4 w-4 text-ink-subtle" />
            Backend API URL
          </div>
          <input
            type="url"
            value={backendUrl}
            onChange={(e) => setBackendUrl(e.target.value)}
            className="input-field font-mono"
          />
          {settings && (
            <div className="text-xs text-ink-subtle">
              Auth dev bypass:{' '}
              <span className="font-mono font-semibold text-ink">
                {settings.securityDevBypass ? 'ENABLED (local dev)' : 'DISABLED (JWT required)'}
              </span>
            </div>
          )}
        </section>

        <div className="flex justify-end">
          <button type="submit" disabled={saving} className="btn-primary">
            <Save className="h-4 w-4" />
            {saving ? 'Saving...' : 'Save Settings'}
          </button>
        </div>
      </form>
    </div>
  );
}
