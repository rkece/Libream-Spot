package com.spot.engine.diagnostics;

import com.spot.model.FindingCategory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Generates deterministic SHA-256 fingerprints from normalized error type,
 * endpoint/source, and core message so repeated errors deduplicate cleanly.
 */
@Component
public class ErrorFingerprinter {

    private static final Pattern UUID_PATTERN = Pattern.compile(
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
    );
    private static final Pattern NUMERIC_PATH_SEGMENT = Pattern.compile("/\\d+(?=/|$|\\?)");
    private static final Pattern LONG_HEX = Pattern.compile("\\b[0-9a-fA-F]{16,}\\b");
    private static final Pattern TIMESTAMP_PATTERN = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}:\\d{2}(?:\\.\\d+)?Z?\\b");
    private static final Pattern QUERY_STRING = Pattern.compile("\\?.*$");
    private static final Pattern LINE_COL = Pattern.compile(":\\d+:\\d+");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    public String fingerprint(FindingCategory category, String endpointOrSource, String rawMessage) {
        String normalizedType = category == null ? "UNKNOWN" : category.name();
        String normalizedEndpoint = normalizeEndpoint(endpointOrSource);
        String normalizedMessage = normalizeMessage(rawMessage);
        String canonical = normalizedType + "|" + normalizedEndpoint + "|" + normalizedMessage;
        return sha256Hex(canonical);
    }

    public String normalizeEndpoint(String raw) {
        if (raw == null || raw.isBlank()) {
            return "global";
        }
        String cleaned = QUERY_STRING.matcher(raw.trim()).replaceAll("");
        cleaned = UUID_PATTERN.matcher(cleaned).replaceAll(":uuid");
        cleaned = NUMERIC_PATH_SEGMENT.matcher(cleaned).replaceAll("/:id");
        cleaned = LONG_HEX.matcher(cleaned).replaceAll(":hex");
        return cleaned.toLowerCase(Locale.ROOT);
    }

    public String normalizeMessage(String raw) {
        if (raw == null || raw.isBlank()) {
            return "empty";
        }
        String firstLine = raw.split("\\r?\\n")[0].trim();
        firstLine = UUID_PATTERN.matcher(firstLine).replaceAll("<uuid>");
        firstLine = TIMESTAMP_PATTERN.matcher(firstLine).replaceAll("<ts>");
        firstLine = LONG_HEX.matcher(firstLine).replaceAll("<hex>");
        firstLine = LINE_COL.matcher(firstLine).replaceAll(":<line>:<col>");
        firstLine = WHITESPACE.matcher(firstLine).replaceAll(" ");
        if (firstLine.length() > 240) {
            firstLine = firstLine.substring(0, 240);
        }
        return firstLine.toLowerCase(Locale.ROOT);
    }

    private String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 MessageDigest unavailable", e);
        }
    }
}
