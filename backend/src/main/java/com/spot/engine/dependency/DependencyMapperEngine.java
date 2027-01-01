package com.spot.engine.dependency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spot.engine.scanner.RawTelemetry;
import com.spot.model.DependencyGraph;
import com.spot.model.Finding;
import com.spot.model.Scan;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.*;

/**
 * Builds a Nodes & Edges dependency graph mapping how Pages call API endpoints,
 * load static Resources, and trigger runtime/network Errors.
 */
@Component
@RequiredArgsConstructor
public class DependencyMapperEngine {

    private final ObjectMapper objectMapper;

    public record GraphNode(
            String id,
            String label,
            String kind,      // PAGE | API | RESOURCE | ERROR
            String status,    // HEALTHY | SLOW | FAILED
            String detail,
            Long latencyMs,
            Integer httpStatus,
            List<String> logs
    ) {}

    public record GraphEdge(
            String id,
            String source,
            String target,
            String relation,  // CALLS | LOADS | TRIGGERS
            boolean animated,
            String status     // HEALTHY | SLOW | FAILED
    ) {}

    public DependencyGraph build(Scan scan, RawTelemetry telemetry, List<Finding> findings) throws Exception {
        Map<String, GraphNode> nodes = new LinkedHashMap<>();
        Map<String, GraphEdge> edges = new LinkedHashMap<>();

        int pageCount = 0;
        int apiCount = 0;
        int resourceCount = 0;
        int errorCount = 0;

        // 1. Seed crawled page nodes
        Set<String> routes = new LinkedHashSet<>(telemetry.getCrawledRoutes());
        if (routes.isEmpty() && telemetry.getFinalUrl() != null) {
            routes.add(telemetry.getFinalUrl());
        }
        for (String pageUrl : routes) {
            String path = routePath(pageUrl);
            String id = "page:" + path;
            if (!nodes.containsKey(id)) {
                nodes.put(id, new GraphNode(
                        id, path, "PAGE", "HEALTHY",
                        "Scanned route: " + pageUrl, null, 200, new ArrayList<>()
                ));
                pageCount++;
            }
        }

        // 2. Build API and Resource nodes & edges from Playwright request traces
        for (RawTelemetry.RawRequestTrace trace : telemetry.getRequestTraces()) {
            String pagePath = routePath(trace.pageUrl());
            String pageId = "page:" + pagePath;
            if (!nodes.containsKey(pageId)) {
                nodes.put(pageId, new GraphNode(pageId, pagePath, "PAGE", "HEALTHY", trace.pageUrl(), null, 200, new ArrayList<>()));
                pageCount++;
            }

            if ("document".equalsIgnoreCase(trace.resourceType()) && routePath(trace.targetUrl()).equals(pagePath)) {
                continue;
            }

            boolean isApi = "fetch".equalsIgnoreCase(trace.resourceType())
                    || "xhr".equalsIgnoreCase(trace.resourceType())
                    || (trace.targetUrl() != null && trace.targetUrl().contains("/api/"));
            String kind = isApi ? "API" : "RESOURCE";
            String label = shortEndpoint(trace.targetUrl());
            String nodeId = kind.toLowerCase(Locale.ROOT) + ":" + label;

            boolean failed = trace.failed() || (trace.status() != null && trace.status() >= 400);
            boolean slow = !failed && trace.durationMs() != null && trace.durationMs() > (isApi ? 800 : 1800);
            String status = failed ? "FAILED" : (slow ? "SLOW" : "HEALTHY");

            GraphNode existing = nodes.get(nodeId);
            if (existing == null) {
                List<String> logs = new ArrayList<>();
                logs.add(String.format("%s %s -> %s (%s ms)",
                        trace.method(), trace.targetUrl(),
                        trace.status() != null ? "HTTP " + trace.status() : "FAILED",
                        trace.durationMs() != null ? trace.durationMs() : "?"));
                nodes.put(nodeId, new GraphNode(
                        nodeId,
                        truncate(label, 42),
                        kind,
                        status,
                        trace.targetUrl(),
                        trace.durationMs(),
                        trace.status(),
                        logs
                ));
                if (isApi) apiCount++;
                else resourceCount++;
            } else {
                String upgraded = worstStatus(existing.status(), status);
                Long maxLat = maxLong(existing.latencyMs(), trace.durationMs());
                Integer worstHttp = (trace.status() != null && (existing.httpStatus() == null || trace.status() > existing.httpStatus()))
                        ? trace.status() : existing.httpStatus();
                if (existing.logs().size() < 6) {
                    existing.logs().add(String.format("%s %s -> %s (%s ms)",
                            trace.method(), trace.targetUrl(),
                            trace.status() != null ? "HTTP " + trace.status() : "FAILED",
                            trace.durationMs() != null ? trace.durationMs() : "?"));
                }
                nodes.put(nodeId, new GraphNode(
                        existing.id(), existing.label(), existing.kind(), upgraded,
                        existing.detail(), maxLat, worstHttp, existing.logs()
                ));
            }

            String edgeId = pageId + "->" + nodeId;
            if (!edges.containsKey(edgeId) && edges.size() < 80) {
                edges.put(edgeId, new GraphEdge(
                        edgeId, pageId, nodeId,
                        isApi ? "CALLS" : "LOADS",
                        failed,
                        status
                ));
            }

            // Cap graph nodes so React Flow stays super readable & snappy
            if (nodes.size() >= 40) break;
        }

        // 3. Overlay normalized Findings as Error nodes and propagate status to owning Page
        int maxErrNodes = 12;
        int addedErr = 0;
        for (Finding f : findings) {
            String pagePath = routePath(f.getUrl());
            String pageId = "page:" + pagePath;
            GraphNode pageNode = nodes.get(pageId);
            if (pageNode != null) {
                String upgraded = worstStatus(pageNode.status(),
                        (f.getSeverity() == com.spot.model.Severity.CRITICAL || f.getSeverity() == com.spot.model.Severity.HIGH)
                                ? "FAILED" : "SLOW");
                if (pageNode.logs().size() < 8) {
                    pageNode.logs().add("[" + f.getSeverity() + "] " + f.getTitle());
                }
                nodes.put(pageId, new GraphNode(
                        pageNode.id(), pageNode.label(), pageNode.kind(), upgraded,
                        pageNode.detail(), pageNode.latencyMs(), pageNode.httpStatus(), pageNode.logs()
                ));
            }

            if (addedErr < maxErrNodes && (f.getCategory() == com.spot.model.FindingCategory.RUNTIME_ERROR
                    || f.getCategory() == com.spot.model.FindingCategory.API_ERROR
                    || f.getCategory() == com.spot.model.FindingCategory.NETWORK_FAILURE
                    || f.getCategory() == com.spot.model.FindingCategory.BROKEN_RESOURCE)) {
                String errId = "err:" + f.getFingerprint().substring(0, 8);
                if (!nodes.containsKey(errId)) {
                    List<String> logs = new ArrayList<>();
                    logs.add(f.getDescription());
                    if (f.getEvidence() != null && !f.getEvidence().isBlank()) {
                        logs.add(truncate(f.getEvidence(), 400));
                    }
                    nodes.put(errId, new GraphNode(
                            errId, truncate(f.getTitle(), 38), "ERROR", "FAILED",
                            f.getEndpoint() != null ? f.getEndpoint() : f.getUrl(),
                            null, f.getHttpStatus(), logs
                    ));
                    errorCount++;
                    addedErr++;

                    // Link from matching API/Resource node if present, else from Page
                    String sourceId = findMatchingSource(nodes, f.getEndpoint(), pageId);
                    if (sourceId != null) {
                        String edgeId = sourceId + "->" + errId;
                        edges.put(edgeId, new GraphEdge(edgeId, sourceId, errId, "TRIGGERS", true, "FAILED"));
                    }
                }
            }
        }

        return DependencyGraph.builder()
                .scan(scan)
                .nodesJson(objectMapper.writeValueAsString(nodes.values()))
                .edgesJson(objectMapper.writeValueAsString(edges.values()))
                .pageCount(pageCount)
                .apiCount(apiCount)
                .resourceCount(resourceCount)
                .errorNodeCount(errorCount)
                .edgeCount(edges.size())
                .build();
    }

    private String findMatchingSource(Map<String, GraphNode> nodes, String endpoint, String fallbackPageId) {
        if (endpoint != null && !endpoint.isBlank()) {
            for (String key : nodes.keySet()) {
                if ((key.startsWith("api:") || key.startsWith("resource:"))
                        && key.toLowerCase(Locale.ROOT).contains(endpoint.toLowerCase(Locale.ROOT))) {
                    return key;
                }
            }
        }
        return nodes.containsKey(fallbackPageId) ? fallbackPageId : null;
    }

    private String routePath(String url) {
        if (url == null || url.isBlank()) return "/";
        try {
            String path = URI.create(url).getPath();
            return (path == null || path.isBlank()) ? "/" : path;
        } catch (Exception e) {
            return "/";
        }
    }

    private String shortEndpoint(String url) {
        if (url == null || url.isBlank()) return "/";
        try {
            URI u = URI.create(url);
            String path = (u.getPath() == null || u.getPath().isBlank()) ? "/" : u.getPath();
            return path.length() > 48 ? "..." + path.substring(path.length() - 45) : path;
        } catch (Exception e) {
            return truncate(url, 48);
        }
    }

    private String worstStatus(String a, String b) {
        if ("FAILED".equals(a) || "FAILED".equals(b)) return "FAILED";
        if ("SLOW".equals(a) || "SLOW".equals(b)) return "SLOW";
        return "HEALTHY";
    }

    private Long maxLong(Long a, Long b) {
        if (a == null) return b;
        if (b == null) return a;
        return Math.max(a, b);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
