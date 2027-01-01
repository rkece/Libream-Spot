package com.spot.service;

import com.spot.config.SpotProperties;
import com.spot.dto.SettingsDtos;
import com.spot.model.AppSetting;
import com.spot.repository.AppSettingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SettingsService {

    private static final String KEY_GEMINI_API_KEY = "gemini.api_key";
    private static final String KEY_GEMINI_MODEL = "gemini.model";
    private static final String KEY_SCAN_TIMEOUT = "scan.default_timeout_seconds";
    private static final String KEY_SSRF_ENABLED = "ssrf.protection_enabled";
    private static final String KEY_ALLOW_LOCAL = "ssrf.allow_local_dev_urls";

    private final AppSettingRepository settingRepository;
    private final SpotProperties spotProperties;

    @Transactional(readOnly = true)
    public SettingsDtos.SettingsResponse getSettings() {
        String apiKey = resolveGeminiApiKey();
        boolean configured = apiKey != null && !apiKey.isBlank();
        return new SettingsDtos.SettingsResponse(
                configured,
                configured ? mask(apiKey) : "",
                resolveGeminiModel(),
                resolveDefaultTimeoutSeconds(),
                isSsrfProtectionEnabled(),
                isAllowLocalDevUrls(),
                spotProperties.getSecurity().isDevBypass()
        );
    }

    @Transactional
    public SettingsDtos.SettingsResponse updateSettings(SettingsDtos.UpdateSettingsRequest req) {
        if (Boolean.TRUE.equals(req.clearGeminiApiKey())) {
            settingRepository.deleteById(KEY_GEMINI_API_KEY);
        } else if (req.geminiApiKey() != null && !req.geminiApiKey().isBlank()) {
            save(KEY_GEMINI_API_KEY, req.geminiApiKey().trim(), true);
        }
        if (req.geminiModel() != null && !req.geminiModel().isBlank()) {
            save(KEY_GEMINI_MODEL, req.geminiModel().trim(), false);
        }
        if (req.defaultTimeoutSeconds() != null) {
            save(KEY_SCAN_TIMEOUT, String.valueOf(req.defaultTimeoutSeconds()), false);
        }
        if (req.ssrfProtectionEnabled() != null) {
            save(KEY_SSRF_ENABLED, String.valueOf(req.ssrfProtectionEnabled()), false);
        }
        if (req.allowLocalDevUrls() != null) {
            save(KEY_ALLOW_LOCAL, String.valueOf(req.allowLocalDevUrls()), false);
        }
        return getSettings();
    }

    public String resolveGeminiApiKey() {
        Optional<AppSetting> dbVal = settingRepository.findById(KEY_GEMINI_API_KEY);
        if (dbVal.isPresent() && dbVal.get().getValue() != null && !dbVal.get().getValue().isBlank()) {
            return dbVal.get().getValue();
        }
        return spotProperties.getAi().getGemini().getApiKey();
    }

    public String resolveGeminiModel() {
        return settingRepository.findById(KEY_GEMINI_MODEL)
                .map(AppSetting::getValue)
                .filter(v -> v != null && !v.isBlank())
                .orElse(spotProperties.getAi().getGemini().getModel());
    }

    public int resolveDefaultTimeoutSeconds() {
        return settingRepository.findById(KEY_SCAN_TIMEOUT)
                .map(AppSetting::getValue)
                .map(this::parseIntOrNull)
                .filter(v -> v != null && v >= 10 && v <= spotProperties.getScan().getMaxTimeoutSeconds())
                .orElse(spotProperties.getScan().getDefaultTimeoutSeconds());
    }

    public boolean isSsrfProtectionEnabled() {
        return settingRepository.findById(KEY_SSRF_ENABLED)
                .map(AppSetting::getValue)
                .map(Boolean::parseBoolean)
                .orElse(spotProperties.getSsrf().isProtectionEnabled());
    }

    public boolean isAllowLocalDevUrls() {
        return settingRepository.findById(KEY_ALLOW_LOCAL)
                .map(AppSetting::getValue)
                .map(Boolean::parseBoolean)
                .orElse(spotProperties.getSsrf().isAllowLocalDevUrls());
    }

    private void save(String key, String value, boolean secret) {
        settingRepository.save(AppSetting.builder()
                .key(key)
                .value(value)
                .secret(secret)
                .build());
    }

    private Integer parseIntOrNull(String val) {
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String mask(String secret) {
        if (secret.length() <= 8) return "****";
        return secret.substring(0, 4) + "..." + secret.substring(secret.length() - 4);
    }
}
