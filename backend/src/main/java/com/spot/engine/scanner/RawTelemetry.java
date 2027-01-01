package com.spot.engine.scanner;

import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Data
@Builder
public class RawTelemetry {
    private String initialUrl;
    private String finalUrl;
    private String pageTitle;
    private NavigationMetrics navigationMetrics;
    @Builder.Default
    private List<String> crawledRoutes = new ArrayList<>();
    @Builder.Default
    private List<RawPageError> pageErrors = new ArrayList<>();
    @Builder.Default
    private List<RawConsoleEvent> consoleEvents = new ArrayList<>();
    @Builder.Default
    private List<RawNetworkFailure> networkFailures = new ArrayList<>();
    @Builder.Default
    private List<RawHttpError> httpErrors = new ArrayList<>();
    @Builder.Default
    private List<RawBrokenResource> brokenResources = new ArrayList<>();
    // Phase 2 intelligence telemetry
    @Builder.Default
    private List<RawRequestTrace> requestTraces = new ArrayList<>();
    @Builder.Default
    private List<RawDocumentHeaders> documentHeaders = new ArrayList<>();
    @Builder.Default
    private List<RawAxeViolation> axeViolations = new ArrayList<>();
    @Builder.Default
    private List<String> mixedContentUrls = new ArrayList<>();

    public record RawPageError(
            String message,
            String stack,
            String pageUrl,
            Instant timestamp
    ) {}

    public record RawConsoleEvent(
            String type,
            String text,
            String sourceUrl,
            Integer lineNumber,
            Integer columnNumber,
            String pageUrl,
            Instant timestamp
    ) {}

    public record RawNetworkFailure(
            String url,
            String method,
            String resourceType,
            String failureText,
            String pageUrl,
            Instant timestamp
    ) {}

    public record RawHttpError(
            String url,
            String method,
            int status,
            String statusText,
            String resourceType,
            String contentType,
            String responseSnippet,
            String pageUrl,
            Instant timestamp
    ) {}

    public record RawBrokenResource(
            String resourceType,
            String url,
            String reason,
            String pageUrl,
            Instant timestamp
    ) {}

    /**
     * Captured per-request edge for Dependency Graph & Performance Waterfall.
     */
    public record RawRequestTrace(
            String pageUrl,
            String targetUrl,
            String method,
            String resourceType,
            Integer status,
            Long durationMs,
            Long sizeBytes,
            boolean failed
    ) {}

    /**
     * Captured main document HTTP response headers for passive Security checks.
     */
    public record RawDocumentHeaders(
            String url,
            int status,
            Map<String, String> headers,
            List<String> setCookies
    ) {}

    /**
     * Captured axe-core accessibility violation.
     */
    public record RawAxeViolation(
            String ruleId,
            String impact,
            String help,
            String description,
            String helpUrl,
            String pageUrl,
            String targetSelector,
            String htmlSnippet,
            List<String> tags
    ) {}

    @Data
    @Builder
    public static class NavigationMetrics {
        private Long dnsLookupMs;
        private Long tcpConnectMs;
        private Long ttfbMs;
        private Long domContentLoadedMs;
        private Long loadEventMs;
        private Long totalDurationMs;
        private Long firstContentfulPaintMs;
        private Long largestContentfulPaintMs;
        private Double cumulativeLayoutShift;
        private Integer totalRequests;
        private Long transferredBytes;
    }
}
