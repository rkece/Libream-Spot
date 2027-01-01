package com.spot.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties(prefix = "spot")
public class SpotProperties {

    private Scan scan = new Scan();
    private Ssrf ssrf = new Ssrf();
    private Security security = new Security();
    private Cors cors = new Cors();
    private Ai ai = new Ai();

    @Data
    public static class Scan {
        private int defaultTimeoutSeconds = 45;
        private int maxTimeoutSeconds = 180;
        private long postLoadWaitMs = 2500L;
        private int maxConcurrentScans = 4;
        private String userAgent = "SpotDiagnostics/0.1 (Playwright Chromium)";
    }

    @Data
    public static class Ssrf {
        private boolean protectionEnabled = true;
        private boolean allowLocalDevUrls = true;
    }

    @Data
    public static class Security {
        private boolean devBypass = true;
        private boolean seedDefaultUser = true;
        private String defaultUserEmail = "local@spot.dev";
        private String defaultUserPassword = "spot-local-dev";
        private String jwtSecret = "spot-dev-only-change-this-secret-key-at-least-32-bytes-long";
        private long jwtExpirationMs = 86_400_000L;
    }

    @Data
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(
                List.of("http://localhost:5173", "http://127.0.0.1:5173", "app://.")
        );
    }

    @Data
    public static class Ai {
        private Gemini gemini = new Gemini();
    }

    @Data
    public static class Gemini {
        private String apiKey = "";
        private String model = "gemini-3.8-flash";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private int maxRetries = 3;
        private long initialBackoffMs = 1000L;
        private int requestTimeoutSeconds = 30;
        private int maxFindingsInPrompt = 20;
        private int maxEvidenceChars = 600;
    }
}
