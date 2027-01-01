package com.spot.engine.scanner;

import com.deque.html.axecore.playwright.AxeBuilder;
import com.deque.html.axecore.results.AxeResults;
import com.deque.html.axecore.results.CheckedNode;
import com.deque.html.axecore.results.Rule;
import com.microsoft.playwright.*;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitUntilState;
import com.spot.config.SpotProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Slf4j
@Component
@RequiredArgsConstructor
public class PlaywrightScannerEngine {

    private static final Pattern LOCATION_LINE_COL = Pattern.compile(":(\\d+)(?::(\\d+))?$");
    private static final Set<String> SKIP_EXTENSIONS = Set.of(
            ".pdf", ".zip", ".png", ".jpg", ".jpeg", ".gif", ".svg", ".webp",
            ".mp4", ".mp3", ".mov", ".avi", ".css", ".js", ".json", ".xml", ".ico"
    );

    private final SpotProperties spotProperties;

    @FunctionalInterface
    public interface ScanLogCallback {
        void log(String level, String stage, String message);
    }

    public RawTelemetry scan(String targetUrl, int timeoutSeconds, AtomicBoolean cancelled, ScanLogCallback logger) {
        return scan(targetUrl, timeoutSeconds, 5, cancelled, logger);
    }

    public RawTelemetry scan(
            String targetUrl,
            int timeoutSeconds,
            int maxPagesRequested,
            AtomicBoolean cancelled,
            ScanLogCallback logger
    ) {
        int maxPages = Math.max(1, Math.min(maxPagesRequested, 10));
        long deadlineMs = System.currentTimeMillis() + (timeoutSeconds * 1000L);
        int perNavTimeoutMs = Math.max(6_000, Math.min((timeoutSeconds * 1000) / Math.max(1, Math.min(maxPages, 2)), 28_000));

        List<String> crawledRoutes = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawPageError> pageErrors = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawConsoleEvent> consoleEvents = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawNetworkFailure> networkFailures = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawHttpError> httpErrors = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawBrokenResource> brokenResources = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawRequestTrace> requestTraces = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawDocumentHeaders> documentHeaders = new CopyOnWriteArrayList<>();
        List<RawTelemetry.RawAxeViolation> axeViolations = new CopyOnWriteArrayList<>();
        List<String> mixedContentUrls = new CopyOnWriteArrayList<>();

        Map<Request, Long> requestStartTimes = new ConcurrentHashMap<>();
        AtomicInteger totalRequests = new AtomicInteger(0);
        AtomicReference<String> currentRouteRef = new AtomicReference<>(targetUrl);

        Playwright playwright = null;
        Browser browser = null;
        BrowserContext context = null;
        Page page = null;

        String finalUrl = targetUrl;
        String pageTitle = "";
        RawTelemetry.NavigationMetrics primaryMetrics = null;
        String targetOrigin = extractOrigin(targetUrl);

        try {
            checkCancelled(cancelled);
            logger.log("INFO", "INITIALIZING", "Launching isolated headless Chromium context (max routes: " + maxPages + ")...");

            playwright = Playwright.create();
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions()
                    .setHeadless(true)
                    .setArgs(List.of(
                            "--no-sandbox",
                            "--disable-dev-shm-usage",
                            "--disable-gpu",
                            "--disable-background-networking"
                    )));

            checkCancelled(cancelled);

            context = browser.newContext(new Browser.NewContextOptions()
                    .setUserAgent(spotProperties.getScan().getUserAgent())
                    .setViewportSize(1440, 900)
                    .setIgnoreHTTPSErrors(false));

            page = context.newPage();
            page.setDefaultTimeout(perNavTimeoutMs);
            page.setDefaultNavigationTimeout(perNavTimeoutMs);

            final Page activePage = page;

            // 1. Uncaught JS runtime errors
            page.onPageError(error -> {
                String currentUrl = safeUrl(activePage, currentRouteRef.get());
                String msg = safeString(error);
                pageErrors.add(new RawTelemetry.RawPageError(msg, msg, currentUrl, Instant.now()));
                logger.log("ERROR", "RUNNING", "Uncaught JS pageerror: " + truncate(msg, 180));
            });

            // 2. Console errors & warnings
            page.onConsoleMessage(consoleMessage -> {
                String type = consoleMessage.type();
                if ("error".equalsIgnoreCase(type) || "warning".equalsIgnoreCase(type)) {
                    String text = safeString(consoleMessage.text());
                    String location = safeString(consoleMessage.location());
                    String sourceUrl = location.isBlank() ? null : location;
                    Integer line = null;
                    Integer col = null;
                    if (sourceUrl != null) {
                        Matcher lm = LOCATION_LINE_COL.matcher(sourceUrl);
                        if (lm.find()) {
                            try {
                                line = Integer.parseInt(lm.group(1));
                                if (lm.group(2) != null) col = Integer.parseInt(lm.group(2));
                            } catch (NumberFormatException ignored) {}
                            sourceUrl = sourceUrl.substring(0, lm.start());
                        }
                    }
                    consoleEvents.add(new RawTelemetry.RawConsoleEvent(
                            type.toLowerCase(Locale.ROOT), text, sourceUrl, line, col,
                            safeUrl(activePage, currentRouteRef.get()), Instant.now()
                    ));
                    logger.log("error".equalsIgnoreCase(type) ? "ERROR" : "WARN", "RUNNING",
                            "Console " + type + ": " + truncate(text, 180));
                }
            });

            // 3. Track request start time & mixed content
            page.onRequest(request -> {
                totalRequests.incrementAndGet();
                requestStartTimes.put(request, System.currentTimeMillis());
                String route = currentRouteRef.get();
                if (route != null && route.startsWith("https://") && request.url().startsWith("http://")) {
                    mixedContentUrls.add(request.url());
                }
            });

            // 4. Failed network requests
            page.onRequestFailed(request -> {
                long start = requestStartTimes.getOrDefault(request, System.currentTimeMillis());
                long dur = Math.max(0L, System.currentTimeMillis() - start);
                requestStartTimes.remove(request);

                String failureText = request.failure() != null ? request.failure() : "Request failed";
                String resourceType = safeString(request.resourceType());
                String route = safeUrl(activePage, currentRouteRef.get());

                networkFailures.add(new RawTelemetry.RawNetworkFailure(
                        request.url(), request.method(), resourceType, failureText, route, Instant.now()
                ));
                if (requestTraces.size() < 250) {
                    requestTraces.add(new RawTelemetry.RawRequestTrace(
                            route, request.url(), request.method(), resourceType, null, dur, 0L, true
                    ));
                }
                if (isStaticResource(resourceType)) {
                    brokenResources.add(new RawTelemetry.RawBrokenResource(
                            resourceType, request.url(), failureText, route, Instant.now()
                    ));
                }
                logger.log("ERROR", "RUNNING", "Network failure [" + request.method() + "] "
                        + truncate(request.url(), 120) + " (" + failureText + ")");
            });

            // 5. All HTTP responses (headers for Security, timing for Perf/Graph, 4xx/5xx for Errors)
            page.onResponse(response -> {
                Request req = response.request();
                long start = requestStartTimes.getOrDefault(req, System.currentTimeMillis());
                long dur = Math.max(0L, System.currentTimeMillis() - start);
                requestStartTimes.remove(req);

                int status = response.status();
                String resourceType = safeString(req.resourceType());
                String route = safeUrl(activePage, currentRouteRef.get());
                long size = parseContentLength(response.headerValue("content-length"));

                if (requestTraces.size() < 250) {
                    requestTraces.add(new RawTelemetry.RawRequestTrace(
                            route, response.url(), req.method(), resourceType, status, dur, size, status >= 400
                    ));
                }

                // Capture main document headers for Security Intelligence Engine
                if ("document".equalsIgnoreCase(resourceType) && documentHeaders.size() < maxPages + 2) {
                    try {
                        Map<String, String> flatHeaders = new LinkedHashMap<>();
                        List<String> setCookies = new ArrayList<>();
                        for (var header : response.headersArray()) {
                            if (header.name == null) continue;
                            if ("set-cookie".equalsIgnoreCase(header.name)) {
                                setCookies.add(header.value);
                            } else {
                                flatHeaders.put(header.name.toLowerCase(Locale.ROOT), header.value);
                            }
                        }
                        documentHeaders.add(new RawTelemetry.RawDocumentHeaders(
                                response.url(), status, flatHeaders, setCookies
                        ));
                    } catch (Exception ignored) {
                        // Fallback if headersArray is unavailable
                    }
                }

                if (status >= 400) {
                    String contentType = response.headerValue("content-type");
                    String snippet = "";
                    try {
                        if (contentType != null && (contentType.contains("json") || contentType.contains("text/plain"))) {
                            byte[] body = response.body();
                            if (body != null && body.length > 0) {
                                int len = Math.min(body.length, 400);
                                snippet = new String(body, 0, len, StandardCharsets.UTF_8);
                            }
                        }
                    } catch (Exception ignored) {}
                    httpErrors.add(new RawTelemetry.RawHttpError(
                            response.url(), req.method(), status, safeString(response.statusText()),
                            resourceType, contentType, snippet, route, Instant.now()
                    ));
                    if (isStaticResource(resourceType)) {
                        brokenResources.add(new RawTelemetry.RawBrokenResource(
                                resourceType, response.url(), "HTTP " + status + " " + safeString(response.statusText()),
                                route, Instant.now()
                        ));
                    }
                    logger.log(status >= 500 ? "ERROR" : "WARN", "RUNNING",
                            "HTTP " + status + " [" + req.method() + "] " + truncate(response.url(), 140));
                }
            });

            // 6. Multi-route BFS crawl (up to maxPages, strictly same-origin)
            Queue<String> queue = new ArrayDeque<>();
            Set<String> visited = new LinkedHashSet<>();
            queue.add(normalizeRouteUrl(targetUrl));

            while (!queue.isEmpty() && crawledRoutes.size() < maxPages) {
                checkCancelled(cancelled);
                // Keep >= 7s budget for analysis/AI on multi-page crawls after the first page
                if (!crawledRoutes.isEmpty() && System.currentTimeMillis() > deadlineMs - 8_000L) {
                    logger.log("INFO", "RUNNING", "Time budget reached; finishing multi-route crawl early.");
                    break;
                }

                String nextUrl = queue.poll();
                if (nextUrl == null || !visited.add(nextUrl)) continue;
                currentRouteRef.set(nextUrl);

                boolean isFirstPage = crawledRoutes.isEmpty();
                logger.log("INFO", "RUNNING", String.format("Scanning route %d/%d: %s",
                        crawledRoutes.size() + 1, maxPages, nextUrl));

                try {
                    page.navigate(nextUrl, new Page.NavigateOptions()
                            .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                            .setTimeout(remainingMs(deadlineMs, perNavTimeoutMs)));
                } catch (TimeoutError e) {
                    if (isFirstPage) throw e;
                    logger.log("WARN", "RUNNING", "Skipped slow secondary route: " + nextUrl);
                    continue;
                } catch (PlaywrightException e) {
                    if (isFirstPage) throw e;
                    logger.log("WARN", "RUNNING", "Could not navigate secondary route: " + nextUrl);
                    continue;
                }

                checkCancelled(cancelled);

                try {
                    long settleCap = isFirstPage ? 8_000L : 3_500L;
                    page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions()
                            .setTimeout(Math.min(settleCap, Math.max(1_500, deadlineMs - System.currentTimeMillis() - 4_000))));
                } catch (TimeoutError ignored) {
                    if (isFirstPage) {
                        logger.log("WARN", "RUNNING", "Network did not reach idle within settle window; continuing collection.");
                    }
                }

                if (isFirstPage) {
                    long dwell = Math.min(spotProperties.getScan().getPostLoadWaitMs(),
                            Math.max(0, deadlineMs - System.currentTimeMillis() - 5_000));
                    if (dwell > 250) page.waitForTimeout((double) dwell);
                }

                String resolvedUrl = safeUrl(page, nextUrl);
                crawledRoutes.add(resolvedUrl);

                if (isFirstPage) {
                    finalUrl = resolvedUrl;
                    try {
                        pageTitle = safeString(page.title());
                    } catch (Exception ignored) {
                        pageTitle = "";
                    }
                    logger.log("INFO", "COLLECTING", "Collecting Core Web Vitals (LCP/CLS), DOM resources, and timing metrics...");
                    primaryMetrics = collectNavigationMetrics(page, totalRequests.get());
                }

                // Detect broken <img> and stylesheets on every crawled page
                collectBrokenDomResources(page, resolvedUrl, brokenResources);

                // Run real axe-core accessibility analysis on first page (and up to 3 total routes for speed)
                if (crawledRoutes.size() <= 3 && System.currentTimeMillis() < deadlineMs - 5_000L) {
                    runAxeAnalysis(page, resolvedUrl, axeViolations, logger);
                }

                // Discover same-origin internal links for crawling
                if (crawledRoutes.size() < maxPages && targetOrigin != null) {
                    for (String link : discoverInternalLinks(page, targetOrigin)) {
                        String norm = normalizeRouteUrl(link);
                        if (norm != null && !visited.contains(norm) && !queue.contains(norm)) {
                            queue.add(norm);
                        }
                    }
                }
            }

            if (primaryMetrics != null) {
                primaryMetrics.setTotalRequests(totalRequests.get());
            }

            logger.log("INFO", "COLLECTING", String.format(
                    "Collected %d route(s), %d page errors, %d console events, %d network failures, %d HTTP errors, %d broken resources, %d accessibility violations.",
                    crawledRoutes.size(), pageErrors.size(), consoleEvents.size(), networkFailures.size(),
                    httpErrors.size(), brokenResources.size(), axeViolations.size()
            ));

            return RawTelemetry.builder()
                    .initialUrl(targetUrl)
                    .finalUrl(finalUrl)
                    .pageTitle(truncate(pageTitle, 128))
                    .navigationMetrics(primaryMetrics)
                    .crawledRoutes(new ArrayList<>(crawledRoutes))
                    .pageErrors(new ArrayList<>(pageErrors))
                    .consoleEvents(new ArrayList<>(consoleEvents))
                    .networkFailures(new ArrayList<>(networkFailures))
                    .httpErrors(new ArrayList<>(httpErrors))
                    .brokenResources(new ArrayList<>(brokenResources))
                    .requestTraces(new ArrayList<>(requestTraces))
                    .documentHeaders(new ArrayList<>(documentHeaders))
                    .axeViolations(new ArrayList<>(axeViolations))
                    .mixedContentUrls(new ArrayList<>(mixedContentUrls))
                    .build();

        } catch (TimeoutError e) {
            throw new ScanTimeoutException("Scan timed out while loading " + targetUrl + ": " + e.getMessage(), e);
        } finally {
            safeClose("page", page);
            safeClose("context", context);
            safeClose("browser", browser);
            safeClose("playwright", playwright);
            logger.log("INFO", "CLEANUP", "Isolated Chromium context and browser resources released.");
        }
    }

    private void runAxeAnalysis(
            Page page, String pageUrl, List<RawTelemetry.RawAxeViolation> out, ScanLogCallback logger
    ) {
        try {
            AxeResults results = new AxeBuilder(page).analyze();
            if (results == null || results.getViolations() == null) return;
            for (Rule rule : results.getViolations()) {
                List<CheckedNode> nodes = rule.getNodes();
                if (nodes == null || nodes.isEmpty()) {
                    out.add(new RawTelemetry.RawAxeViolation(
                            rule.getId(), rule.getImpact(), rule.getHelp(), rule.getDescription(),
                            rule.getHelpUrl(), pageUrl, "", "", rule.getTags()
                    ));
                    continue;
                }
                int limit = Math.min(nodes.size(), 4);
                for (int i = 0; i < limit; i++) {
                    CheckedNode node = nodes.get(i);
                    String selector = node.getTarget() != null ? String.valueOf(node.getTarget()) : "";
                    out.add(new RawTelemetry.RawAxeViolation(
                            rule.getId(), rule.getImpact(), rule.getHelp(), rule.getDescription(),
                            rule.getHelpUrl(), pageUrl, selector, safeString(node.getHtml()), rule.getTags()
                    ));
                }
            }
            logger.log("INFO", "COLLECTING", "axe-core scanned " + pageUrl + " (" + results.getViolations().size() + " rule violation(s)).");
        } catch (Exception e) {
            log.debug("axe-core scan skipped on {}: {}", pageUrl, e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> discoverInternalLinks(Page page, String origin) {
        try {
            Object result = page.evaluate("""
                () => Array.from(document.querySelectorAll('a[href]'))
                  .map(a => a.href)
                  .filter(h => h && (h.startsWith('http://') || h.startsWith('https://')))
                  .slice(0, 30)
            """);
            if (result instanceof List<?> list) {
                List<String> out = new ArrayList<>();
                for (Object o : list) {
                    String href = String.valueOf(o);
                    if (href.startsWith(origin) && !shouldSkipUrl(href)) {
                        out.add(href);
                    }
                }
                return out;
            }
        } catch (Exception ignored) {}
        return List.of();
    }

    private boolean shouldSkipUrl(String url) {
        String lower = url.toLowerCase(Locale.ROOT);
        if (lower.contains("logout") || lower.contains("signout") || lower.contains("delete")) return true;
        String path = lower.split("\\?", 2)[0];
        for (String ext : SKIP_EXTENSIONS) {
            if (path.endsWith(ext)) return true;
        }
        return false;
    }

    private String normalizeRouteUrl(String url) {
        if (url == null || url.isBlank()) return null;
        try {
            URI u = URI.create(url.trim());
            String path = (u.getPath() == null || u.getPath().isBlank()) ? "/" : u.getPath();
            if (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
            int port = u.getPort();
            String portPart = (port == -1 || port == 80 || port == 443) ? "" : ":" + port;
            return u.getScheme() + "://" + u.getHost() + portPart + path;
        } catch (Exception e) {
            return null;
        }
    }

    private String extractOrigin(String url) {
        try {
            URI u = URI.create(url);
            int port = u.getPort();
            String portPart = (port == -1 || port == 80 || port == 443) ? "" : ":" + port;
            return u.getScheme() + "://" + u.getHost() + portPart;
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private void collectBrokenDomResources(Page page, String pageUrl, List<RawTelemetry.RawBrokenResource> target) {
        try {
            Object result = page.evaluate("""
                () => {
                  const issues = [];
                  for (const img of document.querySelectorAll('img')) {
                    const src = img.currentSrc || img.getAttribute('src') || '';
                    if (src && (!img.complete || img.naturalWidth === 0)) {
                      issues.push({ type: 'image', url: src, reason: 'Image failed to render (naturalWidth=0)' });
                    }
                  }
                  for (const link of document.querySelectorAll('link[rel="stylesheet"]')) {
                    if (link.href && link.sheet === null) {
                      issues.push({ type: 'stylesheet', url: link.href, reason: 'Stylesheet failed to load or apply (sheet=null)' });
                    }
                  }
                  return issues.slice(0, 50);
                }
            """);
            if (result instanceof List<?> list) {
                for (Object item : list) {
                    if (item instanceof Map<?, ?> map) {
                        target.add(new RawTelemetry.RawBrokenResource(
                                String.valueOf(map.get("type")),
                                String.valueOf(map.get("url")),
                                String.valueOf(map.get("reason")),
                                pageUrl, Instant.now()
                        ));
                    }
                }
            }
        } catch (Exception e) {
            log.debug("Failed to inspect DOM broken resources: {}", e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private RawTelemetry.NavigationMetrics collectNavigationMetrics(Page page, int totalRequests) {
        try {
            Object result = page.evaluate("""
                async () => {
                  const nav = performance.getEntriesByType('navigation')[0];
                  const fcpEntry = performance.getEntriesByName('first-contentful-paint')[0];
                  const resources = performance.getEntriesByType('resource') || [];
                  let transferred = 0;
                  for (const r of resources) {
                    if (typeof r.transferSize === 'number') transferred += r.transferSize;
                  }
                  if (nav && typeof nav.transferSize === 'number') transferred += nav.transferSize;

                  let lcpMs = null;
                  let cls = 0;
                  try {
                    const lcpEntries = performance.getEntriesByType('largest-contentful-paint');
                    if (lcpEntries && lcpEntries.length > 0) {
                      lcpMs = Math.round(lcpEntries[lcpEntries.length - 1].startTime);
                    }
                  } catch {}
                  try {
                    const shiftEntries = performance.getEntriesByType('layout-shift');
                    if (shiftEntries) {
                      for (const s of shiftEntries) {
                        if (!s.hadRecentInput && typeof s.value === 'number') cls += s.value;
                      }
                    }
                  } catch {}

                  if (!nav) {
                    return {
                      dnsLookupMs: null, tcpConnectMs: null, ttfbMs: null,
                      domContentLoadedMs: null, loadEventMs: null, totalDurationMs: null,
                      firstContentfulPaintMs: fcpEntry ? Math.round(fcpEntry.startTime) : null,
                      largestContentfulPaintMs: lcpMs,
                      cumulativeLayoutShift: Math.round(cls * 1000) / 1000,
                      transferredBytes: transferred
                    };
                  }
                  return {
                    dnsLookupMs: Math.round(Math.max(0, nav.domainLookupEnd - nav.domainLookupStart)),
                    tcpConnectMs: Math.round(Math.max(0, nav.connectEnd - nav.connectStart)),
                    ttfbMs: Math.round(Math.max(0, nav.responseStart - nav.requestStart)),
                    domContentLoadedMs: Math.round(Math.max(0, nav.domContentLoadedEventEnd - nav.startTime)),
                    loadEventMs: Math.round(Math.max(0, nav.loadEventEnd > 0 ? nav.loadEventEnd - nav.startTime : 0)),
                    totalDurationMs: Math.round(Math.max(0, nav.duration)),
                    firstContentfulPaintMs: fcpEntry ? Math.round(fcpEntry.startTime) : null,
                    largestContentfulPaintMs: lcpMs,
                    cumulativeLayoutShift: Math.round(cls * 1000) / 1000,
                    transferredBytes: transferred
                  };
                }
            """);
            if (result instanceof Map<?, ?> m) {
                return RawTelemetry.NavigationMetrics.builder()
                        .dnsLookupMs(toLong(m.get("dnsLookupMs")))
                        .tcpConnectMs(toLong(m.get("tcpConnectMs")))
                        .ttfbMs(toLong(m.get("ttfbMs")))
                        .domContentLoadedMs(toLong(m.get("domContentLoadedMs")))
                        .loadEventMs(toLong(m.get("loadEventMs")))
                        .totalDurationMs(toLong(m.get("totalDurationMs")))
                        .firstContentfulPaintMs(toLong(m.get("firstContentfulPaintMs")))
                        .largestContentfulPaintMs(toLong(m.get("largestContentfulPaintMs")))
                        .cumulativeLayoutShift(toDouble(m.get("cumulativeLayoutShift")))
                        .totalRequests(totalRequests)
                        .transferredBytes(toLong(m.get("transferredBytes")))
                        .build();
            }
        } catch (Exception e) {
            log.debug("Failed to collect navigation timing metrics: {}", e.getMessage());
        }
        return RawTelemetry.NavigationMetrics.builder().totalRequests(totalRequests).build();
    }

    private boolean isStaticResource(String resourceType) {
        if (resourceType == null) return false;
        return switch (resourceType.toLowerCase(Locale.ROOT)) {
            case "image", "script", "stylesheet", "font", "media" -> true;
            default -> false;
        };
    }

    private void checkCancelled(AtomicBoolean cancelled) {
        if (cancelled.get() || Thread.currentThread().isInterrupted()) {
            throw new ScanCancelledException("Scan cancelled by user");
        }
    }

    private double remainingMs(long deadlineMs, int fallbackMs) {
        long rem = deadlineMs - System.currentTimeMillis();
        if (rem <= 0) throw new ScanTimeoutException("Scan exceeded configured timeout");
        return Math.min(rem, fallbackMs);
    }

    private String safeUrl(Page page, String fallback) {
        try {
            String u = page.url();
            return (u == null || u.isBlank()) ? fallback : u;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private void safeClose(String label, AutoCloseable closeable) {
        if (closeable == null) return;
        try { closeable.close(); } catch (Exception e) {
            log.debug("Error closing Playwright {}: {}", label, e.getMessage());
        }
    }

    private long parseContentLength(String val) {
        if (val == null || val.isBlank()) return 0L;
        try { return Long.parseLong(val.trim()); } catch (NumberFormatException e) { return 0L; }
    }

    private String safeString(String s) { return s == null ? "" : s; }
    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }
    private Long toLong(Object v) { return v instanceof Number n ? n.longValue() : null; }
    private Double toDouble(Object v) { return v instanceof Number n ? n.doubleValue() : null; }

    public static class ScanCancelledException extends RuntimeException {
        public ScanCancelledException(String message) { super(message); }
    }

    public static class ScanTimeoutException extends RuntimeException {
        public ScanTimeoutException(String message) { super(message); }
        public ScanTimeoutException(String message, Throwable cause) { super(message, cause); }
    }
}
