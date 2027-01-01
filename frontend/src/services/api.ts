import type {
  AuthResponse,
  BackendHealth,
  Project,
  ProjectPayload,
  ScanDetail,
  ScanEvent,
  ScanSummary,
  SettingsResponse,
  TestGeminiKeyResponse,
  UpdateSettingsPayload,
} from '../types/api';

const STORAGE_API_KEY = 'spot.apiBaseUrl';
const STORAGE_TOKEN_KEY = 'spot.jwtToken';

export function getApiBaseUrl(): string {
  const saved = localStorage.getItem(STORAGE_API_KEY);
  if (saved && saved.trim()) return saved.replace(/\/+$/, '');
  return (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/+$/, '');
}

export function setApiBaseUrl(url: string): void {
  localStorage.setItem(STORAGE_API_KEY, url.trim().replace(/\/+$/, ''));
}

export function getAuthToken(): string | null {
  return localStorage.getItem(STORAGE_TOKEN_KEY);
}

export function setAuthToken(token: string | null): void {
  if (token) {
    localStorage.setItem(STORAGE_TOKEN_KEY, token);
  } else {
    localStorage.removeItem(STORAGE_TOKEN_KEY);
  }
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = getAuthToken();
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(init.headers as Record<string, string> | undefined),
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }

  const res = await fetch(`${getApiBaseUrl()}${path}`, {
    ...init,
    headers,
  });

  if (res.status === 204) {
    return undefined as unknown as T;
  }

  const text = await res.text();
  const data = text ? JSON.parse(text) : null;

  if (!res.ok) {
    const message = data?.message || data?.error || `HTTP ${res.status} error`;
    throw new Error(message);
  }

  return data as T;
}

export const api = {
  health: () => request<BackendHealth>('/health'),

  // Auth
  login: (email: string, password: string) =>
    request<AuthResponse>('/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    }),

  // Projects
  listProjects: () => request<Project[]>('/projects'),
  createProject: (payload: ProjectPayload) =>
    request<Project>('/projects', {
      method: 'POST',
      body: JSON.stringify(payload),
    }),
  updateProject: (id: string, payload: ProjectPayload) =>
    request<Project>(`/projects/${id}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
  deleteProject: (id: string) =>
    request<void>(`/projects/${id}`, {
      method: 'DELETE',
    }),

  // Scans
  listScans: (projectId?: string) =>
    request<ScanSummary[]>(projectId ? `/scans?projectId=${encodeURIComponent(projectId)}` : '/scans'),
  getScanDetail: (scanId: string) => request<ScanDetail>(`/scans/${scanId}`),
  startScan: (
    projectId: string,
    options?: {
      timeoutSeconds?: number;
      enforceSsrfGuard?: boolean;
      maxPages?: number;
      authorizedSecurityScan?: boolean;
    }
  ) =>
    request<ScanSummary>('/scans', {
      method: 'POST',
      body: JSON.stringify({
        projectId,
        timeoutSeconds: options?.timeoutSeconds,
        enforceSsrfGuard: options?.enforceSsrfGuard,
        maxPages: options?.maxPages,
        authorizedSecurityScan: options?.authorizedSecurityScan,
      }),
    }),
  cancelScan: (scanId: string) =>
    request<ScanSummary>(`/scans/${scanId}/cancel`, {
      method: 'POST',
    }),
  deleteScan: (scanId: string) =>
    request<void>(`/scans/${scanId}`, {
      method: 'DELETE',
    }),
  getScanLogs: (scanId: string) => request<ScanEvent[]>(`/scans/${scanId}/logs`),

  subscribeScanEvents: (
    scanId: string,
    onEvent: (event: ScanEvent) => void,
    onError?: () => void
  ): EventSource => {
    const url = `${getApiBaseUrl()}/scans/${scanId}/events`;
    const source = new EventSource(url);
    source.addEventListener('scan-event', (e: MessageEvent) => {
      try {
        const parsed = JSON.parse(e.data) as ScanEvent;
        onEvent(parsed);
      } catch {
        // Ignore malformed frame
      }
    });
    source.onerror = () => {
      onError?.();
    };
    return source;
  },

  // Settings
  getSettings: () => request<SettingsResponse>('/settings'),
  updateSettings: (payload: UpdateSettingsPayload) =>
    request<SettingsResponse>('/settings', {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),
  testGeminiKey: (geminiApiKey?: string, geminiModel?: string) =>
    request<TestGeminiKeyResponse>('/settings/test-gemini', {
      method: 'POST',
      body: JSON.stringify({ geminiApiKey, geminiModel }),
    }),
};
