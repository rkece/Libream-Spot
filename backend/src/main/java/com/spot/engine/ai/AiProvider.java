package com.spot.engine.ai;

import java.util.List;

public interface AiProvider {
    String getProviderName();
    boolean isConfigured();
    AiRcaResult analyzeIncident(AiRcaRequest request);
    KeyTestResult testApiKey(String candidateApiKey, String candidateModel);
    ExecutiveSummaryResult buildExecutiveSummary(UnifiedSummaryRequest request);

    record KeyTestResult(
            boolean valid,
            boolean quotaExceeded,
            String model,
            String message
    ) {}

    record UnifiedSummaryRequest(
            String targetUrl,
            int pagesCrawled,
            int healthScore,
            int performanceScore,
            int securityScore,
            String securityGrade,
            int accessibilityScore,
            List<String> topReliabilityIssues,
            List<String> topPerformanceIssues,
            List<String> topSecurityIssues,
            List<String> topAccessibilityIssues
    ) {}

    record PriorityAction(
            int rank,
            String category, // Reliability | Performance | Security | Accessibility
            String severity, // CRITICAL | HIGH | MEDIUM | LOW
            String title,
            String reason,
            String fixStep
    ) {}

    record ExecutiveSummaryResult(
            String headline,
            String plainSummary,
            List<PriorityAction> actions,
            boolean aiGenerated,
            String modelUsed
    ) {}
}
