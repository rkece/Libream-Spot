package com.spot.controller;

import com.spot.dto.SettingsDtos;
import com.spot.engine.ai.AiProvider;
import com.spot.service.SettingsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/settings")
@RequiredArgsConstructor
public class SettingsController {

    private final SettingsService settingsService;
    private final AiProvider aiProvider;

    @GetMapping
    public SettingsDtos.SettingsResponse get() {
        return settingsService.getSettings();
    }

    @PutMapping
    public SettingsDtos.SettingsResponse update(@Valid @RequestBody SettingsDtos.UpdateSettingsRequest request) {
        return settingsService.updateSettings(request);
    }

    @PostMapping("/test-gemini")
    public SettingsDtos.TestGeminiKeyResponse testGemini(
            @RequestBody(required = false) SettingsDtos.TestGeminiKeyRequest request
    ) {
        String key = request != null ? request.geminiApiKey() : null;
        String model = request != null ? request.geminiModel() : null;
        AiProvider.KeyTestResult result = aiProvider.testApiKey(key, model);
        return new SettingsDtos.TestGeminiKeyResponse(
                result.valid(), result.quotaExceeded(), result.model(), result.message()
        );
    }
}
