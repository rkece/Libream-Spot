package com.spot.engine.security;

import com.spot.engine.scanner.RawTelemetry;
import com.spot.model.Scan;
import com.spot.model.SecurityFinding;
import com.spot.model.Severity;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Built-in passive Security Intelligence Engine inspecting real HTTP response headers,
 * cookies, server-version disclosures, and mixed HTTP/HTTPS content.
 * Safe and 100% local — never sends intrusive attack payloads.
 */
@Slf4j
@Component
public class SecurityIntelligenceEngine {

    public record SecurityAnalysisResult(
            int score,
            String grade,
            List<SecurityFinding> findings
    ) {}

    public SecurityAnalysisResult analyze(Scan scan, RawTelemetry telemetry, boolean authorizedDeepScan) {
        List<SecurityFinding> findings = new ArrayList<>();
        int score = 100;

        // Deduplicate by primary origin document (first crawled page usually sets global headers)
        RawTelemetry.RawDocumentHeaders primary = telemetry.getDocumentHeaders().isEmpty()
                ? null : telemetry.getDocumentHeaders().get(0);

        if (primary != null) {
            Map<String, String> h = lowerKeys(primary.headers());
            String endpoint = primary.url();
            boolean isHttps = endpoint != null && endpoint.toLowerCase(Locale.ROOT).startsWith("https://");

            // 1. Content-Security-Policy (CSP)
            score -= checkHeader(findings, scan, endpoint, h,
                    "content-security-policy", "Content-Security-Policy", Severity.HIGH, 18,
                    "Protects against XSS by controlling which scripts, styles, and resources can load.",
                    "Add a Content-Security-Policy response header (start in Report-Only mode, then enforce default-src 'self').");

            // 2. Strict-Transport-Security (HSTS) - required for HTTPS
            if (isHttps) {
                score -= checkHeader(findings, scan, endpoint, h,
                        "strict-transport-security", "Strict-Transport-Security", Severity.HIGH, 15,
                        "Forces browsers to use HTTPS only, preventing downgrade and man-in-the-middle attacks.",
                        "Add header: Strict-Transport-Security: max-age=31536000; includeSubDomains");
            } else {
                findings.add(SecurityFinding.builder()
                        .scan(scan).checkType("HEADER").headerName("HTTPS").severity(Severity.MEDIUM).passed(false)
                        .title("Site served over plain HTTP")
                        .description("Traffic is not encrypted in transit (expected only on local development servers).")
                        .remediation("Enable TLS/HTTPS in production and send an HSTS header.")
                        .endpoint(endpoint).evidence("url=" + endpoint).build());
                score -= 8;
            }

            // 3. X-Frame-Options (or frame-ancestors in CSP)
            String cspVal = h.getOrDefault("content-security-policy", "");
            if (cspVal.toLowerCase(Locale.ROOT).contains("frame-ancestors")) {
                findings.add(passHeader(scan, endpoint, "X-Frame-Options / frame-ancestors",
                        "Protected against clickjacking via CSP frame-ancestors."));
            } else {
                score -= checkHeader(findings, scan, endpoint, h,
                        "x-frame-options", "X-Frame-Options", Severity.MEDIUM, 10,
                        "Prevents your pages from being embedded inside malicious iframes (clickjacking).",
                        "Add header: X-Frame-Options: DENY (or SAMEORIGIN), or set frame-ancestors in CSP.");
            }

            // 4. X-Content-Type-Options
            String xcto = h.get("x-content-type-options");
            if (xcto != null && xcto.toLowerCase(Locale.ROOT).contains("nosniff")) {
                findings.add(passHeader(scan, endpoint, "X-Content-Type-Options",
                        "Header set to 'nosniff', preventing MIME-type sniffing."));
            } else {
                findings.add(SecurityFinding.builder()
                        .scan(scan).checkType("HEADER").headerName("X-Content-Type-Options").severity(Severity.MEDIUM).passed(false)
                        .title("Missing X-Content-Type-Options: nosniff")
                        .description("Browsers may guess the MIME type of files, which can lead to script execution bugs.")
                        .remediation("Add header: X-Content-Type-Options: nosniff")
                        .endpoint(endpoint).evidence(xcto == null ? "Header not present" : "value=" + xcto).build());
                score -= 8;
            }

            // 5. Referrer-Policy
            score -= checkHeader(findings, scan, endpoint, h,
                    "referrer-policy", "Referrer-Policy", Severity.LOW, 6,
                    "Limits how much URL data leaks when users click links to external sites.",
                    "Add header: Referrer-Policy: strict-origin-when-cross-origin");

            // 6. Permissions-Policy
            score -= checkHeader(findings, scan, endpoint, h,
                    "permissions-policy", "Permissions-Policy", Severity.LOW, 5,
                    "Restricts browser features like camera, microphone, and geolocation when unused.",
                    "Add header: Permissions-Policy: camera=(), microphone=(), geolocation=()");

            // 7. Server / X-Powered-By version disclosure
            for (String discHeader : List.of("server", "x-powered-by", "x-aspnet-version")) {
                String val = h.get(discHeader);
                if (val != null && val.matches(".*\\d+.*")) {
                    findings.add(SecurityFinding.builder()
                            .scan(scan).checkType("DISCLOSURE").headerName(discHeader).severity(Severity.LOW).passed(false)
                            .title("Exposed version in " + discHeader + " header")
                            .description("The response reveals backend software version details (" + val + "), helping attackers pick known exploits.")
                            .remediation("Hide or strip version tokens from the '" + discHeader + "' header in your server or reverse proxy config.")
                            .endpoint(endpoint).evidence(discHeader + ": " + val).build());
                    score -= 4;
                }
            }

            // 8. Insecure cookies check across all crawled document headers
            Set<String> checkedCookies = new HashSet<>();
            for (RawTelemetry.RawDocumentHeaders doc : telemetry.getDocumentHeaders()) {
                for (String cookie : doc.setCookies()) {
                    String name = cookie.split("=", 2)[0].trim();
                    if (!checkedCookies.add(name)) continue;
                    String lower = cookie.toLowerCase(Locale.ROOT);
                    List<String> missing = new ArrayList<>();
                    if (!lower.contains("httponly")) missing.add("HttpOnly");
                    if (isHttps && !lower.contains("secure")) missing.add("Secure");
                    if (!lower.contains("samesite")) missing.add("SameSite");
                    if (!missing.isEmpty()) {
                        findings.add(SecurityFinding.builder()
                                .scan(scan).checkType("COOKIE").headerName("Set-Cookie").severity(Severity.MEDIUM).passed(false)
                                .title("Cookie '" + name + "' missing flags: " + String.join(", ", missing))
                                .description("Cookies without HttpOnly, Secure, or SameSite flags are easier to steal via XSS or CSRF.")
                                .remediation("Set " + String.join(", ", missing) + " on cookie '" + name + "'.")
                                .endpoint(doc.url()).evidence("cookieName=" + name + "; missing=" + missing).build());
                        score -= 6;
                    }
                }
            }
        } else {
            findings.add(SecurityFinding.builder()
                    .scan(scan).checkType("HEADER").headerName("Document").severity(Severity.INFO).passed(true)
                    .title("No document response headers captured")
                    .description("Playwright did not receive a main HTML document header snapshot for this scan.")
                    .remediation("Ensure the target URL serves an HTTP/HTTPS response.")
                    .endpoint(telemetry.getFinalUrl()).evidence("empty").build());
        }

        // 9. Mixed HTTP/HTTPS content
        for (String mixedUrl : telemetry.getMixedContentUrls().stream().distinct().limit(5).toList()) {
            findings.add(SecurityFinding.builder()
                    .scan(scan).checkType("MIXED_CONTENT").headerName("HTTPS").severity(Severity.HIGH).passed(false)
                    .title("Mixed content loaded over HTTP")
                    .description("An HTTPS page loaded an insecure HTTP resource, weakening encryption.")
                    .remediation("Switch the resource URL to HTTPS: " + mixedUrl)
                    .endpoint(mixedUrl).evidence("mixedUrl=" + mixedUrl).build());
            score -= 10;
        }

        if (authorizedDeepScan) {
            findings.add(SecurityFinding.builder()
                    .scan(scan).checkType("ZAP").headerName("OWASP ZAP").severity(Severity.INFO).passed(true)
                    .title("Authorized deep scan noted (OWASP ZAP hook ready)")
                    .description("Target authorization was confirmed. Configure a local OWASP ZAP Docker instance (SPOT_ZAP_URL) in Phase 2.1 to run active ZAP alerts.")
                    .remediation("Start ZAP via Docker (e.g. zaproxy/zap-stable) if you want active DAST checks.")
                    .endpoint(telemetry.getFinalUrl()).evidence("authorized=true").build());
        }

        int finalScore = Math.max(0, Math.min(100, score));
        return new SecurityAnalysisResult(finalScore, grade(finalScore), findings);
    }

    private int checkHeader(
            List<SecurityFinding> findings, Scan scan, String endpoint, Map<String, String> headers,
            String lowerName, String displayName, Severity sev, int penalty, String desc, String fix
    ) {
        String val = headers.get(lowerName);
        if (val != null && !val.isBlank()) {
            findings.add(passHeader(scan, endpoint, displayName, "Header present: " + truncate(val, 140)));
            return 0;
        }
        findings.add(SecurityFinding.builder()
                .scan(scan).checkType("HEADER").headerName(displayName).severity(sev).passed(false)
                .title("Missing " + displayName + " header")
                .description(desc)
                .remediation(fix)
                .endpoint(endpoint).evidence("Header not present in response").build());
        return penalty;
    }

    private SecurityFinding passHeader(Scan scan, String endpoint, String displayName, String evidence) {
        return SecurityFinding.builder()
                .scan(scan).checkType("HEADER").headerName(displayName).severity(Severity.INFO).passed(true)
                .title(displayName + " configured")
                .description("Security header check passed.")
                .remediation("Keep this header enforced across all production routes.")
                .endpoint(endpoint).evidence(evidence).build();
    }

    private Map<String, String> lowerKeys(Map<String, String> in) {
        Map<String, String> out = new HashMap<>();
        if (in != null) {
            in.forEach((k, v) -> {
                if (k != null) out.put(k.toLowerCase(Locale.ROOT), v);
            });
        }
        return out;
    }

    private String grade(int score) {
        if (score >= 90) return "A";
        if (score >= 80) return "B";
        if (score >= 65) return "C";
        if (score >= 50) return "D";
        return "F";
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }
}
