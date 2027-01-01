package com.spot.engine.scoring;

import java.util.List;

public record HealthScoreResult(
        int totalScore,
        String grade,
        List<CategoryBreakdown> categories
) {
    public record CategoryBreakdown(
            String name,
            int maxPoints,
            int score,
            int deductedPoints,
            List<Deduction> deductions
    ) {}

    public record Deduction(
            String reason,
            int points,
            String severity,
            int occurrences
    ) {}
}
