package com.spot.engine.performance;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spot.engine.scanner.RawTelemetry;
import com.spot.model.PerformanceReport;
import com.spot.model.Scan;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.*;

/**
 * Analyzes Navigation Timing, Core Web Vitals (LCP, CLS, FCP, TTFB), and per-request
 * traces to produce scores, slowest-request waterfall data, and plain-English fix tips.
 */
@Component
@RequiredArgsConstructor
public class PerformanceIntelligenceEngine {

    private final ObjectMapper objectMapper;

    public record RequestTiming(
            String label,
            String url,
            String resourceType,
            long durationMs,
            long sizeBytes,
            Integer status,
            boolean failed
    ) {}

    public record Bottleneck(
            String severity,
            String title,
            String detail,
            String fix
    ) {}

    public PerformanceReport analyze(Scan scan, RawTelemetry telemetry) throws Exception {
        RawTelemetry.NavigationMetrics m = telemetry.getNavigationMetrics();
        long ttfb = safeLong(m != null ? m.getTtfbMs() : null);
        long fcp = safeLong(m != null ? m.getFirstContentfulPaintMs() : null);
        long lcp = safeLong(m != null ? m.getLargestContentfulPaintMs() : null);
        long dcl = safeLong(m != null ? m.getDomContentLoadedMs() : null);
        long load = safeLong(m != null ? m.getLoadEventMs() : null);
        double cls = m != null && m.getCumulativeLayoutShift() != null ? round3(m.getCumulativeLayoutShift()) : 0.0;
        long bytes = safeLong(m != null ? m.getTransferredBytes() : null);
        int reqCount = m != null && m.getTotalRequests() != null ? m.getTotalRequests() : telemetry.getRequestTraces().size();

        if (lcp == 0 && fcp > 0) {
            lcp = fcp;
        }

        // Slowest requests waterfall (top 12)
        List<RequestTiming> slowest = telemetry.getRequestTraces().stream()
                .filter(t -> t.durationMs() != null && t.durationMs() > 0)
                .sorted(Comparator.comparingLong((RawTelemetry.RawRequestTrace t) -> safeLong(t.durationMs())).reversed())
                .limit(12)
                .map(t -> new RequestTiming(
                        shortLabel(t.targetUrl()),
                        t.targetUrl(),
                        t.resourceType(),
                        safeLong(t.durationMs()),
                        safeLong(t.sizeBytes()),
                        t.status(),
                        t.failed()
                ))
                .toList();

        // API latency average
        List<Long> apiDurations = telemetry.getRequestTraces().stream()
                .filter(t -> "fetch".equalsIgnoreCase(t.resourceType())
                        || "xhr".equalsIgnoreCase(t.resourceType())
                        || (t.targetUrl() != null && t.targetUrl().contains("/api/")))
                .map(RawTelemetry.RawRequestTrace::durationMs)
                .filter(d -> d != null && d > 0)
                .toList();
        long avgApiLatency = apiDurations.isEmpty() ? 0 : Math.round(apiDurations.stream().mapToLong(Long::longValue).average().orElse(0));

        // Sub-scores (0-100)
        int loadSpeedScore = computeLoadSpeedScore(load, dcl, ttfb);
        int apiLatencyScore = computeApiLatencyScore(avgApiLatency, apiDurations);
        int cwvScore = computeCoreWebVitalsScore(lcp, fcp, cls);
        int overall = Math.round((loadSpeedScore * 0.4f) + (apiLatencyScore * 0.25f) + (cwvScore * 0.35f));

        List<Bottleneck> bottlenecks = new ArrayList<>();
        List<String> recommendations = new ArrayList<>();

        if (ttfb > 800) {
            bottlenecks.add(new Bottleneck(
                    ttfb > 1800 ? "HIGH" : "MEDIUM",
                    "Slow server response (TTFB " + ttfb + " ms)",
                    "The server took too long to send the first byte of HTML.",
                    "Add server-side caching, optimize slow DB queries, or serve pages behind a CDN."
            ));
            recommendations.add("Reduce TTFB (" + ttfb + " ms) below 800 ms using caching or faster API queries.");
        }
        if (lcp > 2500) {
            bottlenecks.add(new Bottleneck(
                    lcp > 4000 ? "HIGH" : "MEDIUM",
                    "Slow Largest Contentful Paint (LCP " + lcp + " ms)",
                    "The main content took longer than 2.5 seconds to appear on screen.",
                    "Preload the hero image/video, compress large media files, and defer non-critical JavaScript."
            ));
            recommendations.add("Improve LCP (" + lcp + " ms) below 2.5 s by compressing hero media and deferring heavy JS.");
        }
        if (cls > 0.1) {
            bottlenecks.add(new Bottleneck(
                    cls > 0.25 ? "HIGH" : "MEDIUM",
                    "Visible layout shift (CLS " + cls + ")",
                    "Elements jump around while the page loads.",
                    "Set fixed width/height or aspect-ratio on images, videos, and ad/banner containers."
            ));
            recommendations.add("Fix CLS (" + cls + ") by reserving space for images and async content.");
        }
        if (load > 4000) {
            bottlenecks.add(new Bottleneck(
                    load > 8000 ? "HIGH" : "MEDIUM",
                    "Slow full page load (" + load + " ms)",
                    "Assets and scripts took " + load + " ms to finish loading.",
                    "Lazy-load below-the-fold media, code-split JS bundles, and remove failed/retried asset requests."
            ));
        }
        for (RequestTiming rt : slowest.stream().limit(3).toList()) {
            if (rt.durationMs() > 1000) {
                bottlenecks.add(new Bottleneck(
                        rt.durationMs() > 2500 ? "HIGH" : "MEDIUM",
                        "Slow " + rt.resourceType() + ": " + rt.label() + " (" + rt.durationMs() + " ms)",
                        "This request blocked or delayed page completion.",
                        "Inspect caching headers, payload size (" + formatBytes(rt.sizeBytes()) + "), or optimize the endpoint."
                ));
            }
        }
        if (bytes > 3_000_000) {
            recommendations.add("Total transferred weight is " + formatBytes(bytes) + ". Compress images/videos and enable gzip or Brotli.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("Page speed looks healthy. Keep monitoring LCP, CLS, and slow API endpoints after each release.");
        }

        return PerformanceReport.builder()
                .scan(scan)
                .overallScore(clamp(overall))
                .loadSpeedScore(clamp(loadSpeedScore))
                .apiLatencyScore(clamp(apiLatencyScore))
                .coreWebVitalsScore(clamp(cwvScore))
                .lcpMs(lcp)
                .cls(cls)
                .fcpMs(fcp)
                .ttfbMs(ttfb)
                .domContentLoadedMs(dcl)
                .loadEventMs(load)
                .avgApiLatencyMs(avgApiLatency)
                .transferredBytes(bytes)
                .totalRequests(reqCount)
                .slowestRequestsJson(objectMapper.writeValueAsString(slowest))
                .bottlenecksJson(objectMapper.writeValueAsString(bottlenecks))
                .recommendationsJson(objectMapper.writeValueAsString(recommendations))
                .build();
    }

    private int computeLoadSpeedScore(long loadMs, long dclMs, long ttfbMs) {
        int score = 100;
        if (loadMs > 2000) score -= Math.min(45, (int) ((loadMs - 2000) / 180));
        if (dclMs > 1500) score -= Math.min(25, (int) ((dclMs - 1500) / 200));
        if (ttfbMs > 600) score -= Math.min(25, (int) ((ttfbMs - 600) / 100));
        return clamp(score);
    }

    private int computeApiLatencyScore(long avgMs, List<Long> all) {
        if (all.isEmpty()) return 100;
        int score = 100;
        if (avgMs > 300) score -= Math.min(60, (int) ((avgMs - 300) / 40));
        long slowCount = all.stream().filter(d -> d > 1200).count();
        score -= (int) Math.min(30, slowCount * 8);
        return clamp(score);
    }

    private int computeCoreWebVitalsScore(long lcpMs, long fcpMs, double cls) {
        int score = 100;
        if (lcpMs > 2500) score -= Math.min(45, (int) ((lcpMs - 2500) / 120));
        if (fcpMs > 1800) score -= Math.min(25, (int) ((fcpMs - 1800) / 180));
        if (cls > 0.1) score -= Math.min(30, (int) ((cls - 0.1) * 120));
        return clamp(score);
    }

    private int clamp(int v) { return Math.max(0, Math.min(100, v)); }
    private long safeLong(Long v) { return v == null ? 0L : Math.max(0L, v); }
    private double round3(double d) { return Math.round(d * 1000.0) / 1000.0; }

    private String shortLabel(String url) {
        if (url == null || url.isBlank()) return "/";
        try {
            String p = URI.create(url).getPath();
            if (p == null || p.isBlank()) p = url;
            return p.length() > 44 ? "..." + p.substring(p.length() - 41) : p;
        } catch (Exception e) {
            return url.length() > 44 ? url.substring(0, 41) + "..." : url;
        }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return (bytes / 1024) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
