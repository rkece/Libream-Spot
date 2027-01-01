package com.spot.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spot.config.SpotProperties;
import com.spot.dto.ScanDtos;
import com.spot.engine.ai.AiProvider;
import com.spot.engine.ai.AiRcaResult;
import com.spot.engine.dependency.DependencyMapperEngine;
import com.spot.engine.performance.PerformanceIntelligenceEngine;
import com.spot.engine.scanner.RawTelemetry;
import com.spot.engine.scoring.HealthScoreResult;
import com.spot.exception.ResourceNotFoundException;
import com.spot.model.*;
import com.spot.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ScanService {

    private final ScanRepository scanRepository;
    private final FindingRepository findingRepository;
    private final IncidentRepository incidentRepository;
    private final DependencyGraphRepository dependencyGraphRepository;
    private final PerformanceReportRepository performanceReportRepository;
    private final SecurityFindingRepository securityFindingRepository;
    private final AccessibilityFindingRepository accessibilityFindingRepository;
    private final ProjectService projectService;
    private final UrlSafetyGuard urlSafetyGuard;
    private final SettingsService settingsService;
    private final ScanExecutionService executionService;
    private final ScanEventPublisher eventPublisher;
    private final SpotProperties spotProperties;
    private final ObjectMapper objectMapper;

    public ScanDtos.ScanSummaryResponse startScan(ScanDtos.StartScanRequest req) {
        Project project = projectService.findOrThrow(req.projectId());
        boolean enforceSsrf = req.enforceSsrfGuard() != null
                ? req.enforceSsrfGuard()
                : settingsService.isSsrfProtectionEnabled();
        String validatedUrl = urlSafetyGuard
                .validateAndResolve(project.getTargetUrl(), project.isAllowLocalUrl(), enforceSsrf)
                .toString();

        int timeout = req.timeoutSeconds() != null
                ? Math.min(req.timeoutSeconds(), spotProperties.getScan().getMaxTimeoutSeconds())
                : settingsService.resolveDefaultTimeoutSeconds();
        int maxPages = req.maxPages() != null ? Math.max(1, Math.min(10, req.maxPages())) : 5;
        boolean authorizedDeep = Boolean.TRUE.equals(req.authorizedSecurityScan());

        Scan scan = Scan.builder()
                .project(project)
                .targetUrl(validatedUrl)
                .status(ScanStatus.QUEUED)
                .timeoutSeconds(timeout)
                .ssrfGuardApplied(enforceSsrf)
                .maxPages(maxPages)
                .authorizedSecurityScan(authorizedDeep)
                .build();

        scan = scanRepository.save(scan);

        eventPublisher.publish(new ScanDtos.ScanEventDto(
                scan.getId(),
                ScanStatus.QUEUED.name(),
                "INFO",
                "QUEUED",
                "Scan queued for " + validatedUrl + " (timeout: " + timeout + "s, max routes: " + maxPages + ")",
                Instant.now(),
                null
        ));

        executionService.executeAsync(scan.getId());
        return toSummary(scan);
    }

    @Transactional(readOnly = true)
    public List<ScanDtos.ScanSummaryResponse> listAll(UUID projectId) {
        List<Scan> scans = projectId != null
                ? scanRepository.findByProjectIdOrderByCreatedAtDesc(projectId)
                : scanRepository.findAllByOrderByCreatedAtDesc();
        return scans.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public ScanDtos.ScanDetailResponse getDetail(UUID scanId) {
        Scan scan = findOrThrow(scanId);
        List<Finding> findings = findingRepository.findByScanIdOrderByTimestampAsc(scanId);
        List<Incident> incidents = incidentRepository.findByScanIdOrderBySeverityDescCreatedAtAsc(scanId);

        List<ScanDtos.FindingDto> findingDtos = findings.stream().map(this::toFindingDto).toList();
        List<ScanDtos.IncidentDto> incidentDtos = incidents.stream().map(inc -> toIncidentDto(inc, findings)).toList();

        ScanDtos.DependencyGraphDto depGraphDto = dependencyGraphRepository.findByScanId(scanId)
                .map(this::toDependencyGraphDto).orElse(null);

        ScanDtos.PerformanceReportDto perfDto = performanceReportRepository.findByScanId(scanId)
                .map(this::toPerformanceReportDto).orElse(null);

        List<ScanDtos.SecurityFindingDto> secDtos = securityFindingRepository
                .findByScanIdOrderByPassedAscSeverityDesc(scanId).stream()
                .map(s -> new ScanDtos.SecurityFindingDto(
                        s.getId(), s.getCheckType(), s.getHeaderName(), s.getSeverity().name(),
                        s.isPassed(), s.getTitle(), s.getDescription(), s.getRemediation(),
                        s.getEndpoint(), s.getEvidence()
                )).toList();

        List<ScanDtos.AccessibilityFindingDto> a11yDtos = accessibilityFindingRepository
                .findByScanIdOrderByImpactAscRuleIdAsc(scanId).stream()
                .map(a -> new ScanDtos.AccessibilityFindingDto(
                        a.getId(), a.getRuleId(), a.getImpact(), a.getCategory(),
                        a.getTitle(), a.getDescription(), a.getHelpUrl(), a.getPageUrl(),
                        a.getTargetSelector(), a.getHtmlSnippet(), a.getFixSuggestion()
                )).toList();

        return new ScanDtos.ScanDetailResponse(
                scan.getId(),
                scan.getProject().getId(),
                scan.getProject().getName(),
                scan.getTargetUrl(),
                scan.getFinalUrl(),
                scan.getPageTitle(),
                scan.getStatus().name(),
                scan.getTimeoutSeconds(),
                scan.isSsrfGuardApplied(),
                scan.getMaxPages(),
                scan.getPagesCrawled(),
                scan.isAuthorizedSecurityScan(),
                scan.getHealthScore(),
                scan.getPerformanceScore(),
                scan.getSecurityScore(),
                scan.getSecurityGrade(),
                scan.getAccessibilityScore(),
                parseJson(scan.getScoreBreakdownJson(), HealthScoreResult.class),
                parseJson(scan.getNavigationMetricsJson(), RawTelemetry.NavigationMetrics.class),
                parseJson(scan.getExecutiveSummaryJson(), AiProvider.ExecutiveSummaryResult.class),
                depGraphDto,
                perfDto,
                secDtos,
                a11yDtos,
                scan.getTotalFindings(),
                scan.getTotalIncidents(),
                scan.isAiAnalysisAvailable(),
                scan.getAiProviderUsed(),
                scan.getAiSummaryNote(),
                scan.getErrorMessage(),
                scan.getCreatedAt(),
                scan.getStartedAt(),
                scan.getCompletedAt(),
                scan.getDurationMs(),
                incidentDtos,
                findingDtos
        );
    }

    @Transactional
    public ScanDtos.ScanSummaryResponse cancelScan(UUID scanId) {
        Scan scan = findOrThrow(scanId);
        if (scan.getStatus().isTerminal()) return toSummary(scan);
        boolean signaled = executionService.requestCancel(scanId);
        if (!signaled) {
            scan.setStatus(ScanStatus.CANCELLED);
            scan.setCompletedAt(Instant.now());
            scan.setErrorMessage("Scan cancelled before execution started");
            scan = scanRepository.save(scan);
        }
        return toSummary(scan);
    }

    @Transactional
    public void deleteScan(UUID scanId) {
        Scan scan = findOrThrow(scanId);
        // Clean Phase 2 tables linked by scan_id
        dependencyGraphRepository.deleteByScanId(scanId);
        performanceReportRepository.deleteByScanId(scanId);
        securityFindingRepository.deleteByScanId(scanId);
        accessibilityFindingRepository.deleteByScanId(scanId);
        scanRepository.delete(scan);
    }

    private Scan findOrThrow(UUID id) {
        return scanRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Scan not found: " + id));
    }

    private ScanDtos.ScanSummaryResponse toSummary(Scan s) {
        return new ScanDtos.ScanSummaryResponse(
                s.getId(), s.getProject().getId(), s.getProject().getName(), s.getTargetUrl(),
                s.getStatus().name(), s.getTimeoutSeconds(), s.isSsrfGuardApplied(),
                s.getHealthScore(), s.getPerformanceScore(), s.getSecurityScore(), s.getSecurityGrade(),
                s.getAccessibilityScore(), s.getPagesCrawled(),
                s.getTotalFindings(), s.getTotalIncidents(),
                s.isAiAnalysisAvailable(), s.getAiProviderUsed(), s.getErrorMessage(),
                s.getCreatedAt(), s.getStartedAt(), s.getCompletedAt(), s.getDurationMs()
        );
    }

    private ScanDtos.DependencyGraphDto toDependencyGraphDto(DependencyGraph g) {
        List<DependencyMapperEngine.GraphNode> nodes = parseList(g.getNodesJson(), new TypeReference<>() {});
        List<DependencyMapperEngine.GraphEdge> edges = parseList(g.getEdgesJson(), new TypeReference<>() {});
        return new ScanDtos.DependencyGraphDto(
                nodes, edges, g.getPageCount(), g.getApiCount(), g.getResourceCount(), g.getErrorNodeCount(), g.getEdgeCount()
        );
    }

    private ScanDtos.PerformanceReportDto toPerformanceReportDto(PerformanceReport p) {
        return new ScanDtos.PerformanceReportDto(
                p.getOverallScore(), p.getLoadSpeedScore(), p.getApiLatencyScore(), p.getCoreWebVitalsScore(),
                p.getLcpMs(), p.getCls(), p.getFcpMs(), p.getTtfbMs(), p.getDomContentLoadedMs(),
                p.getLoadEventMs(), p.getAvgApiLatencyMs(), p.getTransferredBytes(), p.getTotalRequests(),
                parseList(p.getSlowestRequestsJson(), new TypeReference<>() {}),
                parseList(p.getBottlenecksJson(), new TypeReference<>() {}),
                parseList(p.getRecommendationsJson(), new TypeReference<>() {})
        );
    }

    private ScanDtos.FindingDto toFindingDto(Finding f) {
        return new ScanDtos.FindingDto(
                f.getId(), f.getIncident() != null ? f.getIncident().getId() : null,
                f.getCategory().name(), f.getSeverity().name(), f.getTitle(), f.getDescription(),
                f.getUrl(), f.getEndpoint(), f.getEvidence(), f.getFingerprint(),
                f.getOccurrenceCount(), f.getHttpStatus(), f.getResourceType(), f.getTimestamp()
        );
    }

    private ScanDtos.IncidentDto toIncidentDto(Incident inc, List<Finding> allFindings) {
        List<UUID> linkedIds = allFindings.stream()
                .filter(f -> f.getIncident() != null && f.getIncident().getId().equals(inc.getId()))
                .map(Finding::getId).toList();
        List<AiRcaResult.Recommendation> recs = parseList(inc.getRecommendationsJson(), new TypeReference<>() {});
        return new ScanDtos.IncidentDto(
                inc.getId(), inc.getTitle(), inc.getSeverity().name(), inc.getPrimaryRoute(),
                inc.getPrimaryEndpoint(), inc.getCorrelationReason(), linkedIds, linkedIds.size(),
                inc.getRootCause(), inc.getConfidenceScore(), inc.getUncertaintyNotes(),
                inc.getEvidenceSummary(), inc.getImpactAnalysis(), recs,
                inc.isAiGenerated(), inc.getAiModel(), inc.getCreatedAt()
        );
    }

    private <T> T parseJson(String json, Class<T> type) {
        if (json == null || json.isBlank()) return null;
        try { return objectMapper.readValue(json, type); } catch (Exception e) { return null; }
    }

    private <T> List<T> parseList(String json, TypeReference<List<T>> typeRef) {
        if (json == null || json.isBlank()) return List.of();
        try { return objectMapper.readValue(json, typeRef); } catch (Exception e) { return List.of(); }
    }
}
