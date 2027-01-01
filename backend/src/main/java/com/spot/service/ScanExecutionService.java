package com.spot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spot.dto.ScanDtos;
import com.spot.engine.accessibility.AccessibilityIntelligenceEngine;
import com.spot.engine.ai.AiProvider;
import com.spot.engine.ai.AiRcaRequest;
import com.spot.engine.ai.AiRcaResult;
import com.spot.engine.correlation.FailureCorrelationEngine;
import com.spot.engine.dependency.DependencyMapperEngine;
import com.spot.engine.diagnostics.DiagnosticsEngine;
import com.spot.engine.performance.PerformanceIntelligenceEngine;
import com.spot.engine.scanner.PlaywrightScannerEngine;
import com.spot.engine.scanner.RawTelemetry;
import com.spot.engine.scoring.HealthScoreResult;
import com.spot.engine.scoring.HealthScoringEngine;
import com.spot.engine.security.SecurityIntelligenceEngine;
import com.spot.model.*;
import com.spot.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Orchestrates the asynchronous end-to-end Libream Spot Phase 2 pipeline:
 *   Playwright Multi-Route Crawl + axe-core
 *     -> Diagnostics & Fingerprinting
 *     -> Failure Correlation
 *     -> Health Scoring
 *     -> Dependency Graph Mapper
 *     -> Performance Intelligence (Core Web Vitals + Waterfall)
 *     -> Passive Security Intelligence (Headers, Cookies, Mixed Content)
 *     -> Accessibility Intelligence (axe-core violations)
 *     -> Gemini AI RCA + Unified Executive Summary ("What to Fix First")
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScanExecutionService {

    private final ScanRepository scanRepository;
    private final FindingRepository findingRepository;
    private final IncidentRepository incidentRepository;
    private final DependencyGraphRepository dependencyGraphRepository;
    private final PerformanceReportRepository performanceReportRepository;
    private final SecurityFindingRepository securityFindingRepository;
    private final AccessibilityFindingRepository accessibilityFindingRepository;

    private final PlaywrightScannerEngine scannerEngine;
    private final DiagnosticsEngine diagnosticsEngine;
    private final FailureCorrelationEngine correlationEngine;
    private final HealthScoringEngine scoringEngine;
    private final DependencyMapperEngine dependencyMapperEngine;
    private final PerformanceIntelligenceEngine performanceEngine;
    private final SecurityIntelligenceEngine securityEngine;
    private final AccessibilityIntelligenceEngine accessibilityEngine;
    private final AiProvider aiProvider;
    private final ScanEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    private final Map<UUID, AtomicBoolean> cancellationFlags = new ConcurrentHashMap<>();

    public boolean requestCancel(UUID scanId) {
        AtomicBoolean flag = cancellationFlags.get(scanId);
        if (flag != null) {
            flag.set(true);
            emit(scanId, ScanStatus.CANCELLED, "WARN", "CANCEL", "Cancellation requested by user...", null);
            return true;
        }
        return false;
    }

    @Async("scanTaskExecutor")
    public void executeAsync(UUID scanId) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        cancellationFlags.put(scanId, cancelled);

        Scan scan = scanRepository.findById(scanId).orElse(null);
        if (scan == null) {
            cancellationFlags.remove(scanId);
            return;
        }

        Instant startedAt = Instant.now();
        try {
            updateStatus(scan, ScanStatus.INITIALIZING, startedAt, null, null);
            emit(scanId, ScanStatus.INITIALIZING, "INFO", "INITIALIZING",
                    "Starting Libream Spot scan against " + scan.getTargetUrl() + " (up to " + scan.getMaxPages() + " routes)", null);

            if (cancelled.get()) {
                throw new PlaywrightScannerEngine.ScanCancelledException("Cancelled before launch");
            }

            updateStatus(scan, ScanStatus.RUNNING, startedAt, null, null);
            RawTelemetry telemetry = scannerEngine.scan(
                    scan.getTargetUrl(),
                    scan.getTimeoutSeconds(),
                    scan.getMaxPages(),
                    cancelled,
                    (level, stage, message) -> {
                        ScanStatus current = "COLLECTING".equals(stage) ? ScanStatus.COLLECTING
                                : ("INITIALIZING".equals(stage) ? ScanStatus.INITIALIZING : ScanStatus.RUNNING);
                        if (current == ScanStatus.COLLECTING && scan.getStatus() != ScanStatus.COLLECTING) {
                            updateStatus(scan, ScanStatus.COLLECTING, startedAt, null, null);
                        }
                        emit(scanId, current, level, stage, message, null);
                    }
            );

            if (cancelled.get()) {
                throw new PlaywrightScannerEngine.ScanCancelledException("Cancelled after telemetry collection");
            }

            updateStatus(scan, ScanStatus.ANALYZING, startedAt, null, null);
            emit(scanId, ScanStatus.ANALYZING, "INFO", "ANALYZING",
                    "Normalizing telemetry and building SHA-256 fingerprints...", null);

            // Phase 1 core pipeline
            List<Finding> findings = diagnosticsEngine.process(scan, telemetry);
            findings = findingRepository.saveAll(findings);

            List<Incident> incidents = correlationEngine.correlate(scan, findings);
            incidents = incidentRepository.saveAll(incidents);
            findingRepository.saveAll(findings);

            HealthScoreResult scoreResult = scoringEngine.calculate(findings, telemetry.getNavigationMetrics());

            // Phase 2 intelligence engines
            emit(scanId, ScanStatus.ANALYZING, "INFO", "INTELLIGENCE",
                    "Building dependency graph, Core Web Vitals report, passive security checks, and axe-core accessibility report...", null);

            DependencyGraph depGraph = dependencyMapperEngine.build(scan, telemetry, findings);
            dependencyGraphRepository.save(depGraph);

            PerformanceReport perfReport = performanceEngine.analyze(scan, telemetry);
            performanceReportRepository.save(perfReport);

            SecurityIntelligenceEngine.SecurityAnalysisResult secResult =
                    securityEngine.analyze(scan, telemetry, scan.isAuthorizedSecurityScan());
            securityFindingRepository.saveAll(secResult.findings());

            AccessibilityIntelligenceEngine.AccessibilityAnalysisResult a11yResult =
                    accessibilityEngine.analyze(scan, telemetry);
            accessibilityFindingRepository.saveAll(a11yResult.findings());

            // Gemini AI RCA for top correlated incidents
            boolean aiConfigured = aiProvider.isConfigured();
            int aiSucceeded = 0;
            String aiModelUsed = aiConfigured ? aiProvider.getProviderName() : "deterministic-fallback";

            if (!incidents.isEmpty()) {
                if (aiConfigured) {
                    emit(scanId, ScanStatus.ANALYZING, "INFO", "AI_RCA",
                            "Asking Gemini for simple-English Root Cause Analysis on " + Math.min(incidents.size(), 5) + " incident(s)...", null);
                } else {
                    emit(scanId, ScanStatus.ANALYZING, "WARN", "AI_RCA",
                            "No Gemini API key configured — using deterministic correlation.", null);
                }

                int limit = Math.min(incidents.size(), 5);
                for (int i = 0; i < limit; i++) {
                    if (cancelled.get()) {
                        throw new PlaywrightScannerEngine.ScanCancelledException("Cancelled during AI analysis");
                    }
                    Incident inc = incidents.get(i);
                    AiRcaResult rca = aiProvider.analyzeIncident(buildAiRequest(scan.getTargetUrl(), inc));

                    inc.setRootCause(rca.rootCause());
                    inc.setConfidenceScore(rca.confidenceScore());
                    inc.setUncertaintyNotes(rca.uncertaintyNotes());
                    inc.setEvidenceSummary(rca.evidenceSummary());
                    inc.setImpactAnalysis(rca.impactAnalysis());
                    inc.setRecommendationsJson(objectMapper.writeValueAsString(rca.recommendations()));
                    inc.setAiGenerated(rca.aiGenerated());
                    inc.setAiModel(rca.modelUsed());
                    if (rca.aiGenerated()) {
                        aiSucceeded++;
                        aiModelUsed = rca.modelUsed();
                    }
                }
                incidentRepository.saveAll(incidents);
            }

            // Unified Executive Summary ("What to Fix First") across all 4 categories
            AiProvider.UnifiedSummaryRequest summaryReq = new AiProvider.UnifiedSummaryRequest(
                    scan.getTargetUrl(),
                    Math.max(1, telemetry.getCrawledRoutes().size()),
                    scoreResult.totalScore(),
                    perfReport.getOverallScore() != null ? perfReport.getOverallScore() : 100,
                    secResult.score(),
                    secResult.grade(),
                    a11yResult.score(),
                    findings.stream().map(Finding::getTitle).limit(4).toList(),
                    parseStringList(perfReport.getRecommendationsJson(), 4),
                    secResult.findings().stream().filter(sf -> !sf.isPassed()).map(SecurityFinding::getTitle).limit(4).toList(),
                    a11yResult.findings().stream().map(AccessibilityFinding::getTitle).limit(4).toList()
            );
            AiProvider.ExecutiveSummaryResult execSummary = aiProvider.buildExecutiveSummary(summaryReq);
            if (execSummary.aiGenerated()) {
                aiSucceeded++;
                aiModelUsed = execSummary.modelUsed();
            }

            Instant completedAt = Instant.now();
            scan.setFinalUrl(telemetry.getFinalUrl());
            scan.setPageTitle(telemetry.getPageTitle());
            scan.setPagesCrawled(Math.max(1, telemetry.getCrawledRoutes().size()));
            scan.setHealthScore(scoreResult.totalScore());
            scan.setPerformanceScore(perfReport.getOverallScore());
            scan.setSecurityScore(secResult.score());
            scan.setSecurityGrade(secResult.grade());
            scan.setAccessibilityScore(a11yResult.score());
            scan.setScoreBreakdownJson(objectMapper.writeValueAsString(scoreResult));
            scan.setNavigationMetricsJson(objectMapper.writeValueAsString(telemetry.getNavigationMetrics()));
            scan.setExecutiveSummaryJson(objectMapper.writeValueAsString(execSummary));
            scan.setTotalFindings(findings.size());
            scan.setTotalIncidents(incidents.size());
            scan.setTotalSecurityFindings((int) secResult.findings().stream().filter(s -> !s.isPassed()).count());
            scan.setTotalAccessibilityFindings(a11yResult.findings().size());
            scan.setAiAnalysisAvailable(aiSucceeded > 0);
            scan.setAiProviderUsed(aiModelUsed);
            scan.setAiSummaryNote(aiConfigured
                    ? (aiSucceeded > 0 ? "AI analysis completed across incidents and executive summary." : "AI provider returned fallback — check Test Key in Settings.")
                    : "AI skipped — add your free Gemini API key in Settings.");
            scan.setStatus(ScanStatus.COMPLETED);
            scan.setStartedAt(startedAt);
            scan.setCompletedAt(completedAt);
            scan.setDurationMs(Duration.between(startedAt, completedAt).toMillis());
            scanRepository.save(scan);

            emit(scanId, ScanStatus.COMPLETED, "INFO", "COMPLETED",
                    String.format("Scan finished in %dms — %d route(s) | Reliability %d | Speed %d | Security %s (%d) | A11y %d.",
                            scan.getDurationMs(), scan.getPagesCrawled(), scoreResult.totalScore(),
                            perfReport.getOverallScore(), secResult.grade(), secResult.score(), a11yResult.score()),
                    scoreResult.totalScore());

        } catch (PlaywrightScannerEngine.ScanCancelledException e) {
            finalizeFailure(scan, ScanStatus.CANCELLED, startedAt, "Scan cancelled by user", "WARN");
        } catch (PlaywrightScannerEngine.ScanTimeoutException e) {
            finalizeFailure(scan, ScanStatus.TIMEOUT, startedAt, e.getMessage(), "ERROR");
        } catch (Exception e) {
            log.error("Scan {} failed: {}", scanId, e.getMessage(), e);
            finalizeFailure(scan, ScanStatus.FAILED, startedAt, e.getMessage(), "ERROR");
        } finally {
            cancellationFlags.remove(scanId);
            eventPublisher.complete(scanId);
        }
    }

    private List<String> parseStringList(String json, int limit) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<?> list = objectMapper.readValue(json, List.class);
            return list.stream().map(String::valueOf).limit(limit).toList();
        } catch (Exception e) {
            return List.of();
        }
    }

    private void finalizeFailure(Scan scan, ScanStatus status, Instant startedAt, String errorMsg, String level) {
        Instant completedAt = Instant.now();
        scan.setStatus(status);
        scan.setErrorMessage(errorMsg != null && errorMsg.length() > 2000 ? errorMsg.substring(0, 2000) : errorMsg);
        scan.setStartedAt(startedAt);
        scan.setCompletedAt(completedAt);
        scan.setDurationMs(Duration.between(startedAt, completedAt).toMillis());
        scanRepository.save(scan);
        emit(scan.getId(), status, level, status.name(), errorMsg != null ? errorMsg : status.name(), null);
    }

    private void updateStatus(Scan scan, ScanStatus status, Instant startedAt, Instant completedAt, String error) {
        scan.setStatus(status);
        if (startedAt != null && scan.getStartedAt() == null) scan.setStartedAt(startedAt);
        if (completedAt != null) scan.setCompletedAt(completedAt);
        if (error != null) scan.setErrorMessage(error);
        scanRepository.save(scan);
    }

    private AiRcaRequest buildAiRequest(String targetUrl, Incident inc) {
        List<AiRcaRequest.FindingSummary> summaries = inc.getFindings().stream()
                .map(f -> new AiRcaRequest.FindingSummary(
                        f.getCategory().name(), f.getSeverity().name(), f.getTitle(),
                        f.getEndpoint(), f.getHttpStatus(), f.getOccurrenceCount(), f.getEvidence()
                ))
                .toList();
        return new AiRcaRequest(
                targetUrl, inc.getTitle(), inc.getCorrelationReason(),
                inc.getPrimaryRoute(), inc.getPrimaryEndpoint(), inc.getSeverity().name(), summaries
        );
    }

    private void emit(UUID scanId, ScanStatus status, String level, String stage, String message, Integer healthScore) {
        eventPublisher.publish(new ScanDtos.ScanEventDto(
                scanId, status.name(), level, stage, message, Instant.now(), healthScore
        ));
    }
}
