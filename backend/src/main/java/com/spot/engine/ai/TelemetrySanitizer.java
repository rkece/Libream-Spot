package com.spot.engine.ai;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/**
 * Sanitizes and truncates untrusted web telemetry before including it in LLM prompts
 * to defend against prompt injection from hostile target websites.
 */
@Component
public class TelemetrySanitizer {

    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\n\t]]");
    private static final Pattern TRIPLE_BACKTICKS = Pattern.compile("```");
    private static final Pattern INJECTION_MARKERS = Pattern.compile(
            "(?i)(ignore\\s+(all\\s+)?previous\\s+instructions|system\\s*:|<\\|im_start\\|>|<\\|im_end\\|>|\\[INST\\]|\\[/INST\\])"
    );

    public String sanitize(String raw, int maxChars) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = CONTROL_CHARS.matcher(raw).replaceAll(" ");
        cleaned = TRIPLE_BACKTICKS.matcher(cleaned).replaceAll("'''");
        cleaned = INJECTION_MARKERS.matcher(cleaned).replaceAll("[REDACTED_DIRECTIVE]");
        cleaned = cleaned.replace("</telemetry>", "[/telemetry]")
                .replace("<telemetry>", "[telemetry]");
        if (cleaned.length() > maxChars) {
            cleaned = cleaned.substring(0, maxChars) + "... [truncated]";
        }
        return cleaned.trim();
    }
}
