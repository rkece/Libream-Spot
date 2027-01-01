package com.spot.engine.ai;

import java.util.List;

public record AiRcaRequest(
        String targetUrl,
        String incidentTitle,
        String correlationReason,
        String primaryRoute,
        String primaryEndpoint,
        String severity,
        List<FindingSummary> findings
) {
    public record FindingSummary(
            String category,
            String severity,
            String title,
            String endpoint,
            Integer httpStatus,
            int occurrenceCount,
            String sanitizedEvidence
    ) {}
}
