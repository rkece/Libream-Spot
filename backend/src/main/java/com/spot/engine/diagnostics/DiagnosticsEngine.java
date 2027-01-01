package com.spot.engine.diagnostics;

import com.spot.engine.scanner.RawTelemetry;
import com.spot.model.Finding;
import com.spot.model.FindingCategory;
import com.spot.model.Scan;
import com.spot.model.Severity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Instant;
import java.util.*;

/**
 * Normalizes raw Playwright telemetry into structured, deduplicated Finding entities.
 */
@Component
@RequiredArgsConstructor
public class DiagnosticsEngine {

    private final ErrorFingerprinter fingerprinter;

    public List<Finding> process(Scan scan, RawTelemetry telemetry) {
        Map<String, Finding> deduplicated = new LinkedHashMap<>();

        // 1. JavaScript uncaught page errors
        for (RawTelemetry.RawPageError err : telemetry.getPageErrors()) {
            String message = firstLine(err.message());
            String source = extractSourceHint(err.stack(), err.pageUrl());
            upsert(deduplicated, Finding.builder()
                    .scan(scan)
                    .category(FindingCategory.RUNTIME_ERROR)
                    .severity(Severity.CRITICAL)
                    .title(truncate("Uncaught Runtime Error: " + message, 250))
                    .description("An uncaught JavaScript exception interrupted page execution: " + truncate(message, 400))
                    .url(truncate(err.pageUrl(), 1020))
                    .endpoint(truncate(source, 508))
                    .evidence(truncate(err.stack(), 4000))
                    .fingerprint(fingerprinter.fingerprint(FindingCategory.RUNTIME_ERROR, source, message))
                    .occurrenceCount(1)
                    .timestamp(err.timestamp() != null ? err.timestamp() : Instant.now())
                    .build());
        }

        // 2. Console errors & warnings
        for (RawTelemetry.RawConsoleEvent evt : telemetry.getConsoleEvents()) {
            boolean isError = "error".equalsIgnoreCase(evt.type());
            FindingCategory category = isError ? FindingCategory.CONSOLE_ERROR : FindingCategory.CONSOLE_WARNING;
            Severity severity = isError ? Severity.HIGH : Severity.LOW;
            String source = (evt.sourceUrl() != null && !evt.sourceUrl().isBlank()) ? evt.sourceUrl() : evt.pageUrl();
            String evidence = String.format("level=%s%nsource=%s%s%nmessage=%s",
                    evt.type(),
                    source == null ? "unknown" : source,
                    evt.lineNumber() != null ? (":" + evt.lineNumber() + (evt.columnNumber() != null ? ":" + evt.columnNumber() : "")) : "",
                    evt.text());
            upsert(deduplicated, Finding.builder()
                    .scan(scan)
                    .category(category)
                    .severity(severity)
                    .title(truncate((isError ? "Console Error: " : "Console Warning: ") + firstLine(evt.text()), 250))
                    .description(truncate(evt.text(), 500))
                    .url(truncate(evt.pageUrl(), 1020))
                    .endpoint(truncate(extractPath(source), 508))
                    .evidence(truncate(evidence, 4000))
                    .fingerprint(fingerprinter.fingerprint(category, source, evt.text()))
                    .occurrenceCount(1)
                    .timestamp(evt.timestamp() != null ? evt.timestamp() : Instant.now())
                    .build());
        }

        // 3. HTTP 4xx / 5xx responses
        for (RawTelemetry.RawHttpError err : telemetry.getHttpErrors()) {
            int status = err.status();
            Severity severity = status >= 500 ? Severity.CRITICAL
                    : (status == 401 || status == 403 || status == 429 ? Severity.HIGH : Severity.MEDIUM);
            String path = extractPath(err.url());
            String evidence = String.format("method=%s%nstatus=%d %s%nurl=%s%nresourceType=%s%ncontentType=%s%nbodySnippet=%s",
                    err.method(), status, err.statusText(), err.url(),
                    err.resourceType(), err.contentType(), err.responseSnippet());
            upsert(deduplicated, Finding.builder()
                    .scan(scan)
                    .category(FindingCategory.API_ERROR)
                    .severity(severity)
                    .title(truncate("HTTP " + status + " " + err.method() + " " + path, 250))
                    .description("Server returned HTTP " + status + " (" + err.statusText() + ") for " + err.method() + " " + path)
                    .url(truncate(err.pageUrl(), 1020))
                    .endpoint(truncate(path, 508))
                    .httpStatus(status)
                    .resourceType(truncate(err.resourceType(), 32))
                    .evidence(truncate(evidence, 4000))
                    .fingerprint(fingerprinter.fingerprint(FindingCategory.API_ERROR, err.method() + " " + path, "http_" + status))
                    .occurrenceCount(1)
                    .timestamp(err.timestamp() != null ? err.timestamp() : Instant.now())
                    .build());
        }

        // 4. Network request failures
        for (RawTelemetry.RawNetworkFailure fail : telemetry.getNetworkFailures()) {
            String path = extractPath(fail.url());
            boolean isAborted = fail.failureText() != null && fail.failureText().toLowerCase(Locale.ROOT).contains("err_aborted");
            Severity severity = isAborted ? Severity.MEDIUM : Severity.HIGH;
            String evidence = String.format("method=%s%nurl=%s%nresourceType=%s%nfailure=%s",
                    fail.method(), fail.url(), fail.resourceType(), fail.failureText());
            upsert(deduplicated, Finding.builder()
                    .scan(scan)
                    .category(FindingCategory.NETWORK_FAILURE)
                    .severity(severity)
                    .title(truncate("Network Failure: " + fail.method() + " " + path, 250))
                    .description("Request failed before receiving a valid HTTP response: " + fail.failureText())
                    .url(truncate(fail.pageUrl(), 1020))
                    .endpoint(truncate(path, 508))
                    .resourceType(truncate(fail.resourceType(), 32))
                    .evidence(truncate(evidence, 4000))
                    .fingerprint(fingerprinter.fingerprint(FindingCategory.NETWORK_FAILURE, fail.method() + " " + path, fail.failureText()))
                    .occurrenceCount(1)
                    .timestamp(fail.timestamp() != null ? fail.timestamp() : Instant.now())
                    .build());
        }

        // 5. Broken resources (images, scripts, stylesheets, fonts)
        for (RawTelemetry.RawBrokenResource res : telemetry.getBrokenResources()) {
            String path = extractPath(res.url());
            Severity severity = ("script".equalsIgnoreCase(res.resourceType()) || "stylesheet".equalsIgnoreCase(res.resourceType()))
                    ? Severity.HIGH : Severity.MEDIUM;
            String evidence = String.format("resourceType=%s%nurl=%s%nreason=%s",
                    res.resourceType(), res.url(), res.reason());
            upsert(deduplicated, Finding.builder()
                    .scan(scan)
                    .category(FindingCategory.BROKEN_RESOURCE)
                    .severity(severity)
                    .title(truncate("Broken " + res.resourceType() + ": " + path, 250))
                    .description("Static resource (" + res.resourceType() + ") failed to load or render: " + res.reason())
                    .url(truncate(res.pageUrl(), 1020))
                    .endpoint(truncate(path, 508))
                    .resourceType(truncate(res.resourceType(), 32))
                    .evidence(truncate(evidence, 4000))
                    .fingerprint(fingerprinter.fingerprint(FindingCategory.BROKEN_RESOURCE, res.resourceType() + ":" + path, res.reason()))
                    .occurrenceCount(1)
                    .timestamp(res.timestamp() != null ? res.timestamp() : Instant.now())
                    .build());
        }

        // 6. Performance thresholds from real Navigation Timing metrics
        RawTelemetry.NavigationMetrics m = telemetry.getNavigationMetrics();
        if (m != null) {
            if (m.getTtfbMs() != null && m.getTtfbMs() > 1500) {
                Severity sev = m.getTtfbMs() > 3000 ? Severity.HIGH : Severity.MEDIUM;
                upsert(deduplicated, buildPerfFinding(scan, telemetry.getFinalUrl(),
                        "Slow TTFB (" + m.getTtfbMs() + " ms)",
                        "Time to First Byte exceeded healthy thresholds (>1500 ms).",
                        "ttfb_ms=" + m.getTtfbMs(), sev, "ttfb"));
            }
            if (m.getLoadEventMs() != null && m.getLoadEventMs() > 4000) {
                Severity sev = m.getLoadEventMs() > 8000 ? Severity.HIGH : Severity.MEDIUM;
                upsert(deduplicated, buildPerfFinding(scan, telemetry.getFinalUrl(),
                        "Slow Page Load (" + m.getLoadEventMs() + " ms)",
                        "Full page loadEventEnd exceeded 4000 ms.",
                        "load_event_ms=" + m.getLoadEventMs() + "\ndom_content_loaded_ms=" + m.getDomContentLoadedMs(),
                        sev, "load_event"));
            }
            if (m.getFirstContentfulPaintMs() != null && m.getFirstContentfulPaintMs() > 2500) {
                Severity sev = m.getFirstContentfulPaintMs() > 4500 ? Severity.HIGH : Severity.MEDIUM;
                upsert(deduplicated, buildPerfFinding(scan, telemetry.getFinalUrl(),
                        "Slow First Contentful Paint (" + m.getFirstContentfulPaintMs() + " ms)",
                        "First Contentful Paint exceeded 2500 ms.",
                        "fcp_ms=" + m.getFirstContentfulPaintMs(), sev, "fcp"));
            }
        }

        return new ArrayList<>(deduplicated.values());
    }

    private Finding buildPerfFinding(Scan scan, String url, String title, String desc, String evidence, Severity sev, String metric) {
        return Finding.builder()
                .scan(scan)
                .category(FindingCategory.PERFORMANCE)
                .severity(sev)
                .title(title)
                .description(desc)
                .url(truncate(url, 1020))
                .endpoint(extractPath(url))
                .evidence(evidence)
                .fingerprint(fingerprinter.fingerprint(FindingCategory.PERFORMANCE, extractPath(url), metric))
                .occurrenceCount(1)
                .timestamp(Instant.now())
                .build();
    }

    private void upsert(Map<String, Finding> map, Finding candidate) {
        Finding existing = map.get(candidate.getFingerprint());
        if (existing == null) {
            map.put(candidate.getFingerprint(), candidate);
        } else {
            existing.setOccurrenceCount(existing.getOccurrenceCount() + 1);
            if (candidate.getSeverity().getWeight() > existing.getSeverity().getWeight()) {
                existing.setSeverity(candidate.getSeverity());
            }
        }
    }

    private String extractPath(String url) {
        if (url == null || url.isBlank()) return "/";
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            return (path == null || path.isBlank()) ? "/" : path;
        } catch (Exception e) {
            return truncate(url, 120);
        }
    }

    private String extractSourceHint(String stack, String fallbackUrl) {
        if (stack != null) {
            for (String line : stack.split("\\r?\\n")) {
                if (line.contains("http://") || line.contains("https://")) {
                    int idx = line.indexOf("http");
                    String sub = line.substring(idx).split("\\s|\\)")[0];
                    return extractPath(sub.replaceAll(":\\d+:\\d+$", ""));
                }
            }
        }
        return extractPath(fallbackUrl);
    }

    private String firstLine(String s) {
        if (s == null || s.isBlank()) return "Unknown error";
        return s.split("\\r?\\n")[0].trim();
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
