export type ScanStatus =
  | 'QUEUED'
  | 'INITIALIZING'
  | 'RUNNING'
  | 'COLLECTING'
  | 'ANALYZING'
  | 'COMPLETED'
  | 'FAILED'
  | 'TIMEOUT'
  | 'CANCELLED';

export type Severity = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'LOW' | 'INFO';

export type FindingCategory =
  | 'RUNTIME_ERROR'
  | 'CONSOLE_ERROR'
  | 'CONSOLE_WARNING'
  | 'NETWORK_FAILURE'
  | 'API_ERROR'
  | 'BROKEN_RESOURCE'
  | 'PERFORMANCE';

export interface BackendHealth {
  status: string;
  service: string;
  timestamp: string;
  aiConfigured: boolean;
  aiModel: string;
}

export interface Project {
  id: string;
  name: string;
  targetUrl: string;
  description: string | null;
  allowLocalUrl: boolean;
  scanCount: number;
  lastHealthScore: number | null;
  lastScanStatus: ScanStatus | null;
  lastScanAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ProjectPayload {
  name: string;
  targetUrl: string;
  description?: string;
  allowLocalUrl: boolean;
}

export interface ScanSummary {
  id: string;
  projectId: string;
  projectName: string;
  targetUrl: string;
  status: ScanStatus;
  timeoutSeconds: number;
  ssrfGuardApplied: boolean;
  healthScore: number | null;
  performanceScore: number | null;
  securityScore: number | null;
  securityGrade: string | null;
  accessibilityScore: number | null;
  pagesCrawled: number;
  totalFindings: number;
  totalIncidents: number;
  aiAnalysisAvailable: boolean;
  aiProviderUsed: string | null;
  errorMessage: string | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
  durationMs: number | null;
}

export interface Deduction {
  reason: string;
  points: number;
  severity: string;
  occurrences: number;
}

export interface CategoryBreakdown {
  name: string;
  maxPoints: number;
  score: number;
  deductedPoints: number;
  deductions: Deduction[];
}

export interface HealthScoreResult {
  totalScore: number;
  grade: string;
  categories: CategoryBreakdown[];
}

export interface NavigationMetrics {
  dnsLookupMs: number | null;
  tcpConnectMs: number | null;
  ttfbMs: number | null;
  domContentLoadedMs: number | null;
  loadEventMs: number | null;
  totalDurationMs: number | null;
  firstContentfulPaintMs: number | null;
  largestContentfulPaintMs: number | null;
  cumulativeLayoutShift: number | null;
  totalRequests: number | null;
  transferredBytes: number | null;
}

export interface PriorityAction {
  rank: number;
  category: string;
  severity: string;
  title: string;
  reason: string;
  fixStep: string;
}

export interface ExecutiveSummaryResult {
  headline: string;
  plainSummary: string;
  actions: PriorityAction[];
  aiGenerated: boolean;
  modelUsed: string;
}

export interface GraphNodeData {
  id: string;
  label: string;
  kind: 'PAGE' | 'API' | 'RESOURCE' | 'ERROR';
  status: 'HEALTHY' | 'SLOW' | 'FAILED';
  detail: string;
  latencyMs: number | null;
  httpStatus: number | null;
  logs: string[];
}

export interface GraphEdgeData {
  id: string;
  source: string;
  target: string;
  relation: 'CALLS' | 'LOADS' | 'TRIGGERS';
  animated: boolean;
  status: 'HEALTHY' | 'SLOW' | 'FAILED';
}

export interface DependencyGraphDto {
  nodes: GraphNodeData[];
  edges: GraphEdgeData[];
  pageCount: number;
  apiCount: number;
  resourceCount: number;
  errorNodeCount: number;
  edgeCount: number;
}

export interface RequestTiming {
  label: string;
  url: string;
  resourceType: string;
  durationMs: number;
  sizeBytes: number;
  status: number | null;
  failed: boolean;
}

export interface Bottleneck {
  severity: string;
  title: string;
  detail: string;
  fix: string;
}

export interface PerformanceReportDto {
  overallScore: number | null;
  loadSpeedScore: number | null;
  apiLatencyScore: number | null;
  coreWebVitalsScore: number | null;
  lcpMs: number | null;
  cls: number | null;
  fcpMs: number | null;
  ttfbMs: number | null;
  domContentLoadedMs: number | null;
  loadEventMs: number | null;
  avgApiLatencyMs: number | null;
  transferredBytes: number | null;
  totalRequests: number | null;
  slowestRequests: RequestTiming[];
  bottlenecks: Bottleneck[];
  recommendations: string[];
}

export interface SecurityFindingDto {
  id: string;
  checkType: string;
  headerName: string | null;
  severity: Severity;
  passed: boolean;
  title: string;
  description: string;
  remediation: string;
  endpoint: string | null;
  evidence: string | null;
}

export interface AccessibilityFindingDto {
  id: string;
  ruleId: string;
  impact: string;
  category: string;
  title: string;
  description: string;
  helpUrl: string | null;
  pageUrl: string | null;
  targetSelector: string | null;
  htmlSnippet: string | null;
  fixSuggestion: string | null;
}

export interface Recommendation {
  priority: number;
  title: string;
  action: string;
  effort: 'LOW' | 'MEDIUM' | 'HIGH' | string;
}

export interface Incident {
  id: string;
  title: string;
  severity: Severity;
  primaryRoute: string | null;
  primaryEndpoint: string | null;
  correlationReason: string | null;
  findingIds: string[];
  findingCount: number;
  rootCause: string | null;
  confidenceScore: number | null;
  uncertaintyNotes: string | null;
  evidenceSummary: string | null;
  impactAnalysis: string | null;
  recommendations: Recommendation[];
  aiGenerated: boolean;
  aiModel: string | null;
  createdAt: string;
}

export interface Finding {
  id: string;
  incidentId: string | null;
  category: FindingCategory;
  severity: Severity;
  title: string;
  description: string;
  url: string | null;
  endpoint: string | null;
  evidence: string | null;
  fingerprint: string;
  occurrenceCount: number;
  httpStatus: number | null;
  resourceType: string | null;
  timestamp: string;
}

export interface ScanDetail {
  id: string;
  projectId: string;
  projectName: string;
  targetUrl: string;
  finalUrl: string | null;
  pageTitle: string | null;
  status: ScanStatus;
  timeoutSeconds: number;
  ssrfGuardApplied: boolean;
  maxPages: number;
  pagesCrawled: number;
  authorizedSecurityScan: boolean;
  healthScore: number | null;
  performanceScore: number | null;
  securityScore: number | null;
  securityGrade: string | null;
  accessibilityScore: number | null;
  scoreBreakdown: HealthScoreResult | null;
  navigationMetrics: NavigationMetrics | null;
  executiveSummary: ExecutiveSummaryResult | null;
  dependencyGraph: DependencyGraphDto | null;
  performanceReport: PerformanceReportDto | null;
  securityFindings: SecurityFindingDto[];
  accessibilityFindings: AccessibilityFindingDto[];
  totalFindings: number;
  totalIncidents: number;
  aiAnalysisAvailable: boolean;
  aiProviderUsed: string | null;
  aiSummaryNote: string | null;
  errorMessage: string | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
  durationMs: number | null;
  incidents: Incident[];
  findings: Finding[];
}

export interface ScanEvent {
  scanId: string;
  status: ScanStatus;
  level: 'INFO' | 'WARN' | 'ERROR' | string;
  stage: string;
  message: string;
  timestamp: string;
  healthScore: number | null;
}

export interface SettingsResponse {
  geminiApiKeyConfigured: boolean;
  geminiApiKeyMasked: string;
  geminiModel: string;
  defaultTimeoutSeconds: number;
  ssrfProtectionEnabled: boolean;
  allowLocalDevUrls: boolean;
  securityDevBypass: boolean;
}

export interface UpdateSettingsPayload {
  geminiApiKey?: string;
  clearGeminiApiKey?: boolean;
  geminiModel?: string;
  defaultTimeoutSeconds?: number;
  ssrfProtectionEnabled?: boolean;
  allowLocalDevUrls?: boolean;
}

export interface TestGeminiKeyResponse {
  valid: boolean;
  quotaExceeded: boolean;
  model: string;
  message: string;
}

export interface AuthResponse {
  token: string;
  tokenType: string;
  expiresInMs: number;
  user: {
    id: string;
    userCode?: string;
    email: string;
    displayName: string;
    role: string;
    localDefault: boolean;
  };
}
