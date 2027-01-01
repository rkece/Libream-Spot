package com.spot.dto;

import com.spot.engine.ai.AiProvider;
import com.spot.engine.ai.AiRcaResult;
import com.spot.engine.dependency.DependencyMapperEngine;
import com.spot.engine.performance.PerformanceIntelligenceEngine;
import com.spot.engine.scanner.RawTelemetry;
import com.spot.engine.scoring.HealthScoreResult;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ScanDtos {
    private ScanDtos() {}

    public record StartScanRequest(
            @NotNull UUID projectId,
            @Min(10) @Max(180) Integer timeoutSeconds,
            Boolean enforceSsrfGuard,
            @Min(1) @Max(10) Integer maxPages,
            Boolean authorizedSecurityScan
    ) {}

    public record ScanSummaryResponse(
            UUID id,
            UUID projectId,
            String projectName,
            String targetUrl,
            String status,
            int timeoutSeconds,
            boolean ssrfGuardApplied,
            Integer healthScore,
            Integer performanceScore,
            Integer securityScore,
            String securityGrade,
            Integer accessibilityScore,
            int pagesCrawled,
            int totalFindings,
            int totalIncidents,
            boolean aiAnalysisAvailable,
            String aiProviderUsed,
            String errorMessage,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt,
            Long durationMs
    ) {}

    public record ScanDetailResponse(
            UUID id,
            UUID projectId,
            String projectName,
            String targetUrl,
            String finalUrl,
            String pageTitle,
            String status,
            int timeoutSeconds,
            boolean ssrfGuardApplied,
            int maxPages,
            int pagesCrawled,
            boolean authorizedSecurityScan,
            Integer healthScore,
            Integer performanceScore,
            Integer securityScore,
            String securityGrade,
            Integer accessibilityScore,
            HealthScoreResult scoreBreakdown,
            RawTelemetry.NavigationMetrics navigationMetrics,
            AiProvider.ExecutiveSummaryResult executiveSummary,
            DependencyGraphDto dependencyGraph,
            PerformanceReportDto performanceReport,
            List<SecurityFindingDto> securityFindings,
            List<AccessibilityFindingDto> accessibilityFindings,
            int totalFindings,
            int totalIncidents,
            boolean aiAnalysisAvailable,
            String aiProviderUsed,
            String aiSummaryNote,
            String errorMessage,
            Instant createdAt,
            Instant startedAt,
            Instant completedAt,
            Long durationMs,
            List<IncidentDto> incidents,
            List<FindingDto> findings
    ) {}

    public record DependencyGraphDto(
            List<DependencyMapperEngine.GraphNode> nodes,
            List<DependencyMapperEngine.GraphEdge> edges,
            int pageCount,
            int apiCount,
            int resourceCount,
            int errorNodeCount,
            int edgeCount
    ) {}

    public record PerformanceReportDto(
            Integer overallScore,
            Integer loadSpeedScore,
            Integer apiLatencyScore,
            Integer coreWebVitalsScore,
            Long lcpMs,
            Double cls,
            Long fcpMs,
            Long ttfbMs,
            Long domContentLoadedMs,
            Long loadEventMs,
            Long avgApiLatencyMs,
            Long transferredBytes,
            Integer totalRequests,
            List<PerformanceIntelligenceEngine.RequestTiming> slowestRequests,
            List<PerformanceIntelligenceEngine.Bottleneck> bottlenecks,
            List<String> recommendations
    ) {}

    public record SecurityFindingDto(
            UUID id,
            String checkType,
            String headerName,
            String severity,
            boolean passed,
            String title,
            String description,
            String remediation,
            String endpoint,
            String evidence
    ) {}

    public record AccessibilityFindingDto(
            UUID id,
            String ruleId,
            String impact,
            String category,
            String title,
            String description,
            String helpUrl,
            String pageUrl,
            String targetSelector,
            String htmlSnippet,
            String fixSuggestion
    ) {}

    public record FindingDto(
            UUID id,
            UUID incidentId,
            String category,
            String severity,
            String title,
            String description,
            String url,
            String endpoint,
            String evidence,
            String fingerprint,
            int occurrenceCount,
            Integer httpStatus,
            String resourceType,
            Instant timestamp
    ) {}

    public record IncidentDto(
            UUID id,
            String title,
            String severity,
            String primaryRoute,
            String primaryEndpoint,
            String correlationReason,
            List<UUID> findingIds,
            int findingCount,
            String rootCause,
            Double confidenceScore,
            String uncertaintyNotes,
            String evidenceSummary,
            String impactAnalysis,
            List<AiRcaResult.Recommendation> recommendations,
            boolean aiGenerated,
            String aiModel,
            Instant createdAt
    ) {}

    public record ScanEventDto(
            UUID scanId,
            String status,
            String level,
            String stage,
            String message,
            Instant timestamp,
            Integer healthScore
    ) {}
}
