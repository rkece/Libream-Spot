import React from 'react';
import { FolderKanban, Activity, Layers, Settings, Sparkles } from 'lucide-react';
import { brandAssets } from '../assets/brand';

export type NavTab = 'projects' | 'live' | 'results' | 'settings';

interface SidebarProps {
  activeTab: NavTab;
  onSelect: (tab: NavTab) => void;
  backendOnline: boolean;
  aiConfigured: boolean;
  hasActiveScan: boolean;
}

const navItems: { id: NavTab; label: string; icon: React.FC<{ className?: string }> }[] = [
  { id: 'projects', label: 'Projects', icon: FolderKanban },
  { id: 'live', label: 'Active Scan / Logs', icon: Activity },
  { id: 'results', label: 'Intelligence Report', icon: Layers },
  { id: 'settings', label: 'Settings', icon: Settings },
];

export function Sidebar({
  activeTab,
  onSelect,
  backendOnline,
  aiConfigured,
  hasActiveScan,
}: SidebarProps) {
  return (
    <aside className="flex h-full w-64 shrink-0 flex-col border-r border-sand bg-surface">
      {/* Brand header */}
      <div className="flex items-center gap-3 border-b border-sand px-4 py-4">
        <img
          src={brandAssets.sidebarIcon}
          alt="Libream Spot"
          className="h-10 w-10 shrink-0 rounded-xl border border-sand bg-canvas object-contain p-0.5"
        />
        <div className="min-w-0">
          <div className="truncate text-base font-bold tracking-tight text-ink">Libream Spot</div>
          <div className="truncate text-[11px] font-medium text-ink-subtle">Web Diagnostics &amp; AI</div>
        </div>
      </div>

      {/* Navigation */}
      <nav className="flex-1 space-y-1 p-3">
        {navItems.map((item) => {
          const Icon = item.icon;
          const active = activeTab === item.id;
          return (
            <button
              key={item.id}
              type="button"
              onClick={() => onSelect(item.id)}
              className={`flex w-full items-center gap-2.5 rounded-xl px-3 py-2.5 text-left text-sm font-semibold transition ${
                active
                  ? 'bg-terracotta-soft text-terracotta-hover ring-1 ring-inset ring-terracotta/30'
                  : 'text-ink-muted hover:bg-elevated hover:text-ink'
              }`}
            >
              <Icon className="h-4 w-4 shrink-0" />
              <span className="truncate">{item.label}</span>
              {item.id === 'live' && hasActiveScan && (
                <span className="ml-auto h-2 w-2 animate-pulse rounded-full bg-terracotta" />
              )}
            </button>
          );
        })}
      </nav>

      {/* Live status footer */}
      <div className="space-y-2 border-t border-sand p-3 text-xs">
        <div className="flex items-center justify-between rounded-xl bg-elevated px-3 py-2">
          <span className="font-medium text-ink-muted">Backend API</span>
          <span
            className={`inline-flex items-center gap-1.5 font-semibold ${
              backendOnline ? 'text-emerald-700' : 'text-red-700'
            }`}
          >
            <span
              className={`h-1.5 w-1.5 rounded-full ${
                backendOnline ? 'bg-emerald-600' : 'bg-red-600'
              }`}
            />
            {backendOnline ? 'Online' : 'Offline'}
          </span>
        </div>
        <div className="flex items-center justify-between rounded-xl bg-elevated px-3 py-2">
          <span className="inline-flex items-center gap-1 font-medium text-ink-muted">
            <Sparkles className="h-3.5 w-3.5 text-terracotta" />
            Gemini AI
          </span>
          <span className={aiConfigured ? 'font-semibold text-emerald-700' : 'font-semibold text-amber-700'}>
            {aiConfigured ? 'Ready' : 'Fallback'}
          </span>
        </div>
      </div>
    </aside>
  );
}
