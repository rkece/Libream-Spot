package com.spot.service;

import com.spot.exception.BadRequestException;
import com.spot.exception.SsrfBlockedException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * Validates target URLs and guards against SSRF attacks in public mode while allowing
 * local development URLs (http://localhost:*, http://127.0.0.1:*) when explicitly permitted.
 */
@Service
@RequiredArgsConstructor
public class UrlSafetyGuard {

    private final SettingsService settingsService;

    public URI validateAndResolve(String rawUrl, boolean projectAllowsLocal, Boolean scanEnforceSsrf) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BadRequestException("Target URL must not be blank");
        }
        final URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new BadRequestException("Invalid target URL syntax: " + e.getMessage());
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new BadRequestException("Only http:// and https:// URLs are supported");
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new BadRequestException("Target URL must include a valid host");
        }

        boolean isLocalHost = isExplicitLocalhost(host);
        boolean globalSsrfEnabled = settingsService.isSsrfProtectionEnabled();
        boolean globalAllowLocal = settingsService.isAllowLocalDevUrls();

        boolean enforceSsrf = scanEnforceSsrf != null ? scanEnforceSsrf : globalSsrfEnabled;
        boolean allowLocal = projectAllowsLocal && globalAllowLocal;

        if (isLocalHost) {
            if (!allowLocal) {
                throw new SsrfBlockedException("Localhost scanning is disabled by current SSRF / workspace policy.");
            }
            return uri;
        }

        if (enforceSsrf) {
            try {
                InetAddress[] addresses = InetAddress.getAllByName(host);
                for (InetAddress addr : addresses) {
                    if (isBlockedAddress(addr)) {
                        throw new SsrfBlockedException(
                                "SSRF guard blocked private, loopback, or metadata IP address for host '" + host + "'."
                        );
                    }
                }
            } catch (UnknownHostException e) {
                throw new BadRequestException("Unable to resolve host '" + host + "'");
            }
        }

        return uri;
    }

    public boolean isExplicitLocalhost(String host) {
        String h = host.toLowerCase(Locale.ROOT);
        return "localhost".equals(h) || "127.0.0.1".equals(h) || "::1".equals(h) || "[::1]".equals(h) || h.endsWith(".localhost");
    }

    private boolean isBlockedAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress()
                || addr.isLoopbackAddress()
                || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        if (addr instanceof Inet4Address v4) {
            byte[] b = v4.getAddress();
            int first = b[0] & 0xFF;
            int second = b[1] & 0xFF;
            // Cloud metadata 169.254.169.254 (also covered by link-local), CGNAT 100.64.0.0/10
            if (first == 169 && second == 254) return true;
            if (first == 100 && second >= 64 && second <= 127) return true;
            if (first == 0) return true;
        } else if (addr instanceof Inet6Address v6) {
            byte[] b = v6.getAddress();
            // Unique local fc00::/7
            return (b[0] & 0xFE) == 0xFC;
        }
        return false;
    }
}
