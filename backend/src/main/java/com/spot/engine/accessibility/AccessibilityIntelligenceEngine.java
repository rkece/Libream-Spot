package com.spot.engine.accessibility;

import com.spot.engine.scanner.RawTelemetry;
import com.spot.model.AccessibilityFinding;
import com.spot.model.Scan;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Normalizes real axe-core Playwright Java violations into structured AccessibilityFinding
 * entities and computes a deterministic 0-100 accessibility score.
 */
@Component
public class AccessibilityIntelligenceEngine {

    public record AccessibilityAnalysisResult(
            int score,
            List<AccessibilityFinding> findings
    ) {}

    public AccessibilityAnalysisResult analyze(Scan scan, RawTelemetry telemetry) {
        List<AccessibilityFinding> findings = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int deductions = 0;

        for (RawTelemetry.RawAxeViolation v : telemetry.getAxeViolations()) {
            String key = v.ruleId() + "|" + safe(v.targetSelector());
            if (!seen.add(key)) continue;

            String impact = normalizeImpact(v.impact());
            String category = mapCategory(v.ruleId(), v.tags());
            String fix = buildFixSuggestion(v.ruleId(), v.help());

            findings.add(AccessibilityFinding.builder()
                    .scan(scan)
                    .ruleId(truncate(v.ruleId(), 100))
                    .impact(impact)
                    .category(category)
                    .title(truncate(v.help(), 250))
                    .description(safe(v.description()))
                    .helpUrl(truncate(v.helpUrl(), 1020))
                    .pageUrl(truncate(v.pageUrl(), 1020))
                    .targetSelector(truncate(v.targetSelector(), 1000))
                    .htmlSnippet(truncate(v.htmlSnippet(), 1000))
                    .fixSuggestion(fix)
                    .build());

            deductions += switch (impact) {
                case "critical" -> 12;
                case "serious" -> 8;
                case "moderate" -> 4;
                default -> 2;
            };
        }

        // Order critical -> serious -> moderate -> minor
        Map<String, Integer> order = Map.of("critical", 0, "serious", 1, "moderate", 2, "minor", 3);
        findings.sort(Comparator.comparingInt(f -> order.getOrDefault(f.getImpact(), 4)));

        int score = Math.max(0, Math.min(100, 100 - Math.min(100, deductions)));
        return new AccessibilityAnalysisResult(score, findings);
    }

    private String normalizeImpact(String impact) {
        if (impact == null || impact.isBlank()) return "moderate";
        return impact.toLowerCase(Locale.ROOT);
    }

    private String mapCategory(String ruleId, List<String> tags) {
        String id = safe(ruleId).toLowerCase(Locale.ROOT);
        if (id.contains("contrast")) return "Contrast";
        if (id.contains("aria")) return "ARIA";
        if (id.contains("label") || id.contains("alt") || id.contains("name")) return "Labels";
        if (id.contains("tabindex") || id.contains("keyboard") || id.contains("focus")) return "Keyboard";
        if (tags != null && tags.stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains("aria"))) return "ARIA";
        return "Structure";
    }

    private String buildFixSuggestion(String ruleId, String help) {
        String id = safe(ruleId).toLowerCase(Locale.ROOT);
        if (id.contains("image-alt")) return "Add a clear alt attribute describing the image (or alt=\"\" if decorative).";
        if (id.contains("color-contrast")) return "Increase text/background contrast ratio to at least 4.5:1 (3:1 for large text).";
        if (id.contains("button-name")) return "Add visible button text or an aria-label attribute so screen readers know what it does.";
        if (id.contains("link-name")) return "Add descriptive text or aria-label inside the <a> link tag.";
        if (id.contains("html-has-lang")) return "Add lang=\"en\" (or your page language) to the <html> tag.";
        if (id.contains("document-title")) return "Add a meaningful <title> tag inside <head>.";
        if (id.contains("label")) return "Connect every <input> to a <label for=\"...\"> or add an aria-label.";
        return "Update the highlighted HTML element to resolve: " + safe(help) + ".";
    }

    private String safe(String s) { return s == null ? "" : s; }
    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
