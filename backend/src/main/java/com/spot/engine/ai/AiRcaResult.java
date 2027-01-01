package com.spot.engine.ai;

import java.util.List;

public record AiRcaResult(
        String rootCause,
        double confidenceScore,
        String uncertaintyNotes,
        String evidenceSummary,
        String impactAnalysis,
        List<Recommendation> recommendations,
        boolean aiGenerated,
        String modelUsed
) {
    public record Recommendation(
            int priority,
            String title,
            String action,
            String effort
    ) {}
}
