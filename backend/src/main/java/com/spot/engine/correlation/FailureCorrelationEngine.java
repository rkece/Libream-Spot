package com.spot.engine.correlation;

import com.spot.model.*;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.time.Duration;
import java.util.*;

/**
 * Deterministic failure correlation engine that groups related findings into Incident
 * chains before calling AI. Uses:
 *   1. Shared page routes
 *   2. Shared API endpoint prefixes / dependencies
 *   3. Timestamp proximity (linking upstream HTTP/network failures to downstream JS crashes)
 */
@Component
public class FailureCorrelationEngine {

    private static final long PROXIMITY_WINDOW_MS = 3_500L;

    public List<Incident> correlate(Scan scan, List<Finding> findings) {
        if (findings == null || findings.isEmpty()) {
            return List.of();
        }

        List<Finding> sorted = new ArrayList<>(findings);
        sorted.sort(Comparator.comparing(Finding::getTimestamp));

        List<List<Finding>> clusters = new ArrayList<>();
        List<String> reasons = new ArrayList<>();

        for (Finding candidate : sorted) {
            int matchedIdx = -1;
            String matchReason = null;

            for (int i = 0; i < clusters.size(); i++) {
                String reason = evaluateLink(clusters.get(i), candidate);
                if (reason != null) {
                    matchedIdx = i;
                    matchReason = reason;
                    break;
                }
            }

            if (matchedIdx >= 0) {
                clusters.get(matchedIdx).add(candidate);
                if (reasons.get(matchedIdx).isBlank()) {
                    reasons.set(matchedIdx, matchReason);
                } else if (!reasons.get(matchedIdx).contains(matchReason)) {
                    reasons.set(matchedIdx, reasons.get(matchedIdx) + "; " + matchReason);
                }
            } else {
                List<Finding> cluster = new ArrayList<>();
                cluster.add(candidate);
                clusters.add(cluster);
                reasons.add("Single-signal cluster (" + candidate.getCategory().name() + ")");
            }
        }

        List<Incident> incidents = new ArrayList<>();
        for (int i = 0; i < clusters.size(); i++) {
            List<Finding> group = clusters.get(i);
            Severity highest = group.stream()
                    .map(Finding::getSeverity)
                    .max(Comparator.comparingInt(Severity::getWeight))
                    .orElse(Severity.INFO);

            // Ignore pure low-severity single console warning noise from becoming top-level incidents
            if (group.size() == 1 && highest == Severity.LOW && group.get(0).getCategory() == FindingCategory.CONSOLE_WARNING) {
                continue;
            }

            String primaryRoute = extractRoute(group.get(0).getUrl());
            String primaryEndpoint = group.stream()
                    .filter(f -> f.getCategory() == FindingCategory.API_ERROR || f.getCategory() == FindingCategory.NETWORK_FAILURE)
                    .map(Finding::getEndpoint)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(group.get(0).getEndpoint());

            Incident incident = Incident.builder()
                    .scan(scan)
                    .title(buildIncidentTitle(group, primaryEndpoint))
                    .severity(highest)
                    .primaryRoute(primaryRoute)
                    .primaryEndpoint(primaryEndpoint)
                    .correlationReason(reasons.get(i))
                    .findings(new ArrayList<>(group))
                    .aiGenerated(false)
                    .build();

            for (Finding f : group) {
                f.setIncident(incident);
            }
            incidents.add(incident);
        }

        incidents.sort(Comparator.comparingInt((Incident inc) -> inc.getSeverity().getWeight()).reversed()
                .thenComparingInt(inc -> -inc.getFindings().size()));
        return incidents;
    }

    private String evaluateLink(List<Finding> cluster, Finding candidate) {
        String candidateRoute = extractRoute(candidate.getUrl());
        String candidatePrefix = endpointPrefix(candidate.getEndpoint());

        for (Finding existing : cluster) {
            // Same API endpoint or prefix
            if (candidate.getEndpoint() != null && existing.getEndpoint() != null) {
                if (candidate.getEndpoint().equalsIgnoreCase(existing.getEndpoint())) {
                    return "Shared endpoint " + candidate.getEndpoint();
                }
                if (isApiCategory(candidate.getCategory()) && isApiCategory(existing.getCategory())) {
                    String existingPrefix = endpointPrefix(existing.getEndpoint());
                    if (!candidatePrefix.equals("/") && candidatePrefix.equals(existingPrefix)) {
                        return "Shared API prefix " + candidatePrefix;
                    }
                }
            }

            // Upstream API/Network failure followed closely by downstream Runtime/Console crash on the same route
            long deltaMs = Math.abs(Duration.between(existing.getTimestamp(), candidate.getTimestamp()).toMillis());
            boolean sameRoute = candidateRoute.equals(extractRoute(existing.getUrl()));
            if (sameRoute && deltaMs <= PROXIMITY_WINDOW_MS) {
                if (isCauseCandidate(existing.getCategory()) && isEffectCandidate(candidate.getCategory())) {
                    return "API/network failure preceded JS/console error within " + deltaMs + "ms on route " + candidateRoute;
                }
                if (isEffectCandidate(existing.getCategory()) && isCauseCandidate(candidate.getCategory())) {
                    return "JS/console error correlated with API/network failure within " + deltaMs + "ms on route " + candidateRoute;
                }
                if (existing.getCategory() == candidate.getCategory()
                        && existing.getCategory() == FindingCategory.BROKEN_RESOURCE) {
                    return "Multiple broken static resources on route " + candidateRoute;
                }
                if (existing.getCategory() == candidate.getCategory()
                        && existing.getCategory() == FindingCategory.PERFORMANCE) {
                    return "Co-occurring performance bottlenecks on route " + candidateRoute;
                }
            }
        }
        return null;
    }

    private boolean isApiCategory(FindingCategory c) {
        return c == FindingCategory.API_ERROR || c == FindingCategory.NETWORK_FAILURE;
    }

    private boolean isCauseCandidate(FindingCategory c) {
        return c == FindingCategory.API_ERROR || c == FindingCategory.NETWORK_FAILURE || c == FindingCategory.BROKEN_RESOURCE;
    }

    private boolean isEffectCandidate(FindingCategory c) {
        return c == FindingCategory.RUNTIME_ERROR || c == FindingCategory.CONSOLE_ERROR;
    }

    private String buildIncidentTitle(List<Finding> group, String primaryEndpoint) {
        if (group.size() == 1) {
            return truncate(group.get(0).getTitle(), 250);
        }
        boolean hasApi = group.stream().anyMatch(f -> f.getCategory() == FindingCategory.API_ERROR || f.getCategory() == FindingCategory.NETWORK_FAILURE);
        boolean hasRuntime = group.stream().anyMatch(f -> f.getCategory() == FindingCategory.RUNTIME_ERROR || f.getCategory() == FindingCategory.CONSOLE_ERROR);
        boolean hasResources = group.stream().allMatch(f -> f.getCategory() == FindingCategory.BROKEN_RESOURCE);
        boolean hasPerf = group.stream().allMatch(f -> f.getCategory() == FindingCategory.PERFORMANCE);

        if (hasApi && hasRuntime) {
            return truncate("Failure Chain: " + (primaryEndpoint != null ? primaryEndpoint : "API") + " -> Runtime/Console Error (" + group.size() + " findings)", 250);
        }
        if (hasResources) {
            return "Broken Static Resources Cluster (" + group.size() + " resources)";
        }
        if (hasPerf) {
            return "Page Load Performance Degradation (" + group.size() + " metrics)";
        }
        return truncate("Correlated Incident at " + (primaryEndpoint != null ? primaryEndpoint : "page") + " (" + group.size() + " findings)", 250);
    }

    private String extractRoute(String url) {
        if (url == null || url.isBlank()) return "/";
        try {
            URI uri = URI.create(url);
            String path = uri.getPath();
            return (path == null || path.isBlank()) ? "/" : path;
        } catch (Exception e) {
            return "/";
        }
    }

    private String endpointPrefix(String endpoint) {
        if (endpoint == null || endpoint.isBlank()) return "/";
        String[] parts = endpoint.split("/");
        List<String> meaningful = new ArrayList<>();
        for (String p : parts) {
            if (!p.isBlank()) meaningful.add(p);
            if (meaningful.size() == 2) break;
        }
        return meaningful.isEmpty() ? "/" : "/" + String.join("/", meaningful);
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
}
