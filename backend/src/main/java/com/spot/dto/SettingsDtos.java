package com.spot.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public final class SettingsDtos {
    private SettingsDtos() {}

    public record SettingsResponse(
            boolean geminiApiKeyConfigured,
            String geminiApiKeyMasked,
            String geminiModel,
            int defaultTimeoutSeconds,
            boolean ssrfProtectionEnabled,
            boolean allowLocalDevUrls,
            boolean securityDevBypass
    ) {}

    public record UpdateSettingsRequest(
            String geminiApiKey,
            Boolean clearGeminiApiKey,
            String geminiModel,
            @Min(10) @Max(180) Integer defaultTimeoutSeconds,
            Boolean ssrfProtectionEnabled,
            Boolean allowLocalDevUrls
    ) {}

    public record TestGeminiKeyRequest(
            String geminiApiKey,
            String geminiModel
    ) {}

    public record TestGeminiKeyResponse(
            boolean valid,
            boolean quotaExceeded,
            String model,
            String message
    ) {}
}
