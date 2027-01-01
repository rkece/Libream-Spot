import React, { useCallback, useEffect, useRef, useState } from 'react';
import { AlertCircle } from 'lucide-react';
import { Sidebar, type NavTab } from './components/Sidebar';
import { ProjectsPage } from './pages/ProjectsPage';
import { ActiveScanPage } from './pages/ActiveScanPage';
import { ScanResultsPage } from './pages/ScanResultsPage';
import { SettingsPage } from './pages/SettingsPage';
import { ByokOnboardingModal } from './components/ByokOnboardingModal';
import { isTerminalStatus } from './components/StatusBadge';
import { api } from './services/api';
import type {
  Project,
  ProjectPayload,
  ScanDetail,
  ScanEvent,
  ScanSummary,
  SettingsResponse,
  UpdateSettingsPayload,
} from './types/api';

export function App() {
  const [tab, setTab] = useState<NavTab>('projects');
  const [backendOnline, setBackendOnline] = useState(false);
  const [aiConfigured, setAiConfigured] = useState(false);
  const [globalError, setGlobalError] = useState<string | null>(null);

  const [projects, setProjects] = useState<Project[]>([]);
  const [scans, setScans] = useState<ScanSummary[]>([]);
  const [settings, setSettings] = useState<SettingsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [byokDismissed, setByokDismissed] = useState(
    () => localStorage.getItem('spot.byokDismissed') === 'true'
  );

  const [activeScanId, setActiveScanId] = useState<string | null>(null);
  const [liveEvents, setLiveEvents] = useState<ScanEvent[]>([]);
  const [selectedResultId, setSelectedResultId] = useState<string | null>(null);
  const [selectedDetail, setSelectedDetail] = useState<ScanDetail | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);

  const sseRef = useRef<EventSource | null>(null);

  const refreshAll = useCallback(async () => {
    try {
      const h = await api.health();
      setBackendOnline(true);
      setAiConfigured(h.aiConfigured);
      setGlobalError(null);

      const [projList, scanList, cfg] = await Promise.all([
        api.listProjects(),
        api.listScans(),
        api.getSettings(),
      ]);
      setProjects(projList);
      setScans(scanList);
      setSettings(cfg);
      setAiConfigured(cfg.geminiApiKeyConfigured);

      if (scanList.length > 0) {
        setActiveScanId((prev) => prev || scanList[0].id);
        setSelectedResultId((prev) => prev || scanList[0].id);
      }
    } catch (err) {
      setBackendOnline(false);
      setGlobalError(
        err instanceof Error
          ? `Cannot reach Spot backend: ${err.message}`
          : 'Cannot reach Spot backend API.'
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshAll();
    const interval = setInterval(refreshAll, 15000);
    return () => clearInterval(interval);
  }, [refreshAll]);

  // Subscribe to SSE for the active scan
  useEffect(() => {
    if (sseRef.current) {
      sseRef.current.close();
      sseRef.current = null;
    }
    if (!activeScanId || !backendOnline) return;

    let cancelled = false;
    api
      .getScanLogs(activeScanId)
      .then((logs) => {
        if (!cancelled) setLiveEvents(logs);
      })
      .catch(() => {});

    const currentScan = scans.find((s) => s.id === activeScanId);
    if (currentScan && isTerminalStatus(currentScan.status)) {
      return;
    }

    const source = api.subscribeScanEvents(activeScanId, (event) => {
      setLiveEvents((prev) => {
        const exists = prev.some(
          (e) => e.timestamp === event.timestamp && e.message === event.message && e.stage === event.stage
        );
        return exists ? prev : [...prev, event];
      });
      setScans((prev) =>
        prev.map((s) =>
          s.id === event.scanId
            ? {
                ...s,
                status: event.status,
                healthScore: event.healthScore ?? s.healthScore,
              }
            : s
        )
      );
      if (isTerminalStatus(event.status)) {
        source.close();
        refreshAll();
        if (event.status === 'COMPLETED') {
          setSelectedResultId(event.scanId);
        }
      }
    });
    sseRef.current = source;

    return () => {
      cancelled = true;
      source.close();
      sseRef.current = null;
    };
  }, [activeScanId, backendOnline, refreshAll]);

  // Load full scan detail when viewing Scan Results
  useEffect(() => {
    if (!selectedResultId || !backendOnline) {
      setSelectedDetail(null);
      return;
    }
    let cancelled = false;
    setDetailLoading(true);
    api
      .getScanDetail(selectedResultId)
      .then((detail) => {
        if (!cancelled) setSelectedDetail(detail);
      })
      .catch(() => {
        if (!cancelled) setSelectedDetail(null);
      })
      .finally(() => {
        if (!cancelled) setDetailLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [selectedResultId, backendOnline, scans.find((s) => s.id === selectedResultId)?.status]);

  const handleCreateProject = async (payload: ProjectPayload) => {
    await api.createProject(payload);
    await refreshAll();
  };

  const handleUpdateProject = async (id: string, payload: ProjectPayload) => {
    await api.updateProject(id, payload);
    await refreshAll();
  };

  const handleDeleteProject = async (id: string) => {
    await api.deleteProject(id);
    await refreshAll();
  };

  const handleStartScan = async (
    project: Project,
    timeoutSeconds: number,
    maxPages = 5,
    authorizedSecurityScan = false
  ) => {
    setGlobalError(null);
    const created = await api.startScan(project.id, {
      timeoutSeconds,
      maxPages,
      authorizedSecurityScan,
    });
    setScans((prev) => [created, ...prev]);
    setLiveEvents([]);
    setActiveScanId(created.id);
    setSelectedResultId(created.id);
    setTab('live');
  };

  const handleRunAuthorizedSecurityScan = async (projectId: string, maxPages: number) => {
    const project = projects.find((p) => p.id === projectId);
    if (!project) return;
    await handleStartScan(project, settings?.defaultTimeoutSeconds ?? 45, maxPages, true);
  };

  const handleCancelScan = async (scanId: string) => {
    await api.cancelScan(scanId);
    await refreshAll();
  };

  const handleDeleteScan = async (scanId: string) => {
    await api.deleteScan(scanId);
    if (selectedResultId === scanId) setSelectedResultId(null);
    if (activeScanId === scanId) setActiveScanId(null);
    await refreshAll();
  };

  const handleSaveSettings = async (payload: UpdateSettingsPayload) => {
    const updated = await api.updateSettings(payload);
    setSettings(updated);
    setAiConfigured(updated.geminiApiKeyConfigured);
  };

  const handleByokSave = async (apiKey: string, model: string) => {
    await handleSaveSettings({ geminiApiKey: apiKey, geminiModel: model });
    localStorage.setItem('spot.byokDismissed', 'true');
    setByokDismissed(true);
  };

  const handleByokSkip = () => {
    localStorage.setItem('spot.byokDismissed', 'true');
    setByokDismissed(true);
  };

  const showByokModal =
    backendOnline && settings !== null && !settings.geminiApiKeyConfigured && !byokDismissed;

  const activeScan = scans.find((s) => s.id === activeScanId) || null;
  const hasAnyActiveScan = scans.some((s) => !isTerminalStatus(s.status));

  return (
    <div className="flex h-screen w-screen overflow-hidden bg-canvas text-ink">
      <Sidebar
        activeTab={tab}
        onSelect={setTab}
        backendOnline={backendOnline}
        aiConfigured={aiConfigured}
        hasActiveScan={hasAnyActiveScan}
      />

      <main className="flex-1 overflow-y-auto px-6 py-7 lg:px-10">
        {globalError && (
          <div className="mx-auto mb-5 flex max-w-6xl items-center gap-2 rounded-xl border border-amber-300 bg-amber-50 px-4 py-2.5 text-sm text-amber-900">
            <AlertCircle className="h-4 w-4 shrink-0 text-amber-700" />
            <span>
              {globalError} — make sure PostgreSQL and the Spring Boot backend are running.
            </span>
          </div>
        )}

        {tab === 'projects' && (
          <ProjectsPage
            projects={projects}
            loading={loading}
            onCreate={handleCreateProject}
            onUpdate={handleUpdateProject}
            onDelete={handleDeleteProject}
            onStartScan={handleStartScan}
            defaultTimeout={settings?.defaultTimeoutSeconds ?? 45}
          />
        )}

        {tab === 'live' && (
          <ActiveScanPage
            scan={activeScan}
            events={liveEvents}
            onCancel={handleCancelScan}
            onViewResults={(id) => {
              setSelectedResultId(id);
              setTab('results');
            }}
            recentScans={scans}
            onSelectScan={(id) => {
              setLiveEvents([]);
              setActiveScanId(id);
            }}
          />
        )}

        {tab === 'results' && (
          <ScanResultsPage
            scans={scans}
            selectedScan={selectedDetail}
            loading={detailLoading}
            onSelectScan={(id) => setSelectedResultId(id)}
            onDeleteScan={handleDeleteScan}
            onRunAuthorizedSecurityScan={handleRunAuthorizedSecurityScan}
          />
        )}

        {tab === 'settings' && (
          <SettingsPage
            settings={settings}
            onSave={handleSaveSettings}
            onApiUrlChanged={refreshAll}
          />
        )}
      </main>

      {showByokModal && (
        <ByokOnboardingModal
          defaultModel={settings?.geminiModel || 'gemini-3.8-flash'}
          onSaveKey={handleByokSave}
          onSkip={handleByokSkip}
        />
      )}
    </div>
  );
}

export default App;
