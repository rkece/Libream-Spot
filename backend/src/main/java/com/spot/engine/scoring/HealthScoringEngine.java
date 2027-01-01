package com.spot.engine.scoring;

import com.spot.engine.scanner.RawTelemetry;
import com.spot.model.Finding;
import com.spot.model.Severity;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Deterministic 0-100 Health Scoring Engine across four weighted categories:
 *   - Runtime Stability  (30 pts)
 *   - API Reliability    (30 pts)
 *   - Resource Integrity (20 pts)
 *   - Performance        (20 pts)
 */
@Component
public class HealthScoringEngine {

    private static final int MAX_RUNTIME = 30;
    private static final int MAX_API = 30;
    private static final int MAX_RESOURCE = 20;
    private static final int MAX_PERFORMANCE = 20;

    public HealthScoreResult calculate(List<Finding> findings, RawTelemetry.NavigationMetrics metrics) {
        List<HealthScoreResult.Deduction> runtimeDed = new ArrayList<>();
        List<HealthScoreResult.Deduction> apiDed = new ArrayList<>();
        List<HealthScoreResult.Deduction> resourceDed = new ArrayList<>();
        List<HealthScoreResult.Deduction> perfDed = new ArrayList<>();

        int runtimeLoss = 0;
        int apiLoss = 0;
        int resourceLoss = 0;
        int perfLoss = 0;

        for (Finding f : findings) {
            int multiplier = Math.min(3, Math.max(1, f.getOccurrenceCount()));
            switch (f.getCategory()) {
                case RUNTIME_ERROR -> {
                    int pts = Math.min(18, 12 + (multiplier - 1) * 3);
                    runtimeLoss += pts;
                    runtimeDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
                case CONSOLE_ERROR -> {
                    int pts = Math.min(10, 5 + (multiplier - 1) * 2);
                    runtimeLoss += pts;
                    runtimeDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
                case CONSOLE_WARNING -> {
                    int pts = 1;
                    runtimeLoss += pts;
                    runtimeDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
                case API_ERROR -> {
                    int base = (f.getHttpStatus() != null && f.getHttpStatus() >= 500) ? 12
                            : (f.getSeverity() == Severity.HIGH ? 7 : 4);
                    int pts = Math.min(16, base + (multiplier - 1) * 2);
                    apiLoss += pts;
                    apiDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
                case NETWORK_FAILURE -> {
                    int pts = Math.min(12, (f.getSeverity() == Severity.HIGH ? 8 : 4) + (multiplier - 1) * 2);
                    apiLoss += pts;
                    apiDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
                case BROKEN_RESOURCE -> {
                    int base = ("script".equalsIgnoreCase(f.getResourceType()) || "stylesheet".equalsIgnoreCase(f.getResourceType())) ? 7 : 3;
                    int pts = Math.min(10, base + (multiplier - 1));
                    resourceLoss += pts;
                    resourceDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
                case PERFORMANCE -> {
                    int pts = f.getSeverity() == Severity.HIGH ? 8 : 4;
                    perfLoss += pts;
                    perfDed.add(new HealthScoreResult.Deduction(shortTitle(f.getTitle()), pts, f.getSeverity().name(), f.getOccurrenceCount()));
                }
            }
        }

        // Additional minor penalty if metrics were completely missing on a page that loaded slowly
        if (metrics != null && metrics.getTotalRequests() != null && metrics.getTotalRequests() > 120 && perfLoss == 0) {
            perfLoss += 2;
            perfDed.add(new HealthScoreResult.Deduction("High request volume (" + metrics.getTotalRequests() + " requests)", 2, "LOW", 1));
        }

        HealthScoreResult.CategoryBreakdown runtime = breakdown("Runtime Stability", MAX_RUNTIME, runtimeLoss, runtimeDed);
        HealthScoreResult.CategoryBreakdown api = breakdown("API Reliability", MAX_API, apiLoss, apiDed);
        HealthScoreResult.CategoryBreakdown resource = breakdown("Resource Integrity", MAX_RESOURCE, resourceLoss, resourceDed);
        HealthScoreResult.CategoryBreakdown perf = breakdown("Performance", MAX_PERFORMANCE, perfLoss, perfDed);

        int total = runtime.score() + api.score() + resource.score() + perf.score();
        total = Math.max(0, Math.min(100, total));

        return new HealthScoreResult(total, grade(total), List.of(runtime, api, resource, perf));
    }

    private HealthScoreResult.CategoryBreakdown breakdown(
            String name, int maxPoints, int rawLoss, List<HealthScoreResult.Deduction> deductions
    ) {
        int clampedLoss = Math.min(maxPoints, Math.max(0, rawLoss));
        return new HealthScoreResult.CategoryBreakdown(name, maxPoints, maxPoints - clampedLoss, clampedLoss, deductions);
    }

    private String grade(int score) {
        if (score >= 90) return "A";
        if (score >= 80) return "B";
        if (score >= 65) return "C";
        if (score >= 50) return "D";
        return "F";
    }

    private String shortTitle(String title) {
        if (title == null) return "Issue";
        return title.length() <= 90 ? title : title.substring(0, 87) + "...";
    }
}
