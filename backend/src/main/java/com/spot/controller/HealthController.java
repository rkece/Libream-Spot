package com.spot.controller;

import com.spot.engine.ai.AiProvider;
import com.spot.service.SettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
@RequiredArgsConstructor
public class HealthController {

    private final AiProvider aiProvider;
    private final SettingsService settingsService;

    @GetMapping
    public Map<String, Object> health() {
        return Map.of(
                "status", "UP",
                "service", "spot-backend",
                "timestamp", Instant.now().toString(),
                "aiConfigured", aiProvider.isConfigured(),
                "aiModel", settingsService.resolveGeminiModel()
        );
    }
}
