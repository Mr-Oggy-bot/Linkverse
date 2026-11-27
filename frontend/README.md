# LinkVerse frontend

A responsive React/TypeScript interface inspired by the supplied editorial reference: warm ivory, oversized Manrope and italic DM Serif typography, chrome-and-glass link artwork, coral charts and a navy/lime performance playground. Fonts and artwork are bundled locally.

## Run locally

Start the Java backend in one terminal, then the frontend in another:

```powershell
# From LinkVerse/
.\scripts\start.ps1
```

```powershell
# From LinkVerse/
.\scripts\start-frontend.ps1
```

Open **http://localhost:5173**. The frontend also works at http://127.0.0.1:5173. Node.js 22.12+ is required; Node 24 was used during implementation. The development server binds to loopback. Its `/api` proxy forwards to the Java backend at localhost:8080, including streaming SSE. It forwards the backend's own origin header for these same-origin development requests; the backend's CORS configuration is unchanged.

```powershell
cd frontend
npm.cmd ci
npm.cmd run build
npm.cmd test
npm.cmd run preview
```

Production preview uses port 4173. A production static deployment needs a reverse proxy for `/api` and an SPA fallback to `index.html`, including `/r/{code}`. Alternatively build with `VITE_API_BASE_URL` set to your backend origin and configure the backend's `CORS_ORIGINS` accordingly. No cloud deployment or GitHub push is performed.

The recommended full-stack deployment now uses the project-root `Dockerfile`, which embeds this build in the Spring Boot JAR and serves frontend/API on the same origin. Browser navigation to `/r/{code}` is forwarded to the app; API redirect requests retain HTTP 302 behavior. See [DEPLOYMENT.md](../docs/DEPLOYMENT.md). The default local development setup remains separate Vite and Spring Boot servers.

## Included experiences

- Editorial overview, quick URL composer and full link creation/editing forms.
- Search, category/status filters, server pagination, grid/list views, copy links, QR downloads, ownership-aware editing/deletion and per-link insights.
- Registration, login, logout, profile/timezone preferences and session expiry handling. Bearer tokens are kept in tab-scoped sessionStorage and never included in shared URLs or committed preview data.
- Real/synthetic/all analytics, actual daily traffic, device/browser/referrer/geographic breakdowns and meaningful empty states.
- Benchmark link/iteration/concurrency controls, bounded run polling, mean/median/P95 charts, throughput, collisions, cache ratios and saved history. Unavailable stages are labeled and never graphed as zero-latency measurements.
- Authenticated live SSE with reconnects, pause/resume, real test clicks, cache monitoring and request traces. Live traffic is never simulated.
- Public `/r/{code}` destination resolution and password forms, including expiration and consumed one-time links. QR codes and copied addresses use this frontend route; the frontend calls the backend public JSON resolution API and then navigates directly to the validated destination.
- Keyboard shortcut **N** for a new link, keyboard-focus outlines, dialog focus management, reduced-motion styles and responsive layouts.

The initial guest experience is an explicitly labeled, credential-free **synthetic preview** exported from the locally seeded backend. `public/demo-workspace.json` contains no session tokens or passwords. Its saved benchmark is a real recorded measurement. Account actions require signing in; the preview does not pretend to create or edit persistent links. Existing demo account credentials are in the project delivery message. New accounts start with their own real, empty workspace and can optionally seed labeled demo data.

## Verification and assets

`npm run build` compiles TypeScript and produces `dist/`. `npm test` covers link state, safe navigation, protected-link edit serialization, SSE chunk parsing and preview filtering. See [FRONTEND_TEST_REPORT.md](../docs/FRONTEND_TEST_REPORT.md) for actual integration results and the browser-review limitation, and [ASSETS.md](ASSETS.md) for the generated art's source prompt.

The optional `npm.cmd run test:integration` requires both services to be running and `LINKVERSE_TEST_EMAIL` / `LINKVERSE_TEST_PASSWORD` set for an existing local account. It verifies real proxy/API workflows and removes only its own generated links. It creates one bounded, actual benchmark retained in the account's history.
