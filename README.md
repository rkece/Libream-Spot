# Spot — AI-Powered Web Application Debugging & RCA (Phase 1)

Spot is a desktop diagnostic tool built with **Electron + React + TypeScript + Tailwind CSS** on the frontend and **Java 17 + Spring Boot 3.x + Playwright for Java + PostgreSQL** on the backend. It executes real headless Chromium scans, normalizes and fingerprints telemetry, correlates related failures into incident chains, computes a deterministic 0–100 health score, and optionally calls Google Gemini (`gemini-3.8-flash` by default) for root cause analysis.

## Monorepo Structure

```
Libream-Spot/
├── docker-compose.yml          # Local PostgreSQL 16
├── .env.example                # Environment variable template
├── backend/                    # Spring Boot 3.x API & Playwright Scanner Engine
│   ├── pom.xml
│   └── src/main/java/com/spot/
│       ├── config/             # Async, Security, Properties, DataInitializer
│       ├── controller/         # REST API controllers (Projects, Scans, Settings, Auth)
│       ├── dto/                # Request/Response DTOs
│       ├── engine/
│       │   ├── ai/             # AiProvider, GeminiAiProvider, TelemetrySanitizer
│       │   ├── correlation/    # Deterministic FailureCorrelationEngine
│       │   ├── diagnostics/    # DiagnosticsEngine & SHA-256 ErrorFingerprinter
│       │   ├── scanner/        # Real Playwright headless Chromium scanner
│       │   └── scoring/        # Weighted 0–100 HealthScoringEngine
│       ├── exception/          # @RestControllerAdvice global error handler
│       ├── model/              # JPA entities & enums
│       ├── repository/         # Spring Data JPA repositories
│       ├── security/           # JWT auth filter & local-dev bypass support
│       └── service/            # Orchestration, SSE event bus, SSRF guard
└── frontend/                   # Electron + React + TypeScript + Vite + Tailwind
    ├── electron/               # Electron main & preload scripts
    └── src/
        ├── assets/brand/       # Dedicated brand assets directory (drop-in replacements)
        ├── components/         # Reusable UI components (gauges, badges, layout)
        ├── pages/              # Projects, Active Scan, Scan Results, Settings
        ├── services/           # Typed API client & SSE stream handler
        └── types/              # Shared TypeScript interfaces
```

## Quick Start

### 1. Start PostgreSQL
```bash
docker compose up -d
```

### 2. Configure Environment (Optional)
Copy `.env.example` to `.env` or export environment variables directly:
```bash
export GEMINI_API_KEY="your-free-tier-gemini-api-key"
export GEMINI_MODEL="gemini-3.8-flash"
```
If `GEMINI_API_KEY` is omitted, Spot still executes full browser scans, diagnostics, correlation, and health scoring with graceful fallback RCA messaging. You can also enter your Gemini API key directly in **Settings** inside the desktop app.

### 3. Install Playwright Chromium (Backend) & Run Spring Boot
From `/backend` (uses the included Maven Wrapper — no global `mvn` required):
```powershell
# Windows (PowerShell)
.\mvnw.cmd test
.\mvnw.cmd exec:java -e "-Dexec.mainClass=com.microsoft.playwright.CLI" "-Dexec.args=install chromium"
.\mvnw.cmd spring-boot:run
```
```bash
# macOS / Linux
./mvnw test
./mvnw exec:java -e -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install chromium"
./mvnw spring-boot:run
```

> **Note:** On first scan, if Chromium is already installed Playwright launches immediately with an isolated context per scan and guarantees cleanup in `finally` blocks.

### 4. Start the Electron Desktop Frontend
From `/frontend`:
```bash
npm install

# Run in Electron desktop mode (starts Vite dev server + Electron window)
npm run dev:electron

# Or run in browser dev mode only
npm run dev
```

### 5. Build for Production
```bash
# Backend
cd backend && .\mvnw.cmd clean package -DskipTests   # or ./mvnw on macOS/Linux

# Frontend + Electron bundle
cd frontend && npm run build:electron
```

## Brand Assets
All brand graphics live in `frontend/src/assets/brand/` with clean named exports in `frontend/src/assets/brand/index.ts`:
- `app-logo.svg` — Main application logo
- `sidebar-icon.svg` — Compact sidebar mark
- `tray-icon.svg` — System tray icon (Electron also accepts PNG/ICO replacements)
- `empty-projects.svg` — Empty state illustration for Projects
- `empty-scans.svg` — Empty state illustration for Scan Results

Replace those files with your custom brand assets without touching component code.

## Security Notes
- **SSRF Protection:** Enabled by default for public scans (`spot.ssrf.protection-enabled=true`). Private/loopback/metadata IP ranges are blocked unless the project/scan is explicitly allowed in local-dev mode (`http://localhost:*` / `127.0.0.1`).
- **Prompt Injection Defense:** Target website error strings and URLs are sanitized, stripped of control tokens, and strictly truncated before being sent to Gemini.
- **Auth Modes:** Supports stateless JWT authentication (`/api/v1/auth/register`, `/api/v1/auth/login`) with an optional `SPOT_SECURITY_DEV_BYPASS=true` flag for frictionless local desktop development. Set `SPOT_SECURITY_DEV_BYPASS=false` and provide a strong `SPOT_JWT_SECRET` in multi-user deployments.
